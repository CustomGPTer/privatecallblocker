// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker

import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.blocker.call.AfterCard
import uk.jj.blocker.call.GuardWidget
import uk.jj.blocker.call.Phone
import uk.jj.blocker.data.*
import uk.jj.blocker.data.Rule as Extra
import uk.jj.blocker.security.Gate
import uk.jj.blocker.ui.Lang
import uk.jj.blocker.ui.files.ImportScreen
import uk.jj.blocker.ui.guide.Guide
import uk.jj.blocker.ui.guide.Setup
import uk.jj.blocker.ui.lock.LockScreen
import uk.jj.blocker.ui.opening.OpeningCanvas
import uk.jj.blocker.ui.simple.Bigger
import uk.jj.blocker.ui.theme.*
import java.io.File

/** Opens every screen in every language and checks that no words are cut off, squashed or split in the middle. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@android.annotation.SuppressLint("UnrememberedMutableState")
@Config(sdk = [34], application = android.app.Application::class)
class LangTest(private val tag: String) {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun languages() = System.getProperty("langs")?.takeIf { it.isNotBlank() }?.split(' ') ?: listOf("en-rGB", "de", "es", "fr", "in", "it", "pt-rBR", "ru", "tr", "hi", "b+zh+Hans+CN") }
    private val rule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(object : ExternalResource() { override fun before() = RuntimeEnvironment.setQualifiers("+$tag") }).around(rule)
    private val out = File(System.getProperty("shots.dir") ?: "build/shots", "lang").apply { mkdirs() }

    private val now = System.currentTimeMillis(); private val h = 3_600_000L
    private val none = AppState(setUp = true, tips = setOf("blocked", "calls", "rules"))
    private val busy = none.copy(
        blocked = listOf(Entry("+441614960127", label = "PPI", hits = 6), Entry("+44203946", true, "Fake bank", hits = 3), Entry("+441164960461", act = Act.SILENCE), Entry("+448081570192", label = "Solar", hits = 11), Entry("+441614960888")),
        allowed = listOf(Entry("+441314960300", label = "Surgery")), rules = mapOf(Extra.WITHHELD to RuleSet(true, Act.SILENCE, 22 * 60, 7 * 60), Extra.FOREIGN to RuleSet(true, Act.CUT)), countries = setOf("ES", "FR"), stopped = 41,
        calls = Why.entries.mapIndexed { i, w -> CallRecord(now - (i + 1) * 5 * h, if (w == Why.WITHHELD) "" else "+44117496081${i % 10}", if (w == Why.OWN) Act.CUT else if (w == Why.WITHHELD || w == Why.UNKNOWN) Act.SILENCE else if (w.name in setOf("RANGE", "FOREIGN", "PREMIUM", "FAKE", "UNISSUED")) Act.CUT else null, w) })
    private val latest = busy.copy(calls = listOf(CallRecord(now - h / 4, "+441174960812", null, Why.OK)) + busy.calls)
    private val easy = latest.copy(simple = true)
    private fun words(n: Int) = rule.activity.getString(n)

    private class Look(val name: String, val state: AppState, val held: Boolean = true, val then: () -> Unit = {}, val content: @Composable () -> Unit)
    private fun page(route: String, s: AppState = busy, name: String = route, then: () -> Unit = {}) = Look(name.replace(Regex("[:,+*]"), "_").take(28), s, then = then) { Root2(s, route) }
    @Composable private fun Root2(s: AppState, route: String) { if (s.simple) SimpleShell(rememberPlace(Tab.HOME, listOf(route))) else Shell(start = listOf(route)) }
    private fun type(i: Int, t: String) { rule.onAllNodes(hasSetTextAction())[i].performTextInput(t); rule.waitForIdle() }
    private fun tap(n: Int) { rule.onAllNodesWithText(words(n))[0].let { runCatching { it.performScrollTo() }; it.performClick() }; rule.waitForIdle() }
    private fun tapAll(list: Int) = rule.activity.resources.getStringArray(list).forEach { rule.onNodeWithText(it).performScrollTo().performClick(); rule.waitForIdle() }
    private val found = PlainList.read("01614960127,PPI\n01214960999,Loft\n0113 496 0222\n0203812*,Fake bank\n0131 496 0111\n01614\n0151 496 0888")

    private fun looks(): List<Look> = listOf(
        Look("opening", none) { Backdrop { OpeningCanvas({ 2300f }, Modifier.fillMaxSize()) } }) +
        (0..5).map { n -> Look("guide$n", none) { Backdrop { Guide(words(R.string.g_start), {}, n, 0.8f) } } } + listOf(
        Look("guide2b", none) { Backdrop { Guide(words(R.string.done), {}, 2, 0.45f) } },
        Look("setup1", AppState(), false) { Backdrop { Setup(1) } }, Look("setup2", AppState()) { Backdrop { Setup(2) } }, Look("setup3", AppState()) { Backdrop { Setup(3) } }, Look("setup3off", AppState(), false) { Backdrop { Setup(3) } },
        Look("home", latest) { Shell() }, Look("home_new", none) { Shell() }, Look("home_off", busy.copy(protect = false)) { Shell() }, Look("home_not", none, false) { Shell() }, Look("home_wait", busy.copy(waitingUntil = now + h)) { Shell() }, Look("home_waitask", none, then = { tap(R.string.wait_title) }) { Shell() },
        Look("numbers", busy) { Shell(Tab.BLOCKED) }, Look("numbers_none", none.copy(tips = emptySet())) { Shell(Tab.BLOCKED) }, Look("numbers_pattern", busy.copy(blocked = busy.blocked + Entry("+441614960444"))) { Shell(Tab.BLOCKED) }, Look("numbers_allow", none, then = { tap(R.string.always_allow) }) { Shell(Tab.BLOCKED) },
        Look("calls", latest.copy(tips = emptySet())) { Shell(Tab.CALLS) }, Look("calls_more", busy.copy(calls = busy.calls.takeLast(8))) { Shell(Tab.CALLS) }, Look("calls_none", none) { Shell(Tab.CALLS) },
        Look("rules", busy.copy(tips = emptySet())) { Shell(Tab.RULES) }, Look("rules_all", none.copy(rules = Extra.entries.associateWith { RuleSet(true) })) { Shell(Tab.RULES) }, Look("rules_ask", none, then = { tap(R.string.r_unknown) }) { Shell(Tab.RULES) },
        Look("settings", busy.copy(lock = true)) { Shell(Tab.SETTINGS) }, Look("settings_off", busy.copy(protect = false, lock = false), false) { Shell(Tab.SETTINGS) }, Look("settings_after", none, then = { tap(R.string.erase) }) { Shell(Tab.SETTINGS) },
        page("add:"), page("add:", name = "add_typed", then = { type(0, "01614960444"); tap(R.string.near_title) }), page("add:", name = "add_range", then = { tap(R.string.add_range); type(0, "0203812") }), page("add:", none, "add_wide", { tap(R.string.add_range); type(0, "0203") }),
        page("add:", none, "added", { type(0, "01614960444"); tap(R.string.block_this); rule.mainClock.advanceTimeBy(1500) }), page("add:", busy, "added_pattern", { type(0, "01614960444"); tap(R.string.block_this); rule.mainClock.advanceTimeBy(1500) }),
        page("allow"), page("entry:+441614960127"), page("entry:+44203946*"), page("number:+441174960812"), page("number:+441314960300"), page("number:+442039461234"),
        page("countries"), page("test", name = "test_foreign", then = { type(0, "+12025550143") }), page("test", name = "test_own", then = { type(0, "01614960127") }), page("test", none, "test_ring", { type(0, "01174960812") }), page("test", busy.copy(protect = false), "test_off", { type(0, "01174960812") }),
        page("help", then = { tapAll(R.array.help_q) }), page("privacy"), page("language"), page("about"), page("hours:WITHHELD"), page("hours:FOREIGN"),
        page("files"), page("files", none, "files_none"), page("backup", then = { type(0, "three odd words"); type(1, "three odd wards") }), page("restore"), page("import"),
        Look("import_found", busy) { Backdrop { ImportScreen(Nav(mutableStateListOf()) {}, found) } },
        Look("lock", busy.copy(lock = true)) { Backdrop { LockScreen() } }, Look("bad", none) { Backdrop { uk.jj.blocker.ui.settings.UnreadableScreen() } },
        Look("card", busy) { Box(Modifier.fillMaxSize().background(Color(0xFF3A4A66))) { AfterCard("+441174960812", {}, {}, true) } }, Look("card_done", none, then = { tap(R.string.block_this) }) { AfterCard("+441174960812", {}, {}, true) }, Look("card_allowed", none, then = { tap(R.string.always_allow) }) { AfterCard("+441174960812", {}, {}, true) },
        Look("simple", easy) { Root(false) }, Look("simple_off", easy.copy(protect = false, calls = busy.calls)) { Root(false) }, Look("simple_not", easy.copy(calls = emptyList()), false) { Root(false) },
        page("scalls", easy), page("snumbers", easy), page("snumbers", easy, "snumbers_ask", { tap(R.string.unblock) }), page("smore", easy), page("add:", easy, "simple_add", { type(0, "01614960444") }), page("help", easy, "simple_help", { tapAll(R.array.help_simple_q) }), Look("simple_card", easy) { AfterCard("+441174960812", {}, {}, true) })

    private fun walk(n: SemanticsNode, f: (SemanticsNode) -> Unit) { f(n); n.children.forEach { walk(it, f) } }
    private fun problems(): List<String> { val bad = mutableListOf<String>()
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach { root -> walk(root) { n ->
            val got = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(got)
            got.forEach { r -> val t = r.layoutInput.text.text; val say = "“${t.take(70)}”"
                // The reported size is rounded, so only a loss of more than a pixel counts.
                val m = r.multiParagraph; val wide = (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1.5f }
                if (m.didExceedMaxLines) bad += "cut to ${r.layoutInput.maxLines} line(s): $say"
                else if (m.height > r.size.height + 1.5f || wide) bad += "cut off: $say"
                else if (n.size.height + 2 < m.height || n.size.width + 2 < (0 until r.lineCount).maxOf { r.getLineRight(it) - r.getLineLeft(it) }) bad += "squashed: $say in ${n.size}"
                if (r.lineCount > 1) for (i in 0 until r.lineCount - 1) { val e = r.getLineEnd(i); if (e in 1 until t.length && t[e - 1].isLetter() && t[e].isLetter() && t[e].code < 0x2E80 && t[e - 1].code < 0x2E80) bad += "split word: $say after “${t.substring(0, e).takeLast(14)}”" } }
        } }
        return bad.distinct() }

    private fun ready() { Numbers.home = "GB"; Phone.able = true; Phone.contacts = false; Phone.notices = true; java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/London")); Gate.pass(); Lang.settle(rule.activity); Issued.forget() }
    private fun check(size: String) {
        ready(); val all = looks(); var at by mutableIntStateOf(-1); val bad = mutableListOf<String>(); val only = System.getProperty("looks")?.takeIf { it.isNotBlank() }?.split(' ')
        rule.setContent { BlockerTheme(at % 2 == 0, false) { if (at >= 0) key(at) { Bigger { all[at].content() } } } }
        all.forEachIndexed { i, look -> if (only != null && look.name !in only) return@forEachIndexed
            Repo.incoming = null; rule.runOnUiThread { Phone.held = look.held; Repo.preview(look.state); at = i }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            try { look.then() } catch (e: Throwable) { bad += "$tag $size ${look.name}: couldn't be worked: ${e.message?.take(160)}" }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); problems().filter { size != "largest" || it.startsWith("cut") }.forEach { bad += "$tag $size ${look.name}: $it" }
            if (size == "phone" || only != null || System.getProperty("pictures") == "all") { val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(Canvas(b)) }; File(out, "${tag}_${look.name}${if (size == "phone") "" else "_$size"}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        }
        File(out, "problems_${tag}_$size.txt").writeText(bad.joinToString("\n") + "\n"); assertTrue(bad.joinToString("\n", "\n"), bad.isEmpty())
    }
    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi") fun phone() = check("phone")
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallPhoneBigText() = check("small")
    /** At twice the size, long words may have to break, but nothing may be lost. */
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f) fun largestText() = check("largest")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun tablet() = check("tablet")
    @Test @Config(qualifiers = "w690dp-h830dp-hdpi") fun fold() = check("fold")
    @Test @Config(qualifiers = "w860dp-h380dp-land-hdpi") fun sideways() = check("sideways")
    /** The home screen widget, at every size it can be. */
    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi") fun widget() { ready(); val d = 2f; val bad = mutableListOf<String>(); val exact = android.view.View.MeasureSpec.EXACTLY
        listOf(330 to 72, 232 to 72, 232 to 180, 330 to 170, 150 to 150, 160 to 64, 72 to 72, 220 to 122, 220 to 146).forEach { (w, h) -> listOf("on" to busy, "off" to busy.copy(protect = false), "new" to none).forEach { (name, s) ->
            Phone.held = name != "new"; Repo.preview(s); val v = GuardWidget.views(rule.activity, GuardWidget.shape(w, h), w < 310, now).apply(rule.activity, android.widget.FrameLayout(rule.activity))
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec((w * d).toInt(), exact), android.view.View.MeasureSpec.makeMeasureSpec((h * d).toInt(), exact)); v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            fun look(x: android.view.View) { if (x.visibility != android.view.View.VISIBLE) return; if (x is android.view.ViewGroup) for (i in 0 until x.childCount) look(x.getChildAt(i)); if (x is TextView && x.text.isNotEmpty()) { val l = x.layout
                if (l == null || (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } || l.getLineEnd(l.lineCount - 1) < x.text.length || l.height > x.height + 2 || x.height == 0 || (x.parent as android.view.View).let { x.bottom > it.height + 1 || x.right > it.width + 1 }) bad += "$tag widget $w x $h $name: “${x.text}”" } }
            look(v); val b = Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File(out, "${tag}_widget_${w}_${h}_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } } }
        File(out, "problems_${tag}_widget.txt").writeText(bad.joinToString("\n") + "\n"); assertTrue(bad.joinToString("\n", "\n"), bad.isEmpty()) }
}
