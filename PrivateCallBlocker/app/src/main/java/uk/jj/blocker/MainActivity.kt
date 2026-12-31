// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.jj.blocker.call.GuardWidget
import uk.jj.blocker.call.Phone
import uk.jj.blocker.data.Repo
import uk.jj.blocker.data.Rule
import uk.jj.blocker.security.Gate
import uk.jj.blocker.ui.Lang
import uk.jj.blocker.ui.LanguageScreen
import uk.jj.blocker.ui.Now
import uk.jj.blocker.ui.calls.CallsTab
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.files.BackupScreen
import uk.jj.blocker.ui.files.FilesScreen
import uk.jj.blocker.ui.files.ImportScreen
import uk.jj.blocker.ui.files.RestoreScreen
import uk.jj.blocker.ui.guide.Guide
import uk.jj.blocker.ui.guide.HelpScreen
import uk.jj.blocker.ui.guide.Setup
import uk.jj.blocker.ui.home.HomeTab
import uk.jj.blocker.ui.lock.LockScreen
import uk.jj.blocker.ui.numbers.AddScreen
import uk.jj.blocker.ui.numbers.BlockedTab
import uk.jj.blocker.ui.numbers.NumberScreen
import uk.jj.blocker.ui.opening.OpeningScreen
import uk.jj.blocker.ui.opening.mark
import uk.jj.blocker.ui.rules.CountriesScreen
import uk.jj.blocker.ui.rules.HoursScreen
import uk.jj.blocker.ui.rules.RulesTab
import uk.jj.blocker.ui.rules.TestScreen
import uk.jj.blocker.ui.s
import uk.jj.blocker.ui.settings.AboutScreen
import uk.jj.blocker.ui.settings.PrivacyScreen
import uk.jj.blocker.ui.settings.SettingsTab
import uk.jj.blocker.ui.settings.UnreadableScreen
import uk.jj.blocker.ui.simple.*
import uk.jj.blocker.ui.theme.Backdrop
import uk.jj.blocker.ui.theme.BlockerTheme
import uk.jj.blocker.ui.theme.P
import kotlin.concurrent.thread

class BlockerApp : Application() {
    // A ringing call can be what starts the app, so the list is read straight away and nothing else is waited for.
    override fun onCreate() { super.onCreate(); thread(name = "load", priority = Thread.MAX_PRIORITY) { Repo.init(this) }
        // The widget keeps up with every change that it shows.
        Repo.watch = { a, b -> if (a.protect != b.protect || a.stopped != b.stopped || a.lock != b.lock || a.setUp != b.setUp) GuardWidget.refresh(this) } }
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(c: android.content.Context) = super.attachBaseContext(Lang.wrap(c))
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); Lang.settle(this); Phone.refresh(this); val fresh = savedInstanceState == null; if (fresh) receive(intent)
        thread { if (Repo.ready(8_000)) GuardWidget.refresh(this) } // in case the language has just changed
        setContent {
            val theme = Repo.state.theme; val dark = when (theme) { "dark", "black" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { val none = android.graphics.Color.TRANSPARENT; val bars = if (dark) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none); enableEdgeToEdge(bars, bars); window.isNavigationBarContrastEnforced = false }
            // With the app lock on, the lists don't show in the phone's list of recent apps either.
            val hide = Repo.state.lock; LaunchedEffect(hide) { if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide) else if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            BlockerTheme(dark, theme == "black") { QuietKeyboard { Bigger { Root(fresh) } } }
        }
    }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) Gate.left(); if (Phone.held != wasHeld) { wasHeld = Phone.held; thread { GuardWidget.refresh(this) } } }
    private var wasHeld = false
    override fun onStart() { super.onStart(); Gate.back(); Now.visit(); Phone.refresh(this); Repo.country(this); if (Repo.load == Repo.Load.READY) Repo.tidy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); receive(intent) }

    /** Takes a number shared or selected in another app, or the page a notification points to. Nothing is blocked until the user taps the button. */
    private fun receive(i: Intent?) { if (i != null && i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return // Opened from the recent apps, which hands over the last share again.
        when (i?.action) {
        Intent.ACTION_SEND -> i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.let { Repo.incoming = it.toString().take(20_000) }
        Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.let { Repo.incoming = it.toString().take(20_000) }
        "open" -> Go.route = i.getStringExtra("route")?.takeIf { it.startsWith("number:") || it.startsWith("tab:") || it == "add:" }
    } }
}

/** A page asked for from outside, such as by a notification. */
object Go { var route by mutableStateOf<String?>(null)
    private var shares = 0
    /** A fresh Add page each time something is shared, so a second share never lands on the page still showing the first. */
    fun add() = "add:${++shares}" }

/** Asks the keyboard not to learn from anything typed here. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QuietKeyboard(content: @Composable () -> Unit) = InterceptPlatformTextInput({ request, next -> next.startInputMethod(PlatformTextInputMethodRequest { info -> request.createInputConnection(info).also { info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING } }) }, content)

@Composable
internal fun Root(fresh: Boolean) {
    var opening by rememberSaveable { mutableStateOf(fresh) }; val ready = Repo.load != Repo.Load.LOADING; val place = rememberPlace()
    val screen = when { opening && !(ready && !Repo.state.opening) -> "opening"; !ready -> "wait"; Repo.load == Repo.Load.UNREADABLE -> "unreadable"; !Repo.state.setUp -> "setup"; Gate.shut -> "lock"; Repo.state.simple -> "simple"; else -> "app" }
    // Anything half typed is still there once the lock is opened, as it is when the phone is turned.
    val kept = rememberSaveableStateHolder()
    LaunchedEffect(screen) { if (screen == "setup") { place.stack.clear(); place.tab.value = Tab.HOME; kept.removeState("app"); kept.removeState("simple") } }
    LaunchedEffect(Unit) { while (true) { delay(20_000); Now.tick() } }
    if (Repo.unsaved) AlertDialog({ Repo.unsaved = false }, { TextButton({ Repo.unsaved = false }) { Text(s(R.string.done), color = P.ice, style = MaterialTheme.typography.labelLarge) } }, title = { Text(s(R.string.full), style = MaterialTheme.typography.headlineSmall) }, text = { Text(s(R.string.full_b), style = MaterialTheme.typography.bodyMedium) }, containerColor = P.solid)
    AnimatedContent(screen, transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(240)) }, label = "root") { x -> when (x) {
        "opening" -> OpeningScreen(ready) { opening = false }
        "wait" -> Backdrop {}
        "unreadable" -> Backdrop { UnreadableScreen() }
        "setup" -> Backdrop { Setup() }
        "lock" -> Backdrop { LockScreen() }
        "simple" -> kept.SaveableStateProvider("simple") { SimpleShell(place) }
        else -> kept.SaveableStateProvider("app") { Shell(place) }
    } }
}

enum class Tab(val label: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Rounded.Home), BLOCKED(R.string.tab_blocked, Icons.Rounded.Block), CALLS(R.string.tab_calls, Icons.Rounded.Call), RULES(R.string.tab_rules, Icons.Rounded.Tune), SETTINGS(R.string.tab_settings, Icons.Rounded.Settings),
}

/** Moves between pages. */
class Nav(val stack: SnapshotStateList<String>, private val beside: Boolean = false, private val setTab: (Tab) -> Unit) {
    fun go(route: String) { if (stack.lastOrNull() == route) return; if (beside) stack.clear(); stack.add(route) }
    fun back() { stack.removeLastOrNull() }
    fun number(key: String) = go("number:$key")
    /** Replaces the page on top, so Back skips it. */
    fun swap(route: String) { if (stack.isEmpty()) stack.add(route) else stack[stack.lastIndex] = route }
    fun tab(t: Tab) { stack.clear(); setTab(t) }
}

class Place(val tab: MutableState<Tab>, val stack: SnapshotStateList<String>)
@Composable
fun rememberPlace(startTab: Tab = Tab.HOME, start: List<String> = emptyList()) = Place(rememberSaveable { mutableStateOf(startTab) },
    rememberSaveable(saver = listSaver<SnapshotStateList<String>, String>({ it.toList() }, { mutableStateListOf<String>().apply { addAll(it) } })) { mutableStateListOf<String>().apply { addAll(start) } })

@Composable
fun Shell(startTab: Tab = Tab.HOME, start: List<String> = emptyList()) = Shell(rememberPlace(startTab, start))

@Composable
fun Shell(place: Place) {
    var tab by place.tab; val stack = place.stack; val nav = remember { Nav(stack) { tab = it } }
    // On a wide screen the list stays in view, so choosing something else there replaces the page beside it.
    val side = remember { Nav(stack, true) { tab = it } }
    // A page keeps its place while another is open on top of it, and forgets it once it's closed.
    val pages = rememberSaveableStateHolder(); val open = remember { mutableSetOf<String>() }; val now = stack.toSet()
    SideEffect { (open - now).forEach(pages::removeState); open.clear(); open += now }
    BackHandler(stack.isNotEmpty()) { nav.back() }
    BackHandler(stack.isEmpty() && tab != Tab.HOME) { tab = Tab.HOME }
    LaunchedEffect(Repo.incoming) { if (Repo.incoming != null) { stack.clear(); stack.add(Go.add()) } }
    LaunchedEffect(Go.route) { Go.route?.let { r -> Go.route = null; stack.clear(); if (r.startsWith("tab:")) Tab.entries.firstOrNull { it.name == r.drop(4) }?.let { tab = it } else stack.add(r) } }
    Backdrop {
        BoxWithConstraints {
            // One row for every size, so folding or turning the phone keeps whatever is open and half typed.
            val rail = maxWidth >= 600.dp; val pair = maxWidth >= 840.dp
            Row(Modifier.fillMaxSize()) {
                if (rail) Rail(tab) { t -> stack.clear(); tab = t }
                if (pair) { Box(Modifier.weight(0.46f).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) { TabContent(tab, side) }; VerticalDivider(color = P.border) }
                Box(Modifier.weight(0.54f).then(if (rail) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier)) {
                    AnimatedContent(stack.lastOrNull(), transitionSpec = { (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { if (targetState != null) it / 12 else -it / 14 }) togetherWith fadeOut(tween(150)) }, label = "nav") { route ->
                        pages.SaveableStateProvider(route ?: "") { when { route != null -> Screen(route, nav); !rail -> Tabs(tab, { tab = it }, nav); !pair -> TabContent(tab, nav); tab == Tab.HOME -> CallsTab(side); else -> Nothing() } }
                    }
                }
            }
        }
    }
}

/** One page at a time and no bar, whatever the size of the screen. */
@Composable
fun SimpleShell(place: Place) { val stack = place.stack; val nav = remember { Nav(stack) { stack.clear() } }; val pages = rememberSaveableStateHolder()
    BackHandler(stack.isNotEmpty()) { nav.back() }
    LaunchedEffect(Repo.incoming) { if (Repo.incoming != null) { stack.clear(); stack.add(Go.add()) } }
    LaunchedEffect(Go.route) { Go.route?.let { r -> Go.route = null; stack.clear(); if (!r.startsWith("tab:")) stack.add(r) else if (r == "tab:CALLS") stack.add("scalls") } }
    Backdrop { AnimatedContent(stack.lastOrNull(), transitionSpec = { (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { if (targetState != null) it / 12 else -it / 14 }) togetherWith fadeOut(tween(150)) }, label = "simple") { r -> pages.SaveableStateProvider(r ?: "") { if (r == null) SimpleHome(nav) else Screen(r, nav) } } } }

/** The page beside a list before anything has been chosen. */
@Composable
private fun Nothing() = Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { val p = P; Canvas(Modifier.size(120.dp).alpha(0.6f)) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
    Text(s(R.string.pane_empty), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 40.dp, vertical = 18.dp)) }

@Composable
private fun Screen(route: String, nav: Nav) { val arg = route.substringAfter(':', "")
    when (route.substringBefore(':')) {
        "add" -> { val first = remember { Repo.incoming.orEmpty() }; LaunchedEffect(Unit) { Repo.incoming = null }; AddScreen(first, false, nav) }
        "allow" -> AddScreen("", true, nav)
        "number", "entry" -> NumberScreen(arg, nav)
        "countries" -> CountriesScreen(nav); "test" -> TestScreen(nav); "help" -> HelpScreen(nav); "guide" -> Guide(s(R.string.done), nav::back); "privacy" -> PrivacyScreen(nav); "language" -> LanguageScreen(nav)
        "hours" -> HoursScreen(Rule.entries.firstOrNull { it.name == arg } ?: Rule.WITHHELD, nav); "files" -> FilesScreen(nav); "backup" -> BackupScreen(nav); "import" -> ImportScreen(nav)
        "restore" -> RestoreScreen(nav::back) { Repo.restore(it); nav.tab(Tab.HOME) }
        "scalls" -> SimpleCalls(nav); "snumbers" -> SimpleNumbers(nav); "smore" -> SimpleMore(nav)
        else -> AboutScreen(nav)
    } }

@Composable
private fun Tabs(tab: Tab, onTab: (Tab) -> Unit, nav: Nav) { val p = P
    Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0), bottomBar = {
        // Docked to the bottom edge, full width.
        NavigationBar(containerColor = p.bar, tonalElevation = 0.dp) { Tab.entries.forEach { t -> NavigationBarItem(tab == t, { onTab(t) }, { Icon(t.icon, null) }, label = { InShape { FitLabel(s(t.label), MaterialTheme.typography.labelMedium, if (tab == t) p.text else p.muted) } }, colors = NavigationBarItemDefaults.colors(selectedIconColor = p.ice, unselectedIconColor = p.muted, indicatorColor = p.ice.copy(alpha = 0.18f))) } }
    }) { pad -> Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) { TabContent(tab, nav) } } }

@Composable
private fun TabContent(tab: Tab, nav: Nav) = AnimatedContent(tab, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "tab") { when (it) { Tab.HOME -> HomeTab(nav); Tab.BLOCKED -> BlockedTab(nav); Tab.CALLS -> CallsTab(nav); Tab.RULES -> RulesTab(nav); Tab.SETTINGS -> SettingsTab(nav) } }

/** On unfolded phones, tablets and phones held sideways, the bar sits down the side, full height, so pages keep their room. */
@Composable
private fun Rail(tab: Tab, onTab: (Tab) -> Unit) { val p = P
    NavigationRail(containerColor = p.bar, windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) { Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Tab.entries.forEach { t -> NavigationRailItem(tab == t, { onTab(t) }, { Icon(t.icon, null) }, label = { InShape { FitLabel(s(t.label), MaterialTheme.typography.labelMedium, if (tab == t) p.text else p.muted) } }, colors = NavigationRailItemDefaults.colors(selectedIconColor = p.ice, unselectedIconColor = p.muted, indicatorColor = p.ice.copy(alpha = 0.18f))) } } } }
