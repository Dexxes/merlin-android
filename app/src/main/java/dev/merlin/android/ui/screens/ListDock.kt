package dev.merlin.android.ui.screens

import androidx.compose.material.icons.filled.Devices
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.merlin.android.R
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.models.ContentGroup
import dev.merlin.android.network.ArticleCounts
import dev.merlin.android.ui.components.FloatingButton
import dev.merlin.android.ui.components.FloatingDivider
import dev.merlin.android.ui.components.FloatingSurface
import dev.merlin.android.ui.tour.TourAnchor
import dev.merlin.android.ui.tour.TourAnchors
import dev.merlin.android.ui.tour.tourAnchor

/*
 * Schwebende Bedienelemente der Artikelliste, Gegenstück zu `CardViewChrome.swift`: kein
 * Seitenmenü und keine TopAppBar. Oben links Tag-Filter, Erinnerungen und Einstellungen, oben
 * rechts Suche und „+“, unten mittig ein Dock aus Medienart, Ansicht und Tags.
 */

/** Icon je Filter, Material-Gegenstück zu `ArticleFilter.systemImage` (Swift). */
val ArticleFilter.icon: ImageVector
    get() = when (this) {
        ArticleFilter.PAGES_CONTINUE -> Icons.AutoMirrored.Filled.MenuBook
        ArticleFilter.PAGES_UNREAD -> Icons.Filled.Inbox
        ArticleFilter.VIDEOS_CONTINUE -> Icons.Filled.PlayCircle
        ArticleFilter.VIDEOS_UNREAD -> Icons.Filled.OndemandVideo
        ArticleFilter.AUDIO_CONTINUE -> Icons.Filled.HeadsetMic
        ArticleFilter.AUDIO_UNREAD -> Icons.Filled.Headphones
        ArticleFilter.FILES_UNREAD -> Icons.Outlined.Folder
        ArticleFilter.PAGES_FAVORITES, ArticleFilter.VIDEOS_FAVORITES, ArticleFilter.AUDIO_FAVORITES,
        ArticleFilter.FILES_FAVORITES -> Icons.Filled.StarBorder
        ArticleFilter.PAGES_ARCHIVE, ArticleFilter.VIDEOS_ARCHIVE, ArticleFilter.AUDIO_ARCHIVE,
        ArticleFilter.FILES_ARCHIVE -> Icons.Filled.Inventory2
    }

/**
 * Filter-Beschriftung mit Server-Zähler, wie `filterLabel(_:)` in `CardViewChrome.swift`.
 * „Weiterlesen/-schauen/-hören“ wird rein client-seitig gefiltert und hat keinen Zähler.
 */
@Composable
private fun filterLabel(filter: ArticleFilter, counts: ArticleCounts): String {
    val group = when (filter.group) {
        ContentGroup.PAGES -> counts.pages
        ContentGroup.VIDEOS -> counts.videos
        ContentGroup.AUDIO -> counts.audio
        ContentGroup.FILES -> counts.files
    }
    val count = when (filter.kind) {
        ArticleFilter.Kind.CONTINUE -> return stringResource(filter.label)
        ArticleFilter.Kind.UNREAD -> group.unread
        ArticleFilter.Kind.FAVORITES -> group.favorites
        ArticleFilter.Kind.ARCHIVE -> group.archived
    }
    return stringResource(R.string.navigationMenu_filterWithCount, stringResource(filter.label), count)
}

/** Oben: Filter, Erinnerungen, Zahnrad links; Suche und „+“ rechts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListTopChrome(
    selectedTagId: Int?,
    showArchivedInTagView: Boolean,
    excludedTagCount: Int,
    isCardView: Boolean,
    tourAnchors: TourAnchors,
    onTagFilter: () -> Unit,
    onToggleArchivedInTagView: () -> Unit,
    onReminders: () -> Unit,
    onSettings: () -> Unit,
    onApps: () -> Unit,
    onToggleCardView: () -> Unit,
    onAppTour: () -> Unit,
    onSearch: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        FloatingSurface {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // In der Einzel-Tag-Ansicht ergibt der Tag-Filter keinen Sinn; dort steht
                // „Archivierte ausblenden“ im Zahnrad-Menü.
                if (selectedTagId == null) {
                    BadgedBox(badge = { if (excludedTagCount > 0) Badge { Text("$excludedTagCount") } }) {
                        FloatingButton(
                            icon = Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(R.string.tagFilterSheet_title),
                            onClick = onTagFilter,
                        )
                    }
                    FloatingDivider()
                }
                FloatingButton(
                    icon = Icons.Outlined.Notifications,
                    contentDescription = stringResource(R.string.reminders_list_title),
                    onClick = onReminders,
                )
                FloatingDivider()
                Box(Modifier.tourAnchor(tourAnchors, TourAnchor.VIEW_TOGGLE)) {
                    FloatingButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.common_settings),
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (selectedTagId != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.articleList_hideArchived)) },
                                leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                                trailingIcon = if (showArchivedInTagView) {
                                    null
                                } else {
                                    { Icon(Icons.Filled.Check, contentDescription = null) }
                                },
                                onClick = {
                                    menuOpen = false
                                    onToggleArchivedInTagView()
                                },
                                modifier = Modifier.semantics { selected = !showArchivedInTagView },
                            )
                        }
                        MenuItem(Icons.Filled.Settings, stringResource(R.string.common_settings)) {
                            menuOpen = false
                            onSettings()
                        }
                        MenuItem(Icons.Filled.Devices, stringResource(R.string.settings_apps_title)) {
                            menuOpen = false
                            onApps()
                        }
                        MenuItem(
                            if (isCardView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            stringResource(if (isCardView) R.string.navigationMenu_listView else R.string.navigationMenu_cardView),
                        ) {
                            menuOpen = false
                            onToggleCardView()
                        }
                        MenuItem(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.navigationMenu_appTour)) {
                            menuOpen = false
                            onAppTour()
                        }
                    }
                }
            }
        }
        FloatingSurface {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FloatingButton(
                    icon = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.android_common_search),
                    onClick = onSearch,
                )
                FloatingDivider()
                FloatingButton(
                    icon = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.addArticle_title),
                    onClick = onAdd,
                    modifier = Modifier.tourAnchor(tourAnchors, TourAnchor.PLUS_BUTTON),
                )
            }
        }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

/** Suchfeld, das nach Tippen auf die Lupe die oberen Knöpfe ersetzt. */
@Composable
fun ListSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        FloatingSurface(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(44.dp).padding(start = 14.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    decorationBox = { field ->
                        if (query.isEmpty()) {
                            Text(
                                stringResource(R.string.articleList_searchPlaceholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(focusRequester),
                )
                if (query.isNotEmpty()) {
                    FloatingButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.android_articleList_clearSearch),
                        onClick = { onQueryChange("") },
                    )
                }
            }
        }
        FloatingSurface {
            FloatingButton(
                icon = Icons.Filled.Close,
                contentDescription = stringResource(R.string.android_articleList_closeSearch),
                onClick = onClose,
            )
        }
    }
}

/**
 * Dock unten: Medienart, Ansicht-Menü mit Zählern und Tags (`CardViewBottomBar` auf iOS). Ein
 * gewählter Tag steht als eigene Kapsel darüber, damit das Dock nicht zu voll wird.
 */
@Composable
fun ListDock(
    selectedFilter: ArticleFilter,
    selectedTagId: Int?,
    selectedTagName: String?,
    counts: ArticleCounts,
    /** „Dateien“ zeigen (nur merlin-nextcloud). */
    showFiles: Boolean,
    accent: Color,
    onAccent: Color,
    onSelectFilter: (ArticleFilter) -> Unit,
    onClearTag: () -> Unit,
    onTags: () -> Unit,
    modifier: Modifier = Modifier,
    /** Für den Spotlight der App-Tour. */
    dockModifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    /** Wechselt die Medienart und behält die Ansicht; gibt es sie dort nicht, dann „Ungelesen“. */
    fun select(group: ContentGroup) {
        if (selectedTagId == null && selectedFilter.group == group) return
        val candidates = ArticleFilter.entries.filter { it.group == group }
        val target = candidates.firstOrNull { it.kind == selectedFilter.kind }
            ?: candidates.firstOrNull { it.kind == ArticleFilter.Kind.UNREAD }
            ?: return
        onSelectFilter(target)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        if (selectedTagName != null) {
            FloatingSurface {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .height(36.dp)
                            .clickable(onClick = onTags)
                            .padding(start = 14.dp, end = 4.dp),
                    ) {
                        Icon(Icons.Filled.Tag, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            selectedTagName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FloatingButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.navigationMenu_clearTagFilter),
                        onClick = onClearTag,
                        size = 36.dp,
                    )
                }
            }
        }
        BoxWithConstraints {
            // Auf schmalen Geräten (360 dp) passen vier Medienarten nur mit kleineren Knöpfen.
            val buttonSize = if (maxWidth < 400.dp) 36.dp else 42.dp
            FloatingSurface(dockModifier.padding(horizontal = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(4.dp),
                ) {
                    ContentGroup.entries.filter { it != ContentGroup.FILES || showFiles }.forEach { group ->
                        // In der Tag-Ansicht zählt die Medienart nicht, dann ist keine gewählt.
                        val active = selectedTagId == null && selectedFilter.group == group
                        FloatingButton(
                            icon = group.dockIcon,
                            contentDescription = stringResource(group.label),
                            onClick = { select(group) },
                            size = buttonSize,
                            fill = accent.takeIf { active },
                            tint = onAccent.takeIf { active },
                        )
                    }
                    FloatingDivider()
                    Box(Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .height(buttonSize)
                                .clip(CircleShape)
                                .clickable { menuOpen = true }
                                .padding(horizontal = 6.dp),
                        ) {
                            Text(
                                stringResource(selectedFilter.label),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .alpha(if (selectedTagId != null) 0.45f else 1f),
                            )
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            ArticleFilter.entries.filter { it.group == selectedFilter.group }.forEach { filter ->
                                val selected = selectedTagId == null && filter == selectedFilter
                                MenuItem(if (selected) Icons.Filled.Check else filter.icon, filterLabel(filter, counts)) {
                                    menuOpen = false
                                    onSelectFilter(filter)
                                }
                            }
                            if (selectedTagId != null) {
                                HorizontalDivider()
                                MenuItem(Icons.Filled.Close, stringResource(R.string.navigationMenu_clearTagFilter)) {
                                    menuOpen = false
                                    onClearTag()
                                }
                            }
                        }
                    }
                    FloatingDivider()
                    FloatingButton(
                        icon = if (selectedTagId != null) Icons.Filled.Tag else Icons.Outlined.Tag,
                        contentDescription = stringResource(R.string.navigationMenu_tagsHeader),
                        onClick = onTags,
                        size = buttonSize,
                        tint = accent.takeIf { selectedTagId != null },
                    )
                }
            }
        }
    }
}

private val ContentGroup.dockIcon: ImageVector
    get() = when (this) {
        ContentGroup.PAGES -> Icons.AutoMirrored.Outlined.Article
        ContentGroup.VIDEOS -> Icons.Outlined.SmartDisplay
        ContentGroup.AUDIO -> Icons.Outlined.Headphones
        ContentGroup.FILES -> Icons.Outlined.Folder
    }
