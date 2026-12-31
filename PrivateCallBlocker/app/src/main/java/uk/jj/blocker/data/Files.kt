// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

import uk.jj.blocker.security.PasswordBox

/** A backup file the user keeps wherever they like, locked with its own password. */
object Backup {
    class NotABackup : IllegalArgumentException("Not a backup file")
    const val FILE = "Private Call Blocker backup.pcblocker"; const val MAX = 20_000_000
    private val MAGIC = "PCBLOCKER1".toByteArray(); private const val PURPOSE = "private-call-blocker-backup-v1"

    fun write(s: AppState, password: CharArray): ByteArray = MAGIC + PasswordBox.seal(Codec.write(portable(s)), password, PURPOSE)
    /** Throws [PasswordBox.Wrong] for a wrong password and [NotABackup] for any other file. */
    fun read(b: ByteArray, password: CharArray): AppState {
        if (b.size < MAGIC.size + 57 || !b.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw NotABackup()
        val json = try { PasswordBox.open(b.copyOfRange(MAGIC.size, b.size), password, PURPOSE) } catch (e: PasswordBox.Wrong) { throw e } catch (e: PasswordBox.NoMemory) { throw e } catch (_: Exception) { throw NotABackup() }
        return try { portable(Codec.read(json)) } catch (_: Exception) { throw NotABackup() }
    }
    /** Without the app lock, a pause or an "expecting a call", which only make sense on the phone and the day they were set. */
    private fun portable(s: AppState) = s.copy(protect = true, waitingUntil = 0, lock = false, lockMinutes = AppState().lockMinutes)
}

/** The user's numbers as a plain table any spreadsheet can open, and numbers read out of nearly any file. */
object PlainList {
    const val FILE = "Blocked numbers.csv"; const val MAX = 5_000; const val MAX_BYTES = 3_000_000
    private const val HEAD = "number,name,action,list"
    /** [skipped] counts lines with digits that weren't a number that could be blocked. */
    class Found(val block: List<Entry>, val allow: List<Entry>, val skipped: Int, val more: Boolean) { val size get() = block.size + allow.size }

    fun write(s: AppState): String = buildString { append(HEAD).append("\r\n")
        fun row(e: Entry, list: String) { append(e.match); if (e.range) append('*'); append(',').append(quoted(e.label)).append(',').append(if (list == "allowed") "ring" else if (e.act == Act.CUT) "cut off" else "silent").append(',').append(list).append("\r\n") }
        s.blocked.forEach { row(it, "blocked") }; s.allowed.forEach { row(it, "allowed") } }
    private fun quoted(t: String) = if (t.any { it in ",\"\r\n;" }) "\"" + t.replace("\"", "\"\"") + "\"" else t

    fun read(text: String): Found {
        val block = LinkedHashMap<String, Entry>(); val allow = LinkedHashMap<String, Entry>(); var skipped = 0; var more = false
        fun put(e: Entry, ring: Boolean) { val to = if (ring) allow else block; if (e.id in block || e.id in allow) return; if (block.size + allow.size >= MAX) more = true else to[e.id] = e }
        val lines = text.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.toList(); val ours = lines.firstOrNull()?.trim()?.lowercase()?.replace(" ", "")?.replace(';', ',') == HEAD
        for (line in if (ours) lines.drop(1) else lines) {
            val cells = cells(line); val ring = ours && cells.getOrNull(3)?.trim().equals("allowed", true); val act = if (ours && cells.getOrNull(2)?.trim().equals("silent", true)) Act.SILENCE else Act.CUT
            val at = number(cells, ours)
            if (at != null) { val label = if (ours) cells.getOrNull(1).orEmpty() else cells.filterIndexed { i, c -> i != at.first && c.any(Char::isLetter) }.firstOrNull().orEmpty(); put(at.second.copy(label = label.trim().take(40), act = act), ring) }
            else { val all = Numbers.find(line); if (all.isEmpty()) { if (line.count { it.isDigit() } >= 3) skipped++ } else all.forEach { put(Entry(it), false) } }
        }
        return Found(block.values.toList(), allow.values.toList(), skipped, more)
    }
    private fun looksDialled(c: String) = c.isNotEmpty() && c.any { it.isDigit() } && c.all { it.isDigit() || it in "+ ()-.*\u00A0" }
    /** Which cell holds the phone number, and the number itself. A full number is preferred to a short code, which could just be a row's own count. */
    private fun number(cells: List<String>, ours: Boolean): Pair<Int, Entry>? {
        val all = cells.withIndex().map { (i, c) -> i to c.trim().trim('\'') }.filter { looksDialled(it.second) && it.second.count { c -> c.isDigit() } <= 17 }; if (ours) return all.firstOrNull { it.first == 0 }?.let { (i, c) -> entry(c)?.let { i to it } }
        val made = all.mapNotNull { (i, c) -> entry(c)?.let { i to it } }
        return made.firstOrNull { it.second.range } ?: made.firstOrNull { it.second.match.startsWith("+") && !Numbers.fake(it.second.match) } ?: made.firstOrNull { it.second.match.startsWith("+") } ?: made.firstOrNull().takeIf { cells.size == 1 }
    }
    private fun entry(c: String): Entry? = if (c.endsWith("*")) Numbers.prefix(c.dropLast(1))?.let { Entry(it, true) } else if ('*' in c || !Numbers.complete(c)) null else Numbers.key(c).takeIf { !Numbers.emergency(it) }?.let { Entry(it) }

    /** Splits a line of a table, whichever of comma, semicolon or tab it uses, minding quotes. */
    private fun cells(line: String): List<String> { val out = ArrayList<String>(); val b = StringBuilder(); var inside = false; var i = 0
        while (i < line.length) { val c = line[i]; when { inside && c == '"' && line.getOrNull(i + 1) == '"' -> { b.append('"'); i++ }; c == '"' && (inside || b.isBlank()) -> inside = !inside; !inside && c in ",;\t" -> { out += b.toString(); b.setLength(0) }; else -> b.append(c) }; i++ }
        out += b.toString(); return out }
}
