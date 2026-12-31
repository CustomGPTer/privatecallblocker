// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.lock

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.jj.blocker.R
import uk.jj.blocker.data.Repo
import uk.jj.blocker.security.Gate
import uk.jj.blocker.security.PhoneCheck
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.opening.mark
import uk.jj.blocker.ui.theme.P

/** Shown instead of the app until the fingerprint or PIN is given. If the phone's own lock has since been taken off, there's nothing left to ask for. */
@Composable
fun LockScreen() { val p = P; val a = LocalContext.current as? Activity
    fun ask() { if (a == null) return; if (!PhoneCheck.secure(a)) Gate.pass() else PhoneCheck.ask(a) { if (it) Gate.pass() } }
    // Asked for once by itself. After a cancel it waits for the button, so the prompt can never keep coming back.
    LaunchedEffect(Unit) { delay(250); ask() }
    Page(null, bottom = { PrimaryButton(s(R.string.lk_open), icon = Icons.Rounded.Fingerprint) { ask() } }) {
        Canvas(Modifier.align(Alignment.CenterHorizontally).padding(top = 96.dp.orShort(20.dp)).size(168.dp.orShort(110.dp))) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
        Text(s(R.string.lk_title, s(R.string.app_name)), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 24.dp).fillMaxWidth().semantics { heading() })
        if (Repo.state.protect) Text(s(R.string.lk_title_b), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).fillMaxWidth())
    } }

/** The lock's switch and how soon it locks. Turning it on or off needs the fingerprint or PIN first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockCard() { val st = Repo.state; val a = LocalContext.current as? Activity; var none by remember { mutableStateOf(false) }
    GlassCard(padding = 10.dp) {
        SwitchRow(s(R.string.lk_on), s(R.string.lk_on_sub), st.lock, Icons.Rounded.Fingerprint) { on -> if (a != null) { none = on && !PhoneCheck.secure(a); if (!none) { if (!PhoneCheck.secure(a)) Repo.update { it.copy(lock = false) } else PhoneCheck.ask(a) { ok -> if (ok) { Gate.pass(); Repo.update { it.copy(lock = on) } } } } } }
        if (none) Text(s(R.string.lk_none), style = MaterialTheme.typography.bodySmall, color = P.warn, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
        if (st.lock) Column(Modifier.padding(horizontal = 6.dp).padding(bottom = 8.dp)) { Text(s(R.string.lk_when), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0, 1, 5, 15).forEach { m -> ToggleChip(if (m == 0) s(R.string.lk_now) else many(R.plurals.lk_mins, m), st.lockMinutes == m) { Repo.update { it.copy(lockMinutes = m) } } } }
            Text(s(R.string.lk_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
    } }
