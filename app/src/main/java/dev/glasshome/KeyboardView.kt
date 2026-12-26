package dev.glasshome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.KeyEvent
import kotlin.math.abs

/**
 * A keyboard made for a remote. It never takes focus, so the page or address field being
 * typed into keeps it; the browser passes key presses in through [press].
 */
class KeyboardView(context: Context) : GlassView(context, 34) {
    var onText: (String) -> Unit = {}
    var onDelete: () -> Unit = {}
    var onEnter: () -> Unit = {}

    /** For typing a name: capitals after a space, and no web keys. */
    var names = false
    /** Not the browser: an apostrophe instead of ".com", and Next instead of Go. */
    var plain = false
    /** For passwords: a key that shows or hides what was typed takes the place of the apostrophe, which is also under #+=. */
    var onReveal: ((Boolean) -> Unit)? = null
    private var revealed = false
    private val fourth get() = if (onReveal != null) (if (revealed) "Hide" else "Show") else if (plain) "'" else ".com"
    private var symbols = false
    private var shift = false
    private var row = 1
    private var col = 0
    private val key = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = Ui.pxf(28f) }

    private fun keys(s: String) = s.map { it.toString() }
    private fun rows(): List<List<String>> = (if (symbols)
        listOf(keys("1234567890"), keys("@#&_-+()/*"), keys("\"':;!?%=~$"), keys(",.<>[]{}\\|"))
    else listOf(keys("1234567890"), keys("qwertyuiop"), keys("asdfghjkl-"), keys("zxcvbnm./:")).map { r -> if (shift) r.map { it.uppercase() } else r }) +
        listOf(listOf(if (symbols) "abc" else "#+=", "Shift", "Space", fourth, "Delete", if (plain) "Next" else "Go"))
    private val last = floatArrayOf(1.4f, 1.6f, 3f, 1.2f, 1.6f, 1.2f)

    /** Left edge and width of a key, in tenths of the row. */
    private fun span(r: Int, c: Int) = if (r < 4) c.toFloat() to 1f else last.take(c).sum() to last[c]

    fun reset(capital: Boolean = false, start: Int = 1) { symbols = false; shift = capital; row = start; col = 0; invalidate() }

    /** Returns false for keys the keyboard does not use. */
    fun press(code: Int): Boolean {
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> col = (col - 1 + rows()[row].size) % rows()[row].size
            KeyEvent.KEYCODE_DPAD_RIGHT -> col = (col + 1) % rows()[row].size
            KeyEvent.KEYCODE_DPAD_UP -> move((row + 4) % 5)
            KeyEvent.KEYCODE_DPAD_DOWN -> move((row + 1) % 5)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> type(rows()[row][col])
            else -> return false
        }
        invalidate()
        return true
    }

    private fun move(to: Int) {
        val (x, w) = span(row, col); val mid = x + w / 2
        row = to
        col = rows()[to].indices.minByOrNull { val (a, b) = span(to, it); abs(a + b / 2 - mid) } ?: 0
    }

    private fun type(k: String) {
        if (row < 4) { onText(k); if (shift) shift = false; return }
        when (col) {
            0 -> { symbols = !symbols; shift = false }
            1 -> { shift = !shift; symbols = false }
            2 -> { onText(" "); if (names) shift = true }
            3 -> onReveal?.let { revealed = !revealed; it(revealed) } ?: onText(fourth)
            4 -> onDelete()
            5 -> onEnter()
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val pad = Ui.pxf(20f); val gap = Ui.pxf(4f)
        val u = (width - 2 * pad) / 10; val h = (height - 2 * pad) / 5; val r = Ui.pxf(14f)
        rows().forEachIndexed { y, line -> line.forEachIndexed { x, k ->
            val (a, w) = span(y, x); val on = y == row && x == col
            val l = pad + a * u; val t = pad + y * h
            key.color = if (on || (k == "Shift" && shift)) WHITE else 0x1FFFFFFF
            c.drawRoundRect(l + gap, t + gap, l + w * u - gap, t + h - gap, r, r, key)
            ink.color = if (key.color == WHITE) INK else WHITE
            ink.typeface = Ui.face(if (on) 650 else 500)
            c.drawText(k, l + w * u / 2, t + h / 2 - (ink.ascent() + ink.descent()) / 2, ink)
        } }
    }
}
