package dev.merlin.android.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsLanguageTest {
    @Test
    fun erkenntDieUnterstuetztenSprachen() {
        assertEquals("de", TtsLanguage.detect("Der Server wird nicht mit einem Neustart auf die Beine kommen.", "en"))
        assertEquals("en", TtsLanguage.detect("The server is not going to come back with a restart of the machine.", "de"))
        assertEquals("es", TtsLanguage.detect("El gobierno anunció que los precios de la energía bajan para este año.", "de"))
        assertEquals("fr", TtsLanguage.detect("Le gouvernement annonce que les prix sont en baisse pour cette année.", "de"))
        assertEquals("it", TtsLanguage.detect("Il governo ha annunciato che i prezzi della benzina sono più bassi.", "de"))
    }

    @Test
    fun ohneHinweisZaehltDieSystemsprache() {
        assertEquals("en", TtsLanguage.detect("Merlin 2.0", "en"))
        assertEquals("de", TtsLanguage.detect("", "ja"))
    }
}
