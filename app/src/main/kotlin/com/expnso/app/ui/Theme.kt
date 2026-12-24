package com.expnso.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1D4ED8), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FD), onPrimaryContainer = Color(0xFF10296B),
    secondary = Color(0xFF1D4ED8), secondaryContainer = Color(0xFFDCE6FD), onSecondaryContainer = Color(0xFF10296B),
    background = Color(0xFFF6F7FA), onBackground = Color(0xFF191919),
    surface = Color(0xFFF6F7FA), onSurface = Color(0xFF191919), onSurfaceVariant = Color(0xFF5C616B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFECEFF5), surfaceContainerHighest = Color(0xFFE4E8F0),
    outline = Color(0xFF8A909B), outlineVariant = Color(0xFFDCE0E9),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DB9FF), onPrimary = Color(0xFF0B2260),
    primaryContainer = Color(0xFF1E3A85), onPrimaryContainer = Color(0xFFDCE6FD),
    secondary = Color(0xFF9DB9FF), secondaryContainer = Color(0xFF1E3A85), onSecondaryContainer = Color(0xFFDCE6FD),
    background = Color(0xFF0D0F14), onBackground = Color(0xFFEFEFEF),
    surface = Color(0xFF0D0F14), onSurface = Color(0xFFEFEFEF), onSurfaceVariant = Color(0xFFA4AAB5),
    surfaceContainerLowest = Color(0xFF191919), surfaceContainerLow = Color(0xFF191C23), surfaceContainer = Color(0xFF191C23),
    surfaceContainerHigh = Color(0xFF252933), surfaceContainerHighest = Color(0xFF2F3440),
    outline = Color(0xFF7D8490), outlineVariant = Color(0xFF363B47),
)

/** Chart and meter colours. Status colours always appear with a text label, never alone. */
@Immutable
data class ChartColors(val bar: Color, val barMuted: Color, val track: Color, val grid: Color, val warning: Color, val critical: Color)

private val LightCharts = ChartColors(
    bar = Color(0xFF257DE0), barMuted = Color(0xFF9DC8F7), track = Color(0xFFE3EDF8), grid = Color(0xFFE7E7E7),
    warning = Color(0xFFFBB315), critical = Color(0xFFDC3C3D),
)
private val DarkCharts = ChartColors(
    bar = Color(0xFF338CED), barMuted = Color(0xFF1757AC), track = Color(0xFF26303B), grid = Color(0xFF303030),
    warning = Color(0xFFFBB315), critical = Color(0xFFDC3C3D),
)
private val LocalChartColors = staticCompositionLocalOf { LightCharts }

object Charts { val colors: ChartColors @Composable get() = LocalChartColors.current }

@Composable
fun ExpnsoTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChartColors provides if (dark) DarkCharts else LightCharts) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
