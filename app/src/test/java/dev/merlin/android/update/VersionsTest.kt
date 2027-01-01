package dev.merlin.android.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test
    fun newerVersions() {
        assertTrue(isNewerVersion("1.0.1", "1.0"))
        assertTrue(isNewerVersion("1.10", "1.9"))
        assertTrue(isNewerVersion("2", "1.9.9"))
    }

    @Test
    fun sameOrOlderVersions() {
        assertFalse(isNewerVersion("1.0", "1.0.0"))
        assertFalse(isNewerVersion("1.0.2", "1.1"))
        assertFalse(isNewerVersion("nightly", "1.0"))
    }
}
