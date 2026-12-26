package dev.glasshome

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelsTest {
    @Test fun blurKeepsFlatColourAndSpreadsAPoint() {
        val flat = IntArray(20 * 10) { 0xFF336699.toInt() }
        Pixels.blur(flat, 20, 10, 3)
        assertTrue(flat.all { it == 0xFF336699.toInt() })
        val dot = IntArray(9 * 9) { 0xFF000000.toInt() }; dot[4 * 9 + 4] = -1
        Pixels.blur(dot, 9, 9, 1)
        assertEquals(28, dot[3 * 9 + 3] and 255)
        assertEquals(0, dot[0] and 255)
    }

    @Test fun whitePhotosStayDarkEnoughForWhiteText() {
        val p = IntArray(4) { -1 }
        Pixels.tone(p, 1.75f, 125)
        assertTrue(p.all { it and 255 <= 125 })
    }

    private fun post(port: Int, code: String, body: ByteArray): Int = (URL("http://127.0.0.1:$port/send?code=$code").openConnection() as HttpURLConnection).run {
        requestMethod = "POST"; doOutput = true; outputStream.use { it.write(body) }; responseCode
    }

    @Test fun serverNeedsTheRightCodeAndStopsGuessing() {
        var got: ByteArray? = null
        val s = LocalServer(InetAddress.getLoopbackAddress(), 0, Reply(200, "page")) { data, _ -> got = data; Reply(200, "ok") }
        val body = ByteArray(5000) { it.toByte() }
        val bad = if (s.code == "000000") "000001" else "000000"
        assertEquals(403, post(s.port, bad, body))
        assertEquals(null, got)
        assertEquals(200, post(s.port, s.code, body))
        assertArrayEquals(body, got); assertEquals(6, s.code.length)
        repeat(9) { post(s.port, bad, body) }
        assertEquals(429, post(s.port, s.code, body))
        s.close()
    }

    @Test fun idleConnectionsDoNotBlockOthers() {
        val s = LocalServer(InetAddress.getLoopbackAddress(), 0, Reply(200, "page"))
        val idle = List(3) { java.net.Socket(InetAddress.getLoopbackAddress(), s.port) }
        val c = URL("http://127.0.0.1:${s.port}/").openConnection().apply { readTimeout = 3000 }
        assertEquals("page", c.getInputStream().bufferedReader().readText())
        idle.forEach { it.close() }; s.close()
    }

    @Test fun hiddenAddressesAreFilledIn() {
        val hidden = "v=0\r\na=candidate:1 1 udp 2113937151 ab-cd.local 5000 typ host\r\na=candidate:2 1 udp 1 10.1.1.1 5001 typ host\r\n"
        assertEquals(hidden.replace("ab-cd.local", "192.168.0.8"), Sdp.reveal(hidden, "192.168.0.8"))
    }

    @Test fun remoteNeedsPairing() {
        val seen = ArrayList<String>()
        val s = LocalServer(InetAddress.getLoopbackAddress(), 0, Reply(200, "page"), code = "1234", guard = object : LocalServer.Guard {
            override fun pair(name: String) = "secret"
            override fun knows(token: String) = token == "secret"
            override fun command(text: String) = "keys".also { seen.add(text) }
        })
        fun call(path: String) = (URL("http://127.0.0.1:${s.port}$path").openConnection() as HttpURLConnection).run {
            requestMethod = "POST"; doOutput = true; outputStream.use { it.write("ok".toByteArray()) }; responseCode
        }
        assertEquals(401, call("/do?t=")); assertEquals(401, call("/do?t=1234")); assertEquals(emptyList<String>(), seen)
        assertEquals(200, call("/pair?code=1234")); assertEquals(200, call("/do?t=secret")); assertEquals(listOf("ok"), seen)
        repeat(10) { assertEquals(403, call("/pair?code=0000")) }
        assertEquals(429, call("/pair?code=1234"))
        s.close()
    }

    @Test fun remoteReusesItsConnectionAndClosesIt() {
        val s = LocalServer(InetAddress.getLoopbackAddress(), 0, Reply(200, "page"), guard = object : LocalServer.Guard {
            override fun pair(name: String) = null
            override fun knows(token: String) = token == "secret"
            override fun command(text: String) = "[$text]"
        })
        val c = java.net.Socket(InetAddress.getLoopbackAddress(), s.port).apply { soTimeout = 3000 }
        val i = c.getInputStream().bufferedReader()
        repeat(3) { n ->
            c.getOutputStream().write("POST /do?t=secret HTTP/1.1\r\nContent-Length: 2\r\n\r\na$n".toByteArray())
            while (i.readLine().isNotEmpty()) { }
            assertEquals("[a$n]", CharArray(4).also { i.read(it) }.concatToString())
        }
        Thread.sleep(100); s.close()
        assertEquals(-1, i.read())
        c.close()
    }

    /** Optional: QR_OUT=/path writes a picture for a real reader to check. */
    @Test fun qrHasTheRightShape() {
        val q = Qr.encode("https://192.168.100.200:47088/#123456")
        assertEquals(29, q.size); assertTrue(q[0][0] && q[0][28] && q[28][0] && !q[7][7])
        val wifi = Qr.wifi("Home; \"5G\"", "pa:ss\\word,1".padEnd(63, 'x'))
        assertEquals("WIFI:T:WPA;S:Home\\; \\\"5G\\\";P:pa\\:ss\\\\word\\,1", wifi.substringBefore("xxx"))
        assertEquals("WIFI:T:nopass;S:Cafe;;", Qr.wifi("Cafe", ""))
        assertEquals(41, Qr.encode(wifi).size)
        val out = System.getenv("QR_OUT") ?: return
        for ((name, m) in listOf("small" to q, "large" to Qr.encode(wifi))) { val r = -4 until m.size + 4
            java.io.File(out, "$name.pbm").writeText("P1\n${m.size + 8} ${m.size + 8}\n" + r.joinToString("\n") { y -> r.joinToString(" ") { x -> if (m.getOrNull(y)?.getOrNull(x) == true) "1" else "0" } }) }
        java.io.File(out, "large.txt").writeText(wifi)
    }
}
