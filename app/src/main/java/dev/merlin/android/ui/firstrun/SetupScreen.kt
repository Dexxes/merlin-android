package dev.merlin.android.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.R
import dev.merlin.android.ui.genios.GeniosLibraryPickerDialog
import dev.merlin.android.ui.reader.ACCENT_COLORS
import dev.merlin.android.ui.screens.RetentionChoice
import dev.merlin.android.viewmodel.GeniosViewModel
import dev.merlin.android.viewmodel.SetupViewModel

/** Schritt „Kurz einrichten“ nach dem Anmelden: Akzentfarbe, Bibliotheksausweis, Löschfrist. */
@Composable
fun SetupScreen(
    viewModel: SetupViewModel = hiltViewModel(),
    geniosViewModel: GeniosViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val libraries by geniosViewModel.libraries.collectAsState()
    val selectedIds by geniosViewModel.selectedIds.collectAsState()
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showRetention by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.load()
        geniosViewModel.refresh()
    }

    FirstRunPage(
        accentHex = state.accentColorHex,
        topBar = {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = viewModel::skip, enabled = !state.isSaving) {
                Text(stringResource(R.string.firstRun_setup_skip))
            }
        },
        bottom = if (!state.isLoaded) {
            null
        } else {
            {
                FirstRunButton(
                    stringResource(R.string.common_next),
                    onClick = {
                        // Wie bisher in der Tour: Die Web-Oberfläche fragt dann nicht mehr nach dem Ausweis.
                        if (libraries.isNotEmpty()) geniosViewModel.markAsked()
                        viewModel.save()
                    },
                    busy = state.isSaving,
                )
            }
        },
    ) {
        if (!state.isLoaded) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(top = 64.dp))
            return@FirstRunPage
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            val green = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF30D158) else Color(0xFF1E8E3E)
            Icon(Icons.Filled.Check, contentDescription = null, tint = green, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.firstRun_setup_loggedIn),
                color = green,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        FirstRunTitle(stringResource(R.string.firstRun_setup_title), Modifier.padding(top = 4.dp, bottom = 16.dp))

        SetupCard(stringResource(R.string.articleReader_appearance_accentColor)) {
            AccentColorDots(state.accentColorHex, viewModel::setAccentColor)
        }

        if (libraries.isNotEmpty()) {
            SetupCard(stringResource(R.string.firstRun_setup_libraryTitle)) {
                SetupText(stringResource(R.string.genios_hint))
                libraries.filter { it.id in selectedIds }.forEach {
                    Text(it.name, style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { showPicker = true }) {
                    Text(stringResource(R.string.onboarding_genios_choose))
                }
            }
        }

        state.retention?.let { retention ->
            // Eine neue Wahl wirkt höchstens bis zum Admin-Maximum, `0` = so lange wie erlaubt.
            fun effective(chosen: Int?, current: Int, max: Int) = when {
                chosen == null -> current
                chosen == 0 -> max
                max == 0 -> chosen
                else -> minOf(chosen, max)
            }
            val days = effective(state.newDays, retention.effectiveDays, retention.maxDays)
            val favoritesDays = effective(
                state.newFavoritesDays, retention.favoritesEffectiveDays, retention.favoritesMaxDays,
            )
            SetupCard(stringResource(R.string.firstRun_setup_retentionTitle)) {
                SetupText(
                    if (days > 0) {
                        pluralStringResource(R.plurals.onboarding_retention_articles, days, days)
                    } else {
                        stringResource(R.string.onboarding_retention_articlesKept)
                    },
                )
                SetupText(
                    if (favoritesDays > 0) {
                        pluralStringResource(R.plurals.onboarding_retention_favorites, favoritesDays, favoritesDays)
                    } else {
                        stringResource(R.string.onboarding_retention_favoritesKept)
                    },
                )
                if (showRetention) {
                    RetentionChoice(
                        R.string.settings_retention_articlesLabel,
                        state.newDays ?: retention.days,
                        retention.maxDays,
                    ) { viewModel.setRetentionDays(favorites = false, days = it) }
                    RetentionChoice(
                        R.string.settings_retention_favoritesLabel,
                        state.newFavoritesDays ?: retention.favoritesDays,
                        retention.favoritesMaxDays,
                    ) { viewModel.setRetentionDays(favorites = true, days = it) }
                } else {
                    TextButton(onClick = { showRetention = true }) {
                        Text(stringResource(R.string.firstRun_setup_retentionChange))
                    }
                }
            }
        }

        if (state.saveFailed) {
            Text(
                stringResource(R.string.settings_retention_saveFailed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    if (showPicker) GeniosLibraryPickerDialog(geniosViewModel, onDismiss = { showPicker = false })
}

@Composable
private fun SetupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun SetupText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentColorDots(selectedHex: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ACCENT_COLORS.forEachIndexed { index, hex ->
            val isSelected = hex.equals(selectedHex, ignoreCase = true)
            val color = Color(hex.toColorInt())
            val label = accentColorName(hex)
                ?: "${stringResource(R.string.articleReader_appearance_accentColor)} ${index + 1}"
            // 48 dp Tippfläche um den Farbpunkt.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(role = Role.RadioButton) { onPick(hex) }
                    .semantics {
                        selected = isSelected
                        contentDescription = label
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .background(color, CircleShape)
                        .border(if (isSelected) 3.dp else 0.dp, if (isSelected) MaterialTheme.colorScheme.onSurface else color, CircleShape),
                ) {
                    if (isSelected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Name zu einer Farbe aus [ACCENT_COLORS]; `null` für unbekannte Farben. */
@Composable
private fun accentColorName(hex: String): String? = when (hex) {
    "#FF3B30" -> stringResource(R.string.articleReader_quote_color_red)
    "#FF9500" -> stringResource(R.string.articleReader_pdf_highlight_orange)
    "#FFCC00" -> stringResource(R.string.articleReader_quote_color_amber)
    "#34C759" -> stringResource(R.string.articleReader_quote_color_green)
    "#007AFF" -> stringResource(R.string.articleReader_quote_color_blue)
    "#AF52DE" -> stringResource(R.string.articleReader_quote_color_violet)
    "#5856D6" -> stringResource(R.string.firstRun_setup_colorIndigo)
    else -> null
}
