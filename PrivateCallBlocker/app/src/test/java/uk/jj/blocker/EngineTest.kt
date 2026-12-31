// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker

import android.net.Uri
import android.telecom.CallScreeningService
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.blocker.call.ScreenService
import uk.jj.blocker.data.*
import uk.jj.blocker.security.DeviceSeal
import uk.jj.blocker.security.SecureFile
import java.io.File
import java.util.Locale

/** The rules that decide whether a phone rings. Every number here is from the ranges Ofcom keeps for TV and films. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class EngineTest {
    private val now = 1_800_000_000_000L; private val nuisance = "+441614960127"; private val other = "+441134960555"
    @Before fun uk() { Numbers.home = "GB"; Issued.forget(); java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/London")) }
    private fun ask(s: AppState, n: String, contact: Boolean = false, at: Long = now) = decide(s, Numbers.key(n), contact, at)
    private fun on(vararg r: Rule, act: Act = Act.SILENCE) = AppState(rules = r.associateWith { RuleSet(true, act) })

    @Test fun `every way of writing a number is the same number`() = listOf("0161 496 0127", "01614960127", "+44 161 496 0127", "0044 161 496 0127", "+44 (0)161 496 0127", "(0161) 496-0127", " 0161-496-0127 ").forEach { assertEquals(it, nuisance, Numbers.key(it)) }
    @Test fun `a new phone lets everything ring`() { listOf(nuisance, "", "+12025550143", "+449098790555", "123456789").forEach { assertNull(it, decide(AppState(), it, false, now).act) }; assertEquals(0, AppState().rulesOn) }
    @Test fun `a chosen number is cut off, however it arrives`() { val s = AppState(blocked = listOf(Entry(Numbers.key("0161 496 0127")))); listOf("01614960127", "+441614960127", "00441614960127").forEach { assertEquals(Verdict(Act.CUT, Why.OWN, s.blocked[0]), ask(s, it)) }; assertNull(ask(s, "0161 496 0128").act) }
    @Test fun `a chosen number can ring silently instead`() = assertEquals(Act.SILENCE, ask(AppState(blocked = listOf(Entry(nuisance, act = Act.SILENCE))), nuisance).act)
    @Test fun `a chosen contact is stopped once the app can see contacts`() = assertEquals(Act.CUT, ask(AppState(blocked = listOf(Entry(nuisance))), nuisance, contact = true).act)

    @Test fun `half a number isn't a number`() { listOf("", "0", "016", "0161", "0161 4", "0161 49", "0161 496", "0161 496 0", "0161 496 012", "+44", "+44 161 496", "12").forEach { assertFalse(it, Numbers.complete(it)) }; listOf("0161 496 0127", "0800 1111", "60006", "150", "07700 900123", "+1 202 555 0143", "+33 1 99 00 12 34").forEach { assertTrue(it, Numbers.complete(it)) }; assertEquals("60006", Numbers.key("60006")); assertEquals("60006", Numbers.pretty("60006")) }
    @Test fun `ranges`() { assertEquals("+44203812", Numbers.prefix("0203 812")); assertEquals("+44203812", Numbers.prefix("+44 (0)203 812")); assertEquals("+44203812", Numbers.prefix("0044203812")); assertEquals("+234", Numbers.prefix("+234")); assertEquals("+3906", Numbers.prefix("+39 06"))
        listOf("", "0", "07".dropLast(1), "02", "+44", "+440", "+44 (0)2", "+", "00").forEach { assertNull("$it is too wide", Numbers.prefix(it)) }
        val s = AppState(blocked = listOf(Entry("+44161496", true))); assertEquals(Why.RANGE, ask(s, "0161 496 0999").why); assertNull(ask(s, "0161 495 0999").act); assertEquals(10_000L, Numbers.span("+44161496")); assertEquals(1_000L, Numbers.span("+441614960")) }
    @Test fun `a range never stops someone saved`() = assertNull(ask(AppState(blocked = listOf(Entry("+44161496", true))), nuisance, contact = true).act)
    @Test fun `the more exact choice wins`() { val wide = Entry("+44161", true); val near = Entry("+441614960", true); assertNull(ask(AppState(blocked = listOf(wide), allowed = listOf(near)), nuisance).act); assertEquals(Act.CUT, ask(AppState(blocked = listOf(near), allowed = listOf(wide)), nuisance).act)
        assertNull(ask(AppState(blocked = listOf(wide, near), allowed = listOf(Entry(nuisance))), nuisance).act); assertEquals(Act.CUT, ask(AppState(blocked = listOf(Entry(nuisance)), allowed = listOf(wide)), nuisance).act) }
    @Test fun `neighbours keep the area code`() { assertEquals("+441614960", Numbers.neighbours(nuisance, 3)); assertEquals("+44161496012", Numbers.neighbours(nuisance, 1)); assertNull(Numbers.neighbours("60006", 2)); assertNull(Numbers.neighbours(nuisance, 9)) }

    @Test fun `always allow beats every extra`() { val s = on(*Rule.entries.toTypedArray(), act = Act.CUT).copy(allowed = listOf(Entry(other))); assertEquals(Why.ALLOWED, ask(s, other).why); assertNull(ask(s, other).act); assertEquals(Act.CUT, ask(s, nuisance).act) }
    @Test fun `withheld`() { assertEquals(Verdict(Act.SILENCE, Why.WITHHELD), decide(on(Rule.WITHHELD), "", false, now)); assertNull(ask(on(Rule.WITHHELD), nuisance).act) }
    @Test fun `abroad, except ticked countries`() { val s = on(Rule.FOREIGN); assertEquals(Why.FOREIGN, ask(s, "+1 202 555 0143").why); assertNull(ask(s, nuisance).act); assertNull(ask(s, "+447700900123").act); assertNull("Jersey counts as home", ask(s, "+44 1534 496000").act); assertNull(ask(s.copy(countries = setOf("US")), "+1 202 555 0143").act); assertNotNull(ask(s.copy(countries = setOf("US")), "+33 1 99 00 12 34").act) }
    @Test fun `premium`() { val s = on(Rule.PREMIUM); assertEquals(Why.PREMIUM, ask(s, "0909 879 0555").why); assertEquals(Why.PREMIUM, ask(s, "070 1234 5678").why); listOf("0800 11 11", "0345 600 6000", nuisance, "07700 900123").forEach { assertNull(it, ask(s, it).act) } }
    @Test fun `made-up numbers`() { val s = on(Rule.FAKE); assertEquals(Why.FAKE, ask(s, "+44 1234").why); assertEquals(Why.FAKE, ask(s, "+44 5000 000 000").why); assertEquals(Why.FAKE, ask(s, "+44 161 496 01277777").why); listOf(nuisance, "07400 123456", "60006", "150", "+1 202 555 0143").forEach { assertNull(it, ask(s, it).act) } }
    @Test fun `contacts only`() { val s = on(Rule.UNKNOWN); assertEquals(Act.SILENCE, ask(s, nuisance).act); assertNull(ask(s, nuisance, contact = true).act); assertEquals(Act.SILENCE, decide(s, "", false, now).act) }

    @Test fun `emergency numbers always ring`() { val s = on(*Rule.entries.toTypedArray(), act = Act.CUT).copy(blocked = listOf(Entry("999"), Entry("112"), Entry("111"))); listOf("999", "112", "111", "101").forEach { assertEquals(it, Why.EMERGENCY, ask(s, it).why) } }
    @Test fun `ringing twice gets past the extras but never past the list`() { val s = on(Rule.UNKNOWN).copy(calls = listOf(CallRecord(now - 60_000, nuisance, Act.SILENCE, Why.UNKNOWN))); assertEquals(Why.REPEAT, ask(s, nuisance).why); assertEquals(Act.SILENCE, ask(s, other).act); assertEquals(Act.SILENCE, ask(s, nuisance, at = now + 10 * 60_000).act); assertEquals(Act.SILENCE, ask(s.copy(repeat = false), nuisance).act); assertEquals(Act.CUT, ask(s.copy(blocked = listOf(Entry(nuisance))), nuisance).act)
        assertEquals("a withheld caller can't be told apart from another", Act.SILENCE, decide(on(Rule.WITHHELD).copy(calls = listOf(CallRecord(now - 1, "", Act.SILENCE, Why.WITHHELD))), "", false, now).act) }
    @Test fun `numbers the user has rung get through`() { val s = on(Rule.UNKNOWN).copy(dialled = mapOf(nuisance to now - 86_400_000L)); assertEquals(Why.RANG, ask(s, nuisance).why); assertNotNull(ask(s.copy(rang = false), nuisance).act); assertNotNull(ask(s, nuisance, at = now + RANG_MS).act); assertEquals(Act.CUT, ask(s.copy(blocked = listOf(Entry(nuisance))), nuisance).act) }
    @Test fun `expecting a call`() { val s = on(Rule.UNKNOWN, Rule.WITHHELD).copy(waitingUntil = now + 1_000, blocked = listOf(Entry(other))); assertEquals(Why.WAITING, ask(s, nuisance).why); assertNull(decide(s, "", false, now).act); assertEquals(Act.CUT, ask(s, other).act); assertNotNull(ask(s, nuisance, at = now + 1_001).act) }
    @Test fun `paused means everything rings`() = assertEquals(Verdict(null, Why.OFF), ask(on(Rule.UNKNOWN).copy(protect = false, blocked = listOf(Entry(nuisance))), nuisance))

    @Test fun `finding numbers in a message`() { assertEquals(listOf(nuisance, "+447700900123", "+12025550143"), Numbers.find("Call me on 0161 496 0127, or 07700 900123. In the US it's +1 202-555-0143. Again: 01614960127. Order 12, on 2026-12-31 at 10:30.")); assertEquals(emptyList<String>(), Numbers.find("no numbers here")) }
    @Test fun `places`() { assertEquals("Manchester", Numbers.place(nuisance, Locale.UK)); assertEquals("Leeds", Numbers.place(other, Locale.UK)); assertEquals("", Numbers.place("+447700900123", Locale.UK)); assertEquals("France", Numbers.place("+33199001234", Locale.UK)); assertEquals("0161 496 0127", Numbers.pretty(nuisance)); assertEquals("+1 202-555-0143", Numbers.pretty("+12025550143")) }
    @Test fun `other countries`() { Numbers.home = "DE"; assertEquals("+4930123456", Numbers.key("030 123456")); assertTrue(Numbers.foreign(nuisance)); assertEquals("+4930", Numbers.prefix("030")); Numbers.home = "IT"; assertEquals("+390612345678", Numbers.key("06 1234 5678")); assertEquals("+3906", Numbers.prefix("06")); Numbers.home = "US"; assertEquals("+12025550143", Numbers.key("(202) 555-0143")); assertEquals("+1202555", Numbers.prefix("202 555")) }

    @Test fun `what Android hands over`() {
        fun n(u: String?): String? = ScreenService.numberOf(if (u == null) null else Uri.parse(u))
        assertEquals("", n(null)); assertEquals("", n("tel:")); assertEquals("", n("tel:-2")); assertEquals("", n("tel:unknown")); assertNull(n("sip:someone@example.com")); assertEquals("+441614960127", n("tel:%2B441614960127")) }
    @Test fun `what Android is told`() {
        fun flags(v: Verdict): List<Boolean> { val r = ScreenService.answer(v); return listOf(r.disallowCall, r.rejectCall, r.silenceCall) }
        assertEquals(listOf(true, true, false), flags(Verdict(Act.CUT, Why.OWN))); assertEquals(listOf(false, false, true), flags(Verdict(Act.SILENCE, Why.WITHHELD))); assertEquals(listOf(false, false, false), flags(Verdict(null, Why.OK))) }

    @Test fun `everything survives being saved`() { val s = AppState(listOf(Entry(nuisance, false, "PPI \"caller\" & co ü", Act.SILENCE, 5, 3, 9), Entry("+44203812", true)), listOf(Entry(other)), mapOf(Rule.FOREIGN to RuleSet(true, Act.CUT), Rule.WITHHELD to RuleSet(false, Act.SILENCE, 1320, 420)), setOf("FR", "ES"), false, 77, false, false, listOf(CallRecord(1, "", Act.SILENCE, Why.WITHHELD), CallRecord(2, nuisance, null, Why.OK, "x")), mapOf(other to 4L), 12, After.NOTICE, false, 30, "black", false, true, setOf("a"), true, 5, true, setOf("+44161496*")); assertEquals(s, Codec.read(Codec.write(s))); assertEquals(AppState(), Codec.read("{}".toByteArray())) }

    private class Fake : DeviceSeal { var gone = false; override fun seal(data: ByteArray) = data.map { (it.toInt() xor 90).toByte() }.toByteArray(); override fun open(sealed: ByteArray): ByteArray { check(!gone); return seal(sealed) }; override fun forget() { gone = true } }
    @Test fun `the file is encrypted, and a damaged one is never mistaken for an empty one`() { val dir = File.createTempFile("guard", "").let { it.delete(); it.mkdirs(); it }; val seal = Fake(); assertNull(SecureFile(dir, seal).read()); SecureFile(dir, seal).write("0161 496 0127".toByteArray()); assertFalse("0161" in File(dir, "data.bin").readBytes().toString(Charsets.ISO_8859_1)); assertEquals("0161 496 0127", SecureFile(dir, seal).read()!!.decodeToString())
        File(dir, "data.bin").let { f -> f.writeBytes(f.readBytes().also { it[20] = (it[20] + 1).toByte() }) }; assertThrows(SecureFile.Unreadable::class.java) { SecureFile(dir, seal).read() }; SecureFile(dir, seal).erase(); assertTrue(seal.gone); assertEquals(0, dir.list()!!.size); dir.delete() }

    @Test fun `the lists never disagree`() { Repo.preview(AppState()); Repo.block(Entry(nuisance, label = "PPI")); Repo.record(nuisance, decide(Repo.state, nuisance, false, now), now); assertEquals(1, Repo.state.blocked[0].hits); assertEquals(1, Repo.state.stopped); Repo.allow(Entry(nuisance)); assertEquals(0, Repo.state.blocked.size); assertEquals("PPI", Repo.state.allowed[0].label); Repo.block(Entry(nuisance)); assertEquals(0, Repo.state.allowed.size); assertEquals(1, Repo.state.blocked.size); Repo.remove(nuisance); assertEquals(0, Repo.state.blocked.size) }
    @Test fun `old calls are forgotten`() { Repo.preview(AppState(keepDays = 30, calls = listOf(CallRecord(now - 31 * 86_400_000L, other, null, Why.OK), CallRecord(now - 29 * 86_400_000L, other, null, Why.OK)))); Repo.record(nuisance, Verdict(null, Why.OK), now); assertEquals(2, Repo.state.calls.size) }

    // Ofcom's list
    private fun list() = Issued.load(File("src/main/res/raw/ofcom.bin").inputStream())
    @Test fun `the packed list agrees with Ofcom's own files`() { list(); val rows = File("src/test/resources/ofcom_sample.csv").readLines(); assertEquals(600, rows.size); rows.forEach { val (n, real) = it.split(','); assertEquals(n, real == "1", Issued.given(n)); assertEquals(n, real == "0", Issued.never(n)) } }
    @Test fun `numbers that belong to people are never called made up`() { list(); listOf("0800 1111", "116 123", "101", "111", "60006", "0345 600 6000", "01534 440000", "07781 123456", "07624 123456", "07797 712345", "0161 234 5000", "020 7219 4272", "0808 800 5000", "0300 123 1100", "0897 900 1234", "+1 202 555 0143").forEach { n -> val k = Numbers.key(n); assertFalse(n, Issued.never(k)); assertFalse(n, Numbers.fake(k)); assertNull(n, ask(on(Rule.FAKE, act = Act.CUT), n).act) } }
    @Test fun `numbers nobody has are caught, but only while the extra is on`() { list(); val fresh = Issued.day!! * 86_400_000L + 1; listOf(nuisance, "07700 900123", "020 7946 0123").forEach { n -> ask(on(Rule.FAKE, act = Act.CUT), n, at = fresh).let { v -> assertEquals(n, Act.CUT, v.act); assertTrue(n, v.why == Why.UNISSUED || v.why == Why.FAKE) }; assertNull(n, ask(AppState(), n, at = fresh).act) }; assertNull(ask(on(Rule.FAKE).copy(allowed = listOf(Entry(nuisance))), nuisance, at = fresh).act) }
    @Test fun `an old list never cuts anyone off`() { list(); val day = 86_400_000L; val s = on(Rule.FAKE, act = Act.CUT); assertEquals(Act.CUT, ask(s, nuisance, at = (Issued.day!! + 180) * day).act); assertEquals(Act.SILENCE, ask(s, nuisance, at = (Issued.day!! + 181) * day).act); assertEquals("impossible numbers don't depend on the list", Act.CUT, ask(s, "+44 1234", at = (Issued.day!! + 900) * day).act) }
    @Test fun `without the list nothing is called unissued`() { assertFalse(Issued.never(nuisance)); assertNull(ask(on(Rule.FAKE), nuisance).act); assertThrows(Exception::class.java) { Issued.load("nonsense!!".byteInputStream()) }; assertFalse(Issued.never(nuisance)); list(); assertFalse(Issued.never("+12025550143")); assertFalse(Issued.never("+4416")); assertFalse(Issued.never("")) }

    @Test fun `ringing twice doesn't help a made-up number`() { list(); val fresh = Issued.day!! * 86_400_000L + 1; fun twice(s: AppState, n: String, at: Long) = decide(s.copy(calls = listOf(CallRecord(at - 60_000, n, Act.SILENCE, Why.FAKE))), n, false, at)
        assertEquals(Verdict(Act.CUT, Why.UNISSUED), twice(on(Rule.FAKE, act = Act.CUT), nuisance, fresh)); assertEquals(Act.CUT, twice(on(Rule.FAKE, act = Act.CUT), "+441234", fresh).act); assertEquals("even when another extra stopped it first", Why.FOREIGN, twice(on(Rule.FOREIGN, Rule.FAKE), "+120255501430000", fresh).why)
        assertEquals("a real number still gets through", Why.REPEAT, twice(on(Rule.FAKE, Rule.UNKNOWN), "+441612345000", fresh).why); assertEquals("with the extra off, it's like any other", Why.REPEAT, twice(on(Rule.UNKNOWN), nuisance, fresh).why); assertEquals("an old list isn't sure enough", Why.REPEAT, twice(on(Rule.FAKE), nuisance, (Issued.day!! + 200) * 86_400_000L).why) }

    // Hours
    private fun at(h: Int, m: Int = 0) = java.time.LocalDateTime.of(2027, 1, 20, h, m).atZone(java.time.ZoneId.of("Europe/London")).toInstant().toEpochMilli()
    @Test fun `hours, including past midnight`() { val night = AppState(rules = mapOf(Rule.WITHHELD to RuleSet(true, Act.CUT, 22 * 60, 7 * 60))); listOf(22 to 0, 23 to 59, 0 to 0, 6 to 59).forEach { (h, m) -> assertEquals("$h:$m", Act.CUT, decide(night, "", false, at(h, m)).act) }; listOf(7 to 0, 12 to 0, 21 to 59).forEach { (h, m) -> assertNull("$h:$m", decide(night, "", false, at(h, m)).act) }
        val work = AppState(rules = mapOf(Rule.WITHHELD to RuleSet(true, Act.CUT, 9 * 60, 17 * 60))); assertEquals(Act.CUT, decide(work, "", false, at(9)).act); assertNull(decide(work, "", false, at(17)).act); assertNull(decide(work, "", false, at(3)).act)
        assertEquals("the user's own list has no hours", Act.CUT, ask(night.copy(blocked = listOf(Entry(nuisance))), nuisance, at = at(12)).act) }
    @Test fun `an extra that's off for the day doesn't hide the next one`() { val s = AppState(rules = mapOf(Rule.WITHHELD to RuleSet(true, Act.CUT, 22 * 60, 7 * 60), Rule.UNKNOWN to RuleSet(true, Act.SILENCE))); assertEquals(Verdict(Act.SILENCE, Why.UNKNOWN), decide(s, "", false, at(12))); assertEquals(Verdict(Act.CUT, Why.WITHHELD), decide(s, "", false, at(23))) }

    // Patterns
    private fun own(vararg n: String) = AppState(blocked = n.map { Entry(it) })
    @Test fun `patterns`() { assertEquals(listOf(Pattern("+441614960", 2)), patterns(own(nuisance, "+441614960888", other))); assertEquals("one more, a little further away, widens it", listOf(Pattern("+44161496", 3)), patterns(own(nuisance, "+441614960888", "+441614961555")))
        assertEquals("two that far apart could be strangers", emptyList<Pattern>(), patterns(own(nuisance, "+441614961555"))); assertEquals(emptyList<Pattern>(), patterns(own("60006", "60007", "60008"))); assertEquals(emptyList<Pattern>(), patterns(own(nuisance)))
        val s = own(nuisance, "+441614960888"); assertEquals("a no is remembered", emptyList<Pattern>(), patterns(s.copy(passed = setOf("+441614960*")))); assertEquals("already covered", emptyList<Pattern>(), patterns(s.copy(blocked = s.blocked + Entry("+441614960", true)))); assertEquals(2, pattern(s, nuisance)!!.found); assertNull(pattern(s, other))
        Repo.preview(s); Repo.pass(patterns(s)[0]); assertEquals(emptyList<Pattern>(), patterns(Repo.state)); assertEquals(Act.CUT, ask(own(nuisance).copy(blocked = listOf(Pattern("+441614960", 2).entry)), "0161 496 0999").act) }

    // Backup and lists
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    @Test fun `the password check matches the published standard`() = assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659", hex(uk.jj.blocker.security.Argon2.hash(ByteArray(32) { 1 }, ByteArray(16) { 2 }, uk.jj.blocker.security.Argon2.Params(32, 3, 4), 32, ByteArray(8) { 3 }, ByteArray(12) { 4 })))
    @Test fun `a backup comes back whole, and only with its password`() { uk.jj.blocker.security.PasswordBox.choices = listOf(uk.jj.blocker.security.Argon2.Params(8192, 1, 1)); val pw = "three odd words 7".toCharArray(); val s = own(nuisance, other).copy(setUp = true, protect = false, waitingUntil = 9, lock = true, simple = true, countries = setOf("ES"), calls = listOf(CallRecord(5, nuisance, Act.CUT, Why.OWN))); val b = Backup.write(s, pw)
        assertEquals(s.copy(protect = true, waitingUntil = 0, lock = false), Backup.read(b, pw)); assertFalse("4960127" in b.toString(Charsets.ISO_8859_1)); assertThrows(uk.jj.blocker.security.PasswordBox.Wrong::class.java) { Backup.read(b, "three odd words 8".toCharArray()) }
        assertThrows(Backup.NotABackup::class.java) { Backup.read("hello".toByteArray(), pw) }; assertThrows(Backup.NotABackup::class.java) { Backup.read(b.copyOf(60), pw) }; assertThrows(Exception::class.java) { Backup.read(b.also { it[it.size - 3] = (it[it.size - 3] + 1).toByte() }, pw) }
        Repo.preview(AppState(lock = true, lockMinutes = 5)); Repo.restore(Backup.read(Backup.write(s, pw), pw)); assertTrue("this phone's own lock stays on", Repo.state.lock); assertEquals(5, Repo.state.lockMinutes); assertEquals(2, Repo.state.blocked.size) }
    @Test fun `a saved list reads back the same`() { val s = AppState(listOf(Entry(nuisance, label = "PPI, \"the\" pest; again"), Entry("+44203812", true, "Bank", Act.SILENCE), Entry("60006")), listOf(Entry(other, label = "Surgery"))); val f = PlainList.read("\uFEFF" + PlainList.write(s)); assertEquals(s.blocked, f.block); assertEquals(s.allowed, f.allow); assertEquals(0, f.skipped) }
    @Test fun `lists from other places`() {
        fun n(t: String) = PlainList.read(t).block.map { it.id }
        assertEquals(listOf(nuisance, other), n("0161 496 0127\n\n+44 113 496 0555\n01614960127\n")); assertEquals(listOf(nuisance, other), n("id;number;name\r\n1;01614960127;PPI\r\n2;0113 496 0555;Bank\r\n")); assertEquals("PPI", PlainList.read("1;01614960127;PPI").block[0].label)
        assertEquals("the way a spreadsheet mangles it", listOf(nuisance), n("441614960127")); assertEquals(listOf("+44203812*"), n("0203 812*")); assertEquals(listOf(nuisance), n("{\"blocked\":\"+441614960127\",\"since\":\"2026-12-31\"}")); assertEquals("emergency numbers are left out", listOf(nuisance), n("999\n112\n0161 496 0127")); assertEquals(emptyList<String>(), n("nothing to see")); assertEquals(1, PlainList.read("01614\nnotes").skipped)
        val many = PlainList.read((0 until 6000).joinToString("\n") { "0161496%04d".format(it % 10000) }); assertEquals(PlainList.MAX, many.size); assertTrue(many.more) }
    @Test fun `adding a list never disagrees with what's there`() { Repo.preview(AppState(listOf(Entry(nuisance, label = "PPI", hits = 4)), listOf(Entry(other)))); Repo.add(listOf(Entry(nuisance), Entry(other), Entry("+441214960888")), listOf(Entry("+441214960888"))); assertEquals(listOf(nuisance, other, "+441214960888"), Repo.state.blocked.map { it.id }); assertEquals("PPI", Repo.state.blocked[0].label); assertEquals(4, Repo.state.blocked[0].hits); assertEquals(0, Repo.state.allowed.size) }

    // App lock
    @Test fun `picking a contact or a file never sets off the lock`() { val g = uk.jj.blocker.security.Gate; Repo.preview(own(nuisance)); Repo.update { it.copy(lock = true, lockMinutes = 0) }; g.pass()
        // Android gives the app what was picked first, and only then brings it back on screen.
        g.hold(); g.left(); g.release(); g.back(); assertFalse("picked", g.shut)
        g.left(); g.back(); assertTrue("leaving afterwards still locks", g.shut); g.pass()
        g.hold(); g.release(); g.left(); g.back(); assertTrue("a picker that never opened holds nothing", g.shut); g.pass()
        g.hold(); g.left(); g.back(); assertFalse("back without picking", g.shut); g.left(); g.back(); assertTrue(g.shut); g.pass() }
    @Test fun `the lock covers the app, and never a call`() { val g = uk.jj.blocker.security.Gate; g.shutNow(); Repo.preview(own(nuisance)); assertFalse(g.shut); Repo.update { it.copy(lock = true, lockMinutes = 1) }; assertTrue(g.shut); assertEquals(Act.CUT, ask(Repo.state, nuisance).act); g.pass(); assertFalse(g.shut)
        fun away(ms: Long) { g.left(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms)); g.back() }
        away(59_000); assertFalse("back within a minute", g.shut); away(61_000); assertTrue(g.shut); g.pass(); g.hold(); away(5 * 60_000); assertFalse("choosing a file isn't leaving", g.shut); away(61_000); assertTrue(g.shut); g.pass(); Repo.update { it.copy(lockMinutes = 0) }; away(1); assertTrue(g.shut) }

    // Faults found after 1.0.0.
    @Test fun `countries that share a dialling code are still abroad`() { Numbers.home = "US"; val s = on(Rule.FOREIGN)
        listOf("+18762345678" to "JM", "+14165550123" to "CA", "+18092345678" to "DO").forEach { (n, r) -> assertEquals(n, Why.FOREIGN, ask(s, n).why); assertNull(n, ask(s.copy(countries = setOf(r)), n).act) }
        listOf("+12025550143", "+18002345678", "+19002345678").forEach { assertNull("$it isn't abroad", ask(s, it).act) }
        Numbers.home = "CA"; assertNull("a freephone number is nobody's country", ask(s, "+18002345678").act); assertEquals(Why.FOREIGN, ask(s, "+12025550143").why)
        Numbers.home = "RU"; assertEquals(Why.FOREIGN, ask(s, "+77012345678").why); assertNull(ask(s, "+79123456789").act) }
    @Test fun `only countries that count as abroad can be ticked`() { assertTrue(listOf("GG", "JE", "IM", "GB").none { it in Numbers.countries() }); assertTrue("FR" in Numbers.countries()); Numbers.home = "US"; assertTrue(listOf("CA", "JM", "GB").all { it in Numbers.countries() }) }
    @Test fun `a number with a country code nobody has is from abroad`() = assertEquals(Why.FOREIGN, ask(on(Rule.FOREIGN), "+999123456789").why)
    @Test fun `someone saved is only noted when they've been blocked`() { val k = uk.jj.blocker.call.ScreenService.Companion::keeps; val own = AppState(blocked = listOf(Entry(nuisance)), allowed = listOf(Entry(other)))
        assertFalse("paused", k(ask(own.copy(protect = false), nuisance, contact = true), true)); assertFalse("always allowed", k(ask(own, other, contact = true), true)); assertFalse(k(ask(on(Rule.UNKNOWN), nuisance, contact = true), true)); assertTrue(k(ask(own, nuisance, contact = true), true)); assertTrue(k(ask(own, other), false)); assertTrue(k(ask(own.copy(protect = false), nuisance), false)) }
    @Test fun `the card only asks about calls that came in and made a sound`() { val s = AppState(setUp = true); val min = 60_000L; fun rec(act: Act?, ago: Long) = CallRecord(now - ago, nuisance, act, if (act == null) Why.OK else Why.UNKNOWN)
        assertTrue(askAbout(s, nuisance, rec(null, min), false, now)); assertFalse("rang without a sound", askAbout(s, nuisance, rec(Act.SILENCE, min), false, now)); assertTrue("answered all the same", askAbout(s, nuisance, rec(Act.SILENCE, min), true, now))
        val out = s.copy(dialled = mapOf(nuisance to now - min)); assertFalse("the user rang them", askAbout(out, nuisance, null, true, now)); assertFalse(askAbout(out.copy(calls = listOf(rec(null, 5 * min))), nuisance, null, true, now)); assertTrue("they rang back", askAbout(out, nuisance, rec(null, min / 2), true, now)); assertTrue("rung last week", askAbout(s.copy(dialled = mapOf(nuisance to now - 7 * 86_400_000L)), nuisance, null, true, now))
        assertTrue("somebody else's silent call", askAbout(s, nuisance, CallRecord(now, other, Act.SILENCE, Why.UNKNOWN), false, now)); assertFalse(askAbout(s.copy(allowed = listOf(Entry("+44161", true))), nuisance, null, true, now)); assertFalse(askAbout(s.copy(after = After.OFF), nuisance, null, true, now)); assertFalse(askAbout(AppState(), nuisance, null, true, now)) }
    @Test fun `a number rung with your own hidden is still a number you've rung`() { listOf("14101614960127", "141 0161 496 0127", "147001614960127", "#31#01614960127", "*31#+441614960127", "141+441614960127", "01614960127").forEach { assertEquals(it, nuisance, Numbers.dialled(it)) }; assertEquals("+441412041234", Numbers.dialled("0141 204 1234")); assertEquals("141", Numbers.dialled("141")); Numbers.home = "US"; assertEquals("+12025550143", Numbers.dialled("*672025550143")) }
    @Test fun `don't keep means nothing is kept`() { Repo.preview(AppState(keepDays = 0, repeat = false)); Repo.record(nuisance, Verdict(null, Why.OK), now); assertEquals(0, Repo.state.calls.size); Repo.preview(AppState(keepDays = 0)); Repo.record(nuisance, Verdict(null, Why.OK), now); assertEquals(1, Repo.state.calls.size) }
    @Test fun `undo never touches anything else`() { Repo.preview(AppState(listOf(Entry(other)))); Repo.block(Entry(nuisance)); Repo.undo(nuisance); assertEquals(listOf(other), Repo.state.blocked.map { it.id }); Repo.undo(other); assertEquals("only the last change can be undone", listOf(other), Repo.state.blocked.map { it.id }) }
    @Test fun `what's on disk is always the latest, however many changes land at once`() { val dir = File.createTempFile("guard", "").apply { delete() }; val seal = object : DeviceSeal { override fun seal(data: ByteArray) = data; override fun open(sealed: ByteArray) = sealed; override fun forget() {} }
        val slot = Repo::class.java.getDeclaredField("file").apply { isAccessible = true }
        try { repeat(1_500) { round -> Repo.preview(AppState()); val f = SecureFile(File(dir, "$round"), seal); slot.set(Repo, f); val go = java.util.concurrent.CountDownLatch(1)
            val all = (0 until 6).map { t -> kotlin.concurrent.thread { go.await(); Repo.block(Entry("+4416149${60000 + t}")) } }; go.countDown(); all.forEach { it.join() }; Repo.settle()
            assertEquals("round $round", Repo.state.blocked.map { it.id }.toSet(), Codec.read(f.read()!!).blocked.map { it.id }.toSet()) } } finally { slot.set(Repo, null); dir.deleteRecursively() } }
    @Test fun `numbers the user rang are forgotten after 30 days`() { val at = System.currentTimeMillis(); Repo.preview(AppState(dialled = mapOf(nuisance to at - 31 * 86_400_000L, other to at - 86_400_000L))); Repo.tidy(); assertEquals(setOf(other), Repo.state.dialled.keys) }
    private fun ended(uri: String) = org.robolectric.Robolectric.buildActivity(uk.jj.blocker.call.AfterCallActivity::class.java, android.content.Intent().putExtra(android.telecom.TelecomManager.EXTRA_HANDLE, Uri.parse(uri))).setup().also { org.robolectric.shadows.ShadowLooper.idleMainLooper() }.get()
    @Test fun `no card after a call made with your own number hidden`() { val at = System.currentTimeMillis(); Repo.preview(AppState(setUp = true, dialled = mapOf(nuisance to at - 60_000)))
        assertTrue("rung with 141", ended("tel:14101614960127").isFinishing); assertTrue(ended("tel:01614960127").isFinishing); assertFalse("somebody else rang", ended("tel:$other").isFinishing) }
    @Test fun `each notification's button answers for that notification`() { val c = org.robolectric.RuntimeEnvironment.getApplication(); Repo.preview(AppState(setUp = true)); val m = c.getSystemService(android.app.NotificationManager::class.java)
        listOf(now, now + 5_000).forEach { uk.jj.blocker.call.Notices.stopped(c, nuisance, Verdict(Act.CUT, Why.FAKE), it) }; val all = m.activeNotifications.filter { !it.notification.actions.isNullOrEmpty() }; assertEquals(2, all.size)
        all.forEach { assertEquals(it.id, org.robolectric.Shadows.shadowOf(it.notification.actions[0].actionIntent).savedIntent.getIntExtra("id", -1)) } }
    @Test fun `something shared yesterday isn't shared again from the recent apps`() { Repo.preview(AppState(setUp = true, opening = false)); Repo.incoming = null; fun share(flags: Int) = org.robolectric.Robolectric.buildActivity(MainActivity::class.java, android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_TEXT, "0161 496 0127").addFlags(flags)).create()
        share(android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY); assertNull(Repo.incoming); share(0); assertEquals("0161 496 0127", Repo.incoming); Repo.incoming = null }
    @Test fun `the week's count needs no history, and forgets the week before`() { val day = 86_400_000L; Repo.preview(AppState(keepDays = 0, repeat = false)); val cut = Verdict(Act.CUT, Why.FOREIGN); listOf(now - 8 * day, now - 6 * day, now - day, now).forEach { Repo.record(nuisance, cut, it) }; Repo.record(other, Verdict(null, Why.OK), now)
        assertEquals(0, Repo.state.calls.size); assertEquals(3, Repo.state.week(now)); assertEquals(2, Repo.state.week(now + day)); assertEquals(0, Repo.state.week(now + 7 * day)); assertEquals(3, Codec.read(Codec.write(Repo.state)).week(now)); assertFalse(String(Codec.write(Repo.state)).contains(nuisance.drop(1)))
        val before = AppState(calls = listOf(CallRecord(now - day, nuisance, Act.CUT, Why.OWN), CallRecord(now - 2 * day, nuisance, Act.SILENCE, Why.OWN), CallRecord(now, other, null, Why.OK))); val old = org.json.JSONObject(String(Codec.write(before))).apply { remove("tally") }.toString().toByteArray()
        assertEquals("carried over by an update", 2, Codec.read(old).copy(calls = emptyList()).week(now))
        assertEquals("from before the count was kept", 2, AppState(calls = listOf(CallRecord(now - day, nuisance, Act.CUT, Why.OWN), CallRecord(now - 2 * day, nuisance, Act.CUT, Why.OWN), CallRecord(now, other, null, Why.OK))).week(now)) }
    @Test fun `with no history kept, the last five minutes are cleared by themselves`() { val c = org.robolectric.RuntimeEnvironment.getApplication(); val at = System.currentTimeMillis(); Repo.preview(AppState(keepDays = 0)); Repo.record(nuisance, Verdict(null, Why.OK), at - 6 * 60_000L)
        assertEquals(1, Repo.state.calls.size); uk.jj.blocker.call.Later.tidy(c); val set = org.robolectric.Shadows.shadowOf(c.getSystemService(android.app.AlarmManager::class.java)).nextScheduledAlarm!!; assertTrue(set.triggerAtMs - android.os.SystemClock.elapsedRealtime() in REPEAT_MS..REPEAT_MS + 60_000)
        val i = org.robolectric.Shadows.shadowOf(set.operation).savedIntent; assertEquals("tidy", i.action); assertTrue(i.component!!.className.endsWith("NoticeReceiver"))
        c.registerReceiver(uk.jj.blocker.call.NoticeReceiver(), android.content.IntentFilter("tidy"), android.content.Context.RECEIVER_NOT_EXPORTED); c.sendBroadcast(android.content.Intent(i.action).setPackage(c.packageName)); org.robolectric.shadows.ShadowLooper.idleMainLooper(); val end = System.nanoTime() + 5_000_000_000L; while (Repo.state.calls.isNotEmpty() && System.nanoTime() < end) Thread.sleep(20); assertEquals("cleared with the app closed", 0, Repo.state.calls.size) }
}
