package com.expnso.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expnso.core.Analytics
import com.expnso.core.Money
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun InsightsScreen(state: UiState, modifier: Modifier) {
    val today = LocalDate.now()
    val thisMonth = YearMonth.from(today)
    var month by remember { mutableStateOf(thisMonth) }
    val items = remember(state, month) { Analytics.inMonth(state.expenses, month) }
    val total = Analytics.total(items)
    val daysSoFar = if (month == thisMonth) today.dayOfMonth else month.lengthOfMonth()

    LazyColumn(modifier, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { MonthPicker(month) { month = it } }
        if (items.isEmpty()) item { SectionCard { Hint("No spending in this month.") } }
        else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat("Spent", total, Modifier.weight(1f))
                    val forecast = if (month == thisMonth) Analytics.forecast(state.expenses, today) else null
                    if (forecast != null) Stat("Likely by month end", forecast, Modifier.weight(1f))
                    else Stat("Average a day", total / daysSoFar, Modifier.weight(1f))
                }
            }
            item {
                SectionCard(title = "By category") {
                    val ranked = Analytics.byCategory(items)
                    ranked.forEach { (id, paise) ->
                        val label = state.byId[id]?.let { "${it.emoji} ${it.name}" } ?: "❔ No category yet"
                        RankedBar(label, "${paise * 100 / total}%", paise, ranked.first().second)
                    }
                }
            }
            item {
                SectionCard(title = "Day by day") {
                    val days = remember(items, month) {
                        val name = DateTimeFormatter.ofPattern("EEE, d MMM")
                        Analytics.daily(items, month).mapIndexed { i, p -> TimeColumn(month.atDay(i + 1).format(name), p) }
                    }
                    ColumnChart(days, days.indices.maxBy { days[it].paise }, listOf("1", "${days.size / 2}", "${days.size}"))
                }
            }
            item {
                SectionCard(title = "Where it went") {
                    val top = Analytics.topMerchants(items, 7)
                    if (top.isEmpty()) Hint("No names were found in this month's payments.")
                    top.forEach { RankedBar(it.name, if (it.count == 1) "once" else "${it.count} times", it.paise, top.first().paise) }
                }
            }
        }
        item {
            SectionCard(title = "Last 6 months") {
                val months = remember(state, month) {
                    Analytics.monthly(state.expenses, month, 6).map { (m, p) -> TimeColumn(m.format(monthFormat), p) }
                }
                val short = DateTimeFormatter.ofPattern("MMM")
                ColumnChart(months, months.lastIndex, (5 downTo 0).map { month.minusMonths(it.toLong()).format(short) })
            }
        }
    }
}

@Composable
private fun Stat(label: String, paise: Long, modifier: Modifier) = SectionCard(modifier) {
    Column {
        Hint(label)
        Text(Money.formatRounded(paise), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    }
}
