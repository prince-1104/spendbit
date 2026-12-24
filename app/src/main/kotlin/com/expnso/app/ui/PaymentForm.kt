package com.expnso.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expnso.app.data.toLocalDate
import com.expnso.core.Money
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Adds or edits one payment. Also what opens when a "what was this for?" notification is tapped. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaymentForm(editing: Editing, model: MainViewModel) {
    val original = editing.payment
    var amount by rememberSaveable { mutableStateOf(if (editing.isNew) "" else Money.plain(original.amountPaise)) }
    var merchant by rememberSaveable { mutableStateOf(original.merchant.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original.note) }
    var categoryId by rememberSaveable { mutableStateOf(original.categoryId) }
    var time by rememberSaveable { mutableStateOf(original.timeMillis) }
    var alsoSame by rememberSaveable { mutableStateOf(true) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val paise = Money.parse(amount)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (editing.isNew) "Add expense" else if (original.categoryId == null) "What was this for?" else "Edit payment") },
                navigationIcon = { IconButton(model::closeEditor) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                amount, { amount = it }, Modifier.fillMaxWidth(), singleLine = true, prefix = { Text("₹") }, label = { Text("Amount") },
                textStyle = MaterialTheme.typography.headlineMedium, isError = amount.isNotEmpty() && paise == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(merchant, { merchant = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Paid to") })

            Text("Category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                editing.suggested.forEach { c -> FilterChip(categoryId == c.id, { categoryId = c.id }, { Text("${c.emoji} ${c.name}") }) }
            }
            if (editing.sameMerchantPending > 0 && categoryId != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(alsoSame, { alsoSame = it })
                Text("Also use it for ${editing.sameMerchantPending} more from ${original.merchant}")
            }

            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note (optional)") })
            OutlinedButton({ pickingDate = true }) { Text("${dayLabel(time.toLocalDate())}, ${timeLabel(time)}") }

            Button(
                {
                    val saved = original.copy(
                        amountPaise = paise!!, merchant = merchant.trim().ifEmpty { null }, note = note.trim(), categoryId = categoryId, timeMillis = time,
                    )
                    model.save(saved, alsoSame && editing.sameMerchantPending > 0)
                },
                Modifier.fillMaxWidth(), enabled = paise != null && (categoryId != null || !editing.isNew),
            ) { Text("Save") }
            if (!editing.isNew) OutlinedButton({ model.notAnExpense(original) }, Modifier.fillMaxWidth()) { Text("Not an expense") }
            if (original.rawText.isNotEmpty()) {
                Text("Original message", style = MaterialTheme.typography.titleSmall)
                Hint(original.rawText)
            }
        }
    }

    if (pickingDate) {
        val zone = ZoneId.systemDefault()
        // The picker works in UTC midnights.
        val picker = rememberDatePickerState(time.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton({
                    picker.selectedDateMillis?.let {
                        val clock: LocalTime = Instant.ofEpochMilli(time).atZone(zone).toLocalTime()
                        time = it.toLocalDate(ZoneOffset.UTC).atTime(clock).atZone(zone).toInstant().toEpochMilli()
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ pickingDate = false }) { Text("Cancel") } },
        ) { DatePicker(picker) }
    }
}
