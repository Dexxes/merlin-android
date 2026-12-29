package dev.merlin.android.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerDetectionTest {
    private val base = "https://cloud.example.com"

    private fun detect(responses: Map<String, String>) =
        ServerDetection.detect(base) { url -> responses[url.removePrefix(base)] }

    @Test
    fun `nextcloud app`() {
        val found = detect(mapOf("/index.php/apps/merlin/api/capabilities" to """{"backend":"nextcloud"}"""))
        assertEquals(CredentialsStore.BackendKind.NEXTCLOUD, found)
    }

    @Test
    fun `standalone server`() {
        val found = detect(mapOf("/api/capabilities" to """{"backend":"standalone","features":[]}"""))
        assertEquals(CredentialsStore.BackendKind.STANDALONE, found)
    }

    @Test
    fun `other websites are no merlin server`() {
        assertNull(detect(emptyMap()))
        assertNull(detect(mapOf("/api/capabilities" to "<html></html>")))
        assertNull(detect(mapOf("/api/capabilities" to """{"backend":"something"}""")))
    }
}
