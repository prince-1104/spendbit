package com.expnso.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.expnso.app.data.Payment
import com.expnso.app.data.toLocalDate
import com.expnso.core.Money

private const val ALL = -1L
private const val UNCATEGORISED = 0L

@Composable
fun PaymentsScreen(state: UiState, modifier: Modifier, onOpen: (Payment) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ALL) }

    val days = remember(state, query, filter) {
        val q = query.trim()
        state.payments
            .filter { filter == ALL || (it.categoryId ?: UNCATEGORISED) == filter }
            .filter { q.isEmpty() || it.merchant.orEmpty().contains(q, true) || it.note.contains(q, true) || Money.plain(it.amountPaise).startsWith(q) }
            .groupBy { it.timeMillis.toLocalDate() }.toList()
    }

    Column(modifier) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            shape = RoundedCornerShape(16.dp), placeholder = { Text("Search name, note or amount") }, leadingIcon = { Icon(Icons.Default.Search, null) },
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == ALL, { filter = ALL }, { Text("All") })
            if (state.pending.isNotEmpty()) FilterChip(filter == UNCATEGORISED, { filter = UNCATEGORISED }, { Text("Needs a category") })
            state.categories.forEach { c -> FilterChip(filter == c.id, { filter = c.id }, { Text("${c.emoji} ${c.name}") }) }
        }
        if (days.isEmpty()) {
            Hint(if (state.payments.isEmpty()) "No payments yet. They appear here as you pay, or add one yourself." else "Nothing matches.", Modifier.padding(16.dp))
        }
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(days, key = { it.first.toEpochDay() }) { (day, payments) ->
                SectionCard {
                    Row {
                        Hint(dayLabel(day), Modifier.weight(1f))
                        Hint(Money.format(payments.filter { state.byId[it.categoryId]?.counted != false }.sumOf { it.amountPaise }))
                    }
                    Column { payments.forEach { p -> PaymentRow(p, state.byId[p.categoryId]) { onOpen(p) } } }
                }
            }
        }
    }
}
