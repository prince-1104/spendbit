package com.expnso.core

import kotlin.math.abs

/** What duplicate matching needs to know about one alert or one stored payment. */
data class Sighting(
    val id: Long,
    val amountPaise: Long,
    val timeMillis: Long,
    val refNo: String?,
    /** "sms" or the package name of the app that posted it. A stored payment can have several. */
    val sources: Set<String>,
    val rawText: String,
)

/** One payment can arrive as a bank SMS, a GPay notification and a bank email. They must count once. */
object Dedupe {
    const val WINDOW_MILLIS = 15 * 60 * 1000L

    fun findMatch(new: Sighting, stored: List<Sighting>): Sighting? {
        val sameAmount = stored.filter { it.amountPaise == new.amountPaise }
        if (new.refNo != null) sameAmount.firstOrNull { it.refNo == new.refNo }?.let { return it }
        return sameAmount
            .filter { abs(it.timeMillis - new.timeMillis) <= WINDOW_MILLIS }
            .filterNot { it.refNo != null && new.refNo != null }
            // The same source reporting twice is a second payment, unless it is word for word the same alert.
            .filter { new.sources.none(it.sources::contains) || it.rawText == new.rawText }
            .minByOrNull { abs(it.timeMillis - new.timeMillis) }
    }
}
