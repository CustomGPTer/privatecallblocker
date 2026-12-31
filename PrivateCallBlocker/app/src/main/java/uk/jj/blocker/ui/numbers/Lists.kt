// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.numbers

import android.Manifest
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.call.Phone
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.calls.CallRow
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.theme.P

/** The heart of the app: the numbers the user has chosen to block, and the ones that always get through. */
@Composable
fun BlockedTab(nav: Nav) {
    val st = Repo.state; val p = P; var side by rememberSaveable { mutableIntStateOf(0) }; var find by rememberSaveable { mutableStateOf("") }; val allow = side == 1; val all = if (allow) st.allowed else st.blocked
    val shown = remember(all, find) { if (find.isBlank()) all else { val d = find.filter { it.isDigit() }.trimStart('0'); all.filter { it.label.contains(find.trim(), true) || (d.isNotEmpty() && d in it.match) } } }
    ListPage(s(R.string.tab_blocked)) {
        item("tip") { Tip("blocked", s(R.string.tip_blocked), s(R.string.tip_blocked_b)) }
        item("side") { Segments(listOf(s(R.string.side_blocked), s(R.string.always_allow)), side) { side = it } }
        item("add") { Column(Modifier.padding(top = 12.dp, bottom = 6.dp)) { if (allow) SecondaryButton(s(R.string.allow_title), icon = Icons.Rounded.Add) { nav.go("allow:") } else PrimaryButton(s(R.string.add_title), icon = Icons.Rounded.Add) { nav.go("add:") } } }
        if (!allow && find.isBlank()) patterns(st).firstOrNull()?.let { x -> item("pattern${x.stem}") { PatternCard(x, Modifier.padding(vertical = 8.dp).animateItem()) } }
        // Still there while it's being used, or a short list could look empty with no way to see why.
        if (all.size > 5 || find.isNotEmpty()) item("find") { Field(find, { find = it }, s(R.string.find), Modifier.padding(vertical = 8.dp), KeyboardType.Text, last = true) }
        if (all.isEmpty()) item("none") { Empty(if (allow) Icons.Rounded.CheckCircle else Icons.Rounded.Block, s(if (allow) R.string.allowed_none else R.string.blocked_none), s(if (allow) R.string.allowed_none_b else R.string.blocked_none_b)) }
        else if (shown.isEmpty()) item("miss") { Text(s(R.string.find_none), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) }
        items(shown, { it.id }) { e -> EntryRow(e, allow, Modifier.animateItem()) { nav.go("entry:${e.id}") } }
    }
}

@Composable
private fun EntryRow(e: Entry, allow: Boolean, modifier: Modifier, onClick: () -> Unit) { val p = P; val tint = if (allow) p.ice else e.act.colour()
    GlassCard(modifier.padding(top = 8.dp), padding = 13.dp, onClick = onClick) { Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(if (e.range) Icons.Rounded.Dialpad else if (allow) Icons.Rounded.Check else e.act.icon(), tint, 44.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { val t = title(e); Text(e.label.ifBlank { t }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (e.label.isNotBlank()) t else if (e.range) s(R.string.any_of, count(remember(e.match) { Numbers.span(e.match) })) else about(e.match), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 1.dp)) }
        Spacer(Modifier.width(10.dp)); if (e.hits > 0) Pill(many(R.plurals.times, e.hits), tint) else Chevron()
    } } }

/** Everything about one number or range: what happens when it rings, its history, and every choice in one place. */
@Composable
fun NumberScreen(id: String, nav: Nav) {
    val st = Repo.state; val p = P; val c = LocalContext.current; val view = LocalView.current; val e = st.entry(id); val key = id.removeSuffix("*"); val range = id.endsWith("*"); val blocked = e != null && e in st.blocked; val allowed = e != null && !blocked
    val covering = remember(st.blocked, st.allowed, id) { if (e != null || range) null else decide(st.copy(protect = true, rules = emptyMap()), key, false, 0).entry?.takeIf { it in st.blocked } }; val passes = remember(st.blocked, st.allowed, id) { e == null && !range && covering == null && st.allowed.any { it.covers(key) } }; val name = remember(key, Phone.contacts) { if (range) null else Phone.name(c, key) }
    val history = remember(st.calls, id) { st.calls.filter { if (range) it.number.startsWith(key) else it.number == key } }; var rename by remember { mutableStateOf(false) }; val urgent = remember(key) { Numbers.emergency(key) }
    val ask = rememberAsk(Manifest.permission.READ_CONTACTS, { openAppSettings() })
    val tint = if (blocked) e!!.act.colour() else if (allowed) p.ice else p.muted
    Page(s(if (range) R.string.range else R.string.number), nav::back) {
        Column(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(if (blocked) e!!.act.icon() else if (allowed) Icons.Rounded.Check else Icons.Rounded.Call, tint, 72.dp); val number = if (range) remember(key) { Numbers.prettyRange(key) } else remember(key) { Numbers.pretty(key) }
            Text(e?.label?.ifBlank { null } ?: name ?: number, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp).semantics { heading() })
            if (!e?.label.isNullOrBlank() || name != null) Text(number, style = MaterialTheme.typography.titleMedium, color = p.muted, modifier = Modifier.padding(top = 4.dp))
            Text(if (range) s(R.string.any_of, count(remember(key) { Numbers.span(key) })) else about(key), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Pill(s(if (blocked) R.string.is_blocked else if (allowed || passes) R.string.is_allowed else if (covering != null) R.string.is_covered else R.string.is_neither), if (covering != null) p.danger else tint, if (blocked || covering != null) Icons.Rounded.Block else if (allowed || passes) Icons.Rounded.Check else null)
        }
        if (urgent) Text(s(R.string.add_emergency), style = MaterialTheme.typography.bodyMedium, color = p.warn, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (blocked) { SecondaryButton(s(R.string.unblock), icon = Icons.Rounded.LockOpen) { Repo.remove(id); view.tick(); if (range) nav.back() }; if (!range) SecondaryButton(s(R.string.always_allow), icon = Icons.Rounded.Check) { Repo.allow(Entry(key)); view.tick() } }
            else if (allowed) { if (!range) PrimaryButton(s(R.string.block_number), icon = Icons.Rounded.Block) { Repo.block(Entry(key)); view.thud() }; SecondaryButton(s(R.string.stop_allowing), icon = Icons.Rounded.Close) { Repo.remove(id); view.tick(); if (range) nav.back() } }
            else { PrimaryButton(s(R.string.block_number), icon = Icons.Rounded.Block) { Repo.block(Entry(key)); view.thud() }; SecondaryButton(s(R.string.always_allow), icon = Icons.Rounded.Check) { Repo.allow(Entry(key)); view.tick() } }
        }
        if (covering != null) GlassCard(Modifier.padding(top = 14.dp), padding = 10.dp) { RowItem(Icons.Rounded.Dialpad, s(R.string.covered_by), title(covering), p.danger, onClick = { nav.go("entry:${covering.id}") }) }
        if (blocked && !st.simple) { SectionLabel(s(R.string.on_ring)); Segments(listOf(s(R.string.act_cut), s(R.string.act_silent)), e!!.act.ordinal) { i -> Repo.change(id) { it.copy(act = Act.entries[i]) } }; Text(s(if (e.act == Act.CUT) R.string.act_cut_b else R.string.act_silent_b), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 9.dp)) }
        if (e != null) GlassCard(Modifier.padding(top = 14.dp), padding = 10.dp) { RowItem(Icons.Rounded.Edit, s(R.string.add_name), e.label.ifBlank { s(R.string.add_name_hint) }, onClick = { rename = true }) }
        if (blocked && !range && !Phone.contacts) GlassCard(Modifier.padding(top = 12.dp), tint = p.peri) { Text(s(R.string.saved_q), style = MaterialTheme.typography.titleSmall); Text(s(R.string.saved_b), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)); SecondaryButton(s(R.string.contacts_yes), tint = p.peri) { ask() } }
        if (!st.simple && !range && !allowed && covering == null && key.startsWith("+") && !urgent) { SectionLabel(s(R.string.more)); Neighbours(key) { Repo.block(it); view.thud(); nav.swap("entry:${it.id}") } }
        if (!st.simple && !range && name == null) GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.PersonAdd, s(R.string.save_contact), s(R.string.save_contact_sub), onClick = { c.go(Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE).putExtra(ContactsContract.Intents.Insert.PHONE, key)) }) }
        SectionLabel(s(R.string.history)); if (history.isEmpty()) Text(s(R.string.history_none), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp)) else GlassCard(padding = 8.dp) { history.take(30).forEach { CallRow(it, null, date = true, plain = !range) } }
    }
    if (rename && e != null) { var t by remember { mutableStateOf(e.label) }
        AlertDialog({ rename = false }, { TextButton({ Repo.change(id) { it.copy(label = t.trim()) }; rename = false }) { Text(s(R.string.save), color = p.ice, style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton({ rename = false }) { Text(s(R.string.cancel), color = p.text, style = MaterialTheme.typography.labelLarge) } }, title = { Text(s(R.string.add_name), style = MaterialTheme.typography.headlineSmall) }, text = { Field(t, { t = it.take(40) }, s(R.string.add_name_hint), last = true) }, containerColor = p.solid) }
}
