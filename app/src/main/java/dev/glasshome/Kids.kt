package dev.glasshome

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.io.File
import java.util.Date

/**
 * Kids mode: only chosen apps, until the PIN is typed. A simple barrier for this app's own screens. It does not
 * lock the projector: another home screen or the apps themselves can still lead elsewhere.
 */
object Kids {
    const val MAX = 8
    // A file, because the browser is a separate process and would not see a changed setting.
    private fun flag(c: Context) = File(c.filesDir, "kids")
    fun on(c: Context) = flag(c).exists()
    fun pin(c: Context) = Personal.prefs(c).getString("pin", null)
    fun apps(c: Context) = Personal.prefs(c).getString("kidsApps", "")!!.split(',').filter { it.isNotEmpty() }
    fun setApps(c: Context, l: List<String>) = Personal.prefs(c).edit().putString("kidsApps", l.joinToString(",")).apply()
    fun start(c: Context) { flag(c).createNewFile() }
    fun leave(c: Context, typed: String): Boolean = (typed == pin(c)).also { if (it) flag(c).delete() }
}

class KidsActivity : GlassActivity() {
    override val allowedForKids = true
    private lateinit var clock: android.widget.TextView
    private val tick = object : Runnable { override fun run() { clock.text = DateFormat.format(if (DateFormat.is24HourFormat(this@KidsActivity)) "H:mm" else "h:mm", Date()); clock.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000) } }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        clock = text(this, "", 60, 600).apply { fontFeatureSettings = "tnum" }
        stage.put(clock, 56, 40, WRAP, WRAP)
        val bar = GlassView(this, 36)
        bar.addView(Pill(this, 28).apply { setPadding(Ui.px(28), 0, Ui.px(28), 0); addView(label("Grown-ups", 26)); contentDescription = "Grown-ups"; setOnClickListener { startActivity(Intent(this@KidsActivity, PinActivity::class.java)) } },
            FrameLayout.LayoutParams(WRAP, Ui.px(56)).apply { val m = Ui.px(8); setMargins(m, m, m, m) })
        stage.put(bar, 48, 38, WRAP, 72, Gravity.TOP or Gravity.END)
        val grid = GlassView(this)
        stage.put(grid, 48, 142, 1184, 540)
        Apps.worker.execute {
            val apps = Kids.apps(this).mapNotNull { Apps.load(this, it) }
            runOnUiThread { if (!isDestroyed) fill(grid, apps) }
        }
    }

    private fun fill(grid: GlassView, apps: List<InstalledApp>) {
        val lines = if (apps.size > 4) 2 else 1
        apps.take(Kids.MAX).chunked(4).forEachIndexed { y, part ->
            val line = LinearLayout(this).apply { clipChildren = false }
            grid.put(line, 24, if (lines == 1) 150 else 24 + y * 250, 1136, 240)
            part.forEach { a ->
                val image = IconView(this, a.icon, a.name.take(1), 140)
                val label = text(this, a.name, 28, 500).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER }
                line.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; clipChildren = false; isFocusable = true; isClickable = true; contentDescription = a.name
                    addView(image, LinearLayout.LayoutParams(Ui.px(140), Ui.px(140)))
                    addView(label, LinearLayout.LayoutParams(FILL, WRAP).apply { topMargin = Ui.px(16) })
                    setOnFocusChangeListener { _, on -> image.ringed = on; image.animateGrow(if (on) 1.08f else 1f); label.typeface = Ui.face(if (on) 650 else 500) }
                    setOnClickListener { open(a.name, Apps.intent(context, a.pkg)) }
                }, LinearLayout.LayoutParams(0, FILL, 1f))
            }
            if (y == 0) line.getChildAt(0)?.run { isFocusableInTouchMode = true; requestFocus() }
        }
        val theme = Festival.of(java.time.LocalDate.now(), Personal.festivals(this), Personal.birthdays(this)) ?: Festival.SPECIAL
        val pal = CharacterView(this, theme, true)
        stage.put(pal, 560, -6, 150, 150); pal.elevation = Ui.pxf(20f); pal.greet()
    }

    override fun onStart() { super.onStart(); tick.run() }
    override fun onStop() { clock.removeCallbacks(tick); super.onStop() }
    /** No opening of web addresses from the phone remote either. */
    override fun openAddress(text: String) {}
    @Deprecated("Deprecated in Java") override fun onBackPressed() {}
}
