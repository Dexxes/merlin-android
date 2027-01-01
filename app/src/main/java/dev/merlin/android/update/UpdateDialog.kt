package dev.merlin.android.update

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.merlin.android.R

/**
 * Dialog für gefundenes Update, Download und Installation. „Keine Updates“ und eine
 * fehlgeschlagene Prüfung stehen dagegen nur in den Einstellungen, wo sie ausgelöst wurden.
 */
@Composable
fun UpdateDialog(updater: AppUpdater) {
    val state by updater.state.collectAsState()
    val context = LocalContext.current
    val current = state
    val title = R.string.android_update_availableTitle
    val message: String
    var confirm: Pair<Int, () -> Unit>? = null
    when (current) {
        is UpdateState.Available -> {
            message = stringResource(
                R.string.android_update_availableMessage,
                current.update.version,
                Formatter.formatShortFileSize(context, current.update.size),
            )
            confirm = R.string.android_update_installButton to { updater.download(current.update) }
        }
        is UpdateState.Downloading -> message = stringResource(R.string.android_update_downloading, current.update.version)
        is UpdateState.Ready -> {
            message = if (current.needsPermission) {
                stringResource(R.string.android_update_permissionMessage)
            } else {
                stringResource(
                    R.string.android_update_availableMessage,
                    current.update.version,
                    Formatter.formatShortFileSize(context, current.update.size),
                )
            }
            confirm = R.string.android_update_installButton to { updater.install() }
        }
        UpdateState.DownloadFailed -> message = stringResource(R.string.android_update_downloadFailed)
        UpdateState.InstallFailed -> message = stringResource(R.string.android_update_installFailed)
        else -> return
    }

    AlertDialog(
        // Ein Tipp daneben soll den Download nicht abbrechen.
        onDismissRequest = { if (current !is UpdateState.Downloading) updater.dismiss() },
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message)
                if (current is UpdateState.Downloading) {
                    LinearProgressIndicator(progress = { current.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            confirm?.let { (label, action) -> TextButton(onClick = action) { Text(stringResource(label)) } }
        },
        dismissButton = {
            TextButton(onClick = { updater.dismiss() }) {
                Text(
                    stringResource(
                        if (current is UpdateState.Available) R.string.android_update_laterButton else R.string.common_cancel,
                    ),
                )
            }
        },
    )
}
