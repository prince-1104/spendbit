package com.expnso.app.capture

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.service.quicksettings.TileService
import com.expnso.app.MainActivity
import com.expnso.app.app
import com.expnso.app.data.Message
import com.expnso.core.SmsSenders
import com.expnso.core.SourceKind
import kotlinx.coroutines.launch

/** Keeps the process alive until [work] is done; a receiver may otherwise be killed as soon as it returns. */
private fun BroadcastReceiver.runAsync(context: Context, work: suspend () -> Unit) {
    val pending = goAsync()
    context.app.scope.launch { try { work() } finally { pending.finish() } }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        // Long messages arrive in parts.
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val first = parts.firstOrNull() ?: return
        if (!SmsSenders.isBusiness(first.displayOriginatingAddress)) return
        val text = parts.joinToString("") { it.displayMessageBody.orEmpty() }
        val message = Message(text, SourceKind.SMS, SmsInbox.SOURCE, System.currentTimeMillis())
        runAsync(context) { context.app.tracker.onMessage(message) }
    }
}

/** A category button on the "what was this for?" notification. */
class CategoryActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // expnso://payment/<id>/category/<id>
        val path = intent.data?.pathSegments ?: return
        val paymentId = path.getOrNull(0)?.toLongOrNull() ?: return
        val categoryId = path.getOrNull(2)?.toLongOrNull() ?: return
        runAsync(context) { context.app.tracker.categoriseFromNotification(paymentId, categoryId) }
    }
}

/** Quick Settings tile that opens the "add expense" form, for cash and anything not detected. */
class AddExpenseTile : TileService() {
    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java).setData(Uri.parse("expnso://add")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
