package com.expnso.core

import java.time.LocalDate
import java.time.YearMonth

/** One payment, reduced to what the charts need. Only pass payments that count as spending. */
data class Expense(val amountPaise: Long, val categoryId: Long?, val merchant: String?, val date: LocalDate)

data class MerchantTotal(val name: String, val paise: Long, val count: Int)

object Analytics {
    fun inMonth(all: List<Expense>, month: YearMonth) = all.filter { YearMonth.from(it.date) == month }

    fun total(items: List<Expense>): Long = items.sumOf { it.amountPaise }

    /** Largest first. The null key holds payments that have no category yet. */
    fun byCategory(items: List<Expense>): List<Pair<Long?, Long>> =
        items.groupBy { it.categoryId }.map { (id, l) -> id to total(l) }.sortedByDescending { it.second }

    /** One value per day of [month], index 0 = the 1st. */
    fun daily(items: List<Expense>, month: YearMonth): List<Long> = LongArray(month.lengthOfMonth()).also { days ->
        inMonth(items, month).forEach { days[it.date.dayOfMonth - 1] += it.amountPaise }
    }.toList()

    /** The [count] months ending with [last], oldest first. */
    fun monthly(all: List<Expense>, last: YearMonth, count: Int): List<Pair<YearMonth, Long>> {
        val sums = all.groupBy { YearMonth.from(it.date) }.mapValues { total(it.value) }
        return (count - 1 downTo 0).map { last.minusMonths(it.toLong()) }.map { it to (sums[it] ?: 0L) }
    }

    fun topMerchants(items: List<Expense>, limit: Int): List<MerchantTotal> =
        items.filter { it.merchant != null }.groupBy { Merchants.key(it.merchant) ?: it.merchant }
            .map { (_, l) -> MerchantTotal(l.last().merchant!!, total(l), l.size) }
            .sortedByDescending { it.paise }.take(limit)

    /** Month-end total at the current daily pace. Null in the first days, when one purchase would skew it. */
    fun forecast(items: List<Expense>, today: LocalDate): Long? {
        if (today.dayOfMonth < 5) return null
        val spent = total(inMonth(items, YearMonth.from(today)).filter { it.date <= today })
        return if (spent == 0L) null else spent * today.lengthOfMonth() / today.dayOfMonth
    }

    /** Spend in the previous month up to the same day, for a fair comparison mid-month. */
    fun previousToDate(all: List<Expense>, today: LocalDate): Long {
        val prev = YearMonth.from(today).minusMonths(1)
        return total(inMonth(all, prev).filter { it.date.dayOfMonth <= today.dayOfMonth })
    }
}

object Csv {
    fun row(vararg cells: String): String = cells.joinToString(",") { raw ->
        // Merchant names are written by other people; keep spreadsheets from running one as a formula.
        val c = if (raw.firstOrNull() in setOf('=', '+', '-', '@', '\t')) "'$raw" else raw
        if (c.any { it in "\",\n\r" }) "\"" + c.replace("\"", "\"\"") + "\"" else c
    }
}
