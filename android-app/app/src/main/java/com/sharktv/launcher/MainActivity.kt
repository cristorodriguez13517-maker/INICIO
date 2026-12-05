package com.sharktv.launcher

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private val startUrl = "https://cristorodriguez13517-maker.github.io/INICIO/"

    private fun isTelevision(): Boolean {
        val mode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        return mode == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    private fun setDeviceOrientation() {
        val tablet = resources.configuration.smallestScreenWidthDp >= 600
        requestedOrientation = if (isTelevision() || tablet)
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        else
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setDeviceOrientation()
        webView = WebView(this)
        setContentView(webView)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.settings.javaScriptCanOpenWindowsAutomatically = true
        webView.settings.setSupportMultipleWindows(true)
        webView.addJavascriptInterface(SharkBridge(), "SharkAndroid")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                handleUrl(request.url.toString())
            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = handleUrl(url)
        }
        if (savedInstanceState == null) webView.loadUrl(startUrl) else webView.restoreState(savedInstanceState)
    }

    private fun isYouTube(uri: Uri): Boolean {
        val host = (uri.host ?: "").lowercase()
        return host == "youtu.be" || host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com")
    }

    private fun handleUrl(raw: String): Boolean {
        if (raw.startsWith("about:") || raw.startsWith("javascript:")) return false
        if (raw.startsWith("intent://")) {
            try {
                val parsed = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
                val data = parsed.data
                if (data != null && isYouTube(data)) launchYouTube(data)
                else {
                    parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(parsed)
                }
            } catch (_: Exception) {
                Toast.makeText(this, "No se pudo abrir el enlace externo", Toast.LENGTH_SHORT).show()
            }
            return true
        }
        val uri = Uri.parse(raw)
        if (isYouTube(uri)) {
            launchYouTube(uri)
            return true
        }
        if (uri.scheme == "http" || uri.scheme == "https") return false
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No hay una aplicación compatible", Toast.LENGTH_SHORT).show()
        }
        return true
    }

    private fun launchYouTube(uri: Uri) {
        val candidates = if (isTelevision())
            listOf("com.liskovsoft.smarttubetv", "com.liskovsoft.smarttubetv.beta", "com.liskovsoft.smarttubetv2")
        else listOf("com.google.android.youtube")
        for (pkg in candidates) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg))
                return
            } catch (_: ActivityNotFoundException) { }
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No se encuentra una aplicación para YouTube", Toast.LENGTH_LONG).show()
        }
    }

    inner class SharkBridge {
        @JavascriptInterface
        fun openYoutube(url: String) {
            runOnUiThread { launchYouTube(Uri.parse(url)) }
        }

        @JavascriptInterface
        fun play(url: String) {
            runOnUiThread {
                val uri = Uri.parse(url)
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("org.videolan.vlc"))
                } catch (_: ActivityNotFoundException) {
                    try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    catch (_: Exception) { Toast.makeText(this@MainActivity, "No se pudo abrir VLC", Toast.LENGTH_SHORT).show() }
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Enlace no válido", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
