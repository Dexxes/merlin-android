package dev.merlin.android.tts

import android.content.Context
import androidx.annotation.StringRes
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.R
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.network.NetworkModule
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException

/** Stand der heruntergeladenen Vorlese-Audios (Artikel-IDs). */
data class OfflineAudioState(
    val stored: Set<Int> = emptySet(),
    val downloading: Set<Int> = emptySet(),
    /** Fortschritt laufender Downloads in Prozent (geschätzt, höchstens 99). */
    val progress: Map<Int, Int> = emptyMap(),
    @param:StringRes val errorRes: Int? = null,
    /** Platzhalter-Wert zu [errorRes]. */
    val errorArg: String? = null,
)

/**
 * Vorlese-Audio zum Offline-Hören in `filesDir/offline_audio/<articleId>.mp3`
 * (iOS: `OfflineAudioStore`).
 *
 * Wie lange eine Datei bleibt, wählt der Nutzer beim ersten Download
 * ([PreferencesStore.offlineAudioDays], je Gerät, 0 = bis zum Archivieren).
 * Archivieren und Löschen entfernen sie immer (`ArticleCacheService` meldet
 * beides), für Änderungen von anderen Geräten sorgt [reconcile].
 */
@Singleton
class OfflineAudioStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
    private val okHttpClient: OkHttpClient,
    private val api: MerlinApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<Int, Job>()
    private val directory get() = File(context.filesDir, "offline_audio")

    private val mutableState = MutableStateFlow(OfflineAudioState())
    val state = mutableState.asStateFlow()

    /** Zuletzt gelesene Aufbewahrung, für die synchrone Abfrage in [localFile]. */
    @Volatile
    private var days = 0

    init {
        scope.launch {
            preferencesStore.offlineAudioDays.collect {
                days = it ?: 0
                purgeExpired()
            }
        }
    }

    private fun file(articleId: Int) = File(directory, "$articleId.mp3")

    private fun isExpired(file: File): Boolean =
        days > 0 && System.currentTimeMillis() - file.lastModified() >= days * DAY_MS

    /** Die gespeicherte Datei, falls vorhanden und nicht abgelaufen. */
    fun localFile(articleId: Int): File? = file(articleId).takeIf { it.isFile && !isExpired(it) }

    /** Entfernt abgelaufene Dateien und Reste und liest den Bestand neu ein. */
    fun purgeExpired() {
        val kept = mutableSetOf<Int>()
        directory.listFiles().orEmpty().forEach { file ->
            val id = file.name.removeSuffix(".mp3").toIntOrNull()
            when {
                id == null -> if (System.currentTimeMillis() - file.lastModified() >= DAY_MS) file.delete()
                isExpired(file) -> file.delete()
                else -> kept += id
            }
        }
        mutableState.update { it.copy(stored = kept) }
    }

    fun remove(articleId: Int) {
        jobs.remove(articleId)?.cancel()
        file(articleId).delete()
        mutableState.update { it.copy(
            stored = it.stored - articleId,
            downloading = it.downloading - articleId,
            progress = it.progress - articleId,
        ) }
    }

    /**
     * Alles entfernen (Abmelden, Cache leeren): Artikel-IDs eines anderen Kontos
     * dürfen nie auf diese Dateien treffen.
     */
    fun clear() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        directory.deleteRecursively()
        mutableState.value = OfflineAudioState()
    }

    /**
     * Gleicht mit dem Server ab: Was anderswo archiviert oder gelöscht wurde,
     * verschwindet auch hier. Ohne Netz bleibt alles liegen.
     */
    fun reconcile() {
        scope.launch {
            purgeExpired()
            state.value.stored.forEach { id ->
                try {
                    if (api.getArticle(id).isArchived) remove(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    if (e.code() == 404) remove(id)
                } catch (e: Exception) {
                    // Offline o. ä.: später erneut.
                }
            }
        }
    }

    fun dismissError() = mutableState.update { it.copy(errorRes = null, errorArg = null) }

    fun download(articleId: Int, lang: String) {
        if (jobs[articleId]?.isActive == true) return
        mutableState.update { it.copy(downloading = it.downloading + articleId, errorRes = null) }
        jobs[articleId] = scope.launch {
            try {
                fetch(articleId, lang)
                ensureActive()
                mutableState.update { it.copy(stored = it.stored + articleId) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedServerException) {
                fail(R.string.tts_offline_unsupported, null)
            } catch (e: Exception) {
                fail(R.string.tts_offline_failed, e.message.orEmpty())
            }
            jobs.remove(articleId)
            mutableState.update { it.copy(downloading = it.downloading - articleId, progress = it.progress - articleId) }
        }
    }

    private fun fail(@StringRes res: Int, arg: String?) =
        mutableState.update { it.copy(errorRes = res, errorArg = arg) }

    private class UnsupportedServerException : IOException()

    /** `download=1` rendert den ganzen Artikel und streamt ihn; der Server behält nichts. */
    private fun CoroutineScope.fetch(articleId: Int, lang: String) {
        val request = Request.Builder()
            .url("${NetworkModule.PLACEHOLDER_BASE_URL}api/articles/$articleId/tts?lang=$lang&download=1")
            .build()
        // Bis die ersten Bytes kommen, wartet der Server ggf. auf den Vorlese-Dienst.
        val client = okHttpClient.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            // Ein alter Server streamt ohne Schlussmarke.
            if (response.header("X-Merlin-Audio-Marker") != "1") throw UnsupportedServerException()
            directory.mkdirs()
            val temp = File(directory, "$articleId.tmp")
            try {
                // Die Größe steht beim Streamen noch nicht fest: aus der geschätzten Dauer.
                val seconds = response.header("X-Merlin-Audio-Duration")?.toLongOrNull() ?: 0L
                temp.outputStream().use { out ->
                    copyWithProgress(response.body.byteStream(), out, seconds * BYTES_PER_SECOND, articleId)
                }
                stripEndMarker(temp)
                ensureActive()
                // Die Aufbewahrungsdauer zählt ab dem Download.
                temp.setLastModified(System.currentTimeMillis())
                if (!temp.renameTo(file(articleId))) throw IOException("cannot store file")
            } finally {
                temp.delete()
            }
        }
    }

    private fun CoroutineScope.copyWithProgress(
        input: InputStream,
        out: OutputStream,
        expected: Long,
        articleId: Int,
    ) {
        val buffer = ByteArray(8 * 1024)
        var received = 0L
        var shown = -1
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return
            out.write(buffer, 0, read)
            received += read
            if (expected <= 0) continue
            val percent = (received * 100 / expected).coerceAtMost(99).toInt()
            if (percent != shown && isActive) {
                shown = percent
                mutableState.update { it.copy(progress = it.progress + (articleId to percent)) }
            }
        }
    }

    /** Prüft die Schlussmarke und schneidet sie ab; fehlt sie, kam nicht alles an. */
    private fun stripEndMarker(file: File) {
        RandomAccessFile(file, "rw").use { handle ->
            val size = handle.length() - END_MARKER.length
            if (size <= 0) throw IOException("incomplete download")
            val tail = ByteArray(END_MARKER.length)
            handle.seek(size)
            handle.readFully(tail)
            if (String(tail, Charsets.US_ASCII) != END_MARKER) throw IOException("incomplete download")
            handle.setLength(size)
        }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
        /** TtsStreamService::END_MARKER auf dem Server. */
        /** MP3 mit 48 kbit/s (Vorgabe von merlin-tts). */
        const val BYTES_PER_SECOND = 6_000L
        const val END_MARKER = "MERLIN-AUDIO-END"
    }
}
