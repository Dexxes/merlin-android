package dev.merlin.android.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.network.CredentialsStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Stand der Ersteinrichtung: Willkommen → Anmelden → Einrichten → Erster Artikel, dazu die
 * einmalige Hinweiskarte im Reader. Rein lokal. Bewusst `SharedPreferences` statt DataStore:
 * `MainActivity` braucht den Stand schon beim ersten Frame.
 *
 * Wird in `MerlinApp` injiziert, damit die Einordnung von Bestandsnutzern passiert, bevor
 * irgendwo (auch im Teilen-Fenster) angemeldet werden kann.
 */
@Singleton
class FirstRunStore @Inject constructor(
    @ApplicationContext context: Context,
    credentialsStore: CredentialsStore,
    preferencesStore: PreferencesStore,
) {
    /**
     * Offener Schritt. Einen eigenen Wert für „Einrichten“ gibt es nicht: angemeldet und noch bei
     * [WELCOME] oder [CONNECT] heißt Einrichten, egal ob in der App oder beim Teilen angemeldet wurde.
     */
    enum class Step { WELCOME, CONNECT, ARTICLE, DONE }

    private val prefs = context.getSharedPreferences("merlin_first_run", Context.MODE_PRIVATE)

    init {
        // Einmalig beim ersten Start dieser Version: Wer angemeldet ist oder die Tour gesehen hat,
        // bekommt nichts Neues zu sehen.
        if (!prefs.contains(KEY_STEP)) {
            val tourSeen = runBlocking { preferencesStore.tourDone.first() }
            val existingUser = tourSeen || credentialsStore.isConfigured
            if (existingUser && !tourSeen) runBlocking { preferencesStore.setTourDone(true) }
            prefs.edit()
                .putString(KEY_STEP, (if (existingUser) Step.DONE else Step.WELCOME).name)
                .putBoolean(KEY_READER_HINTS_SEEN, existingUser)
                .apply()
        }
    }

    private val _step = MutableStateFlow(
        runCatching { Step.valueOf(prefs.getString(KEY_STEP, null).orEmpty()) }.getOrDefault(Step.DONE),
    )
    val step: StateFlow<Step> = _step.asStateFlow()

    fun setStep(value: Step) {
        prefs.edit().putString(KEY_STEP, value.name).apply()
        _step.value = value
    }

    private val _readerHintsSeen = MutableStateFlow(prefs.getBoolean(KEY_READER_HINTS_SEEN, false))
    val readerHintsSeen: StateFlow<Boolean> = _readerHintsSeen.asStateFlow()

    fun setReaderHintsSeen(value: Boolean) {
        prefs.edit().putBoolean(KEY_READER_HINTS_SEEN, value).apply()
        _readerHintsSeen.value = value
    }

    /** Zuletzt eingegebene Serveradresse, als Vorbelegung im Anmelden-Schritt. */
    var lastServerUrl: String
        get() = prefs.getString(KEY_SERVER_URL, null)?.takeIf { it.isNotBlank() } ?: "https://"
        set(value) {
            prefs.edit().putString(KEY_SERVER_URL, value).apply()
        }

    private companion object {
        const val KEY_STEP = "step"
        const val KEY_READER_HINTS_SEEN = "reader_hints_seen"
        const val KEY_SERVER_URL = "server_url"
    }
}
