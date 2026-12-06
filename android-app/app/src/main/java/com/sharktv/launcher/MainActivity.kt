package com.sharktv.launcher

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.graphics.Color
import android.view.View
import android.view.WindowManager
import android.os.Bundle
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private val startUrl = "https://cristorodriguez13517-maker.github.io/INICIO/"
    private val youtubeRepos = setOf("SERIES", "PELICULAS", "KIDS")
    private val vlcRepos = setOf("ALLDEBRID-SERIES", "ALLDEBRID-PELICULAS", "ALLDEBRID-KIDS")

    private fun currentRepo(): String {
        val path = Uri.parse(if (::webView.isInitialized) webView.url ?: startUrl else startUrl).pathSegments
        return path.firstOrNull().orEmpty().uppercase()
    }

    private fun isYoutubeRepo() = currentRepo() in youtubeRepos
    private fun isVlcRepo() = currentRepo() in vlcRepos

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
        // Oculta la barra superior y deja la navegación inferior en negro.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        window.navigationBarColor = Color.BLACK
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attributes = window.attributes
            attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attributes
        }
        applySystemUiVisibility()
        setDeviceOrientation()
        window.decorView.setBackgroundColor(Color.BLACK)
        webView = WebView(this)
        webView.setBackgroundColor(Color.BLACK)
        setContentView(webView)
        webView.settings.javaScriptEnabled = true
        // Aprovecha la caché HTTP de WebView para acelerar la navegación en Fire TV y Android TV.
        // GitHub Pages sirve los recursos con sus propias cabeceras de caché.
        webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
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


    @Suppress("DEPRECATION")
    private fun applySystemUiVisibility() {
        window.decorView.systemUiVisibility = if (isTelevision()) {
            // Android TV / Fire TV: pantalla completa inmersiva.
            (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        } else {
            // Móviles y tablets: contenido bajo la barra de estado, que permanece oculta.
            (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemUiVisibility()
    }

    private fun isYouTube(uri: Uri): Boolean {
        val host = (uri.host ?: "").lowercase()
        return host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
    }

    private fun handleUrl(raw: String): Boolean {
        if (raw.startsWith("about:") || raw.startsWith("javascript:")) return false
        if (raw.startsWith("intent://")) {
            try {
                val parsed = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
                val data = parsed.data
                if (data != null && isYouTube(data) && (isYoutubeRepo() || currentRepo() == "INICIO")) launchYouTube(data)
                else if (data != null && isYouTube(data)) return true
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
            if (isYoutubeRepo()) launchYouTube(uri)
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
            listOf(
                "com.google.android.youtube.tv",
                "com.google.android.youtube",
                "com.liskovsoft.smarttubetv",
                "com.liskovsoft.smarttubetv.beta",
                "com.liskovsoft.smarttubetv2"
            )
        else listOf("com.google.android.youtube")
        for (pkg in candidates) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg))
                return
            } catch (_: ActivityNotFoundException) { }
        }
        Toast.makeText(this, "No se encuentra instalada la aplicación de YouTube", Toast.LENGTH_LONG).show()
    }

    private fun launchVlc(rawUrl: String) {
        val uri = Uri.parse(rawUrl)
        if (uri.scheme != "http" && uri.scheme != "https") {
            Toast.makeText(this, "Enlace de vídeo no válido", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/*").setPackage("org.videolan.vlc"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Instala VLC para reproducir este contenido", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir VLC", Toast.LENGTH_SHORT).show()
        }
    }

    inner class SharkBridge {
        @JavascriptInterface
        fun openYoutube(url: String) {
            runOnUiThread {
                val uri = Uri.parse(url)
                val host = uri.host.orEmpty().lowercase()
                val isYoutubeUrl = host == "youtube.com" ||
                    host.endsWith(".youtube.com") ||
                    host == "youtu.be" ||
                    host == "www.youtu.be"
                val isAllowedPage = isYoutubeRepo() || currentRepo() == "INICIO"
                if (isAllowedPage && uri.scheme == "https" && isYoutubeUrl) {
                    launchYouTube(uri)
                }
            }
        }

        @JavascriptInterface
        fun play(url: String) {
            runOnUiThread {
                if (isVlcRepo()) launchVlc(url)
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