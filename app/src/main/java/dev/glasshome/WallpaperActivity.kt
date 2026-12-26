package dev.glasshome

import android.content.Intent
import android.graphics.ImageDecoder
import android.os.Bundle
import java.nio.ByteBuffer

class WallpaperActivity : PaneActivity() {
    private var server: java.io.Closeable? = null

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
        server = phoneUpload(SendPage("Send a photo to the projector", "Use as wallpaper", 1920, 1080, crop = true), "Bright photos are dimmed so they do not light up the room.") { data ->
            if (use(ImageDecoder.createSource(ByteBuffer.wrap(data)))) Reply(200, "Done. Look at the wall.") else Reply(415, "This file could not be used. Try another photo.")
        }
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
