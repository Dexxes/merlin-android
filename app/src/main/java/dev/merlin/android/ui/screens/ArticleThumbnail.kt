package dev.merlin.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.merlin.android.R

private const val FADE_IN_MILLIS = 350

/**
 * Äquivalent zu `CachedAsyncImage`/`NoImageView.swift` aus dem iOS-Original.
 * Anders als dort gibt es hier kein eigenes Disk-Cache-Lookup vor dem Laden –
 * Coils [ImageLoader] (mit `RefererInterceptor`, siehe `ImageModule`) übernimmt
 * Cache-First-Verhalten transparent: ein bereits gecachtes Bild wird ohne
 * Netzwerk-Request aus dem Disk-Cache angezeigt. Bei `null`/leerem [imageUrl]
 * oder Ladefehler erscheint – 1:1 wie `NoImageView.swift` – das transparente
 * Merlin-Logo (`R.drawable.no_img`, 1:1-Kopie von `no-img.png`) auf einem
 * Hintergrund in der vom Nutzer im Erscheinungsbild-Menü gewählten Akzentfarbe
 * ([accentColorHex], aus `PreferencesStore`), damit es in Light- und Darkmode
 * gleich aussieht.
 */
@Composable
fun ArticleThumbnail(
    imageUrl: String?,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    accentColorHex: String = "#FF3B30",
    /** Eckenradius; 0 für das Hero-Bild der Karte, die selbst schon abgerundet ist. */
    cornerRadius: androidx.compose.ui.unit.Dp = 8.dp,
    /** PDF-Artikel haben nie ein Titelbild: der Platzhalter zeigt dann "PDF" statt des Logos. */
    isPdf: Boolean = false,
    /** Bild sanft einblenden (Kartenansicht). Coil überspringt das bei Treffern im Speicher-Cache. */
    crossfade: Boolean = false,
) {
    var loadFailed by remember(imageUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (!imageUrl.isNullOrEmpty() && !loadFailed) {
            val context = LocalContext.current
            val request = remember(context, imageUrl, crossfade) {
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(if (crossfade) FADE_IN_MILLIS else 0)
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val accentColor = remember(accentColorHex) {
                runCatching { Color(android.graphics.Color.parseColor(accentColorHex)) }
                    .getOrDefault(Color(0xFFFF3B30))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(accentColor),
                contentAlignment = Alignment.Center,
            ) {
                if (isPdf) {
                    Text(
                        text = stringResource(R.string.articleReader_pdf_badge),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    androidx.compose.foundation.Image(
                        painter = painterResource(id = R.drawable.no_img),
                        contentDescription = contentDescription ?: stringResource(R.string.android_articleList_noThumbnail),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
