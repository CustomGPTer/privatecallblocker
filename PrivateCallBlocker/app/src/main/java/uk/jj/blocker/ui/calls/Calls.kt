// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.call.text
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.theme.P

/** Every call from outside the contacts, newest first, each with the reason it was stopped or let through. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsTab(nav: Nav) {
    val st = Repo.state; var pick by rememberSaveable { mutableIntStateOf(0) }; val view = LocalView.current
    val calls = remember(st.calls, pick) { st.calls.filter { pick == 0 || (it.act != null) == (pick == 1) } }; val days = remember(calls) { calls.groupBy { day(it.at) } }
    ListPage(s(R.string.tab_calls)) {
        item("tip") { Tip("calls", s(R.string.tip_calls), s(R.string.tip_calls_b)) }
        item("pick") { Segments(listOf(s(R.string.calls_all), s(R.string.calls_stopped), s(R.string.calls_through)), pick) { pick = it } }
        if (calls.isEmpty()) item("none") { Empty(Icons.Rounded.CallReceived, s(if (pick == 1) R.string.calls_none_stopped else R.string.calls_none), s(if (st.keepDays > 0) R.string.calls_none_b else if (st.repeat) R.string.set_keep_0b else R.string.keep_0)) }
        days.forEach { (d, list) ->
            item("day$d") { SectionLabel(dayName(d)) }
            items(list, { "${it.at}-${it.number}" }) { r -> val can = r.number.isNotEmpty() && st.blocked.none { it.id == r.number } && !Numbers.emergency(r.number)
                Box(Modifier.padding(bottom = 8.dp)) { if (can) { val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { v -> if (v != SwipeToDismissBoxValue.Settled) { Repo.block(Entry(r.number)); view.thud() }; false }, positionalThreshold = { it * 0.35f })
                    SwipeToDismissBox(swipe, enableDismissFromStartToEnd = false, backgroundContent = { val p = P; Row(Modifier.fillMaxSize().clip(CardShape).background(p.danger.copy(alpha = 0.22f)).padding(end = 22.dp), Arrangement.End, Alignment.CenterVertically) { Text(s(R.string.block), style = MaterialTheme.typography.labelLarge, color = p.danger); Spacer(Modifier.width(8.dp)); Icon(Icons.Rounded.Block, null, tint = p.danger) } }) { GlassSolid { CallRow(r, nav) } } }
                else GlassSolid { CallRow(r, nav) } }
            }
        }
    }
}

/** A card with nothing showing through it, so what's under a swipe stays hidden until it's swiped. */
@Composable
private fun GlassSolid(content: @Composable () -> Unit) { val p = P; Box(Modifier.clip(CardShape).background(p.solid)) { GlassCard(padding = 5.dp) { content() } } }

@Composable
fun CallRow(r: CallRecord, nav: Nav?, date: Boolean = false, plain: Boolean = false) { val st = Repo.state; val p = P; val e = if (r.number.isEmpty()) null else st.entry(r.number); val label = e?.label?.ifBlank { null } ?: r.by.ifBlank { null }; val view = LocalView.current; val block = s(R.string.block)
    val undecided = r.act != Act.CUT && r.number.isNotEmpty() && nav != null && st.blocked.none { it.covers(r.number) } && st.allowed.none { it.covers(r.number) } && r.why != Why.EMERGENCY
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (nav != null && r.number.isNotEmpty()) Modifier.clickable(role = Role.Button) { nav.number(r.number) } else Modifier).semantics { if (undecided) customActions = listOf(CustomAccessibilityAction(block) { Repo.block(Entry(r.number)); true }) }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(r.act.icon(), r.act.colour(), 42.dp); Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(if (plain) (if (date) whenSaid(r.at) else clock(r.at)) else if (r.number.isEmpty()) s(R.string.withheld) else label ?: remember(r.number) { Numbers.pretty(r.number) }, style = MaterialTheme.typography.titleMedium)
            Text(s(r.why.text()), style = MaterialTheme.typography.bodySmall, color = if (r.act != null) r.act.colour() else p.muted, modifier = Modifier.padding(top = 1.dp))
            if (!plain) Text(if (r.number.isEmpty()) (if (date) whenSaid(r.at) else clock(r.at)) else s(R.string.dot, if (date) whenSaid(r.at) else clock(r.at), about(r.number)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 1.dp))
        }
        if (undecided) { Spacer(Modifier.width(8.dp)); val style = MaterialTheme.typography.labelLarge; val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val room = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.coerceAtMost(420) * androidx.compose.ui.platform.LocalDensity.current.density * 0.27f
            val m = Modifier.clip(RoundedCornerShape(14.dp)).background(p.danger.copy(alpha = 0.13f)).clickable(role = Role.Button) { Repo.block(Entry(r.number)); view.thud() }
            // A long word for "Block" in large text would leave no room for the call itself, so the sign stands in for it.
            if (remember(block, style, room) { measurer.measure(block, style).size.width } < room) Text(block, style = style, color = p.danger, modifier = m.padding(horizontal = 15.dp, vertical = 13.dp)) else Box(m.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Block, block, tint = p.danger, modifier = Modifier.size(24.dp)) } }
    } }
