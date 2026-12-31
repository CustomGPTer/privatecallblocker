// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

import java.io.InputStream

/**
 * Which UK numbers Ofcom has given out, from the list inside the app (see tools/ofcom). A caller showing a number that
 * was never given to anyone has made it up. Until the list is loaded, or if it can't be, nothing is ever called made up.
 */
object Issued {
    private const val WIDTH = 8
    /** After this long the list may be missing newly issued numbers, so a match rings silently instead of being cut off. */
    const val FRESH_DAYS = 180

    private class Stretches(val from: IntArray, val to: IntArray) {
        /** Whether any number from [a] up to but not including [b] is in here. */
        fun touches(a: Int, b: Int): Boolean { val i = from.binarySearch(a).let { if (it >= 0) it else -it - 2 }; return (i >= 0 && to[i] > a) || (i + 1 < from.size && from[i + 1] < b) }
    }
    private class Book(val real: Stretches, val listed: Stretches, val day: Long)
    @Volatile private var book: Book? = null

    /** The day the list was published, counted from 1970, or null when there isn't one. */
    val day: Long? get() = book?.day
    fun old(now: Long) = book?.let { now / 86_400_000L - it.day > FRESH_DAYS } == true

    fun load(s: InputStream) { val b = s.use { it.readBytes() }; var i = 4; require(b.size > 8 && String(b, 0, 4, Charsets.US_ASCII) == "OFC1")
        fun next(): Int { var n = 0; var shift = 0; while (true) { val x = b[i++].toInt(); n = n or ((x and 127) shl shift); if (x >= 0) return n; shift += 7 } }
        fun list(): Stretches { val n = next(); val from = IntArray(n); val to = IntArray(n); var at = 0; for (k in 0 until n) { from[k] = at + next(); to[k] = from[k] + next(); at = to[k] }; return Stretches(from, to) }
        val day = next().toLong(); book = Book(list(), list(), day) }
    internal fun forget() { book = null }

    /** The part of the list a UK number falls in, or null for any other number. */
    private fun span(key: String): IntRange? { if (!key.startsWith("+44")) return null; val d = key.drop(3).take(WIDTH); if (d.length < 6 || !d.all { it in '0'..'9' }) return null
        var size = 1; repeat(WIDTH - d.length) { size *= 10 }; val a = d.toInt() * size; return a until a + size }
    /** True when Ofcom lists this number and hasn't given it to anyone. */
    fun never(key: String): Boolean { val b = book ?: return false; val r = span(key) ?: return false; return b.listed.touches(r.first, r.last + 1) && !b.real.touches(r.first, r.last + 1) }
    /** True when this number is in a block Ofcom has given out. */
    fun given(key: String): Boolean { val b = book ?: return false; val r = span(key) ?: return false; return b.real.touches(r.first, r.last + 1) }
}
