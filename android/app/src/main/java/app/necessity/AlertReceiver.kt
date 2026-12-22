package app.necessity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val kind = intent.getStringExtra("kind") ?: ""
        when (kind) {
            "st-warn" -> {
                if (ScreenTime.isOn(ctx)) Notif.post(ctx, 9001, "5 minutes of screen time left", "Finish a task in Necessity to keep your phone unlocked.", "alerts", full = false, lock = false)
            }
            "st-lock" -> {
                if (ScreenTime.isLocked(ctx)) {
                    Notif.post(ctx, 9002, "Your phone is locked", "Open Necessity and finish a task to unlock it.", "alerts", full = true, lock = true)
                    LockService.instance?.lockNow()
                }
            }
            else -> {
                if (kind == "pomo") Dnd.set(ctx, false)
                if (MainActivity.visible) return
                val title = intent.getStringExtra("title") ?: "Necessity"
                val body = intent.getStringExtra("body") ?: ""
                val id = (intent.data?.toString() ?: title).hashCode()
                val alarm = kind == "alarm"
                Notif.post(ctx, id, title, body, if (alarm) "alarms" else "alerts", full = alarm, lock = false)
            }
        }
    }
}
