package dev.merlin.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnsupportedSitesTest {
    private val domains = listOf("zeit.de", "_.example.com")

    @Test
    fun matchesLikeTheServer() {
        assertEquals("zeit.de", matchUnsupportedDomain("https://www.zeit.de/a", domains))
        assertEquals("a.example.com", matchUnsupportedDomain("https://a.example.com/", domains))
        assertNull(matchUnsupportedDomain("https://example.com/", domains))
        assertNull(matchUnsupportedDomain("https://magazin.zeit.de/", domains))
    }
}
