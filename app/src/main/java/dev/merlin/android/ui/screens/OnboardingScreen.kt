package dev.merlin.android.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.R
import dev.merlin.android.data.FirstRunStore
import dev.merlin.android.ui.components.LoginWebViewDialog
import dev.merlin.android.ui.firstrun.FirstRunButton
import dev.merlin.android.ui.firstrun.FirstRunPage
import dev.merlin.android.ui.firstrun.FirstRunTitle
import dev.merlin.android.viewmodel.OnboardingViewModel

private const val SETUP_HELP_URL = "https://github.com/Dexxes/merlin-server/blob/main/INSTALLATION.md"
private const val DEFAULT_ACCENT = "#FF3B30"

/**
 * Willkommen und Anmelden. Der Login selbst läuft – wie auf iOS – in einer
 * App-eigenen WebView im Vollbild ([LoginWebViewDialog]) über Nextclouds Login Flow v2 –
 * Merlin bekommt App-Passwort/Username erst über das Polling-Ergebnis zurück, sieht das Nextcloud-Passwort also nie direkt.
 *
 * [embedded]: im Teilen-Fenster gibt es nur die Anmeldung, ohne Willkommen.
 */
@Composable
fun OnboardingScreen(
    onLoginSuccess: () -> Unit,
    embedded: Boolean = false,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val step by viewModel.firstRunStep.collectAsState()
    val loginUrl by viewModel.loginUrl.collectAsState()
    val loginSuccess by viewModel.loginSuccess.collectAsState()

    // Sobald der Server eine Login-URL liefert, die Login-Seite im Vollbild öffnen –
    // das eigentliche Anmelden (Passworteingabe, 2FA) übernimmt Nextcloud selbst.
    // Verschwindet automatisch, wenn das Polling erfolgreich war oder abgebrochen wurde.
    loginUrl?.let { url ->
        LoginWebViewDialog(url = url, session = viewModel.webSession, onCancel = { viewModel.cancelLogin() })
    }

    LaunchedEffect(loginSuccess) {
        if (loginSuccess) onLoginSuccess()
    }

    if (!embedded && step == FirstRunStore.Step.WELCOME) {
        WelcomePage(onLogin = viewModel::showConnect)
    } else {
        // „Zurück“ nur, wenn man von der Willkommensseite kommt (nicht nach dem Abmelden).
        val onBack = if (!embedded && step == FirstRunStore.Step.CONNECT) viewModel::showWelcome else null
        ConnectPage(viewModel, embedded, onBack)
    }
}

@Composable
private fun WelcomePage(onLogin: () -> Unit) {
    val context = LocalContext.current
    // Wenig Höhe (Querformat): der Serverhinweis scrollt mit, damit unten Platz bleibt.
    val compact = LocalConfiguration.current.screenHeightDp < 480
    val serverNote: @Composable () -> Unit = {
        Text(
            stringResource(R.string.firstRun_welcome_serverNote),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
    }
    FirstRunPage(
        accentHex = DEFAULT_ACCENT,
        bottom = {
            if (!compact) serverNote()
            FirstRunButton(stringResource(R.string.firstRun_welcome_login), onLogin)
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, SETUP_HELP_URL.toUri())) }
            }) {
                Text(stringResource(R.string.firstRun_welcome_setupHelp))
            }
        },
    ) {
        Spacer(Modifier.height(if (compact) 0.dp else 64.dp))
        Image(
            bitmap = ImageBitmap.imageResource(R.drawable.merlin_logo),
            contentDescription = null,
            modifier = Modifier.size(if (compact) 72.dp else 128.dp).align(Alignment.CenterHorizontally),
        )
        FirstRunTitle(
            stringResource(R.string.firstRun_welcome_title),
            Modifier.padding(top = 24.dp).align(Alignment.CenterHorizontally),
        )
        Text(
            stringResource(R.string.firstRun_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        if (compact) {
            Spacer(Modifier.height(16.dp))
            serverNote()
        }
    }
}

@Composable
private fun ConnectPage(viewModel: OnboardingViewModel, embedded: Boolean, onBack: (() -> Unit)?) {
    val serverUrl by viewModel.serverUrl.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    BackHandler(enabled = onBack != null) { onBack?.invoke() }

    val topBar: (@Composable RowScope.() -> Unit)? = if (onBack == null) {
        null
    } else {
        {
            TextButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.common_back), modifier = Modifier.padding(start = 4.dp))
            }
        }
    }

    FirstRunPage(
        accentHex = DEFAULT_ACCENT,
        fillHeight = !embedded,
        topBar = topBar,
        bottom = {
            if (isLoading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(R.string.settings_account_waitingForBrowser),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                TextButton(onClick = viewModel::cancelLogin) { Text(stringResource(R.string.common_cancel)) }
            } else {
                FirstRunButton(
                    stringResource(R.string.common_login),
                    viewModel::startLogin,
                    enabled = serverUrl.isNotBlank() && serverUrl.trim() != "https://",
                )
            }
            Text(
                stringResource(R.string.firstRun_connect_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
    ) {
        FirstRunTitle(stringResource(R.string.firstRun_connect_title))
        Text(
            stringResource(R.string.firstRun_connect_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
        OutlinedTextField(
            value = serverUrl,
            onValueChange = viewModel::setServerUrl,
            label = { Text(stringResource(R.string.firstRun_connect_urlLabel)) },
            singleLine = true,
            isError = error != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { viewModel.startLogin() }),
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
        error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
