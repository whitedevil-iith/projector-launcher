package dev.glasshome

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * A phone as remote, through a web page. It works only while one of this app's screens is
 * showing: Android does not let an app press keys in other apps.
 *
 * The browser is a separate process, so whichever screen is showing runs the page itself, on
 * the same port. Paired phones are kept in a file that both can read.
 */
object Remote {
    const val PORT = 8088
    private const val KEEP = 12 * 3600_000L
    private const val PHONES = 5
    private val worker = Executors.newSingleThreadExecutor()!!
    private val keys = Instrumentation()
    @Volatile private var screen: GlassActivity? = null
    private var server: LocalServer? = null
    private var address: InetAddress? = null
    /** Shown on the wall while pairing; null at other times, when no new phone is accepted. */
    @Volatile var code: String? = null
        private set

    private fun file(c: Context) = File(c.filesDir, "phones")
    /** Phones are forgotten twelve hours after they were last used. */
    private fun phones(c: Context) = file(c).let { if (it.exists() && System.currentTimeMillis() - it.lastModified() in 0..KEEP) it.readLines() else emptyList() }
    fun forget(c: Context) { file(c).delete() }

    fun attach(a: GlassActivity, pairing: Boolean) {
        screen = a
        code = if (pairing) "%04d".format(SecureRandom().nextInt(10000)) else null
        worker.execute { run(a) }
    }

    fun detach(a: GlassActivity) { if (screen === a) { screen = null; code = null; worker.execute { if (screen == null) stop() } } }

    private fun stop() { server?.close(); server = null; address = null }

    private fun run(a: GlassActivity) {
        val now = NetworkWatch.address(a)
        if (now != address || code != null) stop() // A new code also starts the count of wrong ones again.
        if (server != null || now == null || (code == null && phones(a).isEmpty())) return
        val app = a.applicationContext
        val page = Reply(200, app.assets.open("remote.html").bufferedReader().readText(), LocalServer.HTML)
        // The previous screen may be in the other process and still hold the port for a moment.
        repeat(25) {
            if (screen == null) return
            try {
                server = LocalServer(now, PORT, page, fallback = false, code = code ?: "", guard = Guard(app)); address = now
                return
            } catch (_: IOException) { Thread.sleep(200) }
        }
    }

    private class Guard(private val c: Context) : LocalServer.Guard {
        override fun pair(): String? {
            if (code == null) return null
            val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            file(c).writeText((phones(c) + token).takeLast(PHONES).joinToString("\n"))
            screen?.let { s -> s.runOnUiThread { (s as? RemoteActivity)?.paired() } }
            return token
        }
        override fun knows(token: String) = token.length == 32 && token in phones(c)
        override fun command(text: String): String {
            if (text.isNotEmpty()) file(c).setLastModified(System.currentTimeMillis())
            text.lines().take(50).forEach(::act)
            return if (screen?.pointing == true) "page" else "keys"
        }
    }

    /** Runs on a server thread, one command at a time. */
    @Synchronized private fun act(line: String) {
        val s = screen ?: return
        val what = line.substringBefore(' '); val rest = line.substringAfter(' ', "")
        val key = when (what) {
            "up" -> KeyEvent.KEYCODE_DPAD_UP; "down" -> KeyEvent.KEYCODE_DPAD_DOWN; "left" -> KeyEvent.KEYCODE_DPAD_LEFT
            "right" -> KeyEvent.KEYCODE_DPAD_RIGHT; "ok" -> KeyEvent.KEYCODE_DPAD_CENTER; "back" -> KeyEvent.KEYCODE_BACK
            else -> 0
        }
        // Android rejects this unless one of our own windows is in front.
        if (key != 0) { try { keys.sendKeyDownUpSync(key) } catch (_: SecurityException) { }; return }
        s.runOnUiThread {
            if (s.isDestroyed || screen !== s) return@runOnUiThread
            when (what) {
                "home" -> s.startActivity(Intent(s, HomeActivity::class.java))
                "open" -> s.openAddress(rest.take(2000))
                else -> s.fromPhone(what, rest.take(2000))
            }
        }
    }
}

class RemoteActivity : GlassActivity() {
    override val pairing = true
    private val network = NetworkWatch(this) { draw() }
    override fun onStart() { super.onStart(); network.start() }
    override fun onStop() { network.stop(); super.onStop() }

    private var shown: String? = null

    override fun onCreate(state: Bundle?) { super.onCreate(state); stage.isFocusableInTouchMode = true; stage.requestFocus() }

    /** OK disconnects phones that were connected before. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_DPAD_CENTER && e.keyCode != KeyEvent.KEYCODE_ENTER) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) { Remote.forget(this); say("All phones disconnected") }
        return true
    }

    private fun draw() {
        val ip = NetworkWatch.address(this)?.hostAddress
        val code = Remote.code
        if (shown == "$ip $code") return
        if (shown != null && shown != "$ip $code") Remote.attach(this, true)
        shown = "$ip ${Remote.code}"
        stage.removeAllViews()
        val g = GlassView(this)
        stage.put(g, 48, 48, 1184, 624)
        g.put(text(this, "Use your phone as remote", 44, 650), 56, 48, WRAP, WRAP)
        if (ip == null) { g.put(text(this, "Connect the projector to Wi-Fi in Settings first.", 34), 56, 140, 700, WRAP); return }
        val site = "$ip:${Remote.PORT}"
        g.put(text(this, "Scan this with the phone's camera. The phone must use the same Wi-Fi.", 30).apply { setLineSpacing(0f, 1.25f) }, 56, 124, 600, WRAP)
        g.put(text(this, "Or open this address in its browser:", 26, 400, SOFT), 56, 248, WRAP, WRAP)
        g.put(text(this, site, 40, 650), 56, 288, WRAP, WRAP)
        g.put(text(this, "and type this code:", 26, 400, SOFT), 56, 356, WRAP, WRAP)
        g.put(text(this, Remote.code ?: "", 72, 650).apply { fontFeatureSettings = "tnum"; letterSpacing = .08f }, 56, 394, WRAP, WRAP)
        g.put(text(this, "Works in Glass Home and its browser, not inside other apps. Press OK to disconnect all phones.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.25f) }, 56, 520, 600, WRAP)
        g.put(QrView(this, "http://$site/#${Remote.code}"), 728, 112, 400, 400)
    }

    fun paired() { if (!isDestroyed && !isFinishing) { say("Phone connected"); stage.postDelayed({ finish() }, 1200) } }

    private class QrView(c: Context, address: String) : View(c) {
        private val cells = Qr.encode(address)
        private val paint = Paint()
        init { background = rounded(WHITE, 28); contentDescription = "QR code for $address" }
        override fun onDraw(c: Canvas) {
            // Whole pixels, so the squares stay sharp. The white edge is part of the code.
            val u = width / (Qr.SIZE + 8); val o = (width - u * Qr.SIZE) / 2f
            for (y in 0 until Qr.SIZE) for (x in 0 until Qr.SIZE) if (cells[y][x]) c.drawRect(o + x * u, o + y * u, o + (x + 1) * u, o + (y + 1) * u, paint)
        }
    }
}
