// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.rules

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.call.Phone
import uk.jj.blocker.call.text
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.theme.P

/** The optional extras. Everything here is off until it's switched on, and the user's own list always comes first. */
@Composable
fun RulesTab(nav: Nav) {
    val st = Repo.state; val p = P; val view = LocalView.current; var warn by remember { mutableStateOf(false) }
    Page(s(R.string.tab_rules)) {
        Text(s(R.string.rules_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 14.dp)); Tip("rules", s(R.string.tip_rules), s(R.string.tip_rules_b))
        Rule.entries.forEach { r -> val set = st.rule(r)
            GlassCard(Modifier.padding(bottom = 10.dp), padding = 10.dp, tint = if (set.on) p.ice else null) {
                SwitchRow(s(r.title()), s(r.sub()), set.on, r.icon(), if (set.on) p.ice else p.faint) { on -> if (on && r == Rule.UNKNOWN) warn = true else Repo.rule(r) { it.copy(on = on) }; view.tick() }
                AnimatedVisibility(set.on) { Column(Modifier.padding(horizontal = 6.dp).padding(bottom = 8.dp)) {
                    Segments(listOf(s(R.string.act_cut), s(R.string.act_silent)), set.act.ordinal, Modifier.padding(top = 4.dp)) { i -> Repo.rule(r) { it.copy(act = Act.entries[i]) } }
                    if (r == Rule.FOREIGN) RowItem(Icons.Rounded.Flag, s(R.string.countries), if (st.countries.isEmpty()) s(R.string.countries_none) else st.countries.map(::country).sorted().let { if (it.size > 3) it.take(3).joinToString(", ") + " +${count((it.size - 3).toLong())}" else it.joinToString(", ") }, onClick = { nav.go("countries") })
                    RowItem(Icons.Rounded.Schedule, s(R.string.hours), hoursText(set), onClick = { nav.go("hours:${r.name}") })
                    val listed = Issued.day; if (r == Rule.FAKE && listed != null && Numbers.home == "GB") Text(s(R.string.r_fake_note, longDate(listed)) + if (Issued.old(Now.ms)) ". " + s(R.string.r_fake_old) else ".", style = MaterialTheme.typography.bodySmall, color = if (Issued.old(Now.ms)) p.warn else p.muted, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
                    if (r == Rule.WITHHELD) Text(s(R.string.r_withheld_note), style = MaterialTheme.typography.bodySmall, color = p.warn, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
                } }
            } }
        SectionLabel(s(R.string.never_miss))
        GlassCard(padding = 10.dp) { SwitchRow(s(R.string.repeat), s(R.string.repeat_b), st.repeat, Icons.Rounded.Replay) { on -> Repo.update { it.copy(repeat = on) } }; SwitchRow(s(R.string.rang), s(R.string.rang_b), st.rang, Icons.Rounded.CallMade) { on -> Repo.update { it.copy(rang = on) } } }
        SectionLabel(s(R.string.not_sure)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.Science, s(R.string.test), s(R.string.test_sub), p.peri, onClick = { nav.go("test") }) }
    }
    if (warn) Confirm(s(R.string.unknown_q), s(R.string.unknown_b), s(R.string.unknown_yes), { warn = false }, p.warn) { Repo.rule(Rule.UNKNOWN) { it.copy(on = true) }; warn = false }
}

/** Type any number and see what would happen, and why, without waiting for it to ring. */
@Composable
fun TestScreen(nav: Nav) { val st = Repo.state; val p = P; val c = androidx.compose.ui.platform.LocalContext.current; var raw by rememberSaveable { mutableStateOf("") }; val key = remember(raw) { Numbers.key(raw) }
    Page(s(R.string.test), nav::back) {
        Text(s(R.string.test_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp))
        Field(raw, { raw = it.take(28) }, s(R.string.add_hint), type = KeyboardType.Phone, last = true)
        if (key.length >= 3) { val saved = remember(key, Phone.contacts) { Phone.name(c, key) != null }; val v = decide(if (st.protect) st else st.copy(protect = true), key, saved, Now.ms); val tint = v.act.colour()
            GlassCard(Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, tint = tint) { Row(verticalAlignment = Alignment.CenterVertically) { IconTile(v.act.icon(), tint, 52.dp); Spacer(Modifier.width(16.dp)); Column(Modifier.weight(1f)) { Text(s(when (v.act) { Act.CUT -> R.string.test_cut; Act.SILENCE -> R.string.test_silent; null -> R.string.test_ring }), style = MaterialTheme.typography.titleLarge, color = tint); Text(s(if (v.why == Why.OK) R.string.test_ring_b else v.why.text()), style = MaterialTheme.typography.bodyMedium); Text(about(key), style = MaterialTheme.typography.bodySmall) } } }
            if (Phone.able && (!Phone.held || !st.protect)) Text(s(R.string.test_off), style = MaterialTheme.typography.bodySmall, color = p.warn, modifier = Modifier.padding(start = 4.dp, top = 12.dp)) }
    } }

/** Countries whose calls still get through while calls from abroad are being stopped. */
@Composable
fun CountriesScreen(nav: Nav) { val st = Repo.state; val p = P; var find by rememberSaveable { mutableStateOf("") }; val picked = remember { st.countries }
    val all = remember(Lang.speaks) { val sort = java.text.Collator.getInstance(Lang.speaks); Numbers.countries().map { it to country(it) }.sortedWith { a, b -> if ((a.first in picked) != (b.first in picked)) (if (a.first in picked) -1 else 1) else sort.compare(a.second, b.second) } }; val shown = remember(find) { all.filter { find.isBlank() || it.second.contains(find.trim(), true) } }
    ListPage(s(R.string.countries), nav::back) {
        item("top") { Text(s(R.string.countries_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)); Field(find, { find = it }, s(R.string.countries_find), Modifier.padding(bottom = 10.dp), last = true) }
        items(shown, { it.first }) { (code, name) -> val on = code in st.countries; Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Checkbox) { Repo.update { it.copy(countries = if (on) it.countries - code else it.countries + code) } }.padding(horizontal = 8.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(flag(code), fontSize = 23.sp); Spacer(Modifier.width(15.dp)); Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = p.ice, checkmarkColor = p.onIce, uncheckedColor = p.faint)) } }
    } }
