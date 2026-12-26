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
        val bad = if (s.code == "0000") "0001" else "0000"
        assertEquals(403, post(s.port, bad, body))
        assertEquals(null, got)
        assertEquals(200, post(s.port, s.code, body))
        assertArrayEquals(body, got)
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
}
