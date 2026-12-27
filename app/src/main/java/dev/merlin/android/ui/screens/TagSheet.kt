package dev.merlin.android.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.merlin.android.R
import dev.merlin.android.models.Tag
import dev.merlin.android.models.TagTree

/**
 * Tag-Liste als Blatt von unten, Äquivalent zu `TagNavigationSheet` (TagNavigationList.swift):
 * ausklappbarer Tag-Baum, langes Drücken öffnet Umbenennen/Verschieben/Löschen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagSheet(
    tagTree: TagTree,
    selectedTagId: Int?,
    /** Aufgeklappte Eltern-Tags (persistiert, siehe `ArticlesViewModel.expandedTagIds`). */
    expandedTagIds: Set<Int>,
    /** „Verschieben nach…“ anbieten (verschachtelte Tags, nur merlin-nextcloud). */
    canMoveTags: Boolean,
    onSelectTag: (Int?) -> Unit,
    onSetTagExpanded: (tagId: Int, expanded: Boolean) -> Unit,
    onRenameTag: (Tag) -> Unit,
    onMoveTag: (Tag) -> Unit,
    onDeleteTag: (Tag) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.navigationMenu_tagsHeader),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            if (tagTree.tags.isEmpty()) {
                Text(
                    stringResource(R.string.cardView_tags_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
            val collapsed = tagTree.tags.map { it.id }.filterTo(mutableSetOf()) { it !in expandedTagIds }
            tagTree.rows(collapsed).forEach { row ->
                TagTreeRow(
                    row = row,
                    selected = row.tag.id == selectedTagId,
                    expanded = row.tag.id in expandedTagIds,
                    canMove = canMoveTags,
                    onClick = { onSelectTag(row.tag.id) },
                    onToggleExpanded = { onSetTagExpanded(row.tag.id, row.tag.id !in expandedTagIds) },
                    onRename = { onRenameTag(row.tag) },
                    onMove = { onMoveTag(row.tag) },
                    onDelete = { onDeleteTag(row.tag) },
                )
            }
            if (selectedTagId != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTag(null) }
                        .padding(horizontal = 40.dp, vertical = 14.dp),
                ) {
                    val color = MaterialTheme.colorScheme.error
                    Icon(Icons.Filled.Cancel, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(R.string.navigationMenu_clearTagFilter), color = color)
                }
            }
        }
    }
}

/**
 * Eine Zeile im Tag-Baum, Äquivalent zu `tagRow(_:)` in `ListFlyoutModifier.swift`: Pfeil zum
 * Auf-/Zuklappen (bei Tags ohne Kinder nur Platzhalter, damit Symbole und Namen untereinander
 * stehen), eingerückt nach Tiefe. Langes Drücken öffnet das Kontextmenü (Umbenennen/Verschieben/Löschen).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TagTreeRow(
    row: TagTree.Row,
    selected: Boolean,
    expanded: Boolean,
    canMove: Boolean,
    onClick: () -> Unit,
    onToggleExpanded: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp + 20.dp * row.depth),
        ) {
            if (row.hasChildren) {
                val expandLabel = stringResource(
                    if (expanded) R.string.navigationMenu_collapseSubTags else R.string.navigationMenu_expandSubTags,
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 28.dp, height = 48.dp)
                        .clickable(onClick = onToggleExpanded)
                        .semantics {
                            contentDescription = expandLabel
                        },
                ) {
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp).rotate(if (expanded) 90f else 0f),
                    )
                }
            } else {
                Spacer(Modifier.width(28.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
                    .padding(end = 20.dp, top = 14.dp, bottom = 14.dp),
            ) {
                Icon(
                    if (selected) Icons.Filled.Tag else Icons.Outlined.Tag,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    row.tag.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.navigationMenu_renameTagAction)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { menuOpen = false; onRename() },
            )
            if (canMove) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.navigationMenu_moveTag)) },
                    leadingIcon = { Icon(Icons.Outlined.Folder, contentDescription = null) },
                    onClick = { menuOpen = false; onMove() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.navigationMenu_deleteTagAction), color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = { menuOpen = false; onDelete() },
            )
        }
    }
}
