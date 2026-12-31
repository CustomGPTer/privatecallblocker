// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.rules

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.opening.at
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P

/** A time of day the way this phone writes it. Worked out on a day without a clock change. */
@Composable fun minuteName(m: Int): String = DateFormat.getTimeFormat(LocalContext.current).format(java.util.GregorianCalendar(2026, 0, 15, m / 60, m % 60).time)
@Composable fun hoursText(r: RuleSet): String = if (!r.timed) s(R.string.hours_all) else s(R.string.hours_span, minuteName(r.from), minuteName(r.to))

/** The hours one extra works. Kept on its own page, so nobody has to think about it unless they want to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoursScreen(rule: Rule, nav: Nav) { val r = Repo.state.rule(rule); val p = P; val view = LocalView.current; var pick by remember { mutableStateOf<Boolean?>(null) }
    fun set(f: Int, t: Int) = Repo.rule(rule) { it.copy(from = f, to = t) }
    Page(s(R.string.hours), nav::back) {
        Text(s(rule.title()), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 14.dp))
        Segments(listOf(s(R.string.hours_all), s(R.string.hours_some)), if (r.timed) 1 else 0) { i -> if (i == 0) set(-1, -1) else if (!r.timed) set(22 * 60, 7 * 60); view.tick() }
        val said = if (r.timed) s(R.string.hours_dial, minuteName(r.from), minuteName(r.to)) else s(R.string.hours_all)
        Box(Modifier.fillMaxWidth().height(268.dp).padding(top = 18.dp).semantics { contentDescription = said }, contentAlignment = Alignment.Center) { DayDial(r, minuteOf(Now.ms), Modifier.fillMaxSize())
            InShape { Text(if (!r.timed) s(R.string.hours_all) else if (r.from > r.to) s(R.string.hours_night, minuteName(r.from), minuteName(r.to)) else hoursText(r), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 128.dp)) } }
        if (r.timed) Row(Modifier.padding(top = 18.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeTile(sky(r.from), s(R.string.from), minuteName(r.from), Modifier.weight(1f).fillMaxHeight()) { pick = true }; TimeTile(sky(r.to), s(R.string.to), minuteName(r.to), Modifier.weight(1f).fillMaxHeight()) { pick = false } }
        Text(s(if (r.timed) R.string.hours_b else R.string.hours_b_all), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp, start = 12.dp, end = 12.dp))
    }
    pick?.let { first -> val m = if (first) r.from else r.to; val t = rememberTimePickerState(m / 60, m % 60, DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog({ pick = null }, { TextButton({ val n = t.hour * 60 + t.minute; if (first) set(n, r.to) else set(r.from, n); pick = null; view.tick() }, enabled = t.hour * 60 + t.minute != if (first) r.to else r.from) { Text(s(R.string.ok), style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton({ pick = null }) { Text(s(R.string.cancel), color = p.text, style = MaterialTheme.typography.labelLarge) } },
            title = { Text(s(if (first) R.string.from else R.string.to), style = MaterialTheme.typography.headlineSmall) }, containerColor = p.solid,
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeInput(t, colors = TimePickerDefaults.colors(timeSelectorSelectedContainerColor = p.ice.copy(alpha = 0.20f), timeSelectorUnselectedContainerColor = p.surface, timeSelectorSelectedContentColor = p.text, timeSelectorUnselectedContentColor = p.text,
                periodSelectorSelectedContainerColor = p.ice.copy(alpha = 0.20f), periodSelectorSelectedContentColor = p.text, periodSelectorUnselectedContentColor = p.muted, periodSelectorBorderColor = p.border)) } }) }
}

private fun sky(m: Int) = if (m in 7 * 60 until 19 * 60) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime

@Composable
private fun TimeTile(icon: ImageVector, label: String, time: String, modifier: Modifier, onClick: () -> Unit) = GlassCard(modifier, padding = 16.dp, onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = P.ice, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(label, style = MaterialTheme.typography.titleSmall, color = P.muted) }
    Text(time, fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 27.sp, lineHeight = 34.sp, color = P.text, modifier = Modifier.padding(top = 6.dp)) }

/** The whole day as a ring, midnight at the top. The lit part is when the extra works, and the small light is now. */
@Composable
fun DayDial(r: RuleSet, now: Int, modifier: Modifier) { val p = P
    Canvas(modifier) { val c = Offset(size.width / 2, size.height / 2); val rad = minOf(size.height, size.width) * 0.40f; val u = 1.dp.toPx(); val deg = (Math.PI / 180).toFloat()
        fun ang(m: Int) = m / 1440f * 360f - 90f
        drawCircle(Brush.radialGradient(listOf(p.iceDeep.copy(alpha = 0.16f), Color.Transparent), c, rad * 1.35f), rad * 1.35f, c)
        for (h in 0 until 24) { val big = h % 6 == 0; val a = ang(h * 60) * deg; drawLine(p.faint.copy(alpha = if (big) 0.85f else 0.35f), at(c, a, rad - (if (big) 27f else 23f) * u), at(c, a, rad - 17f * u), (if (big) 2f else 1.3f) * u, StrokeCap.Round) }
        drawCircle(p.faint.copy(alpha = 0.20f), rad, c, style = Stroke(12f * u))
        val from = if (r.timed) r.from else 0; val sweep = if (r.timed) ((r.to - r.from + 1440) % 1440) / 1440f * 360f else 360f; val box = Offset(c.x - rad, c.y - rad); val b = Brush.linearGradient(listOf(p.peri, p.iceDeep, p.ice), box, Offset(c.x + rad, c.y + rad))
        for (i in 1..5) drawArc(b, ang(from), sweep, false, box, Size(rad * 2, rad * 2), 0.045f, Stroke((12f + i * 6f) * u, cap = StrokeCap.Round)); drawArc(b, ang(from), sweep, false, box, Size(rad * 2, rad * 2), 1f, Stroke(12f * u, cap = StrokeCap.Round))
        at(c, ang(now) * deg, rad).let { drawCircle(if (p.dark) Color.White else p.solid, 5.2f * u, it); drawCircle(p.text, 5.2f * u, it, 0.9f, Stroke(1.6f * u)) } } }
