package no.reisemester.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AppColors(
    val canvas: Color, val surface: Color, val ink: Color, val muted: Color,
    val sign: Color, val alpine: Color, val alpineDeep: Color, val good: Color, val bad: Color,
    val outline: Color, val coral: Color, val sky: Color, val mint: Color, val grape: Color,
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

val LightColors = AppColors(
    canvas = c(0xF4EBD9), surface = c(0xFFFFFF), ink = c(0x1D2B3A), muted = c(0x6B7785),
    sign = c(0xF2B705), alpine = c(0x1F4E79), alpineDeep = c(0x1F4E79), good = c(0x2E9E5B), bad = c(0xD1493F),
    outline = c(0x1D2B3A), coral = c(0xFF6B57), sky = c(0x35B6E8), mint = c(0x2FBF8F), grape = c(0x8F6BF0),
)
val DarkColors = AppColors(
    canvas = c(0x131D28), surface = c(0x1E2B3A), ink = c(0xF3EBDA), muted = c(0x9AA8B8),
    sign = c(0xF2B705), alpine = c(0x4C8FCB), alpineDeep = c(0x1F4E79), good = c(0x3DBB70), bad = c(0xE8645A),
    outline = c(0x3A4C60), coral = c(0xFF7A68), sky = c(0x4CC3F0), mint = c(0x3CCB9B), grape = c(0xA283F5),
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

/** Same names as Theme.swift: Theme.canvas, Theme.ink, Theme.sign … (light/dark aware). */
object Theme {
    val canvas: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.canvas
    val surface: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.surface
    val ink: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.ink
    val muted: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.muted
    val sign: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.sign
    val alpine: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.alpine
    val alpineDeep: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.alpineDeep
    val good: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.good
    val bad: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.bad
    val outline: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.outline
    val coral: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.coral
    val sky: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.sky
    val mint: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.mint
    val grape: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grape
    val palette: List<Color> @Composable @ReadOnlyComposable get() = LocalAppColors.current.let {
        listOf(it.coral, it.sky, it.mint, it.grape, it.sign, it.alpineDeep)
    }
    val fixedInk = Color(0xFF1D2B3A)
    val radius = 20.dp
}

@Composable
fun ReisemesterTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(primary = colors.alpine, secondary = colors.sign, background = colors.canvas,
            surface = colors.surface, onBackground = colors.ink, onSurface = colors.ink, error = colors.bad)
    } else {
        lightColorScheme(primary = colors.alpine, secondary = colors.sign, background = colors.canvas,
            surface = colors.surface, onBackground = colors.ink, onSurface = colors.ink, error = colors.bad)
    }
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
