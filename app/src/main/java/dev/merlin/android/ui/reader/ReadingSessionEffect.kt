package dev.merlin.android.ui.reader

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.merlin.android.stats.StatsService
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay

private const val IDLE_MS = 3 * 60_000L

private class ReadingSession(private val articleId: Int, private val statsService: StatsService) {
    private var startedAt = 0L
    private var seconds = 0
    private var location: Deferred<android.location.Location?>? = null

    fun tick() {
        if (seconds == 0) {
            startedAt = System.currentTimeMillis() / 1000
            location = statsService.measure()
        }
        seconds++
    }

    fun flush(progress: Float) {
        location?.let { statsService.reportReading(articleId, startedAt, seconds, progress, it) }
        seconds = 0
        location = null
    }
}

/**
 * Zählt die Lesezeit eines Artikels für die Statistik: solange der Reader sichtbar ist und sich in
 * den letzten drei Minuten etwas getan hat, oder solange vorgelesen bzw. selbst gescrollt wird.
 */
@Composable
internal fun ReadingSessionEffect(
    articleId: Int,
    statsService: StatsService,
    progress: () -> Float,
    playing: Boolean,
    lastTouchMs: () -> Long,
) {
    val session = remember(articleId) { ReadingSession(articleId, statsService) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentPlaying by rememberUpdatedState(playing)
    val currentProgress by rememberUpdatedState(progress)
    val currentLastTouch by rememberUpdatedState(lastTouchMs)

    LaunchedEffect(session) {
        var lastProgress = currentProgress()
        var lastActivity = SystemClock.elapsedRealtime()
        while (true) {
            delay(1_000)
            val now = SystemClock.elapsedRealtime()
            val position = currentProgress()
            if (position != lastProgress) {
                lastProgress = position
                lastActivity = now
            }
            val visible = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            val active = visible && now - maxOf(lastActivity, currentLastTouch()) < IDLE_MS
            if (currentPlaying || active) session.tick()
        }
    }

    DisposableEffect(session, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !currentPlaying) session.flush(currentProgress())
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            session.flush(currentProgress())
        }
    }
}
