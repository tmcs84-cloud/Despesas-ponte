package pt.tiago.portefolio

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.setBackgroundColor(0xFF0E1A24.toInt())
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.scheme == "https" || url.scheme == "http") {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                    return true
                }
                return false
            }
        }
        web.addJavascriptInterface(Ponte(), "Android")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    /** Pedidos à internet feitos pelo Android (sem as limitações do navegador). */
    inner class Ponte {
        @JavascriptInterface
        fun get(id: Int, url: String) {
            if (!url.startsWith("https://query1.finance.yahoo.com/") && !url.startsWith("https://query2.finance.yahoo.com/")) {
                responder(id, false, "endereço não permitido")
                return
            }
            thread {
                try {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 10000
                    c.readTimeout = 10000
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36")
                    c.setRequestProperty("Accept", "application/json")
                    val code = c.responseCode
                    val corpo = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    responder(id, code in 200..299, corpo)
                } catch (e: Exception) {
                    responder(id, false, e.message ?: "erro")
                }
            }
        }

        private fun responder(id: Int, ok: Boolean, corpo: String) {
            val js = "window.__net($id,$ok,${JSONObject.quote(corpo)})"
            web.post { web.evaluateJavascript(js, null) }
        }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
