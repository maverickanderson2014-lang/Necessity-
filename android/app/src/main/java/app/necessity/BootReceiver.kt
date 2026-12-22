package app.necessity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Alerts.restore(ctx)
        ScreenTime.schedule(ctx)
        Wx.schedule(ctx)
        Widgets.updateAll(ctx)
    }
}
