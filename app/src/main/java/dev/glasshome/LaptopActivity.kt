package dev.glasshome

import android.annotation.SuppressLint
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.net.InetAddress
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import org.json.JSONObject

/**
 * Screen sharing from any laptop with a browser. The laptop opens a page served from here;
 * the picture then travels straight to this screen over Wi-Fi, encrypted (WebRTC).
 */
class LaptopActivity : GlassActivity() {
    private lateinit var web: WebView
    private lateinit var info: FrameLayout
    private var secure: LocalServer? = null
    private var plain: LocalServer? = null
    private val answers = ArrayBlockingQueue<String>(1)
    @Volatile private var ready = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this).apply {
            alpha = 0f; isFocusable = false
            setBackgroundColor(0xFF000000.toInt())
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            // Only ever shows our own page, so the bridge is not reachable from the web.
            addJavascriptInterface(Bridge(), "projector")
            webViewClient = object : WebViewClient() { override fun onPageFinished(v: WebView, u: String) { ready = true } }
            loadDataWithBaseURL("https://projector.invalid/", asset("receive.html"), "text/html", "utf-8", null)
        }
        stage.addView(web, FrameLayout.LayoutParams(FILL, FILL))
        info = FrameLayout(this)
        stage.addView(info, FrameLayout.LayoutParams(FILL, FILL))
    }

    private fun asset(name: String) = assets.open(name).bufferedReader().readText()

    override fun onStart() {
        super.onStart()
        visible = true
        network.start()
    }

    private val network = NetworkWatch(this) {
        val now = NetworkWatch.address(this)
        if (now == null || now != address) { address = now; closeServers(); if (now == null) problem("Connect the projector to Wi-Fi in Settings first.") else serve(now) }
    }
    private var address: InetAddress? = null

    private fun closeServers() { secure?.close(); plain?.close(); secure = null; plain = null }

    private fun serve(ip: InetAddress) {
        Apps.worker.execute {
            val started = try {
                // Browsers only allow screen capture on encrypted pages, hence the certificate.
                val s = LocalServer(ip, 47443, Reply(200, asset("share.html"), LocalServer.HTML), certificate().serverSocketFactory) { data, from -> connect(String(data), from, ip) }
                val p = LocalServer(ip, 8080, Reply(302, "", location = "https://${ip.hostAddress}:${s.port}/"))
                s to p
            } catch (_: java.io.IOException) { null } catch (_: GeneralSecurityException) { null }
            runOnUiThread {
                if (started == null) problem("Sharing could not start. Go back and try again.")
                else if (isDestroyed || !visible || address != ip) { started.first.close(); started.second.close() }
                else { secure = started.first; plain = started.second; waiting(ip) }
            }
        }
    }

    private var visible = false

    override fun onStop() {
        visible = false
        network.stop(); address = null; closeServers()
        web.evaluateJavascript("stop()", null); web.alpha = 0f; info.visibility = View.VISIBLE
        super.onStop()
    }

    override fun onDestroy() {
        stage.removeView(web)
        android.os.Handler(mainLooper).postDelayed({ web.destroy() }, 600) // Time to tell the laptop to stop capturing.
        super.onDestroy()
    }

    private fun waiting(ip: InetAddress) {
        info.removeAllViews()
        val g = GlassView(this)
        g.put(text(this, "Share from any laptop", 44, 650), 56, 44, WRAP, WRAP)
        g.put(text(this, "1. On the laptop, open this address in a browser:", 28, 400, SOFT), 56, 128, WRAP, WRAP)
        g.put(text(this, "${ip.hostAddress}:${plain!!.port}", 56, 650), 56, 172, WRAP, WRAP)
        g.put(text(this, "2. The browser warns that the page is not private, because the projector made its own certificate. " +
            "Choose Advanced, then Proceed or Accept.", 28, 400, SOFT).apply { setLineSpacing(0f, 1.25f) }, 56, 264, 1000, WRAP)
        g.put(text(this, "3. Type this code and press Share screen:", 28, 400, SOFT), 56, 362, WRAP, WRAP)
        g.put(text(this, secure!!.code, 96, 650).apply { fontFeatureSettings = "tnum"; letterSpacing = .08f }, 56, 404, WRAP, WRAP)
        g.put(text(this, "Both must use the same Wi-Fi.", 26, 400, SOFT), 56, 546, WRAP, WRAP)
        info.put(g, 48, 48, 1184, 624)
    }

    private fun problem(s: String) {
        info.removeAllViews()
        info.put(GlassView(this).apply { put(text(context, s, 34).apply { gravity = Gravity.CENTER_VERTICAL }, 56, 0, 788, FILL) }, 190, 220, 900, 280)
    }

    /** Runs on a server thread: passes the laptop's offer to the page and waits for its answer. */
    @Synchronized private fun connect(offer: String, from: InetAddress, own: InetAddress): Reply {
        if (!ready || offer.length > 100_000) return Reply(503, "The projector is not ready. Try again.")
        answers.clear()
        val sdp = JSONObject.quote(Sdp.reveal(offer, from.hostAddress!!))
        runOnUiThread { if (!isDestroyed) web.evaluateJavascript("answer($sdp)", null) }
        val a = answers.poll(9, TimeUnit.SECONDS)
        return if (a.isNullOrEmpty()) Reply(503, "The projector could not show this screen. Try again.")
        else Reply(200, Sdp.reveal(a, own.hostAddress!!), "application/sdp")
    }

    private inner class Bridge {
        @JavascriptInterface fun answer(sdp: String) { answers.offer(sdp) }
        @JavascriptInterface fun showing(on: Boolean) = runOnUiThread {
            if (!isDestroyed) { web.alpha = if (on) 1f else 0f; info.visibility = if (on) View.GONE else View.VISIBLE; if (on) say("Press Back to stop sharing") }
        }
    }

    /** A key that never leaves this projector, with a self-signed certificate. */
    private fun certificate(): SSLContext {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(KEY)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                .setCertificateSubject(javax.security.auth.x500.X500Principal("CN=Projector")).build())
        }.generateKeyPair()
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, null) }
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
    }

    private companion object { const val KEY = "laptop-sharing" }
}
