package dev.merlin.android.viewmodel

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.merlin.android.models.Article
import dev.merlin.android.tts.ReadAloudSpot
import dev.merlin.android.tts.TtsController
import javax.inject.Inject

/** Zugang der Screens zur App-weiten Vorlesefunktion ([TtsController]). */
@HiltViewModel
class TtsViewModel @Inject constructor(private val controller: TtsController) : ViewModel() {
    val state = controller.state

    fun toggleReadAloud(article: Article) {
        if (state.value.isActive) controller.stop() else controller.start(article)
    }

    /** „Ab hier vorlesen“: ersetzt eine laufende Wiedergabe. */
    fun readFrom(article: Article, spot: ReadAloudSpot) = controller.start(article, spot)

    fun togglePlayPause() = controller.togglePlayPause()

    fun stop() = controller.stop()
}
