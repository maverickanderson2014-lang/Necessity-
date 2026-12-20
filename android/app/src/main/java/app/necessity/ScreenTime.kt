package app.necessity

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object ScreenTime {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("st", Context.MODE_PRIVATE)
    fun isOn(ctx: Context) = sp(ctx).getBoolean("on", false)
    fun until(ctx: Context) = sp(ctx).getLong("until", 0L)
    fun isLocked(ctx: Context) = isOn(ctx) && System.currentTimeMillis() >= until(ctx)

    fun set(ctx: Context, on: Boolean, until: Long) {
        sp(ctx).edit().putBoolean("on", on).putLong("until", until).apply()
        schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val warn = pending(ctx, "st-warn")
        val lock = pending(ctx, "st-lock")
        am.cancel(warn)
        am.cancel(lock)
        if (!isOn(ctx)) return
        val u = until(ctx)
        val now = System.currentTimeMillis()
        if (u - 5 * 60_000 > now) Alerts.exact(am, u - 5 * 60_000, warn)
        if (u > now) Alerts.exact(am, u, lock)
    }

    private fun pending(ctx: Context, kind: String): PendingIntent {
        val i = Intent(ctx, AlertReceiver::class.java).setAction("app.necessity.$kind").putExtra("kind", kind)
        return PendingIntent.getBroadcast(ctx, kind.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
