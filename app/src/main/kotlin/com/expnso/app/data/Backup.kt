package com.expnso.app.data

import com.expnso.core.Csv
import com.expnso.core.Money
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Everything a backup file holds. */
data class Snapshot(
    val payments: List<Payment>,
    val categories: List<Category>,
    val rules: List<MerchantRule>,
    val overallBudgetPaise: Long,
    val frontCategories: List<Long>? = null,
)

object Backup {
    private const val VERSION = 1
    /** The app's original name. Old backups carry it, so it must not change. */
    private const val MARKER = "expnso"

    fun toJson(s: Snapshot): String = JSONObject()
        .put("app", MARKER).put("version", VERSION).put("overallBudget", s.overallBudgetPaise)
        .put("front", s.frontCategories?.let { JSONArray(it) })
        .put("categories", s.categories.map { c ->
            JSONObject().put("id", c.id).put("key", c.key).put("name", c.name).put("emoji", c.emoji)
                .put("budget", c.budgetPaise).put("counted", c.counted).put("archived", c.archived)
        }.toJsonArray())
        .put("rules", s.rules.map { JSONObject().put("merchant", it.merchantKey).put("category", it.categoryId) }.toJsonArray())
        .put("payments", s.payments.map { p ->
            JSONObject().put("id", p.id).put("amount", p.amountPaise).put("merchant", p.merchant).put("time", p.timeMillis)
                .put("category", p.categoryId).put("ignored", p.ignored).put("ref", p.refNo).put("account", p.accountTail)
                .put("sources", p.sources).put("raw", p.rawText).put("note", p.note)
        }.toJsonArray())
        .toString()

    /** Throws when the text is not an Expnso backup. Nothing is written until the whole file has been read. */
    fun fromJson(text: String): Snapshot {
        val o = JSONObject(text)
        require(o.optString("app") == MARKER) { "Not a SpendBit backup" }
        require(o.getInt("version") <= VERSION) { "Backup is from a newer version" }
        val categories = o.getJSONArray("categories").objects().map {
            Category(it.getLong("id"), it.stringOrNull("key"), it.getString("name"), it.getString("emoji"),
                it.getLong("budget"), it.getBoolean("counted"), it.getBoolean("archived"))
        }
        require(categories.isNotEmpty()) { "Backup has no categories" }
        return Snapshot(
            payments = o.getJSONArray("payments").objects().map {
                Payment(it.getLong("id"), it.getLong("amount"), it.stringOrNull("merchant"), it.getLong("time"),
                    if (it.isNull("category")) null else it.getLong("category"), it.getBoolean("ignored"),
                    it.stringOrNull("ref"), it.stringOrNull("account"), it.getString("sources"), it.getString("raw"), it.getString("note"))
            },
            categories = categories,
            rules = o.getJSONArray("rules").objects().map { MerchantRule(it.getString("merchant"), it.getLong("category")) },
            overallBudgetPaise = o.getLong("overallBudget"),
            frontCategories = o.optJSONArray("front")?.let { a -> (0 until a.length()).map { a.getLong(it) } },
        )
    }

    fun toCsv(s: Snapshot): String {
        val names = s.categories.associate { it.id to it.name }
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
        return buildString {
            appendLine(Csv.row("Date", "Amount", "Paid to", "Category", "Note", "UPI reference"))
            s.payments.filterNot { it.ignored }.sortedBy { it.timeMillis }.forEach { p ->
                appendLine(Csv.row(time.format(Instant.ofEpochMilli(p.timeMillis)), Money.plain(p.amountPaise),
                    p.merchant.orEmpty(), names[p.categoryId].orEmpty(), p.note, p.refNo.orEmpty()))
            }
        }
    }

    private fun List<JSONObject>.toJsonArray() = JSONArray(this)
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.stringOrNull(name: String) = if (isNull(name)) null else getString(name)
}
