package dev.glasshome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.view.KeyEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout

/** The page below home: the selected suggestion large at the top, rows of pictures under it. */
class FeedView(context: Context, private val open: (Suggestion) -> Unit) : FrameLayout(context) {
    private inner class Line(val view: View, val cards: List<Card>) { var at = 0 }
    private val title = text(context, "", 44, 650).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.08f) }
    private val about = text(context, "", 26, 400, SOFT).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.25f) }
    private val large = Picture(context, 24)
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
    private val message = text(context, "", 30, 500, SOFT)
    private var lines = emptyList<Line>()
    private var row = 0
    private var generation = 0
    /** Row and card to return to after a title was opened. */
    private var place = 0 to 0

    init {
        clipChildren = false
        // Keeps text readable on any wallpaper.
        setBackgroundColor(0x8C06070C.toInt())
        val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        words.addView(title); words.addView(about, LinearLayout.LayoutParams(FILL, WRAP).apply { topMargin = Ui.px(16) })
        val window = FrameLayout(context).apply { clipChildren = true }
        window.addView(list, LayoutParams(FILL, WRAP))
        put(window, 0, 330, FILL, 390)
        put(words, 56, 56, 640, WRAP)
        put(large, 752, 40, 480, 270)
        put(message, 56, 56, 1100, WRAP)
    }

    fun note(s: String) { message.text = s }

    /** Apps that have a row here. */
    var sources = emptySet<String>()
        private set

    fun fill(rows: List<SuggestionRow>) {
        clear()
        sources = rows.map { it.pkg }.toSet()
        lines = rows.map { r ->
            val strip = LinearLayout(context).apply { clipChildren = false; clipToPadding = false; setPadding(Ui.px(56), Ui.px(12), Ui.px(56), Ui.px(12)) }
            val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; isFocusable = false; clipToPadding = false; clipChildren = false; addView(strip) }
            val cards = r.items.map { s -> Card(s).also { strip.addView(it, LinearLayout.LayoutParams(Ui.px(CARD_W), Ui.px(CARD_H)).apply { marginEnd = Ui.px(22) }) } }
            val block = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
            block.addView(text(context, r.name, 28, 600).apply { maxLines = 1; setPadding(Ui.px(56), Ui.px(8), Ui.px(56), 0) }, LinearLayout.LayoutParams(FILL, Ui.px(44)))
            block.addView(scroll)
            list.addView(block, LinearLayout.LayoutParams(FILL, Ui.px(LINE)))
            Line(block, cards)
        }
        // Taller than the window it slides in, so it needs its full height set.
        list.layoutParams = LayoutParams(FILL, Ui.px(LINE) * lines.size)
        message.text = ""
    }

    /** Also frees the pictures, so that films get the memory. */
    fun clear() {
        generation++
        if (lines.isNotEmpty()) place = row to lines[row].at
        lines = emptyList(); row = 0; sources = emptySet()
        list.removeAllViews(); list.animate().cancel(); list.translationY = 0f
        large.bitmap = null; title.text = ""; about.text = ""
    }

    /** Loads pictures that failed, for when the Wi-Fi comes back. */
    fun retry() { lines.getOrNull(row)?.let(::load); lines.getOrNull(row + 1)?.let(::load) }

    val isEmpty get() = lines.isEmpty()

    fun start() {
        val (r, card) = place
        place = 0 to 0
        lines.getOrNull(r)?.let { it.at = card.coerceAtMost(it.cards.size - 1) }
        if (!select(r)) select(0)
    }

    /** Returns false when there is no such row. */
    fun select(to: Int): Boolean {
        val l = lines.getOrNull(to) ?: return false
        row = to
        load(l); lines.getOrNull(to + 1)?.let(::load)
        lines.forEachIndexed { i, x -> if (i !in to - 1..to + 1) x.cards.forEach { it.drop() } }
        list.animate().translationY(-Ui.px(LINE).toFloat() * to).setDuration(280).setInterpolator(Ui.ease)
        lines.forEachIndexed { i, x -> x.view.animate().alpha(if (i < to) 0f else if (i == to) 1f else .55f).setDuration(200) }
        l.cards.getOrNull(l.at)?.requestFocus()
        return true
    }

    fun move(key: Int) = when (key) {
        KeyEvent.KEYCODE_DPAD_DOWN -> { select(row + 1); true }
        KeyEvent.KEYCODE_DPAD_UP -> select(row - 1)
        else -> false
    }

    /** Only the pictures on screen and one more, so rows appear sooner. */
    private fun load(l: Line) {
        for (i in l.at - 4..l.at + 5) l.cards.getOrNull(i)?.load()
    }

    private inner class Card(val item: Suggestion) : FrameLayout(context) {
        val image = Picture(context, 18).apply { progress = item.progress }
        @Volatile private var wanted = false
        fun load() {
            if (wanted) return
            wanted = true
            val mine = generation
            Suggestions.pictures.execute {
                if (mine != generation || !wanted) return@execute
                val b = Suggestions.picture(context.applicationContext, item.picture, Ui.px(480), Ui.px(270))
                post { if (mine != generation || !wanted || image.bitmap != null) b?.recycle() else { if (b == null) wanted = false; image.bitmap = b; if (isFocused) large.bitmap = b } }
            }
        }
        /** Gives the memory back; the picture stays in the cache on disk. */
        fun drop() { wanted = false; val b = image.bitmap ?: return; image.bitmap = null; if (large.bitmap !== b) b.recycle() }
        init {
            clipChildren = false; isFocusable = true; isClickable = true
            contentDescription = item.title
            addView(image, LayoutParams(FILL, FILL))
            setOnClickListener { open(item) }
            setOnFocusChangeListener { _, on ->
                image.ringed = on; animateGrow(if (on) 1.05f else 1f)
                if (on) {
                    lines.getOrNull(row)?.let { it.at = it.cards.indexOf(this); load(it) }
                    val strip = parent as View
                    (strip.parent as HorizontalScrollView).let { it.post { it.smoothScrollTo(left - Ui.px(56), 0) } }
                    title.text = item.title; about.text = item.about; large.bitmap = image.bitmap
                }
            }
        }
    }

    /** A rounded picture that can be ringed in white. */
    private class Picture(context: Context, private val radius: Int) : FrameLayout(context) {
        private val image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, Ui.pxf(radius.toFloat())) }
            setBackgroundColor(CHIP)
        }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = WHITE; strokeWidth = Ui.pxf(5f) }
        var bitmap: Bitmap? = null
            set(b) { field = b; image.setImageBitmap(b) }
        var ringed = false
            set(v) { field = v; invalidate() }
        /** How much was watched, 0 to 1. */
        var progress = 0f
        private val bar = Paint(Paint.ANTI_ALIAS_FLAG)

        init { clipChildren = false; addView(image, LayoutParams(FILL, FILL)) }

        override fun dispatchDraw(c: Canvas) {
            super.dispatchDraw(c)
            if (progress > 0) {
                val l = Ui.pxf(16f); val y = height - Ui.pxf(18f); val w = width - 2 * l; val h = Ui.pxf(6f)
                bar.color = 0x99000000.toInt(); c.drawRoundRect(l, y, l + w, y + h, h, h, bar)
                bar.color = WHITE; c.drawRoundRect(l, y, l + w * progress, y + h, h, h, bar)
            }
            if (ringed) { val g = Ui.pxf(4f); val r = Ui.pxf(radius.toFloat()) + g; c.drawRoundRect(-g, -g, width + g, height + g, r, r, ring) }
        }
    }

    private companion object { const val CARD_W = 288; const val CARD_H = 162; const val LINE = 244 }
}
