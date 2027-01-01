package dev.merlin.android.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.R
import dev.merlin.android.auth.LoginFlowService
import dev.merlin.android.auth.loginErrorMessage
import dev.merlin.android.data.FirstRunStore
import dev.merlin.android.ui.components.LoginWebSession
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Verdrahtet [LoginFlowService] mit der Onboarding-UI – Äquivalent zur
 * `LoginFlowService.isLoading`/`loginURL`-Beobachtung in `OnboardingView`/
 * `SettingsView` auf iOS, dort direkt über `@Published` auf dem Service.
 * Hier als eigenes ViewModel, weil [LoginFlowService] selbst kein
 * Compose-/Lifecycle-bewusster State-Holder ist.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val loginFlowService: LoginFlowService,
    private val firstRunStore: FirstRunStore,
) : ViewModel() {

    /** WebView der Login-Seite, übersteht Drehungen (siehe [LoginWebSession]). */
    val webSession = LoginWebSession(context)

    val firstRunStep: StateFlow<FirstRunStore.Step> = firstRunStore.step

    /** Adresse im Feld; übersteht Drehung und Neustart. */
    private val _serverUrl = MutableStateFlow(firstRunStore.lastServerUrl)
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    fun setServerUrl(value: String) {
        _serverUrl.value = value
        _error.value = null
        firstRunStore.lastServerUrl = value
    }

    /** „Anmelden“ auf der Willkommensseite. */
    fun showConnect() = firstRunStore.setStep(FirstRunStore.Step.CONNECT)

    /** „Zurück“ im Anmelden-Schritt. */
    fun showWelcome() {
        cancelLogin()
        _error.value = null
        firstRunStore.setStep(FirstRunStore.Step.WELCOME)
    }

    /** Deckt sowohl den initialen `start()`-Request als auch die Poll-Phase ab –
     * `LoginFlowService.isLoading` allein wäre während des Pollings bereits wieder `false`. */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** URL, die die UI in der Login-WebView öffnen soll, sobald sie sich ändert. */
    val loginUrl: StateFlow<String?> = loginFlowService.loginUrl

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _loginSuccess = MutableStateFlow(false)
    val loginSuccess: StateFlow<Boolean> = _loginSuccess.asStateFlow()

    /** Laufender Start+Polling-Vorgang, damit "Abbrechen" ihn wirklich beenden kann. */
    private var loginJob: Job? = null

    /** Startet Login Flow v2: erkennt den Servertyp, holt die Login-URL und pollt danach weiter. */
    fun startLogin() {
        val serverUrl = _serverUrl.value
        if (_isLoading.value || serverUrl.isBlank() || serverUrl.trim() == "https://") return
        _error.value = null
        _isLoading.value = true
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            try {
                loginFlowService.start(serverUrl)
                loginFlowService.pollForCredentials()
                _loginSuccess.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = loginErrorMessage(context, e)
            } finally {
                // Ein abgelöster Vorgang darf den Ladezustand des neuen nicht zurücksetzen.
                if (loginJob == null || loginJob === coroutineContext[Job]) {
                    _isLoading.value = false
                    webSession.destroy()
                }
            }
        }
    }

    fun cancelLogin() {
        // Polling-Coroutine wirklich beenden (iOS: `pollTask?.cancel()`), sonst
        // pollt sie mit ihren lokalen Token-Kopien bis zum Timeout weiter.
        loginJob?.cancel()
        loginJob = null
        loginFlowService.cancel()
        _isLoading.value = false
        webSession.destroy()
    }

    override fun onCleared() {
        webSession.destroy()
    }
}
