package dev.glasshome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebTest {
    @Test fun opensSites() {
        assertEquals("https://youtube.com", Web.address(" youtube.com "))
        assertEquals("https://a.co.in/x?y=1", Web.address("a.co.in/x?y=1"))
        assertEquals("http://plain.example/", Web.address("http://plain.example/"))
        assertEquals("http://192.168.0.1", Web.address("192.168.0.1"))
        assertEquals("http://localhost:8000/a", Web.address("localhost:8000/a"))
    }

    @Test fun searchesForEverythingElse() {
        assertEquals("https://www.google.com/search?q=cricket+score", Web.address("cricket score"))
        assertEquals("https://www.google.com/search?q=what+is+node.js", Web.address("what is node.js"))
        assertEquals("https://www.google.com/search?q=javascript%3Aalert%281%29", Web.address("javascript:alert(1)"))
        assertEquals("https://www.google.com/search?q=file%3A%2F%2F%2Fsdcard", Web.address("file:///sdcard"))
        assertNull(Web.address("  "))
    }

    @Test fun blocksAdHostsAndTheirSubdomainsOnly() {
        val list = setOf("doubleclick.net")
        assertTrue(Web.blocked("doubleclick.net", list))
        assertTrue(Web.blocked("ad.G.doubleclick.net", list))
        assertFalse(Web.blocked("notdoubleclick.net", list))
        assertFalse(Web.blocked("net", list))
        assertFalse(Web.blocked(null, list))
    }
}
