package dev.merlin.android.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.R
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.stats.LocationSource
import dev.merlin.android.stats.PlaceBody
import dev.merlin.android.stats.StatsContext
import dev.merlin.android.stats.StatsEnabledBody
import dev.merlin.android.stats.StatsReport
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Zeitraum der Statistik, [days] `null` = alles. */
enum class StatsRange(val days: Int?, val label: Int) {
    MONTH(30, R.string.stats_30Days),
    YEAR(365, R.string.stats_12Months),
    ALL(null, R.string.stats_allTime),
}

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: MerlinApi,
    private val preferencesStore: PreferencesStore,
    private val locations: LocationSource,
) : ViewModel() {

    private val _range = MutableStateFlow(StatsRange.MONTH)
    val range: StateFlow<StatsRange> = _range.asStateFlow()

    private val _report = MutableStateFlow<StatsReport?>(null)
    val report: StateFlow<StatsReport?> = _report.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val recordPlaces = preferencesStore.statsPlaces

    private var loadJob: Job? = null

    init {
        load()
    }

    fun setRange(range: StatsRange) {
        _range.value = range
        load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val from = _range.value.days?.let { System.currentTimeMillis() / 1000 - it * 86_400L }
                _report.value = api.getStats(from, StatsContext.now().tzOffset)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _error.value = context.getString(R.string.stats_couldNotLoadTheStatistics)
            }
            _isLoading.value = false
        }
    }

    /** Läuft nach der Antwort des Berechtigungsdialogs. */
    fun setRecordPlaces(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !locations.hasPermission()) {
                _error.value = context.getString(R.string.stats_locationDenied)
                return@launch
            }
            preferencesStore.setStatsPlaces(enabled)
        }
    }

    fun setRecording(enabled: Boolean) = change { api.updateStatsEnabled(StatsEnabledBody(enabled)) }

    /** [what]: `all` oder `locations`. */
    fun delete(what: String) = change { api.deleteStats(what) }

    fun savePlace(id: Int?, body: PlaceBody) = change {
        if (id == null) api.createPlace(body).close() else api.updatePlace(id, body)
    }

    fun deletePlace(id: Int) = change { api.deletePlace(id) }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _error.value = context.getString(R.string.stats_thatDidNotWork)
            }
        }
    }
}
