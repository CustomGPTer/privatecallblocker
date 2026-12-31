// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.guide

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.jj.blocker.R
import uk.jj.blocker.call.Phone
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.opening.mark
import uk.jj.blocker.ui.theme.P

/** One page of the guide. [rest] is the moment its picture stops at when the phone has animations turned off. */
class Lesson(val title: Int, val text: Int, val ms: Int, val rest: Float, val picture: @Composable (Float) -> Unit)
val LESSONS = listOf(
    Lesson(R.string.g_welcome, R.string.g_welcome_b, 5200, 0.2f) { WelcomeDemo(it) }, Lesson(R.string.g_add, R.string.g_add_b, 5200, 0.8f) { AddDemo(it) }, Lesson(R.string.g_after, R.string.g_after_b, 5600, 0.45f) { AfterDemo(it) },
    Lesson(R.string.g_extra, R.string.g_extra_b, 5600, 0.8f) { ExtrasDemo(it) }, Lesson(R.string.g_safe, R.string.g_safe_b, 5600, 0.8f) { SafeDemo(it) }, Lesson(R.string.g_private, R.string.g_private_b, 7000, 0.2f) { PrivateDemo(it) },
)

/** The first-time guide: what the app does, shown rather than told. It can be swiped, skipped and opened again from Settings. */
@Composable
fun Guide(last: String, onDone: () -> Unit, start: Int = 0, clock: Float? = null) {
    val pager = rememberPagerState(start) { LESSONS.size }; val scope = rememberCoroutineScope(); val p = P; val end = pager.currentPage == LESSONS.lastIndex
    BackHandler(pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = MaxWidth).fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), Arrangement.End, Alignment.CenterVertically) { if (!end) TextButton(onDone) { Text(s(R.string.g_skip), style = MaterialTheme.typography.labelLarge, color = p.muted) } }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 0) { n -> val l = LESSONS[n]
            BoxWithConstraints(Modifier.fillMaxSize()) { val wide = maxWidth > maxHeight * 1.15f; val tall = maxHeight
                @Composable fun picture(m: Modifier) = Box(m.clearAndSetSemantics {}, contentAlignment = Alignment.Center) { val t = clock?.let { x -> remember { mutableFloatStateOf(x) } } ?: if (pager.settledPage == n || n == pager.targetPage) loop(l.ms, l.rest) else remember { mutableFloatStateOf(0f) }
                    // The words below grow with the phone's text size. The picture keeps its shape, so nothing in it is pushed out.
                    val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1f))) { l.picture(t.value) } }
                @Composable fun words(m: Modifier) = Column(m) { Text(s(l.title), style = MaterialTheme.typography.headlineMedium, textAlign = if (wide) TextAlign.Start else TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() }); Text(s(l.text), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = if (wide) TextAlign.Start else TextAlign.Center, modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) }
                if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 32.dp), verticalAlignment = Alignment.CenterVertically) { picture(Modifier.weight(1f).height(minOf(tall, 360.dp))); Spacer(Modifier.width(28.dp)); words(Modifier.weight(1f).verticalScroll(rememberScrollState())) }
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { picture(Modifier.fillMaxWidth().height((tall * if (LocalDensity.current.fontScale > 1.15f) 0.50f else 0.60f).coerceIn(230.dp, 480.dp)).padding(horizontal = 28.dp)); words(Modifier.widthIn(max = 480.dp).padding(horizontal = 28.dp, vertical = 14.dp)) }
            } }
        Row(Modifier.padding(vertical = 14.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(7.dp)) { LESSONS.indices.forEach { i -> val on = i == pager.currentPage; val w by animateDpAsState(if (on) 26.dp else 8.dp, label = "dot"); Box(Modifier.size(w, 8.dp).background(if (on) p.ice else p.faint.copy(alpha = 0.35f), CircleShape)) } }
        PrimaryButton(if (end) last else s(R.string.next), Modifier.widthIn(max = MaxWidth).padding(horizontal = 20.dp).padding(bottom = 14.dp)) { if (end) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
    }
}

/** First time only: the guide, then the one switch that matters, then notes, then ready. */
@Composable
fun Setup(first: Int = 0) {
    var step by rememberSaveable { mutableIntStateOf(first) }; val c = LocalContext.current
    fun finish() = Repo.update { it.copy(setUp = true) }
    val role = uk.jj.blocker.ui.home.askRole { step = 2 }
    val note = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Phone.refresh(c); step = 3 }
    BackHandler(step > 0) { step-- }
    AnimatedContent(step, label = "setup") { n -> when (n) {
        0 -> Guide(s(R.string.g_start), { step = 1 })
        1 -> SetStep(1, Icons.Rounded.VerifiedUser, s(R.string.su_role), s(R.string.su_role_b, s(R.string.app_name)), if (!Phone.able) s(R.string.no_calls) else if (Phone.held) s(R.string.next) else s(R.string.su_role_yes), s(R.string.su_later), { step = 2 }, enabled = Phone.able,
            points = listOf(R.string.su_role_1 to Icons.Rounded.Call, R.string.su_role_2 to Icons.Rounded.CheckCircle, R.string.su_role_3 to Icons.Rounded.Undo)) { if (Phone.held) step = 2 else role() }
        2 -> SetStep(2, Icons.Rounded.Notifications, s(R.string.su_note), s(R.string.su_note_b), if (Phone.notices) s(R.string.next) else s(R.string.su_note_yes), s(R.string.su_note_no), { step = 3 },
            points = listOf(R.string.su_note_1 to Icons.Rounded.VolumeOff, R.string.su_note_2 to Icons.Rounded.Lock)) { if (Phone.notices || Build.VERSION.SDK_INT < 33) step = 3 else note.launch(Manifest.permission.POST_NOTIFICATIONS) }
        4 -> uk.jj.blocker.ui.files.RestoreScreen({ step = 3 }) { Repo.restore(it) }
        else -> Ready({ Repo.incoming = ""; finish() }, ::finish, { step = 4 }) { Repo.update { it.copy(simple = true, setUp = true) } }
    } }
}

@Composable
private fun SetStep(n: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, yes: String, no: String, onNo: () -> Unit, enabled: Boolean = true, points: List<Pair<Int, androidx.compose.ui.graphics.vector.ImageVector>>, onYes: () -> Unit) =
    Page(null, bottom = { PrimaryButton(yes, enabled = enabled, onClick = onYes); TextButton(onNo, Modifier.align(Alignment.CenterHorizontally)) { Text(no, style = MaterialTheme.typography.labelLarge, color = P.muted) } }) {
        Text(s(R.string.step_of, n, 2), style = MaterialTheme.typography.labelMedium, color = P.ice, modifier = Modifier.padding(top = 26.dp)); Spacer(Modifier.height(22.dp)); IconTile(icon, P.ice, 76.dp)
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 22.dp).semantics { heading() }); Text(text, style = MaterialTheme.typography.bodyLarge, color = P.muted, modifier = Modifier.padding(top = 10.dp, bottom = 22.dp))
        GlassCard(padding = 10.dp) { points.forEach { (t, i) -> Row(Modifier.padding(horizontal = 6.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { IconTile(i, P.ice, 40.dp); Spacer(Modifier.width(14.dp)); Text(s(t), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)) } } }
    }

@Composable
private fun Ready(onAdd: () -> Unit, onHome: () -> Unit, onMove: () -> Unit, onSimple: () -> Unit) { val p = P; val good = Phone.held
    Page(null, bottom = { PrimaryButton(s(R.string.ready_add), icon = Icons.Rounded.Add, onClick = onAdd); TextButton(onHome, Modifier.align(Alignment.CenterHorizontally)) { Text(s(R.string.ready_home), style = MaterialTheme.typography.labelLarge, color = p.muted) } }) {
        Canvas(Modifier.align(Alignment.CenterHorizontally).padding(top = 34.dp.orShort(8.dp)).size(160.dp.orShort(84.dp))) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
        Text(s(if (good) R.string.ready else R.string.ready_not), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 26.dp).fillMaxWidth().semantics { heading() })
        Text(s(if (good) R.string.ready_b else R.string.ready_not_b), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp).fillMaxWidth())
        GlassCard(Modifier.padding(top = 24.dp), padding = 10.dp) { RowItem(Icons.Rounded.TextIncrease, s(R.string.ready_simple), s(R.string.ready_simple_sub), p.peri, onClick = onSimple); RowItem(Icons.Rounded.SettingsBackupRestore, s(R.string.ready_move), s(R.string.ready_move_sub), p.peri, onClick = onMove) }
    } }

/** Plain answers, for whenever someone gets stuck. */
@Composable
fun HelpScreen(nav: uk.jj.blocker.Nav) = Page(s(R.string.help), nav::back) { val qs = androidx.compose.ui.res.stringArrayResource(if (Repo.state.simple) R.array.help_simple_q else R.array.help_q); val at = androidx.compose.ui.res.stringArrayResource(if (Repo.state.simple) R.array.help_simple_a else R.array.help_a); var open by rememberSaveable { mutableIntStateOf(-1) }
    GlassCard(Modifier.padding(top = 12.dp), padding = 10.dp) { RowItem(Icons.Rounded.PlayCircle, s(R.string.help_guide), s(R.string.help_guide_sub), onClick = { nav.go("guide") }) }
    SectionLabel(s(R.string.help_how))
    qs.forEachIndexed { i, q -> GlassCard(Modifier.padding(bottom = 10.dp), padding = 16.dp, onClick = { open = if (open == i) -1 else i }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(q, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Icon(if (open == i) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = P.faint) }
        androidx.compose.animation.AnimatedVisibility(open == i) { Text(at[i], style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) } } }
}
