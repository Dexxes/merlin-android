package dev.merlin.android.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import dev.merlin.android.R

/**
 * Frage beim ersten Download, wie lange das Audio bleiben soll (0 = bis zum
 * Archivieren), bzw. nur die Eingabe einer eigenen Anzahl von Tagen
 * ([customOnly], Einstellungen).
 */
@Composable
internal fun AudioRetentionDialog(
    onChoose: (Int) -> Unit,
    onDismiss: () -> Unit,
    customOnly: Boolean = false,
) {
    var custom by rememberSaveable { mutableStateOf(customOnly) }
    var input by rememberSaveable { mutableStateOf("") }

    if (custom) {
        val days = input.toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.tts_offline_customTitle)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { value -> input = value.filter(Char::isDigit).take(4) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(enabled = days != null, onClick = { days?.let { onChoose(it.coerceAtMost(3650)) } }) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.tts_offline_askTitle)) },
            text = {
                Column {
                    Text(stringResource(R.string.tts_offline_askMessage))
                    TextButton(onClick = { onChoose(0) }) { Text(stringResource(R.string.tts_offline_untilArchived)) }
                    TextButton(onClick = { onChoose(7) }) { Text(pluralStringResource(R.plurals.tts_offline_days, 7, 7)) }
                    TextButton(onClick = { custom = true }) { Text(stringResource(R.string.tts_offline_custom)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
