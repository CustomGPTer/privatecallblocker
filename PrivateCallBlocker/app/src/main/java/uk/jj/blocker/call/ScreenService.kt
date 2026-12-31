// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.call

import android.net.Uri
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import uk.jj.blocker.data.*
import kotlin.concurrent.thread

/** Android hands every call from outside the contacts to this service before the phone rings. */
class ScreenService : CallScreeningService() {
    override fun onScreenCall(d: Call.Details) {
        val began = SystemClock.elapsedRealtime(); val number = numberOf(d.handle)
        if (d.callDirection != Call.Details.DIRECTION_INCOMING) { if (!number.isNullOrEmpty()) thread(name = "rang") { if (Repo.ready(8_000)) { Repo.dialled(Numbers.dialled(number), Repo.now()); Repo.settle() } }; return }
        thread(name = "screen") {
            // If anything at all goes wrong, the call rings as normal. A missed scam is better than a missed emergency.
            // The country is looked up each time, because the app can be started before the SIM is ready.
            var key: String? = null; var saved = false
            val v = try { if (number != null && Repo.ready(3_500)) { runCatching { Repo.country(this) }; val k = Numbers.key(number); key = k; saved = Phone.saved(this, k); decide(Repo.state, k, saved, Repo.now()) } else Verdict(null, Why.OK) } catch (_: Exception) { Verdict(null, Why.OK) }
            respondToCall(d, answer(v))
            // Android stops waiting after five seconds and lets the call ring, so a late answer is never counted as a stopped call.
            val late = SystemClock.elapsedRealtime() - began > 4_500; val real = if (late) Verdict(null, Why.OK) else v
            val k = key ?: return@thread; if (!keeps(real, saved)) return@thread
            val at = Repo.now(); Repo.record(k, real, at)
            if (real.act != null) { if (Repo.state.tell) Notices.stopped(this, k, real, at) } else if (k.isNotEmpty() && real.why in ASK && askAbout(Repo.state, k, Repo.latest, true, at)) Notices.recent(this, k)
            if (Repo.state.keepDays == 0 && Repo.state.calls.isNotEmpty()) runCatching { Later.tidy(this) }
            Repo.settle()
        }
    }

    companion object {
        /** Calls worth offering to block afterwards. */
        val ASK = setOf(Why.OK, Why.OFF, Why.REPEAT, Why.WAITING)

        /** Whether a call goes in the history. Someone saved is only ever noted when the user has blocked them. */
        fun keeps(v: Verdict, saved: Boolean) = v.act != null || (!saved && v.why != Why.CONTACT)

        /** The caller's number, an empty text when it was withheld, or null for something that isn't a phone number, such as an internet call. */
        fun numberOf(h: Uri?): String? = when {
            h == null -> ""
            h.scheme == "tel" -> h.schemeSpecificPart.orEmpty().let { n -> if (n.any { it.isDigit() } && !n.startsWith("-")) n else "" }
            else -> null
        }
        fun answer(v: Verdict): CallResponse = CallResponse.Builder().apply { when (v.act) {
            Act.CUT -> { setDisallowCall(true); setRejectCall(true); setSkipNotification(true) }
            Act.SILENCE -> setSilenceCall(true)
            null -> {}
        } }.build()
    }
}
