package dev.merlin.android.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/** Eine Bibliothek mit GENIOS eBib (`GET /api/genios-libraries`). */
@Serializable
data class GeniosLibrary(val id: String, val name: String, val host: String)

@Serializable
data class GeniosLibrariesResponse(val libraries: List<GeniosLibrary>)

/** Such-Link samt Name der Bibliothek, zu deren Genios-Adresse er führt. */
data class GeniosLink(val name: String, val url: String)

/**
 * Link „Bei Genios suchen“: öffnet die Suche der GENIOS eBib einer Bibliothek,
 * für die der Nutzer einen Ausweis hat, im Browser. Die Anmeldung macht der Nutzer selbst,
 * Merlin kennt die Bibliotheks-Zugangsdaten nicht und ruft nichts ab.
 * Gegenstücke: `GeniosSearch.swift` (merlin-ios), `frontend/src/genios.js` (merlin-nextcloud).
 */
object GeniosSearch {
    /**
     * Websites mit Bezahlschranke der Titel, die die VÖBB über Genios anbietet
     * (https://www.voebb.de/online-zeitschriften, Stand Dezember 2026). Subdomains zählen mit.
     * Frei lesbare Seiten (taz.de, focus.de, bunte.de, rollingstone.de,
     * boerse-online.de, brandeins.de) fehlen absichtlich.
     */
    private val domains = listOf(
        "abendblatt.de", "augsburger-allgemeine.de", "berliner-kurier.de", "berliner-zeitung.de",
        "bz-berlin.de", "cicero.de", "faz.net",
        "handelsblatt.com", "heise.de", "ksta.de", "maz-online.de",
        "monde-diplomatique.de", "morgenpost.de", "noz.de", "nzz.ch", "pnp.de",
        "rp-online.de", "spiegel.de", "stern.de", "sueddeutsche.de", "tagesspiegel.de",
        "thueringer-allgemeine.de", "waz.de", "welt.de", "wiwo.de", "zeit.de",
    )

    /** Online- und Druckausgabe erscheinen oft an verschiedenen Tagen. */
    private const val DAYS_AROUND = 7

    /** Keine Personen: solche Autorenangaben taugen nicht als Suchbegriff. */
    private val notAPerson = setOf(
        "redaktion", "redaktionsnetzwerk", "dpa", "afp", "reuters", "kna", "epd", "sid", "ap",
        "online", "newsroom", "team", "agenturen",
    )

    private val stopwords = setOf(
        "aber", "alle", "allen", "alles", "auch", "dabei", "damit", "dann", "dass", "dein", "deine",
        "denn", "dieser", "diese", "diesem", "diesen", "dieses", "doch", "durch", "einem", "einen",
        "einer", "eines", "etwas", "gegen", "haben", "heute", "ihre", "ihren", "immer", "jetzt",
        "kann", "kommt", "können", "mehr", "muss", "müssen", "nach", "nicht", "noch", "ohne",
        "schon", "sein", "seine", "seinen", "sich", "sind", "soll", "sollen", "über", "unter",
        "viele", "warum", "weil", "wenn", "werden", "wieder", "will", "wird", "wollen", "zwischen",
    )

    private val libraryHostPattern = Regex("^[a-z0-9-]+\\.genios\\.de$")

    /** IDs aus der Einstellung `geniosLibraries` (JSON-Array als String). */
    fun selectedIds(setting: String): List<String> =
        runCatching { Json.decodeFromString<List<String>>(setting) }.getOrDefault(emptyList())

    /**
     * Such-Link für einen Artikel, oder `null`: Website nicht bei Genios, eigene
     * Zugangsdaten für sie vorhanden, oder nichts zum Suchen.
     *
     * @param publishedAt ISO-8601-Zeitpunkt, nur der Kalendertag zählt.
     * @param loginDomains Domains mit funktionierendem eigenem Login.
     * @param libraryHost Genios-Adresse der Bibliothek, z. B. `bib-voebb.genios.de`.
     */
    fun url(
        articleUrl: String,
        title: String,
        author: String?,
        siteName: String?,
        publishedAt: String?,
        loginDomains: List<String>,
        libraryHost: String,
    ): String? {
        // Nur an GENIOS-Adressen verlinken, egal was die Liste vom Server enthält.
        if (!libraryHostPattern.matches(libraryHost)) return null
        val host = articleUrl.toHttpUrlOrNull()?.host ?: return null
        if (domains.none { isWithin(host, it) } || loginDomains.any { isWithin(host, it) }) return null

        val name = authorName(author, siteName)
        val query = if (name != null) "\"$name\"" else titleWords(title).joinToString(" ")
        if (query.isEmpty()) return null

        var result = "https://$libraryHost/searchResult/Alle?requestText=${encode(query)}"
        if (publishedAt != null) {
            val from = day(publishedAt, -DAYS_AROUND)
            val to = day(publishedAt, DAYS_AROUND)
            if (from != null && to != null) result += "&date=from_$from&date=to_$to"
        }
        return result
    }

    private fun isWithin(host: String, domain: String): Boolean {
        val base = domain.removePrefix("_.")
        return host == base || host.endsWith(".$base")
    }

    private fun authorName(author: String?, siteName: String?): String? {
        if (author == null) return null
        val site = siteName.orEmpty().trim().lowercase()
        val first = author
            .replace(Regex("^\\s*([Vv]on|[Bb]y)\\s+"), "")
            .split(Regex(",|;|&|/|\\||\\s+und\\s+|\\s+and\\s+"))
            .first()
            .filterNot { it in "\"()" }
        val parts = first.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val name = parts.joinToString(" ")
        // Ein einzelnes Wort ist meist ein Kürzel und trifft zu viel.
        if (parts.size < 2 || name.any { it.isDigit() }) return null
        if (name.lowercase().split(Regex("[^\\p{L}]+")).any { it in notAPerson }) return null
        if (site.isNotEmpty() && name.lowercase().contains(site)) return null
        return name
    }

    /** Die drei längsten aussagekräftigen Wörter der Überschrift, in Lesereihenfolge. */
    private fun titleWords(title: String): List<String> {
        // „Überschrift - DER SPIEGEL“: den Namen der Seite nicht mitsuchen.
        val headline = title.replace(Regex("\\s+[-–—|]\\s+[^-–—|]*$"), "")
        return headline
            .split(Regex("[^\\p{L}\\p{N}-]+"))
            .map { it.trim('-') }
            .withIndex()
            .filter { it.value.length >= 4 && it.value.lowercase() !in stopwords }
            .sortedWith(compareByDescending<IndexedValue<String>> { it.value.length }.thenBy { it.index })
            .take(3)
            .sortedBy { it.index }
            .map { it.value }
    }

    /** Prozent-Kodierung aller Zeichen außer den „unreserved“ aus RFC 3986. */
    private fun encode(value: String): String = buildString {
        value.toByteArray(Charsets.UTF_8).forEach { byte ->
            val char = byte.toInt().toChar()
            if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char in "-._~") {
                append(char)
            } else {
                append('%').append(String.format(Locale.ROOT, "%02X", byte.toInt() and 0xFF))
            }
        }
    }

    /** „TT.MM.JJJJ“, um `offset` Tage gegenüber dem Kalendertag der Angabe verschoben. */
    private fun day(iso: String, offset: Int): String? {
        val numbers = iso.take(10).split("-").mapNotNull { it.toIntOrNull() }
        if (numbers.size != 3) return null
        // GregorianCalendar statt java.time: die App läuft ab API 23.
        val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT)
        calendar.clear()
        calendar.set(numbers[0], numbers[1] - 1, numbers[2])
        calendar.add(GregorianCalendar.DAY_OF_MONTH, offset)
        return String.format(
            Locale.ROOT,
            "%02d.%02d.%04d",
            calendar.get(GregorianCalendar.DAY_OF_MONTH),
            calendar.get(GregorianCalendar.MONTH) + 1,
            calendar.get(GregorianCalendar.YEAR),
        )
    }
}
