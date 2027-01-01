package dev.merlin.android.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.models.InlineMediaPosition
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.models.ProgressEdge
import dev.merlin.android.models.ReminderTimes
import dev.merlin.android.models.Tag
import dev.merlin.android.models.ReaderFont
import dev.merlin.android.models.ReaderTheme
import dev.merlin.android.network.ArticleCounts
import dev.merlin.android.network.Settings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.merlinDataStore by preferencesDataStore(name = "merlin_prefs")

/**
 * Äquivalent zu `PreferencesStore.swift`: Nutzer-Einstellungen (keine
 * Credentials – dafür [CredentialsStore]) über `DataStore<Preferences>`
 * statt `UserDefaults`. Anders als UserDefaults ist DataStore async/Flow-
 * basiert; daher gibt es hier zusätzlich `suspend fun`-"Snapshot"-Getter für
 * Aufrufer, die (wie das iOS-Original) einen synchron wirkenden Einzelwert
 * brauchen (z. B. [dev.merlin.android.data.ImageCacheService] vor einem Prefetch).
 */
@Singleton
class PreferencesStore @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
) {
    private val dataStore = context.merlinDataStore

    private object Keys {
        val DEFAULT_FILTER = stringPreferencesKey("default_filter")
        val READER_FONT_SIZE = intPreferencesKey("reader_font_size")
        val READER_THEME = stringPreferencesKey("reader_theme")
        val READER_FONT = stringPreferencesKey("reader_font")
        val READER_CUSTOM_FONT_FAMILY = stringPreferencesKey("reader_custom_font_family")
        val PROGRESS_EDGE = stringPreferencesKey("progress_edge")
        val LINE_HEIGHT = doublePreferencesKey("line_height")
        val ACCENT_PROGRESS_COLOR = stringPreferencesKey("accent_progress_color")
        val READER_PAPER_TEXTURE = booleanPreferencesKey("reader_paper_texture")
        val READER_HANDS_FREE_SPEED = doublePreferencesKey("reader_hands_free_speed")
        val SAVE_PROGRESS = booleanPreferencesKey("save_progress")
        val RESUME_ON_OPEN = booleanPreferencesKey("resume_on_open")
        val PREFETCH_WIFI_ONLY = booleanPreferencesKey("prefetch_images_wifi_only")
        val DEVELOPER_MODE = booleanPreferencesKey("developer_mode")
        val UPDATE_CHECKS = booleanPreferencesKey("update_checks")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val IS_CARD_VIEW = booleanPreferencesKey("is_card_view")
        val HIDE_ARCHIVED_IN_TAG_VIEW = booleanPreferencesKey("hide_archived_in_tag_view")
        val REMINDER_EVENING = stringPreferencesKey("reminder_evening_time")
        val REMINDER_MORNING = stringPreferencesKey("reminder_morning_time")
        val REMINDER_WEEKEND = stringPreferencesKey("reminder_weekend_time")
        val REMINDER_NEXT_WEEK = stringPreferencesKey("reminder_next_week_time")
        val REMINDERS_SYNCED = booleanPreferencesKey("reminders_synced")
        val TOUR_DONE = booleanPreferencesKey("tour_done")
        val STATS_PLACES = booleanPreferencesKey("stats_places")
        val STATS_PENDING = stringPreferencesKey("stats_pending_events")
        val EXCLUDED_TAG_IDS = stringPreferencesKey("excluded_tag_ids")
        val EXPANDED_TAG_IDS = stringPreferencesKey("expanded_tag_ids")
        val CACHE_RETENTION_DAYS = intPreferencesKey("cache_retention_days")
        val OFFLINE_AUDIO_DAYS = intPreferencesKey("offline_audio_days")
        val NEEDS_SETTINGS_SYNC = booleanPreferencesKey("needs_settings_sync")
        val CACHED_COUNTS = stringPreferencesKey("cached_article_counts")
        val CACHED_TAGS = stringPreferencesKey("cached_tags")
        val READER_QUOTE_MODE = booleanPreferencesKey("reader_quote_mode")
        val READER_QUOTE_HINT_SHOWN = booleanPreferencesKey("reader_quote_hint_shown")
        val READER_QUOTE_SHOW_AUTHOR = booleanPreferencesKey("reader_quote_show_author")
        val READER_QUOTE_SHOW_SOURCE = booleanPreferencesKey("reader_quote_show_source")
        val READER_QUOTE_BACKDROP = stringPreferencesKey("reader_quote_backdrop")
        val READER_QUOTE_FONT = stringPreferencesKey("reader_quote_font")
        val READER_QUOTE_FONT_SIZE = doublePreferencesKey("reader_quote_font_size")
        val READER_QUOTE_TEXT_COLOR = stringPreferencesKey("reader_quote_text_color")
        val READER_QUOTE_GLOW = booleanPreferencesKey("reader_quote_glow")
        val READER_QUOTE_BLUR = doublePreferencesKey("reader_quote_blur")
    }

    private fun positionKey(articleId: Int) = doublePreferencesKey("pos_$articleId")
    private fun progressKey(articleId: Int) = doublePreferencesKey("pct_$articleId")
    /** Epoch-Millis des letzten lokalen Progress-Writes – treibt Last-Write-Wins gegen den Server. */
    private fun progressTsKey(articleId: Int) = longPreferencesKey("pctts_$articleId")

    // MARK: – App-Einstellungen (reaktiv für Compose via collectAsState)

    val defaultFilter: Flow<ArticleFilter> = dataStore.data.map { prefs ->
        ArticleFilter.fromStoredName(prefs[Keys.DEFAULT_FILTER])
    }
    suspend fun setDefaultFilter(value: ArticleFilter) = dataStore.edit { it[Keys.DEFAULT_FILTER] = value.name }

    val readerFontSize: Flow<Int> = dataStore.data.map { it[Keys.READER_FONT_SIZE] ?: 17 }
    suspend fun setReaderFontSize(value: Int) = dataStore.edit { it[Keys.READER_FONT_SIZE] = value }

    val readerTheme: Flow<ReaderTheme> = dataStore.data.map { prefs ->
        prefs[Keys.READER_THEME]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: ReaderTheme.AUTO
    }
    suspend fun setReaderTheme(value: ReaderTheme) = dataStore.edit { it[Keys.READER_THEME] = value.name }

    val readerFont: Flow<ReaderFont> = dataStore.data.map { prefs ->
        prefs[Keys.READER_FONT]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: ReaderFont.SYSTEM
    }
    suspend fun setReaderFont(value: ReaderFont) = dataStore.edit { it[Keys.READER_FONT] = value.name }

    /**
     * Auf dem Gerät installierte Schriftfamilie (siehe `InstalledFonts`), die die Voreinstellung
     * [readerFont] für den Artikeltext überschreibt; `null` = Voreinstellung nutzen.
     * Bewusst nur lokal und NICHT mit dem Server gesynct: welche Schriften installiert sind, ist
     * gerätespezifisch (iOS kennt z. B. kein "Noto Serif"). Zum Server geht weiter nur die
     * Voreinstellung, die zugleich als CSS-Fallback dient.
     */
    val readerCustomFontFamily: Flow<String?> = dataStore.data.map { it[Keys.READER_CUSTOM_FONT_FAMILY] }
    suspend fun setReaderCustomFontFamily(value: String?) = dataStore.edit {
        if (value.isNullOrBlank()) it.remove(Keys.READER_CUSTOM_FONT_FAMILY) else it[Keys.READER_CUSTOM_FONT_FAMILY] = value
    }

    val progressEdge: Flow<ProgressEdge> = dataStore.data.map { prefs ->
        prefs[Keys.PROGRESS_EDGE]?.let { runCatching { ProgressEdge.valueOf(it) }.getOrNull() } ?: ProgressEdge.LEFT
    }
    suspend fun setProgressEdge(value: ProgressEdge) = dataStore.edit { it[Keys.PROGRESS_EDGE] = value.name }

    val lineHeight: Flow<Double> = dataStore.data.map { it[Keys.LINE_HEIGHT] ?: 1.6 }
    suspend fun setLineHeight(value: Double) = dataStore.edit { it[Keys.LINE_HEIGHT] = value }

    val accentProgressColorHex: Flow<String> = dataStore.data.map { it[Keys.ACCENT_PROGRESS_COLOR] ?: "#FF3B30" }
    suspend fun setAccentProgressColorHex(value: String) = dataStore.edit { it[Keys.ACCENT_PROGRESS_COLOR] = value }

    // Freihand-Lesemodus (Äquivalent zu `readerHandsFreeSpeed` in iOS'
    // PreferencesStore.swift). Wie unter iOS nur lokal, nicht mit dem Server gesynct.

    /**
     * Papierstruktur als Reader-Hintergrund (`reader_paper_texture` in SETTINGS.md, Standard: an).
     * Wirkt nur in Hell/Sepia, Dunkel bleibt reines Schwarz. Wie unter iOS
     * (`readerPaperTexture` in PreferencesStore.swift) nur lokal, nicht mit dem Server gesynct.
     */
    val readerPaperTexture: Flow<Boolean> = dataStore.data.map { it[Keys.READER_PAPER_TEXTURE] ?: true }
    suspend fun setReaderPaperTexture(value: Boolean) = dataStore.edit { it[Keys.READER_PAPER_TEXTURE] = value }

    /** Zuletzt gewählte Slider-Stellung 0…1 (siehe [dev.merlin.android.ui.reader.AutoScrollController.speedDpPerSecond]). */
    val readerHandsFreeSpeed: Flow<Double> = dataStore.data.map {
        (it[Keys.READER_HANDS_FREE_SPEED] ?: 0.42).coerceIn(0.0, 1.0)
    }
    suspend fun setReaderHandsFreeSpeed(value: Double) =
        dataStore.edit { it[Keys.READER_HANDS_FREE_SPEED] = value.coerceIn(0.0, 1.0) }

    // Zitat-Tafel (Äquivalent zu `readerQuoteMode` … `readerQuoteBlur` in iOS' PreferencesStore.swift,
    // siehe `reader_quote_*` in merlin-featureset/SETTINGS.md). Wie unter iOS nur lokal, nicht gesynct.
    /** Knopf „Zitat-Tafel“ an der Markierungsleiste einblenden (Standard: an). */
    val readerQuoteMode: Flow<Boolean> = dataStore.data.map { it[Keys.READER_QUOTE_MODE] ?: true }
    suspend fun setReaderQuoteMode(value: Boolean) = dataStore.edit { it[Keys.READER_QUOTE_MODE] = value }

    /** Hinweis „Tippen zum Schließen“ schon einmal gezeigt. */
    suspend fun readerQuoteHintShown(): Boolean = dataStore.data.first()[Keys.READER_QUOTE_HINT_SHOWN] ?: false
    suspend fun setReaderQuoteHintShown() = dataStore.edit { it[Keys.READER_QUOTE_HINT_SHOWN] = true }

    /** Gemerkte Gestaltung der Zitat-Tafel; Enum-Werte als Namen (siehe `QuoteCard.kt`). */
    val readerQuotePrefs: Flow<QuotePrefs> = dataStore.data.map {
        QuotePrefs(
            showAuthor = it[Keys.READER_QUOTE_SHOW_AUTHOR] ?: false,
            showSource = it[Keys.READER_QUOTE_SHOW_SOURCE] ?: false,
            backdrop = it[Keys.READER_QUOTE_BACKDROP],
            font = it[Keys.READER_QUOTE_FONT],
            fontSize = it[Keys.READER_QUOTE_FONT_SIZE] ?: 0.0,
            textColor = it[Keys.READER_QUOTE_TEXT_COLOR],
            glow = it[Keys.READER_QUOTE_GLOW] ?: true,
            blur = (it[Keys.READER_QUOTE_BLUR] ?: 16.0).coerceIn(0.0, 40.0),
        )
    }
    suspend fun setReaderQuotePrefs(value: QuotePrefs) = dataStore.edit {
        it[Keys.READER_QUOTE_SHOW_AUTHOR] = value.showAuthor
        it[Keys.READER_QUOTE_SHOW_SOURCE] = value.showSource
        value.backdrop?.let { v -> it[Keys.READER_QUOTE_BACKDROP] = v }
        value.font?.let { v -> it[Keys.READER_QUOTE_FONT] = v }
        it[Keys.READER_QUOTE_FONT_SIZE] = value.fontSize
        value.textColor?.let { v -> it[Keys.READER_QUOTE_TEXT_COLOR] = v }
        it[Keys.READER_QUOTE_GLOW] = value.glow
        it[Keys.READER_QUOTE_BLUR] = value.blur.coerceIn(0.0, 40.0)
    }

    /** Default `true`: konservativ, vermeidet unerwarteten Datenverbrauch. */
    val saveProgress: Flow<Boolean> = dataStore.data.map { it[Keys.SAVE_PROGRESS] ?: true }
    suspend fun setSaveProgress(value: Boolean) = dataStore.edit { it[Keys.SAVE_PROGRESS] = value }

    val resumeOnOpen: Flow<Boolean> = dataStore.data.map { it[Keys.RESUME_ON_OPEN] ?: true }
    suspend fun setResumeOnOpen(value: Boolean) = dataStore.edit { it[Keys.RESUME_ON_OPEN] = value }

    val prefetchImagesOnWifiOnly: Flow<Boolean> = dataStore.data.map { it[Keys.PREFETCH_WIFI_ONLY] ?: true }
    suspend fun setPrefetchImagesOnWifiOnly(value: Boolean) = dataStore.edit { it[Keys.PREFETCH_WIFI_ONLY] = value }
    /** Synchroner Snapshot für Aufrufer außerhalb von Compose (z. B. [ImageCacheService]). */
    suspend fun isPrefetchImagesOnWifiOnly(): Boolean = prefetchImagesOnWifiOnly.first()

    val developerMode: Flow<Boolean> = dataStore.data.map { it[Keys.DEVELOPER_MODE] ?: false }
    suspend fun setDeveloperMode(value: Boolean) = dataStore.edit { it[Keys.DEVELOPER_MODE] = value }

    /**
     * Update-Prüfung gegen GitHub, je Gerät, nicht server-synchronisiert. Ab Werk an; vor der
     * Aufnahme bei F-Droid wieder ausschalten (siehe FDROID.md).
     */
    val updateChecksEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.UPDATE_CHECKS] ?: true }
    suspend fun setUpdateChecksEnabled(value: Boolean) = dataStore.edit { it[Keys.UPDATE_CHECKS] = value }
    val lastUpdateCheck: Flow<Long> = dataStore.data.map { it[Keys.LAST_UPDATE_CHECK] ?: 0L }
    suspend fun setLastUpdateCheck(millis: Long) = dataStore.edit { it[Keys.LAST_UPDATE_CHECK] = millis }

    /**
     * Anzahl Tage, die Artikel offline (im lokalen Room-Cache) vorgehalten werden,
     * bevor [ArticleCacheService] sie automatisch entfernt – gilt einheitlich für
     * alle Artikel (auch Favoriten/Archiv), gezählt seit dem letzten lokalen Sync
     * (Upsert), nicht seit der Erstellung auf dem Server. 0 = gar nicht offline
     * vorhalten. Bewusst NICHT server-synchronisiert (wie [prefetchImagesOnWifiOnly])
     * – Speicherkapazität/-bedarf ist pro Gerät unterschiedlich. Default 30.
     */
    /** Tage, die heruntergeladenes Vorlese-Audio bleibt: 0 = bis zum Archivieren, `null` = noch zu fragen. */
    val offlineAudioDays: Flow<Int?> = dataStore.data.map { it[Keys.OFFLINE_AUDIO_DAYS] }
    suspend fun setOfflineAudioDays(value: Int) = dataStore.edit { it[Keys.OFFLINE_AUDIO_DAYS] = value }

    val cacheRetentionDays: Flow<Int> = dataStore.data.map { it[Keys.CACHE_RETENTION_DAYS] ?: 30 }
    suspend fun setCacheRetentionDays(value: Int) = dataStore.edit { it[Keys.CACHE_RETENTION_DAYS] = value }
    /** Synchroner Snapshot für Aufrufer außerhalb von Compose (z. B. [ArticleCacheService]). */
    suspend fun getCacheRetentionDays(): Int = cacheRetentionDays.first()

    /**
     * Äquivalent zu iOS' `@AppStorage("merlinIsCardView")` (ArticleListView.swift):
     * lokale, NICHT server-synchronisierte Anzeigepräferenz (List- vs. Card-Ansicht).
     * Default `true` (Kartenansicht) – bewusste Abweichung vom iOS-Default (dort `false`),
     * auf expliziten Wunsch des Nutzers für Android.
     */
    val isCardView: Flow<Boolean> = dataStore.data.map { it[Keys.IS_CARD_VIEW] ?: true }
    suspend fun setIsCardView(value: Boolean) = dataStore.edit { it[Keys.IS_CARD_VIEW] = value }

    /** „Archivierte ausblenden“ in der Tag-Ansicht (Zahnrad-Menü), gilt für alle Tags. */
    val hideArchivedInTagView: Flow<Boolean> = dataStore.data.map { it[Keys.HIDE_ARCHIVED_IN_TAG_VIEW] ?: false }
    suspend fun setHideArchivedInTagView(value: Boolean) = dataStore.edit { it[Keys.HIDE_ARCHIVED_IN_TAG_VIEW] = value }

    /**
     * Äquivalent zu iOS' `merlin_tour_done`: App-Tour gesehen oder übersprungen. Lokal, nicht
     * server-synchronisiert; „App-Tour“ im Seitenmenü setzt es zurück.
     */
    val tourDone: Flow<Boolean> = dataStore.data.map { it[Keys.TOUR_DONE] ?: false }
    suspend fun setTourDone(value: Boolean) = dataStore.edit { it[Keys.TOUR_DONE] = value }

    /** Tag-IDs, deren Artikel in der Artikelliste ausgeblendet werden. */
    val excludedTagIds: Flow<Set<Int>> = dataStore.data.map { prefs ->
        prefs[Keys.EXCLUDED_TAG_IDS]?.let { runCatching { json.decodeFromString<Set<Int>>(it) }.getOrNull() } ?: emptySet()
    }
    suspend fun setExcludedTagIds(value: Set<Int>) = dataStore.edit { it[Keys.EXCLUDED_TAG_IDS] = json.encodeToString(value) }

    /**
     * Im Seitenmenü aufgeklappte Eltern-Tags (verschachtelte Tags), Äquivalent zu
     * `@AppStorage("merlinExpandedTagIds")` in `ListFlyoutModifier.swift`. Nur lokal.
     */
    val expandedTagIds: Flow<Set<Int>> = dataStore.data.map { prefs ->
        prefs[Keys.EXPANDED_TAG_IDS]?.let { runCatching { json.decodeFromString<Set<Int>>(it) }.getOrNull() } ?: emptySet()
    }
    suspend fun setExpandedTagIds(value: Set<Int>) = dataStore.edit { it[Keys.EXPANDED_TAG_IDS] = json.encodeToString(value) }

    // MARK: – Lesepositionen
    //
    // Synchronisiert wird der Fortschritt als Fraktion (0..1), nicht der
    // Pixel-Offset: Pixel sind gerätespezifisch (Bildschirmbreite/Schriftgröße),
    // die Fraktion ist portabel. Zusätzlich wird ein Epoch-Millis-Zeitstempel
    // gespeichert, der die geräteübergreifende Last-Write-Wins-Auflösung gegen
    // den Server treibt (siehe ArticleReaderViewModel).

    /** Fortschritt 0–1 (für Card-Anzeige UND Wiederherstellung der Leseposition). */
    suspend fun savedScrollProgress(articleId: Int): Float = dataStore.data.first()[progressKey(articleId)]?.toFloat() ?: 0f

    /**
     * Alle lokal gespeicherten Fortschritte als `articleId → (Fraktion, Zeitstempel)`, reaktiv –
     * Äquivalent zu iOS' `articleProgressDidUpdate`-Notification, über die Zeile/Karte ihren
     * Lesefortschritt neu laden, sobald der Reader schreibt.
     */
    val scrollProgressById: Flow<Map<Int, Pair<Float, Long>>> = dataStore.data.map { prefs ->
        val map = prefs.asMap()
        map.keys.mapNotNull { key ->
            val id = key.name.removePrefix("pct_").takeIf { key.name.startsWith("pct_") }?.toIntOrNull()
                ?: return@mapNotNull null
            val pct = (map[key] as? Double)?.toFloat() ?: return@mapNotNull null
            val ts = prefs[progressTsKey(id)] ?: 0L
            id to (pct to ts)
        }.toMap()
    }

    /** Epoch-Millis des letzten lokalen Progress-Writes (0 = noch nie auf diesem Gerät gespeichert). */
    suspend fun savedScrollTimestamp(articleId: Int): Long = dataStore.data.first()[progressTsKey(articleId)] ?: 0L

    /** Schreibt Fortschritt + Zeitstempel atomar in einem DataStore-Edit. */
    suspend fun saveScrollProgress(articleId: Int, progress: Float, updatedAt: Long) = dataStore.edit {
        it[progressKey(articleId)] = progress.toDouble()
        it[progressTsKey(articleId)] = updatedAt
    }

    // Stände der Player mitten im Text, je Artikel als JSON {Medien-URL: Stand}.
    private fun inlineMediaKey(articleId: Int) = stringPreferencesKey("media_$articleId")

    suspend fun savedInlineMediaPositions(articleId: Int): Map<String, InlineMediaPosition> =
        dataStore.data.first()[inlineMediaKey(articleId)]
            ?.let { runCatching { json.decodeFromString<Map<String, InlineMediaPosition>>(it) }.getOrNull() }
            ?: emptyMap()

    suspend fun saveInlineMediaPositions(articleId: Int, positions: Map<String, InlineMediaPosition>) = dataStore.edit {
        it[inlineMediaKey(articleId)] = json.encodeToString(positions)
    }

    suspend fun clearReadingPositions() = dataStore.edit { prefs ->
        val toRemove = prefs.asMap().keys.filter {
            it.name.startsWith("pos_") || it.name.startsWith("pct_") || it.name.startsWith("pctts_") || it.name.startsWith("media_")
        }
        toRemove.forEach { prefs.remove(it) }
    }

    // MARK: – Offline-Stand des Seitenmenüs

    /**
     * Letzter bekannter Stand von Zählern und Tags fürs Seitenmenü, damit es auch offline (v.a.
     * nach einem Kaltstart ohne Verbindung) nicht leer bzw. bei 0 steht. Wird bei jeder Änderung
     * aus [dev.merlin.android.viewmodel.ArticlesViewModel] geschrieben; `null` = nichts gespeichert.
     */
    suspend fun cachedCounts(): ArticleCounts? = dataStore.data.first()[Keys.CACHED_COUNTS]
        ?.let { runCatching { json.decodeFromString<ArticleCounts>(it) }.getOrNull() }
    suspend fun setCachedCounts(value: ArticleCounts) = dataStore.edit { it[Keys.CACHED_COUNTS] = json.encodeToString(value) }

    suspend fun cachedTags(): List<Tag>? = dataStore.data.first()[Keys.CACHED_TAGS]
        ?.let { runCatching { json.decodeFromString<List<Tag>>(it) }.getOrNull() }
    suspend fun setCachedTags(value: List<Tag>) = dataStore.edit { it[Keys.CACHED_TAGS] = json.encodeToString(value) }

    /** Beim Logout/„Cache leeren“: Zähler und Tags des alten Kontos nicht weiter anzeigen. */
    suspend fun clearCachedListMeta() = dataStore.edit {
        it.remove(Keys.CACHED_COUNTS)
        it.remove(Keys.CACHED_TAGS)
    }

    // MARK: – Erinnerungen

    val reminderTimes: Flow<ReminderTimes> = dataStore.data.map { it.reminderTimes() }

    suspend fun setReminderTimes(value: ReminderTimes) = dataStore.edit {
        it[Keys.REMINDER_EVENING] = value.evening
        it[Keys.REMINDER_MORNING] = value.morning
        it[Keys.REMINDER_WEEKEND] = value.weekend
        it[Keys.REMINDER_NEXT_WEEK] = value.nextWeek
    }

    /** Nur die Uhrzeiten aus den Server-Settings übernehmen (leer = älterer Server). */
    suspend fun loadReminderTimes(settings: Settings) {
        dataStore.edit { it.applyReminderTimes(settings) }
    }

    /** Ob der Server Erinnerungen abgleicht; steuert den Hinweis bei kurzfristigen Erinnerungen. */
    val remindersSynced: Flow<Boolean> = dataStore.data.map { it[Keys.REMINDERS_SYNCED] ?: false }

    suspend fun setRemindersSynced(value: Boolean) = dataStore.edit { it[Keys.REMINDERS_SYNCED] = value }

    private fun Preferences.reminderTimes(): ReminderTimes {
        val defaults = ReminderTimes()
        return ReminderTimes(
            evening = this[Keys.REMINDER_EVENING] ?: defaults.evening,
            morning = this[Keys.REMINDER_MORNING] ?: defaults.morning,
            weekend = this[Keys.REMINDER_WEEKEND] ?: defaults.weekend,
            nextWeek = this[Keys.REMINDER_NEXT_WEEK] ?: defaults.nextWeek,
        )
    }

    private fun MutablePreferences.applyReminderTimes(settings: Settings) {
        if (settings.reminderEveningTime.isNotEmpty()) this[Keys.REMINDER_EVENING] = settings.reminderEveningTime
        if (settings.reminderMorningTime.isNotEmpty()) this[Keys.REMINDER_MORNING] = settings.reminderMorningTime
        if (settings.reminderWeekendTime.isNotEmpty()) this[Keys.REMINDER_WEEKEND] = settings.reminderWeekendTime
        if (settings.reminderNextWeekTime.isNotEmpty()) this[Keys.REMINDER_NEXT_WEEK] = settings.reminderNextWeekTime
    }

    // MARK: – Server-Sync

    /**
     * Merkt sich, dass ein `updateSettings`-Push wegen fehlender Verbindung fehlgeschlagen ist
     * und noch aussteht – gelesen/geschrieben von [SettingsSyncQueue]. Persistiert (statt
     * In-Memory), damit ein Prozess-Tod zwischen Fehlschlag und WorkManager-Retry das Flag nicht
     * verliert.
     */
    suspend fun needsSettingsSync(): Boolean = dataStore.data.first()[Keys.NEEDS_SETTINGS_SYNC] ?: false
    suspend fun setNeedsSettingsSync(value: Boolean) = dataStore.edit { it[Keys.NEEDS_SETTINGS_SYNC] = value }

    /** Wendet ein vom Server geladenes Settings-Objekt an (Server gewinnt). */
    suspend fun loadFromServer(settings: Settings) {
        dataStore.edit { prefs ->
            runCatching { ReaderTheme.valueOf(settings.theme.uppercase()) }.getOrNull()?.let { prefs[Keys.READER_THEME] = it.name }
            prefs[Keys.READER_FONT] = ReaderFont.fromServerValue(settings.fontFamily).name
            settings.fontSize.toIntOrNull()?.let { prefs[Keys.READER_FONT_SIZE] = it }
            settings.lineHeight.toDoubleOrNull()?.let { prefs[Keys.LINE_HEIGHT] = it }
            prefs[Keys.PROGRESS_EDGE] = ProgressEdge.fromServerValue(settings.progressEdge).name
            prefs[Keys.DEFAULT_FILTER] = ArticleFilter.fromServerValue(settings.defaultView).name
            prefs[Keys.SAVE_PROGRESS] = settings.saveProgress == "1" || settings.saveProgress == "true"
            prefs[Keys.RESUME_ON_OPEN] = settings.resumeOnOpen == "1" || settings.resumeOnOpen == "true"
            if (settings.accentColor.isNotEmpty()) prefs[Keys.ACCENT_PROGRESS_COLOR] = settings.accentColor
            prefs.applyReminderTimes(settings)
        }
    }

    /** Serialisiert alle sync-fähigen Einstellungen für den Server-PUT. */
    suspend fun toServerSettings(): Settings {
        val prefs = dataStore.data.first()
        val theme = prefs[Keys.READER_THEME]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: ReaderTheme.AUTO
        val font = prefs[Keys.READER_FONT]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: ReaderFont.SYSTEM
        val edge = prefs[Keys.PROGRESS_EDGE]?.let { runCatching { ProgressEdge.valueOf(it) }.getOrNull() } ?: ProgressEdge.LEFT
        val filter = ArticleFilter.fromStoredName(prefs[Keys.DEFAULT_FILTER])
        return Settings(
            theme = theme.serverValue,
            fontSize = (prefs[Keys.READER_FONT_SIZE] ?: 17).toString(),
            fontFamily = font.serverValue,
            lineHeight = (prefs[Keys.LINE_HEIGHT] ?: 1.6).toString(),
            defaultView = filter.serverValue,
            progressEdge = edge.serverValue,
            saveProgress = if (prefs[Keys.SAVE_PROGRESS] ?: true) "1" else "0",
            resumeOnOpen = if (prefs[Keys.RESUME_ON_OPEN] ?: true) "1" else "0",
            accentColor = prefs[Keys.ACCENT_PROGRESS_COLOR] ?: "#FF3B30",
            reminderEveningTime = prefs.reminderTimes().evening,
            reminderMorningTime = prefs.reminderTimes().morning,
            reminderWeekendTime = prefs.reminderTimes().weekend,
            reminderNextWeekTime = prefs.reminderTimes().nextWeek,
        )
    }

    // ── Lesestatistik ───────────────────────────────────────────────────────
    /** Ob dieses Gerät Orte für die Statistik erfasst (braucht die Standort-Berechtigung). */
    val statsPlaces: Flow<Boolean> = dataStore.data.map { it[Keys.STATS_PLACES] ?: false }

    suspend fun setStatsPlaces(enabled: Boolean) {
        dataStore.edit { it[Keys.STATS_PLACES] = enabled }
    }

    /** JSON der noch nicht zugestellten Meldungen, siehe StatsService. */
    suspend fun pendingStatsEvents(): String = dataStore.data.first()[Keys.STATS_PENDING].orEmpty()

    suspend fun setPendingStatsEvents(json: String) {
        dataStore.edit { it[Keys.STATS_PENDING] = json }
    }
}

/**
 * Gestaltung der Zitat-Tafel, wie sie [PreferencesStore] speichert. [backdrop]/[font]/[textColor]
 * sind die Namen der Enums in `ui/reader/QuoteCard.kt` (`null` = Standard), [fontSize] in sp
 * (0 = Schriftgröße des Readers), [blur] in dp (0…40).
 */
data class QuotePrefs(
    val showAuthor: Boolean = false,
    val showSource: Boolean = false,
    val backdrop: String? = null,
    val font: String? = null,
    val fontSize: Double = 0.0,
    val textColor: String? = null,
    val glow: Boolean = true,
    val blur: Double = 16.0,
)
