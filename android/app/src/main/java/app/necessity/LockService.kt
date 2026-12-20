package app.necessity

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager

class LockService : AccessibilityService() {
    companion object {
        @Volatile var instance: LockService? = null

        fun isEnabled(ctx: Context): Boolean {
            val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return s.split(':').any { it.startsWith(ctx.packageName + "/") }
        }

        private val ALWAYS = listOf(
            "com.android.systemui", "android", "com.android.phone", "com.android.server.telecom",
            "com.google.android.dialer", "com.samsung.android.dialer", "com.samsung.android.incallui", "com.android.dialer",
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.android.messaging",
            "com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.android.camera", "com.android.camera2",
            "com.google.android.permissioncontroller", "com.android.permissioncontroller",
            "com.android.emergency", "com.google.android.apps.safetyhub", "com.samsung.android.emergency"
        )
    }

    private var allowed: Set<String>? = null
    private var lastPkg = ""
    private var lastLaunch = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        lastPkg = pkg
        if (!ScreenTime.isLocked(this)) return
        if (isAllowed(pkg)) return
        showLock()
    }

    fun lockNow() {
        if (ScreenTime.isLocked(this) && !isAllowed(lastPkg)) showLock()
    }

    private fun showLock() {
        val now = System.currentTimeMillis()
        if (now - lastLaunch < 600) return
        lastLaunch = now
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra("lock", true)
        try { startActivity(i) } catch (e: Exception) { }
    }

    private fun isAllowed(pkg: String): Boolean {
        val a = allowed ?: buildAllowed().also { allowed = it }
        return pkg in a
    }

    private fun buildAllowed(): Set<String> {
        val s = HashSet<String>()
        s.add(packageName)
        s.addAll(ALWAYS)
        val pm = packageManager
        fun add(i: Intent) {
            try { pm.queryIntentActivities(i, 0).forEach { s.add(it.activityInfo.packageName) } } catch (e: Exception) { }
        }
        add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        add(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        add(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        add(Intent(Intent.ACTION_DIAL))
        add(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))
        try { Telephony.Sms.getDefaultSmsPackage(this)?.let { s.add(it) } } catch (e: Exception) { }
        try { getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { s.add(it) } } catch (e: Exception) { }
        try { getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.forEach { s.add(it.packageName) } } catch (e: Exception) { }
        s.remove("com.android.settings")
        s.remove("com.samsung.android.settings")
        return s
    }
}
