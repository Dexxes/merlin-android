package dev.merlin.android.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.R
import dev.merlin.android.models.QuickReminder
import dev.merlin.android.models.ReminderTimes
import dev.merlin.android.models.quickReminderChoices
import dev.merlin.android.ui.components.ReminderChips
import dev.merlin.android.ui.components.ReminderDatePickerDialog
import dev.merlin.android.ui.components.ReminderSyncHint
import dev.merlin.android.ui.components.ReminderTimePickerDialog
import dev.merlin.android.ui.components.combineTimeKeepDate
import dev.merlin.android.ui.components.formatReminderDate
import dev.merlin.android.ui.components.formatReminderTime
import dev.merlin.android.ui.components.rememberReminderPermissionGate
import dev.merlin.android.viewmodel.ArticleReaderViewModel
import java.util.Calendar

/**
 * Äquivalent zu `ReminderSheet.swift`. iOS nutzt einen kombinierten grafischen
 * `DatePicker` (`.graphical`, Datum+Uhrzeit in einer Ansicht) – dafür gibt es
 * in Compose keinen Standardbaustein, daher zwei separate Material3-Dialoge
 * (`DatePickerDialog` + `TimePicker`-`AlertDialog`), die nacheinander
 * geöffnet werden, ähnlich wie native Android-Datum/Uhrzeit-Eingaben sonst
 * üblich sind.
 *
 * `isSaving` wird hier lokal gehalten statt im ViewModel (anders als z. B.
 * `ArticlesViewModel`), weil dieser Zustand rein UI-seitig ist: er existiert
 * nur, um den Speichern-Button zu sperren und das Sheet nach Abschluss zu
 * schließen – das ViewModel selbst bleibt fire-and-forget wie im
 * iOS-Original (`Task { ... }` in `scheduleReminder()`/`cancelReminder()`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSheet(
    onDismiss: () -> Unit,
    viewModel: ArticleReaderViewModel = hiltViewModel(),
) {
    val currentReminder by viewModel.currentReminder.collectAsState()
    val reminderError by viewModel.reminderError.collectAsState()
    val sheetState = rememberModalBottomSheetState()

    // Pre-Fill mit vorhandenem Reminder-Zeitpunkt (Äquivalent zu `.onAppear` im
    // iOS-Original) – `remember` ohne Key erfasst absichtlich nur den Wert bei
    // erster Komposition des Sheets, nicht spätere Änderungen von `currentReminder`.
    var selectedMillis by remember { mutableStateOf(currentReminder?.triggerAt ?: defaultReminderMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf<QuickReminder?>(null) }
    val times by viewModel.preferencesStore.reminderTimes.collectAsState(initial = ReminderTimes())
    val synced by viewModel.preferencesStore.remindersSynced.collectAsState(initial = false)
    val permissionGate = rememberReminderPermissionGate()

    // Reagiert auf das Ergebnis von scheduleReminder(): Erfolg → Sheet schließen
    // (wie `dismiss()` nach erfolgreichem `try` im Original), Fehler → Anzeige bleibt offen.
    LaunchedEffect(currentReminder, reminderError) {
        if (isSaving) {
            isSaving = false
            if (reminderError == null) onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.clearReminderError() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                stringResource(if (currentReminder == null) R.string.reminders_sheet_titleSet else R.string.reminders_sheet_titleEdit),
                style = MaterialTheme.typography.titleMedium,
            )

            ReminderChips(
                choices = quickReminderChoices(times),
                selected = quick,
                customSelected = false,
                onQuick = { kind, millis -> quick = kind; selectedMillis = millis },
                onCustom = { quick = null; showDatePicker = true },
                modifier = Modifier.padding(top = 12.dp),
            )

            Text(
                stringResource(R.string.reminders_sheet_dateTimeLabel),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showDatePicker = true }, enabled = !isSaving) {
                    Text(formatReminderDate(selectedMillis))
                }
                OutlinedButton(onClick = { showTimePicker = true }, enabled = !isSaving) {
                    Text(formatReminderTime(selectedMillis))
                }
            }

            ReminderSyncHint(selectedMillis, synced, Modifier.padding(top = 8.dp))

            reminderError?.let { msg ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 16.dp),
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (currentReminder != null) {
                TextButton(
                    onClick = {
                        // Fire-and-forget wie im iOS-Original: UI sofort zurücksetzen,
                        // Stornierung läuft async im Hintergrund (ReminderService.cancel).
                        viewModel.cancelReminder()
                        onDismiss()
                    },
                    modifier = Modifier.padding(top = 16.dp),
                ) {
                    Icon(Icons.Filled.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.reminders_sheet_removeButton), color = MaterialTheme.colorScheme.error)
                }
            }

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
            ) {
                TextButton(onClick = onDismiss, enabled = !isSaving) { Text(stringResource(R.string.common_cancel)) }
                Spacer(Modifier.width(8.dp))
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Button(onClick = {
                        permissionGate {
                            isSaving = true
                            viewModel.scheduleReminder(selectedMillis)
                        }
                    }) { Text(stringResource(R.string.common_save)) }
                }
            }
        }
    }

    if (showDatePicker) {
        ReminderDatePickerDialog(
            millis = selectedMillis,
            onConfirm = { selectedMillis = it; quick = null; showDatePicker = false },
            onDismiss = { showDatePicker = false },
        )
    }

    if (showTimePicker) {
        val current = remember { Calendar.getInstance().apply { timeInMillis = selectedMillis } }
        ReminderTimePickerDialog(
            hour = current.get(Calendar.HOUR_OF_DAY),
            minute = current.get(Calendar.MINUTE),
            onConfirm = { hour, minute ->
                selectedMillis = combineTimeKeepDate(hour, minute, selectedMillis)
                quick = null
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

/** Default-Reminder-Zeitpunkt: nächster Tag, 09:00 (Äquivalent zu `Date.defaultReminderDate`). */
private fun defaultReminderMillis(): Long {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, 1)
    cal.set(Calendar.HOUR_OF_DAY, 9)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
