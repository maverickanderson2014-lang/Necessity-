package app.necessity

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Weather alerts that work while Necessity is closed: storms, heavy snow, freezing nights, very hot days. */
object Wx {
    private const val PREF = "wx"

    fun set(ctx: Context, lat: Double, lon: Double, on: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString("lat", lat.toString()).putString("lon", lon.toString()).putBoolean("on", on).apply()
        schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 77, Intent(ctx, WxReceiver::class.java).setAction("app.necessity.WX"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!sp.getBoolean("on", false) || sp.getString("lat", null) == null) return
        val every = 3L * AlarmManager.INTERVAL_HOUR
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 20L * 60000L, every, pi)
    }

    fun checkAsync(ctx: Context, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        Thread {
            try { check(app) } catch (e: Exception) { }
            done?.invoke()
        }.start()
    }

    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    private fun check(ctx: Context) {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!sp.getBoolean("on", false)) return
        val lat = sp.getString("lat", null) ?: return
        val lon = sp.getString("lon", null) ?: return
        val j = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&hourly=weather_code&daily=temperature_2m_max,temperature_2m_min&temperature_unit=fahrenheit&forecast_days=2&timezone=auto"))
        val off = j.optLong("utc_offset_seconds", 0L)
        val hourly = j.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val codes = hourly.getJSONArray("weather_code")
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        val nowLocal = System.currentTimeMillis() + off * 1000L
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(nowLocal))
        val hourNow = ((nowLocal / 3600000L) % 24L).toInt()
        val found = ArrayList<Triple<String, String, String>>()
        var storm = -1L
        var snow = -1L
        var snowCode = 0
        for (i in 0 until times.length()) {
            val t = try { fmt.parse(times.getString(i))?.time ?: continue } catch (e: Exception) { continue }
            if (t < nowLocal - 3600000L || t > nowLocal + 12L * 3600000L) continue
            val c = codes.optInt(i, 0)
            if (c >= 95 && storm < 0) storm = t
            if ((c == 73 || c == 75 || c == 86 || c == 66 || c == 67) && snow < 0) { snow = t; snowCode = c }
        }
        if (storm > 0) found.add(Triple("storm", "Storms likely around " + hourLabel(storm), "Plan to stay inside if you can."))
        if (snow > 0) found.add(Triple("snow", (if (snowCode == 66 || snowCode == 67) "Freezing rain" else "Heavy snow") + " around " + hourLabel(snow), "Roads may be slick."))
        val daily = j.getJSONObject("daily")
        val mins = daily.getJSONArray("temperature_2m_min")
        val maxs = daily.getJSONArray("temperature_2m_max")
        val lo = mins.optDouble(if (hourNow < 20) 0 else 1, 99.0)
        val hi = maxs.optDouble(0, 0.0)
        val c = sp.getBoolean("celsius", false)
        if (lo <= 32.0) found.add(Triple("freeze", "Freezing tonight, low of " + temp(lo, c), "Cover plants and bring pets inside."))
        if (hi >= 95.0 && hourNow < 15) found.add(Triple("hot", "Very hot today, up to " + temp(hi, c), "Drink water and stay in the shade."))
        val sent = HashSet(sp.getStringSet("sent", emptySet()) ?: emptySet())
        for ((k, title, body) in found) {
            val key = today + k
            if (sent.contains(key)) continue
            sent.add(key)
            Notif.post(ctx, ("wx" + key).hashCode(), title, body, "alerts", full = false, lock = false)
        }
        val keep = sent.filter { it.length >= 10 && it.substring(0, 10) >= yesterday(nowLocal) }.toSet()
        sp.edit().putStringSet("sent", keep).apply()
    }

    private fun yesterday(nowLocal: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(nowLocal - 86400000L))

    private fun temp(f: Double, c: Boolean): String = if (c) Math.round((f - 32) * 5 / 9).toString() + "°" else Math.round(f).toString() + "°"

    private fun hourLabel(localMs: Long): String {
        val h = ((localMs / 3600000L) % 24L).toInt()
        val h12 = if (h % 12 == 0) 12 else h % 12
        return h12.toString() + if (h < 12) " AM" else " PM"
    }

    fun setCelsius(ctx: Context, c: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("celsius", c).apply()
    }
}

class WxReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pr = goAsync()
        Wx.checkAsync(ctx) { try { pr.finish() } catch (e: Exception) { } }
    }
}
