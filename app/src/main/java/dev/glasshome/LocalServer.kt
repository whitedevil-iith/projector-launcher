package dev.glasshome

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.BindException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ServerSocketFactory
import kotlin.concurrent.thread

class Reply(val status: Int, val body: String, val type: String = "text/plain; charset=utf-8", val location: String? = null)

/**
 * A one-page website for devices on the same Wi-Fi. It runs only while the screen that needs
 * it is open, and only accepts data sent with the code shown on that screen.
 */
class LocalServer(
    address: InetAddress?, port: Int, private val page: Reply,
    private val sockets: ServerSocketFactory = ServerSocketFactory.getDefault(),
    private val fallback: Boolean = true,
    val code: String = newCode(),
    private val guard: Guard? = null,
    private val onData: (ByteArray, InetAddress) -> Reply = { _, _ -> Reply(404, "Not found") },
) {
    /** For pages that stay connected: the code is swapped once for a secret kept by the phone. */
    interface Guard {
        /** A new secret, or null when no phone may be added now. */
        fun pair(name: String): String?
        fun knows(token: String): Boolean
        fun command(text: String): String
    }

    private val wrong = AtomicInteger()
    // A fixed port is easy to type; take any free one if it is in use.
    private val socket: ServerSocket = try { sockets.createServerSocket(port, 8, address) } catch (e: BindException) { if (!fallback) throw e; sockets.createServerSocket(0, 8, address) }
    val port = socket.localPort
    // Browsers open spare connections and leave them idle, so one at a time is not enough.
    private val pool = ThreadPoolExecutor(0, 16, 5, TimeUnit.SECONDS, SynchronousQueue())
    /** Connections waiting for their next request. */
    private val idle = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()

    init {
        thread(name = "local-server", isDaemon = true) {
            while (!socket.isClosed) try {
                val s = socket.accept()
                try { pool.execute { try { s.use(::serve) } catch (_: IOException) { } catch (_: RuntimeException) { } } }
                catch (_: java.util.concurrent.RejectedExecutionException) { s.close() }
            } catch (_: IOException) { }
        }
    }

    fun close() { socket.close(); pool.shutdown(); idle.forEach { try { it.close() } catch (_: IOException) { } } }

    private fun serve(s: Socket) {
        s.soTimeout = 10_000; s.tcpNoDelay = true
        val input = BufferedInputStream(s.getInputStream()); val out = s.getOutputStream()
        // The remote sends many small messages; setting up encryption for each would make it slow.
        while (answer(s, input, out) && !socket.isClosed) {
            idle.add(s)
            try { if (socket.isClosed) return; input.mark(1); if (input.read() < 0) return; input.reset() } finally { idle.remove(s) }
        }
    }

    /** One request. True if the connection may be used again. */
    private fun answer(s: Socket, input: BufferedInputStream, out: OutputStream): Boolean {
        val request = line(input).split(' ')
        var keep = false
        var length = -1
        for (i in 0 until 100) {
            val h = line(input); if (h.isEmpty()) break
            if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toIntOrNull() ?: -1
        }
        val path = request.getOrElse(1) { "" }
        send(out, when {
            request[0] == "GET" && path == "/" -> page
            guard != null && request[0] == "POST" && path.startsWith("/do?t=") -> when {
                !guard.knows(path.substringAfter('=')) -> Reply(401, "Not connected")
                length !in 1..20_000 -> Reply(413, "Too long")
                else -> body(input, length)?.let { keep = true; Reply(200, guard.command(String(it).trim())) } ?: return false
            }
            guard != null && request[0] == "POST" && path.startsWith("/pair?code=") -> when {
                wrong.get() >= 10 -> Reply(429, "Too many wrong codes. Leave this screen on the projector and open it again.")
                code.isEmpty() -> Reply(403, "Open Remote on the projector first.")
                path.substringAfter('=') != code -> { wrong.incrementAndGet(); Reply(403, "Wrong code. Use the one shown on the wall.") }
                else -> guard.pair(if (length in 1..100) body(input, length)?.let { String(it) }.orEmpty() else "")?.let { Reply(200, it) } ?: Reply(403, "Open Remote on the projector first.")
            }
            request[0] != "POST" || !path.startsWith("/send?code=") -> Reply(404, "Not found")
            wrong.get() >= 10 -> Reply(429, "Too many wrong codes. Leave this screen on the projector and open it again.")
            path.substringAfter('=') != code -> { wrong.incrementAndGet(); Reply(403, "Wrong code. Use the one shown on the wall.") }
            length !in 1..MAX -> Reply(413, "This file is too large.")
            else -> {
                onData(body(input, length) ?: return false, s.inetAddress)
            }
        }, keep)
        return keep
    }

    private fun body(input: InputStream, length: Int): ByteArray? {
        val data = ByteArray(length); var n = 0
        while (n < length) { val k = input.read(data, n, length - n); if (k < 0) return null; n += k }
        return data
    }

    private fun line(i: InputStream): String {
        val b = StringBuilder()
        while (b.length < 4096) { val c = i.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }
        return b.toString()
    }

    private fun send(o: OutputStream, r: Reply, keep: Boolean) {
        val b = r.body.toByteArray()
        val to = r.location?.let { "Location: $it\r\n" } ?: ""
        o.write("HTTP/1.1 ${r.status} -\r\nContent-Type: ${r.type}\r\n${to}Content-Length: ${b.size}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\nConnection: ${if (keep) "keep-alive" else "close"}\r\n\r\n".toByteArray())
        o.write(b); o.flush()
    }

    companion object {
        private const val MAX = 12 * 1024 * 1024
        /** Six digits: with ten tries per screen, guessing is hopeless. */
        fun newCode() = "%06d".format(SecureRandom().nextInt(1_000_000))
        const val HTML = "text/html; charset=utf-8"
    }
}

object Sdp {
    /**
     * Browsers hide their address behind a random ".local" name, which many routers do not
     * pass on. Both real addresses are already known here, so put them back.
     */
    fun reveal(sdp: String, address: String) = sdp.split("\r\n").joinToString("\r\n") { l ->
        val p = l.split(' ')
        if (l.startsWith("a=candidate:") && p.size > 5 && p[4].endsWith(".local")) (p.take(4) + address + p.drop(5)).joinToString(" ") else l
    }
}
