package dev.merlin.android.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ButtonDefaults
import dev.merlin.android.R

/**
 * Einmalige Karte beim ersten Öffnen eines Text-Artikels: was man mit ihm machen kann.
 * [showQuote] folgt der Einstellung „Zitat-Tafel“, [hasComments] dem Backend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderHintsSheet(
    showQuote: Boolean,
    hasComments: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
            // Zeilen scrollen (große Schrift, Querformat), der Knopf bleibt sichtbar.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.firstRun_readerHints_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
                )
                HintRow(
                    Icons.Filled.BorderColor,
                    R.string.firstRun_readerHints_highlightTitle,
                    R.string.firstRun_readerHints_highlightBody,
                )
                HintRow(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    R.string.firstRun_readerHints_ttsTitle,
                    R.string.firstRun_readerHints_ttsBody,
                )
                if (showQuote) {
                    HintRow(
                        Icons.Filled.FormatQuote,
                        R.string.firstRun_readerHints_quoteTitle,
                        R.string.firstRun_readerHints_quoteBody,
                    )
                }
                HintRow(
                    Icons.Filled.Public,
                    if (hasComments) {
                        R.string.firstRun_readerHints_shareTitle
                    } else {
                        R.string.firstRun_readerHints_shareTitleNoComments
                    },
                    if (hasComments) {
                        R.string.firstRun_readerHints_shareBody
                    } else {
                        R.string.firstRun_readerHints_shareBodyNoComments
                    },
                )
            }
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = onAccentColor),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.firstRun_readerHints_gotIt), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HintRow(icon: ImageVector, title: Int, body: Int) {
    // Für TalkBack eine Zeile als ein Element.
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 10.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(top = 2.dp).size(24.dp))
        Column(Modifier.padding(start = 16.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
