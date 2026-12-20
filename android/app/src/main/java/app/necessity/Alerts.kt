package app.necessity

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

object Alerts {
    private const val PREF = "alerts"

    fun replaceAll(ctx: Context, json: String) {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val old = sp.getStringSet("ids", emptySet()) ?: emptySet()
        for (id in old) am.cancel(pending(ctx, id, null))
        val arr = JSONArray(json)
        val ids = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            if (id.isEmpty()) continue
            if (schedule(ctx, am, id, o)) ids.add(id)
        }
        sp.edit().putString("json", json).putStringSet("ids", ids).apply()
    }

    fun restore(ctx: Context) {
        val json = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("json", null) ?: return
        try { replaceAll(ctx, json) } catch (e: Exception) { }
    }

    private fun schedule(ctx: Context, am: AlarmManager, id: String, o: JSONObject): Boolean {
        val at = o.optLong("at", 0L)
        if (at <= System.currentTimeMillis()) return false
        val pi = pending(ctx, id, o)
        if (o.optString("kind") == "alarm") {
            try {
                val show = PendingIntent.getActivity(
                    ctx, 1, Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
                return true
            } catch (e: SecurityException) { }
        }
        exact(am, at, pi)
        return true
    }

    fun exact(am: AlarmManager, at: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun pending(ctx: Context, id: String, o: JSONObject?): PendingIntent {
        val i = Intent(ctx, AlertReceiver::class.java)
            .setAction("app.necessity.ALERT")
            .setData(Uri.parse("necessity://alert/" + Uri.encode(id)))
        if (o != null) {
            i.putExtra("title", o.optString("title"))
            i.putExtra("body", o.optString("body"))
            i.putExtra("kind", o.optString("kind"))
        }
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
