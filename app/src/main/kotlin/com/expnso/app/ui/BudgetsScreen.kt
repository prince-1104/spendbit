package com.expnso.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expnso.app.data.Category
import com.expnso.core.Analytics
import com.expnso.core.Money
import java.time.YearMonth

@Composable
fun BudgetsScreen(state: UiState, model: MainViewModel, modifier: Modifier) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var editingOverall by remember { mutableStateOf(false) }
    val month = remember(state) { Analytics.inMonth(state.expenses, YearMonth.now()) }
    val spent = remember(month) { Analytics.byCategory(month).toMap() }
    val (withBudget, without) = state.categories.partition { it.budgetPaise > 0 }

    LazyColumn(modifier, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(title = "Whole month") {
                Box(Modifier.fillMaxWidth().clickable { editingOverall = true }) {
                    if (state.overallBudget > 0) BudgetMeter("All spending", Analytics.total(month), state.overallBudget)
                    else Hint("Tap to set one limit for everything you spend in a month.")
                }
            }
        }
        if (withBudget.isNotEmpty()) item {
            SectionCard(title = "By category") {
                withBudget.forEach { c ->
                    BudgetMeter("${c.emoji} ${c.name}", spent[c.id] ?: 0, c.budgetPaise, Modifier.clickable { editing = c })
                }
            }
        }
        item {
            SectionCard(title = if (withBudget.isEmpty()) "Tap a category to set its budget" else "No budget set") {
                Column {
                    without.forEach { c ->
                        Row(Modifier.fillMaxWidth().clickable { editing = c }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.emoji} ${c.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Hint(if (c.counted) Money.formatRounded(spent[c.id] ?: 0) else "Not counted")
                        }
                    }
                }
                OutlinedButton({ editing = Category(name = "", emoji = "🏷️") }) { Text("New category") }
            }
        }
        item { Hint("You get an alert when a budget reaches 70%, 80% and 100%.") }
    }

    editing?.let { CategoryDialog(it, onSave = model::saveCategory, onClose = { editing = null }) }
    if (editingOverall) {
        var text by remember { mutableStateOf(state.overallBudget.takeIf { it > 0 }?.let(Money::plain).orEmpty()) }
        val paise = budgetOrNull(text)
        AlertDialog(
            onDismissRequest = { editingOverall = false },
            title = { Text("Monthly budget") },
            text = { BudgetField(text) { text = it } },
            confirmButton = { TextButton({ model.setOverallBudget(paise!!); editingOverall = false }, enabled = paise != null) { Text("Save") } },
            dismissButton = { TextButton({ editingOverall = false }) { Text("Cancel") } },
        )
    }
}

/** Blank or zero means no budget. Null means the text is not an amount. */
private fun budgetOrNull(text: String): Long? = if (text.isBlank() || text.all { it == '0' }) 0 else Money.parse(text)

@Composable
private fun BudgetField(text: String, onChange: (String) -> Unit) = OutlinedTextField(
    text, onChange, singleLine = true, prefix = { Text("₹") }, label = { Text("Budget per month") },
    supportingText = { Text("Leave empty for no budget") }, isError = budgetOrNull(text) == null,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
)

@Composable
private fun CategoryDialog(category: Category, onSave: (Category) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(category.name) }
    var emoji by remember { mutableStateOf(category.emoji) }
    var budget by remember { mutableStateOf(category.budgetPaise.takeIf { it > 0 }?.let(Money::plain).orEmpty()) }
    var counted by remember { mutableStateOf(category.counted) }
    val paise = budgetOrNull(budget)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (category.id == 0L) "New category" else category.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetField(budget) { budget = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(emoji, { emoji = it }, Modifier.weight(1f), singleLine = true, label = { Text("Emoji") })
                    OutlinedTextField(name, { name = it }, Modifier.weight(3f), singleLine = true, label = { Text("Name") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Counts as spending", Modifier.weight(1f))
                    Switch(counted, { counted = it })
                }
                if (category.id != 0L) TextButton({ onSave(category.copy(archived = true)); onClose() }) { Text("Remove category") }
            }
        },
        confirmButton = {
            TextButton(
                { onSave(category.copy(name = name.trim(), emoji = emoji.trim().ifEmpty { "🏷️" }, budgetPaise = paise!!, counted = counted)); onClose() },
                enabled = name.isNotBlank() && paise != null,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}
