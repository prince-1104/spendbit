package com.expnso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class RulesTest {
    private fun s(id: Long, amount: Long, minute: Int, ref: String?, source: String, raw: String = "$id") =
        Sighting(id, amount, minute * 60_000L, ref, setOf(source), raw)

    @Test fun `money`() {
        assertEquals(123450L, Money.parse("1,234.50"))
        assertEquals(5000L, Money.parse("50.0"))
        listOf("0", "", ".", "-5", "1.234", "abc").forEach { assertNull(it, Money.parse(it)) }
        assertEquals("₹1,23,456.50", Money.format(12345650))
        assertEquals("₹999", Money.format(99900))
        assertEquals("₹12,34,56,789", Money.format(12345678900))
        assertEquals("₹124", Money.formatRounded(12350))
        assertEquals("12.05", Money.plain(1205))
    }

    @Test fun `one payment seen by SMS, app and email counts once`() {
        val sms = s(1, 5000, 0, "635812345678", "sms")
        assertEquals(sms, Dedupe.findMatch(s(0, 5000, 2, null, "gpay"), listOf(sms)))
        assertEquals(sms, Dedupe.findMatch(s(0, 5000, 600, "635812345678", "gmail"), listOf(sms)))
        assertEquals(sms, Dedupe.findMatch(s(0, 5000, 1, null, "sms", raw = "1"), listOf(sms)))
    }

    @Test fun `separate payments of the same amount stay separate`() {
        val first = s(1, 2000, 0, "635812345678", "sms")
        assertNull(Dedupe.findMatch(s(0, 2000, 1, "635812345679", "sms"), listOf(first)))
        assertNull(Dedupe.findMatch(s(0, 2000, 1, "635812345679", "gmail"), listOf(first)))
        assertNull(Dedupe.findMatch(s(0, 2000, 1, null, "sms"), listOf(first)))
        assertNull(Dedupe.findMatch(s(0, 2000, 16, null, "gpay"), listOf(first)))
        assertNull(Dedupe.findMatch(s(0, 2001, 1, null, "gpay"), listOf(first)))
    }

    @Test fun `budget levels`() {
        val b = 200_000L
        assertEquals(listOf(0, 70, 70, 80, 80, 100, 100), listOf(139_999L, 140_000, 159_999, 160_000, 199_999, 200_000, 500_000).map { Budgets.level(it, b) })
        assertEquals(0, Budgets.level(500, 0))
    }

    @Test fun `merchant guesses match whole words`() {
        assertEquals("food", Merchants.guess("SWIGGY*Order 12"))
        assertEquals("groceries", Merchants.guess("Swiggy Instamart"))
        assertEquals("groceries", Merchants.guess("Blink Comme")) // banks cut "Blink Commerce" short
        assertEquals("transport", Merchants.guess("Ola Cabs"))
        assertNull(Merchants.guess("Coca Cola Vendor"))
        assertNull(Merchants.guess("Ramesh Kumar"))
        assertNull(Merchants.guess(null))
        assertEquals(Merchants.key("SWIGGY*123"), Merchants.key("swiggy"))
        assertEquals("रमेश", Merchants.key("रमेश"))
    }

    @Test fun `analytics`() {
        val dec = YearMonth.of(2026, 12)
        val all = listOf(
            Expense(100, 1, "Swiggy", dec.atDay(1)), Expense(300, 1, "SWIGGY", dec.atDay(10)),
            Expense(600, null, "Raju", dec.atDay(10)), Expense(200, 1, "Swiggy", LocalDate.of(2026, 11, 10)),
            Expense(900, 1, null, LocalDate.of(2026, 11, 30)),
        )
        val month = Analytics.inMonth(all, dec)
        assertEquals(1000L, Analytics.total(month))
        assertEquals(listOf(null to 600L, 1L to 400L), Analytics.byCategory(month))
        assertEquals(900L, Analytics.daily(all, dec)[9])
        assertEquals(31, Analytics.daily(all, dec).size)
        assertEquals(listOf(0L, 1100L, 1000L), Analytics.monthly(all, dec, 3).map { it.second })
        assertEquals(MerchantTotal("SWIGGY", 400, 2), Analytics.topMerchants(month, 5)[1])
        assertEquals(3100L, Analytics.forecast(all, dec.atDay(10)))
        assertNull(Analytics.forecast(all, dec.atDay(4)))
        assertEquals(200L, Analytics.previousToDate(all, dec.atDay(10)))
    }

    @Test fun `csv`() {
        assertEquals("a,\"b,c\",\"d\"\"e\",'=SUM(A1)", Csv.row("a", "b,c", "d\"e", "=SUM(A1)"))
    }
}
