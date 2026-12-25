package com.expnso.app.popup

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.expnso.app.app
import com.expnso.app.data.Category
import com.expnso.app.data.Payment
import com.expnso.app.data.Suggestions
import com.expnso.app.ui.ExpnsoTheme
import com.expnso.core.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PopupItem(val payment: Payment, val suggestions: Suggestions)

/** What the back of the card says after a choice. */
data class PopupResult(val emoji: String, val title: String, val detail: String, val canUndo: Boolean = false)

class PopupViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app

    private val _queue = MutableStateFlow<List<PopupItem>>(emptyList())
    /** The first one is on screen; payments that arrive meanwhile wait behind it. */
    val queue = _queue.asStateFlow()
    private val _result = MutableStateFlow<PopupResult?>(null)
    val result = _result.asStateFlow()
    private val _finished = MutableStateFlow(false)
    val finished = _finished.asStateFlow()

    fun add(paymentId: Long) = viewModelScope.launch {
        if (_queue.value.any { it.payment.id == paymentId }) return@launch
        app.repository.seed()
        val payment = if (paymentId == PopupLauncher.SAMPLE) sample() else app.repository.payment(paymentId)
        if (payment != null) _queue.update { it + PopupItem(payment, app.repository.suggestions(payment)) }
        else if (_queue.value.isEmpty()) _finished.value = true
    }

    private fun sample() = Payment(amountPaise = 25_000, merchant = "Sample Cafe", timeMillis = System.currentTimeMillis(), sources = "sample")

    fun choose(item: PopupItem, category: Category) {
        if (_result.value != null) return
        viewModelScope.launch {
            var detail = "Saved"
            if (item.payment.id != PopupLauncher.SAMPLE) {
                app.tracker.categorise(item.payment.id, category.id, andSameMerchant = false)
                app.repository.budgetStatuses().find { it.category?.id == category.id }?.let {
                    detail = "${Money.formatRounded(it.spentPaise)} of ${Money.formatRounded(it.budgetPaise)} used"
                }
            }
            _result.value = PopupResult(category.emoji, category.name, detail)
        }
    }

    fun notAnExpense(item: PopupItem) {
        if (_result.value != null) return
        viewModelScope.launch {
            if (item.payment.id != PopupLauncher.SAMPLE) app.tracker.setIgnored(item.payment.id, true)
            _result.value = PopupResult("🚫", "Not an expense", "Left out of your totals", canUndo = true)
        }
    }

    fun undo(item: PopupItem) = viewModelScope.launch {
        if (item.payment.id != PopupLauncher.SAMPLE) app.tracker.setIgnored(item.payment.id, false)
        _result.value = null
    }

    /** The payment was answered on its notification. A card that already shows its answer closes by itself. */
    fun remove(paymentId: Long) {
        val first = _queue.value.firstOrNull()?.payment?.id == paymentId
        if (first && _result.value != null) return
        if (first) next() else _queue.update { q -> q.filterNot { it.payment.id == paymentId } }
    }

    /** Moves to the next waiting payment, or closes. An unanswered payment stays on the home screen. */
    fun next() {
        val rest = _queue.value.drop(1)
        if (rest.isEmpty()) _finished.value = true
        else { _result.value = null; _queue.value = rest }
    }
}

/** The payment card as a see-through screen, for when the user asks for it by tapping the notification. */
class PopupActivity : ComponentActivity() {
    private val model: PopupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.popup.hide()
        if (savedInstanceState == null) follow(intent)
        setContent { ExpnsoTheme { PaymentPopup(model, onClose = ::finish) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        intent.data?.lastPathSegment?.toLongOrNull()?.let(model::add) ?: finish()
    }

    /** Leaving for another app closes the card, so it does not reappear later out of context. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
}
