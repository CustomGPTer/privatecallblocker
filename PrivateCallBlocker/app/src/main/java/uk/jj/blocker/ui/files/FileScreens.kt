// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.security.Gate
import uk.jj.blocker.security.PasswordBox
import uk.jj.blocker.security.Strength
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P

private fun Context.load(u: Uri, max: Int): ByteArray? = try { contentResolver.openInputStream(u)!!.use { i -> val o = java.io.ByteArrayOutputStream(); val b = ByteArray(65_536); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > max) return null }; o.toByteArray() } } catch (_: Exception) { null }
private suspend fun Context.store(u: Uri, b: ByteArray) = withContext(Dispatchers.IO) { try { contentResolver.openOutputStream(u, "wt")!!.use { it.write(b) }; true } catch (_: Exception) { false } }
/** Text from a file made by almost any program, whichever way it was saved. */
private fun decode(b: ByteArray): String = when { b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, 2, b.size - 2, Charsets.UTF_16LE); b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> String(b, 2, b.size - 2, Charsets.UTF_16BE); else -> String(b, Charsets.UTF_8) }

@Composable private fun Busy() = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(26.dp), color = P.ice, strokeWidth = 2.5.dp) }
@Composable private fun Note(text: Int, good: Boolean) = Text(s(text), style = MaterialTheme.typography.titleSmall, color = if (good) P.ice else P.warn, modifier = Modifier.padding(top = 14.dp, start = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })

/** Everything to do with files: a full backup, or just the numbers. */
@Composable
fun FilesScreen(nav: Nav) { val c = LocalContext.current; val scope = rememberCoroutineScope(); var note by remember { mutableStateOf<Int?>(null) }; val st = Repo.state
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u: Uri? -> Gate.release(); if (u != null) scope.launch { note = if (c.store(u, ("\uFEFF" + PlainList.write(Repo.state)).toByteArray())) R.string.fl_saved else R.string.fl_failed } }
    Page(s(R.string.set_files), nav::back) {
        SectionLabel(s(R.string.fl_all), Modifier.padding(top = 0.dp)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.EnhancedEncryption, s(R.string.fl_make), s(R.string.fl_make_sub), onClick = { nav.go("backup") }); RowItem(Icons.Rounded.SettingsBackupRestore, s(R.string.bk_restore), s(R.string.bk_restore_sub), onClick = { nav.go("restore") }) }
        SectionLabel(s(R.string.fl_list)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.FileDownload, s(R.string.fl_in), s(R.string.fl_in_sub), P.peri, onClick = { nav.go("import") })
            RowItem(Icons.Rounded.FileUpload, s(R.string.fl_out), s(R.string.fl_out_sub), P.peri, onClick = { if (st.blocked.isEmpty() && st.allowed.isEmpty()) note = R.string.fl_empty else { note = null; Gate.hold(); try { save.launch(PlainList.FILE) } catch (_: ActivityNotFoundException) { Gate.release(); note = R.string.fl_failed } } }) }
        note?.let { Note(it, it == R.string.fl_saved) }
    } }

@Composable
fun BackupScreen(nav: Nav) {
    val keyboard = LocalSoftwareKeyboardController.current; val c = LocalContext.current; val scope = rememberCoroutineScope(); var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf<Int?>(null) }
    // The file is locked before Android asks where to put it, so nothing readable ever leaves the app.
    var ready by remember { mutableStateOf<ByteArray?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u: Uri? -> Gate.release(); val bytes = ready; ready = null
        if (u != null) scope.launch { if (bytes != null && c.store(u, bytes)) { note = R.string.bk_saved; a = ""; b = ""; tried = false } else note = R.string.fl_failed } }
    Page(s(R.string.fl_make), nav::back, bottom = {
        if (busy) Busy() else PrimaryButton(s(R.string.bk_go), icon = Icons.Rounded.Save) { keyboard?.hide(); tried = true; note = null; if (Strength.of(a) > 0 && a == b) { busy = true; val t = a.toCharArray(); val st = Repo.state
            scope.launch { val out = withContext(Dispatchers.Default) { try { Backup.write(st, t) } catch (_: Exception) { null } finally { t.fill('\u0000') } }; busy = false
                if (out == null) note = R.string.pw_memory else { ready = out; Gate.hold(); try { save.launch(Backup.FILE) } catch (_: ActivityNotFoundException) { Gate.release(); note = R.string.fl_failed } } } } }
    }) {
        Text(s(R.string.bk_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp, start = 4.dp, end = 4.dp)); NewPassword(a, b, { a = it; note = null }, { b = it }, tried)
        note?.let { Note(it, it == R.string.bk_saved) }
        Spacer(Modifier.height(18.dp)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.Key, s(R.string.bk_warn), s(R.string.bk_warn_sub), P.warn) }
    }
}

/** Used on a new phone at set-up, and from Settings, where it says plainly that it replaces what's there. */
@Composable
fun RestoreScreen(onBack: () -> Unit, onDone: (AppState) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current; val p = P; val c = LocalContext.current; val scope = rememberCoroutineScope(); var file by remember { mutableStateOf<ByteArray?>(null) }; var pw by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<Int?>(null) }; val replaces = Repo.state.setUp
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> Gate.release(); if (u != null) scope.launch { val b = withContext(Dispatchers.IO) { c.load(u, Backup.MAX) }; error = if (b == null) R.string.bk_unread else null; file = b } }
    fun go() { val b = file ?: return; if (busy || pw.isEmpty()) return; keyboard?.hide(); busy = true; error = null; val t = pw.toCharArray()
        scope.launch { val r = withContext(Dispatchers.Default) { try { Result.success(Backup.read(b, t)) } catch (e: Exception) { Result.failure(e) } finally { t.fill('\u0000') } }; busy = false
            r.onSuccess(onDone).onFailure { error = when (it) { is PasswordBox.Wrong -> R.string.bk_wrong; is PasswordBox.NoMemory -> R.string.pw_memory; else -> { file = null; R.string.bk_not } } } } }
    Page(s(R.string.bk_restore), onBack, bottom = {
        if (busy) Busy() else if (file == null) PrimaryButton(s(R.string.bk_choose), icon = Icons.Rounded.FolderOpen) { Gate.hold(); try { pick.launch(arrayOf("*/*")) } catch (_: ActivityNotFoundException) { Gate.release(); error = R.string.bk_unread } } else PrimaryButton(s(if (replaces) R.string.bk_replace else R.string.bk_restore), enabled = pw.isNotEmpty(), onClick = ::go)
    }) {
        Text(s(R.string.bk_restore_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp, start = 4.dp, end = 4.dp))
        if (replaces) { GlassCard(tint = p.warn) { Text(s(R.string.bk_replaces), style = MaterialTheme.typography.bodyMedium, color = p.text) }; Spacer(Modifier.height(16.dp)) }
        if (file != null) { GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.CheckCircle, s(R.string.bk_got), s(R.string.bk_got_sub)) }; Spacer(Modifier.height(12.dp)); SecretField(pw, { pw = it; error = null }, s(R.string.bk_password), error = error?.let { s(it) }, onDone = ::go) }
        else error?.let { Note(it, false) }
    }
}

/** Picks the phone numbers out of nearly any file, and shows them all before anything is added. */
@Composable
fun ImportScreen(nav: Nav, first: PlainList.Found? = null) { val p = P; val c = LocalContext.current; val scope = rememberCoroutineScope(); val view = LocalView.current; val st = Repo.state
    var found by remember { mutableStateOf(first) }; var off by remember { mutableStateOf(first?.let { x -> x.block.map { it.id }.filter { st.entry(it) != null }.toSet() }.orEmpty()) }; var error by remember { mutableStateOf<Int?>(null) }; var busy by remember { mutableStateOf(false) }; var added by remember { mutableIntStateOf(0) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> Gate.release(); if (u != null) { busy = true; scope.launch { val f = withContext(Dispatchers.IO) { c.load(u, PlainList.MAX_BYTES)?.let { b -> runCatching { PlainList.read(decode(b)) }.getOrNull() } }; busy = false; off = f?.let { x -> (x.block + x.allow).map { it.id }.filter { Repo.state.entry(it) != null }.toSet() }.orEmpty(); error = if (f == null) R.string.bk_unread else if (f.size == 0) R.string.im_none else null; found = f?.takeIf { it.size > 0 } } } }
    fun choose() { error = null; Gate.hold(); try { pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/json", "application/octet-stream")) } catch (_: ActivityNotFoundException) { Gate.release(); error = R.string.bk_unread } }
    val f = found; androidx.activity.compose.BackHandler(f != null && added == 0) { found = null }
    if (added > 0) Page(null, bottom = { PrimaryButton(s(R.string.done)) { nav.back() } }) { uk.jj.blocker.ui.numbers.Landed(false, Modifier.align(Alignment.CenterHorizontally).padding(top = 80.dp.orShort(20.dp)).size(200.dp.orShort(110.dp))); Text(many(R.plurals.im_done, added), style = MaterialTheme.typography.headlineMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 20.dp).fillMaxWidth()) }
    else if (f == null) Page(s(R.string.im_title), nav::back, bottom = { if (busy) Busy() else PrimaryButton(s(R.string.bk_choose), icon = Icons.Rounded.FolderOpen) { choose() } }) {
        Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) { IconTile(Icons.Rounded.FileDownload, p.peri, 84.dp); Text(s(R.string.im_b), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 22.dp, start = 12.dp, end = 12.dp)); error?.let { Note(it, false) } }
    } else { val all = remember(f) { f.block.map { it to false } + f.allow.map { it to true } }; val n = all.count { it.first.id !in off }; val have = remember(f) { all.map { it.first.id }.filter { st.entry(it) != null }.toSet() }
        ListPage(s(R.string.im_title), { found = null }) {
            item("top") { Column(Modifier.padding(top = 10.dp, bottom = 10.dp)) { Text(many(R.plurals.im_found, all.size), style = MaterialTheme.typography.headlineSmall); Text(s(R.string.im_new), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                if (f.skipped > 0) Text(many(R.plurals.im_skipped, f.skipped), style = MaterialTheme.typography.bodySmall, color = p.warn, modifier = Modifier.padding(top = 6.dp)); if (f.more) Text(s(R.string.im_more, count(PlainList.MAX.toLong())), style = MaterialTheme.typography.bodySmall, color = p.warn, modifier = Modifier.padding(top = 6.dp))
                PrimaryButton(many(R.plurals.im_go, n), Modifier.padding(top = 16.dp), enabled = n > 0, icon = Icons.Rounded.Check) { Repo.add(f.block.filter { it.id !in off }, f.allow.filter { it.id !in off }); view.thud(); added = n } } }
            items(all, { it.first.id }) { (e, ring) -> val on = e.id !in off; val t = title(e)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Checkbox) { off = if (on) off + e.id else off - e.id }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = p.ice, checkmarkColor = p.onIce, uncheckedColor = p.faint)); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(e.label.ifBlank { t }, style = MaterialTheme.typography.titleMedium); Text(listOfNotNull(t.takeIf { e.label.isNotBlank() }, s(if (ring) R.string.always_allow else if (e.act == Act.CUT) R.string.act_cut else R.string.act_silent), if (e.id in have) s(R.string.im_have) else null).joinToString(" · "), style = MaterialTheme.typography.bodySmall) } } } } }
}

/** Two matching fields with an honest strength check. */
@Composable
fun NewPassword(a: String, b: String, onA: (String) -> Unit, onB: (String) -> Unit, tried: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { val n = Strength.of(a)
    SecretField(a, onA, s(R.string.pw_new), hint = if (a.isEmpty()) s(R.string.pw_hint) else s(listOf(R.string.pw_0, R.string.pw_1, R.string.pw_2, R.string.pw_3)[n]), error = if (tried && n == 0) s(R.string.pw_0) else null)
    SecretField(b, onB, s(R.string.pw_again), error = if ((tried || b.length >= a.length && b.isNotEmpty()) && a != b) s(R.string.pw_differ) else null) }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SecretField(value: String, onChange: (String) -> Unit, label: String, hint: String? = null, error: String? = null, onDone: () -> Unit = {}) { val p = P; var show by remember { mutableStateOf(false) }; val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth()) {
        TextField(value, { onChange(it.take(200)) }, Modifier.fillMaxWidth().border(1.dp, if (error != null) p.danger else p.border, shape), label = { Text(label, fontFamily = Manrope) }, singleLine = true, isError = error != null, textStyle = MaterialTheme.typography.bodyLarge, shape = shape,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton({ show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, s(if (show) R.string.pw_hide else R.string.pw_show), tint = p.muted) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
            colors = TextFieldDefaults.colors(focusedContainerColor = p.surface, unfocusedContainerColor = p.surface, errorContainerColor = p.surface, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
                focusedLabelColor = p.ice, unfocusedLabelColor = p.muted, errorLabelColor = p.danger, cursorColor = p.ice, errorCursorColor = p.danger, focusedTextColor = p.text, unfocusedTextColor = p.text, errorTextColor = p.text))
        // On a small phone the keyboard covers whatever is under the field, so a message there is scrolled into sight.
        val see = remember { BringIntoViewRequester() }; LaunchedEffect(error) { if (error != null) { delay(60); see.bringIntoView() } }
        (error ?: hint)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (error != null) p.danger else p.muted, modifier = Modifier.bringIntoViewRequester(see).padding(start = 16.dp, top = 5.dp, bottom = 5.dp)) }
    } }
