// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.settings

import android.Manifest
import android.os.Build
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.jj.blocker.BuildConfig
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.call.GuardTile
import uk.jj.blocker.call.GuardWidget
import uk.jj.blocker.call.Phone
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.home.askRole
import uk.jj.blocker.ui.opening.mark
import uk.jj.blocker.ui.theme.P

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(nav: Nav) {
    val st = Repo.state; val c = LocalContext.current; val p = P; var erase by remember { mutableStateOf(false) }; val turnOn = askRole()
    val note = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Phone.refresh(c); if (!Phone.notices) c.openNotificationSettings() }; val people = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Phone.refresh(c); if (!Phone.contacts) c.openAppSettings() }
    @Composable fun <T> chips(all: List<Pair<T, Int>>, now: T, set: (T) -> Unit) = FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { all.forEach { (k, t) -> ToggleChip(s(t), now == k) { set(k) } } }
    Page(s(R.string.tab_settings)) {
        SectionLabel(s(R.string.set_guard), Modifier.padding(top = 0.dp))
        GlassCard(padding = 10.dp) {
            if (Phone.held) SwitchRow(s(R.string.set_protect), s(if (st.protect) R.string.set_protect_on else R.string.set_protect_off), st.protect, Icons.Rounded.VerifiedUser, if (st.protect) p.ice else p.warn) { on -> Repo.update { it.copy(protect = on) } }
            else RowItem(Icons.Rounded.VerifiedUser, s(if (Phone.able) R.string.h_turn_on else R.string.no_calls), s(if (Phone.able) R.string.h_not_b else R.string.no_calls_b), p.warn, onClick = if (Phone.able) turnOn else null)
            RowItem(Icons.Rounded.Person, s(R.string.set_contacts), s(if (Phone.contacts) R.string.set_contacts_on else R.string.set_contacts_off), if (Phone.contacts) p.ice else p.peri, onClick = { if (Phone.contacts) c.openAppSettings() else people.launch(Manifest.permission.READ_CONTACTS) })
        }
        SectionLabel(s(R.string.set_after)); GlassCard { Text(s(R.string.set_after_q), style = MaterialTheme.typography.titleMedium); chips(listOf(After.CARD to R.string.after_card, After.NOTICE to R.string.after_note, After.OFF to R.string.after_off), st.after) { k -> Repo.update { it.copy(after = k) } }
            Text(s(when (st.after) { After.CARD -> R.string.after_card_b; After.NOTICE -> R.string.after_note_b; After.OFF -> R.string.after_off_b }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
        SectionLabel(s(R.string.set_notes)); GlassCard(padding = 10.dp) { SwitchRow(s(R.string.set_tell), s(R.string.set_tell_b), st.tell, Icons.Rounded.Notifications) { on -> Repo.update { it.copy(tell = on) } }
            if (!Phone.notices) RowItem(Icons.Rounded.NotificationsOff, s(R.string.notes_off), s(R.string.notes_off_b), p.warn, onClick = { if (Build.VERSION.SDK_INT >= 33) note.launch(Manifest.permission.POST_NOTIFICATIONS) else c.openNotificationSettings() }) }
        SectionLabel(s(R.string.set_history)); GlassCard { Text(s(R.string.set_keep), style = MaterialTheme.typography.titleMedium); chips(listOf(30 to R.string.keep_30, 90 to R.string.keep_90, 365 to R.string.keep_365, 0 to R.string.keep_0), st.keepDays) { k -> Repo.update { x -> x.copy(keepDays = k, calls = x.calls) }; Repo.tidy() }; Text(s(if (st.keepDays == 0 && st.repeat) R.string.set_keep_0b else R.string.set_keep_b), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
        SectionLabel(s(R.string.set_lock)); uk.jj.blocker.ui.lock.LockCard()
        SectionLabel(s(R.string.set_files)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.SettingsBackupRestore, s(R.string.set_files), s(R.string.set_files_sub), onClick = { nav.go("files") }) }
        SectionLabel(s(R.string.set_quick)); GlassCard(padding = 10.dp) { val a = c as? android.app.Activity; val pin = remember { GuardWidget.canAdd(c) }
            RowItem(Icons.Rounded.Widgets, s(R.string.qk_widget), s(if (pin) R.string.qk_widget_sub else R.string.qk_widget_no), onClick = if (pin) ({ GuardWidget.add(c) }) else null)
            RowItem(Icons.Rounded.ToggleOn, s(R.string.qk_tile), s(if (GuardTile.canAdd) R.string.qk_tile_sub else R.string.qk_tile_no), onClick = if (GuardTile.canAdd && a != null) ({ GuardTile.add(a) }) else null) }
        SectionLabel(s(R.string.set_look)); GlassCard(Modifier.padding(bottom = 10.dp), padding = 10.dp) { SwitchRow(s(R.string.simple), s(R.string.simple_sub), st.simple, Icons.Rounded.TextIncrease, p.peri) { on -> nav.tab(uk.jj.blocker.Tab.HOME); Repo.update { it.copy(simple = on) } }; val tag = remember(Now.visits) { Lang.chosen(c) }; RowItem(Icons.Rounded.Language, s(R.string.set_lang), Lang.ALL.firstOrNull { it.first == tag }?.second ?: s(R.string.theme_system), onClick = { nav.go("language") }) }
        GlassCard { chips(listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark, "black" to R.string.theme_black), st.theme) { k -> Repo.update { it.copy(theme = k) } }; Spacer(Modifier.height(8.dp)); SwitchRow(s(R.string.set_opening), null, st.opening) { on -> Repo.update { it.copy(opening = on) } } }
        SectionLabel(s(R.string.set_more)); GlassCard(padding = 10.dp) {
            RowItem(Icons.AutoMirrored.Rounded.HelpOutline, s(R.string.help), s(R.string.help_sub), onClick = { nav.go("help") }); RowItem(Icons.Rounded.Lock, s(R.string.privacy), s(R.string.privacy_sub), onClick = { nav.go("privacy") })
            RowItem(Icons.Rounded.Mic, "CallGuard", s(R.string.callguard_sub), p.peri, onClick = { c.openCallGuard() })
            RowItem(Icons.Rounded.Info, s(R.string.about, s(R.string.app_name)), s(R.string.version, BuildConfig.VERSION_NAME), onClick = { nav.go("about") }); RowItem(Icons.Rounded.Apps, s(R.string.more_apps), "torusapps.com", onClick = { c.openPage("https://torusapps.com/") }) }
        Spacer(Modifier.height(18.dp)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.DeleteForever, s(R.string.erase), s(R.string.erase_sub), p.danger, onClick = { erase = true }) }
    }
    if (erase) Confirm(s(R.string.erase), s(R.string.erase_b), s(R.string.erase_yes), { erase = false }, p.danger) { erase = false; Repo.erase() }
}

@Composable
fun PrivacyScreen(nav: Nav) = Page(s(R.string.privacy), nav::back) { Text(s(R.string.pr_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp))
    GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.CloudOff, s(R.string.pr_1), s(R.string.pr_1b)); RowItem(Icons.Rounded.Key, s(R.string.pr_2), s(R.string.pr_2b)); RowItem(Icons.Rounded.Person, s(R.string.pr_3), s(R.string.pr_3b)); RowItem(Icons.Rounded.History, s(R.string.pr_4), s(R.string.pr_4b)); RowItem(Icons.Rounded.DoNotDisturbOn, s(R.string.pr_5), s(R.string.pr_5b)) } }

@Composable
fun AboutScreen(nav: Nav) { val c = LocalContext.current; val p = P; val name = s(R.string.app_name)
    Page(s(R.string.about, name), nav::back) {
        Canvas(Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp).size(132.dp)) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
        Text(name, style = MaterialTheme.typography.headlineMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)); Text(s(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(s(R.string.about_dev), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 22.dp)); Text(s(R.string.about_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
        GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.SystemUpdate, s(R.string.update), s(R.string.update_sub), onClick = { c.openPage(PAGE) }); RowItem(Icons.Rounded.Code, s(R.string.source), SOURCE, onClick = { c.openPage("https://$SOURCE") }); RowItem(Icons.Rounded.Apps, s(R.string.more_apps), "torusapps.com", onClick = { c.openPage("https://torusapps.com/") }) }
        SectionLabel(s(R.string.limits)); Text(s(R.string.limits_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
        SectionLabel(s(R.string.licences)); Text(s(R.string.licences_b, Issued.day?.let(::longDate).orEmpty()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
    } }

@Composable
fun UnreadableScreen() { var ask by remember { mutableStateOf(false) }
    Page(null, bottom = { SecondaryButton(s(R.string.bad_reset), tint = P.danger) { ask = true } }) { Spacer(Modifier.height(80.dp.orShort(16.dp))); IconTile(Icons.Rounded.LockReset, P.warn, 76.dp); Text(s(R.string.bad), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp)); Text(s(R.string.bad_b), style = MaterialTheme.typography.bodyLarge, color = P.muted, modifier = Modifier.padding(top = 10.dp)) }
    if (ask) Confirm(s(R.string.bad_reset), s(R.string.erase_b), s(R.string.erase_yes), { ask = false }, P.danger) { ask = false; Repo.erase() } }
