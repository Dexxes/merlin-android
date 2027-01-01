package dev.merlin.android.network

import dev.merlin.android.models.Article
import dev.merlin.android.models.Comment
import dev.merlin.android.models.CommentCreateRequest
import dev.merlin.android.models.CommentUpdateRequest
import dev.merlin.android.models.CommentsPayload
import dev.merlin.android.models.FavoritedAtSerializer
import dev.merlin.android.models.GeniosLibrariesResponse
import dev.merlin.android.models.Highlight
import dev.merlin.android.models.HighlightCreate
import dev.merlin.android.models.HighlightUpdate
import dev.merlin.android.models.SiteCredentialInfo
import dev.merlin.android.models.SiteCredentialUpdateRequest
import dev.merlin.android.models.SiteCredentialsResponse
import dev.merlin.android.models.StorageUsage
import dev.merlin.android.models.SiteShareRequest
import dev.merlin.android.models.Tag
import dev.merlin.android.stats.ArchiveBody
import dev.merlin.android.stats.PlaceBody
import dev.merlin.android.stats.StatsContext
import dev.merlin.android.stats.StatsEnabledBody
import dev.merlin.android.stats.StatsEventsBody
import dev.merlin.android.stats.StatsEventsResponse
import dev.merlin.android.stats.StatsReport
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Äquivalent zu `MerlinAPI.swift`, auf Basis von `merlin-api.yaml`.
 * Alle Pfade relativ zu `{nextcloudUrl}/index.php/apps/merlin`
 * (siehe [AuthInterceptor]/Retrofit-Baseurl-Konfiguration). Auth via
 * HTTP Basic (Nextcloud-Nutzername + App-Passwort) – siehe [AuthInterceptor].
 *
 * SSE-Stream (`articleUpdateStream`) ist hier bewusst NICHT enthalten –
 * dafür ist ein eigener OkHttp-EventSource-Client vorgesehen (separater Task).
 */
interface MerlinApi {

    @GET("api/articles/counts")
    suspend fun getArticleCounts(): ArticleCounts

    @GET("api/articles")
    suspend fun listArticles(
        @Query("isRead") isRead: Int? = null,
        @Query("isFavorite") isFavorite: Int? = null,
        @Query("isArchived") isArchived: Int? = null,
        @Query("tagId") tagId: Int? = null,
        @Query("category") category: String? = null,
        /** Oberste Gruppe: page/video/audio/file (siehe [dev.merlin.android.models.ContentGroup.contentType]). */
        @Query("contentType") contentType: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
    ): List<Article>

    /** Domains, für die gar keine Hinzufügen-Anfrage rausgeht, siehe `data/UnsupportedSites.kt`. */
    @GET("api/unsupported-sites")
    suspend fun getUnsupportedSites(): UnsupportedSitesResponse

    @POST("api/articles")
    suspend fun createArticle(@Body body: CreateArticleRequest): Article

    @GET("api/articles/search")
    suspend fun searchArticles(
        @Query("query") query: String,
        @Query("limit") limit: Int = 50,
    ): List<Article>

    @GET("api/articles/{id}")
    suspend fun getArticle(@Path("id") id: Int): Article

    @PUT("api/articles/{id}")
    suspend fun updateArticle(@Path("id") id: Int, @Body body: UpdateArticleRequest): Article

    @DELETE("api/articles/{id}")
    suspend fun deleteArticle(@Path("id") id: Int): SuccessResponse

    @PUT("api/articles/{id}/read")
    suspend fun toggleRead(@Path("id") id: Int): ToggleReadResponse

    @PUT("api/articles/{id}/favorite")
    suspend fun toggleFavorite(@Path("id") id: Int): ToggleFavoriteResponse

    @PUT("api/articles/{id}/archive")
    suspend fun toggleArchive(@Path("id") id: Int, @Body body: ArchiveBody): ToggleArchiveResponse

    // ── Lesestatistik, siehe dev.merlin.android.stats ──────────────────────
    @GET("api/stats")
    suspend fun getStats(@Query("from") from: Long?, @Query("tzOffset") tzOffset: Int): StatsReport

    @POST("api/stats/events")
    suspend fun postStatsEvents(@Body body: StatsEventsBody): StatsEventsResponse

    /** [what]: `all` oder `locations`. */
    @DELETE("api/stats")
    suspend fun deleteStats(@Query("what") what: String): SuccessResponse

    @POST("api/stats/places")
    suspend fun createPlace(@Body body: PlaceBody): ResponseBody

    @PUT("api/stats/places/{id}")
    suspend fun updatePlace(@Path("id") id: Int, @Body body: PlaceBody): SuccessResponse

    @DELETE("api/stats/places/{id}")
    suspend fun deletePlace(@Path("id") id: Int): SuccessResponse

    @PUT("api/settings")
    suspend fun updateStatsEnabled(@Body body: StatsEnabledBody): ResponseBody

    /** Geräteübergreifende Leseposition (Fraktion 0..1 + Client-Zeitstempel für Last-Write-Wins). */
    /**
     * Benennt die Datei eines Eintrags aus „Merlin Dateien“ um (nur merlin-nextcloud ≥ 1.0.19).
     * [RenameFileRequest.name] ohne Endung, die der Server beibehält; 409 = Name im Ordner
     * schon vergeben. Liefert den neu aufgebauten Eintrag (Titel folgt dem Dateinamen).
     */
    @PUT("api/articles/{id}/file-name")
    suspend fun renameFile(@Path("id") id: Int, @Body body: RenameFileRequest): Article

    /** Mit `media` nur an Server, die `inlineMediaPositions` liefern; ältere überschrieben sonst den Aufmacher-Stand. */
    @PUT("api/articles/{id}/media-position")
    suspend fun updateMediaPosition(@Path("id") id: Int, @Body body: UpdateMediaPositionRequest): MediaPositionResponse

    @PUT("api/articles/{id}/progress")
    suspend fun updateProgress(@Path("id") id: Int, @Body body: UpdateProgressRequest): ProgressResponse

    // ── Merlin Dateien (nur merlin-nextcloud ≥ 1.0.18) ─────────────────────
    // Der Upload selbst läuft per WebDAV, siehe dev.merlin.android.share.FileUploader.

    /** Legt bei Bedarf „Merlin Dateien“ und den Unterordner der Dateiart an und liefert einen freien Pfad. */
    @POST("api/files/target")
    suspend fun requestFileTarget(@Body body: RequestFileTargetRequest): FileUploadTarget

    /**
     * Meldet eine hochgeladene Datei als Eintrag an. Tags wie bei iOS über `tagIds[]` in der
     * Query. Die Antwort (der Eintrag) wird nicht gebraucht, daher roh als [ResponseBody].
     */
    @POST("api/files")
    suspend fun registerFile(
        @Query("tagIds[]") tagIds: List<Int>,
        @Body body: RegisterFileRequest,
    ): ResponseBody

    @GET("api/tags")
    suspend fun listTags(): List<Tag>

    /** Meldet einen fehlerhaft dargestellten Artikel. */
    @POST("api/report-backend/report")
    suspend fun reportArticle(@Body body: ReportArticleRequest): okhttp3.ResponseBody

    @POST("api/tags")
    suspend fun createTag(@Body body: CreateTagRequest): Tag

    @PUT("api/tags/{id}")
    suspend fun updateTag(@Path("id") id: Int, @Body body: UpdateTagRequest): Tag

    /**
     * Hängt einen Tag (samt Unter-Tags) unter einen anderen; `parentId = 0` = oberste Ebene.
     * Kreise lehnt der Server mit 400 ab. Eigener Request statt [UpdateTagRequest], weil
     * `encodeDefaults` sonst `"name": null` mitschicken würde.
     */
    @PUT("api/tags/{id}")
    suspend fun moveTag(@Path("id") id: Int, @Body body: MoveTagRequest): Tag

    /**
     * Benennt einen Tag um. Eigener Request statt [UpdateTagRequest], weil `encodeDefaults`
     * sonst `"color": null` mitschicken und die Farbe löschen könnte.
     */
    @PUT("api/tags/{id}")
    suspend fun renameTag(@Path("id") id: Int, @Body body: RenameTagRequest): Tag

    /** Löscht den Tag samt Unter-Tags; die Artikel bleiben, nur die Zuordnungen fallen weg. */
    @DELETE("api/tags/{id}")
    suspend fun deleteTag(@Path("id") id: Int): DeleteTagResponse

    @POST("api/articles/{articleId}/tags/{tagId}")
    suspend fun addTagToArticle(@Path("articleId") articleId: Int, @Path("tagId") tagId: Int): SuccessResponse

    @DELETE("api/articles/{articleId}/tags/{tagId}")
    suspend fun removeTagFromArticle(@Path("articleId") articleId: Int, @Path("tagId") tagId: Int): SuccessResponse

    /**
     * Löst die native HLS-Stream-URL für ARD/ZDF/3sat/Arte-Artikel auf (siehe
     * `VideoStreamResolverService`/`VideoStreamController` in beiden Backends – identischer
     * Pfad und identisches Antwortformat auf Nextcloud und merlin-server, nur das
     * API-Präfix unterscheidet sich, siehe [BaseUrlInterceptor]). Äquivalent zu
     * `MerlinAPI.getVideoStream(articleId:)` in `MerlinAPI.swift`.
     */
    @GET("api/articles/{id}/video-stream")
    suspend fun getVideoStream(@Path("id") id: Int): VideoStreamResponse

    @GET("api/articles/{articleId}/highlights")
    suspend fun getHighlights(@Path("articleId") articleId: Int): List<Highlight>

    @POST("api/articles/{articleId}/highlights")
    suspend fun createHighlight(@Path("articleId") articleId: Int, @Body body: HighlightCreate): Highlight

    /**
     * Stelle und ggf. Farbe einer Markierung ändern, die id bleibt (nur merlin-nextcloud, siehe
     * [CommentsPayload.highlightUpdate]).
     */
    @PUT("api/highlights/{id}")
    suspend fun updateHighlight(@Path("id") id: Int, @Body body: HighlightUpdate): Highlight

    /** merlin-nextcloud antwortet mit 204 ohne Body, daher `Response<Unit>`. */
    @DELETE("api/highlights/{id}")
    suspend fun deleteHighlight(@Path("id") id: Int): Response<Unit>

    // ── Kommentare (nur merlin-nextcloud) ─────────────────────────────────
    // Fehler kommen als `{error: code}` (siehe CommentApiException), merlin-server antwortet 404.
    // Der Push-Kanal (`comments/stream`) läuft über CommentStreamClient, nicht über Retrofit.

    /** Alle Threads und Markierungen eines Artikels samt Änderungsmarke. */
    @GET("api/articles/{articleId}/comments")
    suspend fun getComments(@Path("articleId") articleId: Int): CommentsPayload

    /** Neuer Kommentar am Artikel, an einer Markierung, an einer frischen Auswahl (`anchor`) oder als Antwort. */
    @POST("api/articles/{articleId}/comments")
    suspend fun createComment(@Path("articleId") articleId: Int, @Body body: CommentCreateRequest): Comment

    /** Nur eigene Kommentare (Besitzer) – Gast-Kommentare lehnt der Server mit 403 ab. */
    @PUT("api/comments/{id}")
    suspend fun updateComment(@Path("id") id: Int, @Body body: CommentUpdateRequest): Comment

    /** Der Besitzer darf jeden Kommentar seines Artikels löschen (204 ohne Body). */
    @DELETE("api/comments/{id}")
    suspend fun deleteComment(@Path("id") id: Int): Response<Unit>

    // Erinnerungen (Zeitpunkte in Unix-Sekunden). Ein älterer Server ohne die Routen antwortet 404.
    @GET("api/reminders")
    suspend fun getReminders(): RemindersResponse

    @PUT("api/articles/{id}/reminder")
    suspend fun setReminder(@Path("id") articleId: Int, @Body body: ReminderRequest): Response<Unit>

    @DELETE("api/articles/{id}/reminder")
    suspend fun deleteReminder(
        @Path("id") articleId: Int,
        /** Nur löschen, wenn die Erinnerung noch diesen Termin hat (Unix-Sekunden). */
        @Query("remindAt") remindAt: Long? = null,
    ): Response<Unit>

    /** Speicherverbrauch des Nutzers auf dem Server. */
    @GET("api/storage")
    suspend fun getStorageUsage(): StorageUsage

    @GET("api/settings")
    suspend fun getSettings(): Settings

    @PUT("api/settings")
    suspend fun updateSettings(@Body body: Settings): SuccessResponse

    /** Alle Einstellungen roh, für Schlüssel außerhalb von [Settings] (`geniosLibraries`). */
    @GET("api/settings")
    suspend fun getRawSettings(): JsonObject

    /** Speichert nur die genannten Einstellungen. */
    @PUT("api/settings")
    suspend fun updateRawSettings(@Body body: Map<String, String>): SuccessResponse

    /** Löschfrist-Hinweis als gelesen markieren (gilt auch für die Nextcloud-Web-App). */
    @POST("api/retention/notice")
    suspend fun acknowledgeRetentionNotice(): JsonObject

    /** Bibliotheken mit GENIOS eBib (siehe `GeniosLibraryStore`). */
    @GET("api/genios-libraries")
    suspend fun getGeniosLibraries(): GeniosLibrariesResponse

    // ── Public Share ─────────────────────────────────────────────────────
    // Ein Artikel hat höchstens einen Share-Link (siehe ShareController im
    // Backend: "Regenerieren" tauscht nur den Token aus statt einen zweiten
    // Datensatz anzulegen).

    /** Aktueller Share-Status ({ enabled: false }, falls noch kein Link existiert). */
    @GET("api/articles/{articleId}/share")
    suspend fun getShare(@Path("articleId") articleId: Int): ArticleShareResponse

    /** Legt einen Share-Link an (idempotent). password/expiresAt sind optional. */
    @POST("api/articles/{articleId}/share")
    suspend fun createShare(@Path("articleId") articleId: Int, @Body body: CreateShareRequest): ArticleShareResponse

    /**
     * Passwort/Ablaufdatum ändern. `body` enthält NUR die Felder, die geändert
     * werden sollen – ein Feld mit Wert `null` entfernt Passwort/Ablauf
     * explizit, ein im Map fehlendes Feld lässt es unverändert (Map<String, String?>
     * serialisiert vorhandene Keys auch bei null-Wert, im Gegensatz zu einem
     * Datenklassen-Feld mit Default). Analog zum Sentinel-Muster in
     * ShareController::update() auf dem Server.
     */
    @PUT("api/articles/{articleId}/share")
    suspend fun updateShare(@Path("articleId") articleId: Int, @Body body: Map<String, String?>): ArticleShareResponse

    /** Gast-Beiträge (Markieren/Kommentieren) hinter dem Link erlauben oder abschalten (nur merlin-nextcloud). */
    @PUT("api/articles/{articleId}/share")
    suspend fun updateShareAllowComments(
        @Path("articleId") articleId: Int,
        @Body body: AllowCommentsRequest,
    ): ArticleShareResponse

    /** Token austauschen — alter Link wird sofort ungültig, Passwort/Ablauf bleiben erhalten. */
    @POST("api/articles/{articleId}/share/regenerate")
    suspend fun regenerateShare(@Path("articleId") articleId: Int): ArticleShareResponse

    /** Share-Link widerrufen. */
    @DELETE("api/articles/{articleId}/share")
    suspend fun deleteShare(@Path("articleId") articleId: Int): SuccessResponse

    // ── Paywall-Site-Credentials ────────────────────────────────────────────
    // Äquivalent zu `SiteCredentialsView.swift`/`SiteCredentialsViewModel.swift`
    // (siehe `SiteCredentialsScreen.kt`/`SiteCredentialsViewModel.kt`). Domain-basierte
    // Login-Zugangsdaten, mit denen der Server Paywall-Artikel (z.B. Tagesspiegel Plus)
    // vollständig extrahieren kann. `update`/`delete` werfen bei Fehlern `HttpException`
    // (siehe [SiteCredentialsViewModel.save] für die 400/401-Fehler-Body-Auswertung,
    // analog zu `ShareViewModel.saveArticle`).

    /** Liefert bereits verbundene Domains ([SiteCredentialInfo.status]) sowie alle serverseitig unterstützten Domains. */
    @GET("api/user/site-credentials")
    suspend fun getSiteCredentials(): SiteCredentialsResponse

    /** Legt Zugangsdaten für `domain` an oder ersetzt sie. Antwort enthält nie das Passwort. */
    @PUT("api/user/site-credentials/{domain}")
    suspend fun updateSiteCredential(
        @Path("domain") domain: String,
        @Body body: SiteCredentialUpdateRequest,
    ): SiteCredentialInfo

    /**
     * Entfernt die Zugangsdaten für `domain` wieder. Anders als die übrigen `DELETE`s
     * dieses Interfaces liefert dieser Endpunkt laut `merlin-api.yaml` **keinen** Body
     * (Erfolg = beliebiger 2xx-Status) – daher `Response<Unit>` statt `SuccessResponse`,
     * damit ein leerer Response-Body den JSON-Konverter nicht zum Scheitern bringt.
     */
    @DELETE("api/user/site-credentials/{domain}")
    suspend fun deleteSiteCredential(@Path("domain") domain: String): Response<Unit>

    /** Teilt das eigene Login; Fehler (403/404/409) tragen `reason` im Body. */
    @POST("api/user/site-credentials/{domain}/shares")
    suspend fun shareSiteCredential(
        @Path("domain") domain: String,
        @Body body: SiteShareRequest,
    ): Response<ResponseBody>

    /** Zurücknehmen (Inhaber) oder entfernen (Empfänger). */
    @DELETE("api/user/site-credential-shares/{id}")
    suspend fun deleteSiteShare(@Path("id") id: Int): Response<ResponseBody>
}

@Serializable
data class ReportArticleRequest(val url: String, val comment: String)

/**
 * Antwort von `GET api/articles/counts`: Zählungen je oberster Kategorie
 * (siehe `ArticleCounts`/`ArticleCountGroup` in merlin-featureset/merlin-api.yaml
 * und `ArticleCounts` in merlin-ios/MerlinAPI.swift).
 *
 * `audio` fehlt bei Servern ohne Audio-Kategorie, `files` bei Servern ohne
 * „Merlin Dateien“ (Standalone-Server, merlin-nextcloud < 1.0.18) – dann 0
 * statt Decode-Fehler, wie auf iOS.
 */
@Serializable
data class ArticleCounts(
    val pages: CategoryCounts = CategoryCounts(),
    val videos: CategoryCounts = CategoryCounts(),
    val audio: CategoryCounts = CategoryCounts(),
    val files: CategoryCounts = CategoryCounts(),
)

@Serializable
data class CategoryCounts(
    /** Nicht archivierte Artikel. */
    val total: Int = 0,
    val unread: Int = 0,
    val favorites: Int = 0,
    val archived: Int = 0,
)

@Serializable
data class CreateArticleRequest(
    val url: String,
    val tagIds: List<Int> = emptyList(),
    /** Server antwortet für nicht unterstützte Seiten mit 422 statt einen leeren Artikel anzulegen. */
    val rejectUnsupported: Boolean = false,
    /** Gerät und Zeitpunkt für die Lesestatistik. */
    val context: StatsContext = StatsContext.now(),
)

@Serializable
data class UnsupportedSitesResponse(val domains: List<String> = emptyList())

@Serializable
data class UpdateArticleRequest(
    val title: String? = null,
    val isRead: Boolean? = null,
    val isFavorite: Boolean? = null,
    val isArchived: Boolean? = null,
)

/** [parentId] legt einen Unter-Tag an (nur merlin-nextcloud, andere Server ignorieren das Feld). */
@Serializable
data class CreateTagRequest(val name: String, val color: String? = null, val parentId: Int? = null)

/** Neuer Eltern-Tag für `PUT api/tags/{id}`; `0` = oberste Ebene. */
@Serializable
data class MoveTagRequest(val parentId: Int)

/** Antwort von `DELETE api/tags/{id}`; [deletedIds] fehlt bei älteren Servern ohne Unter-Tags. */
@Serializable
data class DeleteTagResponse(val success: Boolean = true, val deletedIds: List<Int>? = null)

@Serializable
data class RequestFileTargetRequest(val name: String, val mimeType: String)

/** Antwort von `POST api/files/target`; [davPath]/[uploadsPath] relativ zur Server-Adresse, schon URL-kodiert. */
@Serializable
data class FileUploadTarget(val path: String, val davPath: String, val uploadsPath: String, val kind: String? = null)

/** [text] = auf dem Gerät erkannter Text (OCR); Android sendet ihn (noch) nicht. */
@Serializable
data class RegisterFileRequest(val path: String, val text: String? = null)

@Serializable
data class RenameFileRequest(val name: String)

@Serializable
data class RenameTagRequest(val name: String)

@Serializable
data class UpdateTagRequest(val name: String? = null, val color: String? = null)

@Serializable
data class SuccessResponse(val success: Boolean)

@Serializable
data class ToggleReadResponse(val isRead: Boolean)

@Serializable
data class ToggleFavoriteResponse(
    // Server liefert false | ISO8601-Zeitstempel – siehe FavoritedAtSerializer
    // in Article.kt für den vollen Kontext (kein separates Feld für den Zeitpunkt).
    @Serializable(with = FavoritedAtSerializer::class)
    @SerialName("isFavorite")
    val favoritedAt: String? = null,
) {
    val isFavorite: Boolean get() = favoritedAt != null
}

@Serializable
data class ToggleArchiveResponse(val isArchived: Boolean, val archivedAt: String? = null)

@Serializable
data class UpdateProgressRequest(val progress: Float, val updatedAt: Long)

@Serializable
/** [media] ist die URL eines Players mitten im Text; ohne gilt der Stand dem Hauptmedium des Artikels. */
data class UpdateMediaPositionRequest(val position: Double, val updatedAt: Long, val media: String? = null)

@Serializable
data class MediaPositionResponse(val mediaPosition: Double = 0.0, val mediaUpdatedAt: Long = 0L)

@Serializable
data class ProgressResponse(val scrollProgress: Float = 0f, val scrollUpdatedAt: Long = 0L)

@Serializable
data class ServerReminder(val articleId: Int, val title: String = "", val url: String = "", val remindAt: Long)

@Serializable
data class RemindersResponse(val reminders: List<ServerReminder> = emptyList())

@Serializable
data class ReminderRequest(val remindAt: Long)

/**
 * Settings-Payload für `GET`/`PUT /api/settings`.
 *
 * Alle Felder sind `String` (so parst sie [dev.merlin.android.data.PreferencesStore]),
 * der Server antwortet aber mit gemischten JSON-Typen. Deshalb hängt an jedem Feld
 * [CoercingStringSerializer] – bewusst an *allen*, nicht nur an den heute
 * betroffenen (fontSize/lineHeight/saveProgress/resumeOnOpen): so bricht eine
 * künftige Typänderung in `SettingsController::SETTINGS_TYPES` den Client nicht
 * erneut.
 */
@Serializable
data class Settings(
    @Serializable(with = CoercingStringSerializer::class)
    val theme: String = "auto",
    // Default korrigiert: der Server liefert/erwartet hier eine px-Zahl, kein
    // Label. "medium" hätte `toIntOrNull()` in loadFromServer() still verschluckt.
    @Serializable(with = CoercingStringSerializer::class)
    val fontSize: String = "17",
    @Serializable(with = CoercingStringSerializer::class)
    val fontFamily: String = "default",
    // maxWidth/articlesPerPage existieren serverseitig nicht (nicht in
    // DEFAULT_SETTINGS) – sie werden beim PUT ignoriert und kommen beim GET
    // nie zurück, greifen also immer auf den Default hier zurück.
    @Serializable(with = CoercingStringSerializer::class)
    val maxWidth: String = "800",
    @Serializable(with = CoercingStringSerializer::class)
    val lineHeight: String = "1.6",
    @Serializable(with = CoercingStringSerializer::class)
    val defaultView: String = "unread",
    @Serializable(with = CoercingStringSerializer::class)
    val articlesPerPage: String = "50",
    // Zusätzlich zum bisherigen Schema: Felder, die `PreferencesStore.swift`
    // im `toServerDict()` mitschickt (progressEdge/saveProgress/resumeOnOpen/
    // accentColor). Additiv mit Defaults, damit bestehende Aufrufer/Server-
    // Antworten ohne diese Felder weiter kompatibel bleiben.
    @Serializable(with = CoercingStringSerializer::class)
    val progressEdge: String = "left",
    @Serializable(with = CoercingStringSerializer::class)
    val saveProgress: String = "1",
    @Serializable(with = CoercingStringSerializer::class)
    val resumeOnOpen: String = "1",
    @Serializable(with = CoercingStringSerializer::class)
    val accentColor: String = "#FF3B30",
    // Nur lesend: "1", wenn Meldungen an die Merlin-Entwickler gehen.
    @Serializable(with = CoercingStringSerializer::class)
    val reportsForwarded: String = "0",
    // Uhrzeiten der Schnellauswahl für Erinnerungen; leer bei älteren Servern.
    @Serializable(with = CoercingStringSerializer::class)
    val reminderEveningTime: String = "",
    @Serializable(with = CoercingStringSerializer::class)
    val reminderMorningTime: String = "",
    @Serializable(with = CoercingStringSerializer::class)
    val reminderWeekendTime: String = "",
    @Serializable(with = CoercingStringSerializer::class)
    val reminderNextWeekTime: String = "",
)

// MARK: – Native video (ARD/ZDF/3sat/Arte direct-stream playback)

/**
 * Eine abspielbare Variante aus `GET /articles/{id}/video-stream` (z. B. eine Sprachfassung oder
 * Gebärdensprachversion). `subtitleLanguage` ist Arte-spezifisch (bei ARD/ZDF nicht gesetzt) und
 * erzwingt nach dem Laden die passende Untertitelspur (siehe `NativeVideoPlayerCard`). Äquivalent
 * zu `MerlinAPI.VideoStreamVariant` in `MerlinAPI.swift`.
 */
@Serializable
data class VideoStreamVariant(
    val label: String,
    val url: String,
    val subtitleLanguage: String? = null,
)

/**
 * Antwort des Stream-Resolvers. `available == false`, wenn die Artikel-URL zwar von
 * `ardmediathek.de`/`zdf.de`/`3sat.de`/`arte.tv` stammt, sich aber kein Stream auflösen ließ. Äquivalent zu
 * `MerlinAPI.VideoStreamResponse` in `MerlinAPI.swift`.
 */
@Serializable
data class VideoStreamResponse(
    val available: Boolean,
    val type: String? = null,
    val variants: List<VideoStreamVariant>? = null,
    val defaultIndex: Int? = null,
)

/** [allowComments] fehlt im JSON, wenn null (merlin-server kennt das Feld nicht). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateShareRequest(
    val password: String? = null,
    val expiresAt: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val allowComments: Boolean? = null,
)

@Serializable
data class AllowCommentsRequest(val allowComments: Boolean)

@Serializable
data class ArticleShareResponse(
    val enabled: Boolean,
    val articleId: Int? = null,
    val token: String? = null,
    val hasPassword: Boolean? = null,
    val expiresAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val url: String? = null,
    /** Dürfen Gäste hinter dem Link markieren und kommentieren? null = älterer Server ohne Kommentare. */
    val allowComments: Boolean? = null,
)
