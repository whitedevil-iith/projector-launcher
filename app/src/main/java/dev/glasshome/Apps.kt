package dev.glasshome

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import java.util.concurrent.Executors

class InstalledApp(val pkg: String, val name: String, val icon: Bitmap?)

object Apps {
    const val PLAY_STORE = "com.android.vending"
    const val MAX = 5
    private val DEFAULTS = listOf("com.netflix.mediaclient", "com.amazon.amazonvideo.livingroom",
        "com.google.android.youtube.tv", "com.disney.disneyplus", PLAY_STORE)
    /** Factory test tools that can put the projector in a bad state. */
    private val HIDDEN = setOf("com.cloudmedia.testapk", "com.softwinner.tv.factorymenu")
    val worker = Executors.newSingleThreadExecutor()!!
    private val icons = HashMap<String, Bitmap?>()

    fun intent(c: Context, pkg: String): Intent? =
        c.packageManager.run { getLeanbackLaunchIntentForPackage(pkg) ?: getLaunchIntentForPackage(pkg) }

    /** Slow. Call from [worker]. */
    fun all(c: Context): List<InstalledApp> {
        val pm = c.packageManager
        return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .map { it.activityInfo.packageName }.distinct()
            .filter { it != c.packageName && it !in HIDDEN }
            .mapNotNull { load(c, it) }.sortedBy { it.name.lowercase() }
    }

    /** Apps somebody installed; the projector's own cannot be uninstalled. */
    fun removable(c: Context, a: InstalledApp) = c.packageManager.getApplicationInfo(a.pkg, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0

    fun load(c: Context, pkg: String): InstalledApp? = try {
        val info = c.packageManager.getApplicationInfo(pkg, 0)
        if (!info.enabled) null
        else InstalledApp(pkg, if (pkg == PLAY_STORE) "Play Store" else info.loadLabel(c.packageManager).toString(), icons.getOrPut(pkg) { square(info.loadIcon(c.packageManager)) })
    } catch (_: PackageManager.NameNotFoundException) { null }

    /** Fills a square with the icon: full layers for adaptive icons, empty margins trimmed for old ones. */
    private fun square(d: Drawable): Bitmap? = try {
        val s = Ui.px(116)
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (d is AdaptiveIconDrawable) {
            val extra = (s * AdaptiveIconDrawable.getExtraInsetFraction()).toInt()
            listOf(d.background, d.foreground).forEach { it?.setBounds(-extra, -extra, s + extra, s + extra); it?.draw(canvas) }
        } else {
            d.setBounds(0, 0, s, s); d.draw(canvas)
            val b = solid(out)
            if (b.width() in 1 until s || b.height() in 1 until s) {
                val copy = out.copy(Bitmap.Config.ARGB_8888, false)
                out.eraseColor(0)
                val side = maxOf(b.width(), b.height()); val k = s.toFloat() / side
                canvas.translate((s - b.width() * k) / 2, (s - b.height() * k) / 2); canvas.scale(k, k)
                canvas.drawBitmap(copy, -b.left.toFloat(), -b.top.toFloat(), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            }
        }
        out
    } catch (_: RuntimeException) { null }

    private fun solid(b: Bitmap): Rect {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        val r = Rect(b.width, b.height, 0, 0)
        for (y in 0 until b.height) for (x in 0 until b.width) if (p[y * b.width + x] ushr 24 > 200) {
            r.left = minOf(r.left, x); r.top = minOf(r.top, y); r.right = maxOf(r.right, x + 1); r.bottom = maxOf(r.bottom, y + 1)
        }
        return r
    }

    private fun prefs(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    fun favourites(c: Context) = prefs(c).getString("apps", null)?.split(',')?.filter { it.isNotEmpty() } ?: DEFAULTS
    fun setFavourites(c: Context, l: List<String>) = prefs(c).edit().putString("apps", l.joinToString(",")).apply()
}
