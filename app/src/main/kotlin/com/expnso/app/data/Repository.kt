package com.expnso.app.data

import androidx.room.withTransaction
import com.expnso.core.Budgets
import com.expnso.core.Dedupe
import com.expnso.core.DefaultCategory
import com.expnso.core.Merchants
import com.expnso.core.ParsedPayment
import com.expnso.core.PaymentParser
import com.expnso.core.SourceKind
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** A message that might describe a payment. */
data class Message(val text: String, val kind: SourceKind, val source: String, val timeMillis: Long)

/** [category] is null for the overall budget. */
data class BudgetStatus(val category: Category?, val spentPaise: Long, val budgetPaise: Long) {
    val percent get() = Budgets.percent(spentPaise, budgetPaise)
    val level get() = Budgets.level(spentPaise, budgetPaise)
}

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
fun YearMonth.startMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

const val FRONT_SLOTS = 4
private val defaultFront = listOf(DefaultCategory.FOOD, DefaultCategory.TRANSPORT, DefaultCategory.SHOPPING, DefaultCategory.TRANSFER)

/** The categories offered first: the user's choice, or the defaults. Removed categories are left out. */
fun frontOf(categories: List<Category>, chosen: List<Long>?): List<Category> {
    val active = categories.filterNot { it.archived }
    return if (chosen != null) chosen.mapNotNull { id -> active.find { it.id == id } }
    else defaultFront.mapNotNull { d -> active.find { it.key == d.key } }
}

/** [front] keeps its order everywhere. [known] is what this merchant is likely to be. [all] starts with both. */
data class Suggestions(val front: List<Category>, val known: Category?, val all: List<Category>) {
    /** At most [max] buttons: the front ones, giving up the last slot to [known] if it would not fit. */
    fun buttons(max: Int): List<Category> = when {
        known == null || known in front.take(max) -> front.take(max)
        else -> front.take(max - 1) + known
    }
}

class Repository(private val db: ExpnsoDb, private val settings: Settings) {
    private val dao = db.dao()
    /** An SMS and a notification about the same payment can arrive together; handle one at a time. */
    private val lock = Mutex()

    val payments = dao.watchPayments()
    val categories = dao.watchCategories()

    suspend fun payment(id: Long) = dao.payment(id)
    suspend fun category(id: Long) = dao.category(id)

    suspend fun seed() = lock.withLock { seedLocked() }

    private suspend fun seedLocked() {
        if (dao.allCategories().isEmpty()) dao.insertCategories(
            DefaultCategory.entries.map { Category(key = it.key, name = it.label, emoji = it.emoji, counted = it.counted) },
        )
    }

    /** Stores the payment described by [message]. Null when it is not a payment or is already known. */
    suspend fun capture(message: Message): Payment? {
        val parsed = PaymentParser.parse(message.text, message.kind) ?: return null
        return lock.withLock {
            seedLocked()
            val known = if (settings.autoFile.value) ruleFor(parsed.merchant) else null
            store(parsed, message, known)
        }
    }

    /**
     * Adds older messages without asking about each. Known merchants are filed; the rest wait on the home screen.
     * Returns how many payments were new.
     */
    suspend fun import(messages: List<Message>): Int = lock.withLock {
        seedLocked()
        val byKey = dao.allCategories().filter { !it.archived }.associateBy { it.key }
        db.withTransaction {
            messages.count { message ->
                val parsed = PaymentParser.parse(message.text, message.kind) ?: return@count false
                val category = ruleFor(parsed.merchant) ?: Merchants.guess(parsed.merchant)?.let { byKey[it]?.id }
                store(parsed, message, category) != null
            }
        }
    }

    private suspend fun ruleFor(merchant: String?): Long? =
        Merchants.key(merchant)?.let { dao.rule(it) }?.categoryId?.takeIf { dao.category(it)?.archived == false }

    private suspend fun store(parsed: ParsedPayment, message: Message, categoryId: Long?): Payment? {
        val new = Payment(
            amountPaise = parsed.amountPaise, merchant = parsed.merchant, timeMillis = message.timeMillis,
            categoryId = categoryId, refNo = parsed.refNo, accountTail = parsed.accountTail,
            sources = message.source, rawText = message.text,
        )
        val stored = dao.withAmount(parsed.amountPaise)
        val match = Dedupe.findMatch(new.sighting(), stored.map { it.sighting() })
            ?: return new.copy(id = dao.insert(new))

        // Same payment seen again: keep one row and fill in what this message adds.
        val old = stored.first { it.id == match.id }
        val nameIsBetter = old.merchant == null || ('@' in old.merchant && parsed.merchant?.contains('@') == false)
        dao.update(
            old.copy(
                merchant = if (nameIsBetter) parsed.merchant ?: old.merchant else old.merchant,
                refNo = old.refNo ?: parsed.refNo,
                accountTail = old.accountTail ?: parsed.accountTail,
                sources = (match.sources + message.source).joinToString(","),
            ),
        )
        return null
    }

    suspend fun suggestions(payment: Payment): Suggestions {
        val active = dao.allCategories().filter { !it.archived }
        val used = dao.between(payment.timeMillis - 90L * 24 * 3600 * 1000, Long.MAX_VALUE)
            .groupingBy { it.categoryId }.eachCount()
        val rule = ruleFor(payment.merchant)
        val guess = Merchants.guess(payment.merchant)
        val known = active.find { it.id == rule } ?: active.find { guess != null && it.key == guess }
        val front = frontOf(active, settings.frontCategories.value)
        return Suggestions(front, known, (front + listOfNotNull(known) + active.sortedByDescending { used[it.id] ?: 0 }).distinct())
    }

    /** Also remembers the choice for the merchant. [andSameMerchant] files its other uncategorised payments too. */
    suspend fun categorise(paymentId: Long, categoryId: Long, andSameMerchant: Boolean = false) = lock.withLock {
        val payment = dao.payment(paymentId) ?: return@withLock
        val key = payment.merchantKey
        val others = if (andSameMerchant && key != null) dao.uncategorised().filter { it.merchantKey == key } else emptyList()
        db.withTransaction {
            // SQLite limits the number of values in one IN (...) list.
            (others.map { it.id } + paymentId).distinct().chunked(500).forEach { dao.setCategory(it, categoryId) }
            if (key != null) dao.saveRules(listOf(MerchantRule(key, categoryId)))
        }
    }

    /** Adds or replaces a payment entered by hand. Returns its id. */
    suspend fun save(payment: Payment): Long = lock.withLock {
        if (payment.id == 0L) dao.insert(payment) else payment.id.also { dao.update(payment) }
    }

    suspend fun setIgnored(id: Long, ignored: Boolean) = dao.setIgnored(id, ignored)
    suspend fun saveCategory(category: Category) = dao.saveCategory(category)

    /** This month's spending against every budget that is set. */
    suspend fun budgetStatuses(today: LocalDate = LocalDate.now()): List<BudgetStatus> {
        val month = YearMonth.from(today)
        val categories = dao.allCategories()
        val uncounted = categories.filterNot { it.counted }.map { it.id }.toSet()
        val spent = dao.between(month.startMillis(), month.plusMonths(1).startMillis())
        val overall = settings.overallBudget.value
        return buildList {
            if (overall > 0) add(BudgetStatus(null, spent.filter { it.categoryId !in uncounted }.sumOf { it.amountPaise }, overall))
            categories.filter { it.budgetPaise > 0 && !it.archived }.forEach { c ->
                add(BudgetStatus(c, spent.filter { it.categoryId == c.id }.sumOf { it.amountPaise }, c.budgetPaise))
            }
        }
    }

    /** Budgets that reached a new alert level since the last call. Each level is returned once a month. */
    suspend fun newBudgetAlerts(today: LocalDate = LocalDate.now()): List<BudgetStatus> = lock.withLock {
        val month = YearMonth.from(today).toString()
        budgetStatuses(today).filter { status ->
            val id = status.category?.id ?: AlertLevel.OVERALL
            val before = dao.alertLevel(id)?.takeIf { it.month == month }?.level ?: 0
            // Also saved when it drops, so raising a budget or removing a payment re-arms the alert.
            if (status.level != before) dao.saveAlertLevel(AlertLevel(id, month, status.level))
            status.level > before
        }
    }

    suspend fun snapshot() = Snapshot(dao.allPayments(), dao.allCategories(), dao.allRules(), settings.overallBudget.value, settings.frontCategories.value)

    suspend fun restore(snapshot: Snapshot) = lock.withLock {
        db.withTransaction {
            dao.clearPayments(); dao.clearCategories(); dao.clearRules()
            dao.insertCategories(snapshot.categories)
            dao.insertPayments(snapshot.payments)
            dao.saveRules(snapshot.rules)
        }
        settings.setOverallBudget(snapshot.overallBudgetPaise)
        settings.setFrontCategories(snapshot.frontCategories)
    }
}
