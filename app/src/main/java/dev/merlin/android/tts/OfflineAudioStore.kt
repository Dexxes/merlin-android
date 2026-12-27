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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
        mutableState.update { it.copy(stored = it.stored - articleId, downloading = it.downloading - articleId) }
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
            mutableState.update { it.copy(downloading = it.downloading - articleId) }
        }
    }

    private fun fail(@StringRes res: Int, arg: String?) =
        mutableState.update { it.copy(errorRes = res, errorArg = arg) }

    private class UnsupportedServerException : IOException()

    /** `download=1` liefert nur die fertige Datei; solange der Server rendert, antwortet er 202. */
    private suspend fun CoroutineScope.fetch(articleId: Int, lang: String) {
        val request = Request.Builder()
            .url("${NetworkModule.PLACEHOLDER_BASE_URL}api/articles/$articleId/tts?lang=$lang&download=1")
            .build()
        val deadline = System.currentTimeMillis() + RENDER_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            ensureActive()
            val pending = okHttpClient.newCall(request).execute().use { response ->
                if (response.code == 202) return@use true
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                // Ein alter Server streamt hier live, ohne diesen Header.
                if (response.header("X-Merlin-Audio-Complete") != "1") throw UnsupportedServerException()
                directory.mkdirs()
                val temp = File(directory, "$articleId.tmp")
                try {
                    temp.outputStream().use { out -> response.body!!.byteStream().copyTo(out) }
                    val expected = response.body!!.contentLength()
                    if (expected >= 0 && temp.length() != expected) throw IOException("incomplete download")
                    ensureActive()
                    // Die Aufbewahrungsdauer zählt ab dem Download.
                    temp.setLastModified(System.currentTimeMillis())
                    if (!temp.renameTo(file(articleId))) throw IOException("cannot store file")
                } finally {
                    temp.delete()
                }
                false
            }
            if (!pending) return
            delay(RETRY_MS)
        }
        throw IOException("timeout")
    }

    private companion object {
        const val DAY_MS = 86_400_000L
        const val RETRY_MS = 3_000L
        const val RENDER_TIMEOUT_MS = 15 * 60 * 1000L
    }
}
