package app.necessity

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject

/** Home-screen widgets. The app pushes the text with Bridge.setWidget. */
object Widgets {
    private const val PREF = "widget"

    fun save(ctx: Context, json: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("json", json).apply()
        updateAll(ctx)
    }

    private fun data(ctx: Context): JSONObject {
        val s = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("json", null)
        return try { JSONObject(s ?: "{}") } catch (e: Exception) { JSONObject() }
    }

    private fun open(ctx: Context, go: String, code: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("go", go)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun updateAll(ctx: Context) {
        val am = AppWidgetManager.getInstance(ctx) ?: return
        val d = data(ctx)
        val trip = d.optJSONObject("trip") ?: JSONObject()
        val today = d.optJSONObject("today") ?: JSONObject()
        val tripIds = am.getAppWidgetIds(ComponentName(ctx, TripWidget::class.java))
        if (tripIds.isNotEmpty()) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_trip)
            v.setTextViewText(R.id.w_title, trip.optString("t", "No trips planned"))
            v.setTextViewText(R.id.w_sub, trip.optString("s", "Open Necessity to plan a trip"))
            v.setOnClickPendingIntent(R.id.w_root, open(ctx, "map", 501))
            am.updateAppWidget(tripIds, v)
        }
        val todayIds = am.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
        if (todayIds.isNotEmpty()) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_today)
            v.setTextViewText(R.id.w_task, today.optString("task", "Nothing coming up"))
            v.setTextViewText(R.id.w_wx, today.optString("wx", "Open Necessity to load the weather"))
            v.setTextViewText(R.id.w_todo, today.optString("todo", ""))
            v.setOnClickPendingIntent(R.id.w_root, open(ctx, "home", 502))
            am.updateAppWidget(todayIds, v)
        }
    }
}

class TripWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) { Widgets.updateAll(ctx) }
}

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) { Widgets.updateAll(ctx) }
}
