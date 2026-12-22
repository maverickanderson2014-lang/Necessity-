package app.necessity

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

object Notif {
    fun ensure(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel("alerts") == null) {
            val c = NotificationChannel("alerts", "Reminders and alerts", NotificationManager.IMPORTANCE_HIGH)
            c.enableVibration(true)
            nm.createNotificationChannel(c)
        }
        if (nm.getNotificationChannel("glance") == null) {
            val c = NotificationChannel("glance", "Lock screen card", NotificationManager.IMPORTANCE_DEFAULT)
            c.setSound(null, null)
            c.enableVibration(false)
            c.setShowBadge(false)
            c.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(c)
        }
        if (nm.getNotificationChannel("alarms") == null) {
            val c = NotificationChannel("alarms", "Alarms and timers", NotificationManager.IMPORTANCE_HIGH)
            c.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            c.enableVibration(true)
            c.vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
            nm.createNotificationChannel(c)
        }
    }

    fun post(ctx: Context, id: Int, title: String, body: String, channel: String, full: Boolean, lock: Boolean) {
        ensure(ctx)
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("lock", lock)
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setCategory(if (channel == "alarms") Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
        if (full) b.setFullScreenIntent(pi, true)
        val n = b.build()
        if (channel == "alarms") n.flags = n.flags or Notification.FLAG_INSISTENT
        ctx.getSystemService(NotificationManager::class.java)?.notify(id, n)
    }

    fun glance(ctx: Context, on: Boolean, title: String, body: String) {
        ensure(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (!on) { nm.cancel(4242); return }
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, 4242, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, "glance")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .build()
        nm.notify(4242, n)
    }
}
