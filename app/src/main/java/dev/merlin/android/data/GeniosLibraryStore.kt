package dev.merlin.android.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.di.ApplicationScope
import dev.merlin.android.models.GeniosLibrariesResponse
import dev.merlin.android.models.GeniosLibrary
import dev.merlin.android.models.GeniosSearch
import dev.merlin.android.network.MerlinApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bibliotheksausweise für „Bei Genios suchen“: die Liste vom Server (zwischengespeichert) und die
 * angehakten IDs (Einstellung `geniosLibraries`, mit Web und iOS synchron).
 *
 * Bewusst nicht Teil von [dev.merlin.android.network.Settings]: sonst überschriebe jede andere
 * gespeicherte Einstellung eine im Web geänderte Auswahl.
 */
@Singleton
class GeniosLibraryStore @Inject constructor(
    @ApplicationContext context: Context,
    private val api: MerlinApi,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("merlin_genios", Context.MODE_PRIVATE)
    private val pushMutex = Mutex()

    private val _libraries = MutableStateFlow(
        prefs.getString(KEY_LIBRARIES, null)
            ?.let { runCatching { json.decodeFromString<GeniosLibrariesResponse>(it).libraries }.getOrNull() }
            .orEmpty(),
    )
    val libraries: StateFlow<List<GeniosLibrary>> = _libraries.asStateFlow()

    private val _selectedIds = MutableStateFlow(GeniosSearch.selectedIds(prefs.getString(KEY_SELECTED, "[]").orEmpty()))
    val selectedIds: StateFlow<List<String>> = _selectedIds.asStateFlow()

    /** Warum die Liste zuletzt nicht geladen werden konnte; `null` nach einem Erfolg. */
    private val _loadError = MutableStateFlow<Throwable?>(null)
    val loadError: StateFlow<Throwable?> = _loadError.asStateFlow()

    /** Lädt Liste und Auswahl. Scheitert der Abruf, bleibt es beim Zwischengespeicherten. */
    suspend fun refresh() {
        try {
            val response = api.getGeniosLibraries()
            _libraries.value = response.libraries
            _loadError.value = null
            prefs.edit().putString(KEY_LIBRARIES, json.encodeToString(response)).apply()
        } catch (e: Exception) {
            _loadError.value = e
        }
        if (prefs.getBoolean(KEY_PENDING, false)) {
            push()
            return
        }
        val value = runCatching { (api.getRawSettings()["geniosLibraries"] as? JsonPrimitive)?.content }.getOrNull()
        // Während des Abrufs angehakt? Dann gilt die lokale Auswahl.
        if (value != null && !prefs.getBoolean(KEY_PENDING, false)) {
            prefs.edit().putString(KEY_SELECTED, value).apply()
            _selectedIds.value = GeniosSearch.selectedIds(value)
        }
    }

    fun toggle(id: String) {
        val ids = _selectedIds.value
        val updated = if (id in ids) ids - id else ids + id
        _selectedIds.value = updated
        prefs.edit().putString(KEY_SELECTED, json.encodeToString(updated)).putBoolean(KEY_PENDING, true).apply()
        scope.launch { push() }
    }

    /** Vermerkt, dass nach dem Ausweis gefragt wurde; die Web-Oberfläche fragt dann nicht mehr. */
    fun markAsked() {
        scope.launch { runCatching { api.updateRawSettings(mapOf("geniosAsked" to "1")) } }
    }

    /** Beim Abmelden: Liste und Auswahl gehören zum bisherigen Konto. */
    fun clear() {
        prefs.edit().clear().apply()
        _libraries.value = emptyList()
        _selectedIds.value = emptyList()
        _loadError.value = null
    }

    private suspend fun push() = pushMutex.withLock {
        val value = prefs.getString(KEY_SELECTED, "[]").orEmpty()
        runCatching { api.updateRawSettings(mapOf("geniosLibraries" to value, "geniosAsked" to "1")) }
            .onSuccess {
                // Zwischenzeitlich weiter geändert? Dann bleibt die Auswahl vorgemerkt.
                if (prefs.getString(KEY_SELECTED, "[]") == value) prefs.edit().putBoolean(KEY_PENDING, false).apply()
            }
    }

    private companion object {
        const val KEY_LIBRARIES = "libraries"
        const val KEY_SELECTED = "selected"
        /** Auswahl noch nicht beim Server angekommen. */
        const val KEY_PENDING = "pending"
    }
}
