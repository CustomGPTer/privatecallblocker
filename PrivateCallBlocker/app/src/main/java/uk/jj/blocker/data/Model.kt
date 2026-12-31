// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

import org.json.JSONArray
import org.json.JSONObject

/** What happens to a call that's stopped. */
enum class Act { CUT, SILENCE }

/** One number, or every number starting the same way, chosen by the user. [match] is how it's compared; it's never shown as it is. */
data class Entry(val match: String, val range: Boolean = false, val label: String = "", val act: Act = Act.CUT, val added: Long = 0, val hits: Int = 0, val last: Long = 0) {
    val id get() = if (range) "$match*" else match
    fun covers(key: String) = if (range) key.startsWith(match) else key == match
}

/** The optional extras. All of them are off until the user switches them on. */
enum class Rule { WITHHELD, FOREIGN, PREMIUM, FAKE, UNKNOWN }
/** One extra. [from] and [to] are minutes after midnight, for an extra that only works at certain hours. A [from] below 0 means all the time. */
data class RuleSet(val on: Boolean = false, val act: Act = Act.SILENCE, val from: Int = -1, val to: Int = -1) {
    val timed get() = from >= 0 && to >= 0 && from != to
    /** Hours can run past midnight, such as 22:00 to 07:00. */
    fun works(minute: Int) = !timed || if (from < to) minute in from until to else minute >= from || minute < to
}

/** Why a call was stopped or let through. */
enum class Why { OK, OWN, RANGE, ALLOWED, CONTACT, RANG, WAITING, REPEAT, EMERGENCY, OFF, WITHHELD, FOREIGN, PREMIUM, FAKE, UNISSUED, UNKNOWN }

/** One call from a number that isn't in the phone's contacts, or from a contact the user has blocked. An empty [number] means it was withheld. */
data class CallRecord(val at: Long, val number: String, val act: Act?, val why: Why, val by: String = "")

enum class After { CARD, NOTICE, OFF }

data class AppState(
    val blocked: List<Entry> = emptyList(), val allowed: List<Entry> = emptyList(), val rules: Map<Rule, RuleSet> = emptyMap(), val countries: Set<String> = emptySet(),
    val protect: Boolean = true, val waitingUntil: Long = 0, val repeat: Boolean = true, val rang: Boolean = true,
    val calls: List<CallRecord> = emptyList(), val dialled: Map<String, Long> = emptyMap(), val stopped: Int = 0,
    val after: After = After.CARD, val tell: Boolean = true, val keepDays: Int = 90,
    val theme: String = "system", val opening: Boolean = true, val setUp: Boolean = false, val tips: Set<String> = emptySet(),
    /** [lock] asks for a fingerprint or the phone's PIN to open the app. It never holds up a call. [passed] is the number patterns the user has said no to. */
    val lock: Boolean = false, val lockMinutes: Int = 1, val simple: Boolean = false, val passed: Set<String> = emptySet(),
    /** How many calls were stopped on each of the last seven days, so the count is right even when no history is kept. It never holds a number. */
    val tally: Map<Long, Int> = emptyMap(),
) {
    fun rule(r: Rule) = rules[r] ?: RuleSet()
    val rulesOn get() = Rule.entries.count { rule(it).on }
    fun waiting(now: Long) = waitingUntil > now
    /** How many calls were stopped in the last week. */
    fun week(now: Long): Int { val today = dayOf(now); return maxOf(calls.count { it.act != null && now - it.at < 7 * 86_400_000L }, tally.filterKeys { today - it in 0..6 }.values.sum()) }
    fun entry(id: String) = blocked.firstOrNull { it.id == id } ?: allowed.firstOrNull { it.id == id }
}

/** Turns everything the app knows into text and back, for the encrypted file. */
object Codec {
    private fun entry(e: Entry) = JSONObject().put("m", e.match).put("r", e.range).put("l", e.label).put("a", e.act.name).put("t", e.added).put("h", e.hits).put("s", e.last)
    private fun entry(o: JSONObject) = Entry(o.getString("m"), o.optBoolean("r"), o.optString("l"), pick(o.optString("a"), Act.CUT), o.optLong("t"), o.optInt("h"), o.optLong("s"))
    private inline fun <reified T : Enum<T>> pick(name: String, other: T): T = enumValues<T>().firstOrNull { it.name == name } ?: other
    private fun <T> JSONArray?.each(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }
    private fun JSONArray?.words(): Set<String> = if (this == null) emptySet() else (0 until length()).map { getString(it) }.toSet()

    fun write(s: AppState): ByteArray = JSONObject().put("v", 1)
        .put("blocked", JSONArray(s.blocked.map(::entry))).put("allowed", JSONArray(s.allowed.map(::entry)))
        .put("rules", JSONObject().apply { s.rules.forEach { (k, v) -> put(k.name, JSONObject().put("on", v.on).put("a", v.act.name).put("f", v.from).put("u", v.to)) } }).put("countries", JSONArray(s.countries.toList()))
        .put("protect", s.protect).put("waiting", s.waitingUntil).put("repeat", s.repeat).put("rang", s.rang)
        .put("calls", JSONArray(s.calls.map { JSONObject().put("t", it.at).put("n", it.number).put("a", it.act?.name ?: "").put("w", it.why.name).put("b", it.by) }))
        .put("dialled", JSONObject().apply { s.dialled.forEach { (k, v) -> put(k, v) } }).put("stopped", s.stopped)
        .put("after", s.after.name).put("tell", s.tell).put("keep", s.keepDays).put("theme", s.theme).put("opening", s.opening).put("setUp", s.setUp).put("tips", JSONArray(s.tips.toList()))
        .put("lock", s.lock).put("lockMins", s.lockMinutes).put("simple", s.simple).put("passed", JSONArray(s.passed.toList())).put("tally", JSONObject().apply { s.tally.forEach { (k, v) -> put(k.toString(), v) } })
        .toString().toByteArray()

    fun read(b: ByteArray): AppState { val o = JSONObject(b.decodeToString()); val d = AppState()
        val s = AppState(
            o.optJSONArray("blocked").each(::entry), o.optJSONArray("allowed").each(::entry),
            o.optJSONObject("rules")?.let { r -> Rule.entries.mapNotNull { k -> r.optJSONObject(k.name)?.let { k to RuleSet(it.optBoolean("on"), pick(it.optString("a"), Act.SILENCE), it.optInt("f", -1), it.optInt("u", -1)) } }.toMap() }.orEmpty(), o.optJSONArray("countries").words(),
            o.optBoolean("protect", true), o.optLong("waiting"), o.optBoolean("repeat", true), o.optBoolean("rang", true),
            o.optJSONArray("calls").each { CallRecord(it.getLong("t"), it.optString("n"), Act.entries.firstOrNull { a -> a.name == it.optString("a") }, pick(it.optString("w"), Why.OK), it.optString("b")) },
            o.optJSONObject("dialled")?.let { m -> m.keys().asSequence().associateWith { m.getLong(it) } }.orEmpty(), o.optInt("stopped"),
            pick(o.optString("after"), d.after), o.optBoolean("tell", true), o.optInt("keep", 90), o.optString("theme", "system"), o.optBoolean("opening", true), o.optBoolean("setUp"), o.optJSONArray("tips").words(),
            o.optBoolean("lock"), o.optInt("lockMins", 1), o.optBoolean("simple"), o.optJSONArray("passed").words(),
            o.optJSONObject("tally")?.let { m -> m.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to m.optInt(k) } }.toMap() }.orEmpty(),
        )
        // Saved before the daily count was kept, so it starts from the history.
        return if (o.has("tally")) s else s.copy(tally = s.calls.filter { it.act != null }.groupingBy { dayOf(it.at) }.eachCount()) }
}
