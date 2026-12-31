// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.call

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What Android currently lets the app do. Checked again each time the app is opened, because it can be changed in the phone's settings. */
object Phone {
    /** Whether this is the phone's call screening app. Without it, no call can be stopped. */
    var held by mutableStateOf(false)
    /** Whether the device can screen calls at all. Most tablets can't. */
    var able by mutableStateOf(true)
    var contacts by mutableStateOf(false)
    var notices by mutableStateOf(true)

    fun refresh(c: Context) {
        val r = c.getSystemService(RoleManager::class.java)
        able = r?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true; held = able && r?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        contacts = mayRead(c); notices = Notices.allowed(c)
    }
    fun askRole(c: Context): Intent? = c.getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) }?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
    fun mayRead(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun find(c: Context, number: String): String? = c.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null).use { if (it == null) throw IllegalStateException() else if (it.moveToFirst()) it.getString(0).orEmpty() else null }
    /** Whether a ringing number belongs to someone saved. If the contacts can't be read just then, it counts as saved, so the call rings. */
    fun saved(c: Context, number: String) = number.isNotEmpty() && mayRead(c) && runCatching { find(c, number) != null }.getOrDefault(true)
    /** The saved name for a number, or null when it isn't in the contacts or the app hasn't been allowed to look. */
    fun name(c: Context, number: String): String? = if (number.isEmpty() || !mayRead(c)) null else runCatching { find(c, number) }.getOrNull()
}
