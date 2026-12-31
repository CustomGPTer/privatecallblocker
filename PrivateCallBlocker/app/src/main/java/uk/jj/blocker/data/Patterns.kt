// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

/** A run of numbers worth offering to block: [stem] is how they all start, and [found] is how many of the user's own blocked numbers are in it. */
data class Pattern(val stem: String, val found: Int) { val entry get() = Entry(stem, true) }

/**
 * Notices when the numbers someone blocks have a start in common, which is how one nuisance company with a block of
 * numbers looks. It only ever offers. Two numbers have to share all but their last three digits, or three numbers all
 * but their last four, so two unlucky strangers don't set it off.
 */
fun patterns(s: AppState): List<Pattern> {
    val ranges = s.blocked.filter { it.range }; val own = s.blocked.filter { !it.range && it.match.startsWith("+") && ranges.none { r -> r.covers(it.match) } }; if (own.size < 2) return emptyList()
    val found = listOf(3 to 2, 4 to 3).flatMap { (off, need) -> own.groupBy { Numbers.neighbours(it.match, off) }.filter { (stem, all) -> stem != null && all.size >= need && Entry(stem, true).id !in s.passed }.map { Pattern(it.key!!, it.value.size) } }
    // The wider run is only worth offering when it catches more than the narrower one inside it.
    return found.filter { p -> found.none { q -> q !== p && ((p.stem.startsWith(q.stem) && q.found > p.found) || (q.stem.startsWith(p.stem) && q.found >= p.found)) } }.sortedByDescending { it.found }
}
/** The pattern a number has just become part of, if any. */
fun pattern(s: AppState, key: String): Pattern? = patterns(s).firstOrNull { key.startsWith(it.stem) }
