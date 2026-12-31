// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uk.jj.blocker.R
import uk.jj.blocker.data.Repo

/**
 * The optional app lock. It covers the screen and nothing else: calls are screened while the app is shut, so the list
 * itself is protected by the phone's security chip and never waits for this.
 */
object Gate {
    /** True once the fingerprint or PIN has been given. A fresh start is always shut. */
    var open by mutableStateOf(false); private set
    private var leftAt = 0L; private var heldUntil = 0L
    private fun now() = SystemClock.elapsedRealtime()
    val shut get() = Repo.state.lock && !open

    fun pass() { open = true; leftAt = 0 }
    fun shutNow() { open = false }
    /** Android's own file and contact pickers cover the app, which would otherwise count as leaving it. */
    fun hold() { heldUntil = now() + 10 * 60_000L }
    /** Android hands over what was picked before the app is back on screen, so [back] is what ends the wait then. */
    fun release() { if (leftAt == 0L) heldUntil = 0 }
    fun left() { leftAt = now() }
    fun back() { if (leftAt > 0 && now() > heldUntil && now() - leftAt >= Repo.state.lockMinutes * 60_000L) open = false; leftAt = 0; heldUntil = 0 }
}

/** The phone's own fingerprint, face or PIN check. */
object PhoneCheck {
    private var active: CancellationSignal? = null
    /** Whether the phone has any screen lock at all. */
    fun secure(c: Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun ask(a: Activity, done: (Boolean) -> Unit) {
        active?.cancel(); val signal = CancellationSignal(); active = signal
        val b = BiometricPrompt.Builder(a).setTitle(a.getString(R.string.lk_prompt, a.getString(R.string.app_name))).setSubtitle(a.getString(R.string.lk_prompt_sub)).setConfirmationRequired(false)
        @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL) else b.setDeviceCredentialAllowed(true)
        val back = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { if (active === signal) { active = null; done(true) } }
            override fun onAuthenticationError(code: Int, m: CharSequence) { if (active === signal) { active = null; done(false) } }
        }
        try { b.build().authenticate(signal, a.mainExecutor, back) } catch (_: Exception) { active = null; done(false) }
    }
}
