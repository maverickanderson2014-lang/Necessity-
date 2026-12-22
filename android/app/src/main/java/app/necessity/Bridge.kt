package app.necessity

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.View
import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.io.File

class Bridge(private val act: MainActivity) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var sr: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(act) { status -> ttsReady = status == TextToSpeech.SUCCESS }
    }

    @JavascriptInterface
    fun setAlerts(json: String) {
        try { Alerts.replaceAll(act, json) } catch (e: Exception) { }
    }

    @JavascriptInterface
    fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nec")
    }

    @JavascriptInterface
    fun listen() {
        act.runOnUiThread {
            if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                act.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
            } else {
                listenNow()
            }
        }
    }

    fun listenNow() {
        act.runOnUiThread {
            if (!SpeechRecognizer.isRecognitionAvailable(act)) {
                act.js("window.__necSpeech&&window.__necSpeech(null,true,'none')")
                return@runOnUiThread
            }
            sr?.destroy()
            val r = SpeechRecognizer.createSpeechRecognizer(act)
            sr = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    act.js("window.__necSpeech&&window.__necSpeech(null,true,'err')")
                }
                override fun onResults(results: Bundle?) {
                    val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                    act.js("window.__necSpeech&&window.__necSpeech(" + JSONObject.quote(t) + ",true)")
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                    act.js("window.__necSpeech&&window.__necSpeech(" + JSONObject.quote(t) + ",false)")
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            r.startListening(i)
        }
    }

    fun micDenied() {
        act.js("window.__necSpeech&&window.__necSpeech(null,true,'perm')")
    }

    @JavascriptInterface
    fun saveImage(dataUrl: String): Boolean {
        return try {
            val bytes = Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT)
            val name = "necessity-" + System.currentTimeMillis() + ".png"
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues()
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, name)
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Necessity")
                val uri = act.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return false
                act.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Necessity")
                dir.mkdirs()
                val f = File(dir, name)
                f.writeBytes(bytes)
                MediaScannerConnection.scanFile(act, arrayOf(f.absolutePath), null, null)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun setBars(white: Boolean) {
        act.runOnUiThread {
            val c = if (white) Color.parseColor("#f2f2ef") else Color.BLACK
            act.window.statusBarColor = c
            act.window.navigationBarColor = c
            act.web.setBackgroundColor(c)
            @Suppress("DEPRECATION")
            act.window.decorView.systemUiVisibility =
                if (white) (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) else 0
        }
    }

    @JavascriptInterface
    fun stSet(on: Boolean, until: Double) {
        ScreenTime.set(act, on, until.toLong())
    }

    @JavascriptInterface
    fun stA11y(): Boolean = LockService.isEnabled(act)

    @JavascriptInterface
    fun openA11y() {
        try {
            act.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { }
    }

    @JavascriptInterface
    fun openApp(which: String): Boolean {
        val tries = ArrayList<Intent>()
        when (which) {
            "sms" -> {
                val pkg = try { Telephony.Sms.getDefaultSmsPackage(act) } catch (e: Exception) { null }
                if (pkg != null) act.packageManager.getLaunchIntentForPackage(pkg)?.let { tries.add(it) }
                tries.add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
            }
            "camera" -> tries.add(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            "dial" -> tries.add(Intent(Intent.ACTION_DIAL))
        }
        for (i in tries) {
            try {
                act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (e: Exception) { }
        }
        return false
    }

    @JavascriptInterface
    fun startLoc() { act.runOnUiThread { act.loc.start() } }

    @JavascriptInterface
    fun stopLoc() { act.runOnUiThread { act.loc.stop() } }

    @JavascriptInterface
    fun share(text: String) {
        act.runOnUiThread {
            try {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                act.startActivity(Intent.createChooser(i, "Share"))
            } catch (e: Exception) { }
        }
    }

    @JavascriptInterface
    fun dndOk(): Boolean = Dnd.ok(act)

    @JavascriptInterface
    fun openDnd() {
        try {
            act.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { }
    }

    @JavascriptInterface
    fun dnd(on: Boolean) { Dnd.set(act, on) }

    @JavascriptInterface
    fun wxSet(lat: Double, lon: Double, on: Boolean) { Wx.set(act, lat, lon, on) }

    @JavascriptInterface
    fun wxCheck() { Wx.checkAsync(act) }

    @JavascriptInterface
    fun wxUnit(celsius: Boolean) { Wx.setCelsius(act, celsius) }

    @JavascriptInterface
    fun setWidget(json: String) { try { Widgets.save(act, json) } catch (e: Exception) { } }

    @JavascriptInterface
    fun glance(on: Boolean, title: String, body: String) { Notif.glance(act, on, title, body) }

    @JavascriptInterface
    fun saveFile(name: String, text: String): Boolean {
        return try {
            val bytes = text.toByteArray(Charsets.UTF_8)
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues()
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                val uri = act.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return false
                act.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                File(dir, name).writeBytes(bytes)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun destroy() {
        try { tts?.shutdown() } catch (e: Exception) { }
        try { sr?.destroy() } catch (e: Exception) { }
    }
}
