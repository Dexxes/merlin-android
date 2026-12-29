package dev.merlin.android.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.data.SettingsSyncQueue
import dev.merlin.android.models.ProgressEdge
import dev.merlin.android.models.ReaderFont
import dev.merlin.android.models.ReaderTheme
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.models.InstalledFontFamily
import dev.merlin.android.models.InstalledFonts
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Darstellung des Readers, geteilt zwischen Erscheinungsbild-Sheet und Einstellungen.
 * Geschrieben wird in den [PreferencesStore]; dessen Flows lösen im Reader den Neuaufbau aus.
 */
@HiltViewModel
class AppearanceViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val api: MerlinApi,
    private val settingsSyncQueue: SettingsSyncQueue,
) : ViewModel() {

    private fun <T> Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val readerTheme = preferencesStore.readerTheme.state(ReaderTheme.AUTO)
    val readerFont = preferencesStore.readerFont.state(ReaderFont.SYSTEM)
    val readerFontSize = preferencesStore.readerFontSize.state(17)
    val readerCustomFontFamily = preferencesStore.readerCustomFontFamily.state(null)
    val lineHeight = preferencesStore.lineHeight.state(1.6)
    val accentColorHex = preferencesStore.accentProgressColorHex.state("#FF3B30")
    val progressEdge = preferencesStore.progressEdge.state(ProgressEdge.LEFT)
    val paperTexture = preferencesStore.readerPaperTexture.state(true)
    val quoteMode = preferencesStore.readerQuoteMode.state(true)

    fun setReaderTheme(value: ReaderTheme) = synced { preferencesStore.setReaderTheme(value) }
    fun setReaderFontSize(value: Int) = synced { preferencesStore.setReaderFontSize(value) }
    fun setLineHeight(value: Double) = synced { preferencesStore.setLineHeight(value) }
    fun setAccentProgressColorHex(value: String) = synced { preferencesStore.setAccentProgressColorHex(value) }
    fun setProgressEdge(value: ProgressEdge) = synced { preferencesStore.setProgressEdge(value) }

    /** Voreinstellung wählen – hebt eine gewählte installierte Schrift auf. */
    fun selectPresetFont(font: ReaderFont) = synced {
        preferencesStore.setReaderCustomFontFamily(null)
        preferencesStore.setReaderFont(font)
    }

    /** Alle installierten Schriftfamilien (lazy geladen). */
    suspend fun installedFontFamilies(): List<InstalledFontFamily> =
        withContext(Dispatchers.IO) { runCatching { InstalledFonts.families() }.getOrDefault(emptyList()) }

    // Nur lokal: der Server kennt diese drei nicht.
    fun selectInstalledFont(family: String?) {
        viewModelScope.launch { preferencesStore.setReaderCustomFontFamily(family) }
    }

    fun setPaperTexture(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setReaderPaperTexture(enabled) }
    }

    fun setQuoteMode(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setReaderQuoteMode(enabled) }
    }

    /**
     * Lokal speichern und zum Server schicken. Ohne den Push überschriebe das nächste
     * „Server gewinnt“ beim App-Start die Auswahl; offline übernimmt [SettingsSyncQueue].
     */
    private fun synced(change: suspend () -> Unit) {
        viewModelScope.launch {
            change()
            try {
                api.updateSettings(preferencesStore.toServerSettings())
            } catch (e: Exception) {
                if (e is IOException) {
                    settingsSyncQueue.markDirty()
                    settingsSyncQueue.scheduleRetry()
                }
            }
        }
    }
}
