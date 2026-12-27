package dev.merlin.android.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.merlin.android.R
import dev.merlin.android.tts.TtsState

/** Stand des Download-Symbols im Vorlese-Player. */
internal enum class AudioDownload { NONE, LOADING, STORED }

/**
 * Vorlese-Player des Readers (iOS: `piperSpeechPanel`): flache Kapsel in der Akzentfarbe am
 * Dock. Während des Ladens bzw. bei einem Fehler stehen Spinner und Schritt bzw. die Meldung
 * in derselben Zeile, ✕ beendet die Wiedergabe.
 */
@Composable
internal fun TtsPanel(
    state: TtsState,
    accentColor: Color,
    onAccentColor: Color,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    download: AudioDownload? = null,
    downloadProgress: Int? = null,
    onDownloadClick: () -> Unit = {},
) {
    Surface(
        shape = CircleShape,
        color = accentColor.copy(alpha = 0.97f),
        contentColor = onAccentColor,
        shadowElevation = 8.dp,
        modifier = modifier.widthIn(max = 500.dp).fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(48.dp).padding(horizontal = 6.dp),
        ) {
            val error = state.errorRes
            when {
                error != null -> {
                    Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.padding(start = 8.dp))
                    Text(
                        stringResource(error, *listOfNotNull(state.errorArg).toTypedArray()),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                state.isLoading -> {
                    CircularProgressIndicator(
                        color = onAccentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.padding(start = 10.dp).size(18.dp),
                    )
                    Text(
                        stringResource(state.stepRes ?: R.string.articleReader_ttsPanel_preparing),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                else -> {
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = stringResource(
                                if (state.isPaused) R.string.articleReader_handsFree_resume else R.string.articleReader_handsFree_pause,
                            ),
                        )
                    }
                    Text(formatTime(state.elapsedMs), style = MaterialTheme.typography.labelSmall)
                    LinearProgressIndicator(
                        progress = { state.progress },
                        color = onAccentColor,
                        trackColor = onAccentColor.copy(alpha = 0.35f),
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier.weight(1f),
                    )
                    state.totalMs?.let { Text(formatTime(it), style = MaterialTheme.typography.labelSmall) }
                    when (download) {
                        null -> Unit
                        AudioDownload.LOADING -> DownloadProgress(downloadProgress, onAccentColor)
                        AudioDownload.NONE, AudioDownload.STORED -> IconButton(onClick = onDownloadClick) {
                            val stored = download == AudioDownload.STORED
                            Icon(
                                if (stored) Icons.Filled.CheckCircle else Icons.Filled.Download,
                                contentDescription = stringResource(
                                    if (stored) R.string.tts_offline_remove else R.string.tts_offline_download,
                                ),
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onStop) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.articleReader_sideMenu_stopReadAloud))
            }
        }
    }
}

/** Ring mit Prozentzahl; ohne Zahl (noch keine Daten) dreht er nur. */
@Composable
private fun DownloadProgress(percent: Int?, color: Color) {
    val description = stringResource(R.string.tts_offline_downloading)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(28.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        val modifier = Modifier.matchParentSize()
        if (percent == null) {
            CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = modifier)
        } else {
            CircularProgressIndicator(
                progress = { percent / 100f },
                color = color,
                trackColor = color.copy(alpha = 0.3f),
                strokeWidth = 2.dp,
                modifier = modifier,
            )
            Text("$percent", color = color, fontSize = 10.sp)
        }
    }
}

/** Mini-Player der Artikelliste (iOS: `persistentMiniPlayer`); ein Tipp öffnet den Artikel. */
@Composable
internal fun TtsMiniPlayer(
    state: TtsState,
    accentColor: Color,
    onOpen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.clickable(onClick = onOpen)) {
            HorizontalDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    state.title.ifEmpty { stringResource(R.string.articleList_miniPlayer_fallbackTitle) },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.isLoading) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else if (state.errorRes == null) {
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = stringResource(
                                if (state.isPaused) R.string.articleReader_handsFree_resume else R.string.articleReader_handsFree_pause,
                            ),
                        )
                    }
                }
                IconButton(onClick = onStop) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.articleReader_sideMenu_stopReadAloud))
                }
            }
            LinearProgressIndicator(
                progress = { state.progress },
                color = accentColor,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).height(3.dp),
            )
        }
    }
}

private fun formatTime(ms: Long): String = DateUtils.formatElapsedTime(ms / 1000)
