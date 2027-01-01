package dev.merlin.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import dev.merlin.android.tts.TtsLanguage
import dev.merlin.android.ui.appLocale

/**
 * Stil mit Silbentrennung für Titel und Teaser. Android trennt nach dem Locale des Textes, nicht
 * nach dem der App, deshalb wird die Sprache aus [context] erkannt (wie beim Vorlesen).
 */
@Composable
fun TextStyle.hyphenated(context: String): TextStyle {
    val systemLanguage = appLocale().language
    val language = remember(context, systemLanguage) { TtsLanguage.detect(context, systemLanguage) }
    return copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList(language))
}
