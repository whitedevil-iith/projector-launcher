package dev.glasshome

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

const val WHITE = -1
const val SOFT = 0xFFC9CCD6.toInt()
const val INK = 0xFF0C0E14.toInt()
const val DIM_INK = 0xFF3A3E4A.toInt()
const val CHIP = 0x29FFFFFF

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Ui.init(this)
        // In case the power went while the browser was open.
        if (getProcessName().endsWith(":browser") && Browsing.forgets(this)) Browsing.delete(this)
    }
}

/** Sizes are given on a 1280x720 stage, like the mockup, and scaled to the real screen. */
object Ui {
    private var scale = 1f
    var width = 1280
    var height = 720
    private lateinit var assets: android.content.res.AssetManager
    private val faces = HashMap<Int, Typeface>()
    val ease = PathInterpolator(.2f, .9f, .25f, 1f)

    fun init(context: Context) {
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealMetrics(m)
        width = maxOf(m.widthPixels, m.heightPixels)
        height = minOf(m.widthPixels, m.heightPixels)
        scale = minOf(width / 1280f, height / 720f)
        assets = context.assets
    }

    fun px(v: Int) = (v * scale).roundToInt()
    fun pxf(v: Float) = v * scale

    fun face(weight: Int): Typeface = faces.getOrPut(weight) {
        Typeface.Builder(assets, "Inter.ttf").setFontVariationSettings("'wght' $weight").build() ?: Typeface.DEFAULT
    }
}

open class GlassView(context: Context, radius: Int = 40, private val grow: Float = 1.03f) : FrameLayout(context) {
    private val r = Ui.pxf(radius.toFloat())
    private val body = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blue = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bend = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { style = Paint.Style.STROKE; alpha = 110 }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Ui.pxf(2f) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Ui.pxf(4f); color = WHITE }
    /** Wallpaper seen through the glass, drawn once: repeating it every frame is too slow for the projector. */
    private var baked: Bitmap? = null
    var onSelect: ((Boolean) -> Unit)? = null

    init {
        setWillNotDraw(false)
        clipChildren = false
        outlineProvider = null // Height only decides what is in front; a shadow would cost more than it shows on dark.
        elevation = Ui.pxf(14f)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, right: Int, b: Int) {
        super.onLayout(changed, l, t, right, b)
        if (width == 0 || height == 0) return
        // Position on screen from layout only, so growing on focus does not move the wallpaper.
        var x = 0; var y = 0; var v: View? = this
        while (v != null && v.id != android.R.id.content) { x += v.left; y += v.top; v = v.parent as? View }
        if (baked == null || x != atX || y != atY || baked!!.width != width || baked!!.height != height) {
            atX = x; atY = y
            body.shader = Wallpaper.blur(context, x, y)
            bend.shader = Wallpaper.edge(context, x, y)
            val shade = if (Wallpaper.dimmed) Wallpaper.DIM else null
            body.colorFilter = shade; bend.colorFilter = shade
            val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, body)
            // Stacked strokes fade the bent edge inwards without a blur pass.
            for (i in 1..4) band(c, Ui.pxf(1f + i * 4f), bend)
            body.shader = null; bend.shader = null
            baked = b.copy(Bitmap.Config.HARDWARE, false) ?: b
        }
        val h = height.toFloat(); val w = width.toFloat()
        tint.shader = LinearGradient(0f, 0f, 0f, h, 0x4D10121C, 0x7510121C, Shader.TileMode.CLAMP)
        blue.shader = LinearGradient(0f, 0f, 0f, h, 0x800A6CFF.toInt(), 0xA8084ABE.toInt(), Shader.TileMode.CLAMP)
        rim.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xD9FFFFFF.toInt(), 0x24FFFFFF, 0x14FFFFFF, 0x99FFFFFF.toInt()),
            floatArrayOf(0f, .32f, .62f, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        baked?.let { c.drawBitmap(it, 0f, 0f, null) }
        c.drawRoundRect(0f, 0f, w, h, r, r, if (isFocused) blue else tint)
        band(c, if (isFocused) ring.strokeWidth else rim.strokeWidth, if (isFocused) ring else rim)
    }

    private var atX = 0
    private var atY = 0

    private fun band(c: Canvas, w: Float, p: Paint) {
        p.strokeWidth = w
        c.drawRoundRect(w / 2, w / 2, width - w / 2, height - w / 2, r - w / 2, r - w / 2, p)
    }

    override fun onFocusChanged(on: Boolean, direction: Int, prev: android.graphics.Rect?) {
        super.onFocusChanged(on, direction, prev)
        invalidate()
        animateGrow(if (on) grow else 1f)
        onSelect?.invoke(on)
    }
}

fun View.animateGrow(to: Float) { animate().scaleX(to).scaleY(to).setDuration(200).setInterpolator(Ui.ease) }

/** A button that turns white with dark text when selected. */
class Pill(context: Context, private val radius: Int) : LinearLayout(context) {
    private class Label(val view: TextView, val color: Int, val on: Int, val weight: Int)
    private val labels = ArrayList<Label>()
    var onSelect: (() -> Unit)? = null

    init { gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true }

    fun label(text: String, size: Int, color: Int = WHITE, on: Int = INK, weight: Int = 500): TextView {
        val t = text(context, text, size, weight, color).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        labels.add(Label(t, color, on, weight))
        return t
    }

    override fun onFocusChanged(on: Boolean, direction: Int, prev: android.graphics.Rect?) {
        super.onFocusChanged(on, direction, prev)
        background = if (on) rounded(WHITE, radius) else null
        labels.forEach { it.view.setTextColor(if (on) it.on else it.color); it.view.typeface = Ui.face(if (on) maxOf(it.weight, 600) else it.weight) }
        if (on) onSelect?.invoke()
    }
}

/** An app's own icon with rounded corners. Slightly dim until selected, then ringed in white. */
class IconView(context: Context, private val icon: Bitmap?, private val initial: String, private val size: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = WHITE; strokeWidth = Ui.pxf(5f) }
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; textAlign = Paint.Align.CENTER; typeface = Ui.face(600); textSize = Ui.pxf(size * .43f) }
    var ringed = false
        set(v) { field = v; alpha = if (v) 1f else .86f; invalidate() }

    init {
        alpha = .86f
        if (icon == null) paint.color = 0x24FFFFFF
        else paint.shader = BitmapShader(icon, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(Ui.px(size).toFloat() / icon.width, Ui.px(size).toFloat() / icon.height) })
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val r = w * .23f
        c.drawRoundRect(0f, 0f, w, w, r, r, paint)
        if (icon == null) c.drawText(initial, w / 2, w / 2 - (letter.ascent() + letter.descent()) / 2, letter)
        if (ringed) { val g = Ui.pxf(6.5f); c.drawRoundRect(-g, -g, w + g, w + g, r + g, r + g, ring) }
    }
}

fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = Ui.pxf(radius.toFloat()) }

fun text(c: Context, s: CharSequence, size: Int, weight: Int = 400, color: Int = WHITE) = TextView(c).apply {
    text = s
    setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.pxf(size.toFloat()))
    typeface = Ui.face(weight)
    setTextColor(color)
    letterSpacing = if (size >= 40) -.03f else -.011f
    includeFontPadding = false
}

/** Turns **bold** marks into heavier text. */
fun rich(s: String): CharSequence = android.text.SpannableStringBuilder().apply {
    s.split("**").forEachIndexed { i, part ->
        val from = length
        append(part)
        if (i % 2 == 1) setSpan(android.text.style.TypefaceSpan(Ui.face(650)), from, length, 0)
    }
}

fun icon(c: Context, id: Int) = ImageView(c).apply { setImageResource(id) }

fun FrameLayout.put(v: View, x: Int, y: Int, w: Int, h: Int, gravity: Int = Gravity.TOP or Gravity.START): View {
    fun d(n: Int) = if (n < 0) n else Ui.px(n)
    addView(v, FrameLayout.LayoutParams(d(w), d(h), gravity).apply { leftMargin = Ui.px(x); topMargin = Ui.px(y); rightMargin = Ui.px(x) })
    return v
}

const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
const val FILL = ViewGroup.LayoutParams.MATCH_PARENT

/** Runs [action] on the main thread now and whenever the network changes, until stopped. */
class NetworkWatch(private val activity: Activity, private val action: () -> Unit) : android.net.ConnectivityManager.NetworkCallback() {
    private val cm by lazy { activity.getSystemService(android.net.ConnectivityManager::class.java) }
    private var on = false
    fun start() { on = true; cm.registerDefaultNetworkCallback(this); action() }
    fun stop() { if (on) cm.unregisterNetworkCallback(this); on = false }
    private fun changed() = activity.runOnUiThread { if (on) action() }
    override fun onLinkPropertiesChanged(n: android.net.Network, p: android.net.LinkProperties) = changed()
    override fun onLost(n: android.net.Network) = changed()

    companion object {
        /** This projector's address on the local network, if it has one. */
        fun address(c: Context): java.net.InetAddress? = c.getSystemService(android.net.ConnectivityManager::class.java).run {
            getLinkProperties(activeNetwork)?.linkAddresses?.map { it.address }?.firstOrNull { it is java.net.Inet4Address }
        }
    }
}

open class GlassActivity : Activity() {
    lateinit var stage: FrameLayout
    private var note: TextView? = null
    private val hideNote = Runnable { note?.visibility = View.GONE }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        stage = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        setContentView(stage)
        // Drawn once by the window itself, behind everything.
        stamp = Wallpaper.stamp(this)
        dim = Personal.dim(this); Wallpaper.dimmed = dim
        window.setBackgroundDrawable(android.graphics.drawable.BitmapDrawable(resources, Wallpaper.picture(this)).apply { if (dim) colorFilter = Wallpaper.DIM })
    }

    private var stamp = 0L
    override fun onStart() {
        super.onStart()
        if (!allowedForKids && Kids.on(this)) { startActivity(Intent(this, KidsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)); if (this !is HomeActivity) finish() }
        Remote.attach(this, pairing)
        checkLook()
    }

    private var dim = false
    /** Redraws the screen when the wallpaper or the time of day calls for it. */
    protected fun checkLook(): Boolean = (stamp != Wallpaper.stamp(this) || dim != Personal.dim(this)).also { if (it) recreate() }

    /** True on the screen that shows the code for new phones. */
    protected open val pairing = false
    /** True while a phone should show a touchpad instead of arrows. */
    @Volatile var pointing = false
        protected set
    /** True while typed text has somewhere to go, so the phone offers its keyboard. */
    open val typing get() = false
    /** Kids mode closes every other screen. */
    protected open val allowedForKids = false
    /** Commands from a paired phone that only some screens understand. */
    open fun fromPhone(what: String, rest: String) {}
    open fun openAddress(text: String) { startActivity(Intent(this, BrowserActivity::class.java).putExtra("open", text)) }

    override fun onStop() { Remote.detach(this); super.onStop() }

    override fun onWindowFocusChanged(on: Boolean) {
        super.onWindowFocusChanged(on)
        if (on) window.insetsController?.apply {
            hide(android.view.WindowInsets.Type.systemBars())
            systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** Left and Right stay in their row; Android would otherwise jump to another part of the screen. */
    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
        val way = when (e.keyCode) {
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
            else -> 0
        }
        val from = currentFocus
        if (way != 0 && from != null && e.action == android.view.KeyEvent.ACTION_DOWN) {
            val to = from.focusSearch(way)
            val a = android.graphics.Rect(); val b = android.graphics.Rect()
            // A neighbour in the same strip may be scrolled out of sight.
            if (to != null && to !== from && to.parent === from.parent) return super.dispatchKeyEvent(e)
            if (to == null || !from.getGlobalVisibleRect(a) || !to.getGlobalVisibleRect(b) || a.top >= b.bottom || b.top >= a.bottom) return true
        }
        return super.dispatchKeyEvent(e)
    }

    fun say(message: String) {
        val n = note ?: text(this, "", 26, 500, INK).apply {
            background = rounded(WHITE, 34); gravity = Gravity.CENTER
            setPadding(Ui.px(36), Ui.px(18), Ui.px(36), Ui.px(18)); elevation = Ui.pxf(40f)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            stage.addView(this, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = Ui.px(40) })
            note = this
        }
        n.text = message; n.visibility = View.VISIBLE; n.bringToFront()
        n.removeCallbacks(hideNote); n.postDelayed(hideNote, 3000)
    }

    /** Opens the first of these that exists on this projector. */
    fun open(name: String, vararg choices: Intent?): Boolean {
        for (i in choices) if (i != null) try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
        } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
        say("$name is not available on this projector")
        return false
    }
}
