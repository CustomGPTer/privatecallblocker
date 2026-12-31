// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uk.jj.blocker.R

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal), Font(R.font.manrope_medium, FontWeight.Medium), Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold), Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/** Midnight blue and ice, with violet as the quiet second colour. Red is only ever used for calls that were stopped. */
@Immutable
data class Palette(
    val dark: Boolean, val bg: Color, val bgDeep: Color, val surface: Color, val solid: Color, val border: Color,
    val text: Color, val muted: Color, val faint: Color, val ice: Color, val iceDeep: Color, val peri: Color, val onIce: Color,
    val danger: Color, val warn: Color, val glowA: Color, val glowB: Color, val bar: Color,
) { val accent: Brush get() = Brush.linearGradient(listOf(ice, iceDeep)) }

val DarkPalette = Palette(
    dark = true, bg = Color(0xFF0B1534), bgDeep = Color(0xFF050918), surface = Color(0x12FFFFFF), solid = Color(0xFF131E44), border = Color(0x1FFFFFFF),
    text = Color(0xFFEEF5FF), muted = Color(0xFFA5B6D9), faint = Color(0xFF8395BE), ice = Color(0xFF9BE4FF), iceDeep = Color(0xFF4DB4F7), peri = Color(0xFFA79BFF), onIce = Color(0xFF04192B),
    danger = Color(0xFFFF7F8E), warn = Color(0xFFFFC877), glowA = Color(0x384DB4F7), glowB = Color(0x336C5BFF), bar = Color(0xFF080F28),
)
val BlackPalette = DarkPalette.copy(bg = Color.Black, bgDeep = Color.Black, surface = Color(0x14FFFFFF), solid = Color(0xFF0E1322), glowA = Color(0x1F4DB4F7), glowB = Color(0x176C5BFF), bar = Color.Black)
val LightPalette = Palette(
    dark = false, bg = Color(0xFFF4F8FE), bgDeep = Color(0xFFE4EDFA), surface = Color(0xFFFFFFFF), solid = Color(0xFFFFFFFF), border = Color(0x1A0B1B45),
    text = Color(0xFF0B1B45), muted = Color(0xFF485A85), faint = Color(0xFF5B6B94), ice = Color(0xFF0A6FB8), iceDeep = Color(0xFF0B5AA5), peri = Color(0xFF5546C4), onIce = Color.White,
    danger = Color(0xFFBE2B45), warn = Color(0xFF8A5200), glowA = Color(0x334DB4F7), glowB = Color(0x1F6C5BFF), bar = Color(0xFFFFFFFF),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val P: Palette @Composable get() = LocalPalette.current

private fun type(p: Palette): Typography {
    fun s(w: FontWeight, size: Int, line: Int, c: Color, spacing: Double = 0.0) = TextStyle(fontFamily = Manrope, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp, color = c)
    return Typography(
        displaySmall = s(FontWeight.ExtraBold, 34, 40, p.text, -0.6), headlineMedium = s(FontWeight.ExtraBold, 28, 34, p.text, -0.5), headlineSmall = s(FontWeight.Bold, 22, 28, p.text, -0.3),
        titleLarge = s(FontWeight.Bold, 19, 25, p.text, -0.1), titleMedium = s(FontWeight.SemiBold, 16, 22, p.text), titleSmall = s(FontWeight.SemiBold, 14, 19, p.text),
        bodyLarge = s(FontWeight.Medium, 16, 24, p.text), bodyMedium = s(FontWeight.Medium, 14, 21, p.muted), bodySmall = s(FontWeight.Medium, 13, 18, p.muted),
        labelLarge = s(FontWeight.Bold, 15, 20, p.text, 0.1), labelMedium = s(FontWeight.SemiBold, 12, 16, p.text, 0.1), labelSmall = s(FontWeight.Bold, 11, 14, p.faint, 1.1),
    )
}

@Composable
fun BlockerTheme(dark: Boolean, black: Boolean = false, content: @Composable () -> Unit) {
    val p = if (!dark) LightPalette else if (black) BlackPalette else DarkPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.ice, onPrimary = p.onIce, secondary = p.peri, background = p.bg, onBackground = p.text, surface = p.solid, onSurface = p.text, surfaceVariant = p.solid, onSurfaceVariant = p.muted,
        outline = p.border, error = p.danger, surfaceContainer = p.solid, surfaceContainerHigh = p.solid, surfaceContainerHighest = p.solid, surfaceContainerLow = p.solid,
    )
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colorScheme = scheme, typography = type(p), content = content) }
}

/** The app's background: midnight blue with an ice and a violet glow. */
@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = P
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bg, p.bgDeep))).drawBehind {
        fun glow(c: Color, x: Float, y: Float, r: Float) { val o = Offset(size.width * x, size.height * y); val rad = size.maxDimension * r; drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), o, rad), rad, o) }
        glow(p.glowB, 0.95f, 0.02f, 0.55f); glow(p.glowA, 0.0f, 0.42f, 0.5f)
    }, content = content)
}
