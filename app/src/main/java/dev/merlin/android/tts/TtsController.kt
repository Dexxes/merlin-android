package dev.merlin.android.tts

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.R
import dev.merlin.android.models.Article
import dev.merlin.android.network.NetworkModule
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Steuert das Vorlesen aus der Oberfläche. Der Player selbst lebt im [TtsService], damit die
 * Wiedergabe bei ausgeschaltetem Bildschirm weiterläuft. Nur vom Main-Thread aus benutzen.
 */
@Singleton
class TtsController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: TtsStore,
    private val offlineAudio: OfflineAudioStore,
) {
    val state: StateFlow<TtsState> = store.state.asStateFlow()

    private var future: ListenableFuture<MediaController>? = null

    fun start(article: Article, spot: ReadAloudSpot? = null) {
        val lang = TtsLanguage.detect(article.excerpt ?: article.title, Locale.getDefault().language)
        store.state.value = TtsState(
            articleId = article.id,
            title = article.title,
            lang = lang,
            isLoading = true,
            stepRes = R.string.tts_step_preparingText,
            // Ersatz, bis der Server die Dauer nennt (siehe `TtsService`), wie iOS: 72 s je Lesezeit-Minute.
            totalMs = article.readingTime.takeIf { it > 0 }?.let { (it * 72_000L * (1 - (spot?.pos ?: 0.0))).toLong() },
        )
        // Heruntergeladenes Audio spielt ohne Netz. „Ab hier vorlesen“ kommt immer vom
        // Server, die Datei enthält den ganzen Artikel.
        val local = if (spot == null) offlineAudio.localFile(article.id) else null
        val uri = local?.toUri() ?: "${NetworkModule.PLACEHOLDER_BASE_URL}api/articles/${article.id}/tts?lang=$lang".toUri()
            .buildUpon()
            .apply {
                if (spot != null) {
                    appendQueryParameter("from", spot.from)
                    appendQueryParameter("pos", String.format(Locale.ROOT, "%.4f", spot.pos))
                }
            }
            .build()
        val item = MediaItem.Builder()
            .setMediaId(article.id.toString())
            // Die URI selbst kommt nicht durch die Session, siehe `onAddMediaItems` im Service.
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(article.title).setArtist(article.siteName).build(),
            )
            .build()
        withController { controller ->
            // Inzwischen gestoppt oder ein anderer Artikel gewählt?
            if (store.state.value.articleId != article.id) return@withController
            controller.setMediaItem(item)
            controller.prepare()
            controller.play()
        }
    }

    fun togglePlayPause() = withController { if (it.playWhenReady) it.pause() else it.play() }

    fun stop() {
        store.state.value = TtsState()
        if (future != null) {
            withController { it.sendCustomCommand(TtsService.STOP_COMMAND, Bundle.EMPTY) }
        }
    }

    private fun withController(action: (MediaController) -> Unit) {
        val pending = future ?: MediaController.Builder(context, SessionToken(context, ComponentName(context, TtsService::class.java)))
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    future = null
                }
            })
            .buildAsync()
            .also { future = it }
        pending.addListener(
            {
                runCatching { pending.get() }
                    .onSuccess(action)
                    .onFailure { error ->
                        future = null
                        store.state.update {
                            if (it.isActive) {
                                it.copy(isLoading = false, errorRes = R.string.tts_error_download, errorArg = error.message.orEmpty())
                            } else {
                                it
                            }
                        }
                    }
            },
            ContextCompat.getMainExecutor(context),
        )
    }
}
