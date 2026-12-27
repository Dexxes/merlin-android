package dev.merlin.android.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeniosSearchTest {
    private val base = "https://bib-voebb.genios.de/searchResult/Alle?requestText="

    private fun search(
        url: String = "https://www.welt.de/wirtschaft/a.html",
        title: String = "Mietkauf à la Jusos: Die nächste wirre Idee",
        author: String? = "Michael Höfling",
        publishedAt: String? = "2026-12-08T06:30:00+01:00",
        loginDomains: List<String> = emptyList(),
        libraryHost: String = "bib-voebb.genios.de",
    ) = GeniosSearch.url(url, title, author, "WELT", publishedAt, loginDomains, libraryHost)

    @Test
    fun authorAndDateRange() {
        assertEquals(base + "%22Michael%20H%C3%B6fling%22&date=from_01.12.2026&date=to_15.12.2026", search())
        assertEquals(base + "%22Michael%20H%C3%B6fling%22", search(publishedAt = null))
        assertTrue(search(publishedAt = "2026-12-29T10:00:00+00:00")!!.endsWith("&date=from_22.12.2026&date=to_05.01.2027"))
        assertTrue(search(author = "Von Anna Muster und Ben Beispiel")!!.startsWith(base + "%22Anna%20Muster%22&"))
    }

    @Test
    fun titleWordsWithoutPersonalAuthor() {
        for (author in listOf("dpa", "WELT Redaktion", "mh", null)) {
            assertEquals(base + "Mietkauf%20Jusos%20n%C3%A4chste", search(author = author, publishedAt = null))
        }
        assertEquals(
            base + "Streit%20Mietendeckel",
            search(title = "Streit um Mietendeckel - DER SPIEGEL", author = null, publishedAt = null),
        )
        assertNull(search(title = "", author = null))
    }

    @Test
    fun libraryHost() {
        assertNull(search(libraryHost = ""))
        assertNull(search(libraryHost = "genios.de.example.org"))
        assertEquals(listOf("a", "b"), GeniosSearch.selectedIds("""["a","b"]"""))
        assertEquals(emptyList<String>(), GeniosSearch.selectedIds("kaputt"))
    }

    @Test
    fun domains() {
        assertNotNull(search(url = "https://sz-magazin.sueddeutsche.de/a"))
        assertNull(search(url = "https://example.org/a"))
        assertNull(search(url = "https://notwelt.de/a"))
        assertNull(search(url = "merlin-file:1"))
        assertNull(search(url = "https://taz.de/a"))
        assertNull(search(loginDomains = listOf("welt.de")))
        assertNotNull(search(loginDomains = listOf("tagesspiegel.de")))
    }
}
