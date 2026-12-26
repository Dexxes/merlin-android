package dev.merlin.android.ui.reader

import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.merlin.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Welches der beiden Menüs im Reader offen ist. */
enum class ReaderMenu { SHARE, ACTIONS }

/**
 * Schwebendes Dock des Readers (iOS: `bottomBar` in ArticleReaderView.swift): Kapsel in der
 * Akzentfarbe mit Zurück, Archivieren, Teilen und „…“. Die Menüinhalte liefert der Aufrufer.
 */
@Composable
internal fun ReaderDock(
    onBack: () -> Unit,
    onArchiveAndBack: () -> Unit,
    openMenu: ReaderMenu?,
    onMenuChange: (ReaderMenu?) -> Unit,
    accentColor: Color,
    onAccentColor: Color,
    modifier: Modifier = Modifier,
    /** Für den Spotlight der App-Tour. */
    shareModifier: Modifier = Modifier,
    moreModifier: Modifier = Modifier,
    shareMenu: @Composable () -> Unit = {},
    actionMenu: @Composable () -> Unit = {},
) {
    ReaderCapsule(accentColor, modifier) {
        DockButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), onAccentColor, onBack, Modifier.weight(1f))
        DockButton(
            Icons.Filled.Archive,
            stringResource(R.string.android_articleReader_archiveAndBack),
            onAccentColor,
            onArchiveAndBack,
            Modifier.weight(1f),
        )
        Box(Modifier.weight(1f).fillMaxHeight().then(shareModifier)) {
            DockButton(
                Icons.Filled.Share,
                stringResource(R.string.common_share),
                onAccentColor,
                { onMenuChange(ReaderMenu.SHARE) },
                Modifier.fillMaxSize(),
            )
            DropdownMenu(expanded = openMenu == ReaderMenu.SHARE, onDismissRequest = { onMenuChange(null) }) {
                shareMenu()
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().then(moreModifier)) {
            DockButton(
                Icons.Filled.MoreHoriz,
                stringResource(R.string.articleReader_topMenu_actions),
                onAccentColor,
                { onMenuChange(ReaderMenu.ACTIONS) },
                Modifier.fillMaxSize(),
            )
            DropdownMenu(expanded = openMenu == ReaderMenu.ACTIONS, onDismissRequest = { onMenuChange(null) }) {
                actionMenu()
            }
        }
    }
}

/** Schwebende Kapsel in der Akzentfarbe, Form von Dock und Freihand-Leiste. */
@Composable
internal fun ReaderCapsule(
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.97f),
            shadowElevation = 8.dp,
            modifier = Modifier.widthIn(max = 500.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun DockButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxHeight().clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}

@Composable
private fun MenuEntry(icon: ImageVector, label: String, color: Color? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = color ?: Color.Unspecified) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color ?: MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
    )
}

/** Teilen-Menü (iOS: `shareMenuItems`). Jeder Eintrag schließt das Menü beim Aufrufer. */
@Composable
internal fun ReaderShareMenuItems(
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    /** `null` blendet den Eintrag aus (PDF). */
    onOpenViaArchive: (() -> Unit)?,
    onCopyLink: () -> Unit,
    onShareReadingView: () -> Unit,
    onReport: () -> Unit,
) {
    MenuEntry(Icons.Filled.Share, stringResource(R.string.articleReader_sideMenu_share), onClick = onShare)
    MenuEntry(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.articleReader_sideMenu_openInBrowser), onClick = onOpenInBrowser)
    onOpenViaArchive?.let {
        MenuEntry(Icons.Filled.History, stringResource(R.string.articleReader_sideMenu_openViaArchive), onClick = it)
    }
    MenuEntry(Icons.Filled.Link, stringResource(R.string.articleReader_topMenu_copyOriginalLink), onClick = onCopyLink)
    MenuEntry(Icons.Filled.Public, stringResource(R.string.articleReader_topMenu_shareReadingView), onClick = onShareReadingView)
    HorizontalDivider()
    MenuEntry(Icons.Filled.Flag, stringResource(R.string.articleReader_sideMenu_reportArticle), onClick = onReport)
}

/** „…“-Menü (iOS: `actionMenuItems`). Optionale Einträge fehlen bei `null`. */
@Composable
internal fun ReaderActionMenuItems(
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onFind: (() -> Unit)?,
    onComments: (() -> Unit)?,
    commentCount: Int,
    /** `null` blendet den Eintrag aus (PDF hat keinen Text zum Vorlesen). */
    onReadAloud: (() -> Unit)?,
    isReadingAloud: Boolean,
    onHandsFree: () -> Unit,
    onTags: () -> Unit,
    hasReminder: Boolean,
    onReminder: () -> Unit,
    onAppearance: (() -> Unit)?,
    metadataTitle: String?,
    onMetadata: () -> Unit,
    /** Das Dock archiviert nur; zurück in die Leseliste geht es hier. */
    onUnarchive: (() -> Unit)?,
    onRename: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    MenuEntry(
        if (isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
        stringResource(if (isFavorite) R.string.articleReader_sideMenu_removeFavorite else R.string.articleReader_topMenu_favorite),
        onClick = onToggleFavorite,
    )
    onFind?.let { MenuEntry(Icons.Filled.Search, stringResource(R.string.articleReader_sideMenu_find), onClick = it) }
    onComments?.let {
        val label = if (commentCount > 0) {
            stringResource(R.string.articleReader_topMenu_showCommentsCount, commentCount)
        } else {
            stringResource(R.string.articleReader_topMenu_showComments)
        }
        MenuEntry(Icons.AutoMirrored.Outlined.Comment, label, onClick = it)
    }
    onReadAloud?.let {
        MenuEntry(
            Icons.AutoMirrored.Filled.VolumeUp,
            stringResource(
                if (isReadingAloud) R.string.articleReader_sideMenu_stopReadAloud else R.string.articleReader_sideMenu_startReadAloud,
            ),
            onClick = it,
        )
    }
    MenuEntry(Icons.Filled.KeyboardDoubleArrowDown, stringResource(R.string.articleReader_handsFree_start), onClick = onHandsFree)
    MenuEntry(Icons.Filled.Tag, stringResource(R.string.articleReader_sideMenu_editTags), onClick = onTags)
    MenuEntry(
        Icons.Filled.NotificationAdd,
        stringResource(if (hasReminder) R.string.articleReader_sideMenu_editReminder else R.string.articleReader_sideMenu_setReminder),
        onClick = onReminder,
    )
    onAppearance?.let { MenuEntry(Icons.Filled.FormatSize, stringResource(R.string.articleReader_topMenu_appearance), onClick = it) }
    metadataTitle?.let {
        MenuEntry(Icons.Outlined.Info, it.ifEmpty { stringResource(R.string.android_articleReader_metadata) }, onClick = onMetadata)
    }
    onUnarchive?.let { MenuEntry(Icons.Filled.Unarchive, stringResource(R.string.articleReader_sideMenu_moveToReadingList), onClick = it) }
    onRename?.let { MenuEntry(Icons.Filled.Edit, stringResource(R.string.fileRename_menu), onClick = it) }
    HorizontalDivider()
    MenuEntry(Icons.Filled.Delete, stringResource(R.string.common_delete), MaterialTheme.colorScheme.error, onDelete)
}

/**
 * Querformat auf dem Telefon: statt des Docks ein runder Knopf unten rechts, der sich im
 * Viertelkreis nach links oben auffächert (iOS: `landscapeActionButton`).
 */
@Composable
internal fun ReaderFanButton(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    openMenu: ReaderMenu?,
    onMenuChange: (ReaderMenu?) -> Unit,
    onBack: () -> Unit,
    onArchiveAndBack: () -> Unit,
    onTags: () -> Unit,
    /** `null` bei PDF-Artikeln. */
    onAppearance: (() -> Unit)?,
    accentColor: Color,
    onAccentColor: Color,
    shareMenu: @Composable () -> Unit,
    actionMenu: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(if (expanded) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 500f), label = "fan")
    val items = buildList {
        add(FanItem(Icons.Filled.Archive, R.string.articleReader_sideMenu_archive, onClick = onArchiveAndBack))
        add(FanItem(Icons.Filled.Share, R.string.common_share, ReaderMenu.SHARE))
        add(FanItem(Icons.Filled.Tag, R.string.articleReader_sideMenu_editTags, onClick = onTags))
        onAppearance?.let { add(FanItem(Icons.Filled.FormatSize, R.string.articleReader_sideMenu_appearance, onClick = it)) }
        add(FanItem(Icons.Filled.MoreHoriz, R.string.articleReader_topMenu_actions, ReaderMenu.ACTIONS))
        add(FanItem(Icons.AutoMirrored.Filled.ArrowBack, R.string.common_back, onClick = onBack))
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (expanded) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.18f))
                    .clickable(interactionSource = null, indication = null) { onExpandedChange(false) },
            )
        }
        // Alle Elemente liegen auf der Mitte des Hauptknopfs und wandern beim Öffnen auf den Bogen.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 12.dp).size(54.dp),
        ) {
            if (expanded) {
                items.forEachIndexed { index, item ->
                    val angle = (90.0 + 90.0 / (items.size - 1) * index) * PI / 180
                    val dx = cos(angle).toFloat()
                    val dy = -sin(angle).toFloat()
                    val label = stringResource(item.label)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.offset(x = (FAN_RADIUS * dx * progress).dp, y = (FAN_RADIUS * dy * progress).dp),
                    ) {
                        FanCircle(item.icon, label, accentColor, onAccentColor, 46) {
                            if (item.menu != null) {
                                onMenuChange(item.menu)
                            } else {
                                onExpandedChange(false)
                                item.onClick()
                            }
                        }
                        // Beschriftung strahlenförmig außerhalb des Knopfs.
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                            shadowElevation = 3.dp,
                            modifier = Modifier.layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = 220.dp.roundToPx()))
                                layout(0, 0) {
                                    val distance = 29.dp.toPx()
                                    placeable.place(
                                        (dx * distance + (dx - 1f) / 2f * placeable.width).roundToInt(),
                                        (dy * distance + (dy - 1f) / 2f * placeable.height).roundToInt(),
                                    )
                                }
                            },
                        ) {
                            Text(
                                label.removeSuffix("…"),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                        item.menu?.let { menu ->
                            DropdownMenu(expanded = openMenu == menu, onDismissRequest = { onMenuChange(null) }) {
                                if (menu == ReaderMenu.SHARE) shareMenu() else actionMenu()
                            }
                        }
                    }
                }
            }
            FanCircle(
                if (expanded) Icons.Filled.Close else Icons.Filled.MoreHoriz,
                stringResource(R.string.articleReader_topMenu_actions),
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.onSurface,
                54,
            ) { onExpandedChange(!expanded) }
        }
    }
}

private const val FAN_RADIUS = 150f

private class FanItem(
    val icon: ImageVector,
    val label: Int,
    val menu: ReaderMenu? = null,
    val onClick: () -> Unit = {},
)

@Composable
private fun FanCircle(
    icon: ImageVector,
    label: String,
    color: Color,
    tint: Color,
    sizeDp: Int,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, shape = CircleShape, color = color, shadowElevation = 6.dp, modifier = Modifier.size(sizeDp.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint)
        }
    }
}
