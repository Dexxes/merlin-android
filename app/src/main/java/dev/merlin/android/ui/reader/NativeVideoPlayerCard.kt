package dev.merlin.android.ui.reader

import androidx.media3.common.AudioAttributes
import kotlin.math.abs
import kotlinx.coroutines.delay
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import dev.merlin.android.R
import dev.merlin.android.network.VideoStreamVariant
import dev.merlin.android.viewmodel.ArticleReaderViewModel

/**
 * ARD-, ZDF-, 3sat- und Arte-Mediathek-Artikel können vom Server (siehe `VideoStreamResolverService` in
 * merlin-nextcloud/merlin-server) in eine direkt abspielbare HLS-Stream-URL aufgelöst werden.
 * Dieser Host-Check entscheidet, ob es sich überhaupt lohnt, den `/video-stream`-Endpunkt für
 * einen Artikel anzufragen. Äquivalent zu `NativeVideoHost` in `NativeVideoPlayerView.swift`.
 */
object NativeVideoHost {
    private val hosts = listOf("ardmediathek.de", "zdf.de", "3sat.de", "arte.tv")

    fun matches(urlString: String): Boolean {
        val host = runCatching { Uri.parse(urlString)?.host }.getOrNull()?.lowercase() ?: return false
        return hosts.any { host == it || host.endsWith(".$it") }
    }
}

/**
 * Lädt und spielt den nativen ARD/ZDF/3sat/Arte-Stream für einen Artikel ab. Fragt den
 * `/video-stream`-Endpunkt nur einmal pro Artikel ab ([LaunchedEffect] auf `articleId`). Ist (noch)
 * kein Stream verfügbar (z. B. Sendung nicht mehr online oder wegen Jugendschutz erst abends
 * abrufbar), bleibt wie in `NativeVideoPlayerCard` (`NativeVideoPlayerView.swift`) das Titelbild
 * ohne Play-Symbol stehen: der Reader blendet es bei Mediathek-Artikeln im Text aus
 * (`ReaderHtmlBuilder.stripHeroImageIfShownAsVideoCover`), ohne Player fehlte es sonst ganz.
 *
 * **Architekturabweichung von iOS:** dort sitzt die Karte als scrollendes Element *innerhalb* der
 * äußeren `ScrollView`, direkt über dem `ArticleWebView`. Der Android-Reader rendert Header +
 * Artikeltext dagegen komplett als HTML in einer einzigen, selbst scrollenden `WebView` (siehe
 * `ReaderWebView`-Klassenkommentar) – ein natives Compose-Element lässt sich dort nicht
 * einbetten. Die Karte ist deshalb hier ein fixiertes Element *über* der `WebView`
 * ([ArticleReaderScreen]), analog zum bereits bestehenden `PaywallWarningBanner`-Overlay.
 */
@Composable
fun NativeVideoPlayerCard(
    articleId: Int,
    posterUrl: String?,
    modifier: Modifier = Modifier,
    viewModel: ArticleReaderViewModel = hiltViewModel(),
) {
    var variants by remember(articleId) { mutableStateOf<List<VideoStreamVariant>>(emptyList()) }
    var selectedIndex by remember(articleId) { mutableStateOf(0) }
    // Player-Cover (Poster) analog zum iOS-Original: bleibt sichtbar, bis der Nutzer auf Play
    // tippt, statt sofort einen schwarzen Player-Rahmen zu zeigen.
    var showCover by remember(articleId) { mutableStateOf(true) }
    var isFullScreen by remember { mutableStateOf(false) }
    var showVariantMenu by remember { mutableStateOf(false) }

    val context = LocalContext.current
    // Ein einziger ExoPlayer wird zwischen Inline- und Vollbild-`PlayerView` geteilt (siehe
    // `NativeVideoFullScreenView`-Kommentar im iOS-Original zum selben Muster mit `AVPlayer`),
    // damit Wiedergabeposition/-status beim Auf-/Zuklappen erhalten bleiben.
    // Mit Audiofokus: der Ton des Videos pausiert das Vorlesen und umgekehrt.
    val player = remember(articleId) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .build()
    }

    // Stand merken; erst nach dem Tipp aufs Cover, damit ein bloß geladener Player nichts überschreibt.
    fun persist(flush: Boolean) {
        val ended = player.playbackState == Player.STATE_ENDED
        if (showCover || (!ended && player.playbackState != Player.STATE_READY)) return
        val duration = if (player.duration == C.TIME_UNSET) 0.0 else player.duration / 1000.0
        viewModel.saveMediaPosition(if (ended) 0.0 else player.currentPosition / 1000.0, duration, flush)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) persist(flush = true)
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) persist(flush = false)
            }
        }
        player.addListener(listener)
        onDispose {
            persist(flush = true)
            viewModel.flushMediaPosition()
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        var last = 0L
        while (true) {
            delay(1_000)
            if (player.isPlaying && abs(player.currentPosition - last) >= 5_000) {
                last = player.currentPosition
                persist(flush = false)
            }
        }
    }

    LaunchedEffect(articleId) {
        val response = runCatching { viewModel.getVideoStream(articleId) }.getOrNull()
        val responseVariants = response?.variants
        if (response != null && response.available && !responseVariants.isNullOrEmpty()) {
            variants = responseVariants
            selectedIndex = (response.defaultIndex ?: 0).coerceIn(0, responseVariants.size - 1)
        }
    }

    LaunchedEffect(variants, selectedIndex) {
        val variant = variants.getOrNull(selectedIndex) ?: return@LaunchedEffect
        showCover = true
        player.setMediaItem(MediaItem.fromUri(variant.url))
        player.prepare()
        // Arte liefert mehrsprachige Untertitelspuren im selben Manifest — ohne explizite Auswahl
        // spielt ExoPlayer sonst keine oder die falsche Spur (siehe hls.js-Handling in
        // VideoPlayer.vue bzw. AVMediaSelectionGroup-Auswahl im iOS-Original, die dasselbe Ziel
        // mit AVKit-eigenen Mitteln erreicht).
        if (variant.subtitleLanguage != null) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setPreferredTextLanguage(variant.subtitleLanguage)
                .build()
        }
    }

    if (variants.isEmpty()) {
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl,
                imageLoader = viewModel.imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
        return
    }

    Column(
        modifier = modifier
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp)),
        ) {
            // Den Player gibt es erst nach dem Tipp aufs Play-Overlay.
            if (!showCover) AndroidView(
                factory = { PlayerView(it).apply { useController = true } },
                // Nur EIN `PlayerView` darf den geteilten `player` gleichzeitig halten – sonst
                // reißen sich Inline- und Vollbild-Ansicht bei jeder Recomposition gegenseitig die
                // Video-Surface weg (`PlayerView.setPlayer` bindet sie exklusiv an sich). Während
                // `isFullScreen` gehört sie dem Dialog unten, hier also `null`.
                update = { it.player = if (isFullScreen) null else player },
                modifier = Modifier.fillMaxSize(),
            )

            if (showCover) {
                if (posterUrl != null) {
                    AsyncImage(
                        model = posterUrl,
                        imageLoader = viewModel.imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                }
                val resumeAt = remember(articleId, selectedIndex) { viewModel.mediaPosition() }
                fun start() {
                    val position = viewModel.mediaPosition()
                    if (position > 1) player.seekTo((position * 1000).toLong())
                    showCover = false
                    player.play()
                }
                // Wie beim Audio-Player in der iOS-App: zeigt vor dem Start, wo es weitergeht.
                if (resumeAt > 1) {
                    Text(
                        stringResource(R.string.audioPlayer_resumeAt, formatPosition(resumeAt)),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = 44.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            .clickable { start() }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Icon(
                    Icons.Filled.PlayCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(54.dp)
                        .clickable { start() },
                )
            } else {
                // Vollbild-Umschalter erst sichtbar, sobald die Wiedergabe begonnen hat - auf dem
                // Cover würde er nur den Play-Tap stören (1:1 wie im iOS-Original).
                IconButton(
                    onClick = { isFullScreen = true },
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                ) {
                    Icon(Icons.Filled.Fullscreen, contentDescription = null, tint = Color.White)
                }
            }
        }

        if (variants.size > 1) {
            Box {
                TextButton(onClick = { showVariantMenu = true }) {
                    Text("${stringResource(R.string.articleReader_video_variant)}: ${variants[selectedIndex].label}")
                }
                DropdownMenu(expanded = showVariantMenu, onDismissRequest = { showVariantMenu = false }) {
                    variants.forEachIndexed { index, variant ->
                        DropdownMenuItem(
                            text = { Text(variant.label) },
                            onClick = {
                                persist(flush = false)
                                selectedIndex = index
                                showVariantMenu = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (isFullScreen) {
        Dialog(
            onDismissRequest = { isFullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { PlayerView(it).apply { useController = true } },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = { isFullScreen = false },
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.common_done),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

private fun formatPosition(seconds: Double): String {
    val total = seconds.toInt()
    val (h, m, s) = Triple(total / 3600, total % 3600 / 60, total % 60)
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
