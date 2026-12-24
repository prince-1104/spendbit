package com.expnso.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expnso.core.Money

data class TimeColumn(val label: String, val paise: Long)

/** Columns over time. Tap one to read its value; [initial] is selected first. */
@Composable
fun ColumnChart(columns: List<TimeColumn>, initial: Int, axisLabels: List<String>, modifier: Modifier = Modifier) {
    var selected by remember(columns) { mutableIntStateOf(initial.coerceIn(columns.indices)) }
    val max = columns.maxOf { it.paise }.coerceAtLeast(1)
    val colors = Charts.colors
    val summary = columns.filter { it.paise > 0 }.joinToString { "${it.label} ${Money.formatRounded(it.paise)}" }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Money.formatRounded(columns[selected].paise), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Hint(columns[selected].label, Modifier.padding(bottom = 2.dp))
        }
        Canvas(
            Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = summary }
                .pointerInput(columns) {
                    detectTapGestures { selected = (it.x / size.width * columns.size).toInt().coerceIn(columns.indices) }
                },
        ) {
            val slot = size.width / columns.size
            val width = (slot - 2.dp.toPx()).coerceAtMost(24.dp.toPx())
            val radius = CornerRadius(4.dp.toPx().coerceAtMost(width / 2))
            columns.forEachIndexed { i, c ->
                if (c.paise == 0L) return@forEachIndexed
                val height = (size.height * c.paise / max).coerceAtLeast(3.dp.toPx())
                val rect = Rect(Offset(i * slot + (slot - width) / 2, size.height - height), Size(width, height))
                drawPath(
                    Path().apply { addRoundRect(RoundRect(rect, topLeft = radius, topRight = radius)) },
                    if (i == selected) colors.bar else colors.barMuted,
                )
            }
            drawLine(colors.grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (axisLabels.size == columns.size) Arrangement.SpaceAround else Arrangement.SpaceBetween) {
            axisLabels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** One row of a ranked bar list. */
@Composable
fun RankedBar(label: String, detail: String, paise: Long, max: Long, onClick: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Hint(detail)
            Text(Money.formatRounded(paise), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier.fillMaxWidth((paise.toFloat() / max.coerceAtLeast(1)).coerceIn(0.01f, 1f)).height(8.dp)
                .background(Charts.colors.bar, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
        )
    }
}
