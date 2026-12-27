package dev.merlin.android.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.models.Article
import dev.merlin.android.tts.OfflineAudioStore
import dev.merlin.android.tts.ReadAloudSpot
import dev.merlin.android.tts.TtsController
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Zugang der Screens zur App-weiten Vorlesefunktion ([TtsController]). */
@HiltViewModel
class TtsViewModel @Inject constructor(
    private val controller: TtsController,
    private val offlineAudio: OfflineAudioStore,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {
    val state = controller.state
    val offlineState = offlineAudio.state
    val offlineAudioDays = preferencesStore.offlineAudioDays

    fun download(articleId: Int, lang: String) = offlineAudio.download(articleId, lang)

    /** Antwort auf die Frage beim ersten Download. */
    fun chooseRetentionAndDownload(days: Int, articleId: Int, lang: String) {
        viewModelScope.launch {
            preferencesStore.setOfflineAudioDays(days)
            offlineAudio.download(articleId, lang)
        }
    }

    fun removeDownload(articleId: Int) = offlineAudio.remove(articleId)

    fun dismissDownloadError() = offlineAudio.dismissError()

    fun toggleReadAloud(article: Article) {
        if (state.value.isActive) controller.stop() else controller.start(article)
    }

    /** „Ab hier vorlesen“: ersetzt eine laufende Wiedergabe. */
    fun readFrom(article: Article, spot: ReadAloudSpot) = controller.start(article, spot)

    fun togglePlayPause() = controller.togglePlayPause()

    fun stop() = controller.stop()
}
