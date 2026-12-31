// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.simple

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.call.DangerButton
import uk.jj.blocker.call.Phone
import uk.jj.blocker.call.ScreenService
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.home.*
import uk.jj.blocker.ui.theme.P

/** Makes every word about a fifth bigger than the phone's own text size, up to twice the usual size. */
@Composable
fun Bigger(content: @Composable () -> Unit) { val d = LocalDensity.current; if (!Repo.state.simple) content() else CompositionLocalProvider(LocalDensity provides Density(d.density, maxOf(d.fontScale, minOf(maxOf(d.fontScale, 1f) * 1.2f, 2f))), content = content) }

/** The latest call that got through from someone the user hasn't decided about yet. */
fun undecided(s: AppState, now: Long) = s.calls.firstOrNull { it.act == null && it.number.isNotEmpty() && it.why in ScreenService.ASK && s.blocked.none { e -> e.covers(it.number) } && s.allowed.none { e -> e.covers(it.number) } }?.takeIf { now - it.at < 2 * 86_400_000L }

/** The whole app on one page, for anyone who finds the full one too busy. The extras and settings still work; they're just out of sight. */
@Composable
fun SimpleHome(nav: Nav) { val st = Repo.state; val p = P; val g = guarding(st); val turnOn = askRole(); val view = LocalView.current; val week = remember(st.calls, Now.ms / 60_000) { st.calls.count { it.act != null && Now.ms - it.at < 7 * 86_400_000L } }; val c = androidx.compose.ui.platform.LocalContext.current; val recent = remember(st.calls, st.blocked, st.allowed, Now.visits) { undecided(st, Now.ms)?.takeIf { Phone.name(c, it.number) == null } }
    Page(null) {
        GuardDial(g, week, loop(14_000).value, loop(3_400, 0.5f, true).value, Modifier.fillMaxWidth().padding(top = 8.dp).height(236.dp))
        Text(s(when (g) { Guarding.ON -> R.string.h_on; Guarding.OFF -> R.string.h_off; Guarding.NOT_SET -> R.string.h_not; Guarding.CANT -> R.string.no_calls }), style = MaterialTheme.typography.headlineMedium, color = if (g == Guarding.ON) p.text else p.warn, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
        if (g != Guarding.ON) Text(s(when (g) { Guarding.OFF -> R.string.h_off_b; Guarding.NOT_SET -> R.string.h_not_b; else -> R.string.no_calls_b }), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp).fillMaxWidth())
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (g == Guarding.NOT_SET || g == Guarding.OFF) Big(s(R.string.h_turn_on), Icons.Rounded.VerifiedUser) { if (g == Guarding.OFF) { Repo.update { it.copy(protect = true) }; view.thud() } else turnOn() }
            if (recent != null) GlassCard(tint = p.danger) { Text(s(R.string.h_last), style = MaterialTheme.typography.titleMedium, color = p.muted); Text(Numbers.pretty(recent.number), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 4.dp)); Text(whenSaid(recent.at), style = MaterialTheme.typography.bodyLarge, color = p.muted, modifier = Modifier.padding(bottom = 16.dp))
                DangerButton(s(R.string.simple_yes), Icons.Rounded.Block) { Repo.block(Entry(recent.number)); view.thud() }; Spacer(Modifier.height(12.dp)); SecondaryButton(s(R.string.always_allow), Modifier.heightIn(min = 64.dp), icon = Icons.Rounded.Check) { Repo.allow(Entry(recent.number)); view.tick() } }
            if (g == Guarding.ON || g == Guarding.CANT) Big(s(R.string.add_title), Icons.Rounded.Add) { nav.go("add:") } else Line(s(R.string.add_title), Icons.Rounded.Add) { nav.go("add:") }
            Line(s(R.string.simple_calls), Icons.Rounded.Call) { nav.go("scalls") }; Line(s(R.string.simple_numbers), Icons.Rounded.Block, p.danger, count(st.blocked.size.toLong())) { nav.go("snumbers") }; Line(s(R.string.simple_more), Icons.AutoMirrored.Rounded.HelpOutline, p.peri) { nav.go("smore") }
        }
    } }

@Composable private fun Big(text: String, icon: ImageVector, onClick: () -> Unit) = PrimaryButton(text, Modifier.heightIn(min = 78.dp), icon = icon, big = true, onClick = onClick)
@Composable private fun Line(text: String, icon: ImageVector, tint: Color = P.ice, end: String? = null, onClick: () -> Unit) = GlassCard(padding = 16.dp, onClick = onClick) { Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) { IconTile(icon, tint, 46.dp); Spacer(Modifier.width(16.dp)); Words(text, MaterialTheme.typography.titleLarge, Modifier.weight(1f)); if (end != null) Text(end, style = MaterialTheme.typography.titleLarge, color = P.muted, modifier = Modifier.padding(horizontal = 8.dp)); Chevron() } }

/** Each caller once, newest first, with one clear button. */
@Composable
fun SimpleCalls(nav: Nav) { val st = Repo.state; val p = P; val view = LocalView.current; val calls = remember(st.calls) { st.calls.filter { it.number.isNotEmpty() }.distinctBy { it.number }.take(40) }
    ListPage(s(R.string.simple_calls), nav::back) {
        if (calls.isEmpty()) item("none") { Empty(Icons.Rounded.CallReceived, s(R.string.calls_none), s(R.string.calls_none_b)) }
        items(calls, { it.number }) { r -> val stop = st.blocked.any { it.covers(r.number) }; val pass = st.allowed.any { it.covers(r.number) }
            GlassCard(Modifier.padding(top = 12.dp)) { Text(st.entry(r.number)?.label?.ifBlank { null } ?: Numbers.pretty(r.number), style = MaterialTheme.typography.titleLarge); Text(whenSaid(r.at), style = MaterialTheme.typography.bodyLarge, color = p.muted, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
                if (stop) Pill(s(R.string.is_blocked), p.danger, Icons.Rounded.Block) else if (pass) Pill(s(R.string.is_allowed), p.ice, Icons.Rounded.Check) else if (Numbers.emergency(r.number)) Pill(s(R.string.why_emergency)) else DangerButton(s(R.string.block), Icons.Rounded.Block) { Repo.block(Entry(r.number)); view.thud() } } }
    } }

@Composable
fun SimpleNumbers(nav: Nav) { val st = Repo.state; val p = P; val view = LocalView.current; var ask by remember { mutableStateOf<Entry?>(null) }
    ListPage(s(R.string.simple_numbers), nav::back) {
        if (st.blocked.isEmpty()) item("none") { Empty(Icons.Rounded.Block, s(R.string.blocked_none), s(R.string.blocked_none_b)) }
        items(st.blocked, { it.id }) { e -> val t = title(e); GlassCard(Modifier.padding(top = 12.dp).animateItem()) { Text(e.label.ifBlank { t }, style = MaterialTheme.typography.titleLarge); if (e.label.isNotBlank()) Text(t, style = MaterialTheme.typography.bodyLarge, color = p.muted); Spacer(Modifier.height(14.dp)); SecondaryButton(s(R.string.unblock), Modifier.heightIn(min = 62.dp), icon = Icons.Rounded.LockOpen) { ask = e } } }
    }
    ask?.let { e -> Confirm(s(R.string.simple_unblock_q), title(e) + "\n\n" + s(R.string.simple_unblock_b), s(R.string.unblock), { ask = null }) { Repo.remove(e.id); view.tick(); ask = null } } }

@Composable
fun SimpleMore(nav: Nav) { val st = Repo.state; val p = P
    Page(s(R.string.simple_more), nav::back) { Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (Phone.held) GlassCard(padding = 12.dp) { SwitchRow(s(R.string.set_protect), s(if (st.protect) R.string.set_protect_on else R.string.set_protect_off), st.protect, Icons.Rounded.VerifiedUser, if (st.protect) p.ice else p.warn) { on -> Repo.update { it.copy(protect = on) } } }
        if (st.rulesOn > 0) GlassCard(padding = 12.dp) { RowItem(Icons.Rounded.Tune, s(R.string.simple_extras), s(R.string.simple_extras_b), p.peri) }
        Line(s(R.string.help), Icons.AutoMirrored.Rounded.HelpOutline) { nav.go("help") }
        GlassCard(padding = 12.dp) { RowItem(Icons.Rounded.OpenInFull, s(R.string.simple_leave), s(R.string.simple_leave_sub), p.peri, onClick = { nav.stack.clear(); Repo.update { it.copy(simple = false) } }) }
    } } }
