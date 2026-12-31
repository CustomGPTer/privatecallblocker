// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.guide

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.blocker.R
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.opening.*
import uk.jj.blocker.ui.icon
import uk.jj.blocker.ui.s
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P
import kotlin.math.abs
import kotlin.math.min

// Little moving pictures for the guide. Each is drawn from one clock, [t], that runs from 0 to 1 and starts again.
// Every number shown is from the ranges Ofcom keeps for TV and films, so none of them can belong to anyone.

private val Frame = RoundedCornerShape(26.dp)

/** Draws something slightly smaller when it's taller than the space for it, as a long translation can make it. */
private fun Modifier.shrinkToFit() = layout { m, c -> val x = m.measure(c.copy(maxHeight = Constraints.Infinity)); val k = if (c.hasBoundedHeight && x.height > c.maxHeight) c.maxHeight / x.height.toFloat() else 1f; val h = (x.height * k).toInt()
    layout(x.width, h) { x.placeWithLayer(0, (h - x.height) / 2) { scaleX = k; scaleY = k } } }

@Composable
private fun Mini(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) { val p = P
    Column(modifier.shrinkToFit().widthIn(max = 320.dp).fillMaxWidth().clip(Frame).background(if (p.dark) p.solid.copy(alpha = 0.92f) else p.solid).border(1.dp, p.border, Frame).padding(18.dp), content = content) }

/** A finger's touch: a soft circle that lands, presses and lifts. */
@Composable
private fun BoxScope.Touch(t: Float, at: Float) { val f = ramp(t, at - 0.07f, at + 0.09f); if (f <= 0f || f >= 1f) return
    val a = 1f - abs(f - 0.5f) * 2f; Box(Modifier.align(Alignment.Center).size(46.dp).scale(1.5f - 0.5f * a).alpha(0.55f * a).background(P.text, CircleShape)) }

@Composable
private fun MiniButton(text: String, t: Float, press: Float, tint: Color, fill: Boolean, modifier: Modifier = Modifier) { val p = P
    val down = 1f - 0.05f * (1f - (abs(ramp(t, press - 0.06f, press + 0.06f) - 0.5f) * 2f))
    Box(modifier.scale(down).heightIn(min = 46.dp).clip(RoundedCornerShape(15.dp)).background(if (fill) tint else tint.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (fill) (if (p.dark) Color(0xFF2A0610) else Color.White) else tint, textAlign = TextAlign.Center); Touch(t, press) } }

/** Callers arriving and breaking on the ring, over and over. */
@Composable
fun WelcomeDemo(t: Float) { val p = P
    Canvas(Modifier.fillMaxSize()) { val c = Offset(size.width / 2, size.height / 2); val r = min(size.width, size.height) * 0.29f; val glow = min(size.width, size.height) * 0.5f; val u = 1.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(p.iceDeep.copy(alpha = 0.30f), Color.Transparent), c, glow), glow, c)
        val hole = Path().apply { addOval(Rect(c, r)) }; val hits = listOf(200f to 0f, -28f to 0.34f, 128f to 0.67f)
        clipPath(hole, ClipOp.Difference) { hits.forEach { (a, off) -> val f = ((t + off) % 1f); wave(p, at(c, a * DEG, size.width * 0.62f), c, r, f * 2.6f, 3f * u, 0.9f) } }
        guardRing(p, c, r, 8f * u, turn = t)
        hits.forEach { (a, off) -> val f = (t + off) % 1f; val k = ramp(f, 0.385f, 0.70f); if (k in 0.001f..0.999f) for (i in 0 until 26) { val g = ((i * 37) % 26) / 26f - 0.5f; val far = 0.10f + ((i * 53) % 26) / 26f * 0.6f
            drawCircle(lerp(p.danger, p.ice, k), (1.1f + (i % 4) * 0.5f) * u, at(c, (a + g * 74f) * DEG, r * (1.05f + far * out(k))), alpha = (1f - k) * 0.95f) } }
        handset(c, r * 1.10f, Brush.linearGradient(listOf(p.text, lerp(p.text, p.ice, 0.55f)), c - Offset(r, r), c + Offset(r, r)))
    } }

private const val SAMPLE = "0161 496 0127"

/** Typing a number and blocking it. */
@Composable
fun AddDemo(t: Float) { val p = P; val typed = SAMPLE.take((ramp(t, 0.06f, 0.42f) * SAMPLE.length).toInt()); val done = out(ramp(t, 0.62f, 0.72f)) * (1f - ramp(t, 0.96f, 1f))
    Mini { Text(s(R.string.add_title), style = MaterialTheme.typography.titleSmall, color = p.muted)
        Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.ice.copy(alpha = 0.08f)).border(1.5.dp, lerp(p.ice, p.danger, done).copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(16.dp)) {
            InShape { Row(verticalAlignment = Alignment.CenterVertically) { Text(typed.ifEmpty { " " }, fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp, color = p.text, maxLines = 1); if (t < 0.5f && (t * 24).toInt() % 2 == 0) Box(Modifier.padding(start = 2.dp).size(2.dp, 24.dp).background(p.ice)) } } }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MiniButton(s(R.string.block), t, 0.56f, p.danger, true, Modifier.fillMaxWidth().alpha(1f - done))
            Row(Modifier.alpha(done).scale(0.85f + 0.15f * done), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Block, null, tint = p.danger, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(9.dp)); Text(s(R.string.g_add_done), style = MaterialTheme.typography.titleMedium, color = p.danger) }
        }
    } }

/** A nuisance call ends, and the card slides up. */
@Composable
fun AfterDemo(t: Float) { val p = P; val up = out(ramp(t, 0.20f, 0.36f)) * (1f - ramp(t, 0.95f, 1f)); val done = out(ramp(t, 0.62f, 0.72f))
    Box(Modifier.widthIn(max = 280.dp).fillMaxWidth().fillMaxHeight().clip(RoundedCornerShape(34.dp)).background(Brush.verticalGradient(listOf(if (p.dark) Color(0xFF0A1128) else Color(0xFFDCE7F8), if (p.dark) Color(0xFF070C1D) else Color(0xFFCBDAF1)))).border(1.5.dp, p.border, RoundedCornerShape(34.dp))) {
        Column(Modifier.fillMaxWidth().padding(top = 30.dp).alpha(1f - 0.55f * up), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(46.dp).background(p.muted.copy(alpha = 0.25f), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.CallEnd, null, tint = p.danger, modifier = Modifier.size(22.dp)) }
            Text(s(R.string.g_after_ended), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)); Text(SAMPLE, style = MaterialTheme.typography.bodySmall) }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { translationY = size.height * (1f - up) }.clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(p.solid).padding(16.dp)) {
            Text(SAMPLE, style = MaterialTheme.typography.titleLarge); Text(s(R.string.g_after_place), style = MaterialTheme.typography.bodySmall)
            Box(Modifier.padding(top = 12.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(Modifier.alpha(1f - done), verticalArrangement = Arrangement.spacedBy(8.dp)) { MiniButton(s(R.string.block), t, 0.55f, p.danger, true, Modifier.fillMaxWidth()); MiniButton(s(R.string.always_allow), 0f, 1f, p.ice, false, Modifier.fillMaxWidth()) }
                Row(Modifier.alpha(done).scale(0.85f + 0.15f * done), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Block, null, tint = p.danger, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(9.dp)); Text(s(R.string.g_after_done), style = MaterialTheme.typography.titleSmall, color = p.danger) }
            }
        }
    } }

@Composable
private fun MiniSwitch(f: Float) { val p = P; Box(Modifier.size(44.dp, 26.dp).clip(CircleShape).background(lerp(p.faint.copy(alpha = 0.25f), p.ice, f)).padding(3.dp)) { Box(Modifier.offset(x = 18.dp * f).size(20.dp).background(lerp(p.muted, p.onIce, f), CircleShape)) } }

/** The optional extras, with two of them being switched on. */
@Composable
fun ExtrasDemo(t: Float) { val p = P
    Mini { @Composable fun line(icon: ImageVector, text: Int, at: Float?) = Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { val on = if (at == null) 0f else inOut(ramp(t, at, at + 0.05f)) * (1f - ramp(t, 0.95f, 1f))
            IconTile(icon, lerp(p.faint, p.ice, on), 38.dp); Spacer(Modifier.width(12.dp)); Text(s(text), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)); Spacer(Modifier.width(10.dp)); Box { MiniSwitch(on); if (at != null) Touch(t, at) } }
        line(Icons.Rounded.VisibilityOff, R.string.r_withheld, 0.26f); line(Icons.Rounded.Public, R.string.r_foreign, null); line(uk.jj.blocker.data.Rule.PREMIUM.icon(), R.string.r_premium, 0.54f); line(Icons.Rounded.GppBad, R.string.r_fake, null)
    } }

/** People who always get through, and the button for when you're expecting a call. */
@Composable
fun SafeDemo(t: Float) { val p = P
    Mini { @Composable fun line(text: Int, at: Float) = Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { val on = spring(ramp(t, at, at + 0.10f)); IconTile(Icons.Rounded.Call, p.ice, 38.dp); Spacer(Modifier.width(12.dp)); Text(s(text), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)); Icon(Icons.Rounded.CheckCircle, null, tint = p.ice, modifier = Modifier.size(26.dp).scale(on)) }
        line(R.string.g_safe_1, 0.12f); line(R.string.g_safe_2, 0.26f)
        val on = inOut(ramp(t, 0.52f, 0.60f)) * (1f - ramp(t, 0.96f, 1f))
        Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(lerp(p.surface, p.peri.copy(alpha = 0.22f), on)).border(1.dp, lerp(p.border, p.peri.copy(alpha = 0.6f), on), RoundedCornerShape(18.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.HourglassTop, null, tint = p.peri, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = 180f * on }); Spacer(Modifier.width(12.dp)); Box(Modifier.weight(1f)) { Text(s(R.string.wait_title), style = MaterialTheme.typography.titleSmall); Touch(t, 0.52f) }; Text(s(R.string.wait_hour), style = MaterialTheme.typography.labelMedium, color = p.peri, modifier = Modifier.alpha(on)) }
    } }

/** Everything stays inside the ring. */
@Composable
fun PrivateDemo(t: Float) { val p = P
    Canvas(Modifier.fillMaxSize()) { val c = Offset(size.width / 2, size.height / 2); val r = min(size.width, size.height) * 0.36f; val glow = min(size.width, size.height) * 0.5f; val u = 1.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(p.iceDeep.copy(alpha = 0.26f), Color.Transparent), c, glow), glow, c); guardRing(p, c, r, 7f * u, turn = t)
        // Dots drift outwards, touch the ring and turn back. Not one of them leaves.
        for (i in 0 until 18) { val a = i * 137.5f; val f = (t * 2 + i / 18f) % 1f; val go = if (f < 0.5f) inOut(f * 2) else inOut((1f - f) * 2); drawCircle(lerp(p.ice, p.peri, (i % 5) / 5f), (1.8f + i % 3) * u, at(c, a * DEG, r * (0.50f + 0.41f * go)), alpha = 0.35f + 0.6f * go)
            val touch = 1f - ramp(abs(f - 0.5f), 0f, 0.09f); if (touch > 0f) drawCircle(p.ice, 9f * u * (1.4f - touch), at(c, a * DEG, r), alpha = 0.30f * touch) } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Lock, null, tint = p.text, modifier = Modifier.size(54.dp)) } }
