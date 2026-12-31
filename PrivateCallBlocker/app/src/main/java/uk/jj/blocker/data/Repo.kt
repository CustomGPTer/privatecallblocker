// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uk.jj.blocker.security.ChipSeal
import uk.jj.blocker.security.SecureFile
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Everything the app knows, held in one encrypted file on this phone. */
object Repo {
    enum class Load { LOADING, READY, UNREADABLE }
    var load by mutableStateOf(Load.LOADING); private set
    var state by mutableStateOf(AppState()); private set
    /** Text shared in from another app, waiting for the Add page. */
    var incoming by mutableStateOf<String?>(null)
    /** True after a save fails, for example when the phone is full. */
    var unsaved by mutableStateOf(false)

    private var file: SecureFile? = null
    private val loaded = CountDownLatch(1)
    private val writer = Executors.newSingleThreadExecutor()
    private val lock = Any()

    fun init(c: Context) {
        country(c); val f = SecureFile(File(c.noBackupFilesDir, "guard"), ChipSeal("call-blocker-v1")); file = f
        Numbers.warm(); runCatching { Issued.load(c.resources.openRawResource(uk.jj.blocker.R.raw.ofcom)) }; try { opened(f)?.let { state = Codec.read(it) }; load = Load.READY; tidy() } catch (_: Exception) { load = Load.UNREADABLE } finally { loaded.countDown() }
    }
    /** The phone's security chip can be busy for a moment, so one failure isn't taken as the last word. */
    private fun opened(f: SecureFile): ByteArray? { repeat(3) { try { return f.read() } catch (_: SecureFile.Unreadable) { Thread.sleep(250) } }; return f.read() }
    fun country(c: Context) { val t = c.getSystemService(TelephonyManager::class.java); Numbers.home = listOf(t?.simCountryIso, t?.networkCountryIso, c.resources.configuration.locales[0].country).firstOrNull { it?.length == 2 }?.uppercase() ?: "GB" }

    /** Waits for the file to be read. Used when a call wakes the app up. */
    fun ready(ms: Long): Boolean = loaded.await(ms, TimeUnit.MILLISECONDS) && load == Load.READY

    /** Told about every change, so the widget and the quick settings tile can keep up. */
    var watch: ((old: AppState, new: AppState) -> Unit)? = null

    fun update(f: (AppState) -> AppState) { val (old, next) = synchronized(lock) { val o = state; val n = f(o); if (n == o) return; state = n; o to n }; file?.let { x -> writer.execute { save(x); runCatching { watch?.invoke(old, next) } } } }
    /** Waits until everything so far is on disk, because Android may close the app the moment a call has been dealt with. */
    fun settle() { runCatching { writer.submit {}.get(5, TimeUnit.SECONDS) } }
    /** Always saves the newest, because changes made at the same moment on two threads can join the queue in either order. */
    private fun save(x: SecureFile) { try { x.write(Codec.write(state)) } catch (_: Exception) { unsaved = true } }
    fun erase() { val old = state; before = null; latest = null; synchronized(lock) { state = AppState() }; file?.let { x -> writer.submit { x.erase() }.get(); load = Load.READY; writer.execute { runCatching { watch?.invoke(old, state) } } } }
    /** For tests and previews: puts [s] on screen without touching any file. */
    fun preview(s: AppState) { file = null; before = null; latest = null; state = s; load = Load.READY; loaded.countDown() }

    /** What the lists said about the number changed last, so Undo can put it back exactly as it was. */
    class Before(val id: String, val entry: Entry?, val allowed: Boolean)
    @Volatile var before: Before? = null; private set
    private fun note(id: String) { val s = state; before = Before(id, s.entry(id), s.allowed.any { it.id == id }) }
    fun undo(id: String) { val b = before?.takeIf { it.id == id } ?: return; before = null
        update { s -> val old = b.entry; val x = s.copy(blocked = s.blocked.filter { it.id != id }, allowed = s.allowed.filter { it.id != id }); if (old == null) x else if (b.allowed) x.copy(allowed = listOf(old) + x.allowed) else x.copy(blocked = listOf(old) + x.blocked) } }

    // The user's lists. A number is only ever on one of them.
    fun block(e: Entry) { note(e.id); update { s -> s.copy(blocked = listOf(e.keeping(s)) + s.blocked.filter { it.id != e.id }, allowed = s.allowed.filter { it.id != e.id }) } }
    /** Adding a number again keeps its name and its count. */
    private fun Entry.keeping(s: AppState): Entry { val old = s.entry(id); return copy(added = now(), label = label.ifBlank { old?.label.orEmpty() }, hits = old?.hits ?: hits, last = old?.last ?: last) }
    /** Adds many at once, newest first, in a single save. */
    fun add(block: List<Entry>, allow: List<Entry> = emptyList()) { (block + allow).singleOrNull()?.let { note(it.id) }; update { s -> val b = block.distinctBy { it.id }; val taken = b.map { it.id }.toSet(); val a = allow.distinctBy { it.id }.filter { it.id !in taken }; val all = taken + a.map { it.id }
        s.copy(blocked = b.map { it.keeping(s) } + s.blocked.filter { it.id !in all }, allowed = a.map { it.keeping(s) } + s.allowed.filter { it.id !in all }) } }
    fun pass(p: Pattern) = update { it.copy(passed = it.passed + p.entry.id) }
    /** Puts a backup in place of everything here. The lock stays as it is on this phone. */
    fun restore(b: AppState) = update { s -> b.copy(lock = s.lock, lockMinutes = s.lockMinutes, setUp = true, opening = s.opening) }
    fun allow(e: Entry) { note(e.id); update { s -> s.copy(allowed = listOf(e.keeping(s)) + s.allowed.filter { it.id != e.id }, blocked = s.blocked.filter { it.id != e.id }) } }
    fun remove(id: String) = update { s -> s.copy(blocked = s.blocked.filter { it.id != id }, allowed = s.allowed.filter { it.id != id }) }
    fun change(id: String, f: (Entry) -> Entry) = update { s -> s.copy(blocked = s.blocked.map { if (it.id == id) f(it) else it }, allowed = s.allowed.map { if (it.id == id) f(it) else it }) }
    fun rule(r: Rule, f: (RuleSet) -> RuleSet) = update { it.copy(rules = it.rules + (r to f(it.rule(r)))) }
    fun tipSeen(t: String) = update { it.copy(tips = it.tips + t) }

    /** The last call that came in. Held only in memory, and only to tell what the call that has just ended was. */
    @Volatile var latest: CallRecord? = null; private set
    /** Notes a call from outside the phone's contacts, or from a contact the user has blocked. */
    fun record(number: String, v: Verdict, at: Long) { val r = CallRecord(at, number, v.act, v.why, v.entry?.label.orEmpty()); latest = r; update { s ->
        val oldest = if (s.keepDays == 0) at - REPEAT_MS else at - s.keepDays * 86_400_000L
        val hit = v.entry?.takeIf { v.act != null }?.id
        s.copy(calls = if (s.keepDays == 0 && !s.repeat) emptyList() else (listOf(r) + s.calls).filter { it.at >= oldest }.take(1_000), stopped = s.stopped + if (v.act != null) 1 else 0, tally = if (v.act == null) s.tally else dayOf(at).let { d -> (s.tally + (d to (s.tally[d] ?: 0) + 1)).filterKeys { d - it in 0..6 } },
            blocked = if (hit == null) s.blocked else s.blocked.map { if (it.id == hit) it.copy(hits = it.hits + 1, last = at) else it })
    } }
    /** Forgets calls older than the user wants kept, and numbers rung more than 30 days ago. */
    fun tidy() = update { s -> val now = now(); val keep = if (s.keepDays > 0) s.keepDays * 86_400_000L else if (s.repeat) REPEAT_MS else 0L; s.copy(calls = s.calls.filter { now - it.at < keep }, dialled = s.dialled.filterValues { now - it < RANG_MS }) }
    fun dialled(number: String, at: Long) = update { s -> s.copy(dialled = (s.dialled + (number to at)).filterValues { at - it < RANG_MS }) }
    fun now() = System.currentTimeMillis()
}
