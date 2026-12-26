package dev.merlin.android.ui.reader

import androidx.compose.animation.core.Animatable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.merlin.android.R
import dev.merlin.android.viewmodel.ArticleReaderViewModel
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Äquivalent zu `LightboxState`/`ImageLightboxView.swift`, getriggert vom
 * `imageTap`-JS-Event im Reader ([ReaderJsBridge.onImageTap]).
 */
data class LightboxState(
    val initialIndex: Int,
    val imageURLs: List<String>,
    /** Bildunterschrift je Bild (parallel zu [imageURLs], leer = keine). */
    val captions: List<String> = emptyList(),
)

private const val PAGE_MULTIPLIER = 500

/**
 * Volle Parität zum iOS-Original: endloses horizontales Karussell
 * ([HorizontalPager] mit Index-Multiplikator statt iOS' `TabView`+Tag-Trick),
 * Pinch-Zoom/Pan/Doppeltap-Zoom pro Bild (eigene Gesten-Schleife und
 * `detectTapGestures` statt `MagnificationGesture`/`DragGesture`),
 * vertikaler Drag-to-dismiss mit Backdrop-Fade. Als [Dialog] statt eigener
 * Navigation-Route komponiert – entspricht iOS' modalem Full-Screen-Cover,
 * ohne den Reader-`NavHost` mit einer Lightbox-Route zu verkomplizieren.
 *
 * Anders als iOS' `TabViewScrollEnabler`-UIKit-Hack (View-Hierarchie-
 * Traversal, um das UIScrollView hinter der TabView zu sperren) blockiert
 * hier schlicht `HorizontalPager(userScrollEnabled = !isZoomed)` das Paging
 * während des Zooms.
 *
 * Vereinfachung ggü. iOS: die Pinch-Geste klemmt den Scale direkt auf
 * `[1, maxScale]`, statt während der Geste kurz darunter zuzulassen und erst
 * am Gestenende zurückzuschnappen (`MagnificationGesture.onEnded` im
 * Original) – visuell praktisch identisch, ohne zusätzliches
 * Gesten-Ende-Tracking.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImageLightboxScreen(
    state: LightboxState,
    onDismiss: () -> Unit,
    viewModel: ArticleReaderViewModel = hiltViewModel(),
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        LightboxContent(state = state, onDismiss = onDismiss, imageLoader = viewModel.imageLoader)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LightboxContent(state: LightboxState, onDismiss: () -> Unit, imageLoader: ImageLoader) {
    ImmersiveDialogWindow()

    val imageCount = state.imageURLs.size
    val totalPages = imageCount * PAGE_MULTIPLIER * 2
    val initialPage = remember { state.initialIndex + imageCount * PAGE_MULTIPLIER }
    val pagerState = rememberPagerState(initialPage = initialPage) { totalPages }

    // Ein Animatable statt zwei (committed/live) wie im iOS-Original – snapTo
    // während des Drags, animateTo für Zurückfedern/Dismiss-Flug.
    val dragOffsetY = remember { Animatable(0f) }
    var isZoomed by remember { mutableStateOf(false) }
    // Antippen des Bildes blendet Bildunterschrift und Zähler aus und wieder ein.
    var controlsHidden by remember { mutableStateOf(false) }
    // Seitenverhältnis (Breite/Höhe) je Bild-URL, für die Position der Unterschrift.
    val aspectRatios = remember { mutableStateMapOf<String, Float>() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    fun dismissAnimated(upward: Boolean) {
        scope.launch {
            dragOffsetY.animateTo(
                targetValue = if (upward) -2200f else 2200f,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 220f),
            )
            onDismiss()
        }
    }

    val backdropAlpha by remember {
        derivedStateOf { if (isZoomed) 1f else (1f - abs(dragOffsetY.value) / 1000f).coerceIn(0.15f, 1f) }
    }
    val contentScale by remember {
        derivedStateOf { if (isZoomed) 1f else (1f - abs(dragOffsetY.value) / 3750f).coerceIn(0.88f, 1f) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha)),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isZoomed,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = dragOffsetY.value
                    scaleX = contentScale
                    scaleY = contentScale
                }
                // Vertikaler Drag → Dismiss; blockiert während gezoomt (wie iOS' `guard !isZoomed`).
                .pointerInput(isZoomed) {
                    if (isZoomed) return@pointerInput
                    detectVerticalDragGestures(
                        onDragEnd = {
                            val offset = dragOffsetY.value
                            val far = abs(offset) > with(density) { 90.dp.toPx() }
                            if (far) {
                                dismissAnimated(upward = offset < 0)
                            } else {
                                scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 300f)) }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 300f)) }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch { dragOffsetY.snapTo(dragOffsetY.value + dragAmount) }
                    }
                },
        ) { page ->
            val imageIndex = ((page % imageCount) + imageCount) % imageCount
            ZoomableImage(
                url = state.imageURLs[imageIndex],
                imageLoader = imageLoader,
                onScaleChange = { scale -> if (page == pagerState.currentPage) isZoomed = scale > 1.05f },
                onAspectRatio = { aspectRatios[state.imageURLs[imageIndex]] = it },
                onTap = { controlsHidden = !controlsHidden },
            )
        }

        IconButton(
            onClick = { dismissAnimated(upward = false) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 16.dp),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.common_close),
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }

        val visibleIndex = ((pagerState.currentPage % imageCount) + imageCount) % imageCount
        val caption = state.captions.getOrNull(visibleIndex).orEmpty()
        AnimatedVisibility(
            visible = caption.isNotEmpty() && !controlsHidden && !isZoomed,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            LightboxCaption(
                text = caption,
                aspectRatio = aspectRatios[state.imageURLs[visibleIndex]],
                page = visibleIndex,
                modifier = Modifier.graphicsLayer {
                    alpha = backdropAlpha
                    translationY = dragOffsetY.value
                },
            )
        }

        AnimatedVisibility(
            visible = imageCount > 1 && !controlsHidden,
            enter = fadeIn(),
            exit = fadeOut(),
            // Mittig unter dem Schließen-Knopf (48 dp groß, 48 dp Abstand oben).
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 100.dp, end = 16.dp),
        ) {
            Text(
                "${visibleIndex + 1} / $imageCount",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 48.dp),
            )
        }
    }
}

/**
 * Das Dialogfenster füllt den ganzen Bildschirm und blendet Status- und Navigationsleiste aus (ein
 * Wisch vom Rand holt sie kurz zurück). Beim Schließen verschwindet das Fenster samt dieser
 * Einstellung, die Leisten des Readers bleiben also, wie sie waren.
 */
@Composable
private fun ImmersiveDialogWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {}
    }
}

/**
 * Hochformat: direkt unter dem Bild (reicht der Platz nicht, unten über dem Bild).
 * Querformat: ganz unten, zentriert.
 */
@Composable
private fun LightboxCaption(
    text: String,
    aspectRatio: Float?,
    page: Int,
    modifier: Modifier = Modifier,
) {
    // Lange Bildunterschriften sind gekürzt; Antippen zeigt sie ganz.
    var expanded by remember(page) { mutableStateOf(false) }
    var height by remember { mutableStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        if (!landscape && aspectRatio == null) return@BoxWithConstraints
        val screenWidth = constraints.maxWidth.toFloat()
        val screenHeight = constraints.maxHeight.toFloat()
        // Wie `LightboxCaption.textTop` in iOS, nur ohne Platz für den Live-Text-Knopf.
        val textTop = with(LocalDensity.current) {
            if (landscape) {
                maxOf(0f, screenHeight - height - 16.dp.toPx())
            } else {
                // Unterkante des mittig eingepassten Bildes, aber noch ganz auf dem Bildschirm.
                val imageHeight = minOf(screenHeight, screenWidth / aspectRatio!!)
                val below = (screenHeight + imageHeight) / 2 + 12.dp.toPx()
                val lowest = screenHeight - 24.dp.toPx() - height
                maxOf(0f, minOf(below, lowest))
            }
        }

        // Verlauf von knapp über der Textoberkante bis zur Unterkante.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val start = maxOf(0f, textTop - 24.dp.toPx())
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            startY = start,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, start),
                        size = Size(size.width, size.height - start),
                    )
                },
        )

        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.bodySmall.copy(
                shadow = Shadow(color = Color.Black.copy(alpha = 0.8f), blurRadius = 4f),
            ),
            textAlign = if (landscape) TextAlign.Center else TextAlign.Start,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .offset { IntOffset(0, textTop.toInt()) }
                .fillMaxWidth()
                .onSizeChanged { height = it.height }
                .clickable { expanded = !expanded }
                .padding(horizontal = if (landscape) 100.dp else 24.dp),
        )
    }
}

/** Äquivalent zu `ZoomableImageView` (iOS): Pinch-Zoom, Pan (nur gezoomt), Doppeltap-Zoom. */
@Composable
private fun ZoomableImage(
    url: String,
    imageLoader: ImageLoader,
    onScaleChange: (Float) -> Unit,
    onAspectRatio: (Float) -> Unit,
    onTap: () -> Unit,
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val maxScale = 5f
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var aspectRatio by remember { mutableStateOf(0f) }

    // Das vergrößerte Bild bleibt bildschirmfüllend: seine Kanten lassen sich höchstens bis an
    // den Rand ziehen, kleinere Seiten bleiben mittig.
    fun clamped(value: Offset, atScale: Float): Offset {
        if (aspectRatio <= 0f || boxSize == IntSize.Zero) return Offset.Zero
        val width = minOf(boxSize.width.toFloat(), boxSize.height * aspectRatio)
        val height = width / aspectRatio
        val maxX = maxOf(0f, (width * atScale - boxSize.width) / 2)
        val maxY = maxOf(0f, (height * atScale - boxSize.height) / 2)
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            // Eigene Schleife statt `detectTransformGestures`: das verbraucht auch das Wischen mit
            // einem Finger und nahm es damit dem Pager weg. Hier wird nur bei zwei Fingern oder
            // gezoomtem Bild verbraucht.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = Offset.Zero
                    var transforming = false
                    do {
                        val event = awaitPointerEvent()
                        val pinching = event.changes.count { it.pressed } > 1
                        if (pinching || scale > 1.05f) {
                            val pan = event.calculatePan()
                            moved += pan
                            // Erst ab etwas Bewegung, damit (Doppel-)Tippen gezoomt weiter geht.
                            if (pinching || moved.getDistance() > viewConfiguration.touchSlop) transforming = true
                            if (transforming) {
                                val newScale = (scale * event.calculateZoom()).coerceIn(1f, maxScale)
                                scale = newScale
                                offset = if (newScale > 1.05f) clamped(offset + pan, newScale) else Offset.Zero
                                onScaleChange(newScale)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        scale = if (scale > 1.05f) 1f else 2.5f
                        offset = Offset.Zero
                        onScaleChange(scale)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(url).build(),
            imageLoader = imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { result ->
                val size = result.painter.intrinsicSize
                if (size.width > 0f && size.height > 0f) {
                    aspectRatio = size.width / size.height
                    onAspectRatio(aspectRatio)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
