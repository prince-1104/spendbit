package com.expnso.app.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.expnso.app.MainActivity
import com.expnso.app.R
import com.expnso.app.data.AlertLevel
import com.expnso.app.data.BudgetStatus
import com.expnso.app.data.Category
import com.expnso.app.data.Payment
import com.expnso.app.data.Suggestions
import com.expnso.app.popup.PopupLauncher
import com.expnso.core.Money

class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(PAYMENTS, "New payments", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Asks for a category after each payment" },
                NotificationChannel(BUDGETS, "Budget alerts", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "When a budget reaches 70%, 80% and 100%" },
            ),
        )
    }

    /** "₹250 to Swiggy. What was it for?" with category buttons. Android shows three at most. */
    fun askCategory(payment: Payment, suggestions: Suggestions, silent: Boolean = false) {
        val builder = base(PAYMENTS)
            .setContentTitle(title(payment))
            .setContentText("What was this for? Tap to open the card.")
            .setContentIntent(PendingIntent.getActivity(context, 0, PopupLauncher.intent(context, payment.id), FLAGS))
            .setSilent(silent)
        suggestions.buttons(3).forEach { c -> builder.addAction(0, "${c.emoji} ${c.name}", chooseCategory(payment.id, c.id)) }
        post("payment", payment.id, builder)
    }

    /** Replaces the question once it is answered. */
    fun confirm(payment: Payment, category: Category, budget: BudgetStatus?) {
        val used = budget?.let { ". ${Money.formatRounded(it.spentPaise)} of ${Money.formatRounded(it.budgetPaise)} used" }.orEmpty()
        post(
            "payment", payment.id,
            base(PAYMENTS)
                .setContentTitle(title(payment))
                .setContentText("${category.emoji} ${category.name}$used")
                .setContentIntent(openPayment(payment.id))
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(6_000),
        )
    }

    fun dismissAsk(paymentId: Long) = manager.cancel("payment", paymentId.toInt())

    fun budgetAlert(status: BudgetStatus) {
        val name = status.category?.let { "${it.emoji} ${it.name}" } ?: "Monthly"
        val left = status.budgetPaise - status.spentPaise
        post(
            "budget", status.category?.id ?: AlertLevel.OVERALL,
            base(BUDGETS)
                .setContentTitle(if (left < 0) "$name budget exceeded" else "$name budget ${status.percent}% used")
                .setContentText(
                    "${Money.formatRounded(status.spentPaise)} of ${Money.formatRounded(status.budgetPaise)} spent, " +
                        if (left < 0) "${Money.formatRounded(-left)} over" else "${Money.formatRounded(left)} left this month",
                )
                .setContentIntent(open(null)),
        )
    }

    private fun title(p: Payment) = "${Money.format(p.amountPaise)} ${p.merchant?.let { if (it == "ATM withdrawal") it else "to $it" } ?: "paid"}"

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_rupee)
        .setColor(ContextCompat.getColor(context, R.color.brand))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)

    private fun post(tag: String, id: Long, builder: NotificationCompat.Builder) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) manager.notify(tag, id.toInt(), builder.build())
    }

    // PendingIntents are matched on data, not extras, so each one gets its own Uri.
    private fun openPayment(id: Long) = open(Uri.parse("expnso://payment/$id"))

    private fun open(uri: Uri?) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).setData(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS,
    )

    private fun chooseCategory(paymentId: Long, categoryId: Long) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, CategoryActionReceiver::class.java).setData(Uri.parse("expnso://payment/$paymentId/category/$categoryId")), FLAGS,
    )

    private companion object {
        const val PAYMENTS = "payments"
        const val BUDGETS = "budgets"
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
