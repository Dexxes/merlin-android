package dev.merlin.android.stats

import android.location.Location
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.di.ApplicationScope
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.network.ToggleArchiveResponse
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Meldet Lesesitzungen und Standorte an die Lesestatistik des Servers. Speichern und Archivieren
 * erfasst der Server selbst; von hier kommen Gerät, Zeitpunkt und (nur wenn eingeschaltet) Ort.
 * Nicht zustellbare Meldungen warten in den Einstellungen auf den nächsten Versuch.
 */
@Singleton
class StatsService @Inject constructor(
    private val api: MerlinApi,
    private val preferences: PreferencesStore,
    private val locations: LocationSource,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    /** Kontext mit dem zuletzt bekannten Standort, ohne zu warten (auch für die Offline-Queue). */
    suspend fun context(): StatsContext {
        val context = StatsContext.now()
        return if (preferences.statsPlaces.first()) context.with(locations.lastKnown()) else context
    }

    /** Beginnt die Standortmessung, solange die App noch sichtbar ist; `null`, wenn Orte aus sind. */
    fun measure(): Deferred<Location?> = scope.async {
        if (preferences.statsPlaces.first()) locations.current() else null
    }

    /** Archivieren bzw. Wiederherstellen, danach den genauen Standort nachreichen. */
    suspend fun toggleArchive(articleId: Int): ToggleArchiveResponse {
        val response = api.toggleArchive(articleId, ArchiveBody(StatsContext.now()))
        if (response.isArchived) reportLocation(articleId, "archive")
        return response
    }

    /** Standort zu einem gerade gespeicherten oder archivierten Artikel nachreichen. */
    fun reportLocation(articleId: Int, eventType: String, measured: Deferred<Location?> = measure()) {
        scope.launch {
            val location = measured.await() ?: return@launch
            send(listOf(StatsEvent(type = "locate", eventType = eventType, articleId = articleId, context = StatsContext.now().with(location))))
        }
    }

    /** Wie [reportLocation], wartet aber höchstens [timeoutMs] – vor dem Schließen des Teilen-Dialogs. */
    suspend fun awaitLocation(measured: Deferred<Location?>, timeoutMs: Long) {
        withTimeoutOrNull(timeoutMs) { measured.await() }
    }

    /**
     * Eine Lesesitzung melden. [startedAt] in Unix-Sekunden, [location] wurde beim Öffnen
     * gemessen.
     */
    fun reportReading(articleId: Int, startedAt: Long, seconds: Int, progress: Float, location: Deferred<Location?>) {
        if (seconds < MIN_SECONDS) {
            location.cancel()
            return
        }
        scope.launch {
            val measured = withTimeoutOrNull(5_000) { location.await() }
            val context = StatsContext.now().copy(occurredAt = startedAt).with(measured)
            send(
                listOf(
                    StatsEvent(
                        type = "read",
                        articleId = articleId,
                        duration = seconds,
                        progress = progress.coerceIn(0f, 1f),
                        key = "android-$articleId-$startedAt",
                        context = context,
                    ),
                ),
            )
        }
    }

    private suspend fun send(events: List<StatsEvent>) = mutex.withLock {
        val serializer = ListSerializer(StatsEvent.serializer())
        val waiting = runCatching { json.decodeFromString(serializer, preferences.pendingStatsEvents()) }.getOrDefault(emptyList())
        val all = (waiting + events).takeLast(MAX_QUEUE)
        val failed = try {
            all.chunked(BATCH).forEach { api.postStatsEvents(StatsEventsBody(it)) }
            emptyList()
        } catch (_: IOException) {
            all
        } catch (_: retrofit2.HttpException) {
            // Server ohne Statistik (404) oder abgelehnt: nicht ewig wiederholen.
            emptyList()
        }
        preferences.setPendingStatsEvents(if (failed.isEmpty()) "" else json.encodeToString(serializer, failed))
    }

    private fun StatsContext.with(location: Location?): StatsContext = if (location == null) {
        this
    } else {
        copy(
            lat = location.latitude,
            lon = location.longitude,
            accuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else null,
        )
    }

    private companion object {
        const val MIN_SECONDS = 3
        const val MAX_QUEUE = 500
        const val BATCH = 100
    }
}
