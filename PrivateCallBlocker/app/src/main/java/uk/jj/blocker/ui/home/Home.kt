// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.Tab
import uk.jj.blocker.call.Phone
import uk.jj.blocker.call.ScreenService
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.calls.CallRow
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.opening.*
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P

enum class Guarding { ON, OFF, NOT_SET, CANT }
fun guarding(s: AppState) = if (!Phone.able) Guarding.CANT else if (!Phone.held) Guarding.NOT_SET else if (s.protect) Guarding.ON else Guarding.OFF

/** Opens Android's own "make this your call screening app" question. Once someone has said no twice Android stops asking, so its settings page is opened instead. */
@Composable
fun askRole(onYes: () -> Unit = {}): () -> Unit { val c = LocalContext.current; val v = LocalView.current; var at by remember { mutableLongStateOf(0) }; val go = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { Phone.refresh(c); if (Phone.held) { Repo.update { s -> s.copy(protect = true) }; v.thud(); onYes() } else if (android.os.SystemClock.elapsedRealtime() - at < 1_200) c.go(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
    return { at = android.os.SystemClock.elapsedRealtime(); Phone.askRole(c)?.let(go::launch) } }

@Composable
fun HomeTab(nav: Nav) {
    val st = Repo.state; val p = P; val g = guarding(st); val turnOn = askRole(); val view = LocalView.current; val week = remember(st.calls, Now.ms / 60_000) { st.calls.count { it.act != null && Now.ms - it.at < 7 * 86_400_000L } }
    // The newest call that got through from a number the user hasn't decided about yet.
    val c = LocalContext.current; val recent = remember(st.calls, st.blocked, st.allowed, Now.visits) { uk.jj.blocker.ui.simple.undecided(st, Now.ms)?.takeIf { Phone.name(c, it.number) == null } }
    Page(null) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(34.dp)) { mark(p, Offset(size.width / 2, size.height / 2), size.width * 1.15f) }; Spacer(Modifier.width(10.dp)); Text(s(R.string.app_name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
            IconButton({ nav.go("help") }) { Icon(Icons.AutoMirrored.Rounded.HelpOutline, s(R.string.help), tint = p.muted) }
        }
        GuardDial(g, week, loop(14_000).value, loop(3_400, 0.5f, true).value, Modifier.fillMaxWidth().height(286.dp))
        Text(s(when (g) { Guarding.ON -> R.string.h_on; Guarding.OFF -> R.string.h_off; Guarding.NOT_SET -> R.string.h_not; Guarding.CANT -> R.string.no_calls }), style = MaterialTheme.typography.headlineSmall, color = if (g == Guarding.ON) p.text else p.warn, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(when (g) { Guarding.ON -> summary(st); Guarding.OFF -> s(R.string.h_off_b); Guarding.NOT_SET -> s(R.string.h_not_b); Guarding.CANT -> s(R.string.no_calls_b) }, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp).fillMaxWidth())
        if (g == Guarding.NOT_SET || g == Guarding.OFF) { PrimaryButton(s(R.string.h_turn_on), Modifier.padding(bottom = 10.dp), icon = Icons.Rounded.VerifiedUser) { if (g == Guarding.OFF) { Repo.update { it.copy(protect = true) }; view.thud() } else turnOn() }; SecondaryButton(s(R.string.add_title), icon = Icons.Rounded.Add) { nav.go("add:") } }
        else PrimaryButton(s(R.string.add_title), icon = Icons.Rounded.Add) { nav.go("add:") }

        if (recent != null) { SectionLabel(s(R.string.h_last))
            GlassCard(tint = p.danger, onClick = { nav.number(recent.number) }) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconTile(Icons.Rounded.CallReceived, p.danger, 46.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(Numbers.pretty(recent.number), style = MaterialTheme.typography.titleLarge); Text(s(R.string.dot, about(recent.number), whenSaid(recent.at)), style = MaterialTheme.typography.bodySmall) } }
                Spacer(Modifier.height(14.dp)); ButtonPair { SecondaryButton(s(R.string.block), icon = Icons.Rounded.Block, tint = p.danger) { Repo.block(Entry(recent.number)); view.thud() }; SecondaryButton(s(R.string.always_allow), icon = Icons.Rounded.Check) { Repo.allow(Entry(recent.number)); view.tick() } }
            } }

        Spacer(Modifier.height(16.dp)); Waiting()
        Row(Modifier.padding(top = 12.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.Block, count(st.blocked.size.toLong()), many(R.plurals.numbers_blocked, st.blocked.size), p.danger, Modifier.weight(1f).fillMaxHeight()) { nav.tab(Tab.BLOCKED) }
            Tile(Icons.Rounded.Tune, count(st.rulesOn.toLong()), many(R.plurals.extras_on, st.rulesOn), p.peri, Modifier.weight(1f).fillMaxHeight()) { nav.tab(Tab.RULES) }
        }
        val stopped = remember(st.calls) { st.calls.filter { it.act != null }.take(3) }
        if (stopped.isNotEmpty()) { SectionLabel(s(R.string.h_stopped)); GlassCard(padding = 8.dp) { stopped.forEach { CallRow(it, nav, date = true) } } }
    }
}

@Composable
private fun summary(st: AppState) = if (st.blocked.isEmpty() && st.rulesOn == 0) s(R.string.h_on_none) else if (st.rulesOn == 0) many(R.plurals.h_on_numbers, st.blocked.size) else s(R.string.h_on_both)

@Composable
private fun Tile(icon: androidx.compose.ui.graphics.vector.ImageVector, big: String, small: String, tint: Color, modifier: Modifier, onClick: () -> Unit) = GlassCard(modifier, padding = 16.dp, onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) { IconTile(icon, tint, 36.dp); Spacer(Modifier.width(12.dp)); InShape { Text(big, fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = P.text) } }
    Text(small, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }

/** "Expecting a call": lets everyone through for a while, except numbers the user has blocked themselves. */
@Composable
private fun Waiting() { val st = Repo.state; val p = P; val on = st.waiting(Now.ms); var pick by remember { mutableStateOf(false) }; val view = LocalView.current
    GlassCard(padding = 14.dp, tint = if (on) p.peri else null, onClick = { if (on) Repo.update { it.copy(waitingUntil = 0) } else pick = !pick }) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconTile(Icons.Rounded.HourglassTop, p.peri, 42.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(s(if (on) R.string.wait_on else R.string.wait_title), style = MaterialTheme.typography.titleMedium); Text(if (on) s(R.string.wait_until, whenSaid(st.waitingUntil)) else s(R.string.wait_sub), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
            if (on) Text(s(R.string.wait_stop), style = MaterialTheme.typography.labelLarge, color = p.peri, modifier = Modifier.padding(start = 8.dp)) }
        if (pick && !on) { val now = Now.ms; val tonight = day(now).plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(R.string.wait_hour to now + 3_600_000L, R.string.wait_day to tonight).forEach { (t, end) -> SecondaryButton(s(t), Modifier.weight(1f), tint = p.peri) { Now.tick(); Repo.update { it.copy(waitingUntil = if (t == R.string.wait_hour) Now.ms + 3_600_000L else end) }; pick = false; view.tick() } } } }
    } }

/** The living ring on the home page. Lit while it's guarding, dashed and dark while it isn't. */
@Composable
fun GuardDial(g: Guarding, week: Int, t: Float, breath: Float, modifier: Modifier = Modifier) { val p = P; val on = g == Guarding.ON; val label = if (on) many(R.plurals.stopped_week, week) else ""
    Box(modifier.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val c = Offset(size.width / 2, size.height / 2); val r = minOf(size.height * 0.355f, size.width * 0.30f); val u = 1.dp.toPx()
            if (on) {
                val halo = r * (1.85f + 0.12f * breath); drawCircle(Brush.radialGradient(listOf(p.iceDeep.copy(alpha = 0.24f + 0.10f * breath), Color.Transparent), c, halo), halo, c)
                // Now and then a caller tries, and gets nowhere.
                val hole = Path().apply { addOval(Rect(c, r)) }
                clipPath(hole, ClipOp.Difference) { listOf(196f to 0.08f, -24f to 0.58f).forEach { (a, start) -> wave(p, at(c, a * DEG, size.width * 0.58f), c, r, ramp(t, start, start + 0.20f) * 1.9f, 2.6f * u, 0.60f) } }
                listOf(196f to 0.08f, -24f to 0.58f).forEach { (a, start) -> val k = ramp(t, start + 0.105f, start + 0.24f); if (k in 0.001f..0.999f) for (i in 0 until 22) { val x = ((i * 37) % 22) / 22f - 0.5f; val far = 0.06f + ((i * 53) % 22) / 22f * 0.42f; drawCircle(androidx.compose.ui.graphics.lerp(p.danger, p.ice, k), (1f + (i % 3) * 0.55f) * u, at(c, (a + x * 70f) * DEG, r * (1.05f + far * out(k))), alpha = 1f - k) } }
                drawCircle(p.ice, r * 1.20f, c, 0.10f + 0.06f * breath, Stroke(1.2f * u))
                guardRing(p, c, r, 10f * u, turn = t, glow = 0.85f + 0.35f * breath)
            } else idleRing(if (g == Guarding.CANT) p.faint else p.warn, c, r, 5f * u, t * 0.6f)
        }
        InShape { Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (on) { Text(count(week.toLong()), fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = if (week > 999) 40.sp else 54.sp, lineHeight = 58.sp, letterSpacing = (-2).sp, color = p.text); Text(many(R.plurals.stopped_week_short, week), style = MaterialTheme.typography.labelMedium, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 124.dp)) }
            else Icon(if (g == Guarding.CANT) Icons.Rounded.PhoneDisabled else Icons.Rounded.PowerSettingsNew, null, tint = if (g == Guarding.CANT) p.faint else p.warn, modifier = Modifier.size(58.dp))
        } }
    } }
