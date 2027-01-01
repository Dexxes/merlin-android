package dev.merlin.android.ui.reader

import dev.merlin.android.ui.components.AudioDownload
import dev.merlin.android.ui.components.AudioRetentionDialog
import dev.merlin.android.ui.components.TtsPanel
import dev.merlin.android.viewmodel.TtsViewModel
import dev.merlin.android.viewmodel.GeniosViewModel
import dev.merlin.android.models.GeniosSearch
import dev.merlin.android.models.GeniosLink
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalConfiguration
import android.content.ClipData
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.view.Window
import android.view.WindowManager
import dev.merlin.android.ui.theme.LocalSystemBarColors
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import android.os.SystemClock
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import dev.merlin.android.R
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.merlin.android.models.Article
import dev.merlin.android.models.ContentGroup
import dev.merlin.android.models.FileMetadataParser
import dev.merlin.android.models.Highlight
import dev.merlin.android.models.HighlightCreate
import dev.merlin.android.models.ProgressEdge
import dev.merlin.android.models.ReaderFont
import dev.merlin.android.models.ReaderTheme
import dev.merlin.android.share.rememberArticleSharer
import dev.merlin.android.ui.screens.EditTagsDialog
import dev.merlin.android.ui.screens.RenameFileDialog
import dev.merlin.android.viewmodel.ArticleReaderViewModel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Äquivalent zu `ArticleReaderView.swift`. Die Meta-Zeile (Site/Autor/
 * Lesezeit) + Tags ist kein eigener, fixierter Compose-Header mehr, sondern Teil
 * des HTML-Inhalts in [ReaderWebView] (siehe `ReaderHtmlBuilder.buildHeaderHtml`)
 * und scrollt dadurch wie im iOS-Original ganz normal mit. Der
 * Fortschrittsbalken ([ProgressBarOverlay]) liegt als Overlay über dem
 * *gesamten* Bildschirm (siehe Kommentar an dessen Aufrufstelle). Die Aktionen liegen wie
 * unter iOS in zwei Menüs am schwebenden Dock ([ReaderDock]), im Querformat am
 * [ReaderFanButton].
 *
 * Der Menüpunkt zum Erinnern öffnet [ReminderSheet], der zum Melden des Artikels öffnet
 * [ReportArticleSheet], ein Tap auf ein Bild im Reader öffnet [ImageLightboxScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleReaderScreen(
    // Zurück läuft über das Dock, die System-Zurück-Geste/-Taste (NavHost → `popBackStack`)
    // sowie über "Archivieren und zurück" und das Löschen eines Artikels.
    onBack: () -> Unit,
    // Unterschied zu iOS: dort teilen sich Liste und Reader dieselbe `ArticlesViewModel`-
    // Instanz, hier nicht (siehe Architektur-Hinweis in Structure.md). Damit archivierte/
    // favorisierte/getaggte/gelöschte Artikel beim Zurücknavigieren sofort aus der Liste
    // verschwinden (statt erst beim nächsten `load()`), meldet der Reader jede Änderung über
    // diese beiden Callbacks an den Aufrufer zurück (`MainActivity` verdrahtet sie auf die
    // geteilte `ArticlesViewModel`-Instanz der "list"-Route).
    onArticleChanged: (Article) -> Unit = {},
    onArticleDeleted: (Int) -> Unit = {},
    // Äquivalent zur iOS-Navigation aus dem Paywall-Banner zu `SiteCredentialsView`: der Reader
    // kennt keine eigene Navigationsroute für `SiteCredentialsScreen`, daher reicht `MainActivity`
    // hier nur die Sprung-Aktion durch.
    onNavigateToSiteCredentials: (domain: String) -> Unit = {},
    viewModel: ArticleReaderViewModel = hiltViewModel(),
    geniosViewModel: GeniosViewModel = hiltViewModel(),
    ttsViewModel: TtsViewModel = hiltViewModel(),
) {
    val ttsState by ttsViewModel.state.collectAsState()
    val offlineAudio by ttsViewModel.offlineState.collectAsState()
    val offlineAudioDays by ttsViewModel.offlineAudioDays.collectAsState(initial = null)
    var askAudioRetention by remember { mutableStateOf(false) }
    val article by viewModel.article.collectAsState()
    val geniosLibraries by geniosViewModel.libraries.collectAsState()
    val geniosSelectedIds by geniosViewModel.selectedIds.collectAsState()
    val geniosLoginDomains by geniosViewModel.loginDomains.collectAsState()
    // Läuft bei jeder Rückkehr in den Reader neu, also auch nach Änderungen an den Zugangsdaten.
    LaunchedEffect(Unit) {
        geniosViewModel.refresh()
        geniosViewModel.loadLoginDomains()
    }
    // Ein Such-Link je Genios-Adresse der angehakten Bibliotheken (siehe GeniosSearch). Leer auch
    // bei Artikeln ohne Paywall und solange die eigenen Logins nicht geladen sind.
    val geniosLinks = remember(article, geniosLibraries, geniosSelectedIds, geniosLoginDomains) {
        val current = article
        val loginDomains = geniosLoginDomains
        val paywalled = current != null && (current.requiresLoginDomain != null || current.isPaywalled)
        if (current == null || !paywalled || loginDomains == null || current.isProcessing || current.fileId != null) {
            emptyList()
        } else {
            geniosLibraries.filter { it.id in geniosSelectedIds }.mapNotNull { library ->
                GeniosSearch.url(
                    current.url, current.title, current.author, current.siteName,
                    current.publishedAt, loginDomains, library.host,
                )?.let { GeniosLink(library.name, it) }
            }.distinctBy { it.url }
        }
    }
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val deleted by viewModel.deleted.collectAsState()
    val highlights by viewModel.highlights.collectAsState()
    val commentState by viewModel.comments.state.collectAsState()
    val appearance by viewModel.appearance.collectAsState()
    val progressEdge by viewModel.progressEdge.collectAsState()
    val accentColorHex by viewModel.accentColorHex.collectAsState()
    val quoteMode by viewModel.quoteMode.collectAsState()
    val quotePrefs by viewModel.quotePrefs.collectAsState()
    val readerHintsPending by viewModel.readerHintsPending.collectAsState()

    // Native Chrome (ReaderHeader/ReaderBottomBar) folgt bewusst dem gewählten
    // Reader-Theme statt `MaterialTheme.colorScheme` (System-Theme) – sonst klafft die Chrome
    // weiß/hell auseinander, wenn der Nutzer z.B. "Dunkel" als Reader-Theme wählt, während das
    // System-Theme hell ist (oder umgekehrt bei "Hell" auf einem Dark-Mode-Gerät). Siehe
    // `rememberReaderChromeColors`-Kommentar/iOS-Äquivalent (`readerBgColor` & Co.).
    val chromeColors = rememberReaderChromeColors(appearance.theme)

    // Status- und Navigationsleiste folgen normalerweise `MerlinTheme`/`Theme.kt`, also dem
    // System-Theme – exakt derselbe Bug wie bei Header/Bottom-Bar oben, nur auf
    // Systemleisten-Ebene: weicht das gewählte Reader-Theme vom System-Theme ab, bleiben Status-
    // und Navigationsleiste in der falschen (System-)Farbe, während die restliche Reader-Chrome
    // schon auf `chromeColors` umgestellt ist – sichtbar als weißer Streifen oben/unten im
    // Screenshot. Für die Dauer des Readers daher explizit auf `chromeColors.background`
    // umfärben und beim Verlassen wieder auf die System-Theme-Farbe zurücksetzen.
    val isChromeDark = chromeColors.background.luminance() < 0.5f
    val view = LocalView.current
    val systemBars = LocalSystemBarColors.current
    // Rücksetzwert beim Verlassen: bewusst NICHT `isSystemInDarkTheme()`, sondern das App-Theme
    // selbst (`MaterialTheme.colorScheme`, von der umschließenden `MerlinTheme` in Theme.kt anhand
    // der Nutzer-Auswahl gesetzt). Vorher wurde hier auf den rohen System-Modus zurückgesetzt –
    // weicht die Nutzer-Auswahl vom System ab (z.B. App-Theme "Dunkel" bei hellem System-Theme),
    // landete man nach dem Verlassen des Readers in genau der falschen Hell/Dunkel-Kombination
    // (Hintergrund vs. Icon-Kontrast), die als helle/weiße Leiste sichtbar wird.
    val appIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // Die Statusleiste färbt ein eigener SideEffect weiter unten (Akzentfarbe hinter dem Plakat-Header).
    SideEffect {
        if (!view.isInEditMode) {
            val window = (view.context as Activity).window
            systemBars?.navigationBar = chromeColors.background
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightNavigationBars = !isChromeDark
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!view.isInEditMode) {
                val window = (view.context as Activity).window
                systemBars?.statusBar = null
                systemBars?.navigationBar = null
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !appIsDark
                insetsController.isAppearanceLightNavigationBars = !appIsDark
            }
        }
    }

    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var openMenu by remember { mutableStateOf<ReaderMenu?>(null) }
    var fanExpanded by remember { mutableStateOf(false) }
    // Telefon im Querformat: wenig Höhe, der Fächer-Knopf ersetzt das Dock (iOS: compact height).
    val configuration = LocalConfiguration.current
    val isCompactLandscape = configuration.screenHeightDp < 480 && configuration.screenWidthDp > configuration.screenHeightDp
    val snackbarHostState = remember { SnackbarHostState() }

    // Wiederherzustellende Leseposition (Fraktion 0..1) – wird vom ViewModel erst
    // nach dem Artikel-Load gesetzt (geräteübergreifende Last-Write-Wins-Auflösung,
    // siehe ArticleReaderViewModel). `null` = noch nicht ermittelt → Ladeindikator.
    val initialScrollProgress by viewModel.initialScrollProgress.collectAsState()
    val supportBox by viewModel.supportBox.collectAsState()
    val remoteScrollProgress by viewModel.remoteScrollProgress.collectAsState()
    val isAwaitingServer by viewModel.isAwaitingServer.collectAsState()
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showFileMetadata by remember { mutableStateOf(false) }
    val shareArticle = rememberArticleSharer()
    val currentReminder by viewModel.currentReminder.collectAsState()
    val pdfFileMetadata = remember(article?.id, article?.content) {
        article?.takeIf { it.fileId != null && it.isPdf }?.content?.let(FileMetadataParser::parse)
    }
    var showReminderSheet by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var showTagsSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showShareLinkSheet by remember { mutableStateOf(false) }
    val allTags by viewModel.allTags.collectAsState()
    var lightboxState by remember { mutableStateOf<LightboxState?>(null) }
    // Farbleiste: sichtbar bei einer Auswahl ([selectionRect]) oder einer angetippten Markierung
    // ([tappedHighlightId], dann mit Kommentieren/Entfernen statt neu Markieren).
    var selectionRect by remember { mutableStateOf<ReaderJsBridge.SelectionRect?>(null) }
    var tappedHighlightId by remember { mutableStateOf<Int?>(null) }
    // Markierung mit Kommentaren: erst nach Rückfrage entfernen (wie iOS).
    var highlightToDelete by remember { mutableStateOf<Highlight?>(null) }
    // Zitat-Tafel (siehe QuoteCard.kt): offen, solange eine Sitzung besteht (im ViewModel, damit
    // sie eine Drehung übersteht).
    val quoteSession = viewModel.quoteSession
    var commentFocus by remember { mutableStateOf<CommentFocus?>(null) }
    // Markieren, Kommentieren, Suchen: an die WebView des Text- bzw. PDF-Readers.
    var documentActions by remember { mutableStateOf<ReaderDocumentActions?>(null) }
    var showFind by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findResult by remember { mutableStateOf<FindResult?>(null) }
    var infoPopover by remember { mutableStateOf<ReaderJsBridge.InfoPopover?>(null) }
    var scrollProgress by remember { mutableFloatStateOf(0f) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    // Nicht-persistenter Dismiss-State für PaywallWarningBanner (siehe dortiger Kommentar) –
    // pro Artikel zurückgesetzt, damit ein Wechsel zu einem anderen Artikel den Banner wieder zeigt.
    var paywallBannerDismissed by remember(viewModel.articleId) { mutableStateOf(false) }
    // Letzte Berührung, für die Lesedauer der Statistik.
    val lastTouchMs = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    // Bottom-Bar-Sichtbarkeit – Äquivalent zum `onScrollGeometryChange`-Paar unter iOS in
    // ArticleReaderView.swift: beim Scrollen nach unten wird die Leiste ausgeblendet, außer man
    // ist nah am Artikelende (dort soll sie sichtbar bleiben, damit man archivieren/weiterspringen
    // kann). Scrollen nach oben (oder Stillstand) zeigt sie immer.
    var lastScrollOffsetPx by remember(viewModel.articleId) { mutableFloatStateOf(0f) }
    // Papierstruktur hinter der durchsichtigen WebView (nur Hell/Sepia, Schalter im
    // Erscheinungsbild-Sheet); `paperScrollPx` verschiebt die Fasern mit dem Text.
    val showsPaper = ReaderHtmlBuilder.showsPaperTexture(appearance, isSystemInDarkTheme())
    val paperTile = rememberPaperTile()
    var paperScrollPx by remember(viewModel.articleId) { mutableFloatStateOf(0f) }
    var scrollingDown by remember(viewModel.articleId) { mutableStateOf(false) }

    // Plakat-Header (siehe ReaderHtmlBuilder.buildHeaderHtml): Die Akzentfläche reicht unter iOS bis
    // unter die Statusleiste. Merlin hält den Inhalt aus der Statusleiste heraus (SystemBarsFrame), die Fläche
    // darunter nimmt deshalb die Akzentfarbe an, solange die Fläche direkt darunter liegt, sonst die Reader-Hintergrundfarbe.
    // `posterBottomPx` meldet die WebView (CSS-px ≈ dp, hier schon in echte Px umgerechnet);
    // derivedStateOf komponiert nur neu, wenn der Zustand umkippt, nicht bei jedem Scroll-Frame.
    var posterBottomPx by remember(viewModel.articleId) { mutableFloatStateOf(0f) }
    val statusBarOnAccent by remember(viewModel.articleId) {
        derivedStateOf { posterBottomPx > 0f && paperScrollPx < posterBottomPx }
    }
    val accentColor = remember(accentColorHex) {
        runCatching { Color(accentColorHex.toColorInt()) }.getOrDefault(Color.Red)
    }
    val onAccentColor = remember(accentColorHex) { Color(PosterColors.onAccentHex(accentColorHex).toColorInt()) }
    val statusBarColor = if (statusBarOnAccent) accentColor else chromeColors.background
    val statusBarIsDark = statusBarColor.luminance() < 0.5f
    SideEffect {
        if (!view.isInEditMode) {
            val window = (view.context as Activity).window
            systemBars?.statusBar = statusBarColor
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !statusBarIsDark
        }
    }
    var showBottomBar by remember(viewModel.articleId) { mutableStateOf(true) }
    // Höhe der gerade sichtbaren Bottom- bzw. Lesemodus-Leiste (0, solange sie ausgeblendet ist):
    // die Farbleiste sitzt darüber statt darunter.
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    // Zuletzt gemessene Höhe der eingeblendeten Leiste (ausgeblendet misst `AnimatedVisibility` 0).
    // Der Artikeltext reserviert sie unten als Abstand, siehe `--merlin-bottom-bar` in ReaderHtmlBuilder.
    var readerBarReservedPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val deltaThresholdPx = with(density) { 4.dp.toPx() }
    val downThresholdPx = with(density) { 40.dp.toPx() }
    val nearBottomThresholdPx = with(density) { 160.dp.toPx() }

    // Freihand-Lesemodus (Äquivalent zu `autoScroll` in ArticleReaderView.swift), Start im „…“-Menü.
    val autoScroll = remember(viewModel.articleId) { AutoScrollController() }
    LaunchedEffect(autoScroll) { autoScroll.slider = viewModel.handsFreeSpeed() }
    LaunchedEffect(webViewRef, autoScroll) {
        webViewRef?.let { autoScroll.target = WebViewAutoScrollTarget(it) }
    }
    val handsFreeRunning = autoScroll.isRunning
    LaunchedEffect(handsFreeRunning, autoScroll) {
        if (handsFreeRunning) autoScroll.run(density.density)
    }
    // Bildschirm bleibt an, solange der Motor läuft (iOS: `isIdleTimerDisabled`).
    DisposableEffect(handsFreeRunning) {
        view.keepScreenOn = handsFreeRunning
        onDispose { view.keepScreenOn = false }
    }
    // Kommentar-Kanal (nur merlin-nextcloud) nur offen halten, solange der Reader sichtbar ist.
    val commentsLifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(commentsLifecycle, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.startComments()
                Lifecycle.Event.ON_STOP -> viewModel.stopComments()
                else -> Unit
            }
        }
        commentsLifecycle.addObserver(observer)
        onDispose {
            commentsLifecycle.removeObserver(observer)
            viewModel.stopComments()
        }
    }
    // Höhe der Bottom-Bar an den Artikeltext weitergeben (CSS-px entsprechen dp). Nach einem Neuladen
    // greift bis zur nächsten Messung der CSS-Standardwert, der der festen Leistenhöhe entspricht.
    LaunchedEffect(webViewRef, readerBarReservedPx) {
        val webView = webViewRef ?: return@LaunchedEffect
        if (readerBarReservedPx <= 0) return@LaunchedEffect
        val cssPx = readerBarReservedPx / density.density
        webView.evaluateJavascript(
            "document.documentElement.style.setProperty('--merlin-bottom-bar', '${cssPx}px')",
            null,
        )
    }
    // Nur eine Tonquelle: läuft das Vorlesen an, pausieren Videos und Audios im Artikeltext.
    // Umgekehrt nimmt deren Wiedergabe dem Vorlesen den Audiofokus.
    val isReadingAloud = ttsState.isActive && !ttsState.isPaused
    if (article != null) {
        ReadingSessionEffect(
            articleId = viewModel.articleId,
            statsService = viewModel.statsService,
            progress = { scrollProgress },
            playing = isReadingAloud || autoScroll.isRunning,
            lastTouchMs = { lastTouchMs.longValue },
        )
    }
    LaunchedEffect(webViewRef, isReadingAloud) {
        if (isReadingAloud) {
            webViewRef?.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(m){m.pause()})", null)
        }
    }
    LaunchedEffect(webViewRef) {
        webViewRef?.let { webView -> documentActions = WebViewDocumentActions(webView) { findResult = it } }
    }
    // Suche: erst nach einer kurzen Tipp-Pause suchen (wie `scheduleFind` auf iOS).
    LaunchedEffect(findQuery, showFind, documentActions) {
        if (!showFind) return@LaunchedEffect
        delay(300)
        if (findQuery.isBlank()) {
            documentActions?.clearFind()
            findResult = null
        } else {
            documentActions?.find(findQuery)
        }
    }

    // Meldet jede Artikeländerung (Favorit/Archiv/Tags) an die geteilte `ArticlesViewModel`-
    // Instanz der Liste zurück, damit z.B. ein archivierter Artikel beim Zurücknavigieren
    // sofort aus "Ungelesen" verschwindet, statt erst beim nächsten `load()` (siehe Parameter-
    // Kommentar oben). `onArticleChanged` ist ein No-Op, falls der Artikel in der Liste aktuell
    // nicht geladen ist – sicher also auch für Deep-Links/Reminder-Öffnungen.
    LaunchedEffect(article) {
        // Der unbestätigte Cache-Stand kann älter sein als die Liste dahinter.
        article?.takeIf { it !== viewModel.unconfirmedCache }?.let(onArticleChanged)
    }

    LaunchedEffect(deleted) {
        if (deleted) {
            onArticleDeleted(viewModel.articleId)
            onBack()
        }
    }

    // Äußerste Hülle: Äquivalent zum iOS-`GeometryReader` mit `.ignoresSafeArea()` für den
    // Fortschrittsbalken in ArticleReaderView.swift – der Balken liegt dort über dem *gesamten*
    // Bildschirm (inkl. der Fläche unter der Statusleiste), nicht nur über dem Artikelinhalt.
    // Damit der Balken die komplette Bildschirmhöhe einnimmt statt nur den (um die System-Insets
    // verkleinerten) Scaffold-Content-Bereich, sitzt er als Geschwister-Overlay außerhalb des
    // Scaffold in dieser Box, nicht innerhalb des Scaffold-Contents.
    Box(modifier = Modifier.fillMaxSize()) {
    // Die beiden Menüs am Dock bzw. Fächer-Knopf; jeder Eintrag schließt erst Menü und Fächer.
    fun closeMenus() {
        openMenu = null
        fanExpanded = false
    }
    fun openExternal(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    }
    fun archiveAndBack() {
        if (article?.isArchived == false) viewModel.toggleArchive()
        onBack()
    }
    val shareMenu: @Composable () -> Unit = {
        ReaderShareMenuItems(
            onShare = { closeMenus(); article?.let(shareArticle) },
            onOpenInBrowser = { closeMenus(); article?.url?.let(::openExternal) },
            onOpenViaArchive = if (article?.isPdf != true) {
                { closeMenus(); article?.url?.let { openExternal("https://archive.ph/newest/$it") } }
            } else {
                null
            },
            onCopyLink = {
                closeMenus()
                article?.url?.let { url ->
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Link", url))) }
                }
            },
            onShareReadingView = { closeMenus(); showShareLinkSheet = true },
            onReport = { closeMenus(); showReportSheet = true },
        )
    }
    val actionMenu: @Composable () -> Unit = {
        // Suche im Artikel: Text-Artikel mit Inhalt oder PDF (wie `canFind` auf iOS).
        val canFind = article?.let { if (it.isPdf) it.pdfSourceUrl != null else !it.content.isNullOrEmpty() } == true
        ReaderActionMenuItems(
            isFavorite = article?.isFavorite == true,
            onToggleFavorite = { closeMenus(); viewModel.toggleFavorite() },
            onFind = if (canFind) {
                {
                    closeMenus()
                    selectionRect = null
                    tappedHighlightId = null
                    showFind = true
                }
            } else {
                null
            },
            // Kommentare nur mit merlin-nextcloud: alle Threads des Artikels, Zähler wie iOS.
            onComments = if (commentState.isAvailable) {
                { closeMenus(); commentFocus = CommentFocus() }
            } else {
                null
            },
            commentCount = commentState.totalCount,
            onReadAloud = article?.takeIf { !it.isPdf }?.let { current ->
                { closeMenus(); ttsViewModel.toggleReadAloud(current) }
            },
            isReadingAloud = ttsState.isActive,
            onHandsFree = {
                closeMenus()
                selectionRect = null
                infoPopover = null
                showBottomBar = true
                autoScroll.start()
            },
            onTags = { closeMenus(); viewModel.loadTags(); showTagsSheet = true },
            hasReminder = currentReminder != null,
            onReminder = { closeMenus(); showReminderSheet = true },
            onAppearance = if (article?.isPdf != true) {
                { closeMenus(); showAppearanceSheet = true }
            } else {
                null
            },
            // Metadaten von PDF-Datei-Einträgen: die WebView zeigt den Abschnitt bei allen
            // anderen Einträgen unter dem Inhalt, der native PDF-Reader nicht (wie iOS).
            metadataTitle = pdfFileMetadata?.title,
            onMetadata = { closeMenus(); showFileMetadata = true },
            onUnarchive = if (article?.isArchived == true) {
                { closeMenus(); viewModel.toggleArchive() }
            } else {
                null
            },
            onRename = if (article?.fileId != null) {
                { closeMenus(); showRenameDialog = true }
            } else {
                null
            },
            onDelete = { closeMenus(); viewModel.delete() },
        )
    }
    BackHandler(enabled = fanExpanded) { fanExpanded = false }

        Scaffold(
            containerColor = chromeColors.background,
            // Keine zusätzlichen Insets: SystemBarsFrame (MainActivity) hält den Inhalt bereits aus
            // Status- und Navigationsleiste heraus. Bei offener Zitat-Tafel läuft er bewusst randlos.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            // Bewusst keine TopAppBar: Zurück und die Aktionen liegen im schwebenden
            // [ReaderDock]. Der Titel existiert nur im scrollenden Header
            // (siehe ReaderHtmlBuilder.buildHeaderHtml).
            snackbarHost = { SnackbarHost(snackbarHostState) { data -> Snackbar(snackbarData = data) } },
        ) { padding ->
            Box(modifier = Modifier.padding(padding).fillMaxSize().background(chromeColors.background)) {
                val currentArticle = article
                when {
                    isLoading && currentArticle == null -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    currentArticle == null -> {
                        Text(
                            error ?: stringResource(R.string.android_articleReader_loadFailed),
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    initialScrollProgress == null -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    else -> {
                        currentArticle.requiresLoginDomain?.takeIf { !paywallBannerDismissed }?.let { domain ->
                            PaywallWarningBanner(
                                domain = domain,
                                onConnect = { onNavigateToSiteCredentials(domain) },
                                onRetry = { viewModel.retryPaywall() },
                                onDismiss = { paywallBannerDismissed = true },
                                modifier = Modifier.align(Alignment.TopCenter),
                                geniosLinks = geniosLinks,
                            )
                        }
                        // Kein eigener, fixierter Header mehr über der WebView (Äquivalent zum iOS-
                        // `articleHeader`, ArticleReaderView.swift): die Meta-Zeile (Site/Autor/
                        // Lesezeit) + Tags werden jetzt von `ReaderHtmlBuilder` direkt in den
                        // WebView-HTML-Inhalt gerendert (siehe `buildHeaderHtml` dort) und scrollen
                        // dadurch ganz normal mit dem Artikeltext mit, statt fixiert zu bleiben.
                        Box(modifier = Modifier.fillMaxSize()) {
                                // Bottom-Bar-Autohide/Scroll-Metriken: gemeinsam für WebView- und PDF-Reader.
                                val onReaderScrollMetrics: (Float, Float) -> Unit = { newOffset, scrollableRange ->
                                    val delta = newOffset - lastScrollOffsetPx
                                    val isNearBottom = if (scrollableRange > 0f) {
                                        (scrollableRange - newOffset) < nearBottomThresholdPx
                                    } else {
                                        true
                                    }
                                    // Debounce wie im iOS-Original: nur "echte" Scroll-Schübe (>4dp)
                                    // werten Richtung/Sichtbarkeit neu, kleines Zittern wird ignoriert.
                                    // Im Freihand-Lesemodus bleibt die Lesemodus-Leiste stehen.
                                    if (abs(delta) > deltaThresholdPx && !autoScroll.isActive) {
                                        scrollingDown = delta > 0f && newOffset > downThresholdPx
                                        showBottomBar = !scrollingDown || isNearBottom
                                    }
                                    lastScrollOffsetPx = newOffset
                                }
                                // Video-Karte + Reader werden vertikal gestapelt (eigene innere `Column`), die
                                // restlichen Geschwister unten (Highlight-Toolbar, Info-Popover, Bottom-Bar)
                                // bleiben direkte Kinder der äußeren `Box`, da sie `Modifier.align(...)`
                                // benötigen (nur in `BoxScope` verfügbar).
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        // Freihand-Lesemodus: Finger auf dem Inhalt → Motor hält kurz an
                                        // (siehe AutoScrollController). Nur beobachten, nichts verbrauchen;
                                        // `Initial` sieht die Events vor der WebView/LazyColumn.
                                        .pointerInput(autoScroll) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    val pressed = event.changes.any { it.pressed }
                                                    lastTouchMs.longValue = SystemClock.elapsedRealtime()
                                                    // Neuer Tipp schließt die Leiste einer angetippten Markierung;
                                                    // trifft er wieder eine, öffnet ihr Klick sie gleich neu.
                                                    if (pressed && !autoScroll.userTouching && tappedHighlightId != null) {
                                                        tappedHighlightId = null
                                                        selectionRect = null
                                                    }
                                                    autoScroll.userTouching = pressed
                                                }
                                            }
                                        },
                                ) {
                                    if (NativeVideoHost.matches(currentArticle.url)) {
                                        NativeVideoPlayerCard(
                                            articleId = currentArticle.id,
                                            posterUrl = currentArticle.imageUrl,
                                        )
                                    }
                                    val pdfSource = currentArticle.pdfSourceUrl
                                    if (currentArticle.isPdf && pdfSource != null) {
                                        // PDF-Artikel: der Server speichert nur die URL, die PDF wird hier von der Quelle
                                        // geladen und seitenweise gerendert (kein WebView, keine Highlights/Textauswahl).
                                        // Bei Datei-Einträgen ist die Quelle der signierte Link aus dem Inhalt.
                                        PdfReaderView(
                                            sourceUrl = pdfSource,
                                            loadPdf = { url -> viewModel.loadPdf(url) },
                                            discardPdf = { url -> viewModel.discardPdf(url) },
                                            initialScrollProgress = initialScrollProgress ?: 0f,
                                            foregroundColor = chromeColors.foreground,
                                            backgroundColor = chromeColors.background,
                                            onOpenInBrowser = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, currentArticle.url.toUri()),
                                                    )
                                                }
                                            },
                                            onScrollPositionChanged = { progress -> viewModel.saveScrollProgress(progress) },
                                            onScrollProgress = { scrollProgress = it },
                                            onScrollMetrics = onReaderScrollMetrics,
                                            onAutoScrollTarget = { autoScroll.target = it },
                                            highlights = highlights,
                                            commentCounts = commentState.countsByHighlight,
                                            onCreateHighlight = { payload -> viewModel.createHighlight(payload) },
                                            onHighlightTap = { id, rect ->
                                                tappedHighlightId = id
                                                selectionRect = rect ?: ReaderJsBridge.SelectionRect(0f, 0f, 0f, 0f)
                                            },
                                            onOpenComments = { id, text ->
                                                if (commentState.isAvailable) commentFocus = CommentFocus(highlightId = id, quote = text)
                                            },
                                            onCommentAnchor = { anchor ->
                                                commentFocus = CommentFocus(quote = anchor.highlightedText, anchor = anchor)
                                            },
                                            onSelectionChanged = { rect ->
                                                if (rect != null) {
                                                    tappedHighlightId = null
                                                    selectionRect = rect
                                                } else if (tappedHighlightId == null) {
                                                    selectionRect = null
                                                }
                                            },
                                            onOpenLink = { url ->
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                                            },
                                            onFindResult = { findResult = it },
                                            onDocumentActions = { documentActions = it },
                                            modifier = Modifier.fillMaxWidth().weight(1f),
                                        )
                                    } else {
                                        ReaderWebView(
                                            article = currentArticle,
                                            // Mit Paywall-Banner steht der Button dort.
                                            geniosLinks = if (currentArticle.requiresLoginDomain == null || paywallBannerDismissed) {
                                                geniosLinks
                                            } else {
                                                emptyList()
                                            },
                                            highlights = highlights,
                                            appearance = appearance,
                                            initialScrollProgress = initialScrollProgress ?: 0f,
                                            onCreateHighlight = { payload: HighlightCreate -> viewModel.createHighlight(payload) },
                                            onHighlightTap = { id, rect ->
                                                tappedHighlightId = id
                                                selectionRect = rect ?: ReaderJsBridge.SelectionRect(0f, 0f, 0f, 0f)
                                            },
                                            onImageTap = { index, imageUrls, captions -> lightboxState = LightboxState(initialIndex = index, imageURLs = imageUrls, captions = captions) },
                                            onSelectionChanged = { rect ->
                                                if (rect != null) {
                                                    tappedHighlightId = null
                                                    selectionRect = rect
                                                } else if (tappedHighlightId == null) {
                                                    selectionRect = null
                                                }
                                            },
                                            commentCounts = commentState.countsByHighlight,
                                            onOpenComments = { id, text ->
                                                if (commentState.isAvailable) commentFocus = CommentFocus(highlightId = id, quote = text)
                                            },
                                            onCommentAnchor = { anchor ->
                                                commentFocus = CommentFocus(quote = anchor.highlightedText, anchor = anchor)
                                            },
                                            onInfoPopover = { popover -> infoPopover = popover },
                                            onScrollPositionChanged = { progress -> viewModel.saveScrollProgress(progress) },
                                            onWebViewReady = { webViewRef = it },
                                            onScrollProgress = { scrollProgress = it },
                                            onScrollMetrics = { offset, range ->
                                                paperScrollPx = offset
                                                onReaderScrollMetrics(offset, range)
                                            },
                                            transparentBackground = showsPaper,
                                            supportBox = supportBox,
                                            remoteScrollProgress = remoteScrollProgress,
                                            isAwaitingServer = isAwaitingServer,
                                            savedMediaPosition = viewModel::mediaPosition,
                                            onMediaProgress = viewModel::saveMediaPosition,
                                            onFlushMediaPosition = viewModel::flushMediaPosition,
                                            mediaPosition = viewModel::inlineMediaPosition,
                                            onMediaPosition = viewModel::saveInlineMediaPosition,
                                            onPosterBottom = { cssPx ->
                                                // Bei ARD/ZDF/3sat/Arte steht der native Player über der
                                                // WebView, die Akzentfläche liegt dann nicht unter der Statusleiste.
                                                posterBottomPx = if (NativeVideoHost.matches(currentArticle.url)) {
                                                    0f
                                                } else {
                                                    with(density) { cssPx.dp.toPx() }
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .paperBackground(
                                                    color = chromeColors.background,
                                                    tile = paperTile.takeIf { showsPaper },
                                                    scrollOffsetPx = { paperScrollPx },
                                                ),
                                        )
                                    }
                                }

                                val toolbarBottomPadding by animateDpAsState(
                                    targetValue = 16.dp + with(density) { bottomBarHeightPx.toDp() },
                                    animationSpec = tween(200),
                                    label = "toolbarBottomPadding",
                                )
                                selectionRect?.let { rect ->
                                    val tapped = tappedHighlightId?.let { id -> highlights.firstOrNull { it.id == id } }
                                    fun closeToolbar() {
                                        selectionRect = null
                                        tappedHighlightId = null
                                    }
                                    // Zitat-Tafel für die Auswahl bzw. die angetippte Markierung (wie auf
                                    // iOS nur bei Text-Artikeln). Die Lage im Artikel (CSS-px ≈ dp, relativ
                                    // zur WebView) dient als Startpunkt der Animation.
                                    fun openQuote(text: String) {
                                        val webView = webViewRef ?: return
                                        val loc = IntArray(2).also { webView.getLocationInWindow(it) }
                                        val d = density.density
                                        val source = androidx.compose.ui.geometry.Rect(
                                            loc[0] + rect.x * d, loc[1] + rect.y * d,
                                            loc[0] + (rect.x + rect.width) * d, loc[1] + (rect.y + rect.height) * d,
                                        ).takeIf { rect.width > 0f && rect.height > 0f }
                                        closeToolbar()
                                        viewModel.quoteSession = QuoteSession(
                                            text = text,
                                            sourceInWindow = source,
                                            style = QuoteStyle(
                                                tint = chromeColors.background.toArgb(),
                                                isDark = chromeColors.background.luminance() < 0.5f,
                                                textColor = chromeColors.foreground.toArgb(),
                                                author = currentArticle.author?.trim()?.takeIf { it.isNotEmpty() },
                                                source = QuoteStyle.source(currentArticle.url),
                                                fontSize = appearance.fontSize.toFloat(),
                                                readerTypeface = readerTypeface(appearance),
                                            ),
                                        )
                                        scope.launch { viewModel.quoteHint = viewModel.consumeQuoteHint() }
                                    }
                                    val onQuote: (() -> Unit)? = if (quoteMode && !currentArticle.isPdf && webViewRef != null) {
                                        {
                                            if (tapped != null) {
                                                openQuote(tapped.highlightedText)
                                            } else {
                                                documentActions?.quoteSelection { text -> text?.let(::openQuote) }
                                            }
                                        }
                                    } else {
                                        null
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = toolbarBottomPadding),
                                    ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (onQuote != null) {
                                            QuoteOpenButton(
                                                background = MaterialTheme.colorScheme.surfaceVariant,
                                                foreground = MaterialTheme.colorScheme.onSurfaceVariant,
                                                border = MaterialTheme.colorScheme.outlineVariant,
                                                onClick = onQuote,
                                            )
                                        }
                                        if (!currentArticle.isPdf) {
                                            ReadFromHereButton(
                                                background = MaterialTheme.colorScheme.surfaceVariant,
                                                foreground = MaterialTheme.colorScheme.onSurfaceVariant,
                                                border = MaterialTheme.colorScheme.outlineVariant,
                                                onClick = {
                                                    documentActions?.readFromSpot(tapped?.id) { spot ->
                                                        if (spot != null) {
                                                            closeToolbar()
                                                            ttsViewModel.readFrom(currentArticle, spot)
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                    HighlightColorToolbar(
                                        // Gast-Markierungen und Kommentarstellen haben keine eigene Farbe zum Ändern.
                                        showColors = tapped == null || (!tapped.isGuest && !tapped.isComment),
                                        selectedColor = tapped?.color,
                                        onColorSelected = { color ->
                                            if (tapped != null) viewModel.recolorHighlight(tapped, color) else documentActions?.mark(color)
                                            closeToolbar()
                                        },
                                        onComment = if (commentState.isAvailable) {
                                            {
                                                if (tapped != null) {
                                                    commentFocus = CommentFocus(highlightId = tapped.id, quote = tapped.highlightedText)
                                                } else {
                                                    documentActions?.comment()
                                                }
                                                closeToolbar()
                                            }
                                        } else {
                                            null
                                        },
                                        onDelete = tapped?.let { highlight ->
                                            {
                                                if ((commentState.countsByHighlight[highlight.id] ?: 0) > 0) {
                                                    highlightToDelete = highlight
                                                } else {
                                                    viewModel.deleteHighlight(highlight)
                                                }
                                                closeToolbar()
                                            }
                                        },
                                    )
                                    }
                                }

                                if (showFind) {
                                    FindBar(
                                        query = findQuery,
                                        onQueryChange = { findQuery = it },
                                        result = findResult,
                                        onStep = { forward -> documentActions?.findStep(forward) },
                                        onClose = {
                                            showFind = false
                                            findQuery = ""
                                            findResult = null
                                            documentActions?.clearFind()
                                        },
                                        modifier = Modifier.align(Alignment.TopCenter),
                                    )
                                }

                                // Äquivalent zum iOS-`.popover`-Flyout für die Info-Card (Von/Erschienen),
                                // siehe `ReaderHtmlBuilder` (CSS-Truncation + Klick-Handler in READER_JS).
                                // Anders als bei `HighlightColorToolbar` oben WIRD hier die Position der
                                // angetippten Zelle (CSS-px-Rect aus `getBoundingClientRect()`) verwendet,
                                // damit das Popover sichtbar an der "Erschienen"/"Von"-Zelle andockt, statt
                                // wirkungslos zentriert zu erscheinen – siehe `InfoPopoverOverlay`.
                                infoPopover?.let { popover ->
                                    InfoPopoverOverlay(
                                        popover = popover,
                                        onDismiss = { infoPopover = null },
                                    )
                                }

                                // Äquivalent zur iOS-`bottomBar` (ArticleReaderView.swift): als Overlay
                                // positioniert (nicht den Scroll-Inhalt verdrängend), per
                                // `.move(edge: .bottom).combined(with: .opacity)` ein-/ausgeblendet.
                                // Darunter liegt, solange vorgelesen wird, der Vorlese-Player (wie iOS).
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .onSizeChanged {
                                            bottomBarHeightPx = it.height
                                            if (it.height > 0) readerBarReservedPx = it.height
                                        },
                                ) {
                                    AnimatedVisibility(
                                        // Im Freihand-Lesemodus steht statt der Bottom-Bar die Lesemodus-Leiste.
                                        // Im Querformat übernimmt der Fächer-Knopf.
                                        visible = autoScroll.isActive || (showBottomBar && !isCompactLandscape),
                                        enter = slideInVertically(animationSpec = tween(200)) { it } + fadeIn(tween(200)),
                                        exit = slideOutVertically(animationSpec = tween(200)) { it } + fadeOut(tween(200)),
                                    ) {
                                        if (autoScroll.isActive) {
                                            HandsFreeBar(
                                                controller = autoScroll,
                                                onSpeedChangeFinished = { viewModel.saveHandsFreeSpeed(autoScroll.slider) },
                                                onStop = {
                                                    autoScroll.stop()
                                                    showBottomBar = true
                                                },
                                                accentColor = accentColor,
                                                onAccentColor = onAccentColor,
                                            )
                                        } else {
                                            ReaderDock(
                                                onBack = onBack,
                                                onArchiveAndBack = ::archiveAndBack,
                                                openMenu = openMenu,
                                                onMenuChange = { openMenu = it },
                                                accentColor = accentColor,
                                                onAccentColor = onAccentColor,
                                                shareMenu = shareMenu,
                                                actionMenu = actionMenu,
                                            )
                                        }
                                    }
                                    // Der Vorlese-Player bleibt stehen, auch wenn das Dock wegscrollt.
                                    if (ttsState.isActive) {
                                        // Audio archivierter Artikel wird nicht aufbewahrt.
                                        val spokenId = ttsState.articleId
                                        val download = when {
                                            spokenId == null || (spokenId == currentArticle.id && currentArticle.isArchived) -> null
                                            spokenId in offlineAudio.downloading -> AudioDownload.LOADING
                                            spokenId in offlineAudio.stored -> AudioDownload.STORED
                                            else -> AudioDownload.NONE
                                        }
                                        TtsPanel(
                                            download = download,
                                            downloadProgress = spokenId?.let { offlineAudio.progress[it] },
                                            onDownloadClick = {
                                                when {
                                                    spokenId == null -> Unit
                                                    download == AudioDownload.STORED -> ttsViewModel.removeDownload(spokenId)
                                                    offlineAudioDays == null -> askAudioRetention = true
                                                    else -> ttsViewModel.download(spokenId, ttsState.lang)
                                                }
                                            },
                                            state = ttsState,
                                            accentColor = accentColor,
                                            onAccentColor = onAccentColor,
                                            onTogglePlayPause = ttsViewModel::togglePlayPause,
                                            onStop = ttsViewModel::stop,
                                            // Im Querformat Platz für den Fächer-Knopf lassen.
                                            modifier = Modifier.padding(
                                                start = 20.dp,
                                                end = if (isCompactLandscape) 90.dp else 20.dp,
                                                bottom = 12.dp,
                                            ),
                                        )
                                    }
                                }
                                if (isCompactLandscape && !autoScroll.isActive) {
                                    ReaderFanButton(
                                        expanded = fanExpanded,
                                        onExpandedChange = { fanExpanded = it },
                                        openMenu = openMenu,
                                        onMenuChange = { openMenu = it },
                                        onBack = onBack,
                                        onArchiveAndBack = ::archiveAndBack,
                                        onTags = { viewModel.loadTags(); showTagsSheet = true },
                                        onAppearance = if (!currentArticle.isPdf) {
                                            { showAppearanceSheet = true }
                                        } else {
                                            null
                                        },
                                        accentColor = accentColor,
                                        onAccentColor = onAccentColor,
                                        shareMenu = shareMenu,
                                        actionMenu = actionMenu,
                                    )
                                }
                            }
                        }
                    }
                }
            }

    // Freihand-Lesemodus: alles, was den Motor anhalten soll, bis man selbst ▶ tippt – Auswahl bzw.
    // Farbleiste, Popover, Menü, Sheets, Dialoge, Lightbox und App im Hintergrund (Äquivalent zu
    // `handsFreeShouldPause` in ArticleReaderView.swift).
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val handsFreeShouldPause = selectionRect != null || infoPopover != null ||
        openMenu != null || fanExpanded || showAppearanceSheet || showReminderSheet ||
        showReportSheet || showTagsSheet || showRenameDialog || showShareLinkSheet ||
        lightboxState != null || highlightToDelete != null || commentFocus != null || quoteSession != null ||
        !lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(handsFreeShouldPause) {
        if (handsFreeShouldPause) autoScroll.pause()
    }

    // System-Navigationsleiste an die eigene Bottom bar koppeln: Sie verschwindet beim
    // Runterscrollen zusammen mit der Leiste und kommt beim Hochscrollen mit ihr zurück. Ein Wisch
    // vom unteren Rand zeigt sie solange kurz an. Beim Verlassen des Readers ist sie wieder da.
    val readerBarVisible = showBottomBar || autoScroll.isActive
    LaunchedEffect(readerBarVisible) {
        if (view.isInEditMode) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController((view.context as Activity).window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (readerBarVisible) {
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!view.isInEditMode) {
                WindowCompat.getInsetsController((view.context as Activity).window, view)
                    .show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    // Zitat-Tafel: Status- und Navigationsleiste weg, solange sie offen ist (wie auf iOS).
    val quoteActive = quoteSession != null
    LaunchedEffect(quoteActive) {
        if (view.isInEditMode) return@LaunchedEffect
        val window = (view.context as Activity).window
        // SystemBarsFrame hält sonst oben Platz für Statusleiste/Kamera-Aussparung frei (weißer
        // Streifen). Solange die Tafel offen ist, läuft der Inhalt daher randlos und reicht bis in
        // die Kamera-Aussparung; danach wieder wie vorher.
        systemBars?.fullBleed = quoteActive
        window.setCutoutShortEdges(quoteActive)
        val controller = WindowCompat.getInsetsController(window, view)
        if (quoteActive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
            if (readerBarVisible) controller.show(WindowInsetsCompat.Type.navigationBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!view.isInEditMode) {
                val window = (view.context as Activity).window
                systemBars?.fullBleed = false
                window.setCutoutShortEdges(false)
                WindowCompat.getInsetsController(window, view)
                    .show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    // Fortschrittsbalken als Geschwister-Overlay der Scaffold-Hülle (siehe Kommentar an der
    // äußeren Box oben) – `Modifier.fillMaxSize()` bezieht sich hier auf die volle Bildschirmgröße
    // dieses Composables, nicht auf den um die System-Insets verkleinerten Scaffold-Content-Bereich.
    if (progressEdge != ProgressEdge.OFF) {
        ProgressBarOverlay(
            edge = progressEdge,
            progress = { scrollProgress },
            colorHex = accentColorHex,
            modifier = Modifier.fillMaxSize(),
        )
    }

    // Einmalig beim ersten Text-Artikel (nicht PDF, Video, Audio, Datei), sobald der Text steht.
    val hintsArticle = article
    if (readerHintsPending && initialScrollProgress != null && hintsArticle != null &&
        ContentGroup.of(hintsArticle) == ContentGroup.PAGES && !hintsArticle.isPdf &&
        !NativeVideoHost.matches(hintsArticle.url) && !hintsArticle.isProcessing &&
        !hintsArticle.content.isNullOrEmpty()
    ) {
        ReaderHintsSheet(
            showQuote = quoteMode,
            hasComments = viewModel.supportsNextcloudOnlyFeatures,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            onDismiss = viewModel::dismissReaderHints,
        )
    }

    if (showFileMetadata) {
        pdfFileMetadata?.let { FileMetadataSheet(metadata = it, onDismiss = { showFileMetadata = false }) }
    }

    if (showAppearanceSheet) {
        AppearanceSheet(onDismiss = { showAppearanceSheet = false })
    }

    if (showReminderSheet) {
        ReminderSheet(onDismiss = { showReminderSheet = false }, viewModel = viewModel)
    }

    if (showReportSheet) {
        article?.url?.let { url ->
            ReportArticleSheet(articleUrl = url, onDismiss = { showReportSheet = false }, viewModel = viewModel)
        }
    }

    if (showTagsSheet) {
        article?.let { currentArticle ->
            EditTagsDialog(
                article = currentArticle,
                allTags = allTags,
                onDismiss = { showTagsSheet = false },
                onSave = { selectedIds, pendingNames, parentId -> viewModel.saveTags(selectedIds, pendingNames, parentId) },
                canNestTags = viewModel.supportsNextcloudOnlyFeatures,
            )
        }
    }

    if (showRenameDialog) {
        article?.let { currentArticle ->
            RenameFileDialog(
                article = currentArticle,
                onRename = { name -> viewModel.renameFile(name) },
                onDismiss = { showRenameDialog = false },
            )
        }
    }

    if (showShareLinkSheet) {
        ShareLinkSheet(
            onDismiss = {
                showShareLinkSheet = false
                // Der Kanal wurde evtl. geschlossen, weil es keinen Link gab.
                viewModel.comments.reconnect()
            },
            viewModel = viewModel,
            commentsAvailable = commentState.isAvailable,
        )
    }

    commentFocus?.let { focus ->
        CommentsSheet(
            store = viewModel.comments,
            state = commentState,
            initialFocus = focus,
            onShowInText = { id ->
                commentFocus = null
                documentActions?.reveal(id)
            },
            onDismiss = { commentFocus = null },
        )
    }

    lightboxState?.let { lbState ->
        ImageLightboxScreen(state = lbState, onDismiss = { lightboxState = null }, viewModel = viewModel)
    }

    highlightToDelete?.let { highlight ->
        AlertDialog(
            onDismissRequest = { highlightToDelete = null },
            title = { Text(stringResource(R.string.articleReader_comments_deleteHighlightTitle)) },
            text = { Text(stringResource(R.string.articleReader_comments_deleteHighlightMessage)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteHighlight(highlight)
                    highlightToDelete = null
                }) { Text(stringResource(R.string.articleReader_comments_removeHighlight), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { highlightToDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    if (askAudioRetention) {
        AudioRetentionDialog(
            onChoose = { days ->
                askAudioRetention = false
                ttsState.articleId?.let { ttsViewModel.chooseRetentionAndDownload(days, it, ttsState.lang) }
            },
            onDismiss = { askAudioRetention = false },
        )
    }
    offlineAudio.errorRes?.let { error ->
        AlertDialog(
            onDismissRequest = ttsViewModel::dismissDownloadError,
            title = { Text(stringResource(R.string.common_error)) },
            text = { Text(stringResource(error, *listOfNotNull(offlineAudio.errorArg).toTypedArray())) },
            confirmButton = {
                TextButton(onClick = ttsViewModel::dismissDownloadError) { Text(stringResource(R.string.common_ok)) }
            },
        )
    }

    // Zitat-Tafel über allem (auch Bottom-Bar und Fortschrittsbalken), siehe QuoteCard.kt.
    quoteSession?.let { session ->
        QuoteCardOverlay(
            session = session,
            webView = webViewRef,
            prefs = quotePrefs,
            onPrefsChange = viewModel::saveQuotePrefs,
            showHint = viewModel.quoteHint,
            accent = accentColor,
            onAccent = onAccentColor,
            // Eingeblendet: nach einer Drehung nicht noch einmal aus dem Artikel gleiten und
            // die Hinweise nicht wiederholen.
            onShown = {
                viewModel.quoteSession = session.copy(sourceInWindow = null, hintsShown = true)
                viewModel.quoteHint = false
            },
            onClosed = {
                viewModel.quoteSession = null
                viewModel.quoteHint = false
            },
        )
    }
    } // Box (Modifier.fillMaxSize()) – siehe Kommentar an deren Öffnung weiter oben
}

/** Schrift des Readers als Typeface (für „Original“ auf der Zitat-Tafel). */
private fun readerTypeface(appearance: ArticleReaderViewModel.Appearance): Typeface =
    appearance.customFont?.previewFace?.path
        ?.let { path -> runCatching { Typeface.createFromFile(path) }.getOrNull() }
        ?: when (appearance.font) {
            ReaderFont.SERIF -> Typeface.SERIF
            ReaderFont.MONO -> Typeface.MONOSPACE
            ReaderFont.SYSTEM, ReaderFont.SANS_SERIF -> Typeface.SANS_SERIF
        }

/**
 * Dünner Fortschrittsbalken entlang der per Einstellung gewählten Kante.
 *
 * [progress] ist bewusst ein Lambda und wird erst in der Draw-Phase (`drawBehind`) gelesen: der
 * Fortschritt ändert sich bei jedem Scroll-Event. Würde der Wert in einer Composition gelesen,
 * müsste bei jedem Frame der ganze `ArticleReaderScreen` (Dock, Reader-Wrapper)
 * neu komponiert werden – das war eine Hauptursache für ruckelndes Scrollen. So wird pro Frame
 * nur dieser Balken neu gezeichnet.
 */
@Composable
private fun ProgressBarOverlay(edge: ProgressEdge, progress: () -> Float, colorHex: String, modifier: Modifier = Modifier) {
    val color = remember(colorHex) { runCatching { Color(colorHex.toColorInt()) }.getOrDefault(Color.Red) }
    Spacer(
        modifier = modifier.drawBehind {
            val fraction = progress().coerceIn(0f, 1f)
            if (fraction <= 0f) return@drawBehind
            val thickness = 3.dp.toPx()
            when (edge) {
                // Äquivalent zu `progressBar(in:)` unter iOS (ArticleReaderView.swift): oben verankert,
                // wächst nach unten mit zunehmendem Scroll-Fortschritt (nicht von unten nach oben).
                ProgressEdge.LEFT -> drawRect(color, Offset.Zero, Size(thickness, size.height * fraction))
                ProgressEdge.RIGHT -> drawRect(color, Offset(size.width - thickness, 0f), Size(thickness, size.height * fraction))
                ProgressEdge.TOP -> drawRect(color, Offset.Zero, Size(size.width * fraction, thickness))
                ProgressEdge.BOTTOM -> drawRect(color, Offset(0f, size.height - thickness), Size(size.width * fraction, thickness))
                ProgressEdge.OFF -> {}
            }
        },
    )
}

/**
 * Freihand-Lesemodus: ersetzt das [ReaderDock], solange der Modus an ist, in derselben Form
 * und Akzentfarbe (Äquivalent zur iOS-`handsFreeBar`):
 *
 *   ⏸ | 🚶 ━━━━━●━━━━━ 🏃 | ✕
 *
 * Der Slider wirkt sofort und wird beim Loslassen gespeichert; ✕ beendet den Modus. Nur diese
 * Leiste liest [AutoScrollController.slider]/[AutoScrollController.isPaused], ein Ziehen am Slider
 * komponiert also nicht den ganzen Reader neu.
 */
@Composable
private fun HandsFreeBar(
    controller: AutoScrollController,
    onSpeedChangeFinished: () -> Unit,
    onStop: () -> Unit,
    accentColor: Color,
    onAccentColor: Color,
    modifier: Modifier = Modifier,
) {
    val divider = onAccentColor.copy(alpha = 0.25f)
    val paused = controller.isPaused
    val speedDescription = stringResource(
        when {
            controller.slider < 0.34f -> R.string.articleReader_handsFree_slow
            controller.slider < 0.67f -> R.string.articleReader_handsFree_medium
            else -> R.string.articleReader_handsFree_fast
        },
    )
    val speedLabel = stringResource(R.string.articleReader_handsFree_speed)
    ReaderCapsule(accentColor, modifier) {
        BottomBarButton(
            icon = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
            contentDescription = stringResource(if (paused) R.string.articleReader_handsFree_resume else R.string.articleReader_handsFree_pause),
            onClick = { controller.togglePause() },
            tint = onAccentColor,
            modifier = Modifier.width(60.dp),
        )
        VerticalDivider(thickness = 0.5.dp, color = divider)
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.DirectionsWalk,
                contentDescription = null,
                tint = onAccentColor.copy(alpha = 0.75f),
                modifier = Modifier.size(16.dp),
            )
            Slider(
                value = controller.slider,
                onValueChange = { controller.slider = it },
                onValueChangeFinished = onSpeedChangeFinished,
                colors = SliderDefaults.colors(
                    thumbColor = onAccentColor,
                    activeTrackColor = onAccentColor,
                    inactiveTrackColor = onAccentColor.copy(alpha = 0.3f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = speedLabel
                        stateDescription = speedDescription
                    },
            )
            Icon(
                Icons.AutoMirrored.Filled.DirectionsRun,
                contentDescription = null,
                tint = onAccentColor.copy(alpha = 0.75f),
                modifier = Modifier.size(16.dp),
            )
        }
        VerticalDivider(thickness = 0.5.dp, color = divider)
        BottomBarButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.articleReader_handsFree_stop),
            onClick = onStop,
            tint = onAccentColor,
            modifier = Modifier.width(60.dp),
        )
    }
}

@Composable
private fun BottomBarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}

/**
 * Äquivalent zum iOS-`.popover` über der Info-Card-Zelle (ArticleReaderView.swift): zeigt
 * Label (klein, gedämpft) + vollen Wert (z.B. den nicht-truncaten Autorennamen, oder
 * "Hinzugefügt am" + Datum) in einer kleinen Karte mit Pfeil, der – wie das native iOS-Popover –
 * auf die angetippte Zelle zeigt. Eine transparente Vollbild-Ebene dahinter schließt das Popover
 * bei jedem Tap außerhalb; die Karte selbst schluckt ihren eigenen Tap, damit ein Tap darauf das
 * Popover nicht versehentlich sofort wieder schließt.
 *
 * **Verankerung an der Zelle:** [popover] trägt die CSS-px-Bounding-Box der angetippten Zelle
 * (`getBoundingClientRect()` in READER_JS). Da die WebView per `width=device-width,
 * initial-scale=1.0`-Viewport-Meta 1 CSS-px ≈ 1 dp rendert und deckungsgleich mit diesem Overlay
 * liegt (beide `Modifier.fillMaxSize()` in derselben Eltern-`Box`), wird das Rect direkt über `.dp`
 * eingelesen und für die gesamte Platzierungsmathematik EINMALIG in echte Px umgerechnet – so
 * läuft alles (Zellenrect, Kartengröße, Container) in einer einzigen Einheit.
 *
 * **Messung der echten Kartengröße:** Die Vorversion klemmte die Karte horizontal mit
 * einer *geschätzten* Breite (220dp). Da die Karte real aber viel schmaler ist ("GESPEICHERT" +
 * Kurzdatum), zog diese Überschätzung die Karte – besonders bei der rechts sitzenden
 * "Erschienen"-Zelle – sichtbar nach links weg von der Zelle. Hier wird die Karte daher per
 * [onSizeChanged] gemessen und erst nach der Messung sichtbar (ein Frame `alpha = 0`), womit sie
 * exakt unter/über der Zellenmitte zentriert und korrekt an die Bildschirmränder geklemmt wird.
 */
@Composable
private fun InfoPopoverOverlay(popover: ReaderJsBridge.InfoPopover, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val cardColor = MaterialTheme.colorScheme.surfaceVariant

    // CSS-px (== dp dank Viewport-Meta) → echte Px, einmalig für die gesamte Mathematik.
    val cellLeftPx = with(density) { popover.x.dp.toPx() }
    val cellTopPx = with(density) { popover.y.dp.toPx() }
    val cellCenterXPx = cellLeftPx + with(density) { popover.width.dp.toPx() } / 2f
    val cellBottomPx = cellTopPx + with(density) { popover.height.dp.toPx() }

    val edgeMarginPx = with(density) { 12.dp.toPx() }
    val gapPx = with(density) { 6.dp.toPx() }
    val arrowHalfPx = with(density) { 8.dp.toPx() }
    val arrowHeightPx = with(density) { 8.dp.toPx() }
    val cornerPx = with(density) { 14.dp.toPx() }

    // Echte Kartengröße ist erst nach dem ersten (unsichtbaren) Layout-Pass bekannt; bei neuem
    // [popover] (andere Zelle) zurücksetzen, damit neu gemessen wird.
    var cardSize by remember(popover) { mutableStateOf<IntSize?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // Ein Tap außerhalb der Karte schließt sie – `detectTapGestures` statt `clickable`, damit kein
            // Ripple über dem ganzen Lesebereich aufblitzt.
            .pointerInput(popover) { detectTapGestures { onDismiss() } },
    ) {
        val containerWPx = constraints.maxWidth.toFloat()
        val containerHPx = constraints.maxHeight.toFloat()
        val cardW = cardSize?.width?.toFloat() ?: 0f
        val cardH = cardSize?.height?.toFloat() ?: 0f

        // Horizontal: Karte an der Zellenmitte zentrieren, dann an die Bildschirmränder klemmen.
        val maxLeftPx = (containerWPx - cardW - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val cardLeftPx = (cellCenterXPx - cardW / 2f).coerceIn(edgeMarginPx, maxLeftPx)

        // Vertikal: bevorzugt UNTER der Zelle (mit Platz für den Pfeil); passt das nicht mehr,
        // dann DARÜBER – analog zur automatischen `.popover`-Umklapp-Logik unter iOS.
        val below = cellBottomPx + gapPx + arrowHeightPx + cardH <= containerHPx - edgeMarginPx
        val cardTopPx = if (below) {
            cellBottomPx + gapPx + arrowHeightPx
        } else {
            (cellTopPx - gapPx - arrowHeightPx - cardH).coerceAtLeast(edgeMarginPx)
        }

        // Pfeilspitze zielt auf die Zellenmitte, bleibt aber innerhalb der gerundeten Kartenkante.
        val arrowMinX = cardLeftPx + cornerPx + arrowHalfPx
        val arrowMaxX = cardLeftPx + cardW - cornerPx - arrowHalfPx
        val arrowCenterXPx = if (arrowMinX <= arrowMaxX) {
            cellCenterXPx.coerceIn(arrowMinX, arrowMaxX)
        } else {
            cardLeftPx + cardW / 2f
        }

        // Pfeil erst zeichnen, wenn die Karte gemessen ist (sonst zeigte er ins Leere).
        if (cardSize != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = Path()
                if (below) {
                    // Spitze nach oben, Basis an der Kartenoberkante.
                    path.moveTo(arrowCenterXPx - arrowHalfPx, cardTopPx)
                    path.lineTo(arrowCenterXPx + arrowHalfPx, cardTopPx)
                    path.lineTo(arrowCenterXPx, cardTopPx - arrowHeightPx)
                } else {
                    // Spitze nach unten, Basis an der Kartenunterkante.
                    val baseY = cardTopPx + cardH
                    path.moveTo(arrowCenterXPx - arrowHalfPx, baseY)
                    path.lineTo(arrowCenterXPx + arrowHalfPx, baseY)
                    path.lineTo(arrowCenterXPx, baseY + arrowHeightPx)
                }
                path.close()
                drawPath(path, cardColor)
            }
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(cardLeftPx.roundToInt(), cardTopPx.roundToInt()) }
                // Vor der Messung unsichtbar, damit die Karte nicht kurz an der noch nicht
                // gemessenen (zentrierten) Stelle aufblitzt.
                .alpha(if (cardSize == null) 0f else 1f)
                .widthIn(max = 260.dp)
                .onSizeChanged { cardSize = it }
                // Taps auf die Karte selbst abfangen, ohne sie zu schließen (und ohne Ripple).
                .pointerInput(Unit) { detectTapGestures { } }
                .background(cardColor, shape = RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                popover.label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                popover.value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Farbleiste über einer Auswahl bzw. einer angetippten Markierung – Äquivalent zu
 * `HighlightToolbarView` in `ArticleReaderView.swift`: fünf Farben, dahinter „Kommentieren“
 * (nur merlin-nextcloud) und an einer Markierung „Entfernen“.
 */
@Composable
private fun HighlightColorToolbar(
    showColors: Boolean,
    selectedColor: String?,
    onColorSelected: (String) -> Unit,
    onComment: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Abgesetzt vom Text wie auf iOS (`HighlightToolbarBackground`: Schatten unter der Leiste),
    // dazu ein feiner Rand, damit sie auch auf hellem Papier nicht verschwimmt.
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .shadow(elevation = 10.dp, shape = shape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(MaterialTheme.colorScheme.surfaceVariant, shape = shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showColors) {
            ReaderHtmlBuilder.HIGHLIGHT_COLORS.forEach { (name, hex) ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(Color(hex.toColorInt()), shape = CircleShape)
                        .then(
                            if (name == selectedColor) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onColorSelected(name) },
                )
            }
        }
        if (showColors && (onComment != null || onDelete != null)) {
            VerticalDivider(modifier = Modifier.height(24.dp))
        }
        if (onComment != null) {
            IconButton(onClick = onComment, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.AddComment, contentDescription = stringResource(R.string.articleReader_comments_comment))
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.articleReader_comments_removeHighlight))
            }
        }
    }
}

/**
 * Suchleiste oben im Reader – Äquivalent zur Suchleiste in `ArticleReaderView.swift`: Suchfeld,
 * „x von y“, vorheriger/nächster Treffer und Fertig.
 */
@Composable
private fun FindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    result: FindResult?,
    onStep: (forward: Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.articleReader_find_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onStep(true) }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            val label = when {
                query.isBlank() || result == null -> ""
                result.count > 0 -> stringResource(R.string.articleReader_find_position, result.index + 1, result.count)
                else -> stringResource(R.string.articleReader_find_noMatches)
            }
            if (label.isNotEmpty()) {
                Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp))
            }
            val hasMatches = (result?.count ?: 0) > 0
            IconButton(onClick = { onStep(false) }, enabled = hasMatches) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.articleReader_find_previous))
            }
            IconButton(onClick = { onStep(true) }, enabled = hasMatches) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.articleReader_find_next))
            }
            TextButton(onClick = onClose) { Text(stringResource(R.string.articleReader_find_close)) }
        }
    }
}

/**
 * Farben für die native Chrome ([ReaderDock]), passend zum
 * gewählten Reader-Theme statt zum System-Theme – Äquivalent zu den iOS-Farben `readerBgColor`/
 * `readerFgColor`/`readerButtonBgColor`/`readerSeparatorColor`/`readerFgMutedColor`
 * (ArticleReaderView.swift). `elevatedBackground` ist die etwas hellere/dunklere Fläche für
 * die Bottom-Bar, damit sie sich (besonders im Dark-Theme mit reinem Schwarz als Seiten-
 * hintergrund) optisch vom Artikelinhalt abhebt.
 */
private data class ReaderChromeColors(
    val background: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val elevatedBackground: Color,
    val separator: Color,
)

/**
 * Bewusst NICHT `MaterialTheme.colorScheme`: das App-weite System-Theme kann vom gewählten
 * Reader-Theme abweichen (z.B. Nutzer wählt "Dunkel" als Reader-Theme bei hellem System-Theme,
 * oder "Hell" bei dunklem System-Theme) – dann müsste die Chrome sonst weiß/hell bleiben,
 * während der Artikeltext (siehe `ReaderHtmlBuilder`) schon dunkel ist, oder umgekehrt.
 */
@Composable
private fun rememberReaderChromeColors(theme: ReaderTheme): ReaderChromeColors {
    val systemDark = isSystemInDarkTheme()
    return remember(theme, systemDark) {
        val isDark = theme == ReaderTheme.DARK || (theme == ReaderTheme.AUTO && systemDark)
        when (theme) {
            ReaderTheme.SEPIA -> ReaderChromeColors(
                background = Color(0xFFF5ECD9),
                foreground = Color(0xFF3B2F1E),
                mutedForeground = Color(0xFF7A6350),
                elevatedBackground = Color(0xFFD1C2A8),
                separator = Color(0xFFAE9678).copy(alpha = 0.45f),
            )
            else -> if (isDark) {
                ReaderChromeColors(
                    background = Color.Black,
                    foreground = Color(0xFFE5E5EA),
                    mutedForeground = Color(0xFF98989D),
                    elevatedBackground = Color(0xFF333333),
                    separator = Color.White.copy(alpha = 0.10f),
                )
            } else {
                ReaderChromeColors(
                    background = Color.White,
                    foreground = Color(0xFF1C1C1E),
                    mutedForeground = Color(0xFF6E6E73),
                    elevatedBackground = Color.White,
                    separator = Color.Black.copy(alpha = 0.10f),
                )
            }
        }
    }
}

/** Fenster bis in die Kamera-Aussparung (an den kurzen Kanten) ziehen bzw. zurück zum Standard. */
private fun Window.setCutoutShortEdges(enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val mode = if (enabled) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    }
    if (attributes.layoutInDisplayCutoutMode != mode) {
        attributes = attributes.apply { layoutInDisplayCutoutMode = mode }
    }
}
