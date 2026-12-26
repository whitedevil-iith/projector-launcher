package dev.glasshome

import org.junit.Assert.assertEquals
import org.junit.Test

class Top10Test {
    private fun entry(id: Int, rank: Int, category: String, title: String) =
        """"PulseTop10ItemEntity:x-$id":{"top10":{"category":"$category","weeklyRank":$rank,"videoId":$id},"artwork":{"logoArt":{"u":[{"url":"https://logo"}]},"sdpArt":{"u":[{"url":"https://art/$id?a=1\\u0026b=2"}]}},"top10Video":{"__typename":"V","title":"$title","videoId":$id,"shortSynopsis":"One\\nline.","releaseYear":2026}},"""

    @Test fun readsRankedTitlesOfOneKind() {
        val page = "x" + entry(2, 2, "MOVIES", """Say \\"Hi\\"""") + entry(9, 1, "SERIES", "Other") + entry(1, 1, "MOVIES", """Don\'t caf\\u00e9""")
        val l = Top10.parse(page, "MOVIES")
        assertEquals(listOf("Don't café", "Say \"Hi\""), l.map { it.title })
        assertEquals("https://art/1?a=1&b=2", l[0].picture)
        assertEquals("One line.", l[0].about)
        assertEquals(l.map { it.id + it.title }, Top10.decode(Top10.encode(l)).map { it.id + it.title })
    }

    @Test fun changedPageGivesNothing() = assertEquals(0, Top10.parse("<html>new design</html>", "MOVIES").size)

    /** Optional check against a page saved from Netflix: TOP10_PAGE=/path */
    @Test fun readsSavedPage() {
        val f = System.getenv("TOP10_PAGE") ?: return
        for (k in listOf("MOVIES", "SERIES")) Top10.parse(java.io.File(f).readText(), k).also { println("$k ${it.size}") }.forEach { println("${it.id} | ${it.title} | ${it.about.take(50)} | ${it.picture.take(50)}") }
    }

    @Test fun countriesHaveTheirOwnPageAndName() {
        assertEquals(93, Country.ALL.size)
        fun c(code: String) = Country.ALL[code]?.run { "$page, $name" }
        assertEquals("united-kingdom, the UK", c("GB")); assertEquals("india, India", c("IN"))
        assertEquals("trinidad-and-tobago, Trinidad and Tobago", c("TT")); assertEquals("netherlands, the Netherlands", c("NL"))
        assertEquals(null, c("CN")); assertEquals(null, c("001"))
    }
}
