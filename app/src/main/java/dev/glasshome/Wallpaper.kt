package dev.glasshome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import java.io.File
import java.io.IOException

/**
 * The wallpaper and the two prepared copies glass panels are drawn from: one blurred, one
 * bright copy for the bent edge. Android 11 has no live blur, so they are made once.
 */
object Wallpaper {
    /** Night dimming. A filter on the picture costs nothing while drawing, unlike a dark layer on top. */
    val DIM = android.graphics.PorterDuffColorFilter(0xFF8C8C8C.toInt(), android.graphics.PorterDuff.Mode.MULTIPLY)
    var dimmed = false

    private var cachedStamp = -1L
    private var blur: Bitmap? = null
    private var edge: Bitmap? = null

    private fun dir(c: Context) = File(c.filesDir, "wallpaper")
    fun isCustom(c: Context) = stamp(c) != 0L
    /** Changes when the wallpaper does. 0 for the built-in one. */
    fun stamp(c: Context) = File(dir(c), "wall.jpg").lastModified()

    private fun load(c: Context, name: String, id: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Bitmap {
        val o = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = config }
        val f = File(dir(c), "$name.jpg")
        return (if (isCustom(c) && f.exists()) BitmapFactory.decodeFile(f.path, o) else null) ?: BitmapFactory.decodeResource(c.resources, id, o)
    }

    fun picture(c: Context) = load(c, "wall", R.drawable.wall, Bitmap.Config.HARDWARE)

    private fun refresh(c: Context) { val s = stamp(c); if (s != cachedStamp) { cachedStamp = s; blur = null; edge = null } }

    private fun shader(b: Bitmap, zoom: Float, dx: Float, dy: Float) = BitmapShader(b, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
        setLocalMatrix(Matrix().apply { setScale(Ui.width * zoom / b.width, Ui.height * zoom / b.height); postTranslate(dx, dy) })
    }

    fun blur(c: Context, x: Int, y: Int): Shader { refresh(c); return shader(blur ?: load(c, "blur", R.drawable.wall_blur).also { blur = it }, 1f, -x.toFloat(), -y.toFloat()) }

    /** Zoomed and shifted, so light looks bent at the panel's edge. */
    fun edge(c: Context, x: Int, y: Int): Shader { refresh(c); return shader(edge ?: load(c, "edge", R.drawable.wall_edge).also { edge = it }, 1.5f, -1.5f * x - Ui.px(60), -1.5f * y + Ui.px(50)) }

    fun reset(c: Context) { dir(c).deleteRecursively() }

    /** Slow. Throws IOException if the source is not a picture. */
    @Synchronized fun set(c: Context, source: ImageDecoder.Source) {
        val w = 1280; val h = 720
        val photo = ImageDecoder.decodeBitmap(source) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = maxOf(w.toFloat() / info.size.width, h.toFloat() / info.size.height)
            if (k < 1) d.setTargetSize(maxOf(w, (info.size.width * k).toInt()), maxOf(h, (info.size.height * k).toInt()))
        }
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val side = minOf(photo.width / w.toFloat(), photo.height / h.toFloat())
        val cw = (w * side).toInt(); val ch = (h * side).toInt()
        val from = Rect((photo.width - cw) / 2, (photo.height - ch) / 2, (photo.width + cw) / 2, (photo.height + ch) / 2)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        Canvas(full).drawBitmap(photo, from, Rect(0, 0, w, h), smooth)
        photo.recycle()

        val mean = Pixels.mean(pixels(Bitmap.createScaledBitmap(full, 64, 36, true)))
        val tmp = File(c.filesDir, "wallpaper.new").apply { deleteRecursively(); mkdirs() }
        // Bright photos are toned down: they would light up the room and hide white text.
        fun save(name: String, sw: Int, sh: Int, radius: Int, gain: Float, cap: Int, shade: Boolean) {
            var b = full
            var tw = w
            while (tw / 2 >= sw) { tw /= 2; b = Bitmap.createScaledBitmap(b, tw, tw * 9 / 16, true) }
            val p = pixels(b)
            if (radius > 0) repeat(3) { Pixels.blur(p, sw, sh, radius) }
            Pixels.tone(p, gain, cap)
            val out = Bitmap.createBitmap(p, sw, sh, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
            if (shade) Canvas(out).drawRect(0f, 0f, sw.toFloat(), 150f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 150f, 0x99000000.toInt(), 0, Shader.TileMode.CLAMP) })
            File(tmp, "$name.jpg").outputStream().use { if (!out.compress(Bitmap.CompressFormat.JPEG, 94, it)) throw IOException("could not save") }
        }
        save("wall", w, h, 0, (90f / mean).coerceAtMost(1f), 200, true)
        save("blur", 320, 180, 3, (62f / mean).coerceIn(.2f, 1.75f), 125, false)
        save("edge", 640, 360, 2, (110f / mean).coerceIn(.4f, 2.1f), 220, false)
        dir(c).deleteRecursively()
        if (!tmp.renameTo(dir(c))) throw IOException("could not save")
    }

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
}

/** Picture arithmetic on packed ARGB values. */
object Pixels {
    fun mean(p: IntArray) = maxOf(1f, (p.sumOf { (.2126 * (it shr 16 and 255) + .7152 * (it shr 8 and 255) + .0722 * (it and 255)) } / p.size).toFloat())

    /** Multiplies brightness, easing towards [cap] so highlights keep their shape. */
    fun tone(p: IntArray, gain: Float, cap: Int) {
        val knee = cap * .7f
        val map = IntArray(256) { val v = it * gain; (if (v <= knee) v else knee + (cap - knee) * (1 - Math.exp((-(v - knee) / (cap - knee)).toDouble())).toFloat()).toInt().coerceIn(0, 255) }
        for (i in p.indices) { val c = p[i]; p[i] = -0x1000000 or (map[c shr 16 and 255] shl 16) or (map[c shr 8 and 255] shl 8) or map[c and 255] }
    }

    /** One box blur across, then down. Three rounds look like a true blur. */
    fun blur(p: IntArray, w: Int, h: Int, r: Int) {
        val line = IntArray(maxOf(w, h))
        fun run(start: Int, step: Int, n: Int) {
            for (i in 0 until n) line[i] = p[start + i * step]
            var a = 0; var g = 0; var b = 0
            for (i in -r..r) { val c = line[i.coerceIn(0, n - 1)]; a += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }
            val d = 2 * r + 1
            for (i in 0 until n) {
                p[start + i * step] = -0x1000000 or (a / d shl 16) or (g / d shl 8) or (b / d)
                val o = line[(i - r).coerceAtLeast(0)]; val q = line[(i + r + 1).coerceAtMost(n - 1)]
                a += (q shr 16 and 255) - (o shr 16 and 255); g += (q shr 8 and 255) - (o shr 8 and 255); b += (q and 255) - (o and 255)
            }
        }
        for (y in 0 until h) run(y * w, 1, w)
        for (x in 0 until w) run(x, w, h)
    }
}
