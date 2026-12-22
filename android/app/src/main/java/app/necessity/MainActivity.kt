package app.necessity

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.ValueCallback
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
    lateinit var web: WebView
    private var bridge: Bridge? = null
    lateinit var loc: Loc
    private var fileCb: ValueCallback<Array<Uri>>? = null

    companion object {
        @Volatile var visible = false
        const val HOST = "appassets.androidplatform.net"
        const val START = "https://$HOST/assets/web/index.html"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notif.ensure(this)
        loc = Loc(this)
        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        setContentView(web)

        val loader = WebViewAssetLoader.Builder()
            .setDomain(HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.setGeolocationEnabled(true)
        s.mediaPlaybackRequiresUserGesture = false
        s.allowFileAccess = false
        s.allowContentAccess = false

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return loader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.host == HOST) return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, u))
                } catch (e: Exception) {
                }
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                callback.invoke(origin, true, false)
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { request.grant(request.resources) }
            }

            override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                return try {
                    val i = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    @Suppress("DEPRECATION")
                    startActivityForResult(i, 7)
                    true
                } catch (e: Exception) {
                    fileCb = null
                    false
                }
            }
        }
        val b = Bridge(this)
        bridge = b
        web.addJavascriptInterface(b, "NecessityNative")

        var url = START
        if (intent?.getBooleanExtra("lock", false) == true) url += "#lock"
        pendingGo = intent?.getStringExtra("go")
        web.loadUrl(url)
        askPermissions()
    }

    private fun askPermissions() {
        val want = ArrayList<String>()
        want.add(Manifest.permission.ACCESS_FINE_LOCATION)
        want.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = want.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) bridge?.listenNow()
            else bridge?.micDenied()
        }
        if (requestCode == 1) { loc.resume(); js("window.__necResume&&window.__necResume()") }
    }

    private var pendingGo: String? = null

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7) {
            val u = if (resultCode == RESULT_OK) data?.data else null
            fileCb?.onReceiveValue(if (u != null) arrayOf(u) else null)
            fileCb = null
        }
    }

    fun js(code: String) {
        runOnUiThread { try { web.evaluateJavascript(code, null) } catch (e: Exception) { } }
    }

    override fun onResume() {
        super.onResume()
        visible = true
        loc.resume()
        js("window.__necResume&&window.__necResume()")
        pendingGo?.let { g -> pendingGo = null; web.postDelayed({ js("window.__necGo&&window.__necGo(" + org.json.JSONObject.quote(g) + ")") }, 700) }
    }

    override fun onPause() {
        super.onPause()
        visible = false
        loc.pause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("lock", false)) js("window.__necLock&&window.__necLock()")
        intent.getStringExtra("go")?.let { g -> js("window.__necGo&&window.__necGo(" + org.json.JSONObject.quote(g) + ")") }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("(window.__necBack&&window.__necBack())?'1':'0'") { r ->
            if (r == null || !r.contains("1")) {
                if (!ScreenTime.isLocked(this)) moveTaskToBack(true)
            }
        }
    }

    override fun onDestroy() {
        loc.stop()
        bridge?.destroy()
        super.onDestroy()
    }
}
