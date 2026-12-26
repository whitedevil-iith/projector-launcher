package dev.glasshome

/**
 * QR codes in two sizes: a small one for the phone remote's address (29x29, medium error correction, 42 bytes) and
 * a larger one for Wi-Fi details (41x41, low error correction, 134 bytes). Two fixed sizes need no library.
 */
object Qr {
    private class Size(val side: Int, val data: Int, val check: Int, val blocks: Int, val format: String)
    private val small = Size(29, 44, 26, 1, "101010000010010")
    private val large = Size(41, 68, 18, 2, "111011111000100")
    const val MAX = 134

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray()
        require(bytes.size <= MAX) { "Too long" }
        val z = if (bytes.size <= 42) small else large
        val room = z.data * z.blocks
        val bits = ArrayList<Boolean>()
        fun add(v: Int, n: Int) { for (i in n - 1 downTo 0) bits.add(v shr i and 1 == 1) }
        add(4, 4); add(bytes.size, 8); bytes.forEach { add(it.toInt() and 255, 8) }
        repeat(minOf(4, room * 8 - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)
        var pad = 0xEC
        while (bits.size < room * 8) { add(pad, 8); pad = pad xor (0xEC xor 0x11) }
        val data = IntArray(room) { i -> (0 until 8).fold(0) { a, b -> a * 2 + if (bits[i * 8 + b]) 1 else 0 } }
        // Blocks are interleaved: first bytes of all blocks, then second bytes, and so on.
        val parts = (0 until z.blocks).map { data.copyOfRange(it * z.data, (it + 1) * z.data) }
        val checks = parts.map { check(it, z.check) }
        bits.clear()
        for (i in 0 until z.data) parts.forEach { add(it[i], 8) }
        for (i in 0 until z.check) checks.forEach { add(it[i], 8) }
        return draw(bits, z)
    }

    /** What phones understand as "join this Wi-Fi". */
    fun wifi(name: String, password: String): String {
        fun safe(s: String) = s.replace(Regex("([\\\\;,:\"])"), "\\\\$1")
        return if (password.isEmpty()) "WIFI:T:nopass;S:${safe(name)};;" else "WIFI:T:WPA;S:${safe(name)};P:${safe(password)};;"
    }

    private fun times(a: Int, b: Int): Int {
        var x = a; var y = b; var r = 0
        while (y > 0) { if (y and 1 == 1) r = r xor x; x = x shl 1; if (x > 255) x = x xor 0x11D; y = y shr 1 }
        return r
    }

    /** Reed-Solomon check bytes. */
    private fun check(data: IntArray, n: Int): IntArray {
        var g = intArrayOf(1); var root = 1
        repeat(n) {
            val next = IntArray(g.size + 1)
            g.forEachIndexed { i, c -> next[i] = next[i] xor c; next[i + 1] = next[i + 1] xor times(c, root) }
            g = next; root = times(root, 2)
        }
        val r = data.copyOf(data.size + n)
        for (i in data.indices) { val c = r[i]; if (c != 0) for (j in g.indices) r[i + j] = r[i + j] xor times(g[j], c) }
        return r.copyOfRange(data.size, data.size + n)
    }

    private fun draw(bits: List<Boolean>, z: Size): Array<BooleanArray> {
        val side = z.side
        val m = Array(side) { BooleanArray(side) }; val fixed = Array(side) { BooleanArray(side) }
        fun set(y: Int, x: Int, on: Boolean) { if (y in 0 until side && x in 0 until side) { m[y][x] = on; fixed[y][x] = true } }
        for (i in 0 until side) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
        for ((cy, cx) in listOf(3 to 3, 3 to side - 4, side - 4 to 3)) for (y in -4..4) for (x in -4..4) {
            val d = maxOf(kotlin.math.abs(y), kotlin.math.abs(x)); set(cy + y, cx + x, d != 2 && d != 4)
        }
        for (y in -2..2) for (x in -2..2) set(side - 7 + y, side - 7 + x, maxOf(kotlin.math.abs(y), kotlin.math.abs(x)) != 1)
        // Which correction level, and pattern 0.
        val a = listOf(8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5, 8 to 7, 8 to 8, 7 to 8, 5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8)
        z.format.map { it == '1' }.forEachIndexed { i, on ->
            set(a[i].first, a[i].second, on)
            if (i < 7) set(side - 1 - i, 8, on) else set(8, side - 15 + i, on)
        }
        set(side - 8, 8, true)
        var n = 0; var x = side - 1; var up = true
        while (x > 0) {
            if (x == 6) x--
            for (k in 0 until side) {
                val y = if (up) side - 1 - k else k
                for (c in intArrayOf(x, x - 1)) if (!fixed[y][c]) { m[y][c] = (bits.getOrElse(n) { false }) xor ((y + c) % 2 == 0); n++ }
            }
            up = !up; x -= 2
        }
        return m
    }
}

class QrView(c: android.content.Context, content: String, about: String) : android.view.View(c) {
    private val cells = Qr.encode(content)
    private val paint = android.graphics.Paint()
    init { background = rounded(WHITE, 28); contentDescription = about }
    override fun onDraw(c: android.graphics.Canvas) {
        // Whole pixels, so the squares stay sharp. The white edge is part of the code.
        val n = cells.size; val u = width / (n + 8); val o = (width - u * n) / 2f
        for (y in 0 until n) for (x in 0 until n) if (cells[y][x]) c.drawRect(o + x * u, o + y * u, o + (x + 1) * u, o + (y + 1) * u, paint)
    }
}
