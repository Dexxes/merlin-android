package dev.merlin.android.ui.screens

import dev.merlin.android.ui.components.TtsMiniPlayer
import dev.merlin.android.viewmodel.TtsViewModel
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.toColorInt
import dev.merlin.android.ui.reader.PosterColors
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.graphicsLayer
import dev.merlin.android.R
import dev.merlin.android.models.Article
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.models.Tag
import dev.merlin.android.ui.firstrun.ShareIllustration
import dev.merlin.android.ui.tour.OnboardingTourOverlay
import dev.merlin.android.ui.tour.TourAnchor
import dev.merlin.android.ui.tour.rememberTourAnchors
import dev.merlin.android.ui.tour.tourAnchor
import dev.merlin.android.viewmodel.ArticlesViewModel
import kotlinx.coroutines.launch

/**
 * Äquivalent zu `ArticleListView.swift`: Artikelliste mit schwebenden Knöpfen oben
 * ([ListTopChrome]) und Dock unten ([ListDock]), Pull-to-Refresh, Nachladen beim Scrollen und
 * filterabhängigem Leer-Zustand. Knöpfe und Dock verschwinden beim Runterscrollen und kommen
 * beim Hochscrollen wieder.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ArticleListScreen(
    onArticleClick: (Int) -> Unit,
    onRemindersClick: () -> Unit,
    onSettingsClick: () -> Unit,
    viewModel: ArticlesViewModel = hiltViewModel(),
) {
    val articles by viewModel.filteredArticles.collectAsState()
    val offlineAudio by viewModel.offlineAudio.collectAsState()
    val allLoaded by viewModel.articles.collectAsState()
    val slideInIds by viewModel.slideInIds.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isOffline by viewModel.isOffline.collectAsState()
    val error by viewModel.error.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val lastUndoableAction by viewModel.lastUndoableAction.collectAsState()
    val undoToast by viewModel.undoToast.collectAsState()
    val excludedTagIds by viewModel.excludedTagIds.collectAsState()
    val allTags by viewModel.allTags.collectAsState()
    val tagTree by viewModel.tagTree.collectAsState()
    val expandedTagIds by viewModel.expandedTagIds.collectAsState()
    val isCardView by viewModel.isCardView.collectAsState()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val cardColumns = if (isCardView && isLandscape) 2 else 1
    val accentColorHex by viewModel.accentColorHex.collectAsState()
    val selectedTagId by viewModel.selectedTagId.collectAsState()
    val showArchivedInTagView by viewModel.showArchivedInTagView.collectAsState()
    val counts by viewModel.counts.collectAsState()
    val hasMoreArticles by viewModel.hasMoreArticles.collectAsState()
    val loadMoreFailed by viewModel.loadMoreFailed.collectAsState()
    val rawOffset by viewModel.rawOffset.collectAsState()
    val localProgress by viewModel.localProgress.collectAsState()
    val selectedTagName = selectedTagId?.let { id -> allTags.firstOrNull { it.id == id }?.name }

    var searchVisible by remember { mutableStateOf(false) }
    var tagsArticleId by remember { mutableStateOf<Int?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showShareHelp by rememberSaveable { mutableStateOf(false) }
    var showTagFilterSheet by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    /** Tag, dessen „Verschieben nach…“-Sheet bzw. Lösch-Bestätigung offen ist (langes Drücken in der Tag-Liste). */
    var tagToMove by remember { mutableStateOf<Tag?>(null) }
    var tagToDelete by remember { mutableStateOf<Tag?>(null) }
    var tagToRename by remember { mutableStateOf<Tag?>(null) }
    /** Datei-Eintrag, dessen Umbenennen-Dialog offen ist. */
    var renameArticleId by remember { mutableStateOf<Int?>(null) }
    val supportsNextcloudOnly = viewModel.supportsNextcloudOnlyFeatures

    // Echte Archiv-Ansicht (nicht die Tag-Ansicht): dort keine Archiv-Aktion und keine
    // Archiv-Markierung – wie `isArchiveView` in ArticleListView.swift.
    val isArchiveView = selectedTagId == null && selectedFilter.kind == ArticleFilter.Kind.ARCHIVE
    val showFavoriteAction = selectedFilter.kind != ArticleFilter.Kind.FAVORITES

    // Äquivalent zu iOS' `@State private var activeSwipeId: Int?` – nur eine Swipe-Reihe offen.
    val activeSwipeKey = remember { mutableStateOf<Any?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val ttsViewModel: TtsViewModel = hiltViewModel()
    val ttsState by ttsViewModel.state.collectAsState()

    // Snackbar mit "Rückgängig"-Action, sobald eine Mutation passiert ist (Android hat keine
    // Shake-Geste, daher ersetzt der Snackbar-Button iOS' Shake-to-Undo).
    val context = LocalContext.current
    val undoLabel = stringResource(R.string.articleList_archiveToast_undoButton)
    LaunchedEffect(lastUndoableAction) {
        val action = lastUndoableAction ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = context.getString(action.promptDescription),
            actionLabel = undoLabel,
            withDismissAction = true,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undo()
    }

    // Zweiter Toast (Bestätigung NACH dem Rückgängig-Machen).
    LaunchedEffect(undoToast) {
        val message = undoToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
    }

    // Äquivalent zu iOS' `.onChange(of: scenePhase)`: beim Zurückkehren aus dem Hintergrund
    // erneut laden. `isFirstResume` überspringt den synchron beim Registrieren ausgelösten
    // ON_RESUME, damit nicht parallel zum `init`-Load ein zweiter Fetch läuft.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var isFirstResume = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (isFirstResume) {
                    isFirstResume = false
                } else {
                    viewModel.load()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /** Lesefortschritt per Last-Write-Wins aus lokalem und Server-Wert (wie `resolvedInitialFraction`). */
    fun progressFor(article: Article): Float {
        val local = localProgress[article.id] ?: return article.scrollProgress
        return if (article.scrollUpdatedAt > local.second) article.scrollProgress else local.first
    }

    val tourDone by viewModel.tourDone.collectAsState()
    val tourAnchors = rememberTourAnchors()

    // Scroll-Position der gerade sichtbaren Liste, für den Nach-oben-Knopf. Der Zustand selbst
    // entsteht bei der Liste, damit er wie bisher mit ihr verschwindet.
    var visibleListState by remember { mutableStateOf<LazyGridState?>(null) }

    // Schwebende Knöpfe und Dock: beim Runterscrollen ausblenden, beim Hochscrollen wieder
    // zeigen; erst nach 24 dp in die neue Richtung, damit kleines Zittern nichts auslöst.
    var chromeVisible by remember { mutableStateOf(true) }
    val threshold = with(LocalDensity.current) { 24.dp.toPx() }
    val chromeScroll = remember(threshold) {
        object : NestedScrollConnection {
            private var travelled = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Am oberen Ende weiterziehen (Pull-to-Refresh) zeigt sie immer.
                if (available.y > 0f) {
                    chromeVisible = true
                    travelled = 0f
                    return Offset.Zero
                }
                val delta = consumed.y
                if (delta * travelled < 0f) travelled = 0f
                travelled += delta
                if (travelled < -threshold) chromeVisible = false
                if (travelled > threshold) chromeVisible = true
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(selectedFilter, selectedTagId, isCardView, articles.isEmpty()) { chromeVisible = true }
    val isAtTop by remember {
        derivedStateOf {
            visibleListState?.let { it.firstVisibleItemIndex == 0 && it.firstVisibleItemScrollOffset < threshold } ?: true
        }
    }
    val showChrome = chromeVisible || isAtTop || tourDone == false
    // System-Navigationsleiste wie im Reader an die schwebenden Elemente koppeln: Sie
    // verschwindet beim Runterscrollen und kommt beim Hochscrollen zurück. Ein Wisch vom
    // unteren Rand zeigt sie solange kurz an.
    val view = LocalView.current
    LaunchedEffect(showChrome) {
        if (view.isInEditMode) return@LaunchedEffect
        // Erst nach dem Scrollen umschalten: die Leiste ändert die Höhe der Liste, mitten im
        // Scrollen ruckelt das.
        snapshotFlow { visibleListState?.isScrollInProgress == true }.first { !it }
        val controller = WindowCompat.getInsetsController((view.context as Activity).window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showChrome) {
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
    val imeVisible = WindowInsets.isImeVisible
    val showDock = showChrome && !(searchVisible && imeVisible)

    val accent = remember(accentColorHex) {
        runCatching { Color(accentColorHex.toColorInt()) }.getOrDefault(Color.Red)
    }
    val onAccent = remember(accentColorHex) { Color(PosterColors.onAccentHex(accentColorHex).toColorInt()) }

    // Höhe der Offline-/Fehlerzeilen unter den Knöpfen, damit die Liste darunter beginnt.
    var bannerHeightPx by remember { mutableIntStateOf(0) }
    val bannerHeight = with(LocalDensity.current) { bannerHeightPx.toDp() }

    fun closeSearch() {
        viewModel.setSearchQuery("")
        searchVisible = false
    }
    BackHandler(enabled = searchVisible) { closeSearch() }

    Box(Modifier.fillMaxSize()) {
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { viewModel.load() },
            state = refreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = isLoading,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = TOP_CHROME_HEIGHT),
                )
            },
            modifier = Modifier.fillMaxSize().nestedScroll(chromeScroll),
        ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when {
                            isLoading && articles.isEmpty() -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }
                            articles.isEmpty() && !hasMoreArticles -> {
                                EmptyState(
                                    filter = selectedFilter,
                                    tagName = selectedTagName,
                                    onRefresh = { viewModel.load() },
                                    // Nur in der Hauptansicht „Ungelesen“, nicht bei einer Suche ohne Treffer.
                                    showsAddHints = selectedTagId == null && selectedFilter == ArticleFilter.PAGES_UNREAD &&
                                        searchQuery.isBlank(),
                                    onAddLink = { showAddSheet = true },
                                    onHowToShare = { showShareHelp = true },
                                )
                            }
                            else -> {
                                // Kartenansicht im Querformat zweispaltig. Ein Grid für alle Fälle, damit
                                // die Scrollposition beim Drehen erhalten bleibt.
                                val listState = rememberLazyGridState()
                                DisposableEffect(listState) {
                                    visibleListState = listState
                                    onDispose { if (visibleListState === listState) visibleListState = null }
                                }
                                // Steht die Liste ganz oben, hielte das Grid die bisher erste Karte
                                // fest und neue lägen unsichtbar darüber.
                                SideEffect {
                                    if (isCardView && articles.firstOrNull()?.id in slideInIds &&
                                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                                    ) {
                                        listState.requestScrollToItem(0)
                                    }
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(cardColumns),
                                    state = listState,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    // Platz für die schwebenden Knöpfe oben und das Dock unten.
                                    contentPadding = PaddingValues(
                                        start = if (isCardView) 12.dp else 0.dp,
                                        end = if (isCardView) 12.dp else 0.dp,
                                        top = TOP_CHROME_HEIGHT + bannerHeight,
                                        bottom = DOCK_HEIGHT + if (ttsState.isActive) TTS_PLAYER_HEIGHT else 0.dp,
                                    ),
                                    verticalArrangement = if (isCardView) Arrangement.spacedBy(12.dp) else Arrangement.Top,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    itemsIndexed(articles, key = { _, it -> it.id }) { _, article ->
                                        LaunchedEffect(article.id) { viewModel.loadMoreIfNeeded(article) }
                                        if (isCardView) {
                                            ArticleGridCard(
                                                article = article,
                                                // Übrige Karten rücken weich nach, neue gleiten herein.
                                                modifier = Modifier
                                                    .animateItem(fadeInSpec = null, placementSpec = tween(SLIDE_IN_MILLIS), fadeOutSpec = null)
                                                    .slideIn(article.id in slideInIds) { viewModel.onSlidIn(article.id) },
                                                imageLoader = viewModel.imageLoader,
                                                onClick = { onArticleClick(article.id) },
                                                onToggleFavorite = { viewModel.toggleFavorite(article) },
                                                onToggleArchive = { viewModel.toggleArchive(article) },
                                                onDelete = { viewModel.delete(article) },
                                                onEditTags = { tagsArticleId = article.id },
                                                onRename = { renameArticleId = article.id },
                                                progress = progressFor(article),
                                                showFavoriteAction = showFavoriteAction,
                                                showArchiveAction = !isArchiveView,
                                                showArchivedState = !isArchiveView,
                                                accentColorHex = accentColorHex,
                                                audioStored = article.id in offlineAudio.stored,
                                            )
                                        } else {
                                            Column {
                                                ArticleRow(
                                                    article = article,
                                                    imageLoader = viewModel.imageLoader,
                                                    onClick = { onArticleClick(article.id) },
                                                    onToggleFavorite = { viewModel.toggleFavorite(article) },
                                                    onToggleArchive = { viewModel.toggleArchive(article) },
                                                    onDelete = { viewModel.delete(article) },
                                                    onEditTags = { tagsArticleId = article.id },
                                                    onRename = { renameArticleId = article.id },
                                                    activeSwipeKey = activeSwipeKey,
                                                    progress = progressFor(article),
                                                    showFavoriteAction = showFavoriteAction,
                                                    showArchiveAction = !isArchiveView,
                                                    showArchivedState = !isArchiveView,
                                                    accentColorHex = accentColorHex,
                                                    audioStored = article.id in offlineAudio.stored,
                                                )
                                                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                                            }
                                        }
                                    }
                                    // Letzte Zeile, solange der Server ältere Artikel hat: Spinner beim
                                    // Nachladen, nach einem Fehler ein Button (wie `loadMoreFooter`).
                                    if (loadMoreFailed) {
                                        item(key = "loadMoreRetry", span = { GridItemSpan(maxLineSpan) }) {
                                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                                TextButton(onClick = { viewModel.retryLoadMore() }) { Text(stringResource(R.string.articleList_loadMore_retryButton)) }
                                            }
                                        }
                                    } else if (hasMoreArticles) {
                                        item(key = "loadMoreSpinner", span = { GridItemSpan(maxLineSpan) }) {
                                            // Auch nachladen, wenn die Zeile nach einer Seite sichtbar bleibt
                                            // (z. B. weil Tag-Filter, Suche oder „Weiterlesen“ alle neuen Artikel ausblenden).
                                            LaunchedEffect(allLoaded.size, rawOffset) { viewModel.loadMore() }
                                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
        }

        Column(Modifier.align(Alignment.TopCenter)) {
            AnimatedVisibility(
                visible = showChrome || searchVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                if (searchVisible) {
                    ListSearchBar(query = searchQuery, onQueryChange = viewModel::setSearchQuery, onClose = ::closeSearch)
                } else {
                    ListTopChrome(
                        selectedTagId = selectedTagId,
                        showArchivedInTagView = showArchivedInTagView,
                        excludedTagCount = excludedTagIds.size,
                        isCardView = isCardView,
                        tourAnchors = tourAnchors,
                        onTagFilter = { showTagFilterSheet = true },
                        onToggleArchivedInTagView = viewModel::toggleShowArchivedInTagView,
                        onReminders = onRemindersClick,
                        onSettings = onSettingsClick,
                        onApps = { showApps = true },
                        onToggleCardView = { viewModel.setIsCardView(!isCardView) },
                        onAppTour = { viewModel.restartTour() },
                        onSearch = { searchVisible = true },
                        onAdd = { showAddSheet = true },
                    )
                }
            }
            Column(Modifier.onSizeChanged { bannerHeightPx = it.height }) {
                if (isOffline) {
                    ListBanner(stringResource(R.string.android_articleList_offlineBanner), Icons.Filled.CloudOff)
                }
                error?.let { ListBanner(it, null, MaterialTheme.colorScheme.error) }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Box(Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 8.dp)) {
                ScrollToTopButton(visibleListState, if (isCardView) cardColumns else 3)
            }
            SnackbarHost(snackbarHostState) { data -> Snackbar(snackbarData = data) }
            AnimatedVisibility(
                visible = showDock,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                ListDock(
                    selectedFilter = selectedFilter,
                    selectedTagId = selectedTagId,
                    selectedTagName = selectedTagName,
                    counts = counts,
                    showFiles = supportsNextcloudOnly,
                    accent = accent,
                    onAccent = onAccent,
                    onSelectFilter = viewModel::selectFilter,
                    onClearTag = { viewModel.selectTag(null) },
                    onTags = {
                        viewModel.expandAncestorsOfSelectedTag()
                        showTagSheet = true
                    },
                    modifier = Modifier.padding(bottom = 12.dp),
                    dockModifier = Modifier.tourAnchor(tourAnchors, TourAnchor.DOCK),
                )
            }
            if (ttsState.isActive) {
                TtsMiniPlayer(
                    state = ttsState,
                    accentColor = accent,
                    onOpen = { ttsState.articleId?.let(onArticleClick) },
                    onTogglePlayPause = ttsViewModel::togglePlayPause,
                    onStop = ttsViewModel::stop,
                )
            }
        }

    // App-Tour nach der Ersteinrichtung (und nach „App-Tour“ im Zahnrad-Menü), wie in ArticleListView.swift.
    if (tourDone == false) {
        OnboardingTourOverlay(
            anchors = tourAnchors,
            accentColorHex = accentColorHex,
            webUrl = viewModel.webUrl,
            onFinish = { viewModel.setTourDone(true) },
        )
    }
    }

    // Tag-Editor: Chip-Auswahl + Inline-Erstellung neuer Tags (Äquivalent zu iOS' ArticleTagSheet).
    tagsArticleId?.let { articleId ->
        val article = articles.firstOrNull { it.id == articleId }
        if (article != null) {
            EditTagsDialog(
                article = article,
                allTags = allTags,
                onDismiss = { tagsArticleId = null },
                onSave = { selectedIds, pendingNames, parentId -> viewModel.saveTags(article, selectedIds, pendingNames, parentId) },
                canNestTags = supportsNextcloudOnly,
            )
        } else {
            tagsArticleId = null
        }
    }

    if (showAddSheet) {
        AddArticleSheet(onDismiss = { showAddSheet = false }, viewModel = viewModel)
    }

    if (showShareHelp) {
        AlertDialog(
            onDismissRequest = { showShareHelp = false },
            title = { Text(stringResource(R.string.firstRun_emptyList_howToShare)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    Text(stringResource(R.string.firstRun_article_shareAndroid))
                    ShareIllustration()
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareHelp = false }) { Text(stringResource(R.string.common_ok)) }
            },
        )
    }

    if (showTagSheet) {
        TagSheet(
            tagTree = tagTree,
            selectedTagId = selectedTagId,
            expandedTagIds = expandedTagIds,
            canMoveTags = supportsNextcloudOnly,
            onSelectTag = { tagId ->
                showTagSheet = false
                viewModel.selectTag(tagId)
            },
            onSetTagExpanded = viewModel::setTagExpanded,
            onRenameTag = { tag -> tagToRename = tag },
            onMoveTag = { tag -> tagToMove = tag },
            onDeleteTag = { tag -> tagToDelete = tag },
            onDismiss = { showTagSheet = false },
        )
    }

    if (showApps) {
        MerlinAppsSheet(webUrl = viewModel.webUrl, onDismiss = { showApps = false })
    }

    if (showTagFilterSheet) {
        TagFilterSheet(
            tagTree = tagTree,
            excludedTagIds = excludedTagIds,
            onToggle = { tagId -> viewModel.toggleTagExclusion(tagId) },
            onClearAll = { viewModel.clearExcludedTags() },
            onDismiss = { showTagFilterSheet = false },
        )
    }

    tagToMove?.let { tag ->
        MoveTagSheet(
            tag = tag,
            tree = tagTree,
            onMove = { parentId ->
                viewModel.moveTag(tag.id, parentId)
                if (parentId != null) viewModel.setTagExpanded(parentId, true)
            },
            onDismiss = { tagToMove = null },
        )
    }

    tagToRename?.let { tag ->
        RenameTagDialog(
            tag = tag,
            onRename = { name -> viewModel.renameTag(tag, name) },
            onDismiss = { tagToRename = null },
        )
    }

    tagToDelete?.let { tag ->
        AlertDialog(
            onDismissRequest = { tagToDelete = null },
            title = { Text(stringResource(R.string.navigationMenu_deleteTag_title)) },
            text = {
                Text(stringResource(R.string.navigationMenu_deleteTag_message, tag.name))
            },
            confirmButton = {
                TextButton(onClick = {
                    tagToDelete = null
                    viewModel.deleteTag(tag)
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { tagToDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    renameArticleId?.let { articleId ->
        val article = allLoaded.firstOrNull { it.id == articleId }
        if (article != null) {
            RenameFileDialog(
                article = article,
                onRename = { name -> viewModel.renameFile(article, name) },
                onDismiss = { renameArticleId = null },
            )
        } else {
            renameArticleId = null
        }
    }
}

/** Platz, den die schwebenden Knöpfe oben bzw. das Dock unten über der Liste belegen. */
private val TOP_CHROME_HEIGHT = 58.dp
private val DOCK_HEIGHT = 76.dp
private val TTS_PLAYER_HEIGHT = 68.dp

/** Offline- bzw. Fehlerzeile unter den oberen Knöpfen. */
@Composable
private fun ListBanner(text: String, icon: ImageVector?, color: Color = Color.Unspecified) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** Filterabhängiger Leer-Zustand, wie `emptyView`/`emptyMessage` in ArticleListView.swift. */

/**
 * Knopf unten rechts, der zum Anfang der Liste scrollt (wie in ArticleListView.swift). Er erscheint,
 * sobald etwa eine Karte bzw. drei Listenzeilen nach oben hinausgescrollt sind, und verschwindet,
 * solange die Tastatur offen ist.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScrollToTopButton(listState: LazyGridState?, firstHiddenIndex: Int) {
    val isFarDown by remember(listState, firstHiddenIndex) {
        derivedStateOf { listState != null && listState.firstVisibleItemIndex >= firstHiddenIndex }
    }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = isFarDown && !WindowInsets.isImeVisible,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut(),
    ) {
        SmallFloatingActionButton(
            onClick = { scope.launch { listState?.animateScrollToItem(0) } },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.articleList_scrollToTop))
        }
    }
}

@Composable
private fun EmptyState(
    filter: ArticleFilter,
    tagName: String?,
    onRefresh: () -> Unit,
    /** Hauptansicht: statt des Standardtexts erklären, wie man etwas speichert. */
    showsAddHints: Boolean,
    onAddLink: () -> Unit,
    onHowToShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = when {
        showsAddHints -> stringResource(R.string.firstRun_emptyList_body)
        tagName != null -> stringResource(R.string.articleList_emptyState_taggedMessage, tagName)
        else -> stringResource(
            when (filter) {
                ArticleFilter.PAGES_CONTINUE -> R.string.articleList_emptyState_continueReadingMessage
                ArticleFilter.PAGES_UNREAD -> R.string.articleList_emptyState_allMessage
                ArticleFilter.VIDEOS_CONTINUE -> R.string.articleList_emptyState_continueWatchingMessage
                ArticleFilter.VIDEOS_UNREAD -> R.string.articleList_emptyState_unseenMessage
                ArticleFilter.AUDIO_CONTINUE -> R.string.articleList_emptyState_continueListeningMessage
                ArticleFilter.AUDIO_UNREAD -> R.string.articleList_emptyState_unheardMessage
                ArticleFilter.FILES_UNREAD -> R.string.articleList_emptyState_filesMessage
                ArticleFilter.PAGES_FAVORITES, ArticleFilter.VIDEOS_FAVORITES, ArticleFilter.AUDIO_FAVORITES,
                ArticleFilter.FILES_FAVORITES -> R.string.articleList_emptyState_favoritesMessage
                ArticleFilter.PAGES_ARCHIVE, ArticleFilter.VIDEOS_ARCHIVE, ArticleFilter.AUDIO_ARCHIVE,
                ArticleFilter.FILES_ARCHIVE -> R.string.articleList_emptyState_archiveMessage
            },
        )
    }
    // Scrollbar: große Schrift/Querformat, und Pull-to-Refresh braucht scrollbaren Inhalt.
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = TOP_CHROME_HEIGHT, bottom = DOCK_HEIGHT),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = filter.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Text(stringResource(R.string.articleList_emptyState_title), style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (showsAddHints) {
            Button(onClick = onAddLink) { Text(stringResource(R.string.firstRun_emptyList_addLink)) }
            TextButton(onClick = onHowToShare) { Text(stringResource(R.string.firstRun_emptyList_howToShare)) }
        }
        OutlinedButton(onClick = onRefresh, modifier = Modifier.padding(top = 4.dp)) {
            Text(stringResource(R.string.articleList_emptyState_refreshButton))
        }
    }
}

private const val SLIDE_IN_MILLIS = 400

/** Lässt eine neue Karte von etwas weiter oben einblenden. */
@Composable
private fun Modifier.slideIn(active: Boolean, onDone: () -> Unit): Modifier {
    val progress = remember { Animatable(if (active) 0f else 1f) }
    LaunchedEffect(active) {
        if (active) {
            progress.animateTo(1f, tween(SLIDE_IN_MILLIS))
            onDone()
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (progress.value - 1f) * 24.dp.toPx()
    }
}
