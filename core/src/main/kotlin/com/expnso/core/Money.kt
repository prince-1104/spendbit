package com.expnso.core

import java.math.BigDecimal
import java.math.RoundingMode

/** Amounts are whole paise (Long) everywhere, so sums never pick up floating-point errors. */
object Money {
    /** "1,234.50" -> 123450. Returns null for anything that is not a positive amount. */
    fun parse(text: String): Long? {
        val clean = text.replace(",", "").trim()
        if (!clean.matches(Regex("""\d{1,10}(\.\d{0,2})?|\.\d{1,2}"""))) return null
        return BigDecimal(clean).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).toLong().takeIf { it > 0 }
    }

    /** 12345650 -> "₹1,23,456.50". Paise are left out when they are zero. */
    fun format(paise: Long): String {
        val abs = kotlin.math.abs(paise)
        val fraction = abs % 100
        return (if (paise < 0) "-" else "") + "₹" + group(abs / 100) +
            if (fraction == 0L) "" else ".%02d".format(fraction)
    }

    /** Rounded to the rupee, for headline figures and chart labels. */
    fun formatRounded(paise: Long): String = format((paise + if (paise < 0) -50 else 50) / 100 * 100)

    /** Plain number for text fields and CSV: "1234.50" or "1234". */
    fun plain(paise: Long): String =
        if (paise % 100 == 0L) "${paise / 100}" else "%d.%02d".format(paise / 100, paise % 100)

    /** Indian digit grouping: 1,23,45,678. */
    private fun group(rupees: Long): String {
        val s = rupees.toString()
        if (s.length <= 3) return s
        val head = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
        return "$head,${s.takeLast(3)}"
    }
}
