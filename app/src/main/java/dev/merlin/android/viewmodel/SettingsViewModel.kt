package dev.merlin.android.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.merlin.android.update.AppUpdater
import dev.merlin.android.update.UpdateState
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.R
import dev.merlin.android.data.ArticleCacheService
import dev.merlin.android.data.GeniosLibraryStore
import dev.merlin.android.data.HighlightCacheService
import dev.merlin.android.data.ImageCacheService
import dev.merlin.android.data.LocalStorageService
import dev.merlin.android.data.MediaPositionStore
import dev.merlin.android.data.MutationDao
import dev.merlin.android.data.PendingHighlightMutationDao
import dev.merlin.android.data.PdfCacheService
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.data.ReminderService
import dev.merlin.android.models.ReminderTimes
import dev.merlin.android.data.SettingsSyncQueue
import dev.merlin.android.data.userMessage
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.network.CredentialsStore
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.ui.components.clearLoginWebSession
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/**
 * Äquivalent zu `SettingsView.swift`: Konto (Verbindungstest, Abmelden), App-Präferenzen
 * mit Server-Sync, Löschfrist, Cache und Speicherplatz. Angemeldet wird nur im
 * `OnboardingScreen` – die Einstellungen sind ohne Konto gar nicht erreichbar.
 *
 * `preferencesStore` ist public, analog zum bestehenden `ArticleReaderViewModel.preferencesStore`-
 * Pattern (siehe `AppearanceSheet.kt`): die UI liest dessen reaktive `Flow`s direkt per
 * `collectAsState()`, Schreibzugriffe laufen aber über die Setter hier, damit nach jeder
 * sync-fähigen Änderung automatisch [syncPreferences] aufgerufen wird (Äquivalent zu
 * `SettingsView.syncPreferences()`).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val preferencesStore: PreferencesStore,
    private val credentialsStore: CredentialsStore,
    private val appUpdater: AppUpdater,
    private val api: MerlinApi,
    private val geniosLibraryStore: GeniosLibraryStore,
    private val articleCacheService: ArticleCacheService,
    private val imageCacheService: ImageCacheService,
    private val pdfCacheService: PdfCacheService,
    private val highlightCacheService: HighlightCacheService,
    private val settingsSyncQueue: SettingsSyncQueue,
    private val mediaPositionStore: MediaPositionStore,
    private val reminderService: ReminderService,
    private val localStorageService: LocalStorageService,
    private val mutationDao: MutationDao,
    private val highlightMutationDao: PendingHighlightMutationDao,
) : ViewModel() {

    /** Äquivalent zu `SettingsView.TestResult` (Swift-Enum). */
    sealed class TestResult {
        data class Success(val message: String) : TestResult()
        data class Failure(val message: String) : TestResult()
    }

    // Ändern sich nicht, solange der Screen offen ist (Anmelden geht nur im Onboarding).
    val serverUrl: String = credentialsStore.nextcloudUrl
    val username: String = credentialsStore.username
    val isConfigured: Boolean get() = credentialsStore.isConfigured

    /** Dateien-Ansichten gibt es nur mit der Nextcloud-App. */
    val supportsNextcloudOnlyFeatures: Boolean get() = credentialsStore.supportsNextcloudOnlyFeatures

    /** Löschfrist laut Server; `null` = noch nicht geladen oder Server ohne Löschfrist. */
    data class Retention(
        val days: Int,
        val favoritesDays: Int,
        val maxDays: Int,
        val favoritesMaxDays: Int,
    )

    private val _retention = MutableStateFlow<Retention?>(null)
    val retention: StateFlow<Retention?> = _retention.asStateFlow()

    private val _retentionSaveFailed = MutableStateFlow(false)
    val retentionSaveFailed: StateFlow<Boolean> = _retentionSaveFailed.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _testResult = MutableStateFlow<TestResult?>(null)
    val testResult: StateFlow<TestResult?> = _testResult.asStateFlow()

    private val _cacheCleared = MutableStateFlow(false)
    val cacheCleared: StateFlow<Boolean> = _cacheCleared.asStateFlow()

    /** Speicheranzeige: `null`, solange noch geladen wird (Server) bzw. gerechnet wird (lokal). */
    private val _serverStorageBytes = MutableStateFlow<Long?>(null)
    val serverStorageBytes: StateFlow<Long?> = _serverStorageBytes.asStateFlow()

    private val _serverStorageError = MutableStateFlow(false)
    val serverStorageError: StateFlow<Boolean> = _serverStorageError.asStateFlow()

    private val _localStorageBytes = MutableStateFlow<Long?>(null)
    val localStorageBytes: StateFlow<Long?> = _localStorageBytes.asStateFlow()

    private var storageJob: Job? = null

    /** Misst lokal neu und fragt den Server (ohne Konto nur lokal). */
    private fun loadStorageUsage() {
        storageJob?.cancel()
        _serverStorageBytes.value = null
        _serverStorageError.value = false
        storageJob = viewModelScope.launch {
            _localStorageBytes.value = localStorageService.totalCacheBytes()
            if (!credentialsStore.isConfigured) return@launch
            try {
                _serverStorageBytes.value = api.getStorageUsage().totalBytes
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _serverStorageError.value = true
            }
        }
    }

    /**
     * Äquivalent zu `SettingsView.swift`'s `.task`-Block (siehe dort Zeile ~308):
     * beim Öffnen der Settings werden die Server-Werte gezogen und per
     * `loadFromServer` lokal übernommen ("Server gewinnt"). Ohne diesen Aufruf war
     * `PreferencesStore.loadFromServer()` totes Pendant – Android hat nie etwas vom
     * Server gepullt, sondern bei jedem `syncPreferences()` nur lokale (Default-)
     * Werte hochgeschrieben. Das war die eigentliche Ursache dafür, dass eine am
     * Web-UI/iOS gesetzte Akzentfarbe auf Android nie ankam.
     */
    init {
        loadStorageUsage()
        viewModelScope.launch {
            if (credentialsStore.isConfigured) {
                runCatching { api.getSettings() }.getOrNull()?.let { preferencesStore.loadFromServer(it) }
                loadRetention()
            }
        }
    }

    private suspend fun loadRetention() {
        val raw = runCatching { api.getRawSettings() }.getOrNull() ?: return
        fun int(key: String) = (raw[key] as? JsonPrimitive)?.content?.toIntOrNull()
        // Ohne dieses Feld kennt der Server keine Löschfrist (wie `RetentionStore` auf iOS).
        if (int("retentionEffectiveDays") == null) return
        _retention.value = Retention(
            days = int("retentionDays") ?: 0,
            favoritesDays = int("retentionFavoritesDays") ?: 0,
            maxDays = int("retentionMaxDays") ?: 0,
            favoritesMaxDays = int("retentionFavoritesMaxDays") ?: 0,
        )
    }

    /**
     * Speichert nur online und nur den geänderten Wert, nie über [SettingsSyncQueue]: eine
     * Frist löscht Daten, ein später nachgeschickter alter Stand darf keine neuere ersetzen.
     */
    fun setRetentionDays(favorites: Boolean, days: Int) {
        viewModelScope.launch {
            _retentionSaveFailed.value = false
            try {
                val key = if (favorites) "retentionFavoritesDays" else "retentionDays"
                api.updateRawSettings(mapOf(key to days.toString()))
                loadRetention()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _retentionSaveFailed.value = true
            }
        }
    }

    val supportsSelfUpdate: Boolean get() = appUpdater.isSupported
    val updateState: StateFlow<UpdateState> = appUpdater.state

    /** Einschalten prüft sofort, Ausschalten räumt einen offenen Update-Dialog weg. */
    fun setUpdateChecksEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setUpdateChecksEnabled(enabled)
            if (enabled) appUpdater.check() else appUpdater.dismiss()
        }
    }

    fun checkForUpdate() = appUpdater.check()

    fun setOfflineAudioDays(days: Int) {
        viewModelScope.launch { preferencesStore.setOfflineAudioDays(days) }
    }

    /**
     * Äquivalent zu `SettingsView.logout()`: löscht alles, was zum angemeldeten Konto gehört,
     * samt Browser-Session der Login-WebView, damit beim nächsten Login ein anderer
     * Nutzer gewählt werden kann und nichts gegen ein anderes Konto abgespielt wird.
     */
    fun logout() {
        clearLoginWebSession()
        viewModelScope.launch {
            // Die Zugangsdaten zuletzt: sobald sie weg sind, verschwindet dieser Screen samt Scope.
            preferencesStore.setNeedsSettingsSync(false)
            reminderService.removeAll()
            mutationDao.clear()
            highlightMutationDao.clear()
            clearLocalContent()
            geniosLibraryStore.clear()
            credentialsStore.clearCredentials()
        }
    }

    /** Alles Zwischengespeicherte; offene Änderungen und Erinnerungen bleiben. */
    private suspend fun clearLocalContent() {
        preferencesStore.clearReadingPositions()
        mediaPositionStore.clear()
        preferencesStore.clearCachedListMeta()
        articleCacheService.clear()
        imageCacheService.clear()
        pdfCacheService.clear()
        highlightCacheService.clear()
    }

    /** Äquivalent zu `SettingsView.testConnection()`. */
    fun testConnection() {
        _isTestingConnection.value = true
        _testResult.value = null
        viewModelScope.launch {
            _testResult.value = try {
                // Kein dediziertes `/test`-Endpoint im Backend (`MerlinAPI.testConnection()`
                // auf iOS ruft ebenfalls nur einen leichten, bereits authentifizierten
                // GET-Call auf) – `getSettings()` validiert hier Basic-Auth + Erreichbarkeit.
                api.getSettings()
                TestResult.Success(context.getString(R.string.android_settings_testConnection_success))
            } catch (e: Exception) {
                TestResult.Failure(e.userMessage(context) ?: context.getString(R.string.android_settings_testConnection_failed))
            }
            _isTestingConnection.value = false
        }
    }

    fun setDefaultFilter(value: ArticleFilter) = viewModelScope.launch {
        preferencesStore.setDefaultFilter(value)
        syncPreferences()
    }

    fun setReminderTimes(value: ReminderTimes) = viewModelScope.launch {
        preferencesStore.setReminderTimes(value)
        syncPreferences()
    }

    fun setSaveProgress(value: Boolean) = viewModelScope.launch {
        preferencesStore.setSaveProgress(value)
        syncPreferences()
    }

    fun setResumeOnOpen(value: Boolean) = viewModelScope.launch {
        preferencesStore.setResumeOnOpen(value)
        syncPreferences()
    }

    /** Kein Server-Feld in `Settings` (Swift-Pendant ist ebenfalls rein lokal) – kein [syncPreferences]-Aufruf nötig. */
    fun setPrefetchWifiOnly(value: Boolean) = viewModelScope.launch {
        preferencesStore.setPrefetchImagesOnWifiOnly(value)
    }

    /** Rein lokal (Speicherkapazität ist pro Gerät unterschiedlich) – kein [syncPreferences]-Aufruf nötig. */
    fun setCacheRetentionDays(value: Int) = viewModelScope.launch {
        preferencesStore.setCacheRetentionDays(value)
    }

    /** Äquivalent zu iOS' `@AppStorage("merlin_developer_mode")` – rein lokal, kein Server-Sync. */
    fun setDeveloperMode(value: Boolean) = viewModelScope.launch {
        preferencesStore.setDeveloperMode(value)
    }

    /**
     * Äquivalent zu `SettingsView.syncPreferences()`: pusht die aktuellen Präferenzen. Ein echter
     * Verbindungsfehler (`IOException`) markiert [SettingsSyncQueue] für einen späteren Retry
     * (Äquivalent zu iOS' `SettingsSyncQueue.shared.markDirty()`), statt den Push wie zuvor
     * stillschweigend zu verlieren – der lokale Wert bleibt in jedem Fall sofort gesetzt.
     */
    private suspend fun syncPreferences() {
        try {
            api.updateSettings(preferencesStore.toServerSettings())
        } catch (e: Exception) {
            if (e is IOException) {
                settingsSyncQueue.markDirty()
                settingsSyncQueue.scheduleRetry()
            }
        }
    }

    /**
     * Leert den Zwischenspeicher. Die Anmeldung bleibt.
     */
    fun clearCache() {
        viewModelScope.launch {
            _cacheCleared.value = false
            clearLocalContent()
            loadStorageUsage()
            _cacheCleared.value = true
        }
    }
}
