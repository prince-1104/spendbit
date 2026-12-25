package com.expnso.app.capture

import com.expnso.app.data.Message
import com.expnso.app.data.Payment
import com.expnso.app.data.Repository
import com.expnso.app.popup.PopupLauncher

/** Ties storage to notifications: every change to payments goes through here so budget alerts are never missed. */
class Tracker(private val repository: Repository, private val notifier: Notifier, private val popup: PopupLauncher) {

    suspend fun onMessage(message: Message) {
        val payment = repository.capture(message) ?: return
        val filed = payment.categoryId?.let { repository.category(it) }
        if (filed != null) notifier.confirm(payment, filed, null)
        else {
            // The notification is always posted, so the question is still there if the card is closed.
            val shown = popup.show(payment.id)
            if (repository.payment(payment.id)?.categoryId == null) notifier.askCategory(payment, repository.suggestions(payment), silent = shown)
        }
        checkBudgets()
    }

    suspend fun import(messages: List<Message>): Int = repository.import(messages).also { checkBudgets() }

    suspend fun categoriseFromNotification(paymentId: Long, categoryId: Long) {
        repository.categorise(paymentId, categoryId)
        popup.answered(paymentId)
        val payment = repository.payment(paymentId)
        val category = repository.category(categoryId)
        if (payment != null && category != null) {
            notifier.confirm(payment, category, repository.budgetStatuses().find { it.category?.id == categoryId })
        }
        checkBudgets()
    }

    suspend fun categorise(paymentId: Long, categoryId: Long, andSameMerchant: Boolean) {
        repository.categorise(paymentId, categoryId, andSameMerchant)
        notifier.dismissAsk(paymentId)
        checkBudgets()
    }

    suspend fun save(payment: Payment, andSameMerchant: Boolean) {
        val id = repository.save(payment)
        payment.categoryId?.let { categorise(id, it, andSameMerchant) } ?: checkBudgets()
    }

    suspend fun setIgnored(paymentId: Long, ignored: Boolean) {
        repository.setIgnored(paymentId, ignored)
        notifier.dismissAsk(paymentId)
        checkBudgets()
    }

    suspend fun checkBudgets() = repository.newBudgetAlerts().forEach(notifier::budgetAlert)
}
