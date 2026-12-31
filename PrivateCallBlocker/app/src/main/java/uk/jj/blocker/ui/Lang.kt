// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import uk.jj.blocker.Nav
import uk.jj.blocker.R
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.theme.P
import java.io.File
import java.util.Locale

/**
 * The app's language. It follows the phone unless the user picks another one here. Android 13 and newer keep the
 * choice themselves, so it also shows in the phone's own settings. Older phones keep it in a small file.
 */
object Lang {
    /** Each language by its own name, so anyone can find theirs. An empty tag follows the phone. */
    val ALL = listOf("en" to "English", "de" to "Deutsch", "es" to "Español", "fr" to "Français", "id" to "Bahasa Indonesia", "it" to "Italiano", "pt-BR" to "Português (Brasil)", "ru" to "Русский", "tr" to "Türkçe", "hi" to "हिन्दी", "zh-Hans-CN" to "简体中文")
    private fun file(c: Context) = File(c.noBackupFilesDir, "language")

    fun chosen(c: Context): String {
        val tag = if (Build.VERSION.SDK_INT >= 33) c.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag().orEmpty() else runCatching { file(c).readText() }.getOrDefault("")
        return if (tag.isEmpty()) "" else ALL.firstOrNull { it.first == tag }?.first ?: ALL.firstOrNull { Locale.forLanguageTag(it.first).language == Locale.forLanguageTag(tag).language }?.first ?: ""
    }
    fun choose(a: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= 33) a.getSystemService(LocaleManager::class.java).applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        else { if (tag.isEmpty()) file(a).delete() else runCatching { file(a).writeText(tag) }; a.recreate() }
    }
    /** The language the words on screen are really in, so dates and country names match them even when the phone uses a language the app doesn't have. */
    var speaks: Locale = Locale.UK; private set
    fun spoken(c: Context): Locale { val words = Locale.forLanguageTag(c.getString(R.string.locale_tag)); val phone = c.resources.configuration.locales[0]; return if (phone.language == words.language) phone else words }
    fun settle(c: Context) { speaks = spoken(c) }

    /** Puts the chosen language in place on phones older than Android 13. */
    fun wrap(c: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return c
        val tag = chosen(c); if (tag.isEmpty()) { Locale.setDefault(Resources.getSystem().configuration.locales[0]); return c }
        val l = Locale.forLanguageTag(tag); Locale.setDefault(l); return c.createConfigurationContext(Configuration().apply { setLocales(LocaleList(l)) }) // Only the language is set, so dark mode, text size and turning the phone still get through.
    }
}


/** Follow the phone, or pick a language just for this app. */
@Composable
fun LanguageScreen(nav: Nav) { val p = P; val c = LocalContext.current; val a = c as? Activity; var now by remember { mutableStateOf(Lang.chosen(c)) }
    Page(s(R.string.set_lang), nav::back) { Spacer(Modifier.height(12.dp)); GlassCard(padding = 8.dp) {
        (listOf("" to s(R.string.theme_system)) + Lang.ALL).forEach { (tag, name) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).selectable(now == tag, role = Role.RadioButton) { if (now != tag) { now = tag; a?.let { Lang.choose(it, tag) } } }.padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(now == tag, null, colors = RadioButtonDefaults.colors(selectedColor = p.ice, unselectedColor = p.faint)); Spacer(Modifier.width(14.dp)); Text(name, style = MaterialTheme.typography.titleMedium) } } } } }
