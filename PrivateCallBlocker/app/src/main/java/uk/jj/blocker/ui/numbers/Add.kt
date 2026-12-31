// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.numbers

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone as ContactPhone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.call.Phone
import uk.jj.blocker.security.Gate
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.home.askRole
import uk.jj.blocker.ui.opening.*
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P

/** The number and name of someone picked in the phone's own contact list. Android lets the app see only the one that was picked. */
private fun Context.picked(u: Uri): Pair<String, String>? = runCatching { contentResolver.query(u, arrayOf(ContactPhone.NUMBER, ContactPhone.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0)?.let { n -> n to it.getString(1).orEmpty() } else null } }.getOrNull()

/**
 * Adding a number, the quickest way there is: type it, paste it, pick it from recent callers or contacts, or share a message
 * with numbers in it. [allow] adds to the always-allow list instead.
 */
@Composable
fun AddScreen(first: String, allow: Boolean, nav: Nav) {
    val c = LocalContext.current; val view = LocalView.current; val p = P; val st = Repo.state; val keyboard = LocalSoftwareKeyboardController.current
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(Numbers.find(first).singleOrNull().let { Numbers.typing(it?.let(Numbers::pretty) ?: first.takeIf { f -> f.length < 24 }.orEmpty()) }.let { TextFieldValue(it, TextRange(it.length)) }) }
    var found by rememberSaveable { mutableStateOf(Numbers.find(first).takeIf { it.size > 1 }.orEmpty()) }; var off by rememberSaveable { mutableStateOf(found.filter { n -> !allow && Repo.state.allowed.any { it.covers(n) } }) } // Someone who always gets through is never blocked by being in a message.
    var range by rememberSaveable { mutableStateOf(false) }; var label by rememberSaveable { mutableStateOf("") }; var saved by rememberSaveable { mutableStateOf<String?>(null) }; var savedMany by rememberSaveable { mutableIntStateOf(0) }
    var person by rememberSaveable { mutableStateOf(false) }; var nothing by remember { mutableStateOf(first.isNotBlank() && field.text.isEmpty() && found.isEmpty()) }; var explain by remember { mutableStateOf(false) }
    fun put(raw: String) { val f = Numbers.typing(raw); field = TextFieldValue(f, TextRange(f.length)); found = emptyList(); nothing = false; person = false }
    fun read(text: String) { val all = Numbers.find(text); when { all.size > 1 -> { found = all; off = all.filter { n -> !allow && Repo.state.allowed.any { it.covers(n) } }; nothing = false }; all.size == 1 -> put(Numbers.pretty(all[0])); text.count { it.isDigit() } in 3..15 && text.length < 24 -> put(text); else -> nothing = true } }

    val raw = field.text; val key = remember(raw) { Numbers.key(raw) }; val whole = remember(raw) { Numbers.complete(raw) }; val start = remember(raw) { Numbers.prefix(raw) }; val span = remember(start) { start?.let(Numbers::span) ?: 0 }
    val known = remember(key, st.blocked, st.allowed) { if (whole) st.entry(key) else null }; val name = remember(key, Phone.contacts) { if (whole) Phone.name(c, key) else null }
    fun finish() { val e = if (range) Entry(start ?: return, span > 1, label.trim()) else Entry(key, false, label.trim(), st.blocked.firstOrNull { it.id == key }?.act ?: Act.CUT); if (allow) Repo.allow(e) else Repo.block(e); keyboard?.hide(); view.thud(); saved = e.id; savedMany = 1 }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Phone.refresh(c); finish() }
    val contact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> Gate.release(); r.data?.data?.takeIf { r.resultCode == Activity.RESULT_OK }?.let(c::picked)?.let { (n, who) -> put(n); range = false; label = who.take(40); person = true } }

    androidx.activity.compose.BackHandler(found.isNotEmpty() && saved == null) { found = emptyList() }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }; LaunchedEffect(saved) { if (saved == null && field.text.isEmpty() && found.isEmpty()) { kotlinx.coroutines.delay(280); runCatching { focus.requestFocus() } } }
    AnimatedContent(saved, label = "added") { id ->
        if (id != null) Added(id, savedMany, allow, person && !Phone.contacts, { saved = null; field = TextFieldValue(""); found = emptyList(); label = ""; range = false; person = false }, nav)
        else if (found.isNotEmpty()) Page(s(R.string.add_found), { found = emptyList() }, bottom = { val n = found.size - off.size; PrimaryButton(many(if (allow) R.plurals.allow_n else R.plurals.block_n, n), enabled = n > 0, icon = if (allow) Icons.Rounded.Check else Icons.Rounded.Block) { val all = found.filter { it !in off }.map { Entry(it) }; if (allow) Repo.add(emptyList(), all) else Repo.add(all); view.thud(); savedMany = all.size; saved = all.first().id } }) {
            Text(s(R.string.add_found_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
            GlassCard(padding = 8.dp) { found.forEach { n -> val on = n !in off; Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Checkbox) { off = if (on) off + n else off - n }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = p.ice, checkmarkColor = p.onIce, uncheckedColor = p.faint)); Spacer(Modifier.width(14.dp)); Column { Text(Numbers.pretty(n), style = MaterialTheme.typography.titleMedium); Text(about(n), style = MaterialTheme.typography.bodySmall) } } } } }
        else Page(s(if (allow) R.string.allow_title else R.string.add_title), nav::back, bottom = {
            val can = if (range) start != null else whole && !Numbers.emergency(key)
            PrimaryButton(if (allow) s(if (range) R.string.allow_these else R.string.allow_this) else if (range && start != null && span > 1) many(R.plurals.block_span, span.coerceAtMost(1_000_000).toInt(), count(span)) else s(if (range && span != 1L) R.string.block_these else R.string.block_this), enabled = can, icon = if (allow) Icons.Rounded.Check else Icons.Rounded.Block) { if (person && !allow && !Phone.contacts) explain = true else finish() } }) {
            if (!st.simple) Segments(listOf(s(R.string.add_one), s(R.string.add_range)), if (range) 1 else 0, Modifier.padding(top = 12.dp)) { range = it == 1 }
            NumberField(field, { v -> val f = if (v.text.length >= field.text.length && v.selection.end == v.text.length) Numbers.typing(v.text) else v.text.filter { it.isDigit() || it in "+ ()-" }; field = if (f == v.text) v else TextFieldValue(f, TextRange(f.length)); nothing = false; person = false }, s(if (range) R.string.add_hint_range else R.string.add_hint), Modifier.padding(top = 14.dp).focusRequester(focus))

            // What the app makes of it so far
            Column(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 4.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                val (text, colour) = when {
                    nothing -> s(R.string.add_nothing) to p.warn; raw.isBlank() -> s(if (range) R.string.add_tip_range else R.string.add_tip) to p.muted; !range && whole && Numbers.emergency(key) -> s(R.string.add_emergency) to p.warn; range && start != null && span <= 1 -> about(start) to p.ice
                    range && start == null -> s(R.string.add_short) to p.muted; range && span > 1_000_000 -> s(R.string.add_wide, Numbers.prettyRange(start!!), count(span)) to p.warn; range -> s(R.string.add_covers, Numbers.prettyRange(start!!), count(span)) to p.ice
                    !whole -> s(R.string.add_more) to p.muted; known != null -> s(if (known in st.blocked) R.string.add_already else R.string.add_was_allowed) to p.peri; name != null -> s(R.string.add_contact, name) to p.peri; else -> about(key) to p.ice
                }
                Text(text, style = MaterialTheme.typography.titleSmall, color = colour)
            }
            // Turning one nuisance number into a block on all its neighbours
            if (!st.simple && !range && !allow && whole && key.startsWith("+") && !Numbers.emergency(key)) Neighbours(key) { e -> Repo.block(e); keyboard?.hide(); view.thud(); savedMany = 1; saved = e.id }

            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(s(R.string.paste), Modifier.weight(1f), icon = Icons.Rounded.ContentPaste) { c.pasted()?.let(::read) ?: run { nothing = true } }
                SecondaryButton(s(R.string.contacts), Modifier.weight(1f), icon = Icons.Rounded.Person) { Gate.hold(); runCatching { contact.launch(Intent(Intent.ACTION_PICK, ContactPhone.CONTENT_URI)) }.onFailure { Gate.release() } }
            }
            if (!st.simple) Field(label, { label = it.take(40) }, s(R.string.add_name), Modifier.padding(top = 14.dp), hint = s(R.string.add_name_hint), last = true)

            val recent = remember(st.calls, st.blocked, st.allowed) { st.calls.map { it.number }.filter { n -> n.isNotEmpty() && st.entry(n) == null }.distinct().take(5) }
            if (recent.isNotEmpty()) { SectionLabel(s(R.string.add_recent)); GlassCard(padding = 8.dp) { recent.forEach { n -> RowItem(Icons.Rounded.History, Numbers.pretty(n), about(n), onClick = { range = false; put(Numbers.pretty(n)) }) } } }
        }
    }
    if (explain) AlertDialog({ explain = false }, { TextButton({ explain = false; ask.launch(Manifest.permission.READ_CONTACTS) }) { Text(s(R.string.contacts_yes), color = p.ice, style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton({ explain = false }) { Text(s(R.string.cancel), color = p.text, style = MaterialTheme.typography.labelLarge) } },
        title = { Text(s(R.string.contacts_q, label.ifBlank { Numbers.pretty(key) }), style = MaterialTheme.typography.headlineSmall) }, text = { Text(s(R.string.contacts_b), style = MaterialTheme.typography.bodyMedium) }, containerColor = p.solid)
}

@Composable
private fun NumberField(v: TextFieldValue, onChange: (TextFieldValue) -> Unit, hint: String, modifier: Modifier) { val p = P; val keyboard = LocalSoftwareKeyboardController.current; val style = androidx.compose.ui.text.TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 27.sp, lineHeight = 34.sp, letterSpacing = 0.2.sp, color = p.text); val shape = RoundedCornerShape(22.dp)
    TextField(v, { onChange(it.copy(text = it.text.take(28))) }, modifier.fillMaxWidth().border(1.5.dp, p.ice.copy(alpha = 0.55f), shape), singleLine = true, textStyle = style, shape = shape, label = { Text(hint, fontFamily = Manrope) },
        trailingIcon = if (v.text.isEmpty()) null else { { IconButton({ onChange(TextFieldValue("")) }) { Icon(Icons.Rounded.Close, s(R.string.clear), tint = p.muted) } } },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
        colors = TextFieldDefaults.colors(focusedContainerColor = p.surface, unfocusedContainerColor = p.surface, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedLabelColor = p.ice, unfocusedLabelColor = p.muted, cursorColor = p.ice, focusedTextColor = p.text, unfocusedTextColor = p.text)) }

/** "Do they keep ringing from similar numbers?" Shows exactly which digits can change. */
@Composable
fun Neighbours(key: String, start: Boolean = false, onBlock: (Entry) -> Unit) { val p = P; var open by rememberSaveable(key) { mutableStateOf(start) }; var off by rememberSaveable(key) { mutableIntStateOf(3) }; val view = LocalView.current
    val stem = Numbers.neighbours(key, off) ?: return; val shown = Numbers.pretty(key); val digits = shown.indices.filter { shown[it].isDigit() }; val hidden = digits.takeLast(off).toSet()
    GlassCard(Modifier.padding(bottom = 14.dp), padding = 14.dp, onClick = if (open) null else ({ open = true })) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconTile(Icons.Rounded.Dialpad, p.peri, 40.dp); Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Text(s(R.string.near_title), style = MaterialTheme.typography.titleSmall); Text(s(R.string.near_sub), style = MaterialTheme.typography.bodySmall) }; if (!open) Icon(Icons.Rounded.ExpandMore, null, tint = p.faint) }
        if (open) {
            val span = Numbers.span(stem)
            Text(androidx.compose.ui.text.buildAnnotatedString { shown.forEachIndexed { i, ch -> pushStyle(androidx.compose.ui.text.SpanStyle(color = if (i in hidden) p.peri.copy(alpha = 0.75f) else p.text)); append(if (i in hidden) '•' else ch); pop() } }, fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 32.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp).fillMaxWidth())
            Row(Modifier.padding(top = 8.dp).fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                FilledIconButton({ off--; view.tick() }, enabled = off > 1, colors = IconButtonDefaults.filledIconButtonColors(p.peri.copy(alpha = 0.18f), p.peri, p.faint.copy(alpha = 0.10f), p.faint)) { Icon(Icons.Rounded.Remove, s(R.string.near_less)) }
                Text(s(R.string.near_count, count(span)), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 150.dp).padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
                FilledIconButton({ off++; view.tick() }, enabled = off < 5 && Numbers.neighbours(key, off + 1) != null, colors = IconButtonDefaults.filledIconButtonColors(p.peri.copy(alpha = 0.18f), p.peri, p.faint.copy(alpha = 0.10f), p.faint)) { Icon(Icons.Rounded.Add, s(R.string.near_more)) }
            }
            SecondaryButton(s(R.string.near_block, count(span)), Modifier.padding(top = 12.dp), icon = Icons.Rounded.Block, tint = p.peri) { onBlock(Entry(stem, true)) }
        }
    } }

/** The moment it's done: a stamp, a plain sentence, and a way back out. */
@Composable
private fun Added(id: String, n: Int, allow: Boolean, rings: Boolean, onMore: () -> Unit, nav: Nav) { val p = P; val e = Repo.state.entry(id); val still = stillPhone(); val time = remember { Animatable(if (still) 1f else 0f) }; val tint = if (allow) p.ice else p.danger; val turnOn = askRole()
    LaunchedEffect(Unit) { time.animateTo(1f, tween(900)) }
    Page(null, bottom = { PrimaryButton(s(R.string.done)) { nav.back() }; SecondaryButton(s(R.string.add_another), icon = Icons.Rounded.Add, onClick = onMore) }) {
        Stamp({ time.value }, tint, !allow, Modifier.align(Alignment.CenterHorizontally).padding(top = 66.dp.orShort(6.dp)).size(200.dp.orShort(104.dp)))
        Text(if (n > 1) many(if (allow) R.plurals.allowed_n else R.plurals.blocked_n, n) else e?.let { title(it) }.orEmpty(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp).fillMaxWidth().semantics { heading() })
        Text(s(when { allow -> R.string.allowed_b; rings -> R.string.still_rings; !Phone.held || !Repo.state.protect -> R.string.blocked_paused; n > 1 -> R.string.blocked_many_b; e?.range == true -> R.string.blocked_range_b; else -> R.string.blocked_b }), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).fillMaxWidth())
        if (n == 1 && Repo.before?.id == id) TextButton({ Repo.undo(id); onMore() }, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)) { Text(s(R.string.undo), style = MaterialTheme.typography.labelLarge, color = p.ice) }
        val run = if (allow || n != 1 || e == null || e.range) null else remember(id) { pattern(Repo.state, id) }; var offer by remember(id) { mutableStateOf(run != null) }; if (run != null && offer) PatternCard(run, Modifier.padding(top = 16.dp)) { offer = false }
        if (rings && !allow) { val c = LocalContext.current; val ask = rememberAsk(Manifest.permission.READ_CONTACTS, { c.openAppSettings() }); SecondaryButton(s(R.string.contacts_yes), Modifier.padding(top = 14.dp), tint = p.peri) { ask() } }
        if (Phone.able && !Phone.held) GlassCard(Modifier.padding(top = 18.dp), tint = p.warn) { Text(s(R.string.not_on), style = MaterialTheme.typography.titleMedium); Text(s(R.string.not_on_b), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)); SecondaryButton(s(R.string.h_turn_on), tint = p.warn, onClick = turnOn) }
    } }

/** The stamp, landing by itself. */
@Composable
fun Landed(stop: Boolean, modifier: Modifier) { val still = stillPhone(); val t = remember { Animatable(if (still) 1f else 0f) }; LaunchedEffect(Unit) { t.animateTo(1f, tween(900)) }; Stamp({ t.value }, if (stop) P.danger else P.ice, stop, modifier) }

/** A block sign (or a tick) that lands with a ring of dust. */
@Composable
fun Stamp(t: () -> Float, tint: Color, stop: Boolean, modifier: Modifier) = Canvas(modifier) { val f = t(); val c = Offset(size.width / 2, size.height / 2); val r = size.minDimension * 0.29f; val u = 1.dp.toPx(); val land = spring(ramp(f, 0f, 0.45f))
    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.30f * land.coerceAtMost(1f)), Color.Transparent), c, r * 1.7f), r * 1.7f, c)
    val k = ramp(f, 0.28f, 1f); if (k in 0.001f..0.999f) { drawCircle(tint, r * (1f + 0.65f * out(k)), c, 0.5f * (1f - k), Stroke(3f * u)); for (i in 0 until 40) drawCircle(tint, (1f + i % 3) * u, at(c, i * 137.5f * DEG, r * (1.05f + (0.15f + ((i * 29) % 40) / 40f * 0.5f) * out(k))), alpha = 1f - k) }
    if (land > 0f) { val w = r * 0.20f; drawCircle(tint, r * land, c, style = Stroke(w)); if (stop) rotate(-45f, c) { drawLine(tint, c - Offset(0f, r * land * 0.95f), c + Offset(0f, r * land * 0.95f), w) } else { val q = out(ramp(f, 0.25f, 0.6f)); val a = c + Offset(-r * 0.42f, r * 0.03f); val b = c + Offset(-r * 0.10f, r * 0.35f); val d = c + Offset(r * 0.45f, -r * 0.30f); if (q > 0f) { drawLine(tint, a, a + (b - a) * ramp(q, 0f, 0.4f), w, androidx.compose.ui.graphics.StrokeCap.Round); if (q > 0.4f) drawLine(tint, b, b + (d - b) * ramp(q, 0.4f, 1f), w, androidx.compose.ui.graphics.StrokeCap.Round) } } }
}
