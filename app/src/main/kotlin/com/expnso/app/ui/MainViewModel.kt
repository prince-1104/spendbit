package com.expnso.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.expnso.app.app
import com.expnso.app.capture.SmsInbox
import com.expnso.app.data.Backup
import com.expnso.app.data.Category
import com.expnso.app.data.Payment
import com.expnso.app.data.frontOf
import com.expnso.app.data.toLocalDate
import com.expnso.core.Expense
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val loading: Boolean = true,
    /** Newest first, without the ones marked "not an expense". */
    val payments: List<Payment> = emptyList(),
    /** Including archived ones, for showing old payments. */
    val allCategories: List<Category> = emptyList(),
    val overallBudget: Long = 0,
    val frontChosen: List<Long>? = null,
) {
    val categories = allCategories.filterNot { it.archived }
    val front = frontOf(allCategories, frontChosen)
    val byId = allCategories.associateBy { it.id }
    val pending = payments.filter { it.categoryId == null }
    /** What the totals and charts are made of. Payments without a category count; self transfers do not. */
    val expenses = payments.filter { byId[it.categoryId]?.counted != false }
        .map { Expense(it.amountPaise, it.categoryId, it.merchant, it.timeMillis.toLocalDate()) }
}

/** The payment form. [suggested] starts with the front categories. */
data class Editing(val payment: Payment, val suggested: List<Category>, val sameMerchantPending: Int) {
    val isNew get() = payment.id == 0L
}

/** A message at the bottom of the screen, with an optional undo. */
data class Notice(val text: String, val undo: (() -> Unit)? = null)

/** How many waiting payments the home screen shows. */
const val PENDING_SHOWN = 3

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val repository = app.repository
    private val tracker = app.tracker
    val settings = app.settings

    val state = combine(repository.payments, repository.categories, settings.overallBudget, settings.frontCategories) { payments, categories, overall, front ->
        UiState(false, payments, categories, overall, front)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /**
     * Category buttons for the payments waiting on the home screen, by payment id.
     * A likely category outside the front ones gets its own extra button.
     */
    val quickPicks = state.map { s ->
        s.pending.take(PENDING_SHOWN).associate { it.id to repository.suggestions(it).buttons(s.front.size + 1) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _editing = MutableStateFlow<Editing?>(null)
    val editing = _editing.asStateFlow()

    private val _notices = Channel<Notice>(Channel.BUFFERED)
    val notices = _notices.receiveAsFlow()

    fun addPayment() = edit { Payment(amountPaise = 0, merchant = null, timeMillis = System.currentTimeMillis(), sources = "manual") }
    fun editPayment(id: Long) = edit { repository.payment(id) }

    private fun edit(load: suspend () -> Payment?) = viewModelScope.launch {
        repository.seed()
        val payment = load() ?: return@launch
        val same = if (payment.id == 0L || payment.merchantKey == null) 0
        else state.value.pending.count { it.id != payment.id && it.merchantKey == payment.merchantKey }
        _editing.value = Editing(payment, repository.suggestions(payment).all, same)
    }

    fun closeEditor() { _editing.value = null }

    fun save(payment: Payment, andSameMerchant: Boolean) {
        closeEditor()
        viewModelScope.launch { tracker.save(payment, andSameMerchant) }
    }

    fun categorise(payment: Payment, category: Category) {
        viewModelScope.launch { tracker.categorise(payment.id, category.id, andSameMerchant = false) }
    }

    fun notAnExpense(payment: Payment) {
        closeEditor()
        viewModelScope.launch {
            tracker.setIgnored(payment.id, true)
            _notices.send(Notice("Removed from your expenses") { viewModelScope.launch { tracker.setIgnored(payment.id, false) } })
        }
    }

    fun saveCategory(category: Category) {
        viewModelScope.launch { repository.saveCategory(category); tracker.checkBudgets() }
    }

    fun setOverallBudget(paise: Long) {
        settings.setOverallBudget(paise)
        viewModelScope.launch { tracker.checkBudgets() }
    }

    fun importSms(days: Int) = report("Could not read SMS") {
        val from = System.currentTimeMillis() - days * 24L * 3600 * 1000
        val added = tracker.import(withContext(Dispatchers.IO) { SmsInbox.since(app, from) })
        if (added == 0) "No new payments found" else "Added $added payments from SMS"
    }

    fun exportCsv(uri: Uri) = report("Could not save the file") {
        write(uri, "\uFEFF" + Backup.toCsv(repository.snapshot())) // The BOM makes Excel read ₹ and Hindi correctly.
        "Expenses exported"
    }

    fun exportBackup(uri: Uri) = report("Could not save the file") {
        write(uri, Backup.toJson(repository.snapshot()))
        "Backup saved"
    }

    fun restoreBackup(uri: Uri) = report("That file is not a SpendBit backup") {
        val text = withContext(Dispatchers.IO) { app.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }
        repository.restore(Backup.fromJson(text))
        "Backup restored"
    }

    private suspend fun write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        app.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(text) }
    }

    private fun report(failure: String, work: suspend () -> String) = viewModelScope.launch {
        val text = try { work() } catch (e: CancellationException) { throw e } catch (_: Exception) { failure }
        _notices.send(Notice(text))
    }
}
