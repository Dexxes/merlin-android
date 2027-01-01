package dev.merlin.android.ui.tour

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.merlin.android.R
import dev.merlin.android.ui.reader.PosterColors
import dev.merlin.android.ui.reader.ReaderDock

/*
 * App-Tour nach der Ersteinrichtung, Gegenstück zu `OnboardingTourView.swift` (merlin-ios).
 *
 * Aufbau wie dort: eine Schrittliste ([tourSteps]), eine abgedunkelte Ebene mit
 * Spotlight-Aussparung um das gerade erklärte Element und eine Karte mit Fortschrittspunkten,
 * Zurück/Weiter und „Tour überspringen“. Vier Karten: Speichern, Navigation, Lesemenü und die
 * anderen Merlin-Apps. Die Listen-Schritte heben die echten Bedienelemente der Artikelliste hervor
 * (sie melden ihre Position per [tourAnchor]), der Lesemenü-Schritt zeigt einen Demo-Reader mit
 * Beispielartikel und Bottom-Bar, weil die Tour über der Liste liegt. Alles Weitere zum Lesen
 * erklärt die Hinweiskarte beim ersten Artikel (`ReaderHintsSheet`).
 *
 * Abweichungen von iOS, weil Android anders bedient wird: eigene Texte zu Dock und Lesemenü im
 * `android.onboarding`-Namespace von merlin-translations.
 */

/** Was hinter der Abdunkelung zu sehen ist. */
private enum class TourPhase {
    /** Die echte Artikelliste. */
    LIST,
    /** Demo-Reader mit Dock. */
    READER,
}

/** Elemente, die die Tour hervorheben kann. Die ersten beiden liefert die echte Artikelliste. */
enum class TourAnchor {
    PLUS_BUTTON,
    DOCK,
    DEMO_READER_MENU_BUTTON,
}

private data class TourStep(
    val icon: ImageVector,
    @StringRes val title: Int,
    @StringRes val body: Int,
    val phase: TourPhase,
    val anchor: TourAnchor?,
    /** Rund statt abgerundet hervorheben (Icon-Buttons der Toolbar). */
    val circularSpotlight: Boolean = false,
    /** Die anderen Merlin-Apps (Web, Browser-Erweiterungen, Thunderbird) in der Karte. */
    val showsCrossPromo: Boolean = false,
)

private val tourSteps: List<TourStep> = listOf(
    TourStep(Icons.Filled.AddCircleOutline, R.string.onboarding_step2_title, R.string.onboarding_step2_body, TourPhase.LIST, TourAnchor.PLUS_BUTTON, circularSpotlight = true),
    TourStep(Icons.Filled.Dashboard, R.string.onboarding_step3_title, R.string.android_onboarding_navigationMenu_body, TourPhase.LIST, TourAnchor.DOCK),
    TourStep(Icons.AutoMirrored.Filled.MenuOpen, R.string.onboarding_step7_title, R.string.android_onboarding_readerMenu_body, TourPhase.READER, TourAnchor.DEMO_READER_MENU_BUTTON),
    TourStep(Icons.Filled.Devices, R.string.onboarding_crossPromo_title, R.string.onboarding_crossPromo_body, TourPhase.LIST, null, showsCrossPromo = true),
)

/** Positionen der hervorhebbaren Elemente, in Root-Koordinaten. */
class TourAnchors {
    internal val rects: SnapshotStateMap<TourAnchor, Rect> = mutableStateMapOf()
}

@Composable
fun rememberTourAnchors(): TourAnchors = remember { TourAnchors() }

/** Meldet die Position dieses Elements, damit die Tour es hervorheben kann. */
fun Modifier.tourAnchor(anchors: TourAnchors, anchor: TourAnchor): Modifier =
    onGloballyPositioned { anchors.rects[anchor] = it.boundsInRoot() }

private val CardBackground = Color(0xF21C1C1E)

/**
 * Die Tour als Overlay über der Artikelliste. [onFinish] setzt das „Tour erledigt“-Flag und
 * blendet das Overlay aus.
 */
@Composable
fun OnboardingTourOverlay(
    anchors: TourAnchors,
    accentColorHex: String,
    /** Web-Oberfläche des angemeldeten Servers für den Schritt „Zusammenspiel“, null ohne Server. */
    webUrl: String?,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val steps = tourSteps
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val index = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val isLast = index == steps.lastIndex
    val accent = remember(accentColorHex) { parseHexColor(accentColorHex) }

    // System-Zurück blättert zurück, im ersten Schritt beendet es die Tour.
    BackHandler {
        if (index > 0) stepIndex = index - 1 else onFinish()
    }

    // Eigenen Ursprung merken: die Anker liegen in Root-Koordinaten.
    var origin by remember { mutableStateOf(Offset.Zero) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dimColor = Color.Black.copy(alpha = if (dark) 0.6f else 0.72f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            // Alle Berührungen abfangen, die nicht auf der Karte landen.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        val density = LocalDensity.current
        val heightPx = with(density) { maxHeight.toPx() }
        val cardMaxHeight = maxHeight * 0.7f

        // Ebene 1: Demo-Inhalt hinter der Abdunkelung (in der Listen-Phase scheint die echte Liste durch).
        when (step.phase) {
            TourPhase.LIST -> Unit
            TourPhase.READER -> DemoReader(anchors = anchors, accentColorHex = accentColorHex)
        }

        // Ebene 2: Abdunkelung mit Spotlight-Aussparung.
        val target = step.anchor?.let { anchors.rects[it] }?.translate(-origin)
        val padPx = with(density) { 8.dp.toPx() }
        val spotTarget = target?.let {
            if (step.circularSpotlight) {
                val r = maxOf(it.width, it.height) / 2 + padPx
                Rect(it.center, r)
            } else {
                it.inflate(padPx)
            }
        }
        val animatedSpot by animateRectAsState(spotTarget ?: Rect.Zero, label = "spotlight")
        val showSpot = spotTarget != null
        val cornerPx = if (step.circularSpotlight) animatedSpot.width / 2 else with(density) { 16.dp.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            if (!showSpot) {
                drawRect(dimColor)
            } else {
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(animatedSpot, CornerRadius(cornerPx)))
                }
                drawPath(path, dimColor)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f),
                    topLeft = animatedSpot.topLeft,
                    size = animatedSpot.size,
                    cornerRadius = CornerRadius(cornerPx),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // Ebene 3: Karte. Unten, außer das Hervorgehobene liegt in der unteren Hälfte
        // (bildschirmhohe Elemente zählen nicht).
        val cardOnTop = spotTarget != null &&
            spotTarget.height < heightPx * 0.6f &&
            spotTarget.center.y > heightPx / 2
        Box(
            contentAlignment = if (cardOnTop) Alignment.TopCenter else Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 20.dp),
        ) {
            TourCard(
                steps = steps,
                index = index,
                accent = accent,
                onBack = { stepIndex = index - 1 },
                onNext = { if (isLast) onFinish() else stepIndex = index + 1 },
                onSkip = onFinish,
                webUrl = webUrl,
                maxCardHeight = cardMaxHeight,
            )
        }
    }
}

@Composable
private fun TourCard(
    steps: List<TourStep>,
    index: Int,
    accent: Color,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    webUrl: String?,
    maxCardHeight: Dp,
) {
    val step = steps[index]
    val isLast = index == steps.lastIndex
    val progressLabel = stringResource(R.string.onboarding_progress, index + 1, steps.size)
    Surface(
        color = CardBackground,
        contentColor = Color.White,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 12.dp,
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 18.dp),
        ) {
            // Fortschrittspunkte
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 20.dp, bottom = 16.dp)
                    .semantics { contentDescription = progressLabel },
            ) {
                steps.indices.forEach { i ->
                    Box(
                        Modifier
                            .height(6.dp)
                            .width(if (i == index) 22.dp else 6.dp)
                            .background(Color.White.copy(alpha = if (i == index) 1f else 0.28f), CircleShape),
                    )
                }
            }

            // Inhalt scrollt, wenn er nicht passt (Querformat, große Schrift); Buttons bleiben sichtbar.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .heightIn(max = (maxCardHeight - 140.dp).coerceAtLeast(120.dp))
                    .verticalScroll(rememberScrollState()),
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tourStep",
                ) { s ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            s.icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.padding(bottom = 12.dp).size(40.dp),
                        )
                        Text(
                            stringResource(s.title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
                        )
                        Text(
                            stringResource(s.body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 24.dp),
                        )
                    }
                }
                if (step.showsCrossPromo) {
                    CrossPromoList(webUrl, accent, Modifier.padding(bottom = 24.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = index > 0,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White,
                        disabledContentColor = Color.White.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) {
                    Text(stringResource(R.string.common_back), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onNext,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = readableOn(accent)),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) {
                    Text(
                        stringResource(if (isLast) R.string.onboarding_buttons_getStarted else R.string.common_next),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (!isLast) {
                TextButton(
                    onClick = onSkip,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                ) {
                    Text(stringResource(R.string.onboarding_buttons_skip), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

// MARK: – Andere Merlin-Apps

/**
 * Store-Seiten der Erweiterungen. iOS wird hier bewusst nicht genannt (Store-Regeln zu
 * anderen Mobilplattformen). Der AMO-Link hat keine Sprache im Pfad, AMO wählt sie selbst.
 */
internal const val FIREFOX_ADDON_URL = "https://addons.mozilla.org/firefox/addon/merlin-leseliste/"
internal const val THUNDERBIRD_ADDON_URL = "https://addons.thunderbird.net/thunderbird/addon/merlin/"
internal const val EDGE_ADDON_URL =
    "https://microsoftedge.microsoft.com/addons/detail/merlin-leseliste/lmjhhgkmajnifnbjpoadmholldfafhjg"

/**
 * Die anderen Merlin-Apps, je Zeile Nutzen und Aktion. Die Web-Oberfläche öffnet sich direkt;
 * Erweiterungen installiert man am Rechner, deshalb wird ihr Store-Link geteilt statt geöffnet.
 */
@Composable
private fun CrossPromoList(webUrl: String?, accent: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.onboarding_crossPromo_shareLink)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
        if (webUrl != null) {
            CrossPromoRow(Icons.Filled.Public, stringResource(R.string.onboarding_crossPromo_web),
                stringResource(R.string.onboarding_crossPromo_webAction), accent) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        CrossPromoRow(Icons.Filled.Extension, stringResource(R.string.onboarding_crossPromo_firefox), shareTitle, accent) {
            shareLink(context, FIREFOX_ADDON_URL, shareTitle)
        }
        CrossPromoRow(Icons.Filled.Extension, stringResource(R.string.onboarding_crossPromo_edge), shareTitle, accent) {
            shareLink(context, EDGE_ADDON_URL, shareTitle)
        }
        CrossPromoRow(Icons.Filled.Email, stringResource(R.string.onboarding_crossPromo_thunderbird), shareTitle, accent) {
            shareLink(context, THUNDERBIRD_ADDON_URL, shareTitle)
        }
    }
}

internal fun shareLink(context: Context, url: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    runCatching {
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun CrossPromoRow(
    icon: ImageVector,
    text: String,
    action: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = readableOn(accent)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 32.dp),
        ) {
            Text(action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

// MARK: – Demo-Reader

/** Beispielartikel mit dem echten [ReaderDock]. Texte aus `onboarding.demo.*`. */
@Composable
private fun DemoReader(anchors: TourAnchors, accentColorHex: String) {
    val accent = remember(accentColorHex) { parseHexColor(accentColorHex).copy(alpha = 1f) }
    val onAccent = remember(accentColorHex) { parseHexColor(PosterColors.onAccentHex(accentColorHex)) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 16.dp),
        ) {
            Text(
                stringResource(R.string.onboarding_demo_sampleArticle_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                stringResource(R.string.onboarding_demo_sampleArticle_byline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                stringResource(R.string.onboarding_demo_sampleArticle_tag),
                style = MaterialTheme.typography.labelMedium,
                color = onAccent,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .background(accent, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Text(
                stringResource(R.string.onboarding_demo_sampleArticle_teaser),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                stringResource(R.string.onboarding_demo_sampleArticle_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 16.dp),
            )
        }

        // Das echte Dock, hier ohne Funktion.
        ReaderDock(
            onBack = {},
            onArchiveAndBack = {},
            openMenu = null,
            onMenuChange = {},
            accentColor = accent,
            onAccentColor = onAccent,
            moreModifier = Modifier.tourAnchor(anchors, TourAnchor.DEMO_READER_MENU_BUTTON),
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun parseHexColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFFFF3B30))

/** Schwarz oder Weiß, je nachdem, was auf [background] besser lesbar ist. */
private fun readableOn(background: Color): Color =
    if (background.luminance() > 0.5f) Color.Black else Color.White
