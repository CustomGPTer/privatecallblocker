// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

import java.time.Instant
import java.time.ZoneId

/** What to do with a call. A null [act] lets it ring. */
data class Verdict(val act: Act?, val why: Why, val entry: Entry? = null)

const val REPEAT_MS = 5 * 60_000L
const val RANG_MS = 30L * 24 * 3_600_000

/**
 * The one place that decides whether a call gets through. The numbers the user picked always come first, and the
 * optional extras are only looked at after everything that could make a call welcome.
 */
fun decide(s: AppState, number: String, contact: Boolean, now: Long): Verdict {
    if (!s.protect) return Verdict(null, Why.OFF)
    if (number.isNotEmpty()) {
        if (Numbers.emergency(number)) return Verdict(null, Why.EMERGENCY)
        // The most exact choice wins: one number beats a range, and a longer range beats a shorter one.
        val stop = s.blocked.filter { it.covers(number) }.maxByOrNull { if (it.range) it.match.length else 100 }
        val pass = s.allowed.filter { it.covers(number) }.maxByOrNull { if (it.range) it.match.length else 100 }
        if (pass != null && (stop == null || !pass.range || (stop.range && pass.match.length >= stop.match.length))) return Verdict(null, Why.ALLOWED, pass)
        if (stop != null) return if (stop.range && contact) Verdict(null, Why.CONTACT) else Verdict(stop.act, if (stop.range) Why.RANGE else Why.OWN, stop)
        if (contact) return Verdict(null, Why.CONTACT)
        if (s.rang && s.dialled[number]?.let { now - it < RANG_MS } == true) return Verdict(null, Why.RANG)
    }
    val (rule, why) = rule(s, number, minuteOf(now)) ?: return Verdict(null, Why.OK)
    if (s.waiting(now)) return Verdict(null, Why.WAITING)
    if (s.repeat && number.isNotEmpty() && !madeUp(s, number, now) && s.calls.any { it.number == number && now - it.at in 0 until REPEAT_MS }) return Verdict(null, Why.REPEAT)
    // An old list may not know about new numbers yet, so it's never enough to cut anyone off.
    return Verdict(if (why == Why.UNISSUED && Issued.old(now)) Act.SILENCE else s.rule(rule).act, why)
}

/** A number nobody has can be shown again and again, so ringing twice doesn't earn it anything. A match on an old list isn't sure enough for that. */
private fun madeUp(s: AppState, n: String, now: Long) = s.rule(Rule.FAKE).let { it.on && it.works(minuteOf(now)) } && (Numbers.fake(n) || (Issued.never(n) && !Issued.old(now)))

/**
 * Whether to ask "Who was that?" about [n], whose call has just ended. Android says when any call with someone unsaved
 * ends, including one the user made, and one that rang without a sound because they asked for that.
 */
fun askAbout(s: AppState, n: String, last: CallRecord?, answered: Boolean, now: Long): Boolean { if (!s.setUp || s.after == After.OFF || Numbers.emergency(n) || s.blocked.any { it.covers(n) } || s.allowed.any { it.covers(n) }) return false
    val came = last?.takeIf { it.number == n } ?: s.calls.firstOrNull { it.number == n }; val rang = s.dialled[n]
    if (rang != null && rang > (came?.at ?: 0) && now - rang < 6 * 3_600_000L) return false
    return answered || came?.act != Act.SILENCE }

/** The day on the phone's own calendar, counted from 1970. */
fun dayOf(at: Long): Long = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

/** Minutes since midnight on the phone's own clock. */
fun minuteOf(at: Long): Int = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }

/** The first switched-on extra that this call matches at this time of day, and why. */
private fun rule(s: AppState, n: String, minute: Int): Pair<Rule, Why>? = Rule.entries.firstNotNullOfOrNull { r -> if (!s.rule(r).on || !s.rule(r).works(minute)) null else when (r) {
    Rule.WITHHELD -> Why.WITHHELD.takeIf { n.isEmpty() }
    Rule.FOREIGN -> Why.FOREIGN.takeIf { n.isNotEmpty() && Numbers.foreign(n) && Numbers.region(n) !in s.countries }
    Rule.PREMIUM -> Why.PREMIUM.takeIf { n.isNotEmpty() && Numbers.premium(n) }
    Rule.FAKE -> if (n.isEmpty()) null else if (Numbers.fake(n)) Why.FAKE else Why.UNISSUED.takeIf { Issued.never(n) }
    Rule.UNKNOWN -> Why.UNKNOWN
}?.let { r to it } }
