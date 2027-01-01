package dev.merlin.android.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.merlin.android.BuildConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Daten für `assets/leaflet/stats-map.js`. */
@Serializable
data class StatsMapData(val spots: List<Spot>, val named: List<Named>) {
    @Serializable
    data class Spot(val lat: Double, val lon: Double, val total: Int, val title: String, val detail: String)

    @Serializable
    data class Named(val lat: Double, val lon: Double, val radius: Int, val name: String)
}

/** Alles liegt in den Assets; aus dem Netz kommen nur die Kacheln. */
private fun mapHtml(context: Context, data: StatsMapData): String {
    fun asset(name: String) = context.assets.open("leaflet/$name").bufferedReader().use { it.readText() }
    // "<" maskieren, damit kein Ortsname das Script-Element beenden kann.
    val json = Json.encodeToString(data).replace("<", "\\u003c")
    return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no\">" +
        "<style>${asset("leaflet.css")} html,body,#map{height:100%;margin:0}</style></head><body><div id=\"map\"></div>" +
        "<script>${asset("leaflet-src.js")}</script><script>${asset("stats-map.js")}</script>" +
        "<script>drawStatsMap($json)</script></body></html>"
}

/**
 * OpenStreetMap-Karte mit Leaflet in einer WebView. Die Kacheln verlangen eine eigene Kennung und
 * keinen Referer (ohne Basis-URL sendet die WebView keinen).
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun StatsMap(data: StatsMapData) {
    val context = LocalContext.current
    val html = remember(data) { mapHtml(context, data) }
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(320.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.userAgentString =
                    "Merlin-Android/${BuildConfig.VERSION_NAME} (+https://github.com/Dexxes/merlin-android)"
                webViewClient = object : WebViewClient() {
                    // Der Link auf openstreetmap.org/copyright öffnet im Browser.
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                        return true
                    }
                }
                // Sonst scrollt beim Verschieben der Karte die Seite mit.
                setOnTouchListener { view, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) view.parent.requestDisallowInterceptTouchEvent(true)
                    false
                }
            }
        },
        update = { view ->
            if (view.tag != html) {
                view.tag = html
                view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() },
    )
}
