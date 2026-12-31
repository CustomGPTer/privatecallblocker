// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.opening.stillPhone
import uk.jj.blocker.ui.theme.P
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The time, refreshed each minute while the app is open and each time it's opened. */
object Now { var ms by mutableLongStateOf(System.currentTimeMillis()); private set; var visits by mutableIntStateOf(0); private set
    fun tick() { ms = System.currentTimeMillis() }; fun visit() { tick(); visits++ } }

@Composable fun s(id: Int, vararg a: Any) = stringResource(id, *a)
@Composable fun many(id: Int, n: Int, vararg a: Any) = pluralStringResource(id, n, *(if (a.isEmpty()) arrayOf(count(n.toLong())) else a))
fun count(n: Long): String = NumberFormat.getIntegerInstance(Lang.speaks).format(n)

fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
@Composable fun dayName(d: LocalDate): String { val today = day(Now.ms); return when (d) { today -> s(R.string.today); today.minusDays(1) -> s(R.string.yesterday); else -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Lang.speaks)) } }
/** A day counted from 1970, written out in full. */
fun longDate(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Lang.speaks))
@Composable fun clock(at: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(java.util.Date(at))
@Composable fun whenSaid(at: Long): String = s(R.string.day_time, dayName(day(at)), clock(at))

fun PhoneNumberType.text(): Int? = when (this) {
    PhoneNumberType.MOBILE -> R.string.t_mobile; PhoneNumberType.FIXED_LINE -> R.string.t_landline; PhoneNumberType.TOLL_FREE -> R.string.t_free
    PhoneNumberType.PREMIUM_RATE -> R.string.t_premium; PhoneNumberType.PERSONAL_NUMBER -> R.string.t_personal; PhoneNumberType.SHARED_COST -> R.string.t_shared; PhoneNumberType.VOIP -> R.string.t_internet
    PhoneNumberType.UAN -> R.string.t_company; else -> null
}
/** Where a number is from and what kind it is, such as "Leeds · Landline". */
@Composable fun about(key: String): String { if (key.isEmpty()) return s(R.string.withheld_sub); val fake = remember(key) { if (Numbers.fake(key)) R.string.t_fake else if (Issued.never(key)) R.string.t_unissued else null }; if (fake != null) return s(fake)
    val place = remember(key, Lang.speaks) { Numbers.place(key, Lang.speaks) }; val type = remember(key) { Numbers.type(key) }.text()?.let { s(it) }; return listOfNotNull(place.ifEmpty { null }, type).joinToString(" · ").ifEmpty { s(if (key.startsWith("+")) R.string.t_phone else R.string.t_short) } }
@Composable fun title(e: Entry): String = remember(e.id) { if (e.range) Numbers.prettyRange(e.match) else Numbers.pretty(e.match) }
fun country(code: String): String = java.util.Locale("", code).getDisplayCountry(Lang.speaks)
fun flag(code: String): String = code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

fun Rule.title() = when (this) { Rule.WITHHELD -> R.string.r_withheld; Rule.FOREIGN -> R.string.r_foreign; Rule.PREMIUM -> R.string.r_premium; Rule.FAKE -> R.string.r_fake; Rule.UNKNOWN -> R.string.r_unknown }
fun Rule.sub() = when (this) { Rule.WITHHELD -> R.string.r_withheld_sub; Rule.FOREIGN -> R.string.r_foreign_sub; Rule.PREMIUM -> R.string.r_premium_sub; Rule.FAKE -> R.string.r_fake_sub; Rule.UNKNOWN -> R.string.r_unknown_sub }
fun Rule.icon(): ImageVector = when (this) { Rule.WITHHELD -> Icons.Rounded.VisibilityOff; Rule.FOREIGN -> Icons.Rounded.Public; Rule.PREMIUM -> if (uk.jj.blocker.data.Numbers.home == "GB") Icons.Rounded.CurrencyPound else Icons.Rounded.Payments; Rule.FAKE -> Icons.Rounded.GppBad; Rule.UNKNOWN -> Icons.Rounded.PersonOff }
fun Act.text() = if (this == Act.CUT) R.string.act_cut else R.string.act_silent

@Composable fun Act?.colour(): Color = when (this) { Act.CUT -> P.danger; Act.SILENCE -> P.warn; null -> P.ice }
fun Act?.icon(): ImageVector = when (this) { Act.CUT -> Icons.Rounded.Block; Act.SILENCE -> Icons.Rounded.NotificationsOff; null -> Icons.Rounded.CallReceived }

/** A clock from 0 to 1 that repeats for ever, for the gentle animations. It rests at [rest] when the user has animations turned off. */
@Composable
fun loop(ms: Int, rest: Float = 0f, back: Boolean = false): State<Float> {
    if (stillPhone()) return remember { mutableFloatStateOf(rest) }
    return rememberInfiniteTransition(label = "loop").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = if (back) FastOutSlowInEasing else LinearEasing), if (back) RepeatMode.Reverse else RepeatMode.Restart), label = "loop")
}

/**
 * Asks Android for a permission. Once someone has said no for good, Android answers by itself without asking, so [blocked]
 * opens the phone's settings instead. A no that was given just now is taken as a no.
 */
@Composable
fun rememberAsk(permission: String, blocked: Context.() -> Unit, then: () -> Unit = {}): () -> Unit { val c = LocalContext.current; val a = c as? android.app.Activity; var before by remember { mutableStateOf(false) }
    // Android only suggests explaining between the first no and the last, so no suggestion before or after means it never asked.
    fun explain() = a?.shouldShowRequestPermissionRationale(permission) == true
    val go = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { yes -> uk.jj.blocker.call.Phone.refresh(c); if (!yes && !before && !explain()) c.blocked() else then() }
    return { before = explain(); go.launch(permission) } }

private fun Context.start(i: Intent) = try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
fun Context.go(i: Intent) = start(i)
const val PAGE = "https://torusapps.com/privatecallblocker/"
const val SOURCE = "github.com/CustomGPTer/privatecallblocker"
/** Opens CallGuard if it's on this phone, or its page if it isn't. */
fun Context.openCallGuard() { val i = packageManager.getLaunchIntentForPackage("uk.jj.callguard"); if (i == null || !start(i)) openPage("https://torusapps.com/callguard/") }
/** Opens a web page in the phone's own browser. */
fun Context.openPage(url: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
fun Context.openNotificationSettings() = start(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
fun Context.openAppSettings() = start(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
/** What's on the clipboard, read only when the user taps Paste. */
fun Context.pasted(): String? = getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.takeIf { it.isNotBlank() }

/** A short, firm tap in the hand when a number is blocked, using the phone's own touch feedback. */
fun View.thud() { performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS) }
fun View.tick() { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
