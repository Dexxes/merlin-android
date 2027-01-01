package dev.merlin.android.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.content.pm.ApplicationInfo
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.merlin.android.BuildConfig
import dev.merlin.android.R

/**
 * Port von `SafariLoginView` + `.fullScreenCover` aus `SettingsView.swift`:
 * Die Login-Seite von Nextclouds Login Flow v2 läuft in einer App-eigenen [WebView]
 * im Vollbild statt in Custom Tabs/im System-Browser.
 *
 * Die WebView selbst gehört der [LoginWebSession] im ViewModel und übersteht so eine Drehung
 * ohne Neuladen.
 *
 * "Abbrechen" in der Leiste beendet den Login Flow ([onCancel]); geschlossen wird der
 * Dialog vom Aufrufer, sobald `loginUrl` wieder `null` ist (Erfolg oder Abbruch).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginWebViewDialog(
    url: String,
    session: LoginWebSession,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.common_login)) },
                    navigationIcon = {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
                    },
                )
            },
        ) { padding ->
            key(url) {
                AndroidView(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                    factory = { context -> session.obtain(context, url) },
                    onRelease = { session.release(it) },
                )
            }
        }
    }
}

/**
 * Hält die WebView eines Login-Vorgangs über Konfigurationswechsel hinweg. Sie hängt an einem
 * [MutableContextWrapper], damit keine zerstörte Activity festgehalten wird.
 *
 * Wie auf iOS (`WKWebsiteDataStore.nonPersistent()`) startet jeder Login ohne
 * Cookies/Web-Storage aus früheren Sitzungen, damit keine alte Nextcloud-Session
 * oder ein abgelaufener Flow-Zustand die Login-Maske verhindert und beim
 * nächsten Login ein anderer Nutzer gewählt werden kann.
 */
class LoginWebSession(private val appContext: Context) {
    private var webView: WebView? = null
    private var url: String? = null

    fun obtain(context: Context, url: String): WebView {
        webView?.takeIf { this.url == url }?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            (existing.context as MutableContextWrapper).baseContext = context
            return existing
        }
        destroy()
        clearLoginWebSession()
        // In Debug-Builds (debuggable) per USB unter chrome://inspect sichtbar machen,
        // um die Login-Seite am PC untersuchen zu können. Release-Builds bleiben zu.
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (BuildConfig.DEBUG || debuggable) WebView.setWebContentsDebuggingEnabled(true)
        @SuppressLint("SetJavaScriptEnabled")
        val created = WebView(MutableContextWrapper(context)).apply {
            // Nextclouds Login-Seite ist eine JS-App – ohne JS/DOM-Storage bleibt sie leer.
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Alle Navigationen (Login, 2FA, SSO-Redirects, "Zugriff gewähren")
            // bleiben in dieser WebView statt in einen externen Browser zu springen.
            webViewClient = WebViewClient()
            loadUrl(url)
        }
        webView = created
        this.url = url
        return created
    }

    /** Die Ansicht verschwindet (z. B. Drehung): WebView behalten, Activity loslassen. */
    fun release(view: WebView) {
        (view.context as? MutableContextWrapper)?.baseContext = appContext
    }

    /** Login beendet oder abgebrochen. */
    fun destroy() {
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        webView = null
        url = null
    }
}

/**
 * Löscht Cookies und Web-Storage der App-eigenen WebViews – Äquivalent zu
 * `WKWebsiteDataStore.default().removeData(...)` in iOS' `logout()`.
 * Betrifft nur die WebViews dieser App, nicht den System-Browser.
 */
fun clearLoginWebSession() {
    CookieManager.getInstance().apply {
        removeAllCookies(null)
        flush()
    }
    WebStorage.getInstance().deleteAllData()
}
