package dev.merlin.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.merlin.android.R
import dev.merlin.android.ui.tour.EDGE_ADDON_URL
import dev.merlin.android.ui.tour.FIREFOX_ADDON_URL
import dev.merlin.android.ui.tour.THUNDERBIRD_ADDON_URL
import dev.merlin.android.ui.tour.shareLink

/**
 * „Merlin-Apps und Erweiterungen“ aus dem Zahnrad-Menü der Artikelliste. Die Web-Oberfläche
 * öffnet sich, Erweiterungen installiert man am Rechner, deshalb wird ihr Store-Link geteilt.
 * Die Zeilen heißen nach der Plattform, Eigennamen werden nicht übersetzt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerlinAppsSheet(webUrl: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val shareTitle = stringResource(R.string.onboarding_crossPromo_shareLink)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.settings_apps_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            webUrl?.let { url ->
                AppRow(Icons.Filled.Public, "Web", Icons.AutoMirrored.Filled.OpenInNew,
                    stringResource(R.string.onboarding_crossPromo_webAction)) {
                    runCatching { uriHandler.openUri(url) }
                }
            }
            listOf(
                Triple(Icons.Filled.Extension, "Firefox", FIREFOX_ADDON_URL),
                Triple(Icons.Filled.Extension, "Edge", EDGE_ADDON_URL),
                Triple(Icons.Filled.Email, "Thunderbird", THUNDERBIRD_ADDON_URL),
            ).forEach { (icon, name, url) ->
                AppRow(icon, name, Icons.Filled.Share, shareTitle) { shareLink(context, url, shareTitle) }
            }
            Text(
                stringResource(R.string.settings_apps_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun AppRow(icon: ImageVector, name: String, actionIcon: ImageVector, action: String, onClick: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClickLabel = action, onClick = onClick),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(name) },
        trailingContent = { Icon(actionIcon, contentDescription = null) },
    )
}
