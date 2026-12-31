// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.call

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.DisconnectCause
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.jj.blocker.MainActivity
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.numbers.Neighbours
import uk.jj.blocker.ui.numbers.Stamp
import uk.jj.blocker.ui.opening.stillPhone
import uk.jj.blocker.ui.theme.BlockerTheme
import uk.jj.blocker.ui.theme.P

/**
 * Slides up when a call from outside the contacts ends, so blocking a nuisance caller takes one tap. Android itself opens it.
 * Any app could ask for it to be shown, so it never does anything until the user taps a button.
 */
class AfterCallActivity : ComponentActivity() {
    private var number by mutableStateOf<String?>(null); private var answered = true; private var rung = ""
    override fun attachBaseContext(c: Context) = super.attachBaseContext(Lang.wrap(c))
    override fun onCreate(b: Bundle?) { super.onCreate(b); enableEdgeToEdge(); if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false; Lang.settle(this); take(intent)
        setContent { val st = Repo.state; val dark = when (st.theme) { "dark", "black" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            number?.let { n -> var show by remember(n) { mutableStateOf(false) }; LaunchedEffect(n, Repo.load) { if (Repo.load == Repo.Load.READY && wanted(n)) show = true else if (Repo.load != Repo.Load.LOADING) finish() }; if (show) BlockerTheme(dark, st.theme == "black") { uk.jj.blocker.ui.simple.Bigger { AfterCard(n, { startActivity(Intent(this, MainActivity::class.java).setAction("open").putExtra("route", "number:$n").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }, ::finish) } } } } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }

    private fun take(i: Intent) { @Suppress("DEPRECATION") val raw = ScreenService.numberOf(i.getParcelableExtra<Uri>(TelecomManager.EXTRA_HANDLE)); if (raw.isNullOrEmpty()) return finish(); Notices.clearRecent(this); answered = i.getIntExtra(TelecomManager.EXTRA_DISCONNECT_CAUSE, DisconnectCause.UNKNOWN) !in listOf(DisconnectCause.MISSED, DisconnectCause.REJECTED); rung = Numbers.dialled(raw); number = Numbers.key(raw) }
    /** Whether there's still something to decide about this caller. */
    private fun wanted(n: String): Boolean { val now = Repo.now()
        // Rung with 141 or the like in front, so it isn't written the way callers' numbers are.
        if (rung != n && rung in Repo.state.dialled && !askAbout(Repo.state, rung, Repo.latest, answered, now)) return false
        if (!askAbout(Repo.state, n, Repo.latest, answered, now) || Phone.name(this, n) != null) return false
        if (Repo.state.after == After.NOTICE) { Notices.recent(this, n); return false }; return true }
}

/** The card on its own. [still] shows it already in place, for tests. */
@Composable
fun AfterCard(n: String, onMore: () -> Unit, onClose: () -> Unit, still: Boolean = false) { val p = P; val view = LocalView.current; val up = remember { Animatable(if (still) 1f else 0f) }; val scope = rememberCoroutineScope(); var done by remember { mutableStateOf<Entry?>(null) }; var allowed by remember { mutableStateOf(false) }; val calm = stillPhone()
    LaunchedEffect(Unit) { if (!still) up.animateTo(1f, tween(if (calm) 0 else 420, easing = FastOutSlowInEasing)) }
    fun leave() { scope.launch { up.animateTo(0f, tween(if (calm) 0 else 220)); onClose() } }
    val run = remember(done) { done?.takeIf { !it.range && !allowed }?.let { pattern(Repo.state, it.match) } }
    LaunchedEffect(done) { if (done != null) { delay(if (run != null) 20_000 else 3_200); leave() } }
    BackHandler { leave() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f * up.value)).clickable(remember { MutableInteractionSource() }, null) { leave() }, contentAlignment = Alignment.BottomCenter) {
        val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { translationY = size.height * (1f - up.value) }.clip(shape).background(p.solid).border(1.dp, p.border, shape).clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(42.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(p.faint.copy(alpha = 0.4f)))
            AnimatedContent(done, label = "card") { e -> if (e == null) Column {
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(s(R.string.after_title), style = MaterialTheme.typography.titleSmall, color = p.muted, modifier = Modifier.weight(1f)); IconButton({ leave() }) { Icon(Icons.Rounded.Close, s(R.string.close), tint = p.muted) } }
                Text(remember(n) { Numbers.pretty(n) }, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() }); Text(about(n), style = MaterialTheme.typography.bodyLarge, color = p.muted, modifier = Modifier.padding(top = 2.dp, bottom = 20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DangerButton(s(R.string.block_number), Icons.Rounded.Block) { val x = Entry(n); Repo.block(x); allowed = false; done = x; view.thud() }
                    ButtonPair { SecondaryButton(s(R.string.always_allow), icon = Icons.Rounded.Check) { val x = Entry(n); Repo.allow(x); allowed = true; done = x; view.tick() }; SecondaryButton(s(R.string.after_more), icon = Icons.Rounded.MoreHoriz, onClick = onMore) }
                    if (!Repo.state.simple) Neighbours(n) { x -> Repo.block(x); allowed = false; done = x; view.thud() }
                }
            } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { val t = remember { Animatable(if (calm || still) 1f else 0f) }; LaunchedEffect(Unit) { t.animateTo(1f, tween(850)) }
                Stamp({ t.value }, if (allowed) p.ice else p.danger, !allowed, Modifier.size(150.dp)); Text(s(if (allowed) R.string.after_allowed else R.string.after_blocked), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center); Text(s(if (allowed) R.string.allowed_b else if (!Repo.state.protect) R.string.blocked_paused else if (e.range) R.string.blocked_range_b else R.string.blocked_b), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                if (run != null) uk.jj.blocker.ui.numbers.PatternCard(run, Modifier.padding(top = 16.dp)) { leave() }
                TextButton({ Repo.undo(e.id); done = null }) { Text(s(R.string.undo), style = MaterialTheme.typography.labelLarge, color = p.ice) } } }
        }
    } }

@Composable
fun DangerButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) { val p = P; val ink = if (p.dark) Color(0xFF2A0610) else Color.White
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(ButtonShape).background(p.danger).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp), Arrangement.Center, Alignment.CenterVertically) { Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)); Text(text, style = MaterialTheme.typography.titleMedium, color = ink) } }
