package dev.merlin.android.tts

import androidx.annotation.StringRes
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/** Stand der Vorlesefunktion; [articleId] `null` heißt: es wird nichts vorgelesen. */
data class TtsState(
    val articleId: Int? = null,
    val title: String = "",
    /** Sprache der Wiedergabe, für den Download derselben Fassung. */
    val lang: String = "de",
    val isLoading: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0,
    /** Erst geschätzt (Lesezeit, dann Antwort-Header), nach dem Laden die Länge der MP3. */
    val totalMs: Long? = null,
    /** Aktueller Ladeschritt. */
    @param:StringRes val stepRes: Int? = null,
    @param:StringRes val errorRes: Int? = null,
    /** Platzhalter-Wert zu [errorRes] (HTTP-Status bzw. Fehlertext). */
    val errorArg: Any? = null,
) {
    val isActive: Boolean get() = articleId != null
    val progress: Float
        get() = totalMs?.takeIf { it > 0 }?.let { (elapsedMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
}

/** Gemeinsamer Stand von [TtsService] (schreibt) und Oberfläche (liest). */
@Singleton
class TtsStore @Inject constructor() {
    val state = MutableStateFlow(TtsState())
}
