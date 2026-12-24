package com.expnso.app.popup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expnso.app.data.Category
import com.expnso.app.ui.timeLabel
import com.expnso.core.Money
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CardShape = RoundedCornerShape(28.dp)
private val TileShape = RoundedCornerShape(18.dp)
// Orange to blue. The plum in between keeps the middle from turning grey, and white text readable throughout.
private val CardColors = listOf(Color(0xFFD9480F), Color(0xFF8E3468), Color(0xFF1D4ED8), Color(0xFF163A9E))
private val Soft = Color.White.copy(alpha = 0.92f)

@Composable
fun PaymentPopup(model: PopupViewModel, onClose: () -> Unit) {
    val queue by model.queue.collectAsStateWithLifecycle()
    val result by model.result.collectAsStateWithLifecycle()
    val finished by model.finished.collectAsStateWithLifecycle()
    val item = queue.firstOrNull()

    if (item == null) {
        LaunchedEffect(finished) { if (finished) onClose() }
        return
    }
    key(item.payment.id) {
        PopupCard(
            item, waiting = queue.size - 1, result = result, last = finished,
            onShown = { model.shown(item) }, onChoose = { model.choose(item, it) }, onIgnore = { model.notAnExpense(item) },
            onUndo = { model.undo(item) }, onDone = model::next, onGone = onClose,
        )
    }
}

/** Drops in from above, leans with the finger, and flips over to confirm the choice. */
@Composable
private fun PopupCard(
    item: PopupItem, waiting: Int, result: PopupResult?, last: Boolean,
    onShown: () -> Unit, onChoose: (Category) -> Unit, onIgnore: () -> Unit, onUndo: () -> Unit, onDone: () -> Unit, onGone: () -> Unit,
) {
    val enter = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch { enter.animateTo(0f, tween(220)); onDone() }
        }
    }
    LaunchedEffect(Unit) { onShown(); enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 180f)) }
    LaunchedEffect(last) { if (last) onGone() }
    LaunchedEffect(result) { if (result != null) { delay(if (result.canUndo) 4_000 else 1_800); leave() } }
    BackHandler { leave() }

    val flip by animateFloatAsState(if (result != null) 180f else 0f, spring(0.75f, Spring.StiffnessLow), label = "flip")
    var lean by remember { mutableStateOf(Offset.Zero) }
    val leanX by animateFloatAsState(lean.x, spring(0.5f, Spring.StiffnessLow), label = "leanX")
    val leanY by animateFloatAsState(lean.y, spring(0.5f, Spring.StiffnessLow), label = "leanY")
    val idle = rememberInfiniteTransition(label = "idle")
    val sway by idle.animateFloat(-1f, 1f, infiniteRepeatable(tween(3_200), RepeatMode.Reverse), label = "sway")
    val shine by idle.animateFloat(-0.6f, 2.4f, infiniteRepeatable(tween(4_500, easing = LinearEasing)), label = "shine")

    Box(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.6f * enter.value.coerceIn(0f, 1f)) }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Decide later", onClick = leave)
            .safeDrawingPadding().padding(20.dp),
        Alignment.Center,
    ) {
        Box(
            Modifier.widthIn(max = 420.dp).fillMaxWidth()
                .graphicsLayer {
                    val p = enter.value
                    cameraDistance = 14f * density
                    translationY = (1 - p) * -size.height
                    alpha = (p * 1.6f).coerceIn(0f, 1f)
                    scaleX = 0.8f + 0.2f * p
                    scaleY = 0.8f + 0.2f * p
                    rotationX = (1 - p) * 55f - leanY * 7f + sway * 1.2f
                    rotationY = flip + leanX * 9f + sway * 2.5f
                    shadowElevation = 28.dp.toPx()
                    shape = CardShape
                    clip = true
                }
                .drawBehind { cardFace(shine, leanX + sway * 0.3f, leanY) }
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(0.45f), Color.White.copy(0.05f))), CardShape)
                // Watches the finger without taking the touch away from the buttons.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.firstOrNull()?.position?.let {
                                lean = Offset((it.x / size.width * 2 - 1).coerceIn(-1f, 1f), (it.y / size.height * 2 - 1).coerceIn(-1f, 1f))
                            }
                        } while (event.changes.any { it.pressed })
                        lean = Offset.Zero
                    }
                }
                // Taps on the card itself must not reach the "later" area behind it.
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {}),
        ) {
            val back = flip > 90f
            // The front keeps its place while hidden, so the card does not change size mid-flip.
            Front(
                item, waiting, enabled = result == null && !leaving, onChoose, onIgnore, leave,
                Modifier.graphicsLayer { alpha = if (back) 0f else 1f; translationX = leanX * 5.dp.toPx() },
            )
            if (back && result != null) Back(result, onUndo, Modifier.matchParentSize().graphicsLayer { rotationY = 180f })
        }
    }
}

/** Gradient, two rings that shift against the text for depth, and a passing band of light. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.cardFace(shine: Float, x: Float, y: Float) {
    drawRect(Brush.linearGradient(CardColors, Offset.Zero, Offset(size.width, size.height)))
    val centre = Offset(size.width * 0.92f - x * 22.dp.toPx(), 40.dp.toPx() - y * 22.dp.toPx())
    drawCircle(Color.White.copy(0.07f), 110.dp.toPx(), centre)
    drawCircle(Color.White.copy(0.10f), 70.dp.toPx(), centre, style = Stroke(14.dp.toPx()))
    val start = size.width * shine
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(0.10f), Color.Transparent),
            Offset(start, 0f), Offset(start + size.width * 0.35f, size.width * 0.2f),
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Front(
    item: PopupItem, waiting: Int, enabled: Boolean, onChoose: (Category) -> Unit, onIgnore: () -> Unit, onLater: () -> Unit, modifier: Modifier,
) {
    val (payment, suggestions) = item
    val front = suggestions.front
    val others = suggestions.all - front.toSet()
    var expanded by remember { mutableStateOf(front.isEmpty()) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("You paid", Modifier.weight(1f), color = Soft, style = MaterialTheme.typography.titleMedium)
            Text(timeLabel(payment.timeMillis), color = Soft, style = MaterialTheme.typography.bodyMedium)
        }
        Column {
            Text(Money.format(payment.amountPaise), color = Color.White, fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold)
            Text(
                payment.merchant ?: "Unknown", color = Color.White, style = MaterialTheme.typography.titleLarge,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.heightIn(min = 4.dp))
        Text("What was it for?", color = Soft, style = MaterialTheme.typography.titleSmall)
        front.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { Tile(it, enabled, Modifier.weight(1f)) { onChoose(it) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        suggestions.known?.takeIf { it !in front && !expanded }?.let { c ->
            Pill("Looks like ${c.emoji} ${c.name}", enabled) { onChoose(c) }
        }
        if (others.isNotEmpty() && front.isNotEmpty()) {
            Pill(if (expanded) "Fewer categories" else "More categories", enabled, quiet = true) { expanded = !expanded }
        }
        AnimatedVisibility(expanded) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                others.forEach { c -> Pill("${c.emoji} ${c.name}", enabled) { onChoose(c) } }
            }
        }
        Row {
            TextButton(onIgnore, enabled = enabled) { Text("Not an expense", color = Soft) }
            Spacer(Modifier.weight(1f))
            TextButton(onLater, enabled = enabled) { Text(if (waiting > 0) "Later ($waiting more)" else "Later", color = Soft) }
        }
    }
}

/** Presses into the card. */
@Composable
private fun Tile(category: Category, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        source.interactions.collect { pressed = it is androidx.compose.foundation.interaction.PressInteraction.Press }
    }
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(0.5f, Spring.StiffnessMedium), label = "press")
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(TileShape).background(Brush.verticalGradient(listOf(Color.White.copy(0.20f), Color.White.copy(0.09f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(0.35f), Color.Transparent)), TileShape)
            .clickable(source, indication = null, enabled = enabled, onClick = onClick).padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(category.emoji, fontSize = 26.sp)
        Text(category.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Pill(text: String, enabled: Boolean, quiet: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).then(if (quiet) Modifier.border(1.dp, Color.White.copy(0.35f), shape) else Modifier.background(Color.White.copy(0.16f)))
            .clickable(enabled = enabled, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp),
        Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Medium) }
}

@Composable
private fun Back(result: PopupResult, onUndo: () -> Unit, modifier: Modifier) {
    Column(modifier.padding(22.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(result.emoji, fontSize = 64.sp)
        Text(result.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(result.detail, color = Soft, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (result.canUndo) TextButton(onUndo) { Text("Undo", color = Color.White) }
    }
}
