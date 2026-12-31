// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.blocker.call.AfterCard
import uk.jj.blocker.call.Phone
import uk.jj.blocker.data.*
import uk.jj.blocker.data.Rule as Extra
import uk.jj.blocker.ui.guide.Guide
import uk.jj.blocker.ui.guide.Setup
import uk.jj.blocker.ui.opening.OpeningCanvas
import uk.jj.blocker.ui.theme.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@android.annotation.SuppressLint("UnrememberedMutableState")
@Config(sdk = [34], qualifiers = "en-rGB-w400dp-h860dp-xxhdpi", application = android.app.Application::class)
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = File(System.getProperty("shots.dir") ?: "build/shots").apply { mkdirs() }
    private val now = System.currentTimeMillis(); private val h = 3_600_000L
    private val none = AppState(setUp = true, tips = setOf("blocked", "calls", "rules"))
    private val busy = none.copy(
        blocked = listOf(Entry("+441614960127", label = "PPI caller", hits = 6), Entry("+44203946", true, "Fake bank", hits = 3), Entry("+441134960555", hits = 1), Entry("+441164960461", act = Act.SILENCE), Entry("+448081570192", label = "Solar panels", hits = 11), Entry("+441214960888")),
        allowed = listOf(Entry("+441314960300", label = "Surgery"), Entry("+441214960777", label = "School office")), rules = mapOf(Extra.WITHHELD to RuleSet(true), Extra.FOREIGN to RuleSet(true, Act.CUT)), countries = setOf("ES", "FR"), stopped = 41,
        calls = listOf(CallRecord(now - h / 4, "+441174960812", null, Why.OK), CallRecord(now - h, "+441614960127", Act.CUT, Why.OWN, "PPI caller"), CallRecord(now - 2 * h, "", Act.SILENCE, Why.WITHHELD), CallRecord(now - 3 * h, "+441314960300", null, Why.ALLOWED, "Surgery"),
            CallRecord(now - 26 * h, "+442039460033", Act.CUT, Why.RANGE, "Fake bank"), CallRecord(now - 27 * h, "+12025550143", Act.CUT, Why.FOREIGN), CallRecord(now - 50 * h, "+441514960777", null, Why.REPEAT), CallRecord(now - 51 * h, "+448081570192", Act.CUT, Why.OWN, "Solar panels")))

    private fun show(s: AppState, theme: String = "dark", held: Boolean = true, content: @Composable () -> Unit) { Numbers.home = "GB"; Phone.held = held; Phone.able = true; Phone.contacts = false; Phone.notices = true; uk.jj.blocker.ui.Lang.settle(rule.activity); Issued.forget(); java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/London")); uk.jj.blocker.security.Gate.pass(); Repo.preview(s); rule.setContent { BlockerTheme(theme != "light", theme == "black") { uk.jj.blocker.ui.simple.Bigger { content() } } }; rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun save(name: String) { val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(Canvas(b)) }; File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun shot(name: String, s: AppState = busy, theme: String = "dark", held: Boolean = true, content: @Composable () -> Unit) { show(s, theme, held, content); save(name) }

    private fun open(t: Float, theme: String = "dark") = shot("01_open_${theme}_${t.toInt().toString().padStart(4, '0')}", theme = theme) { Backdrop { OpeningCanvas({ t }, Modifier.fillMaxSize()) } }
    @Test fun open0400() = open(400f); @Test fun open0600() = open(600f); @Test fun open0800() = open(800f); @Test fun open1000() = open(1000f); @Test fun open1300() = open(1300f); @Test fun open1500() = open(1500f); @Test fun open2300() = open(2300f); @Test fun openLight0800() = open(800f, "light"); @Test fun openLight2300() = open(2300f, "light")
    private fun guide(n: Int, t: Float, theme: String = "dark", tag: String = "") = shot("02_guide_${n}_${(t * 100).toInt()}$theme$tag", none, theme) { Backdrop { Guide("Set it up", {}, n, t) } }
    @Test fun g0() = guide(0, 0.18f); @Test fun g1a() = guide(1, 0.35f); @Test fun g1b() = guide(1, 0.8f); @Test fun g2a() = guide(2, 0.45f); @Test fun g2b() = guide(2, 0.8f); @Test fun g3() = guide(3, 0.8f); @Test fun g4() = guide(4, 0.8f); @Test fun g5() = guide(5, 0.23f); @Test fun g2l() = guide(2, 0.45f, "light"); @Test fun g0l() = guide(0, 0.55f, "light")
    @Test fun setupRole() = shot("03_setup_role", AppState(), held = false) { Backdrop { Setup(1) } }
    @Test fun setupNote() = shot("03_setup_note", AppState()) { Backdrop { Setup(2) } }
    @Test fun setupReady() = shot("03_setup_ready", AppState()) { Backdrop { Setup(3) } }
    @Test fun home() = shot("04_home") { Shell() }
    @Test fun homeLight() = shot("04_home_light", theme = "light") { Shell() }
    @Test fun homeBlack() = shot("04_home_black", theme = "black") { Shell() }
    @Test fun homeNew() = shot("04_home_new", none) { Shell() }
    @Test fun homeNotSet() = shot("04_home_notset", none, held = false) { Shell() }
    @Test fun homeScrolled() { show(busy.copy(waitingUntil = now + h)) { Shell() }; rule.onNodeWithText("Latest stopped").performScrollTo(); rule.waitForIdle(); save("04_home_down") }
    @Test fun addEmpty() = shot("05_add") { Shell(start = listOf("add:")) }
    @Test fun addTyped() { show(busy) { Shell(start = listOf("add:")) }; rule.onNode(hasSetTextAction() and hasText("Phone number")).performTextInput("01614960444"); rule.waitForIdle(); rule.onNodeWithText("Do they ring from similar numbers?").performClick(); rule.waitForIdle(); save("05_add_typed") }
    @Test fun addRange() { show(busy) { Shell(start = listOf("add:")) }; rule.onNodeWithText("Starting with").performClick(); rule.onNode(hasSetTextAction() and hasText("How they start")).performTextInput("0203812"); rule.waitForIdle(); rule.onNodeWithText("Block 10,000 numbers").assertExists(); save("05_add_range") }
    @Test fun addAndSave() { show(none) { Shell(start = listOf("add:")) }; rule.onNode(hasSetTextAction() and hasText("Phone number")).performTextInput("01614960444"); rule.onNodeWithText("Block this number").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); assertEquals(listOf("+441614960444"), Repo.state.blocked.map { it.match }); save("05_added"); rule.onNodeWithText("Undo").performClick(); rule.waitForIdle(); assertEquals(0, Repo.state.blocked.size) }
    @Test fun addFound() { Repo.incoming = "Ring 0161 496 0127 or 0113 496 0321 or +1 202 555 0143"; show(none) { Shell() }; rule.waitForIdle(); rule.onNodeWithText("Block 3 numbers").assertExists(); save("05_add_found") }
    @Test fun numbers() = shot("06_numbers") { Shell(Tab.BLOCKED) }
    @Test fun numbersLight() = shot("06_numbers_light", theme = "light") { Shell(Tab.BLOCKED) }
    @Test fun numbersNone() = shot("06_numbers_none", none.copy(tips = emptySet())) { Shell(Tab.BLOCKED) }
    @Test fun entry() = shot("07_entry") { Shell(start = listOf("entry:+441614960127")) }
    @Test fun range() = shot("07_range") { Shell(start = listOf("entry:+44203946*")) }
    @Test fun unknown() = shot("07_unknown", theme = "light") { Shell(start = listOf("number:+441174960812")) }
    @Test fun calls() = shot("08_calls") { Shell(Tab.CALLS) }
    @Test fun callsLight() = shot("08_calls_light", theme = "light") { Shell(Tab.CALLS) }
    @Test fun swipeBlocks() { show(busy) { Shell(Tab.CALLS) }; rule.onNodeWithText("0117 496 0812").performTouchInput { swipeLeft() }; rule.waitForIdle(); assertTrue(Repo.state.blocked.any { it.match == "+441174960812" }) }
    @Test fun rules() = shot("09_rules") { Shell(Tab.RULES) }
    @Test fun rulesNone() = shot("09_rules_none", none.copy(tips = emptySet()), "light") { Shell(Tab.RULES) }
    @Test fun test() { show(busy) { Shell(start = listOf("test")) }; rule.onNode(hasSetTextAction()).performTextInput("+12025550143"); rule.waitForIdle(); save("10_test") }
    @Test fun countries() = shot("11_countries") { Shell(start = listOf("countries")) }
    @Test fun settings() = shot("12_settings") { Shell(Tab.SETTINGS) }
    @Test fun help() { show(busy) { Shell(start = listOf("help")) }; rule.onNodeWithText("Block a whole run of numbers?").performClick(); rule.waitForIdle(); save("13_help") }
    @Test fun privacy() = shot("14_privacy") { Shell(start = listOf("privacy")) }
    @Test fun about() = shot("15_about") { Shell(start = listOf("about")) }
    @Test fun card() = shot("16_card") { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3A4A66))) { AfterCard("+441174960812", {}, {}, true) } }
    @Test fun cardLight() = shot("16_card_light", theme = "light") { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFB9C6DA))) { AfterCard("+441174960812", {}, {}, true) } }
    @Test fun cardBlocks() { show(none) { AfterCard("+441174960812", {}, {}, true) }; rule.mainClock.autoAdvance = false; rule.onNodeWithText("Block this number").performClick(); rule.mainClock.advanceTimeBy(1200); save("16_card_done"); assertEquals("+441174960812", Repo.state.blocked.single().match) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallHome() = shot("20_small_home") { Shell() }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallGuide() = guide(2, 0.45f, tag = "_small")
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallCard() = shot("20_small_card") { AfterCard("+441174960812", {}, {}, true) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallOpen() = open(2299f)
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun tablet() = shot("21_tablet") { Shell(Tab.BLOCKED, listOf("entry:+441614960127")) }
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun tabletGuide() = guide(2, 0.45f, tag = "_tablet")
    @Test @Config(qualifiers = "en-rGB-w690dp-h830dp-xhdpi") fun fold() = shot("22_fold") { Shell() }
    @Test @Config(qualifiers = "en-rGB-w860dp-h380dp-land-xhdpi") fun sideways() = shot("23_sideways") { Shell() }
    @Test @Config(qualifiers = "en-rGB-w860dp-h380dp-land-xhdpi") fun sidewaysOpen() = shot("23_sideways_open") { Backdrop { OpeningCanvas({ 2300f }, Modifier.fillMaxSize()) } }

    private val late = busy.copy(rules = mapOf(Extra.WITHHELD to RuleSet(true, Act.SILENCE, 22 * 60, 7 * 60), Extra.FAKE to RuleSet(true, Act.CUT)), blocked = busy.blocked + Entry("+441614960888"))
    private fun ofcom() = Issued.load(File("src/main/res/raw/ofcom.bin").inputStream())
    @Test fun hoursNight() = shot("30_hours", late) { Shell(start = listOf("hours:WITHHELD")) }
    @Test fun hoursNightLight() = shot("30_hours_light", late, "light") { Shell(start = listOf("hours:WITHHELD")) }
    @Test fun hoursAll() { show(busy) { Shell(start = listOf("hours:FOREIGN")) }; save("30_hours_all"); rule.onNodeWithText("Certain hours").performClick(); rule.waitForIdle(); assertEquals(22 * 60, Repo.state.rule(Extra.FOREIGN).from); rule.onNodeWithText("From").performClick(); rule.waitForIdle(); rule.onNodeWithText("OK").assertExists(); assertEquals(420, Repo.state.rule(Extra.FOREIGN).to) }
    @Test fun rulesHours() { show(late) { ofcom(); Shell(Tab.RULES) }; save("31_rules_hours"); rule.onNodeWithText("Ofcom's list", substring = true).performScrollTo(); rule.waitForIdle(); save("31_rules_ofcom") }
    @Test fun pattern() { show(late) { Shell(Tab.BLOCKED) }; save("32_pattern"); rule.onNodeWithText("Block all 1,000").performClick(); rule.waitForIdle(); assertTrue(Repo.state.blocked.any { it.id == "+441614960*" }); rule.onNodeWithText("Spotted a pattern").assertDoesNotExist() }
    @Test fun patternAdded() { show(busy) { Shell(start = listOf("add:")) }; rule.onNode(hasSetTextAction() and hasText("Phone number")).performTextInput("01614960444"); rule.onNodeWithText("Block this number").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); save("32_pattern_added"); rule.onNodeWithText("No thanks").performClick(); rule.waitForIdle(); assertEquals(setOf("+441614960*"), Repo.state.passed); rule.onNodeWithText("Spotted a pattern").assertDoesNotExist() }
    @Test fun patternCard() { show(busy) { AfterCard("+441614960444", {}, {}, true) }; rule.mainClock.autoAdvance = false; rule.onNodeWithText("Block this number").performClick(); rule.mainClock.advanceTimeBy(1200); save("32_pattern_card") }
    @Test fun unissued() { show(none) { ofcom(); Shell(start = listOf("test")) }; rule.onNode(hasSetTextAction()).performTextInput("01614960127"); rule.waitForIdle(); save("33_unissued") }
    @Test fun lock() = shot("34_lock", busy.copy(lock = true)) { Backdrop { uk.jj.blocker.ui.lock.LockScreen() } }
    @Test fun lockLight() = shot("34_lock_light", busy.copy(lock = true), "light") { Backdrop { uk.jj.blocker.ui.lock.LockScreen() } }
    @Test fun lockShut() { org.robolectric.Shadows.shadowOf(rule.activity.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true); show(busy.copy(lock = true)) { Root(false) }; rule.onNodeWithText("You're protected").assertExists(); rule.runOnUiThread { uk.jj.blocker.security.Gate.shutNow() }; rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); rule.onNodeWithText("Unlock").assertExists(); rule.onNodeWithText("Block a number").assertDoesNotExist() }
    @Test fun lockKeepsWhatWasTyped() { org.robolectric.Shadows.shadowOf(rule.activity.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true); val g = uk.jj.blocker.security.Gate
        show(busy.copy(lock = true)) { Root(false) }; fun wait() { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
        rule.onNodeWithText("Block a number").performClick(); wait(); rule.onNode(hasSetTextAction() and hasText("Phone number")).performTextInput("0161496"); rule.waitForIdle(); rule.onNodeWithText("0161 496").assertExists("typed")
        rule.runOnUiThread { g.shutNow() }; wait(); rule.onNodeWithText("Unlock").assertExists(); rule.onNodeWithText("0161 496").assertDoesNotExist()
        rule.runOnUiThread { g.pass() }; wait(); rule.onNodeWithText("0161 496").assertExists("kept")
        // Erasing everything forgets it too.
        rule.runOnUiThread { g.shutNow() }; wait(); rule.runOnUiThread { Repo.update { it.copy(setUp = false) } }; wait(); rule.runOnUiThread { g.pass(); Repo.update { it.copy(setUp = true) } }; wait(); rule.onNodeWithText("Block a number").performClick(); wait(); rule.onNodeWithText("0161 496").assertDoesNotExist() }
    /** As much room as a small phone leaves above its keyboard. */
    @Test @Config(qualifiers = "en-rGB-w360dp-h380dp-xhdpi") fun messageUnderAPasswordIsSeen() { show(busy) { Shell(start = listOf("backup")) }; rule.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextInput("three odd words"); rule.onAllNodes(hasSetTextAction())[1].performScrollTo().performTextInput("three odd")
        rule.waitForIdle(); rule.onNodeWithText("Choose where to save it").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); save("36_backup_differ"); rule.onNodeWithText("The two passwords don't match").assertIsDisplayed() }
    @Test fun searchNeverHidesNumbersFromSight() { show(busy) { Shell(Tab.BLOCKED) }; assertTrue(busy.blocked.size > 5 && busy.allowed.size in 1..5); rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("zzz"); rule.waitForIdle(); rule.onNodeWithText("Nothing matches").assertExists()
        rule.onNodeWithText("Always allow").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("Nothing matches").assertExists(); rule.onNode(hasSetTextAction()).assertExists("the search has to be there to be cleared") }
    @Test fun stoppedCallsAreCountedWhenNoneAreKept() { val at = System.currentTimeMillis(); show(AppState(setUp = true, keepDays = 0)) { Shell() }; rule.runOnUiThread { repeat(3) { Repo.record("+441614960127", Verdict(Act.CUT, Why.OWN), at - 3_600_000L + it) }; Repo.tidy() }; rule.waitForIdle(); assertEquals(0, Repo.state.calls.size); rule.onNodeWithContentDescription("3 calls stopped this week").assertExists() }
    private fun down(name: String, to: String, s: AppState, theme: String = "dark") { show(s, theme) { Shell(Tab.SETTINGS) }; rule.onNodeWithText(to).performScrollTo(); rule.waitForIdle(); save(name) }
    @Test fun settingsLock() = down("35_settings_lock", "Home screen widget", busy.copy(lock = true))
    @Test fun settingsLook() = down("35_settings_look", "Opening animation", busy, "light")
    @Test fun files() = shot("36_files") { Shell(start = listOf("files")) }
    @Test fun backup() { show(busy) { Shell(start = listOf("backup")) }; rule.onAllNodes(hasSetTextAction())[0].performTextInput("three odd words"); rule.onAllNodes(hasSetTextAction())[1].performTextInput("three odd wards"); rule.waitForIdle(); save("36_backup") }
    @Test fun restore() = shot("36_restore", theme = "light") { Shell(start = listOf("restore")) }
    @Test fun importStart() = shot("37_import") { Shell(start = listOf("import")) }
    @Test fun importFound() { show(busy) { Backdrop { uk.jj.blocker.ui.files.ImportScreen(Nav(androidx.compose.runtime.mutableStateListOf()) {}, PlainList.read("01614960127,PPI caller\n01214960999,Loft insulation\n0113 496 0222\n0203812*,Fake bank\n0131 496 0111,Survey\n+12025550143\n01614\n0151 496 0888")) } }; save("37_import_found"); rule.onNodeWithText("Add 6 numbers").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); assertEquals(12, Repo.state.blocked.size); save("37_import_done") }
    private val easy = busy.copy(simple = true)
    @Test fun simple() = shot("40_simple", easy) { Root(false) }
    @Test fun simpleLight() = shot("40_simple_light", easy, "light") { Root(false) }
    @Test fun simpleQuiet() = shot("40_simple_quiet", easy.copy(calls = busy.calls.drop(1))) { Root(false) }
    @Test fun simpleOff() = shot("40_simple_off", easy.copy(protect = false, calls = busy.calls.drop(1))) { Root(false) }
    private fun easyPage(name: String, tap: String) { show(easy) { Root(false) }; rule.onNodeWithText(tap).performScrollTo().performClick(); rule.waitForIdle(); save(name) }
    @Test fun simpleCalls() = easyPage("41_simple_calls", "Recent calls")
    @Test fun simpleNumbers() { easyPage("41_simple_numbers", "Numbers I've blocked"); rule.onAllNodesWithText("Unblock")[0].performClick(); rule.waitForIdle(); assertEquals(6, Repo.state.blocked.size); rule.onNodeWithText("Unblock this number?").assertExists() }
    @Test fun simpleAdd() = easyPage("41_simple_add", "Block a number")
    @Test fun simpleMore() { easyPage("41_simple_more", "Help and settings"); rule.onNodeWithText("Go back to the full app").performScrollTo().performClick(); rule.waitForIdle(); assertFalse(Repo.state.simple); rule.onNodeWithText("Extras").assertExists() }
    @Test fun simpleHelp() { show(easy) { Root(false) }; rule.onNodeWithText("Help and settings").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("Help").performClick(); rule.waitForIdle(); rule.onNodeWithText("Pause blocking?").performClick(); rule.waitForIdle(); save("41_simple_help") }
    @Test fun simpleCard() = shot("41_simple_card", easy) { AfterCard("+441174960812", {}, {}, true) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun simpleSmall() = shot("42_simple_small", easy) { Root(false) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun hoursSmall() = shot("42_hours_small", late) { Shell(start = listOf("hours:WITHHELD")) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun patternSmall() = shot("42_pattern_small", late) { Shell(Tab.BLOCKED) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun readySmall() = shot("42_ready_small", AppState()) { Backdrop { Setup(3) } }

    /** Draws the real widget the way a home screen would, and makes the two pictures it uses. */
    @Test fun widget() { val d = 3f
        fun draw(layout: Int, w: Int, h: Int, s: AppState, held: Boolean = true): Bitmap { Phone.held = held; Phone.able = true; Repo.preview(s); val v = uk.jj.blocker.call.GuardWidget.views(rule.activity, layout, w < 310, now).apply(rule.activity, android.widget.FrameLayout(rule.activity)); val exact = android.view.View.MeasureSpec.EXACTLY
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec((w * d).toInt(), exact), android.view.View.MeasureSpec.makeMeasureSpec((h * d).toInt(), exact)); v.layout(0, 0, v.measuredWidth, v.measuredHeight); return Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
        fun put(name: String, b: Bitmap) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val off = busy.copy(protect = false); fun shape(w: Int, h: Int) = uk.jj.blocker.call.GuardWidget.shape(w, h)
        listOf(330 to 72, 232 to 72, 232 to 180, 330 to 170, 150 to 150, 160 to 64, 72 to 72, 220 to 122, 220 to 146).forEach { (w, h) -> put("50_widget_${w}_$h", draw(shape(w, h), w, h, busy)); put("50_widget_${w}_${h}_off", draw(shape(w, h), w, h, off)); put("50_widget_${w}_${h}_new", draw(shape(w, h), w, h, none, false)) }
        put("widget_ring", uk.jj.blocker.call.GuardWidget.ring(rule.activity, 104f, true, null)); put("widget_preview", draw(R.layout.widget_wide, 300, 72, busy)) }
    /** A call can start the app without its screen ever opening, so the widget has to find out for itself that blocking is on. */
    @Test fun widgetWokenByACall() { val c = rule.activity; Repo.preview(busy); Phone.held = false; Phone.able = false
        org.robolectric.Shadows.shadowOf(c.getSystemService(android.app.role.RoleManager::class.java)).let { it.addAvailableRole(android.app.role.RoleManager.ROLE_CALL_SCREENING); it.addHeldRole(android.app.role.RoleManager.ROLE_CALL_SCREENING) }
        val m = c.getSystemService(android.appwidget.AppWidgetManager::class.java); val id = org.robolectric.Shadows.shadowOf(m).createWidget(uk.jj.blocker.call.GuardWidget::class.java, R.layout.widget_wide)
        uk.jj.blocker.call.GuardWidget.refresh(c); assertTrue(Phone.held); val v = org.robolectric.Shadows.shadowOf(m).getViewFor(id); assertNotEquals(c.getString(R.string.w_none), v.findViewById<android.widget.TextView>(R.id.w_title)?.text?.toString()) }

    // Faults found after 1.0.0, each proved here before it was put right.
    @Test fun undoPutsBackWhatWasThere() { val quiet = Entry("+441614960127", label = "PPI caller", act = Act.SILENCE, hits = 6)
        show(none.copy(blocked = listOf(quiet))) { Shell(start = listOf("add:")) }; rule.onNode(hasSetTextAction() and hasText("Phone number")).performTextInput("01614960127"); rule.onNodeWithText("Block this number").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        assertEquals("blocking it again keeps how it rings", Act.SILENCE, Repo.state.blocked.single().act); rule.onNodeWithText("Undo").performClick(); rule.waitForIdle(); assertEquals("undo must not lose a number that was already blocked", listOf("PPI caller" to 6), Repo.state.blocked.map { it.label to it.hits }) }
    @Test fun undoPutsBackAnAllowedNumber() { show(none.copy(allowed = listOf(Entry("+441314960300", label = "Surgery")))) { Shell(start = listOf("add:")) }; rule.onNode(hasSetTextAction() and hasText("Phone number")).performTextInput("01314960300"); rule.onNodeWithText("Block this number").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        assertEquals(0, Repo.state.allowed.size); rule.onNodeWithText("Undo").performClick(); rule.waitForIdle(); assertEquals(listOf("Surgery"), Repo.state.allowed.map { it.label }); assertEquals(0, Repo.state.blocked.size) }
    @Test fun sharingAgainReplacesTheFirst() { show(none) { Shell() }; rule.runOnUiThread { Repo.incoming = "0161 496 0127" }; rule.waitForIdle(); rule.onNode(hasSetTextAction() and hasText("0161 496 0127")).assertExists(); rule.runOnUiThread { Repo.incoming = "0113 496 0321" }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle(); rule.onNode(hasSetTextAction() and hasText("0113 496 0321")).assertExists() }
    @Test fun sharingWordsSaysSo() { show(none) { Shell() }; rule.runOnUiThread { Repo.incoming = "Hello, are you coming over for dinner tonight?" }; rule.waitForIdle(); rule.onNodeWithText("There's no phone number in that").assertExists() }
    @Test fun sharedNumbersLeaveAllowedOnesAlone() { show(none.copy(allowed = listOf(Entry("+441314960300", label = "Surgery")))) { Shell() }; rule.runOnUiThread { Repo.incoming = "Ring 0131 496 0300 or 0113 496 0321" }; rule.waitForIdle(); rule.onNodeWithText("Block 1 number").assertExists() }
    @Test fun backLeavesTheListNotThePage() { val stack = androidx.compose.runtime.mutableStateListOf("files", "import"); show(none) { Backdrop { uk.jj.blocker.ui.files.ImportScreen(Nav(stack) {}, PlainList.read("0113 496 0222\n0131 496 0111")) } }; rule.onNodeWithText("Add 2 numbers").assertExists(); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); assertEquals(2, stack.size); rule.onNodeWithText("Choose the file").assertExists() }
    @Test fun eraseTakesNotificationsAway() { val m = rule.activity.getSystemService(android.app.NotificationManager::class.java); show(busy) { Shell(Tab.SETTINGS) }; uk.jj.blocker.call.Notices.stopped(rule.activity, "+441614960127", Verdict(Act.CUT, Why.OWN), now); assertTrue(m.activeNotifications.isNotEmpty())
        rule.onNodeWithText("Erase everything").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("Erase").performClick(); rule.waitForIdle(); assertEquals(0, m.activeNotifications.size) }
    @Test fun coveredByAnAllowedRun() { show(none.copy(allowed = listOf(Entry("+44131496", true, "Hospital")))) { Shell(start = listOf("number:+441314960300")) }; rule.onNodeWithText("Not on your lists").assertDoesNotExist() }
}
