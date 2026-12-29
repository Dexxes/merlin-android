package dev.merlin.android.network

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Findet heraus, ob hinter einer Adresse die Nextcloud-App oder merlin-server
 * (Standalone) läuft, wie `detectBackend()` in den Browser-Erweiterungen: nur über
 * das anmeldefreie `/api/capabilities`.
 */
object ServerDetection {
    private const val NEXTCLOUD_PATH = "/index.php/apps/merlin/api/capabilities"
    private const val STANDALONE_PATH = "/api/capabilities"

    /**
     * [fetch] liefert den Antworttext zu einer URL, `null` bei einem HTTP-Fehler, und wirft
     * [IOException], wenn der Server nicht erreichbar ist. `null` = kein Merlin-Server.
     */
    fun detect(baseUrl: String, fetch: (String) -> String?): CredentialsStore.BackendKind? {
        if (backendOf(fetch(baseUrl + NEXTCLOUD_PATH)) == "nextcloud") {
            return CredentialsStore.BackendKind.NEXTCLOUD
        }
        if (backendOf(fetch(baseUrl + STANDALONE_PATH)) == "standalone") {
            return CredentialsStore.BackendKind.STANDALONE
        }
        return null
    }

    private fun backendOf(body: String?): String? = body?.let {
        runCatching { Json.parseToJsonElement(it).jsonObject["backend"]?.jsonPrimitive?.content }.getOrNull()
    }
}
