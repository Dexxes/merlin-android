package dev.merlin.android.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.merlin.android.data.GeniosLibraryStore
import dev.merlin.android.network.MerlinApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Zustand der Bibliotheksausweise für Reader, Zugangsdaten-Screen und App-Tour. */
@HiltViewModel
class GeniosViewModel @Inject constructor(
    private val store: GeniosLibraryStore,
    private val api: MerlinApi,
) : ViewModel() {
    val libraries = store.libraries
    val selectedIds = store.selectedIds
    val loadError = store.loadError

    /** Domains mit funktionierendem eigenem Login; `null`, bis geladen. */
    private val _loginDomains = MutableStateFlow<List<String>?>(null)
    val loginDomains: StateFlow<List<String>?> = _loginDomains.asStateFlow()

    fun refresh() {
        viewModelScope.launch { store.refresh() }
    }

    fun loadLoginDomains() {
        viewModelScope.launch {
            _loginDomains.value = runCatching {
                api.getSiteCredentials().credentials.filter { it.status == "ok" }.map { it.domain }
            }.getOrDefault(emptyList())
        }
    }

    fun toggle(id: String) = store.toggle(id)

    fun markAsked() = store.markAsked()
}
