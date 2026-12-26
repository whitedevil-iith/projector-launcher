package dev.glasshome

import android.content.Intent
import android.graphics.ImageDecoder
import android.os.Bundle
import android.view.Gravity
import java.nio.ByteBuffer

class WallpaperActivity : PaneActivity() {
    private var server: LocalServer? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        panes("Wallpaper")
        fun add(name: String, select: () -> Unit, action: () -> Unit) = row(name, 80, { stopServer(); select() }, action).apply { addView(label(name, 30)) }
        add("Send from phone", ::send) { say("Open the address on your phone") }
        val pick = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        if (pick.resolveActivity(packageManager) != null)
            add("Photos on projector", { explain("Choose a photo from the projector's storage or a USB stick.") }) {
                @Suppress("DEPRECATION") startActivityForResult(pick, 1)
            }
        add("Dark waves", { explain(if (Wallpaper.isCustom(this)) "Press OK to go back to the original wallpaper." else "The original wallpaper. In use now.") }) {
            if (Wallpaper.isCustom(this)) { Wallpaper.reset(this); recreate() }
        }
        rows.getChildAt(0).requestFocus()
    }

    private fun send() {
        val ip = NetworkWatch.address(this) ?: return explain("Connect the projector to Wi-Fi in Settings first.")
        val s = try { LocalServer(ip, 8080, Reply(200, assets.open("send.html").bufferedReader().readText(), LocalServer.HTML)) { data, _ ->
                if (use(ImageDecoder.createSource(ByteBuffer.wrap(data)))) Reply(200, "Done. Look at the wall.") else Reply(415, "This file could not be used. Try another photo.") } }
            catch (_: java.io.IOException) { return explain("Could not start. Check the Wi-Fi and open this screen again.") }
        server = s
        detail.removeAllViews()
        detail.put(text(this, "On a phone using the same Wi-Fi, open:", 28, 400, SOFT), 48, 52, 600, WRAP)
        detail.put(text(this, "${ip.hostAddress}:${s.port}", 52, 650), 48, 100, 620, WRAP)
        detail.put(text(this, "Then type this code:", 28, 400, SOFT), 48, 220, 600, WRAP)
        detail.put(text(this, s.code, 96, 650).apply { fontFeatureSettings = "tnum"; letterSpacing = .08f }, 48, 262, 600, WRAP)
        detail.put(text(this, "Bright photos are dimmed so they do not light up the room.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.25f); gravity = Gravity.BOTTOM }, 48, 506, 600, 74)
    }

    /** Called off the main thread. */
    private fun use(source: ImageDecoder.Source): Boolean = try {
        Wallpaper.set(this, source)
        runOnUiThread { if (!isDestroyed) recreate() }
        true
    } catch (_: java.io.IOException) { false }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        say("Preparing your photo")
        Apps.worker.execute {
            val ok = try { use(ImageDecoder.createSource(contentResolver, uri)) } catch (_: SecurityException) { false }
            if (!ok) runOnUiThread { if (!isDestroyed) say("This file could not be used. Try another photo.") }
        }
    }

    private fun stopServer() { server?.close(); server = null }
    override fun onStop() { stopServer(); super.onStop() }
    override fun onRestart() { super.onRestart(); if (rows.focusedChild == rows.getChildAt(0)) send() }
}
