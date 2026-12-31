// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.call

import android.app.Activity
import android.app.PendingIntent
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.TypedValue
import android.text.TextPaint
import android.text.StaticLayout
import android.graphics.Typeface
import android.graphics.SweepGradient
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.PathParser
import uk.jj.blocker.MainActivity
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.Lang
import uk.jj.blocker.ui.count
import uk.jj.blocker.ui.home.Guarding
import uk.jj.blocker.ui.home.guarding
import kotlin.concurrent.thread

private fun page(c: Context, route: String) = Intent(c, MainActivity::class.java).setAction("open").putExtra("route", route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
private fun open(c: Context, route: String) = PendingIntent.getActivity(c, ("w$route").hashCode(), page(c, route), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** Whether blocking can be paused from outside the app. With the app lock on, the app has to be opened for that. */
private fun mayPause() = Phone.held && Repo.state.setUp && !Repo.state.lock

/** The home screen widget: whether calls are being stopped, how many this week, and two buttons. It never shows a number. */
class GuardWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val hold = goAsync(); thread { try { Repo.ready(8_000); Phone.refresh(c); ids.forEach { draw(c, m, it) } } finally { hold.finish() } } }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = onUpdate(c, m, intArrayOf(id))

    companion object {
        private fun me(c: Context) = ComponentName(c, GuardWidget::class.java)
        /** Redraws every copy, after checking what Android currently allows, because a call can start the app without that being known yet. Does nothing when there aren't any. */
        fun refresh(c: Context) { val m = c.getSystemService(AppWidgetManager::class.java) ?: return; runCatching { val all = m.getAppWidgetIds(me(c)); if (all.isNotEmpty()) { Phone.refresh(c); all.forEach { draw(c, m, it) } } } }
        fun canAdd(c: Context) = c.getSystemService(AppWidgetManager::class.java)?.isRequestPinAppWidgetSupported == true
        fun add(c: Context) { runCatching { c.getSystemService(AppWidgetManager::class.java)?.requestPinAppWidget(me(c), null, null) } }

        private fun draw(app: Context, m: AppWidgetManager, id: Int) { val c = Lang.wrap(app); Lang.settle(c)
            val v = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(SizeF(40f, 40f) to views(c, R.layout.widget_tiny), SizeF(140f, 40f) to views(c, R.layout.widget_small), SizeF(110f, 110f) to views(c, R.layout.widget_square), SizeF(200f, 48f) to views(c, R.layout.widget_row), SizeF(310f, 48f) to views(c, R.layout.widget_wide), SizeF(210f, 140f) to views(c, R.layout.widget_big), SizeF(310f, 140f) to views(c, R.layout.widget_big, false)))
            else { val o = m.getAppWidgetOptions(id); val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250); val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 40); views(c, shape(w, h), w < 310) }
            m.updateAppWidget(id, v) }

        /** The layout for a space of this many dp, upright. Newer phones choose for themselves from the same sizes. */
        fun shape(w: Int, h: Int) = when { w >= 210 && h >= 140 -> R.layout.widget_big; w >= 310 -> R.layout.widget_wide; w >= 200 -> R.layout.widget_row; w >= 110 && h >= 110 -> R.layout.widget_square; w >= 140 -> R.layout.widget_small; else -> R.layout.widget_tiny }

        fun views(c: Context, layout: Int, brief: Boolean = layout == R.layout.widget_small || layout == R.layout.widget_row || layout == R.layout.widget_big, now: Long = Repo.now()): RemoteViews { val s = Repo.state; val g = guarding(s); val on = g == Guarding.ON; val week = s.calls.count { it.act != null && now - it.at < 7 * 86_400_000L }; val square = layout == R.layout.widget_square || layout == R.layout.widget_tiny
            val title = c.getString(when (g) { Guarding.ON -> R.string.h_on; Guarding.OFF -> R.string.h_off; Guarding.NOT_SET -> R.string.h_not; Guarding.CANT -> R.string.no_calls }); val stopped = c.resources.getQuantityString(R.plurals.stopped_week, week, count(week.toLong()))
            val head = if (!brief) title else c.getString(when (g) { Guarding.ON -> R.string.w_on; Guarding.OFF -> R.string.tile_off; else -> R.string.w_none }); val line = if (on) stopped else c.getString(when (g) { Guarding.OFF -> R.string.w_off; Guarding.NOT_SET -> R.string.w_not; else -> R.string.no_calls_b })
            return RemoteViews(c.packageName, layout).apply {
                setImageViewBitmap(R.id.w_ring, ring(c, if (square) 104f else 68f, on, if (square && on) count(week.toLong()) else null)); setTextViewText(R.id.w_title, head); setTextColor(R.id.w_title, if (on) 0xFFEEF5FF.toInt() else 0xFFFFC877.toInt())
                setTextViewText(R.id.w_sub, line);
                room(layout, brief)?.let { (w, big, small) -> setTextViewTextSize(R.id.w_title, TypedValue.COMPLEX_UNIT_SP, fit(c, head, w, big, 1)); setTextViewTextSize(R.id.w_sub, TypedValue.COMPLEX_UNIT_SP, fit(c, line, w, small, 2)) }; setContentDescription(R.id.w_ring, if (on) stopped else title)
                setOnClickPendingIntent(android.R.id.background, open(c, "tab:HOME"))
                val big = layout == R.layout.widget_big; val wide = layout == R.layout.widget_wide
                val flip = if (mayPause()) PendingIntent.getBroadcast(c, 7, Intent(c, NoticeReceiver::class.java).setAction("toggle"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) else open(c, "tab:HOME")
                // With room for only one button, it's the one that matters now: turning blocking back on while it's paused.
                if (layout == R.layout.widget_row && g == Guarding.OFF) { setImageViewResource(R.id.w_add, R.drawable.ic_play); setOnClickPendingIntent(R.id.w_add, flip); setContentDescription(R.id.w_add, c.getString(R.string.w_play)) }
                else if (big || wide || layout == R.layout.widget_row) { if (!big) setImageViewResource(R.id.w_add, R.drawable.ic_plus); setOnClickPendingIntent(R.id.w_add, open(c, "add:")); setContentDescription(R.id.w_add, c.getString(R.string.add_title)) }
                if (big || wide) { setViewVisibility(R.id.w_pause, if (g == Guarding.ON || g == Guarding.OFF) View.VISIBLE else View.GONE); setContentDescription(R.id.w_pause, c.getString(if (on) R.string.w_pause else R.string.w_play)); val icon = if (on) R.drawable.ic_pause else R.drawable.ic_play
                    if (wide) setImageViewResource(R.id.w_pause, icon) else { val half = (if (brief) 210f else 310f) / 2 - 16 - 51; val words = c.getString(if (on) R.string.w_pause_short else R.string.w_play_short); val size = minOf(fit(c, words, half, 14f, 1), fit(c, c.getString(R.string.block), half, 14f, 1)); setTextViewText(R.id.w_pause, words); setTextViewTextSize(R.id.w_pause, TypedValue.COMPLEX_UNIT_SP, size); setTextViewTextSize(R.id.w_add, TypedValue.COMPLEX_UNIT_SP, size); setTextViewCompoundDrawablesRelative(R.id.w_pause, icon, 0, 0, 0) }
                    setOnClickPendingIntent(R.id.w_pause, flip) }
            } }

        /** For each layout at its narrowest: how wide its words can be, and how large they are when there's room. */
        private fun room(layout: Int, brief: Boolean) = when (layout) { R.layout.widget_small -> Triple(140f - 60, 13f, 11f); R.layout.widget_square -> Triple(110f - 16, 13f, 11f); R.layout.widget_row -> Triple(200f - 128, 15f, 12f); R.layout.widget_wide -> Triple(310f - 196, 15f, 12f); R.layout.widget_big -> Triple((if (brief) 210f else 310f) - 102, 17f, 13f); else -> null }
        /** The text size at which [text] fits in [lines] lines of [dp] without breaking a word. A widget can't work that out for itself. */
        private fun fit(c: Context, text: String, dp: Float, sp: Float, lines: Int): Float { val m = c.resources.displayMetrics; val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }; val w = (dp * m.density * 0.96f).toInt(); var size = sp
            while (size > sp * 0.62f) { paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, m); val l = StaticLayout.Builder.obtain(text, 0, text.length, paint, w).build()
                if (l.lineCount <= lines && (0 until l.lineCount - 1).none { i -> val e = l.getLineEnd(i); text[e - 1].isLetter() && text[e].isLetter() && text[e].code < 0x2E80 }) return size; size -= 0.5f }
            return size }

        /** The app's ring as a picture, because a widget can only show pictures and plain text. Holds the handset, or a number. */
        fun ring(c: Context, dp: Float, on: Boolean, text: String?): Bitmap { val px = (dp * c.resources.displayMetrics.density).toInt().coerceIn(48, 420); val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val k = Canvas(b); val m = px / 2f; val r = px * 0.38f; val w = px * 0.062f; val ice = 0xFF9BE4FF.toInt(); val deep = 0xFF4DB4F7.toInt(); val peri = 0xFFA79BFF.toInt(); val warn = 0xFFFFC877.toInt()
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w }
            if (on) { p.shader = SweepGradient(m, m, intArrayOf(ice, deep, peri, deep, ice), null); for (i in 1..5) { p.strokeWidth = w * (1 + i * 0.55f); p.alpha = 13; k.drawCircle(m, m, r, p) }; p.strokeWidth = w; p.alpha = 255; k.save(); k.rotate(-90f, m, m); k.drawCircle(m, m, r, p); k.restore() }
            else { val d = (2 * Math.PI * r / 36).toFloat(); p.color = warn; p.strokeWidth = w * 0.7f; p.pathEffect = DashPathEffect(floatArrayOf(d * 0.55f, d * 0.45f), 0f); k.drawCircle(m, m, r, p) }
            val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) 0xFFEEF5FF.toInt() else warn }
            if (text != null) { f.typeface = ResourcesCompat.getFont(c, R.font.manrope_extrabold); f.textAlign = Paint.Align.CENTER; f.textSize = r * 0.95f; while (f.measureText(text) > r * 1.5f) f.textSize *= 0.92f; k.drawText(text, m, m - (f.ascent() + f.descent()) / 2, f) }
            else { if (on) f.shader = LinearGradient(m - r, m - r, m + r, m + r, 0xFFEEF5FF.toInt(), ice, Shader.TileMode.CLAMP); val s = r * 1.1f / 24f; f.shader?.setLocalMatrix(android.graphics.Matrix().apply { setScale(1 / s, 1 / s); preTranslate(-(m - 12 * s), -(m - 12 * s)) }); k.translate(m - 12 * s, m - 12 * s); k.scale(s, s); k.drawPath(PathParser.createPathFromPathData(HANDSET), f) }
            return b }
        private const val HANDSET = "M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z"
    }
}

/** The quick settings tile: pauses blocking and starts it again. A locked phone has to be unlocked first. */
class GuardTile : TileService() {
    override fun onStartListening() = then { show() }
    override fun onClick() = then { if (!mayPause()) launch() else { val flip = { Repo.update { it.copy(protect = !it.protect) }; show() }; if (isLocked) unlockAndRun { flip() } else flip() } }

    private fun then(f: () -> Unit) { thread { Repo.ready(8_000); Phone.refresh(this); mainExecutor.execute { runCatching(f) } } }
    private fun show() { val t = qsTile ?: return; val c = Lang.wrap(this); val g = guarding(Repo.state)
        t.state = when (g) { Guarding.ON -> Tile.STATE_ACTIVE; Guarding.CANT -> Tile.STATE_UNAVAILABLE; else -> Tile.STATE_INACTIVE }; t.label = c.getString(R.string.tile); t.subtitle = c.getString(when (g) { Guarding.ON -> R.string.set_protect_on; Guarding.OFF -> R.string.tile_off; else -> R.string.tile_not }); t.updateTile() }
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launch() { val i = page(this, "tab:HOME"); if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 8, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) else @Suppress("DEPRECATION") startActivityAndCollapse(i) }

    companion object {
        /** Android 13 and newer can offer to add the tile. On older phones the user drags it in themselves. */
        val canAdd get() = Build.VERSION.SDK_INT >= 33
        fun add(a: Activity) { if (Build.VERSION.SDK_INT >= 33) runCatching { a.getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(a, GuardTile::class.java), a.getString(R.string.tile), Icon.createWithResource(a, R.drawable.ic_notify), a.mainExecutor) {} } }
    }
}
