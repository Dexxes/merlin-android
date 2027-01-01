package dev.merlin.android.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.merlin.android.models.Article
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.network.CredentialsStore
import dev.merlin.android.network.MerlinApi
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Holt alle paar Stunden die ungelesenen Artikel samt Bildern, damit anderswo Gespeichertes schon
 * offline bereitliegt, ohne dass die App geöffnet wurde. Einen Push-Dienst gibt es bewusst nicht.
 *
 * Bilder folgen der Einstellung „nur im WLAN“ (siehe [ImageCacheService.prefetch]). Wer Artikel gar
 * nicht offline speichert (0 Tage), bekommt auch keinen Abruf.
 */
@HiltWorker
class ArticleSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val api: MerlinApi,
    private val credentialsStore: CredentialsStore,
    private val preferencesStore: PreferencesStore,
    private val articleCacheService: ArticleCacheService,
    private val imageCacheService: ImageCacheService,
    private val offlineMutationQueue: OfflineMutationQueue,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!credentialsStore.isConfigured || preferencesStore.getCacheRetentionDays() <= 0) return Result.success()
        try {
            // Erst eigene Änderungen hochladen, sonst überschreibt der Server-Stand sie im Cache.
            offlineMutationQueue.drain()
            if (!offlineMutationQueue.isEmpty()) return Result.success()

            val articles = mutableListOf<Article>()
            var complete = false
            for (page in 0 until MAX_PAGES) {
                val fetched = api.listArticles(isArchived = 0, limit = PAGE_SIZE, offset = page * PAGE_SIZE)
                articles += fetched
                if (fetched.size < PAGE_SIZE) {
                    complete = true
                    break
                }
            }
            // Währenddessen abgemeldet: nichts vom alten Konto in den geleerten Cache schreiben.
            if (!credentialsStore.isConfigured) return Result.success()
            articleCacheService.upsert(articles)
            if (complete) {
                val ids = articles.mapTo(HashSet()) { it.id }
                ArticleFilter.entries
                    .filter { it.kind == ArticleFilter.Kind.UNREAD }
                    .forEach { articleCacheService.removeMissing(it, ids) }
            }
            imageCacheService.prefetch(articles)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Kein Retry: der nächste reguläre Lauf holt es nach.
        }
        return Result.success()
    }

    companion object {
        private const val PAGE_SIZE = 50
        private const val MAX_PAGES = 4
        private const val INTERVAL_HOURS = 3L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ArticleSyncWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("article_sync", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
