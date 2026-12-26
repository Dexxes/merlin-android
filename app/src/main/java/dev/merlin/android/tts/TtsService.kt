package dev.merlin.android.tts

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import dev.merlin.android.MainActivity
import dev.merlin.android.R
import dev.merlin.android.network.NotConfiguredException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient

/**
 * Spielt den MP3-Stream von `…/articles/{id}/tts` als Medienwiedergabe im Vordergrund
 * (iOS: `PiperAudioService`). media3 zeigt dazu die Benachrichtigung mit Play/Pause und
 * Stopp. Die Anfrage läuft über den OkHttp-Client der App, Server-Adresse, Standalone-Pfad
 * und Anmeldung kommen also aus dessen Interceptors.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class TtsService : MediaSessionService() {

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var store: TtsStore

    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())

    private val tick = object : Runnable {
        override fun run() {
            store.state.update { if (it.isActive) it.copy(elapsedMs = player.currentPosition) else it }
            handler.postDelayed(this, TICK_MS)
        }
    }

    /** Ladeschritte wie iOS; läuft auf dem Lade-Thread. */
    private val transferListener = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) =
            setStep(R.string.tts_step_sendingText)

        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            setStep(R.string.tts_step_generatingAudio)
            // Schätzung des Servers in Sekunden (merlin-nextcloud, `X-Merlin-Audio-Duration`).
            val seconds = (source as? HttpDataSource)?.responseHeaders?.entries
                ?.firstOrNull { it.key.equals(DURATION_HEADER, ignoreCase = true) }
                ?.value?.firstOrNull()?.toLongOrNull()
            if (seconds != null && seconds > 0) {
                store.state.update { if (it.isActive) it.copy(totalMs = seconds * 1000) else it }
            }
        }

        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) = Unit

        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    }

    private fun setStep(res: Int) {
        store.state.update { if (it.isLoading) it.copy(stepRes = res) else it }
    }

    override fun onCreate() {
        super.onCreate()
        // Zwischen zwei Sätzen kann der Server länger rechnen als die 10 s Standard-Timeout.
        val client = okHttpClient.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
        val dataSource = OkHttpDataSource.Factory(client).setTransferListener(transferListener)
        // Der Stream lässt sich nicht fortsetzen: ein neuer Versuch spräche den Artikel erneut.
        val noRetry = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long = C.TIME_UNSET
        }
        // Die ganze MP3 sofort laden, sonst bliebe die Verbindung beim Puffern und in Pausen
        // liegen und Server oder Proxy kappten sie.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(MAX_BUFFER_MS, MAX_BUFFER_MS, START_BUFFER_MS, REBUFFER_MS)
            .setTargetBufferBytes(MAX_BUFFER_BYTES)
            .build()
        // Der Stream nennt keine Länge: mit Index-Seeking kennt der Player sie, sobald alles geladen ist.
        val extractors = DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(this, extractors)
                    .setDataSourceFactory(dataSource)
                    .setLoadErrorHandlingPolicy(noRetry),
            )
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(playerListener)

        val stopButton = CommandButton.Builder(CommandButton.ICON_STOP)
            .setSessionCommand(STOP_COMMAND)
            .setDisplayName(getString(R.string.articleReader_sideMenu_stopReadAloud))
            .build()
        session = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(ImmutableList.of(stopButton))
            .build()
    }

    private val playerListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            val duration = player.duration
            if (duration != C.TIME_UNSET && duration > 0) {
                store.state.update { if (it.isActive) it.copy(totalMs = duration) else it }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> store.state.update { it.copy(isLoading = false) }
                Player.STATE_ENDED -> stopReading(clearState = true)
                else -> Unit
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            store.state.update { it.copy(isPaused = !playWhenReady) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            handler.removeCallbacks(tick)
            if (isPlaying) handler.post(tick)
        }

        override fun onPlayerError(error: PlaybackException) {
            val causes = generateSequence(error.cause) { it.cause }.toList()
            val status = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
            store.state.update {
                when {
                    !it.isActive -> it
                    status != null -> it.copy(isLoading = false, errorRes = R.string.tts_error_server, errorArg = status.responseCode)
                    causes.any { cause -> cause is NotConfiguredException } ->
                        it.copy(isLoading = false, errorRes = R.string.tts_error_notConfigured, errorArg = null)
                    else -> it.copy(
                        isLoading = false,
                        errorRes = R.string.tts_error_download,
                        errorArg = causes.lastOrNull()?.message ?: error.errorCodeName,
                    )
                }
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            // Der Dienst ist exportiert: nur die App selbst und das System dürfen steuern.
            if (controller.packageName != packageName && !controller.isTrusted) {
                return MediaSession.ConnectionResult.reject()
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(STOP_COMMAND).build(),
                )
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            // Die App selbst hat den Stand schon geleert und startet vielleicht gerade neu;
            // nur beim Stopp aus der Benachrichtigung leert ihn der Service.
            if (customCommand == STOP_COMMAND) {
                stopReading(clearState = session.isMediaNotificationController(controller))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            // Die Anfrage trägt die Anmeldedaten: Adressen nimmt der Dienst nur von der App selbst an.
            if (controller.packageName != packageName) {
                return Futures.immediateFailedFuture(UnsupportedOperationException())
            }
            mediaItems.firstOrNull()?.mediaId?.toIntOrNull()?.let { mediaSession.setSessionActivity(openArticle(it)) }
            return Futures.immediateFuture(
                mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList(),
            )
        }
    }

    /** Tipp auf die Benachrichtigung öffnet den vorgelesenen Artikel. */
    private fun openArticle(articleId: Int): PendingIntent = PendingIntent.getActivity(
        this,
        REQUEST_OPEN_ARTICLE,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_ARTICLE_ID, articleId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopReading(clearState: Boolean) {
        if (clearState) store.state.value = TtsState()
        player.stop()
        player.clearMediaItems()
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        session?.release()
        session = null
        player.release()
        store.state.value = TtsState()
        super.onDestroy()
    }

    companion object {
        val STOP_COMMAND = SessionCommand("dev.merlin.android.tts.STOP", Bundle.EMPTY)
        private const val REQUEST_OPEN_ARTICLE = -1000
        private const val DURATION_HEADER = "X-Merlin-Audio-Duration"
        private const val TICK_MS = 250L
        private const val MAX_BUFFER_MS = 3 * 60 * 60 * 1000
        private const val MAX_BUFFER_BYTES = 64 * 1024 * 1024
        private const val START_BUFFER_MS = 2_000
        private const val REBUFFER_MS = 4_000
    }
}
