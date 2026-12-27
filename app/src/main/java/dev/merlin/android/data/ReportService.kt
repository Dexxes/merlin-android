package dev.merlin.android.data

import dev.merlin.android.R
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.network.ReportArticleRequest
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.HttpException

/**
 * Äquivalent zu `ReportService.swift`: Meldungen zu fehlerhaft dargestellten
 * Artikeln. Sie gehen an den eigenen Merlin-Server, der sie speichert oder als
 * an die Merlin-Entwickler weiterleitet. Meldungen sind anonym.
 */
@Singleton
class ReportService @Inject constructor(
    private val api: MerlinApi,
) {
    /** Meldet einen Artikel mit optionalem Kommentar. */
    suspend fun report(url: String, comment: String = "") {
        try {
            api.reportArticle(ReportArticleRequest(url = url, comment = comment)).close()
        } catch (e: HttpException) {
            throw ReportError.ServerError
        }
    }

    /**
     * Ob Meldungen an die Merlin-Entwickler gehen (Hinweis im Melde-Sheet). Lässt
     * sich das nicht klären, zeigt das Sheet den Hinweis vorsichtshalber.
     */
    suspend fun isForwarded(): Boolean =
        runCatching { api.getSettings().reportsForwarded == "1" }.getOrDefault(true)

    // MARK: – Errors

    /** Meldung für Nutzer über [userMessage] (String-Ressourcen `report.error.*`). */
    sealed class ReportError(message: String, override val messageRes: Int) : Exception(message), LocalizedError {
        object ServerError : ReportError("Server rejected the report", R.string.report_error_serverRejected)
    }
}
