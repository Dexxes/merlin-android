package dev.merlin.android.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.merlin.android.data.FirstRunStore
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.data.SettingsSyncQueue
import dev.merlin.android.network.MerlinApi
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/**
 * Schritt „Kurz einrichten“. Alle Änderungen bleiben hier (und überstehen so eine Drehung), bis
 * „Weiter“ sie speichert; „Überspringen“ schickt nichts an den Server. Nur die Bibliotheksauswahl
 * speichert der Genios-Picker wie überall sofort.
 */
@HiltViewModel
class SetupViewModel @Inject constructor(
    private val api: MerlinApi,
    private val preferencesStore: PreferencesStore,
    private val settingsSyncQueue: SettingsSyncQueue,
    private val firstRunStore: FirstRunStore,
) : ViewModel() {

    /** Löschfrist laut Server; Tage `0` = keine Frist bzw. keine Vorgabe. */
    data class Retention(
        val days: Int,
        val favoritesDays: Int,
        val maxDays: Int,
        val favoritesMaxDays: Int,
        val effectiveDays: Int,
        val favoritesEffectiveDays: Int,
        /** Der Server will, dass auf die Frist hingewiesen wird. */
        val noticeRequired: Boolean,
    )

    data class State(
        val isLoaded: Boolean = false,
        val accentColorHex: String = "#FF3B30",
        /** `null`, wenn der Server keine Löschfrist hat. */
        val retention: Retention? = null,
        /** Gewählte Fristen, `null` = unverändert. */
        val newDays: Int? = null,
        val newFavoritesDays: Int? = null,
        val isSaving: Boolean = false,
        val saveFailed: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var originalAccent = "#FF3B30"
    private var loadStarted = false

    /** Lädt die Server-Einstellungen; scheitert das, entfällt der Schritt ganz. */
    fun load() {
        if (loadStarted) return
        loadStarted = true
        viewModelScope.launch {
            try {
                val settings = api.getSettings()
                val raw = api.getRawSettings()
                // Inzwischen übersprungen: nichts mehr übernehmen.
                if (firstRunStore.step.value == FirstRunStore.Step.ARTICLE) return@launch
                preferencesStore.loadFromServer(settings)
                originalAccent = preferencesStore.accentProgressColorHex.first()

                fun int(key: String) = (raw[key] as? JsonPrimitive)?.content?.toIntOrNull()
                // Ohne dieses Feld kennt der Server keine Löschfrist (wie `RetentionStore` auf iOS).
                val retention = int("retentionEffectiveDays")?.let { effective ->
                    val notice = (raw["retentionNoticeRequired"] as? JsonPrimitive)?.content
                    Retention(
                        days = int("retentionDays") ?: 0,
                        favoritesDays = int("retentionFavoritesDays") ?: 0,
                        maxDays = int("retentionMaxDays") ?: 0,
                        favoritesMaxDays = int("retentionFavoritesMaxDays") ?: 0,
                        effectiveDays = effective,
                        favoritesEffectiveDays = int("retentionFavoritesEffectiveDays") ?: 0,
                        noticeRequired = notice == "1" || notice == "true",
                    )
                }
                _state.update { it.copy(isLoaded = true, accentColorHex = originalAccent, retention = retention) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                skip()
            }
        }
    }

    fun setAccentColor(hex: String) = _state.update { it.copy(accentColorHex = hex) }

    fun setRetentionDays(favorites: Boolean, days: Int) = _state.update {
        if (favorites) it.copy(newFavoritesDays = days) else it.copy(newDays = days)
    }

    fun skip() = firstRunStore.setStep(FirstRunStore.Step.ARTICLE)

    /** „Weiter“: nur tatsächlich Geändertes speichern, der Löschfrist-Hinweis gilt als bestätigt. */
    fun save() {
        val current = _state.value
        if (!current.isLoaded || current.isSaving) return
        _state.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val retention = current.retention
            if (retention != null) {
                // Nur online und direkt, nie über die [SettingsSyncQueue]: eine Frist löscht Daten.
                val changes = buildMap {
                    current.newDays?.takeIf { it != retention.days }?.let { put("retentionDays", it.toString()) }
                    current.newFavoritesDays?.takeIf { it != retention.favoritesDays }
                        ?.let { put("retentionFavoritesDays", it.toString()) }
                }
                try {
                    if (changes.isNotEmpty()) api.updateRawSettings(changes)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(isSaving = false, saveFailed = true) }
                    return@launch
                }
                if (retention.noticeRequired) {
                    try {
                        api.acknowledgeRetentionNotice()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Unkritisch: dann weist die Web-Oberfläche noch einmal darauf hin.
                    }
                }
            }
            if (!current.accentColorHex.equals(originalAccent, ignoreCase = true)) {
                preferencesStore.setAccentProgressColorHex(current.accentColorHex)
                try {
                    api.updateRawSettings(mapOf("accentColor" to current.accentColorHex))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is IOException) {
                        settingsSyncQueue.markDirty()
                        settingsSyncQueue.scheduleRetry()
                    }
                }
            }
            _state.update { it.copy(isSaving = false) }
            firstRunStore.setStep(FirstRunStore.Step.ARTICLE)
        }
    }
}
