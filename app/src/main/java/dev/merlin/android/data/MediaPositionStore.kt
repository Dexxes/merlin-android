package dev.merlin.android.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.di.ApplicationScope
import dev.merlin.android.models.Article
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.network.UpdateMediaPositionRequest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Wiedergabeposition von Videos (Sekunden, 0 = von vorn), lokal und auf dem Server – der neuere
 * Zeitstempel gewinnt, wie bei der Leseposition. Entspricht `MediaPositionStore.swift`. Die
 * Einstellung `saveProgress` schaltet das Merken ab. Ein fehlgeschlagener Push wird beim nächsten
 * Öffnen des Artikels nachgeholt ([merge]).
 *
 * SharedPreferences statt DataStore: die WebView fragt die Position synchron ab
 * (`ReaderJsBridge.mediaPosition`).
 */
@Singleton
class MediaPositionStore @Inject constructor(
    @ApplicationContext context: Context,
    private val api: MerlinApi,
    private val preferencesStore: PreferencesStore,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("merlin_media_positions", Context.MODE_PRIVATE)

    /** Zeitpunkt des letzten Pushs bzw. gepushter Stand je Artikel (nur dieser App-Lauf). */
    private val lastPushAt = ConcurrentHashMap<Int, Long>()
    private val pushedStamp = ConcurrentHashMap<Int, Long>()

    fun position(articleId: Int): Double = prefs.getFloat("pos_$articleId", 0f).toDouble()

    private fun timestamp(articleId: Int): Long = prefs.getLong("ts_$articleId", 0L)

    private fun write(articleId: Int, seconds: Double, updatedAt: Long) {
        prefs.edit().putFloat("pos_$articleId", seconds.toFloat()).putLong("ts_$articleId", updatedAt).apply()
    }

    /** Beim Öffnen: neueren Server-Stand übernehmen bzw. einen neueren lokalen nachreichen. */
    fun merge(article: Article) {
        val localStamp = timestamp(article.id)
        if (article.mediaUpdatedAt > localStamp) {
            write(article.id, article.mediaPosition, article.mediaUpdatedAt)
            pushedStamp[article.id] = article.mediaUpdatedAt
        } else if (localStamp > article.mediaUpdatedAt) {
            push(article.id)
        }
    }

    /**
     * Merkt sich den Stand; ganz am Anfang und kurz vor dem Ende zählt als „von vorn“. Ohne
     * [flush] geht er höchstens alle [PUSH_INTERVAL_MS] zum Server.
     */
    fun save(articleId: Int, seconds: Double, duration: Double, flush: Boolean) {
        if (!seconds.isFinite()) return
        val nearEnd = duration.isFinite() && duration > 0 && seconds > duration - 5
        val position = if (seconds <= 1 || nearEnd) 0.0 else seconds
        // Unveränderten Stand nicht neu stempeln: sonst überschriebe er einen neueren eines anderen Geräts.
        if (kotlin.math.abs(position - position(articleId)) >= 1) {
            val now = System.currentTimeMillis()
            write(articleId, position, now)
            if (!flush && now - (lastPushAt[articleId] ?: 0L) < PUSH_INTERVAL_MS) return
        }
        if (flush || System.currentTimeMillis() - (lastPushAt[articleId] ?: 0L) >= PUSH_INTERVAL_MS) push(articleId)
    }

    /** Noch nicht übertragenen Stand sofort senden (Reader wird geschlossen). */
    fun flush(articleId: Int) = push(articleId)

    private fun push(articleId: Int) {
        val stamp = timestamp(articleId)
        if (stamp == 0L || pushedStamp[articleId] == stamp) return
        val position = position(articleId)
        lastPushAt[articleId] = System.currentTimeMillis()
        appScope.launch {
            if (!preferencesStore.saveProgress.first()) return@launch
            runCatching { api.updateMediaPosition(articleId, UpdateMediaPositionRequest(position, stamp)) }
                .onSuccess { pushedStamp[articleId] = stamp }
        }
    }

    /** Beim Logout/„Cache leeren“. */
    fun clear() {
        prefs.edit().clear().apply()
        pushedStamp.clear()
        lastPushAt.clear()
    }

    private companion object {
        const val PUSH_INTERVAL_MS = 15_000L
    }
}
