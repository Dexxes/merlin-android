package dev.merlin.android.tts

/**
 * Sprache des Artikels für den Vorlese-Endpunkt (iOS: `PiperAudioService.detectLanguage`
 * mit `NLLanguageRecognizer`). Hier zählen häufige Wörter je Sprache: Das läuft ab API 23 und
 * kommt ohne proprietäre Bibliothek aus (ML Kit verhinderte den F-Droid-Build).
 */
object TtsLanguage {
    private val stopWords: Map<String, Set<String>> = mapOf(
        "de" to "der die das und ist nicht mit ein eine den dem des im zu auf für von sich auch wird sind als nach bei über wie noch werden oder aber hat einen einer zum zur".split(" ").toSet(),
        "en" to "the and is of to in that for it with as was on are this be by at from or an have has not but they his her will its their can been which".split(" ").toSet(),
        "es" to "el la los las y es en que de un una por con para del al se su como más pero sus este esta son fue ha han entre desde sobre".split(" ").toSet(),
        "fr" to "le la les et est en que de un une des du pour dans sur avec au aux ce cette qui pas plus sont été ont par il elle ses son leur".split(" ").toSet(),
        "it" to "il lo la gli le e è che di un una per con del della dei nel nella al alla si non più sono stato ha hanno come ma anche questo questa".split(" ").toSet(),
    )

    private val wordSeparator = Regex("[^\\p{L}]+")

    /** [systemLanguage] greift, wenn der Text nichts Eindeutiges hergibt (zweiter Ersatz: Deutsch). */
    fun detect(text: String, systemLanguage: String): String {
        val words = text.take(500).lowercase().split(wordSeparator)
        val scores = stopWords.mapValues { (_, stop) -> words.count { it in stop } }
        val best = scores.values.maxOrNull() ?: 0
        val winners = scores.filterValues { it == best }.keys
        val system = systemLanguage.lowercase().take(2)
        return when {
            best > 0 && winners.size == 1 -> winners.first()
            best > 0 && system in winners -> system
            best > 0 -> winners.first()
            system in stopWords -> system
            else -> "de"
        }
    }
}
