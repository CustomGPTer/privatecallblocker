// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.opening

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.blocker.R
import uk.jj.blocker.ui.theme.Backdrop
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

const val OPENING_MS = 2300f

/** A nuisance call: the direction it comes from, and when it reaches the ring. */
private class Caller(val angle: Float, val hit: Float)
private val CALLERS = listOf(Caller(203f, 560f), Caller(-32f, 720f), Caller(118f, 880f))
private class Spark(val angle: Float, val push: Float, val drift: Float, val r: Float, val life: Float, val wait: Float)

/** True when the user has turned animations off on their phone. */
@Composable
fun stillPhone(): Boolean { val c = LocalContext.current; return remember { runCatching { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) } }

/** Three callers close in, hit the ring and break into dust. The handset lights up inside, safe, and the name appears. Tap to skip. */
@Composable
fun OpeningScreen(ready: Boolean, onFinished: () -> Unit) {
    val still = stillPhone(); val time = remember { Animatable(if (still) OPENING_MS else 0f) }
    var played by remember { mutableStateOf(false) }; val done by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) { if (still) delay(600) else { time.animateTo(OPENING_MS, tween(OPENING_MS.toInt(), easing = LinearEasing)); delay(220) }; played = true }
    LaunchedEffect(played, ready) { if (played && ready) done() }
    val label = stringResource(R.string.opening_description, stringResource(R.string.app_name))
    Backdrop(Modifier.clickable(remember { MutableInteractionSource() }, null) { played = true }) { OpeningCanvas({ time.value }, Modifier.fillMaxSize().semantics { contentDescription = label }) }
}

/** The drawing on its own, driven by [time] from 0 to [OPENING_MS]. */
@Composable
fun OpeningCanvas(time: () -> Float, modifier: Modifier = Modifier) {
    // One line each and no room to wrap, so these words stop growing at 1.3 times.
    val d = LocalDensity.current; val fit = Density(d.density, minOf(d.fontScale, 1.3f)); val fonts = LocalFontFamilyResolver.current; val direction = LocalLayoutDirection.current
    val p = P; val measurer = remember(fit, fonts, direction) { TextMeasurer(fonts, fit, direction, 16) }
    val name = stringResource(R.string.app_name); val tag = stringResource(R.string.tagline); val foot = stringResource(R.string.opening_footer)
    // A long name goes on two lines when there isn't the width for one.
    val big = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 49.sp, letterSpacing = (-1.2).sp, textAlign = TextAlign.Center)
    val one = remember(name, measurer) { measurer.measure(name, big) }; val two = remember(name, measurer) { measurer.measure(name.replaceFirst(' ', '\n'), big) }
    val tagText = remember(tag, measurer) { measurer.measure(tag, TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)) }
    val footText = remember(foot, measurer) { measurer.measure(foot, TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 2.2.sp)) }
    val dust = remember { Random(5).let { x -> List(70) { Triple(x.nextFloat(), x.nextFloat(), 0.4f + x.nextFloat() * 0.9f) } } }
    val sparks = remember { Random(9).let { x -> CALLERS.map { List(84) { val g = (x.nextFloat() + x.nextFloat() + x.nextFloat()) / 1.5f - 1f; Spark(g * 62f, 0.12f + x.nextFloat().pow(1.7f) * 0.95f, (x.nextFloat() - 0.5f) * 44f, 0.8f + x.nextFloat() * 1.7f, 460f + x.nextFloat() * 520f, x.nextFloat() * 130f) } } } }

    Canvas(modifier) {
        val t = time(); val w = size.width; val h = size.height; val word = if (one.size.width < w * 0.86f) one else two; val tall = h > w * 0.9f
        val r = min(w * 0.235f, h * (if (tall) 0.140f else 0.20f)); val words = word.size.height + tagText.size.height + 52.dp.toPx()
        val c = Offset(w / 2, (h - words) / 2 - (if (tall) r * 0.35f else 0f)); val u = 1.dp.toPx(); val far = maxOf(w, h) * 0.60f

        dust.forEach { (x, y, s) -> drawCircle(p.text, s * u, Offset(x * w, y * h), alpha = 0.20f * ramp(t, 0f, 500f) * s) }
        // Light behind the ring, brightening as it holds
        val lit = out(ramp(t, 160f, 760f)) * 0.20f + out(ramp(t, 1000f, 1400f)) * 0.16f
        drawCircle(Brush.radialGradient(listOf(p.iceDeep.copy(alpha = lit), Color.Transparent), c, r * 2.7f), r * 2.7f, c)

        // The callers. Nothing they send is ever drawn inside the ring.
        val inside = Path().apply { addOval(Rect(c, r)) }
        clipPath(inside, ClipOp.Difference) { CALLERS.forEach { k -> val from = at(c, k.angle * DEG, far); wave(p, from, c, r, ramp(t, k.hit - 620f, k.hit) + ramp(t, k.hit, k.hit + 520f) * 0.8f, 3.4f * u) } }
        // The one clean pulse outwards once it's all quiet
        val pulse = ramp(t, 1060f, 1800f); if (pulse in 0.001f..0.999f) drawCircle(p.ice, r * (1f + out(pulse) * 2.1f), c, 0.38f * (1f - pulse), Stroke(2.2f * u * (1.4f - pulse)))

        guardRing(p, c, r, 7.5f * u, out(ramp(t, 90f, 560f)), turn = t / 9000f, glow = 1f + 0.8f * CALLERS.maxOf { k -> if (t < k.hit) 0f else 1f - ramp(t, k.hit, k.hit + 420f) })
        CALLERS.forEachIndexed { i, k -> if (t < k.hit) return@forEachIndexed
            val hit = 1f - ramp(t, k.hit, k.hit + 460f); val spot = at(c, k.angle * DEG, r)
            if (hit > 0f) { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.75f * hit), p.ice.copy(alpha = 0.35f * hit), Color.Transparent), spot, r * 0.75f), r * 0.75f, spot)
                drawArc(Color.White, k.angle - 26f, 52f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), hit * 0.85f, Stroke(7.5f * u)) }
            sparks[i].forEach { s -> val f = ramp(t, k.hit + s.wait * 0.4f, k.hit + s.wait + s.life); if (f <= 0f || f >= 1f) return@forEach
                drawCircle(lerp(p.danger, p.ice, ramp(f, 0.1f, 0.75f)), s.r * u * (1.2f - 0.6f * f), at(c, (k.angle + s.angle * (0.55f + 0.45f * f) + s.drift * f * 0.4f) * DEG, r * (1.04f + s.push * out(f))), alpha = (1f - f).pow(1.3f)) }
        }
        val phone = spring(ramp(t, 960f, 1380f)); if (phone > 0f) handset(c, r * 1.10f * phone, Brush.linearGradient(listOf(p.text, lerp(p.text, p.ice, 0.55f)), c - Offset(r, r), c + Offset(r, r)), ramp(t, 960f, 1100f))

        // The name rises into place a letter at a time
        val pos = Offset((w - word.size.width) / 2f, c.y + r + 34.dp.toPx())
        val text = word.layoutInput.text.text; val step = 380f / text.length
        for (i in text.indices) { val f = out(ramp(t, 1180f + i * step, 1470f + i * step)); if (f <= 0f || text[i].isWhitespace()) continue; val b = word.getBoundingBox(i); val y = (1f - f) * 18.dp.toPx(); val first = i == 0 || text[i - 1] == '\n'; val last = i == text.lastIndex || text[i + 1] == '\n'
            clipRect(pos.x + b.left - (if (first) 8 * u else 0f), pos.y + y + b.top - u, pos.x + b.right + (if (last) 8 * u else 0f), pos.y + y + b.bottom + u) { drawText(word, p.text, pos + Offset(0f, y), alpha = f) } }
        val glint = ramp(t, 1660f, 2140f)
        if (glint in 0.01f..0.99f) { val x = w * (glint * 1.4f - 0.2f) - pos.x; drawText(word, Brush.linearGradient(0f to Color.Transparent, 0.5f to p.ice, 1f to Color.Transparent, start = Offset(x - 56.dp.toPx(), 0f), end = Offset(x + 56.dp.toPx(), 28.dp.toPx())), pos) }
        val said = out(ramp(t, 1560f, 1880f)); if (said > 0f) drawText(tagText, p.muted, Offset((w - tagText.size.width) / 2f, pos.y + word.size.height + 6.dp.toPx() + (1 - said) * 10.dp.toPx()), alpha = said)
        val end = ramp(t, 1700f, 2020f); if (end > 0f) drawText(footText, p.faint, Offset((w - footText.size.width) / 2f, h - footText.size.height - (if (tall) 56 else 26).dp.toPx()), alpha = end)
    }
}
