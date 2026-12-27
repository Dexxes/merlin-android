package dev.merlin.android.data

import dev.merlin.android.R
import dev.merlin.android.models.Article
import dev.merlin.android.network.CreateArticleRequest
import dev.merlin.android.network.MerlinApi
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.HttpException

/** Die Seite steht auf dem Server in `content-filters/$unsupported.xml` und wird nicht gespeichert. */
class UnsupportedSiteException(val domain: String) : Exception("unsupported site: $domain"), LocalizedError {
    override val messageRes: Int = R.string.articleReader_unsupportedSiteBanner_message
    override val messageArgs: Array<out Any> = arrayOf(domain)
}

/**
 * Domain von [url], wenn [domains] sie nennt, sonst `null`. Abgleich wie auf dem Server:
 * ohne "www.", exakt oder über einen Wildcard-Eintrag "_.<eltern-domain>".
 */
fun matchUnsupportedDomain(url: String, domains: List<String>): String? {
    val host = url.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: return null
    val labels = host.split('.')
    val candidates = listOf(host) + (1 until labels.size - 1).map { "_." + labels.drop(it).joinToString(".") }
    return host.takeIf { candidates.any(domains::contains) }
}

/**
 * Wirft [UnsupportedSiteException], bevor irgendetwas zum Hinzufügen an den Server geht.
 * Scheitert der Abruf der Liste, prüft der Server beim Speichern.
 */
suspend fun MerlinApi.assertSupported(url: String) {
    val domains = try {
        getUnsupportedSites().domains
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return
    }
    matchUnsupportedDomain(url, domains)?.let { throw UnsupportedSiteException(it) }
}

/** `POST api/articles` mit beiden Prüfungen; der Server fängt z. B. Kurzlinks (HTTP 422). */
suspend fun MerlinApi.createCheckedArticle(url: String, tagIds: List<Int>): Article {
    assertSupported(url)
    try {
        return createArticle(CreateArticleRequest(url = url, tagIds = tagIds, rejectUnsupported = true))
    } catch (e: HttpException) {
        if (e.code() != 422) throw e
        val body = runCatching {
            Json.parseToJsonElement(e.response()?.errorBody()?.string().orEmpty()) as JsonObject
        }.getOrNull()
        val domain = body?.get("domain")?.jsonPrimitive?.content
        if (body?.get("error")?.jsonPrimitive?.content != "unsupported_site" || domain == null) throw e
        throw UnsupportedSiteException(domain)
    }
}
