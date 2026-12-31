// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.data

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber
import com.google.i18n.phonenumbers.ShortNumberInfo
import com.google.i18n.phonenumbers.geocoding.PhoneNumberOfflineGeocoder
import java.util.Locale

/**
 * Reads phone numbers however they're written, so 0161 496 0123, +44 161 496 0123 and 0044 (0)161 4960123 are all the
 * same caller. Everything here works on the phone, without the internet.
 */
object Numbers {
    private val util: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }
    /** The country the phone's SIM belongs to. Numbers written without a country code are read as being from here. */
    @Volatile var home: String = "GB"

    /** Loads the number rules ahead of the first call. */
    fun warm() { runCatching { util.isValidNumber(util.getExampleNumber(home)) } }

    private val ALWAYS = setOf("999", "112", "911", "111", "101", "105", "119", "000")
    private fun digits(raw: String) = raw.filter { it.isDigit() }.map { Character.digit(it, 10) }.joinToString("")

    private fun parse(raw: String): PhoneNumber? = try { util.parse(raw, home) } catch (_: NumberParseException) { null }
    private fun full(raw: String): PhoneNumber? = parse(raw)?.takeIf { util.isPossibleNumberWithReason(it) == PhoneNumberUtil.ValidationResult.IS_POSSIBLE }

    /** How a number is stored and compared: the full international form, or its bare digits when it's a short code. Empty when there are no digits. */
    fun key(raw: String?): String {
        val t = raw?.trim().orEmpty(); val d = digits(t); if (d.isEmpty()) return ""
        return full(t)?.let { util.format(it, PhoneNumberFormat.E164) } ?: if (t.startsWith("+")) "+$d" else d
    }

    /** Whether there's enough here to block as one number: a real number, one that's at least as long as a real one, or a short code such as 60006. */
    fun complete(raw: String): Boolean { val k = key(raw); if (!k.startsWith("+")) return k.length in 3..6 && !k.startsWith("0")
        val n = full(k) ?: return false; val rest = util.getNationalSignificantNumber(n); return util.isValidNumber(n) || rest.length >= length(n.countryCode, rest) }

    /** Numbers nobody should ever be able to block by accident, such as 999 ringing back. */
    fun emergency(key: String) = key in ALWAYS || (key.length <= 6 && runCatching { ShortNumberInfo.getInstance().isEmergencyNumber(key, home) }.getOrDefault(false))

    fun pretty(key: String): String { if (!key.startsWith("+")) return key
        val n = parse(key) ?: return key; return util.format(n, if (n.countryCode == util.getCountryCodeForRegion(home)) PhoneNumberFormat.NATIONAL else PhoneNumberFormat.INTERNATIONAL) }

    /** The country a number belongs to, or null when it doesn't say. */
    fun region(key: String): String? = parse(key)?.takeIf { key.startsWith("+") }?.let { n -> util.getRegionCodeForNumber(n)?.takeIf { it != "001" } ?: util.getRegionCodeForCountryCode(n.countryCode).takeIf { it.length == 2 } }
    /** Dialling codes shared by separate countries, such as +1 for the United States, Canada and Jamaica. Jersey, Guernsey and the Isle of Man count as home in the UK. */
    private val SHARED = setOf(1, 7)
    private val PLACED = setOf(PhoneNumberType.FIXED_LINE, PhoneNumberType.MOBILE, PhoneNumberType.FIXED_LINE_OR_MOBILE)
    fun foreign(key: String): Boolean { if (!key.startsWith("+")) return false; val here = util.getCountryCodeForRegion(home); val n = parse(key) ?: return !key.startsWith("+$here")
        // With a shared code, only a landline or mobile says which country it's from. A freephone number belongs to all of them.
        return n.countryCode != here || (here in SHARED && util.getNumberType(n) in PLACED && util.getRegionCodeForNumber(n).let { it != null && it != home }) }

    /** A number the user has rung, without the code they put in front to hide or show their own, such as 141 in the UK. */
    fun dialled(raw: String): String { var t = raw.filter { it.isDigit() || it in "+*#" }.replace(Regex("^[*#]31#"), ""); if (home == "GB") t = t.replace(Regex("^(141|1470)(?=[0+])"), ""); if (util.getCountryCodeForRegion(home) == 1) t = t.replace(Regex("^\\*(67|82)"), ""); return key(t) }

    fun type(key: String): PhoneNumberType = if (!key.startsWith("+")) PhoneNumberType.UNKNOWN else parse(key)?.let(util::getNumberType) ?: PhoneNumberType.UNKNOWN
    fun premium(key: String) = type(key).let { it == PhoneNumberType.PREMIUM_RATE || it == PhoneNumberType.PERSONAL_NUMBER }

    /** A number that can't exist, such as one with too many digits or an area code nobody has. Short codes used by phone networks don't count, and neither does a UK number Ofcom says it has given out. */
    fun fake(key: String) = if (key.startsWith("+")) parse(key)?.let { !util.isValidNumber(it) && !(Issued.given(key) && util.isPossibleNumberWithReason(it) == PhoneNumberUtil.ValidationResult.IS_POSSIBLE) } ?: true else key.length > 6

    /** The town, city or country a number belongs to, from a list inside the app. Empty when it isn't known. */
    fun place(key: String, l: Locale): String { val n = parse(key)?.takeIf { key.startsWith("+") } ?: return ""
        val town = runCatching { PhoneNumberOfflineGeocoder.getInstance().getDescriptionForNumber(n, l, home) }.getOrDefault("")
        return if (foreign(key)) Locale("", region(key) ?: return town).getDisplayCountry(l).ifEmpty { town } else if (town == Locale("", home).getDisplayCountry(l)) "" else town }

    /** The start of a number as it's stored, or null when it's too short to be safe. "0203 812" becomes +44203812. */
    fun prefix(raw: String): String? {
        val t = raw.trim(); val d = digits(t)
        if (t.startsWith("+") || d.startsWith("00")) { val n = if (t.startsWith("+")) d else d.drop(2); val cc = (1..3).firstNotNullOfOrNull { l -> n.take(l).takeIf { it.length == l && util.getRegionCodeForCountryCode(it.toInt()) != "ZZ" } } ?: return null
            var rest = n.drop(cc.length); if (cc.toInt() == util.getCountryCodeForRegion(home)) { rest = rest.removePrefix(trunk()); if (rest.length < 2) return null }; return "+$cc$rest" }
        val rest = d.removePrefix(trunk()); return if (rest.length < 2) null else "+${util.getCountryCodeForRegion(home)}$rest"
    }
    private fun trunk() = util.getNddPrefixForRegion(home, true).orEmpty()
    private fun nation(prefix: String): Pair<Int, String>? { val n = prefix.removePrefix("+"); return (1..3).firstNotNullOfOrNull { l -> n.take(l).takeIf { it.length == l }?.toInt()?.takeIf { util.getRegionCodeForCountryCode(it) != "ZZ" } }?.let { it to n.drop(it.toString().length) } }
    private fun length(cc: Int, start: String): Int { val r = util.getRegionCodeForCountryCode(cc)
        val types = listOf(PhoneNumberType.MOBILE, PhoneNumberType.FIXED_LINE, PhoneNumberType.PREMIUM_RATE).mapNotNull { util.getExampleNumberForType(r, it) }.map { util.getNationalSignificantNumber(it) }
        return (types.firstOrNull { it.take(1) == start.take(1) } ?: types.firstOrNull())?.length ?: 10 }

    /** How many different numbers start this way. */
    fun span(prefix: String): Long { val (cc, rest) = nation(prefix) ?: return 1; var n = 1L; repeat((length(cc, rest) - rest.length).coerceIn(0, 12)) { n *= 10 }; return n }

    /** The start of a number the way people write it, with a dot for every digit that can be anything. */
    fun prettyRange(prefix: String): String { val (cc, rest) = nation(prefix) ?: return "$prefix…"; val here = cc == util.getCountryCodeForRegion(home)
        val typed = if (here) trunk() + rest else "+$cc$rest"; val f = util.getAsYouTypeFormatter(home); var out = ""; typed.forEach { out = f.inputDigit(it) }
        return out.trim() + if (span(prefix) > 1) " …" else "" }

    /** The start shared by a number and its neighbours, leaving off its last [off] digits. Never shorter than the area code. */
    fun neighbours(key: String, off: Int): String? { if (!key.startsWith("+")) return null; val (cc, rest) = nation(key) ?: return null; val keep = rest.length - off; return if (keep < 3 || off < 1) null else "+$cc${rest.take(keep)}" }

    /** Every phone number in a message, once each. Only whole ones, so a date is never taken for a number. */
    fun find(text: String): List<String> = util.findNumbers(text.take(20_000), home, PhoneNumberUtil.Leniency.POSSIBLE, 200).filter { util.isPossibleNumberWithReason(it.number()) == PhoneNumberUtil.ValidationResult.IS_POSSIBLE }.map { util.format(it.number(), PhoneNumberFormat.E164) }.distinct().take(100)

    /** Formats a number while it's being typed. */
    fun typing(raw: String): String { val t = raw.filter { it.isDigit() || it == '+' }; val f = util.getAsYouTypeFormatter(home); var out = ""; t.forEach { out = f.inputDigit(it) }; return out }
    /** The countries that count as abroad. */
    fun countries(): List<String> { val here = util.getCountryCodeForRegion(home); return util.supportedRegions.filter { it.length == 2 && it != home && (here in SHARED || util.getCountryCodeForRegion(it) != here) } }
}
