package app.necessity

import android.app.NotificationManager
import android.content.Context

/** Do Not Disturb for focus blocks. Uses priority mode, so alarms still ring. */
object Dnd {
    private const val PREF = "dnd"

    fun ok(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun set(ctx: Context, on: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) return
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        try {
            if (on) {
                if (!sp.getBoolean("on", false)) {
                    sp.edit().putInt("prev", nm.currentInterruptionFilter).putBoolean("on", true).apply()
                }
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else if (sp.getBoolean("on", false)) {
                var prev = sp.getInt("prev", NotificationManager.INTERRUPTION_FILTER_ALL)
                if (prev == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) prev = NotificationManager.INTERRUPTION_FILTER_ALL
                nm.setInterruptionFilter(prev)
                sp.edit().putBoolean("on", false).apply()
            }
        } catch (e: Exception) { }
    }
}
