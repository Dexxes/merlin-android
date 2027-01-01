package dev.merlin.android.ui.firstrun

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import dev.merlin.android.R
import dev.merlin.android.ui.reader.PosterColors

/**
 * Gerüst der Seiten der Ersteinrichtung: optionale Kopfzeile, scrollender Inhalt (große Schrift,
 * Querformat) und darunter fest der Hauptknopf. Knöpfe tragen die Akzentfarbe [accentHex].
 *
 * [fillHeight] ist `false` im Teilen-Fenster, dessen Sheet nur so hoch wie nötig ist.
 */
@Composable
fun FirstRunPage(
    accentHex: String,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = true,
    topBar: (@Composable RowScope.() -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = remember(accentHex) {
        runCatching { Color(accentHex.toColorInt()) }.getOrDefault(Color(0xFFFF3B30))
    }
    val onAccent = remember(accentHex) {
        runCatching { Color(PosterColors.onAccentHex(accentHex).toColorInt()) }.getOrDefault(Color.White)
    }
    MaterialTheme(colorScheme = scheme.copy(primary = accent, onPrimary = onAccent)) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = modifier
                .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .background(if (fillHeight) scheme.background else Color.Transparent),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()),
            ) {
                if (topBar != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        content = topBar,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = fillHeight)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    content = content,
                )
                if (bottom != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
                        content = bottom,
                    )
                }
            }
        }
    }
}

/** Seitenüberschrift, für TalkBack als solche ausgezeichnet. */
@Composable
fun FirstRunTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.semantics { heading() },
    )
}

/** Hauptknopf über die ganze Breite; [busy] ersetzt die Beschriftung durch einen Ladekreis. */
@Composable
fun FirstRunButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(text, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Angedeutetes Teilen-Menü mit Merlin darin; reine Illustration, der Text daneben erklärt es. */
@Composable
fun ShareIllustration(modifier: Modifier = Modifier) {
    val tile = RoundedCornerShape(12.dp)
    val placeholder = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val merlin = stringResource(R.string.app_name)
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .clearAndSetSemantics {},
    ) {
        Box(Modifier.size(48.dp).background(placeholder, tile))
        Box(Modifier.size(48.dp).background(placeholder, tile))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                bitmap = ImageBitmap.imageResource(R.drawable.merlin_logo),
                contentDescription = null,
                modifier = Modifier
                    .size(48.dp)
                    .border(2.dp, MaterialTheme.colorScheme.primary, tile)
                    .padding(4.dp),
            )
            Text(
                merlin,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.size(48.dp).background(placeholder, tile))
    }
}
