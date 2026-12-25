package com.expnso.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expnso.app.data.Category
import com.expnso.app.data.Payment
import com.expnso.core.Analytics
import com.expnso.core.Money
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(state: UiState, model: MainViewModel, modifier: Modifier, onSetUp: () -> Unit, onSeeAll: () -> Unit, onBudgets: () -> Unit) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(Access.of(context)) }
    LifecycleResumeEffect(Unit) { access = Access.of(context); onPauseOrDispose { } }

    val picks by model.quickPicks.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val month = remember(state, today) { Analytics.inMonth(state.expenses, YearMonth.from(today)) }

    LazyColumn(modifier, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (access.canDetect && !access.popup) item {
            SectionCard(title = "Turn on the pop-up card") {
                Hint("Right now you only get a notification after a payment. Allow SpendBit to display over other apps, and a card with your 4 categories pops up instead.")
                Button({ context.askForPopup() }) { Text("Allow pop-up") }
            }
        } else if (!access.complete) item {
            SectionCard(title = if (access.canDetect) "Finish setting up" else "Turn on payment detection") {
                Hint(
                    if (access.canDetect) "Some access is still off, so some payments or alerts can be missed."
                    else "Allow SMS and notification access, and SpendBit will catch your payments by itself.",
                )
                Button(onSetUp) { Text("Set up") }
            }
        }
        item { MonthCard(state, month, today) }
        if (state.pending.isNotEmpty()) {
            item { SectionTitle(if (state.pending.size == 1) "1 payment needs a category" else "${state.pending.size} payments need a category") }
            items(state.pending.take(PENDING_SHOWN), key = { it.id }) { p ->
                PendingCard(p, picks[p.id] ?: state.front, onPick = { model.categorise(p, it) }, onMore = { model.editPayment(p.id) })
            }
            if (state.pending.size > PENDING_SHOWN) item { TextButton(onSeeAll) { Text("See all ${state.pending.size}") } }
        }
        item { BudgetsCard(state, month, onBudgets) }
        val recent = state.payments.filter { it.categoryId != null }.take(5)
        if (recent.isNotEmpty()) item {
            SectionCard(title = "Recent") {
                Column { recent.forEach { p -> PaymentRow(p, state.byId[p.categoryId], showDay = true) { model.editPayment(p.id) } } }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
private fun MonthCard(state: UiState, month: List<com.expnso.core.Expense>, today: LocalDate) {
    val spent = Analytics.total(month)
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Hint("Spent in ${today.format(monthFormat)}")
            Text(Money.formatRounded(spent), fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight.SemiBold)
            val before = Analytics.previousToDate(state.expenses, today)
            if (before > 0) {
                val diff = spent - before
                Hint("${Money.formatRounded(kotlin.math.abs(diff))} ${if (diff >= 0) "more" else "less"} than by this day last month")
            }
        }
        if (state.overallBudget > 0) BudgetMeter("Monthly budget", spent, state.overallBudget)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingCard(payment: Payment, picks: List<Category>, onPick: (Category) -> Unit, onMore: () -> Unit) {
    SectionCard {
        PaymentRow(payment, null, showDay = true, showCategory = false, onClick = onMore)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            picks.forEach { c -> AssistChip({ onPick(c) }, { Text("${c.emoji} ${c.name}") }) }
            AssistChip(onMore, { Text("More") })
        }
    }
}

@Composable
private fun BudgetsCard(state: UiState, month: List<com.expnso.core.Expense>, onBudgets: () -> Unit) {
    val spent = Analytics.byCategory(month).toMap()
    val budgets = state.categories.filter { it.budgetPaise > 0 }.sortedByDescending { (spent[it.id] ?: 0) * 1000 / it.budgetPaise }
    SectionCard(title = "Budgets") {
        if (budgets.isEmpty()) Hint("Set a monthly limit for a category, such as ₹2,000 for food. You get an alert at 70%, 80% and 100%.")
        budgets.take(4).forEach { BudgetMeter("${it.emoji} ${it.name}", spent[it.id] ?: 0, it.budgetPaise) }
        TextButton(onBudgets) { Text(if (budgets.isEmpty()) "Set a budget" else "Manage budgets") }
    }
}
