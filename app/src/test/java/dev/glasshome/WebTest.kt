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
        assertEquals("https://duckduckgo.com/?q=cricket+score", Web.address("cricket score"))
        assertEquals("https://duckduckgo.com/?q=what+is+node.js", Web.address("what is node.js"))
        assertEquals("https://duckduckgo.com/?q=javascript%3Aalert%281%29", Web.address("javascript:alert(1)"))
        assertEquals("https://duckduckgo.com/?q=file%3A%2F%2F%2Fsdcard", Web.address("file:///sdcard"))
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

    @Test fun weatherSendsOnlyARoughPlace() {
        assertEquals("latitude=51.5&longitude=-0.1", Weather.place(51.50853, -0.12574))
        assertEquals("Sunny", Weather.word(0, true)); assertEquals("Clear", Weather.word(1, false)); assertEquals("Rain", Weather.word(81, true)); assertEquals("", Weather.word(12, true))
    }

    @Test fun keepsChoicesPerSite() {
        assertEquals("bbc.co.uk", Web.site("https://www.BBC.co.uk/news?x=1")); assertEquals("a.example", Web.site("http://me:pw@a.example:8080/"))
        assertNull(Web.site("about:blank")); assertNull(Web.site(null))
        assertEquals(125, Web.nextZoom(100)); assertEquals(100, Web.nextZoom(75)); assertEquals(100, Web.nextZoom(33))
    }

    @Test fun blockListLeavesKnownSitesAlone() {
        val list = java.io.File("src/main/assets/blocked_hosts.txt").readLines().toSet()
        assertTrue(list.size > 3000 && list.all { '.' in it && it == it.trim().lowercase() })
        for (h in listOf("www.youtube.com", "i.ytimg.com", "r1.googlevideo.com", "fonts.gstatic.com", "www.hotstar.com", "github.com", "duckduckgo.com", "www.bbc.co.uk", "static.files.bbci.co.uk", "maps.googleapis.com", "upload.wikimedia.org")) assertFalse(h, Web.blocked(h, list))
        assertTrue(Web.blocked("securepubads.g.doubleclick.net", list))
    }
}
