// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.opening

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import uk.jj.blocker.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal fun ramp(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
internal fun out(f: Float) = 1f - (1f - f).pow(3)
internal fun inOut(f: Float) = if (f < 0.5f) 4 * f * f * f else 1 - (-2 * f + 2).pow(3) / 2
/** Runs slightly past the end and settles back. */
internal fun spring(f: Float): Float { val c = 1.70158f; return if (f <= 0f) 0f else if (f >= 1f) 1f else 1 + (c + 1) * (f - 1).pow(3) + c * (f - 1).pow(2) }
internal fun at(c: Offset, angle: Float, r: Float) = Offset(c.x + cos(angle) * r, c.y + sin(angle) * r)
internal const val DEG = (PI / 180).toFloat()

private val HANDSET: Path by lazy { PathParser().parsePathString("M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z").toPath() }

fun DrawScope.handset(c: Offset, s: Float, brush: Brush, alpha: Float = 1f) = translate(c.x - s / 2, c.y - s / 2) { scale(s / 24f, Offset.Zero) { drawPath(HANDSET, brush, alpha) } }

fun ringBrush(p: Palette, c: Offset) = Brush.sweepGradient(listOf(p.ice, p.iceDeep, p.peri, p.iceDeep, p.ice), c)

/** The glowing ring itself. [sweep] draws it on, from 0 to 1. */
fun DrawScope.guardRing(p: Palette, c: Offset, r: Float, width: Float, sweep: Float = 1f, turn: Float = 0f, glow: Float = 1f) {
    if (sweep <= 0f) return
    val box = Offset(c.x - r, c.y - r); val size = Size(r * 2, r * 2)
    rotate(turn * 360f - 90f, c) { val b = ringBrush(p, c)
        fun arc(w: Float, a: Float) = if (sweep >= 1f) drawCircle(b, r, c, a, Stroke(w)) else drawArc(b, 0f, 360f * sweep, false, box, size, a, Stroke(w, cap = StrokeCap.Round))
        if (glow > 0f) for (i in 1..9) arc(width * (1f + i * 0.62f), 0.030f * glow)
        arc(width, 1f)
    }
}

/** The app's mark: a handset, safe inside the ring, with a caller's wave breaking up outside it. */
fun DrawScope.mark(p: Palette, c: Offset, s: Float, f: Float = 1f) {
    val r = s * 0.36f; val k = out(ramp(f, 0f, 0.7f))
    guardRing(p, c, r, s * 0.062f, k, glow = 0.8f)
    val h = spring(ramp(f, 0.35f, 0.95f)); if (h > 0f) handset(c, r * 1.12f * h, Brush.linearGradient(listOf(p.text, lerp(p.text, p.ice, 0.55f)), c - Offset(r, r), c + Offset(r, r)))
    val w = ramp(f, 0.6f, 1f)
    listOf(-38f, -14f, 10f).forEachIndexed { i, a -> drawCircle(p.danger, s * (0.020f - i * 0.003f), at(c, a * DEG, r + s * (0.105f + i * 0.012f)), alpha = w * (0.95f - i * 0.2f)) }
    listOf(-27f, -2f).forEachIndexed { i, a -> drawCircle(p.danger, s * 0.012f, at(c, a * DEG, r + s * (0.15f - i * 0.02f)), alpha = w * 0.55f) }
}

/** A caller's wave, travelling from [from] towards the ring and stopping dead when it gets there. [f] runs from 0 to about 1.4. */
fun DrawScope.wave(p: Palette, from: Offset, c: Offset, r: Float, f: Float, width: Float, strength: Float = 1f, spread: Float = 74f) {
    val d = (c - from).getDistance(); val reach = d - r; val toward = kotlin.math.atan2(c.y - from.y, c.x - from.x) / DEG
    for (i in 0 until 5) { val g = f - i * 0.13f; if (g <= 0f) continue; val rad = reach * g; if (rad > reach + r * 0.5f) continue
        val dying = 1f - ramp(rad, reach, reach + r * 0.45f); val a = strength * dying * ramp(g, 0f, 0.18f) * (0.85f - i * 0.13f); if (a <= 0f) continue
        val tint = lerp(p.danger, p.peri, ramp(g, 0.35f, 1f) * 0.75f); val half = spread / 2 / 360f; val clear = tint.copy(alpha = 0f)
        // Drawn facing right and then turned, so the fade towards each end always lines up.
        rotate(toward, from) { drawArc(Brush.sweepGradient(0f to tint, half * 0.35f to tint, half to clear, 1f - half to clear, 1f - half * 0.35f to tint, 1f to tint, center = from), -spread / 2, spread, false, Offset(from.x - rad, from.y - rad), Size(rad * 2, rad * 2), a, Stroke(width * (1f - i * 0.11f))) } }
}

/** A dashed, unlit ring for when nothing is being blocked. */
fun DrawScope.idleRing(colour: Color, c: Offset, r: Float, width: Float, turn: Float = 0f) = rotate(turn * 360f, c) { val dash = (2 * PI * r / 36).toFloat()
    drawCircle(colour.copy(alpha = 0.16f), r, c, style = Stroke(width * 2.4f)); drawCircle(colour, r, c, 0.85f, Stroke(width, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash * 0.35f, dash * 0.65f)))) }
