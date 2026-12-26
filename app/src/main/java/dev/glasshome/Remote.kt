package dev.glasshome

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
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
    /** Only sends browsers on to the encrypted page, and only while pairing. */
    const val PORT = 8088
    const val SECURE = 47088
    private const val KEEP = 12 * 3600_000L
    private const val PHONES = 5
    private val worker = Executors.newSingleThreadExecutor()!!
    private val keys = Instrumentation()
    @Volatile private var screen: GlassActivity? = null
    private var server: LocalServer? = null
    private var plain: LocalServer? = null
    private var address: InetAddress? = null
    /** Shown on the wall while pairing; null at other times, when no new phone is accepted. */
    @Volatile var code: String? = null
        private set

    private fun file(c: Context) = File(c.filesDir, "remotes")
    /** Phones are forgotten twelve hours after they were last used. */
    fun phones(c: Context) = file(c).let { if (it.exists() && System.currentTimeMillis() - it.lastModified() in 0..KEEP) it.readLines().map { l -> l.split('|').let { Phone(it[0], it.getOrElse(1) { "Phone" }, it.getOrNull(2)?.toLongOrNull() ?: 0) } } else emptyList() }
    class Phone(val token: String, val name: String, val joined: Long)
    private fun write(c: Context, l: List<Phone>) = file(c).writeText(l.joinToString("\n") { "${it.token}|${it.name}|${it.joined}" })
    @Synchronized fun forget(c: Context) { file(c).delete() }
    @Synchronized fun forget(c: Context, p: Phone) {
        val used = file(c).lastModified()
        phones(c).filter { it.token != p.token }.let { if (it.isEmpty()) forget(c) else { write(c, it); file(c).setLastModified(used) } }
    }
    @Synchronized private fun add(c: Context, p: Phone) = write(c, (phones(c) + p).takeLast(PHONES))

    fun attach(a: GlassActivity, pairing: Boolean) {
        screen = a
        code = if (pairing) LocalServer.newCode() else null
        worker.execute { run(a) }
    }

    fun detach(a: GlassActivity) { if (screen === a) { screen = null; code = null; worker.execute { if (screen == null) stop() } } }

    private fun stop() { server?.close(); plain?.close(); server = null; plain = null; address = null }

    private fun run(a: GlassActivity) {
        val now = NetworkWatch.address(a)
        if (now != address || code != null) stop() // A new code also starts the count of wrong ones again.
        if (server != null || now == null || (code == null && phones(a).isEmpty())) return
        val app = a.applicationContext
        File(app.filesDir, "phones").delete() // From versions that did not encrypt the connection.
        val sockets = try { Certificate.sockets() } catch (_: java.security.GeneralSecurityException) { return }
        val page = Reply(200, app.assets.open("remote.html").bufferedReader().readText(), LocalServer.HTML)
        // The previous screen may be in the other process and still hold the port for a moment.
        repeat(25) {
            if (screen == null) return
            try {
                server = LocalServer(now, SECURE, page, sockets, fallback = false, code = code ?: "", guard = Guard(app)); address = now
                if (code != null) plain = LocalServer(now, PORT, Reply(302, "", location = "https://${now.hostAddress}:$SECURE/"), fallback = false)
                return
            } catch (_: IOException) { stop(); Thread.sleep(200) }
        }
    }

    private class Guard(private val c: Context) : LocalServer.Guard {
        override fun pair(name: String): String? {
            if (code == null) return null
            val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            add(c, Phone(token, name.filter { it.isLetter() || it == ' ' }.take(20).trim().ifEmpty { "Phone" }, System.currentTimeMillis()))
            screen?.let { s -> s.runOnUiThread { (s as? RemoteActivity)?.paired() } }
            return token
        }
        override fun knows(token: String) = token.length == 32 && phones(c).any { it.token == token }
        override fun command(text: String): String {
            if (text.isNotEmpty()) file(c).setLastModified(System.currentTimeMillis())
            text.lines().take(50).forEach(::act)
            return (if (screen?.pointing == true) "page" else "keys") + if (screen?.typing == true) " type" else ""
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
                "louder", "quieter", "mute" -> volume(s, what)
                "home" -> s.startActivity(Intent(s, HomeActivity::class.java))
                "open" -> s.openAddress(rest.take(2000))
                "type" -> try { s.fromPhone(what, java.net.URLDecoder.decode(rest, "UTF-8").take(2000)) } catch (_: IllegalArgumentException) { }
                else -> s.fromPhone(what, rest.take(200))
            }
        }
    }
}

private fun volume(s: GlassActivity, what: String) {
    val a = s.getSystemService(android.media.AudioManager::class.java); val music = android.media.AudioManager.STREAM_MUSIC
    if (a.isVolumeFixed) return s.say("The volume cannot be changed here. Use the speaker.")
    a.adjustStreamVolume(music, when (what) { "louder" -> android.media.AudioManager.ADJUST_RAISE; "quieter" -> android.media.AudioManager.ADJUST_LOWER; else -> android.media.AudioManager.ADJUST_TOGGLE_MUTE }, 0)
    s.say(if (a.isStreamMute(music)) "Sound off" else "Volume ${a.getStreamVolume(music)} of ${a.getStreamMaxVolume(music)}")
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
        g.put(text(this, "Scan this with the phone's camera, or open this address in its browser:", 28).apply { setLineSpacing(0f, 1.25f) }, 56, 120, 620, WRAP)
        g.put(text(this, site, 40, 650), 56, 200, WRAP, WRAP)
        g.put(text(this, "The phone warns once that the connection is not private. That is expected here: choose Advanced or Show Details, then continue.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.2f) }, 56, 266, 620, WRAP)
        g.put(text(this, "If it asks for a code, type:", 26, 400, SOFT), 56, 392, WRAP, WRAP)
        g.put(text(this, Remote.code ?: "", 72, 650).apply { fontFeatureSettings = "tnum"; letterSpacing = .08f }, 56, 424, WRAP, WRAP)
        g.put(text(this, "Works in Glass Home and its browser, not inside other apps. Press OK to disconnect all phones, or choose one in Settings, Connected phones.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.25f) }, 56, 530, 1070, WRAP)
        g.put(QrView(this, "https://$ip:${Remote.SECURE}/#${Remote.code}", "QR code for the remote"), 728, 108, 400, 400)
    }

    fun paired() { if (!isDestroyed && !isFinishing) { say("Phone connected"); stage.postDelayed({ finish() }, 1200) } }
}
