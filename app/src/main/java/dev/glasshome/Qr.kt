package dev.glasshome

/**
 * A QR code for one short address: version 3 (29x29), medium error correction, up to 42 bytes.
 * One fixed size keeps this small enough not to need a library.
 */
object Qr {
    const val SIZE = 29
    private const val DATA = 44
    private const val CHECK = 26

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray()
        require(bytes.size <= 42) { "Too long" }
        val bits = ArrayList<Boolean>()
        fun add(v: Int, n: Int) { for (i in n - 1 downTo 0) bits.add(v shr i and 1 == 1) }
        add(4, 4); add(bytes.size, 8); bytes.forEach { add(it.toInt() and 255, 8) }
        repeat(minOf(4, DATA * 8 - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)
        var pad = 0xEC
        while (bits.size < DATA * 8) { add(pad, 8); pad = pad xor (0xEC xor 0x11) }
        val data = IntArray(DATA) { i -> (0 until 8).fold(0) { a, b -> a * 2 + if (bits[i * 8 + b]) 1 else 0 } }
        check(data).forEach { add(it, 8) }
        return draw(bits)
    }

    private fun times(a: Int, b: Int): Int {
        var x = a; var y = b; var r = 0
        while (y > 0) { if (y and 1 == 1) r = r xor x; x = x shl 1; if (x > 255) x = x xor 0x11D; y = y shr 1 }
        return r
    }

    /** Reed-Solomon check bytes. */
    private fun check(data: IntArray): IntArray {
        var g = intArrayOf(1); var root = 1
        repeat(CHECK) {
            val n = IntArray(g.size + 1)
            g.forEachIndexed { i, c -> n[i] = n[i] xor c; n[i + 1] = n[i + 1] xor times(c, root) }
            g = n; root = times(root, 2)
        }
        val r = data.copyOf(DATA + CHECK)
        for (i in 0 until DATA) { val c = r[i]; if (c != 0) for (j in g.indices) r[i + j] = r[i + j] xor times(g[j], c) }
        return r.copyOfRange(DATA, DATA + CHECK)
    }

    private fun draw(bits: List<Boolean>): Array<BooleanArray> {
        val m = Array(SIZE) { BooleanArray(SIZE) }; val fixed = Array(SIZE) { BooleanArray(SIZE) }
        fun set(y: Int, x: Int, on: Boolean) { if (y in 0 until SIZE && x in 0 until SIZE) { m[y][x] = on; fixed[y][x] = true } }
        for (i in 0 until SIZE) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
        for ((cy, cx) in listOf(3 to 3, 3 to SIZE - 4, SIZE - 4 to 3)) for (y in -4..4) for (x in -4..4) {
            val d = maxOf(kotlin.math.abs(y), kotlin.math.abs(x)); set(cy + y, cx + x, d != 2 && d != 4)
        }
        for (y in -2..2) for (x in -2..2) set(22 + y, 22 + x, maxOf(kotlin.math.abs(y), kotlin.math.abs(x)) != 1)
        // Format: medium correction, mask 0.
        val format = "101010000010010".map { it == '1' }
        val a = listOf(8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5, 8 to 7, 8 to 8, 7 to 8, 5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8)
        format.forEachIndexed { i, on ->
            set(a[i].first, a[i].second, on)
            if (i < 7) set(SIZE - 1 - i, 8, on) else set(8, SIZE - 15 + i, on)
        }
        set(SIZE - 8, 8, true)
        var n = 0; var x = SIZE - 1; var up = true
        while (x > 0) {
            if (x == 6) x--
            for (k in 0 until SIZE) {
                val y = if (up) SIZE - 1 - k else k
                for (c in intArrayOf(x, x - 1)) if (!fixed[y][c]) { m[y][c] = (bits.getOrElse(n) { false }) xor ((y + c) % 2 == 0); n++ }
            }
            up = !up; x -= 2
        }
        return m
    }
}
