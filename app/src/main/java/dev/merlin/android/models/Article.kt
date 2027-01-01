package dev.merlin.android.models

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * isFavorite kommt vom Server entweder als `false` (nicht favorisiert) oder
 * als ISO8601-String (Favorisierungszeitpunkt) – bewusst kein separates Feld
 * für den Zeitpunkt (analog `Article.swift`/`Article.php`). Bildet das
 * Wire-Feld auf `String?` ab: null = nicht favorisiert, String = Zeitpunkt.
 */
object FavoritedAtSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FavoritedAt", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String? {
        val json = decoder as? JsonDecoder ?: return null
        val element = json.decodeJsonElement()
        val primitive = element as? JsonPrimitive ?: return null
        return if (primitive.booleanOrNull == false) null else primitive.content
    }

    override fun serialize(encoder: Encoder, value: String?) {
        val json = encoder as? JsonEncoder
            ?: error("FavoritedAtSerializer unterstützt nur JSON")
        json.encodeJsonElement(if (value != null) JsonPrimitive(value) else JsonPrimitive(false))
    }
}

/** Stand eines Players mitten im Artikeltext (Sekunden und Epoch-Millis des Schreibens). */
@Serializable
data class InlineMediaPosition(val position: Double = 0.0, val updatedAt: Long = 0L)

/**
 * Äquivalent zu `Article.swift` (merlin-ios).
 *
 * `equals`/`hashCode` werden bewusst NICHT auf alle Felder, sondern nur auf
 * [id], [isProcessing], [updatedAt] und die sortierten Tag-IDs gestützt –
 * gleiches Muster wie im iOS-Original (siehe Kommentar dort): so erkennt
 * Compose zuverlässig, wann sich eine Zeile nach einem Server-Update
 * tatsächlich geändert hat (z. B. wenn die Verarbeitung eines Artikels
 * abgeschlossen wurde), ohne bei jedem Recomposition-Check alle Felder zu
 * vergleichen.
 */
@Serializable
data class Article(
    val id: Int,
    val url: String,
    val title: String,
    val content: String? = null,
    val excerpt: String? = null,
    val author: String? = null,
    val siteName: String? = null,
    val imageUrl: String? = null,
    @Serializable(with = FavoritedAtSerializer::class)
    @SerialName("isFavorite")
    val favoritedAt: String? = null,
    val isArchived: Boolean,
    val readingTime: Int,
    val publishedAt: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val archivedAt: String? = null,
    val tags: List<Tag> = emptyList(),
    val isProcessing: Boolean = false,
    val category: String? = null,
    /** Nextcloud-Datei-ID bei Einträgen aus „Merlin Dateien“ (nur merlin-nextcloud), sonst null.
     * Solche Einträge gehören zur Gruppe Dateien, nicht zu Text/Video/Audio (siehe [ContentGroup]). */
    val fileId: Int? = null,
    /** MIME-Typ der Datei bei Datei-Einträgen (wie `fileMime` in `Article.swift`); ergänzt beim Teilen die Endung. */
    val fileMime: String? = null,
    // Geräteübergreifende Leseposition (siehe ArticleReaderViewModel). Fraktion
    // 0..1 statt Pixel (portabel), plus Epoch-Millis-Zeitstempel des letzten
    // Schreibens für Last-Write-Wins. Default 0 hält die Abwärtskompatibilität
    // zu älteren Servern ohne diese Felder (kotlinx.serialization ignoreUnknownKeys
    // + Default greift, kein Crash).
    val scrollProgress: Float = 0f,
    val scrollUpdatedAt: Long = 0L,
    // Geräteübergreifende Wiedergabeposition des Videos in Sekunden (0 = von vorn) und der
    // Zeitstempel dazu, siehe MediaPositionStore.
    val mediaPosition: Double = 0.0,
    val mediaUpdatedAt: Long = 0L,
    // Paywall-Hinweis (siehe PaywallWarningBanner/SiteCredentialsScreen): vom Server gesetzt,
    // wenn die Volltext-Extraktion an einer Paywall gescheitert ist und keine gültigen
    // Site-Credentials für die Domain vorlagen. `requiresLoginPage` ist nur gesetzt, wenn auch
    // `requiresLoginDomain` gesetzt ist (Login-Seiten-URL für diese Domain).
    val requiresLoginDomain: String? = null,
    val requiresLoginPage: String? = null,
    // Paywall ohne automatischen Login (siehe merlin-api.yaml `isPaywalled`) bzw. vom Server als
    // nicht unterstützt gemeldete Seite – in der Liste als Schloss- bzw. Verbotssymbol am Titel
    // angezeigt, wie in ArticleRowView.swift/ArticleCardView.swift.
    val isPaywalled: Boolean = false,
    val paywallSubscribeUrl: String? = null,
    val unsupportedSiteDomain: String? = null,
    // Nur in der Einzelabruf-Antwort (`getArticle`) gesetzt, nicht in Listen; wird bewusst nicht in
    // den Offline-Cache geschrieben (der Login-Status des Nutzers kann sich ändern), siehe
    // `ArticleCacheService.upsert` – gleiche Begründung wie im iOS-Original (`Article.encode`).
    val supportBox: SupportBox? = null,
    /** Stand je Player mitten im Text (Schlüssel: Medien-URL), nicht im Offline-Cache.
     * null bei älteren Servern (merlin-nextcloud < 1.1.2). */
    val inlineMediaPositions: Map<String, InlineMediaPosition>? = null,
) {
    /** true, sobald [favoritedAt] gesetzt ist – Bool-Convenience für bestehenden UI-Code. */
    val isFavorite: Boolean
        get() = favoritedAt != null

    val displayTitle: String
        get() = title.ifEmpty { url }

    /** Text, aus dem die Sprache für die Silbentrennung erkannt wird. */
    val hyphenationContext: String
        get() = "$title ${excerpt.orEmpty()}"

    /**
     * true für PDF-Artikel: der Server speichert nur die Quell-URL (`category == "PDF"`), die PDF
     * wird beim Öffnen von dort geladen (siehe `PdfReaderView`/`PdfCacheService`). Fallback auf die
     * Endung `.pdf` für Artikel, die ein älterer Server ohne Kategorie angelegt hat.
     */
    val isPdf: Boolean
        get() = category == "PDF" ||
            runCatching { java.net.URI(url).path }.getOrNull()?.lowercase()?.endsWith(".pdf") == true

    /**
     * Wo die PDF eines PDF-Artikels liegt (wie `pdfSourceURL` in `Article.swift`): bei
     * Datei-Einträgen der signierte Link aus dem Marker `div.merlin-pdf[data-pdf-src]` im Inhalt
     * (`url` führt dort in die Nextcloud-Dateien-App und bräuchte einen Login; `null`, solange
     * der Inhalt noch nicht geladen ist), sonst die Quell-URL.
     */
    val pdfSourceUrl: String?
        get() {
            if (fileId == null) return url
            val raw = content?.let { PDF_SRC_REGEX.find(it)?.groupValues?.get(1) } ?: return null
            return raw.replace("&amp;", "&")
        }

    val displaySiteName: String
        get() = siteName ?: runCatching { java.net.URI(url).host }.getOrNull() ?: url

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Article) return false
        return id == other.id &&
            isProcessing == other.isProcessing &&
            updatedAt == other.updatedAt &&
            // Optimistische Favorit-/Archiv-Updates ändern `updatedAt` nicht – ohne diese Felder
            // würde der StateFlow die geänderte Liste als gleich ansehen und die Zeile nicht neu zeichnen.
            isArchived == other.isArchived &&
            favoritedAt == other.favoritedAt &&
            requiresLoginDomain == other.requiresLoginDomain &&
            isPaywalled == other.isPaywalled &&
            unsupportedSiteDomain == other.unsupportedSiteDomain &&
            // Tag-Namen mit vergleichen, damit ein umbenannter Tag in Zeile/Karte neu gezeichnet wird.
            tags.map { it.id to it.name }.sortedBy { it.first } == other.tags.map { it.id to it.name }.sortedBy { it.first } &&
            // Umbenennen eines Datei-Eintrags ändert den Titel (ob `updatedAt` mitzieht, ist nicht garantiert).
            title == other.title
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + isProcessing.hashCode()
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + isArchived.hashCode()
        result = 31 * result + (favoritedAt?.hashCode() ?: 0)
        result = 31 * result + tags.map { it.id }.sorted().hashCode()
        return result
    }
}

/** Marker der PDF-Quelle im Inhalt von Datei-Einträgen, siehe [Article.pdfSourceUrl]. */
private val PDF_SRC_REGEX = Regex("data-pdf-src=\"([^\"]+)\"")
