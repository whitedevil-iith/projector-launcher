package dev.glasshome

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

object Photos {
    const val MAX = 60
    private fun dir(c: Context) = File(c.filesDir, "photos").apply { mkdirs() }
    fun all(c: Context) = dir(c).listFiles { f -> f.name.endsWith(".jpg") }.orEmpty().sortedBy { it.name }
    fun clear(c: Context) { dir(c).deleteRecursively() }

    /** Slow. False if this is not a picture. */
    @Synchronized fun add(c: Context, data: ByteArray) = save(data, File(dir(c), "${System.currentTimeMillis()}.jpg"), 1280, 720, false)

    /** Slow. Saves a smaller copy, which also drops the place and time a phone hides in photos. */
    fun save(data: ByteArray, to: File, w: Int, h: Int, cover: Boolean): Boolean = try {
        val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(data))) { d, i, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val x = w.toFloat() / i.size.width; val y = h.toFloat() / i.size.height; val k = if (cover) maxOf(x, y) else minOf(x, y)
            if (k < 1) d.setTargetSize(maxOf(1, (i.size.width * k).toInt()), maxOf(1, (i.size.height * k).toInt()))
        }
        val tmp = File(to.path + ".new")
        tmp.outputStream().use { if (!b.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("could not save") }
        b.recycle(); tmp.renameTo(to)
    } catch (_: IOException) { false }
}

/** Settings, Photo slideshow. */
class PhotosActivity : PaneActivity() {
    private var server: java.io.Closeable? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        panes("Photo slideshow")
        fun add(name: String, select: () -> Unit, action: () -> Unit) = row(name, 80, { stopServer(); select() }, action).apply { addView(label(name, 30)) }
        fun count() = Photos.all(this).size.let { if (it == 1) "1 photo" else "$it photos" }
        add("Play", { explain(if (Photos.all(this).isEmpty()) "No photos yet. Add some from your phone." else "${count()}.\n\nLeft and Right change the photo, OK pauses, Back stops.") }) {
            if (Photos.all(this).isEmpty()) say("Add photos first.") else startActivity(Intent(this, SlideshowActivity::class.java))
        }
        add("Add from phone", ::receive) { say("Open the address on your phone") }
        var sure = false
        add("Remove all", { sure = false; explain("${count()} on this projector. Photos on your phone are not touched.") }) {
            if (sure) { Photos.clear(this); recreate() } else { sure = true; explain("Press OK again to remove ${count()} from the projector.") }
        }
        rows.getChildAt(0).requestFocus()
    }

    private fun receive() {
        server = phoneUpload(SendPage("Send photos to the projector", "Send photos", 1920, 1080, crop = false, many = true), "You can choose several at once. Up to ${Photos.MAX} photos.") { data ->
            when {
                Photos.all(this).size >= Photos.MAX -> Reply(413, "The projector is full. Remove some photos first.")
                Photos.add(this, data) -> { val n = Photos.all(this).size; runOnUiThread { if (!isDestroyed) say("$n on the projector") }; Reply(200, "Done. They are on the projector.") }
                else -> Reply(415, "This file could not be used. Try another photo.")
            }
        }
    }

    private fun stopServer() { server?.close(); server = null }
    override fun onStop() { stopServer(); super.onStop() }
    override fun onRestart() { super.onRestart(); if (rows.focusedChild == rows.getChildAt(1)) receive() }
}

class SlideshowActivity : GlassActivity() {
    private lateinit var front: ImageView
    private lateinit var back: ImageView
    private var files = emptyList<File>()
    private var at = 0
    private var paused = false
    private var ticket = 0
    private val next = Runnable { show(1) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        stage.setBackgroundColor(0xFF000000.toInt())
        fun view() = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; stage.addView(this, FrameLayout.LayoutParams(FILL, FILL)) }
        back = view(); front = view()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    override fun onStart() { super.onStart(); files = Photos.all(this); if (files.isEmpty()) finish() else show(0) }
    override fun onStop() { stage.removeCallbacks(next); super.onStop() }

    private fun show(step: Int) {
        stage.removeCallbacks(next)
        at = (at + step).mod(files.size)
        val file = files[at]; val mine = ++ticket
        Apps.worker.execute {
            val b = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE })
            runOnUiThread {
                if (isDestroyed || mine != ticket) return@runOnUiThread
                // The new photo fades in over the old one.
                val old = front; front = back; back = old
                front.animate().cancel(); back.animate().cancel()
                front.setImageBitmap(b); front.alpha = 0f; front.bringToFront()
                front.animate().alpha(1f).setDuration(700).withEndAction { back.setImageDrawable(null) }
                back.animate().alpha(0f).setDuration(700)
                if (!paused) stage.postDelayed(next, 8000)
            }
        }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) show(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) show(1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (down) { paused = !paused; say(if (paused) "Paused" else "Playing"); stage.removeCallbacks(next); if (!paused) stage.postDelayed(next, 3000) }
            else -> return super.dispatchKeyEvent(e)
        }
        return true
    }
}
