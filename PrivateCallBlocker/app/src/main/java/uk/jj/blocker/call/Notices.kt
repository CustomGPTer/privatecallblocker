// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.call

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.SystemClock
import uk.jj.blocker.MainActivity
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.Lang
import kotlin.concurrent.thread

/** Quiet notifications. None of them make a sound, and on a locked phone none of them show a number. */
object Notices {
    private const val STOPPED = "stopped"; private const val RECENT = "recent"; private const val GROUP = "stopped"; private const val GROUP_ID = 1; private const val RECENT_ID = 2
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
    fun allowed(c: Context) = manager(c).areNotificationsEnabled()

    private fun channels(c: Context) = manager(c).createNotificationChannels(listOf(
        NotificationChannel(STOPPED, c.getString(R.string.ch_stopped), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        NotificationChannel(RECENT, c.getString(R.string.ch_recent), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }))
    private fun open(c: Context, route: String) = PendingIntent.getActivity(c, route.hashCode(), Intent(c, MainActivity::class.java).setAction("open").putExtra("route", route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun action(c: Context, what: String, number: String, id: Int, label: Int) = Notification.Action.Builder(null as Icon?, c.getString(label), PendingIntent.getBroadcast(c, (what + number + id).hashCode(), Intent(c, NoticeReceiver::class.java).setAction(what).putExtra("number", number).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).apply { if (android.os.Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true) }.build() // Nobody can change the lists from a locked phone.
    private fun base(c: Context, channel: String, title: String, text: String?, hidden: Int): Notification.Builder { channels(c)
        fun b() = Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_notify).setColor(0xFF3FA9F5.toInt())
        return b().setContentTitle(title).setContentText(text).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(b().setContentTitle(c.getString(hidden)).build()) }

    fun stopped(app: Context, number: String, v: Verdict, at: Long) { val c = Lang.wrap(app); if (!allowed(c)) return; val id = 1000 + (at % 1_000_000).toInt()
        val who = if (number.isEmpty()) c.getString(R.string.withheld) else v.entry?.takeIf { !it.range }?.label?.ifBlank { null } ?: Numbers.pretty(number)
        val n = base(c, STOPPED, c.getString(if (v.act == Act.SILENCE) R.string.n_silenced else R.string.n_stopped, who), c.getString(v.why.text()), R.string.n_hidden).setGroup(GROUP).setWhen(at).setShowWhen(true).setContentIntent(open(c, "tab:CALLS"))
        if (number.isNotEmpty()) n.addAction(action(c, "allow", number, id, R.string.always_allow))
        manager(c).notify(id, n.build())
        manager(c).notify(GROUP_ID, base(c, STOPPED, c.getString(R.string.ch_stopped), null, R.string.n_hidden).setGroup(GROUP).setGroupSummary(true).setContentIntent(open(c, "tab:CALLS")).build()) }

    /** The backup for the after-call card, for phones that don't show it. The card takes this away again. */
    fun recent(app: Context, number: String) { val c = Lang.wrap(app); if (!allowed(c)) return
        manager(c).notify(RECENT_ID, base(c, RECENT, c.getString(R.string.n_call, Numbers.pretty(number)), c.getString(R.string.n_call_sub), R.string.n_call_hidden).setContentIntent(open(c, "number:$number")).addAction(action(c, "block", number, RECENT_ID, R.string.block)).build()) }
    fun clearRecent(c: Context) = manager(c).cancel(RECENT_ID)
    /** Takes every notification away, because they can show numbers. */
    fun clear(c: Context) = manager(c).cancelAll()

    internal fun done(app: Context, id: Int, text: Int, number: String) { val c = Lang.wrap(app); manager(c).notify(id, base(c, if (id == RECENT_ID) RECENT else STOPPED, c.getString(text, Numbers.pretty(number)), null, R.string.n_hidden).setTimeoutAfter(6_000).setContentIntent(open(c, "number:$number")).build()) }
}

fun Why.text() = when (this) {
    Why.OK, Why.CONTACT -> R.string.why_ok; Why.OWN -> R.string.why_own; Why.RANGE -> R.string.why_range; Why.ALLOWED -> R.string.why_allowed; Why.RANG -> R.string.why_rang; Why.WAITING -> R.string.why_waiting
    Why.REPEAT -> R.string.why_repeat; Why.EMERGENCY -> R.string.why_emergency; Why.OFF -> R.string.why_off; Why.WITHHELD -> R.string.why_withheld; Why.FOREIGN -> R.string.why_foreign; Why.PREMIUM -> R.string.why_premium
    Why.FAKE -> R.string.why_fake; Why.UNISSUED -> R.string.why_unissued; Why.UNKNOWN -> R.string.why_unknown
}

/** For anyone who keeps no history: clears the last five minutes once they're up, even if the app isn't opened and nobody else rings. */
object Later { fun tidy(c: Context) { c.getSystemService(AlarmManager::class.java)?.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + REPEAT_MS + 5_000, PendingIntent.getBroadcast(c, 9, Intent(c, NoticeReceiver::class.java).setAction("tidy"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) } }

/** The Block and Always allow buttons on a notification, the pause button on the widget, and [Later]. */
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val number = i.getStringExtra("number") ?: if (i.action == "toggle" || i.action == "tidy") "" else return; val id = i.getIntExtra("id", 0); val hold = goAsync()
        thread { try { if (Repo.ready(8_000)) { when (i.action) { "toggle" -> if (!Repo.state.lock) { Phone.refresh(c); Repo.update { it.copy(protect = !it.protect) } }; "tidy" -> Repo.tidy(); "block" -> { Repo.block(Entry(number)); Notices.done(c, id, R.string.n_blocked, number) }; "allow" -> { Repo.allow(Entry(number)); Notices.done(c, id, R.string.n_allowed, number) } }; Repo.settle() } } finally { hold.finish() } } }
}
