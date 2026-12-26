package dev.glasshome

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val DARK = 0xFF2A1B1B.toInt()
private val ONAM = intArrayOf(0xFFFF6A2C.toInt(), 0xFFFFC93C.toInt(), 0xFFC02A6A.toInt(), 0xFFFFF6EA.toInt())
private val FLAME = listOf(1f to 0xFFFF8A1F.toInt(), .68f to 0xFFFFC93C.toInt(), .36f to 0xFFFFF3C4.toInt())
private val BRIGHT = intArrayOf(0xFFFF4D6D.toInt(), 0xFFFFC93C.toInt(), 0xFF3DDC97.toInt(), 0xFF3FA9FF.toInt(), 0xFFB66DFF.toInt(), 0xFFFF8A3D.toInt())

/** Festival drawings. All are drawn by code, so a theme adds no pictures to the app and nothing is loaded. */
private class Pen {
    lateinit var c: Canvas
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val box = RectF()
    fun dot(x: Float, y: Float, r: Float, color: Int) { fill.color = color; c.drawCircle(x, y, r, fill) }
    fun oval(l: Float, t: Float, r: Float, b: Float, color: Int) { fill.color = color; box.set(l, t, r, b); c.drawOval(box, fill) }
    fun box(l: Float, t: Float, r: Float, b: Float, round: Float, color: Int) { fill.color = color; box.set(l, t, r, b); c.drawRoundRect(box, round, round, fill) }
    fun shape(color: Int, make: Path.() -> Unit) { path.rewind(); path.make(); fill.color = color; c.drawPath(path, fill) }
    fun line(color: Int, w: Float, make: Path.() -> Unit) { path.rewind(); path.make(); pen.color = color; pen.strokeWidth = w; c.drawPath(path, pen) }
    inline fun turned(deg: Float, x: Float, y: Float, draw: () -> Unit) { c.save(); c.rotate(deg, x, y); draw(); c.restore() }

    fun face(x: Float, y: Float, s: Float, color: Int = DARK) {
        dot(x - 11 * s, y, 3.4f * s, color); dot(x + 11 * s, y, 3.4f * s, color)
        line(color, 2.6f * s) { moveTo(x - 8 * s, y + 9 * s); quadTo(x, y + 17 * s, x + 8 * s, y + 9 * s) }
        dot(x - 19 * s, y + 8 * s, 4.5f * s, 0x55FF5A6E); dot(x + 19 * s, y + 8 * s, 4.5f * s, 0x55FF5A6E)
    }

    fun flame(x: Float, y: Float, s: Float, lean: Float) {
        dot(x, y - 14 * s, 26 * s, 0x22FFB52E)
        for ((k, col) in FLAME) shape(col) {
            val h = 34 * s * k; val w = 10 * s * k
            moveTo(x, y); cubicTo(x - w * 1.6f, y - h * .3f, x - w * .5f + lean, y - h * .7f, x + lean, y - h); cubicTo(x + w * .5f + lean, y - h * .7f, x + w * 1.6f, y - h * .3f, x, y); close()
        }
    }

    fun diya(x: Float, y: Float, s: Float, lit: Float, lean: Float = 0f) {
        if (lit > 0) flame(x, y - 12 * s, s * lit, lean * s)
        shape(0xFFC9622E.toInt()) { moveTo(x - 26 * s, y - 14 * s); quadTo(x - 20 * s, y + 6 * s, x, y + 6 * s); quadTo(x + 20 * s, y + 6 * s, x + 26 * s, y - 14 * s); quadTo(x, y - 6 * s, x - 26 * s, y - 14 * s); close() }
        line(0xFFFFC857.toInt(), 2.4f * s) { moveTo(x - 19 * s, y - 5 * s); quadTo(x, y + 4 * s, x + 19 * s, y - 5 * s) }
    }

    fun flower(x: Float, y: Float, r: Float, petals: Int, outer: Int, inner: Int) {
        for (i in 0 until petals) { val a = 2 * PI.toFloat() * i / petals; dot(x + cos(a) * r * .66f, y + sin(a) * r * .66f, r * .36f, outer) }
        dot(x, y, r * .6f, outer); dot(x, y, r * .38f, inner)
    }

    fun star(x: Float, y: Float, r: Float, color: Int) = shape(color) {
        for (i in 0 until 10) { val a = -PI.toFloat() / 2 + PI.toFloat() * i / 5; val k = if (i % 2 == 0) r else r * .56f; if (i == 0) moveTo(x + cos(a) * k, y + sin(a) * k) else lineTo(x + cos(a) * k, y + sin(a) * k) }
        close()
    }

    fun hat(x: Float, y: Float, s: Float, color: Int, stripe: Int) {
        shape(color) { moveTo(x - 22 * s, y); lineTo(x, y - 54 * s); lineTo(x + 22 * s, y); quadTo(x, y + 8 * s, x - 22 * s, y); close() }
        line(stripe, 5 * s) { moveTo(x - 15 * s, y - 15 * s); lineTo(x + 11 * s, y - 25 * s) }
        dot(x, y - 55 * s, 7 * s, stripe)
    }

    fun heart(x: Float, y: Float, s: Float, color: Int) = shape(color) {
        moveTo(x, y + 44 * s); cubicTo(x - 74 * s, y - 2 * s, x - 42 * s, y - 56 * s, x, y - 22 * s); cubicTo(x + 42 * s, y - 56 * s, x + 74 * s, y - 2 * s, x, y + 44 * s); close()
    }

    fun balloon(x: Float, y: Float, s: Float, color: Int, footX: Float, footY: Float) {
        line(0x99FFFFFF.toInt(), 1.8f) { moveTo(x, y + 32 * s); quadTo(x - 6 * s, (y + footY) / 2 + 10, footX, footY) }
        shape(color) { moveTo(x - 5 * s, y + 35 * s); lineTo(x, y + 27 * s); lineTo(x + 5 * s, y + 35 * s); close() }
        oval(x - 24 * s, y - 30 * s, x + 24 * s, y + 30 * s, color); oval(x - 15 * s, y - 22 * s, x - 5 * s, y - 6 * s, 0x66FFFFFF)
    }
}

/** A character of 200x200 units. It moves once when its button is selected, then stands still. */
class CharacterView(c: Context, private val festival: Festival, private val main: Boolean) : View(c) {
    private val pen = Pen()
    private var t = 0f // 0 at rest, runs to 1 during the movement.
    private var run: ValueAnimator? = null

    // Kept as one texture, so it costs next to nothing while the rest of home moves.
    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    fun greet() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        run?.cancel()
        run = ValueAnimator.ofFloat(0f, 1f).apply { duration = 1300; interpolator = null; addUpdateListener { t = it.animatedValue as Float; if (t >= 1f) t = 0f; invalidate() }; start() }
    }
    override fun onDetachedFromWindow() { run?.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        c.save(); c.scale(width / 200f, height / 200f); pen.c = c
        val swing = sin(t * 4 * PI.toFloat()) * (1 - t) // -1..1, fading out
        pen.run { if (main) first(swing) else second(swing) }
        c.restore()
    }

    private fun Pen.first(w: Float) = when (festival) {
        Festival.CHRISTMAS -> {
            turned(-w * 24, 146f, 122f) { line(RED, 24f) { moveTo(142f, 124f); lineTo(176f, 92f) }; dot(182f, 86f, 12f, WHITE) }
            shape(RED) { moveTo(62f, 104f); quadTo(38f, 150f, 42f, 194f); lineTo(158f, 194f); quadTo(162f, 150f, 138f, 104f); close() }
            line(RED, 24f) { moveTo(60f, 124f); lineTo(38f, 158f) }; dot(35f, 164f, 12f, WHITE)
            box(40f, 184f, 160f, 199f, 7f, WHITE); box(44f, 154f, 156f, 167f, 2f, DARK); box(88f, 150f, 112f, 171f, 4f, GOLD); box(94f, 156f, 106f, 165f, 2f, DARK)
            dot(100f, 76f, 37f, SKIN)
            shape(WHITE) { moveTo(62f, 78f); quadTo(58f, 134f, 100f, 142f); quadTo(142f, 134f, 138f, 78f); quadTo(120f, 94f, 100f, 90f); quadTo(80f, 94f, 62f, 78f); close() }
            face(100f, 72f, 1f); dot(100f, 82f, 6f, 0xFFF08A7A.toInt())
            shape(WHITE) { moveTo(100f, 88f); quadTo(82f, 84f, 74f, 97f); quadTo(90f, 103f, 100f, 94f); quadTo(110f, 103f, 126f, 97f); quadTo(118f, 84f, 100f, 88f); close() }
            shape(RED) { moveTo(60f, 58f); quadTo(74f, 14f, 112f, 14f); quadTo(146f, 16f, 154f, 48f); quadTo(136f, 34f, 132f, 40f); lineTo(140f, 58f); close() }
            box(56f, 48f, 144f, 65f, 9f, WHITE); dot(155f, 52f, 10f, WHITE)
        }
        Festival.ANNIVERSARY -> {
            c.translate(0f, -abs(w) * 8)
            turned(-10f - w * 6, 66f, 120f) { heart(68f, 104f, 1.25f, 0xFFFF5A7A.toInt()); face(68f, 98f, 1f) }
            turned(10f + w * 6, 140f, 130f) { heart(138f, 128f, 1.08f, 0xFFFF8FB5.toInt()); face(138f, 122f, .9f) }
            heart(108f, 34f, .3f, 0xFFFFC2D8.toInt()); heart(30f, 40f, .22f, 0xFFFF8FB5.toInt())
        }
        Festival.EID_FITR, Festival.EID_ADHA -> {
            dot(100f, 96f, 84f + abs(w) * 8, 0x1FFFE9A8)
            shape(0xFF2F8F7A.toInt()) { moveTo(20f, 196f); lineTo(20f, 146f); lineTo(58f, 146f); quadTo(56f, 118f, 100f, 96f); quadTo(144f, 118f, 142f, 146f); lineTo(180f, 146f); lineTo(180f, 196f); close() }
            box(26f, 88f, 40f, 148f, 3f, 0xFF3FAE95.toInt()); box(160f, 88f, 174f, 148f, 3f, 0xFF3FAE95.toInt()); shape(GOLD) { moveTo(24f, 90f); lineTo(33f, 66f); lineTo(42f, 90f); close(); moveTo(158f, 90f); lineTo(167f, 66f); lineTo(176f, 90f); close() }
            shape(0xFFFFE9A8.toInt()) { moveTo(84f, 196f); lineTo(84f, 166f); quadTo(86f, 150f, 100f, 144f); quadTo(114f, 150f, 116f, 166f); lineTo(116f, 196f); close() }
            for (x in listOf(48f, 152f)) shape(0xFFFFE9A8.toInt()) { moveTo(x - 9, 182f); lineTo(x - 9, 168f); quadTo(x, 156f, x + 9, 168f); lineTo(x + 9, 182f); close() }
            line(GOLD, 3.4f) { moveTo(100f, 98f); lineTo(100f, 84f) }
            turned(w * 10, 100f, 44f) { shape(0xFFFFE066.toInt()) { moveTo(104f, 4f); cubicTo(58f, 10f, 58f, 78f, 106f, 82f); cubicTo(78f, 66f, 78f, 22f, 104f, 4f); close() }; star(116f, 42f, 13f, 0xFFFFE066.toInt()) }
        }
        Festival.EASTER -> {
            c.translate(0f, -abs(w) * 9)
            for (side in listOf(-1, 1)) turned(side * (9f + w * 7), 100f, 84f) { oval(100f + side * 21 - 14, 2f, 100f + side * 21 + 14, 88f, 0xFFF4EDE6.toInt()); oval(100f + side * 21 - 7, 16f, 100f + side * 21 + 7, 76f, 0xFFFFB7C9.toInt()) }
            dot(100f, 98f, 41f, 0xFFF4EDE6.toInt()); face(100f, 92f, 1.15f); oval(95f, 98f, 105f, 105f, 0xFFFF8FA3.toInt())
            shape(0xFF7CC8F5.toInt()) { moveTo(34f, 138f); for (i in 0 until 6) { lineTo(45f + i * 22, 122f); lineTo(56f + i * 22, 138f) }; quadTo(166f, 196f, 100f, 196f); quadTo(34f, 196f, 34f, 138f); close() }
            line(0xFFFFE066.toInt(), 6f) { moveTo(42f, 164f); for (i in 0 until 6) quadTo(52f + i * 20, if (i % 2 == 0) 152f else 176f, 61f + i * 19, 164f) }; dot(72f, 182f, 5f, 0xFFFF8FB5.toInt()); dot(100f, 186f, 5f, 0xFFFF8FB5.toInt()); dot(128f, 182f, 5f, 0xFFFF8FB5.toInt())
        }
        Festival.ONAM -> turned(w * 20, 100f, 100f) {
            // A flower carpet.
            flower(100f, 100f, 98f, 20, 0xFF2FA35E.toInt(), 0xFF2FA35E.toInt()); flower(100f, 100f, 84f, 16, 0xFFFF6A2C.toInt(), 0xFFFF6A2C.toInt()); flower(100f, 100f, 69f, 14, GOLD, GOLD)
            flower(100f, 100f, 54f, 12, 0xFFC02A6A.toInt(), 0xFFC02A6A.toInt()); dot(100f, 100f, 34f, 0xFFFFF6EA.toInt()); turned(-w * 20, 100f, 100f) { face(100f, 95f, 1.1f) }
        }
        Festival.BAISAKHI -> turned(w * 8, 100f, 110f) {
            line(0xFFD7263D.toInt(), 6f) { moveTo(34f, 74f); quadTo(100f, -22f, 166f, 74f) }
            shape(0xFFB5592C.toInt()) { moveTo(40f, 62f); quadTo(100f, 36f, 160f, 62f); lineTo(160f, 158f); quadTo(100f, 184f, 40f, 158f); close() }
            for (i in 0 until 5) line(0xFFFFE3A1.toInt(), 3f) { moveTo(44f + i * 24, 58f - (if (i in 1..3) 7f else 0f)); lineTo(56f + i * 24, 166f - (if (i == 0 || i == 4) 6f else 0f)) }
            oval(24f, 56f, 62f, 164f, 0xFFFFF1D0.toInt()); oval(138f, 56f, 176f, 164f, 0xFFFFF1D0.toInt()); oval(33f, 82f, 53f, 138f, 0xFFE3C48A.toInt()); oval(147f, 82f, 167f, 138f, 0xFFE3C48A.toInt())
            dot(100f, 110f, 30f, 0xFFFFD35C.toInt()); face(100f, 106f, 1f)
            line(0xFF8A4B1E.toInt(), 6f) { moveTo(6f, 176f - w * 24); lineTo(38f, 134f); moveTo(194f, 176f + w * 24); lineTo(162f, 134f) }
            for (i in 0..2) dot(76f + i * 24, 188f, 6f, BRIGHT[i])
        }
        Festival.NEW_YEAR, Festival.SPECIAL -> turned(w * 9, 100f, 180f) {
            line(GOLD, 7f) { moveTo(88f, 160f); lineTo(82f, 192f); moveTo(112f, 160f); lineTo(118f, 192f) }
            star(100f, 110f, 74f, 0xFFFFB52E.toInt()); star(100f, 110f, 62f, 0xFFFFD35C.toInt()); face(100f, 108f, 1.25f)
            hat(100f, 54f, .95f, 0xFF7A5CFF.toInt(), 0xFFFF6FA5.toInt())
            line(0xFFFF6FA5.toInt(), 7f) { moveTo(150f, 98f); lineTo(172f + w * 12, 80f - w * 10) }
        }
        Festival.SANKRANTI -> turned(w * 12, 100f, 90f) {
            line(0xCCFFFFFF.toInt(), 2.2f) { moveTo(100f, 84f); quadTo(150f, 150f, 112f, 198f) }
            shape(0xFFFF4D9D.toInt()) { moveTo(100f, 6f); lineTo(172f, 84f); lineTo(100f, 84f); close() }; shape(GOLD) { moveTo(100f, 6f); lineTo(28f, 84f); lineTo(100f, 84f); close() }
            shape(0xFF3FA9FF.toInt()) { moveTo(28f, 84f); lineTo(100f, 162f); lineTo(100f, 84f); close() }; shape(0xFF3DDC97.toInt()) { moveTo(172f, 84f); lineTo(100f, 162f); lineTo(100f, 84f); close() }
            dot(100f, 84f, 31f, 0xFFFFF6EA.toInt()); face(100f, 80f, 1f)
            for (i in 0..2) { val y = 172f + i * 10; shape(BRIGHT[i]) { moveTo(120f - i, y); lineTo(110f - i, y - 6); lineTo(110f - i, y + 6); close(); moveTo(120f - i, y); lineTo(130f - i, y - 6); lineTo(130f - i, y + 6); close() } }
        }
        Festival.SHIVARATRI -> {
            dot(100f, 92f, 78f + abs(w) * 10, 0x223FA9FF)
            shape(0xFF4B6FA8.toInt()) { moveTo(4f, 196f); lineTo(62f, 104f); lineTo(100f, 142f); lineTo(136f, 92f); lineTo(196f, 196f); close() }
            shape(0xFFEAF2FF.toInt()) { moveTo(62f, 104f); lineTo(40f, 139f); lineTo(56f, 132f); lineTo(68f, 142f); lineTo(80f, 122f); close(); moveTo(136f, 92f); lineTo(113f, 124f); lineTo(128f, 120f); lineTo(142f, 134f); lineTo(156f, 126f); close() }
            line(GOLD, 7f) { moveTo(100f, 196f); lineTo(100f, 22f); moveTo(70f, 34f); quadTo(68f, 76f, 100f, 76f); quadTo(132f, 76f, 130f, 34f) }
            for (x in listOf(70f, 100f, 130f)) shape(GOLD) { val y = if (x == 100f) 6f else 20f; moveTo(x, y); lineTo(x + 8, y + 20); lineTo(x - 8, y + 20); close() }
            turned(w * 10, 100f, 96f) { shape(0xFFD7263D.toInt()) { moveTo(82f, 84f); lineTo(118f, 110f); lineTo(118f, 84f); lineTo(82f, 110f); close() }; line(0xFFFFE3A1.toInt(), 4f) { moveTo(82f, 84f); lineTo(82f, 110f); moveTo(118f, 84f); lineTo(118f, 110f) } }
            shape(0xFFFFF6D8.toInt()) { moveTo(166f, 14f); cubicTo(138f, 22f, 140f, 58f, 172f, 60f); cubicTo(154f, 50f, 152f, 28f, 166f, 14f); close() }
        }
        Festival.UGADI -> turned(w * 5, 100f, 190f) {
            for (i in 0..4) turned(-56f + i * 28, 100f, 86f) { shape(if (i % 2 == 0) 0xFF2FA35E.toInt() else 0xFF3DBB6E.toInt()) { moveTo(100f, 88f); quadTo(76f, 52f, 100f, 12f); quadTo(124f, 52f, 100f, 88f); close() } }
            dot(100f, 58f, 27f, 0xFF8A5A34.toInt()); shape(0xFF6E4526.toInt()) { moveTo(88f, 36f); lineTo(100f, 12f); lineTo(112f, 36f); close() }; dot(100f, 58f, 5f, 0xFFD7263D.toInt())
            box(62f, 78f, 138f, 92f, 7f, GOLD); shape(0xFFE2A32E.toInt()) { moveTo(70f, 90f); quadTo(24f, 112f, 34f, 152f); quadTo(46f, 194f, 100f, 194f); quadTo(154f, 194f, 166f, 152f); quadTo(176f, 112f, 130f, 90f); close() }
            line(0xFFD7263D.toInt(), 5f) { moveTo(36f, 160f); quadTo(100f, 186f, 164f, 160f) }; face(100f, 126f, 1.35f)
        }
        Festival.RAM_NAVAMI -> {
            // Bow, arrow and lotus stand for Rama.
            dot(100f, 92f, 76f + abs(w) * 12, 0x26FFC93C)
            line(0xFF8A4B1E.toInt(), 13f) { moveTo(70f, 12f); cubicTo(180f, 30f, 180f, 154f, 70f, 172f) }; line(GOLD, 5f) { moveTo(70f, 12f); cubicTo(180f, 30f, 180f, 154f, 70f, 172f) }
            line(0xFFFFF1D0.toInt(), 2.4f) { moveTo(70f, 12f); lineTo(52f - w * 6, 92f); lineTo(70f, 172f) }
            line(0xFFFFE3A1.toInt(), 5f) { moveTo(48f, 92f); lineTo(172f, 92f) }; shape(GOLD) { moveTo(194f, 92f); lineTo(168f, 80f); lineTo(168f, 104f); close() }
            shape(0xFFFF8A3D.toInt()) { moveTo(30f, 78f); lineTo(58f, 86f); lineTo(58f, 98f); lineTo(30f, 106f); lineTo(42f, 92f); close() }
            for (i in listOf(-2, 2, -1, 1, 0)) turned(i * 26f, 100f, 192f) { shape(if (i % 2 == 0) 0xFFFF8FB5.toInt() else 0xFFFF6FA0.toInt()) { moveTo(100f, 194f); quadTo(82f, 168f, 100f, 142f); quadTo(118f, 168f, 100f, 194f); close() } }
        }
        Festival.JANMASHTAMI -> {
            dot(100f, 76f, 66f + abs(w) * 10, 0x33FFD97A)
            shape(GOLD) { moveTo(50f, 196f); quadTo(48f, 150f, 74f, 138f); lineTo(126f, 138f); quadTo(152f, 150f, 150f, 196f); close() }
            shape(BLUE) { moveTo(72f, 140f); quadTo(100f, 176f, 128f, 140f); close() }; line(0xFFD7263D.toInt(), 5f) { moveTo(70f, 138f); quadTo(100f, 178f, 130f, 138f) }
            dot(100f, 82f, 43f, 0xFF22304F.toInt()); dot(62f, 104f, 13f, 0xFF22304F.toInt()); dot(138f, 104f, 13f, 0xFF22304F.toInt()); dot(100f, 92f, 38f, BLUE)
            turned(16f + w * 10, 122f, 48f) { shape(0xFF1FA37A.toInt()) { moveTo(122f, 54f); quadTo(98f, 26f, 122f, -4f); quadTo(146f, 26f, 122f, 54f); close() }; oval(111f, 10f, 133f, 36f, GOLD); oval(115f, 15f, 129f, 32f, 0xFF2C5BD8.toInt()); dot(122f, 25f, 4f, DARK) }
            shape(GOLD) { moveTo(62f, 72f); quadTo(100f, 38f, 138f, 72f); quadTo(100f, 54f, 62f, 72f); close() }; dot(100f, 56f, 6f, 0xFFD7263D.toInt())
            line(0xFFFFF1D0.toInt(), 4f) { moveTo(100f, 66f); lineTo(100f, 78f) }; face(100f, 92f, 1.1f)
            turned(-10f + w * 5, 120f, 134f) { line(0xFFD98A3D.toInt(), 9f) { moveTo(74f, 134f); lineTo(182f, 134f) }; for (i in 0..4) dot(110f + i * 14, 134f, 2.4f, DARK) }
            dot(104f, 138f, 9f, BLUE); dot(146f, 132f, 9f, BLUE)
        }
        Festival.NAVRATRI -> {
            dot(100f, 84f, 78f + abs(w) * 12, 0x2EFF8A3D); dot(100f, 84f, 64f + abs(w) * 8, 0x33FFC93C)
            shape(0xFFC81E3A.toInt()) { moveTo(36f, 196f); quadTo(26f, 90f, 100f, 40f); quadTo(174f, 90f, 164f, 196f); close() }; line(GOLD, 5f) { moveTo(38f, 194f); quadTo(30f, 94f, 100f, 44f); quadTo(170f, 94f, 162f, 194f) }
            shape(0xFF22161C.toInt()) { moveTo(56f, 142f); quadTo(48f, 58f, 100f, 56f); quadTo(152f, 58f, 144f, 142f); close() }
            oval(62f, 62f, 138f, 156f, 0xFFF7C08A.toInt())
            shape(GOLD) { moveTo(58f, 72f); lineTo(50f, 34f); lineTo(76f, 50f); lineTo(100f, 8f); lineTo(124f, 50f); lineTo(150f, 34f); lineTo(142f, 72f); quadTo(100f, 54f, 58f, 72f); close() }; dot(100f, 44f, 8f, 0xFFD7263D.toInt()); dot(74f, 58f, 4.5f, 0xFF3DDC97.toInt()); dot(126f, 58f, 4.5f, 0xFF3DDC97.toInt())
            for (x in listOf(81f, 119f)) { shape(WHITE) { moveTo(x - 13, 104f); quadTo(x, 92f, x + 13, 104f); quadTo(x, 114f, x - 13, 104f); close() }; dot(x, 104f, 5f, DARK); line(DARK, 2.6f) { moveTo(x - 13, 104f); quadTo(x, 92f, x + 13, 104f); moveTo(x - 12, 91f); quadTo(x, 83f, x + 12, 90f) } }
            oval(96f, 76f, 104f, 94f, 0xFFD7263D.toInt()); line(0xFFD7263D.toInt(), 4.5f) { moveTo(88f, 134f); quadTo(100f, 143f, 112f, 134f) }
            dot(113f, 119f, 3.4f, GOLD); dot(58f, 126f, 7f, GOLD); dot(142f, 126f, 7f, GOLD); line(GOLD, 6f) { moveTo(68f, 162f); quadTo(100f, 190f, 132f, 162f) }
        }
        Festival.DUSSEHRA -> turned(w * 4, 100f, 196f) {
            box(62f, 128f, 138f, 198f, 14f, 0xFF7A3FC4.toInt()); line(GOLD, 6f) { moveTo(64f, 150f); lineTo(136f, 150f); moveTo(100f, 130f); lineTo(100f, 196f) }
            // Ten heads: five on one side, four on the other.
            for (i in listOf(-5, -4, 4, -3, 3, -2, 2, -1, 1)) { val x = 102f + i * 18.5f; val y = 90f + abs(i) * 5; dot(x, y, 14f, if (i % 2 == 0) 0xFFE08A4A.toInt() else 0xFFCB7335.toInt()); dot(x - 4.5f, y - 1, 2f, DARK); dot(x + 4.5f, y - 1, 2f, DARK); line(DARK, 2.4f) { moveTo(x - 6, y + 7); lineTo(x + 6, y + 7) }; shape(GOLD) { moveTo(x - 11, y - 9); lineTo(x, y - 30); lineTo(x + 11, y - 9); close() } }
            dot(100f, 90f, 33f, 0xFFF0A05E.toInt()); face(100f, 82f, 1.05f); line(DARK, 6f) { moveTo(74f, 97f); quadTo(88f, 90f, 100f, 96f); quadTo(112f, 90f, 126f, 97f) }
            shape(GOLD) { moveTo(68f, 66f); lineTo(72f, 30f); lineTo(100f, 4f); lineTo(128f, 30f); lineTo(132f, 66f); quadTo(100f, 54f, 68f, 66f); close() }; dot(100f, 40f, 8f, 0xFFD7263D.toInt())
        }
        Festival.HOLI -> turned(w * 6, 100f, 190f) {
            for ((i, p) in SPLASH.withIndex()) dot(p[0], p[1] - abs(w) * 14, p[2], BRIGHT[i % 6])
            oval(56f, 66f, 144f, 92f, 0xFF7C3B1E.toInt())
            shape(0xFFB5592C.toInt()) { moveTo(58f, 80f); quadTo(16f, 112f, 34f, 156f); quadTo(48f, 194f, 100f, 194f); quadTo(152f, 194f, 166f, 156f); quadTo(184f, 112f, 142f, 80f); quadTo(100f, 96f, 58f, 80f); close() }
            shape(0xFFFF4D9D.toInt()) { moveTo(62f, 79f); quadTo(78f, 48f, 100f, 58f); quadTo(124f, 44f, 138f, 79f); quadTo(100f, 94f, 62f, 79f); close() }
            for (i in 0..5) dot(46f + i * 21.6f, 158f + (if (i in 1..4) 9f else 0f), 5f, BRIGHT[i]); face(100f, 122f, 1.35f)
        }
        Festival.RAKSHA_BANDHAN -> turned(w * 14, 100f, 100f) {
            line(0xFFD7263D.toInt(), 8f) { moveTo(0f, 118f); quadTo(50f, 84f, 100f, 100f); quadTo(150f, 116f, 200f, 84f) }
            line(GOLD, 3f) { moveTo(0f, 112f); quadTo(50f, 78f, 100f, 100f); quadTo(150f, 122f, 200f, 90f) }
            flower(100f, 100f, 74f, 14, 0xFFD7263D.toInt(), GOLD); flower(100f, 100f, 58f, 12, GOLD, 0xFFFF8A3D.toInt()); dot(100f, 100f, 31f, 0xFFFFE3A1.toInt()); face(100f, 95f, 1f)
        }
        Festival.GANESH -> {
            // Drawn with care: a glow instead of a joke movement.
            dot(100f, 72f, 70f + abs(w) * 12, 0x33FFC93C); dot(100f, 72f, 56f + abs(w) * 8, 0x44FFD97A)
            shape(0xFFE8622C.toInt()) { moveTo(44f, 194f); quadTo(36f, 160f, 62f, 146f); lineTo(138f, 146f); quadTo(164f, 160f, 156f, 194f); close() }
            oval(56f, 108f, 144f, 188f, PEACH); line(GOLD, 5f) { moveTo(68f, 122f); quadTo(100f, 164f, 132f, 122f) }
            line(PEACH, 17f) { moveTo(62f, 128f); lineTo(38f, 150f); moveTo(138f, 128f); lineTo(162f, 112f) }; dot(166f, 104f, 12f, PEACH)
            dot(36f, 144f, 10f, 0xFFFFF1D0.toInt()); shape(0xFFFFF1D0.toInt()) { moveTo(27f, 142f); lineTo(36f, 126f); lineTo(45f, 142f); close() }
            shape(PEACH) { moveTo(70f, 66f); quadTo(18f, 44f, 22f, 86f); quadTo(28f, 120f, 72f, 100f); close(); moveTo(130f, 66f); quadTo(182f, 44f, 178f, 86f); quadTo(172f, 120f, 128f, 100f); close() }
            shape(0xFFF08F7A.toInt()) { moveTo(66f, 72f); quadTo(32f, 58f, 33f, 86f); quadTo(38f, 106f, 68f, 94f); close(); moveTo(134f, 72f); quadTo(168f, 58f, 167f, 86f); quadTo(162f, 106f, 132f, 94f); close() }
            oval(62f, 46f, 138f, 118f, PEACH)
            line(0xFFF3AE86.toInt(), 23f) { moveTo(100f, 96f); quadTo(104f, 134f, 86f, 144f); quadTo(70f, 150f, 68f, 136f) }
            line(PEACH, 19f) { moveTo(100f, 94f); quadTo(104f, 132f, 86f, 143f); quadTo(71f, 149f, 68f, 137f) }
            line(WHITE, 7f) { moveTo(120f, 106f); lineTo(129f, 116f); moveTo(80f, 106f); lineTo(75f, 111f) }
            dot(82f, 82f, 4.4f, DARK); dot(118f, 82f, 4.4f, DARK); line(DARK, 2.4f) { moveTo(74f, 74f); quadTo(82f, 69f, 90f, 74f); moveTo(110f, 74f); quadTo(118f, 69f, 126f, 74f) }
            line(0xFFD7263D.toInt(), 5f) { moveTo(100f, 60f); lineTo(100f, 74f) }
            shape(GOLD) { moveTo(66f, 56f); lineTo(60f, 26f); lineTo(80f, 38f); lineTo(100f, 6f); lineTo(120f, 38f); lineTo(140f, 26f); lineTo(134f, 56f); quadTo(100f, 44f, 66f, 56f); close() }
            dot(100f, 34f, 7f, 0xFFD7263D.toInt()); dot(78f, 44f, 4f, 0xFF3DDC97.toInt()); dot(122f, 44f, 4f, 0xFF3DDC97.toInt())
        }
        Festival.DIWALI -> { dot(100f, 84f, 74f + abs(w) * 14, 0x1FFFB52E); diya(100f, 172f, 3.3f, 1f + abs(w) * .1f, w * 7); face(100f, 158f, 1.1f, 0xFF4A1C0A.toInt()) }
        Festival.HALLOWEEN -> {
            c.translate(0f, -abs(w) * 12)
            shape(0xFFF1F2FA.toInt()) {
                moveTo(42f, 188f); lineTo(42f, 92f); quadTo(44f, 26f, 100f, 26f); quadTo(156f, 26f, 158f, 92f); lineTo(158f, 188f)
                quadTo(144f, 168f, 129f, 186f); quadTo(114f, 202f, 100f, 184f); quadTo(86f, 202f, 71f, 186f); quadTo(56f, 168f, 42f, 188f); close()
            }
            line(0xFFF1F2FA.toInt(), 22f) { moveTo(48f, 116f); lineTo(24f, 100f - w * 20); moveTo(152f, 116f); lineTo(176f, 100f + w * 20) }
            oval(74f, 72f, 90f, 96f, DARK); oval(110f, 72f, 126f, 96f, DARK); oval(90f, 106f, 110f, 128f, DARK); dot(64f, 104f, 8f, 0x66FF8FA3); dot(136f, 104f, 8f, 0x66FF8FA3)
        }
        Festival.BIRTHDAY -> {
            oval(14f, 176f, 186f, 198f, 0x66FFFFFF)
            box(28f, 116f, 172f, 188f, 12f, 0xFFFF8FB5.toInt()); box(50f, 70f, 150f, 122f, 11f, 0xFFFFC2D8.toInt())
            shape(0xFFFFF6EA.toInt()) { moveTo(28f, 128f); quadTo(28f, 112f, 42f, 112f); lineTo(158f, 112f); quadTo(172f, 112f, 172f, 128f); for (i in 0..5) { val x = 172f - i * 24; quadTo(x - 12, 152f, x - 24, 128f) }; close() }
            shape(0xFFFFF6EA.toInt()) { moveTo(50f, 82f); quadTo(50f, 66f, 62f, 66f); lineTo(138f, 66f); quadTo(150f, 66f, 150f, 82f); for (i in 0..3) { val x = 150f - i * 25; quadTo(x - 12, 102f, x - 25, 82f) }; close() }
            for (i in 0..2) { box(70f + i * 26, 40f, 78f + i * 26, 68f, 3f, BRIGHT[i + 2]); flame(74f + i * 26, 40f, .72f, w * 8) }
            face(100f, 156f, 1.15f)
        }
    }

    private fun Pen.second(w: Float) = when (festival) {
        Festival.CHRISTMAS -> turned(w * 6, 100f, 190f) {
            box(88f, 168f, 112f, 196f, 3f, 0xFF7C4A2A.toInt())
            for ((i, y) in listOf(176f, 132f, 92f).withIndex()) { val h = 74f - i * 13; shape(if (i == 1) 0xFF23935A.toInt() else 0xFF1C7D4C.toInt()) { moveTo(100f, y - h - 4); lineTo(100f + h, y); quadTo(100f, y + 14, 100f - h, y); close() } }
            for ((i, p) in BAUBLES.withIndex()) dot(p[0], p[1], 6.5f, BRIGHT[i % 6]); star(100f, 24f, 19f, GOLD)
        }
        Festival.ANNIVERSARY -> turned(w * 7, 100f, 190f) {
            line(0xFF2FA35E.toInt(), 6f) { moveTo(100f, 176f); lineTo(58f, 82f); moveTo(100f, 176f); lineTo(100f, 60f); moveTo(100f, 176f); lineTo(142f, 82f) }
            flower(56f, 74f, 27f, 8, 0xFFFF8FB5.toInt(), GOLD); flower(144f, 74f, 27f, 8, 0xFFB66DFF.toInt(), GOLD); flower(78f, 104f, 24f, 8, 0xFFFFF6EA.toInt(), GOLD); flower(124f, 104f, 24f, 8, 0xFFFF6A7F.toInt(), GOLD); flower(100f, 50f, 30f, 9, 0xFFFF4D6D.toInt(), 0xFFFFD35C.toInt())
            shape(0xFFF6E3C5.toInt()) { moveTo(58f, 118f); quadTo(100f, 142f, 142f, 118f); lineTo(112f, 196f); lineTo(88f, 196f); close() }; box(80f, 152f, 120f, 163f, 5f, 0xFFFF5A7A.toInt())
        }
        Festival.EID_FITR, Festival.EID_ADHA -> turned(w * 12, 100f, 0f) {
            line(GOLD, 3f) { moveTo(100f, 0f); lineTo(100f, 30f) }; dot(100f, 104f, 74f, 0x26FFC93C); dot(100f, 34f, 7f, GOLD)
            shape(GOLD) { moveTo(100f, 34f); quadTo(142f, 50f, 144f, 74f); lineTo(56f, 74f); quadTo(58f, 50f, 100f, 34f); close(); moveTo(58f, 148f); lineTo(142f, 148f); lineTo(128f, 172f); lineTo(72f, 172f); close() }
            box(60f, 74f, 140f, 148f, 6f, 0xFF1F7F6C.toInt()); shape(0xFFFFE9A8.toInt()) { moveTo(76f, 142f); lineTo(76f, 104f); quadTo(80f, 84f, 100f, 80f); quadTo(120f, 84f, 124f, 104f); lineTo(124f, 142f); close() }
            flame(100f, 136f, 1f + abs(w) * .15f, w * 6); line(GOLD, 3.4f) { moveTo(100f, 172f); lineTo(100f, 196f) }
        }
        Festival.EASTER -> {
            val up = -abs(w) * 8
            line(0xFFB98149.toInt(), 8f) { moveTo(36f, 130f); quadTo(100f, -44f, 164f, 130f) }
            for ((i, p) in EGGS.withIndex()) turned(p[2], p[0], p[1]) { oval(p[0] - 21, p[1] - 29 + up, p[0] + 21, p[1] + 25 + up, BRIGHT[i]); line(0xB3FFFFFF.toInt(), 4f) { moveTo(p[0] - 17, p[1] + up); quadTo(p[0] - 6, p[1] - 9 + up, p[0], p[1] + up); quadTo(p[0] + 8, p[1] + 8 + up, p[0] + 17, p[1] + up) } }
            shape(0xFFD39A5C.toInt()) { moveTo(22f, 126f); lineTo(178f, 126f); quadTo(170f, 190f, 144f, 194f); lineTo(56f, 194f); quadTo(30f, 190f, 22f, 126f); close() }
            line(0xFFB98149.toInt(), 4f) { moveTo(28f, 146f); lineTo(172f, 146f); moveTo(34f, 166f); lineTo(166f, 166f); for (i in 0..4) { moveTo(50f + i * 25, 130f); lineTo(56f + i * 22, 190f) } }; box(18f, 118f, 182f, 134f, 8f, 0xFFE8B97C.toInt())
        }
        Festival.ONAM -> turned(w * 5, 100f, 170f) {
            // A snake boat with a parasol.
            line(GOLD, 4f) { moveTo(100f, 142f); lineTo(100f, 50f) }; shape(0xFFD7263D.toInt()) { moveTo(58f, 76f); quadTo(100f, 22f, 142f, 76f); quadTo(100f, 64f, 58f, 76f); close() }; for (i in 0..6) dot(61f + i * 13, 77f - 4 * sin(i * PI.toFloat() / 6), 4f, GOLD)
            for (i in 0..5) if (i != 3) { val x = 40f + i * 22; dot(x, 118f, 8f, 0xFF9A5B34.toInt()); box(x - 8, 126f, x + 8, 146f, 4f, WHITE); line(0xFFE3C48A.toInt(), 3f) { moveTo(x + 2, 132f); lineTo(x - 12 - w * 8, 178f) } }
            shape(0xFF5A3420.toInt()) { moveTo(4f, 138f); lineTo(156f, 142f); quadTo(180f, 128f, 184f, 58f); quadTo(204f, 150f, 164f, 170f); lineTo(28f, 170f); quadTo(12f, 158f, 4f, 138f); close() }
            line(GOLD, 4f) { moveTo(20f, 152f); lineTo(160f, 154f) }; dot(186f, 62f, 6f, GOLD); line(0xFF3FA9FF.toInt(), 6f) { moveTo(4f, 184f); for (i in 0..5) quadTo(20f + i * 32, if (i % 2 == 0) 176f else 192f, 36f + i * 32, 184f) }
        }
        Festival.BAISAKHI -> turned(w * 6, 100f, 190f) {
            for (i in -2..2) turned(i * 17f, 100f, 176f) { line(0xFFD9A441.toInt(), 5f) { moveTo(100f, 190f); lineTo(100f, 52f) }
                for (k in 0..4) { oval(86f, 24f + k * 14, 99f, 44f + k * 14, 0xFFFFD35C.toInt()); oval(101f, 24f + k * 14, 114f, 44f + k * 14, 0xFFF2B632.toInt()) }; oval(94f, 10f, 106f, 32f, 0xFFFFD35C.toInt()) }
            box(76f, 142f, 124f, 158f, 7f, 0xFFD7263D.toInt())
        }
        Festival.NEW_YEAR, Festival.SPECIAL, Festival.BIRTHDAY -> {
            c.translate(0f, -abs(w) * 8)
            balloon(58f + w * 5, 74f, 1.25f, BRIGHT[3], 100f, 196f); balloon(144f + w * 5, 82f, 1.2f, BRIGHT[1], 100f, 196f); balloon(100f + w * 7, 48f, 1.35f, BRIGHT[0], 100f, 196f)
        }
        Festival.SANKRANTI -> {
            line(0xFF3DBB6E.toInt(), 11f) { moveTo(36f, 196f); lineTo(22f, 22f); moveTo(164f, 196f); lineTo(178f, 22f) }
            line(0xFF2FA35E.toInt(), 5f) { moveTo(22f, 24f); quadTo(44f, 6f, 60f, 26f); moveTo(178f, 24f); quadTo(156f, 6f, 140f, 26f) }
            for (i in 0..4) dot(72f + i * 14, 78f - (if (i % 2 == 0) 0f else 9f) - abs(w) * 8, 14f, 0xFFFFF6EA.toInt())
            box(54f, 82f, 146f, 98f, 7f, 0xFFD97A45.toInt()); shape(0xFFB5592C.toInt()) { moveTo(62f, 96f); quadTo(34f, 120f, 42f, 160f); quadTo(54f, 194f, 100f, 194f); quadTo(146f, 194f, 158f, 160f); quadTo(166f, 120f, 138f, 96f); close() }
            line(0xFFFFE3A1.toInt(), 4f) { moveTo(44f, 150f); lineTo(60f, 136f); lineTo(76f, 150f); lineTo(92f, 136f); lineTo(108f, 150f); lineTo(124f, 136f); lineTo(140f, 150f); lineTo(156f, 136f) }
        }
        Festival.SHIVARATRI -> turned(w * 22, 100f, 100f) {
            shape(0xFFB5592C.toInt()) { moveTo(44f, 40f); lineTo(156f, 40f); lineTo(112f, 100f); lineTo(156f, 160f); lineTo(44f, 160f); lineTo(88f, 100f); close() }
            line(0xFFFFE3A1.toInt(), 3f) { moveTo(56f, 42f); lineTo(144f, 158f); moveTo(144f, 42f); lineTo(56f, 158f) }
            oval(40f, 28f, 160f, 54f, 0xFFFFF1D0.toInt()); oval(40f, 146f, 160f, 172f, 0xFFFFF1D0.toInt()); box(82f, 92f, 118f, 108f, 5f, 0xFFD7263D.toInt())
            line(0xFFD7263D.toInt(), 3.4f) { moveTo(116f, 100f); quadTo(150f, 92f, 172f, 112f) }; dot(174f, 114f, 7f, GOLD)
        }
        Festival.UGADI -> turned(w * 5, 100f, 196f) {
            line(0xFF9A6A3A.toInt(), 8f) { moveTo(100f, 198f); lineTo(100f, 40f) }
            shape(0xFFD6D9E2.toInt()) { moveTo(82f, 46f); lineTo(76f, 14f); quadTo(100f, 0f, 124f, 14f); lineTo(118f, 46f); close() }
            shape(0xFFFF8A3D.toInt()) { moveTo(100f, 46f); lineTo(64f, 58f); quadTo(52f, 110f, 66f, 156f); lineTo(82f, 144f); lineTo(100f, 158f); lineTo(118f, 144f); lineTo(134f, 156f); quadTo(148f, 110f, 136f, 58f); close() }
            line(GOLD, 5f) { moveTo(61f, 128f); quadTo(100f, 142f, 139f, 128f); moveTo(80f, 54f); lineTo(76f, 134f); moveTo(120f, 54f); lineTo(124f, 134f) }
            for (i in 0..6) dot(70f + i * 10, 54f + 14 * sin(i * PI.toFloat() / 6), 6.5f, if (i % 2 == 0) GOLD else 0xFFFF5A3D.toInt())
        }
        Festival.RAM_NAVAMI -> turned(w * 10, 100f, 20f) {
            line(GOLD, 6f) { moveTo(100f, 8f); lineTo(100f, 40f) }; dot(100f, 10f, 9f, GOLD); dot(100f, 168f, 13f, 0xFFB9801F.toInt())
            shape(0xFFE8B23A.toInt()) { moveTo(76f, 48f); quadTo(100f, 22f, 124f, 48f); quadTo(132f, 116f, 164f, 150f); lineTo(36f, 150f); quadTo(68f, 116f, 76f, 48f); close() }
            box(30f, 144f, 170f, 160f, 8f, GOLD); line(0xFFFFE9A8.toInt(), 5f) { moveTo(88f, 58f); quadTo(82f, 108f, 62f, 134f) }; line(0xFFD7263D.toInt(), 5f) { moveTo(66f, 112f); lineTo(134f, 112f) }
        }
        Festival.JANMASHTAMI -> turned(w * 7, 100f, 4f) {
            line(0xFFD8B98A.toInt(), 3.4f) { moveTo(100f, 4f); lineTo(52f, 80f); moveTo(100f, 4f); lineTo(148f, 80f) }
            dot(76f, 74f, 17f, 0xFFFFFBF0.toInt()); dot(100f, 66f, 21f, 0xFFFFFBF0.toInt()); dot(125f, 74f, 17f, 0xFFFFFBF0.toInt())
            box(48f, 76f, 152f, 94f, 8f, 0xFFD97A45.toInt()); shape(0xFFB5592C.toInt()) { moveTo(58f, 92f); quadTo(24f, 118f, 34f, 156f); quadTo(48f, 194f, 100f, 194f); quadTo(152f, 194f, 166f, 156f); quadTo(176f, 118f, 142f, 92f); close() }
            shape(0xFFFFFBF0.toInt()) { moveTo(66f, 90f); quadTo(68f, 126f, 78f, 122f); quadTo(86f, 118f, 86f, 104f); quadTo(92f, 144f, 102f, 138f); quadTo(110f, 132f, 108f, 90f); close() }
            for (i in 0..4) dot(56f + i * 22, 164f + (if (i in 1..3) 6f else 0f), 5f, BRIGHT[i])
        }
        Festival.NAVRATRI -> {
            for (side in listOf(-1, 1)) turned(side * (32f - w * 14), 100f, 120f) {
                box(91f, 14f, 109f, 186f, 9f, if (side < 0) 0xFFFF4D6D.toInt() else 0xFF3DDC97.toInt())
                for (i in 0..4) box(91f, 34f + i * 30, 109f, 42f + i * 30, 0f, GOLD)
                line(BRIGHT[4], 5f) { moveTo(100f, 184f); lineTo(90f, 199f); moveTo(100f, 184f); lineTo(110f, 199f) }
            }
            star(100f, 34f - abs(w) * 8, 12f + abs(w) * 8, 0xFFFFF3C4.toInt())
        }
        Festival.DUSSEHRA -> {
            line(0xFF8A4B1E.toInt(), 13f) { moveTo(58f, 14f); cubicTo(170f, 34f, 170f, 166f, 58f, 186f) }; line(GOLD, 5f) { moveTo(58f, 14f); cubicTo(170f, 34f, 170f, 166f, 58f, 186f) }
            line(0xFFFFF1D0.toInt(), 2.6f) { moveTo(58f, 14f); lineTo(42f - w * 8, 100f); lineTo(58f, 186f) }
            line(0xFFFFE3A1.toInt(), 6f) { moveTo(36f, 100f); lineTo(168f, 100f) }; shape(0xFFFF8A3D.toInt()) { moveTo(192f, 100f); lineTo(162f, 86f); lineTo(162f, 114f); close() }
        }
        Festival.HOLI -> turned(-24f + w * 8, 100f, 120f) {
            for (i in 0..5) dot(172f + i % 3 * 13, 96f + i * 9 - abs(w) * 10, 8f - i % 3 * 1.6f, BRIGHT[i])
            box(20f, 108f, 48f, 132f, 5f, 0xFFFF8A3D.toInt()); box(38f, 114f, 70f, 126f, 3f, 0xFFD9DEE8.toInt())
            box(62f, 98f, 142f, 142f, 11f, 0xFF3FA9FF.toInt()); box(74f, 98f, 86f, 142f, 0f, GOLD); box(118f, 98f, 130f, 142f, 0f, 0xFFFF4D9D.toInt())
            shape(0xFF3DDC97.toInt()) { moveTo(140f, 106f); lineTo(166f, 115f); lineTo(166f, 125f); lineTo(140f, 134f); close() }
        }
        Festival.RAKSHA_BANDHAN, Festival.GANESH -> {
            val top = -abs(w) * 9
            if (festival == Festival.GANESH) for (p in SWEETS) { shape(0xFFFFF1D0.toInt()) { moveTo(p[0] - 25, p[1] + 14 + top); quadTo(p[0] - 24, p[1] - 8 + top, p[0], p[1] - 32 + top); quadTo(p[0] + 24, p[1] - 8 + top, p[0] + 25, p[1] + 14 + top); quadTo(p[0], p[1] + 28 + top, p[0] - 25, p[1] + 14 + top); close() }
                line(0xFFE3C48A.toInt(), 2.4f) { moveTo(p[0], p[1] - 28 + top); lineTo(p[0], p[1] + 14 + top); moveTo(p[0] - 3, p[1] - 22 + top); quadTo(p[0] - 14, p[1] - 4 + top, p[0] - 13, p[1] + 12 + top); moveTo(p[0] + 3, p[1] - 22 + top); quadTo(p[0] + 14, p[1] - 4 + top, p[0] + 13, p[1] + 12 + top) } }
            else for (p in SWEETS) { dot(p[0], p[1] + top, 24f, 0xFFF2A93B.toInt()); dot(p[0] - 7, p[1] - 8 + top, 4f, 0xFFFFD27D.toInt()); dot(p[0] + 8, p[1] - 2 + top, 3f, 0xFFD9822B.toInt()); dot(p[0] - 2, p[1] + 9 + top, 3f, 0xFFD9822B.toInt()) }
            shape(0xFFE2B13C.toInt()) { moveTo(18f, 160f); lineTo(182f, 160f); quadTo(172f, 188f, 140f, 188f); lineTo(60f, 188f); quadTo(28f, 188f, 18f, 160f); close() }
            line(0xFFFFE3A1.toInt(), 4f) { moveTo(18f, 161f); lineTo(182f, 161f) }
        }
        Festival.DIWALI -> turned(w * 12, 100f, 0f) {
            line(GOLD, 3f) { moveTo(100f, 0f); lineTo(100f, 34f) }
            dot(100f, 84f, 66f, 0x26FFB52E)
            shape(0xFFE8622C.toInt()) { moveTo(100f, 28f); lineTo(148f, 56f); lineTo(148f, 108f); lineTo(100f, 136f); lineTo(52f, 108f); lineTo(52f, 56f); close() }
            shape(GOLD) { moveTo(100f, 42f); lineTo(134f, 82f); lineTo(100f, 122f); lineTo(66f, 82f); close() }
            shape(0xFFFFF3C4.toInt()) { moveTo(100f, 60f); lineTo(118f, 82f); lineTo(100f, 104f); lineTo(82f, 82f); close() }
            for (i in 0..4) line(BRIGHT[i], 5f) { val x = 70f + i * 15; moveTo(x, 130f - abs(i - 2) * 4); quadTo(x + 5 + w * 6, 158f, x + w * 10, 190f - abs(i - 2) * 5) }
        }
        Festival.HALLOWEEN -> turned(w * 8, 100f, 190f) {
            line(0xFF4E8A3A.toInt(), 13f) { moveTo(100f, 66f); quadTo(98f, 46f, 114f, 38f) }
            oval(12f, 62f, 96f, 190f, 0xFFE56A17.toInt()); oval(104f, 62f, 188f, 190f, 0xFFE56A17.toInt()); oval(48f, 56f, 152f, 194f, 0xFFFF8628.toInt())
            shape(YELLOW) { moveTo(54f, 114f); lineTo(70f, 88f); lineTo(86f, 114f); close(); moveTo(114f, 114f); lineTo(130f, 88f); lineTo(146f, 114f); close() }
            shape(YELLOW) { moveTo(46f, 134f); quadTo(100f, 152f, 154f, 134f); quadTo(140f, 176f, 100f, 176f); quadTo(60f, 176f, 46f, 134f); close() }
            box(82f, 138f, 96f, 154f, 1f, 0xFFFF8628.toInt()); box(108f, 162f, 122f, 176f, 1f, 0xFFFF8628.toInt())
        }
    }

    private companion object {
        val EGGS = arrayOf(floatArrayOf(56f, 104f, -18f), floatArrayOf(144f, 104f, 18f), floatArrayOf(84f, 92f, -6f), floatArrayOf(116f, 92f, 8f), floatArrayOf(100f, 110f, 0f))
        const val RED = 0xFFD62839.toInt(); const val GOLD = 0xFFFFC93C.toInt(); const val YELLOW = 0xFFFFE066.toInt()
        const val SKIN = 0xFFFFD3B0.toInt(); const val PEACH = 0xFFF9BC94.toInt(); const val BLUE = 0xFF6FA8F0.toInt()
        val SPLASH = arrayOf(floatArrayOf(28f, 56f, 13f), floatArrayOf(58f, 30f, 9f), floatArrayOf(98f, 20f, 12f), floatArrayOf(140f, 32f, 10f), floatArrayOf(172f, 58f, 14f), floatArrayOf(118f, 40f, 6f), floatArrayOf(76f, 48f, 6f), floatArrayOf(14f, 90f, 7f), floatArrayOf(188f, 94f, 7f))
        val BAUBLES = arrayOf(floatArrayOf(72f, 166f), floatArrayOf(108f, 160f), floatArrayOf(138f, 170f), floatArrayOf(84f, 122f), floatArrayOf(122f, 126f), floatArrayOf(98f, 84f))
        val SWEETS = arrayOf(floatArrayOf(60f, 140f), floatArrayOf(140f, 140f), floatArrayOf(100f, 138f), floatArrayOf(80f, 104f), floatArrayOf(120f, 104f), floatArrayOf(100f, 72f))
    }
}

/** Decoration along the top edge of the app row, and the small hat on the clock. Appears from left to right. */
class TrimView(c: Context, private val festival: Festival, private val hat: Boolean) : View(c) {
    private val pen = Pen()
    private var grown = 1f
    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    fun appear() {
        if (hat || !ValueAnimator.areAnimatorsEnabled()) return
        ValueAnimator.ofFloat(0f, 1f).apply { duration = 2400; addUpdateListener { grown = it.animatedValue as Float; invalidate() }; start() }
    }

    override fun onDraw(c: Canvas) {
        val k = Ui.pxf(1f); c.save(); c.scale(k, k); pen.c = c
        val w = width / k
        pen.run { if (hat) topper() else edge(w) }
        c.restore()
    }

    /** 70x70. */
    private fun Pen.topper() = turned(-16f, 35f, 50f) {
        when (festival) {
            Festival.CHRISTMAS -> {
                shape(0xFFD62839.toInt()) { moveTo(12f, 50f); quadTo(20f, 14f, 42f, 14f); quadTo(60f, 16f, 64f, 40f); quadTo(54f, 30f, 52f, 34f); lineTo(56f, 50f); close() }
                box(9f, 45f, 60f, 56f, 5f, WHITE); dot(64f, 42f, 6f, WHITE)
            }
            Festival.HALLOWEEN -> {
                shape(0xFF6B4BA8.toInt()) { moveTo(18f, 50f); quadTo(30f, 30f, 28f, 6f); quadTo(46f, 24f, 52f, 50f); close() }
                box(20f, 40f, 51f, 47f, 2f, 0xFFFF8628.toInt()); oval(4f, 45f, 66f, 57f, 0xFF7E5BC4.toInt())
            }
            Festival.ANNIVERSARY -> heart(32f, 36f, .42f, 0xFFFF5A7A.toInt())
            Festival.EID_FITR, Festival.EID_ADHA -> { shape(0xFFFFE066.toInt()) { moveTo(34f, 10f); cubicTo(6f, 18f, 8f, 58f, 42f, 58f); cubicTo(22f, 48f, 20f, 26f, 34f, 10f); close() }; star(46f, 32f, 9f, 0xFFFFE066.toInt()) }
            Festival.EASTER -> { oval(14f, 6f, 28f, 48f, 0xFFF4EDE6.toInt()); oval(36f, 6f, 50f, 48f, 0xFFF4EDE6.toInt()); oval(18f, 14f, 24f, 42f, 0xFFFFB7C9.toInt()); oval(40f, 14f, 46f, 42f, 0xFFFFB7C9.toInt()) }
            Festival.NEW_YEAR, Festival.SPECIAL, Festival.BIRTHDAY -> hat(35f, 54f, .82f, 0xFF7A5CFF.toInt(), 0xFFFFC93C.toInt())
            Festival.JANMASHTAMI -> { shape(0xFF1FA37A.toInt()) { moveTo(34f, 58f); quadTo(12f, 34f, 34f, 6f); quadTo(56f, 34f, 34f, 58f); close() }; oval(24f, 18f, 44f, 42f, 0xFFFFC93C.toInt()); oval(28f, 23f, 40f, 38f, 0xFF2C5BD8.toInt()) }
            Festival.SHIVARATRI -> shape(0xFFFFF6D8.toInt()) { moveTo(34f, 14f); cubicTo(6f, 24f, 10f, 58f, 42f, 58f); cubicTo(24f, 48f, 22f, 28f, 34f, 14f); close() }
            Festival.DIWALI -> turned(16f, 35f, 50f) { diya(35f, 50f, .8f, 1f) }
            Festival.HOLI -> { dot(24f, 40f, 11f, BRIGHT[0]); dot(40f, 32f, 9f, BRIGHT[1]); dot(50f, 46f, 7f, BRIGHT[3]); dot(12f, 26f, 4f, BRIGHT[2]); dot(56f, 24f, 4f, BRIGHT[4]) }
            else -> flower(30f, 40f, 19f, 10, 0xFFFF9A1F.toInt(), 0xFFFFD35C.toInt())
        }
    }

    /** [w]x48; the panel's edge is at 30. */
    private fun Pen.edge(w: Float) {
        val n = (w / 56).toInt(); val step = w / n; val shown = grown * n
        when (festival) {
            Festival.DIWALI -> for (i in 0 until n) diya(step * (i + .5f), 28f, .62f, (shown - i).coerceIn(0f, 1f))
            Festival.CHRISTMAS -> {
                c.save(); c.clipRect(0f, 0f, w * grown, 48f)
                shape(0xFFF2F6FF.toInt()) { moveTo(26f, 34f); quadTo(30f, 24f, 48f, 25f); for (i in 1 until n) quadTo(step * i + 8, if (i % 2 == 0) 20f else 25f, step * (i + .6f), 26f); quadTo(w - 28, 24f, w - 26, 34f)
                    for (i in n - 1 downTo 1) quadTo(step * (i + .5f), if (i % 3 == 0) 49f else 40f, step * i, 33f); close() }
                c.restore()
            }
            Festival.ANNIVERSARY -> { line(0xB3FFFFFF.toInt(), 1.8f) { moveTo(24f, 24f); lineTo(24f + (w - 48) * grown, 24f) }; for (i in 0 until n) if (i < shown) heart(step * (i + .5f), 32f, .24f, if (i % 2 == 0) 0xFFFF5A7A.toInt() else 0xFFFFB3C9.toInt()) }
            Festival.EID_FITR, Festival.EID_ADHA -> { line(0x99FFE9A8.toInt(), 1.8f) { moveTo(24f, 18f); lineTo(24f + (w - 48) * grown, 18f) }
                for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); if (i % 2 == 0) star(x, 32f, 9f, 0xFFFFE066.toInt()) else shape(0xFFFFE9A8.toInt()) { moveTo(x + 4, 20f); cubicTo(x - 14, 22f, x - 14, 44f, x + 6, 44f); cubicTo(x - 5, 39f, x - 5, 25f, x + 4, 20f); close() } } }
            Festival.EASTER -> for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); oval(x - 10, 6f, x + 10, 32f, BRIGHT[i % 6]); line(0xB3FFFFFF.toInt(), 2.4f) { moveTo(x - 8, 20f); lineTo(x - 3, 16f); lineTo(x + 2, 21f); lineTo(x + 8, 17f) } }
            Festival.ONAM -> for (i in 0 until n) if (i < shown) flower(step * (i + .5f), 28f, if (i % 2 == 0) 15f else 11f, 9, ONAM[i % 4], if (i % 4 == 1) 0xFFFF6A2C.toInt() else 0xFFFFD35C.toInt())
            Festival.BAISAKHI -> for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); if (i % 2 == 0) shape(BRIGHT[i / 2 % 6]) { moveTo(x, 16f); lineTo(x + 14, 30f); lineTo(x, 44f); lineTo(x - 14, 30f); close() } else for (k in -1..1) { oval(x + k * 11 - 6, 22f, x + k * 11 + 1, 38f, 0xFFFFD35C.toInt()); oval(x + k * 11, 22f, x + k * 11 + 7, 38f, 0xFFF2B632.toInt()) } }
            Festival.NEW_YEAR, Festival.SPECIAL, Festival.BIRTHDAY, Festival.HALLOWEEN -> {
                line(0xB3FFFFFF.toInt(), 1.8f) { moveTo(24f, 22f); lineTo(24f + (w - 48) * grown, 22f) }
                for (i in 0 until n) if (i < shown) { val x = step * (i + .5f)
                    if (festival == Festival.HALLOWEEN && i % 2 == 0) { dot(x, 34f, 10f, 0xFFFF8628.toInt()); box(x - 1.5f, 20f, x + 1.5f, 26f, 1f, 0xFF4E8A3A.toInt()); dot(x - 3.5f, 33f, 1.7f, DARK); dot(x + 3.5f, 33f, 1.7f, DARK) }
                    else shape(if (festival == Festival.HALLOWEEN) 0xFF7E5BC4.toInt() else BRIGHT[i % 6]) { moveTo(x - 14, 22f); lineTo(x + 14, 22f); lineTo(x, 43f); close() } }
            }
            Festival.HOLI -> for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); val col = BRIGHT[i % 6]; oval(x - 22, 21f, x + 20, 36f, col); dot(x - 8, 36f, 6f, col); dot(x + 9, 35f, 4.5f, col); dot(x + 22, 17f, 3f, col); dot(x + 4, 12f, 2.4f, col) }
            Festival.RAKSHA_BANDHAN -> {
                line(0xFFD7263D.toInt(), 5f) { moveTo(24f, 29f); lineTo(24f + (w - 48) * grown, 29f) }; line(0xFFFFC93C.toInt(), 1.6f) { moveTo(24f, 27f); lineTo(24f + (w - 48) * grown, 27f) }
                for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); if (i % 3 == 1) flower(x, 29f, 14f, 9, 0xFFFFC93C.toInt(), 0xFFD7263D.toInt()) else dot(x, 29f, 6f, 0xFFFFC93C.toInt()) }
            }
            Festival.SANKRANTI -> { line(0xB3FFFFFF.toInt(), 1.8f) { moveTo(24f, 22f); lineTo(24f + (w - 48) * grown, 22f) }
                for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); val y = 32f; shape(BRIGHT[i % 6]) { moveTo(x, y - 14); lineTo(x + 12, y); lineTo(x, y + 14); lineTo(x - 12, y); close() }; line(0x99FFFFFF.toInt(), 1.4f) { moveTo(x, y - 14); lineTo(x, y + 14); moveTo(x - 12, y); lineTo(x + 12, y) } } }
            Festival.SHIVARATRI -> { val m = (w / 26).toInt(); line(0xFFD7263D.toInt(), 2f) { moveTo(26f, 30f); lineTo(26f + (w - 52) * grown, 30f) }; for (i in 1 until m) if (i < grown * m) { val x = w * i / m; dot(x, 30f, 8.5f, 0xFF8A4B2A.toInt()); line(0xFFB97A4A.toInt(), 1.6f) { moveTo(x - 3, 24f); quadTo(x + 2, 30f, x - 3, 36f) } } }
            Festival.UGADI, Festival.RAM_NAVAMI -> { line(0xFFFFC93C.toInt(), 3f) { moveTo(24f, 24f); lineTo(24f + (w - 48) * grown, 24f) }
                for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); if (i % 2 == 0) shape(0xFF2FA35E.toInt()) { moveTo(x, 22f); quadTo(x - 12, 32f, x, 48f); quadTo(x + 12, 32f, x, 22f); close() } else flower(x, 27f, 12f, 9, 0xFFFF9A1F.toInt(), 0xFFFFD35C.toInt()) } }
            Festival.JANMASHTAMI -> for (i in 0 until n) if (i < shown) { val x = step * (i + .5f); if (i % 2 == 0) { oval(x - 11, 13f, x + 11, 45f, 0xFF1FA37A.toInt()); oval(x - 7, 18f, x + 7, 36f, 0xFFFFC93C.toInt()); oval(x - 4.5f, 21f, x + 4.5f, 33f, 0xFF2C5BD8.toInt()) } else dot(x, 30f, 6f, 0xFFFFC93C.toInt()) }
            Festival.GANESH, Festival.NAVRATRI, Festival.DUSSEHRA -> { val m = (w / 22).toInt(); for (i in 1 until m) if (i < grown * m) dot(w * i / m, 29f + 5 * sin(i * PI.toFloat() / 4), 9f, if (i % 4 == 0) 0xFFFFF1D0.toInt() else if (i % 2 == 0) 0xFFFF9A1F.toInt() else 0xFFFFC93C.toInt()) }
        }
    }
}

/** Five seconds of movement over home, then it removes itself. */
class ShowView(c: Context, private val festival: Festival, private val done: () -> Unit) : View(c) {
    private val pen = Pen()
    private val start = SystemClock.uptimeMillis()
    private val count = when (festival) { Festival.CHRISTMAS -> 55; Festival.HALLOWEEN -> 5; Festival.HOLI -> 42; Festival.NEW_YEAR, Festival.DIWALI, Festival.DUSSEHRA -> 6 * 18; else -> 48 }
    private val r = FloatArray(count * 4) { Random.nextFloat() }
    private val gold = intArrayOf(0xFFC93C, 0xFFE9A8, 0xFF8A1F)

    override fun onDraw(c: Canvas) {
        val s = (SystemClock.uptimeMillis() - start) / 1000f
        if (s >= LENGTH) { post(done); return }
        val k = width / 1280f; c.save(); c.scale(k, k); pen.c = c
        pen.run { frame(s, ((LENGTH - s) / .9f).coerceAtMost(1f)) }
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun shade(color: Int, a: Float) = (color and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    private fun Pen.frame(s: Float, fade: Float) {
        when (festival) {
            Festival.NEW_YEAR, Festival.DIWALI, Festival.DUSSEHRA -> for (b in 0 until 6) {
                val age = s - b * .62f; if (age < 0) continue
                val x = 150 + 980 * ((b * .37f + r[b]) % 1f); val top = 90 + 230 * r[b + 6]
                if (age < .5f) { val y = 720 - (720 - top) * (1 - (1 - age * 2) * (1 - age * 2)); dot(x, y, 4f, shade(0xFFF3C4, .9f)); dot(x, y + 14, 2.6f, shade(0xFFC93C, .5f)); continue }
                val q = age - .5f; if (q > 1.5f) continue
                val reach = 190 * (1 - Math.exp((-q * 2.6f).toDouble()).toFloat()); val a = 1 - q / 1.5f
                for (i in 0 until 18) { val ang = 2 * PI.toFloat() * i / 18; val d = reach * (.72f + .28f * r[b * 18 + i])
                    dot(x + cos(ang) * d, top + sin(ang) * d + 60 * q * q, 5.2f * a + 1, shade(if (festival != Festival.NEW_YEAR) gold[i % 3] else BRIGHT[(b + i % 2) % 6], a)) }
            }
            Festival.HOLI -> for (i in 0 until count) {
                val age = s - (i % 6) * .55f; if (age < 0 || age > 2.4f) continue
                val a = 1 - age / 2.4f; val ang = r[i * 4] * 6.283f; val d = (60 + 200 * r[i * 4 + 1]) * (1 - (1 - age / 2.4f) * (1 - age / 2.4f))
                val x = 140 + (i % 6) * 200f; val y = if (i % 2 == 0) 260f else 430f
                dot(x + cos(ang) * d, y + sin(ang) * d * .8f, (14 + 34 * r[i * 4 + 2]) * (.5f + age * .3f), shade(BRIGHT[i % 6], a * .5f))
            }
            Festival.HALLOWEEN -> for (i in 0 until count) {
                val q = (s - i * .35f) / 3.4f; if (q < 0 || q > 1) continue
                val x = if (i % 2 == 0) -80 + 1440 * q else 1360 - 1440 * q; val y = 120 + 420 * r[i] + 46 * sin(q * 9 + i); val f = sin(s * 17 + i) * 15; val z = .8f + r[i + 5] * .7f
                shape(shade(0x9B7BE0, .95f)) { moveTo(x, y + 7 * z); quadTo(x - 20 * z, y + 2, x - 46 * z, y - f * z); quadTo(x - 26 * z, y - 12 * z - f * .4f, x - 8 * z, y - 6 * z); lineTo(x - 6 * z, y - 15 * z); lineTo(x, y - 8 * z); lineTo(x + 6 * z, y - 15 * z); lineTo(x + 8 * z, y - 6 * z)
                    quadTo(x + 26 * z, y - 12 * z - f * .4f, x + 46 * z, y - f * z); quadTo(x + 20 * z, y + 2, x, y + 7 * z); close() }
            }
            else -> for (i in 0 until count) {
                val speed = if (festival == Festival.CHRISTMAS) 105 + 90 * r[i * 4] else 150 + 120 * r[i * 4]
                val y = -40 - 420 * r[i * 4 + 1] + speed * s * 1.25f; if (y < -20) continue
                val x = 1280 * r[i * 4 + 2] + 26 * sin(s * 1.7f + i)
                when (festival) {
                    Festival.CHRISTMAS -> dot(x, y, 2.6f + 4 * r[i * 4 + 3], shade(0xFFFFFF, .88f * fade))
                    // Kites rise.
                    Festival.SANKRANTI -> if (i < 14) { val u = 720 - y; shape(shade(BRIGHT[i % 6], .95f * fade)) { moveTo(x, u - 24); lineTo(x + 19, u); lineTo(x, u + 24); lineTo(x - 19, u); close() }; line(shade(0xFFFFFF, .6f * fade), 1.6f) { moveTo(x, u + 24); quadTo(x + 14, u + 46, x, u + 70) } }
                    Festival.ANNIVERSARY -> heart(x, y, .12f + .14f * r[i * 4 + 3], shade(if (i % 2 == 0) 0xFF5A7A else 0xFFB3C9, fade))
                    Festival.EID_FITR, Festival.EID_ADHA -> star(x, y, 4 + 7 * r[i * 4 + 3], shade(0xFFE066, fade * (.6f + .4f * sin(s * 6 + i))))
                    Festival.BIRTHDAY, Festival.SPECIAL, Festival.EASTER -> turned(s * 220 * (r[i * 4 + 3] - .3f) + i * 30, x, y) { box(x - 7, y - 4, x + 7, y + 4, 1f, shade(BRIGHT[i % 6], fade)) }
                    else -> turned(s * 90 * (r[i * 4 + 3] - .5f) + i * 40, x, y) { oval(x - 9, y - 5, x + 9, y + 5, shade(if (i % 3 == 0) 0xFF5A7A else if (i % 3 == 1) 0xFFA62B else 0xFFD35C, fade)) }
                }
            }
        }
    }

    private companion object { const val LENGTH = 5f }
}

/** A round photo of the person whose day it is. */
class PhotoView(c: Context, picture: android.graphics.Bitmap, size: Int) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = android.graphics.BitmapShader(picture, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(size.toFloat() / picture.width, size.toFloat() / picture.height) }) }
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = WHITE; strokeWidth = Ui.pxf(5f) }
    override fun onDraw(c: Canvas) { val h = width / 2f; c.drawCircle(h, h, h - ring.strokeWidth / 2, paint); c.drawCircle(h, h, h - ring.strokeWidth / 2, ring) }
}
