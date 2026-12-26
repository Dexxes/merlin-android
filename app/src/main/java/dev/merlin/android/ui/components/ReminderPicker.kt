package dev.merlin.android.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import dev.merlin.android.R
import dev.merlin.android.models.QuickReminder
import dev.merlin.android.models.REMINDER_SYNC_HINT_MILLIS
import dev.merlin.android.ui.appLocale
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@get:androidx.annotation.StringRes
val QuickReminder.labelRes: Int
    get() = when (this) {
        QuickReminder.TONIGHT -> R.string.reminders_quick_tonight
        QuickReminder.TOMORROW -> R.string.reminders_quick_tomorrow
        QuickReminder.WEEKEND -> R.string.reminders_quick_weekend
        QuickReminder.NEXT_WEEK -> R.string.reminders_quick_nextWeek
    }

/** Die Schnellauswahl als Chips; `custom` öffnet Datum und Uhrzeit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderChips(
    choices: List<Pair<QuickReminder, Long>>,
    selected: QuickReminder?,
    customSelected: Boolean,
    onQuick: (QuickReminder, Long) -> Unit,
    onCustom: () -> Unit,
    modifier: Modifier = Modifier,
    /** `null`: kein „Aus“-Chip (im Reader ist ohne Speichern ohnehin nichts gesetzt). */
    onOff: (() -> Unit)? = null,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        if (onOff != null) {
            FilterChip(
                selected = selected == null && !customSelected,
                onClick = onOff,
                label = { Text(stringResource(R.string.reminders_quick_off)) },
            )
        }
        choices.forEach { (kind, millis) ->
            FilterChip(
                selected = selected == kind,
                onClick = { onQuick(kind, millis) },
                label = { Text(stringResource(kind.labelRes)) },
            )
        }
        FilterChip(
            selected = customSelected,
            onClick = onCustom,
            label = { Text(stringResource(R.string.reminders_quick_custom)) },
        )
    }
}

/** Hinweis, wenn andere Geräte bis zum Zeitpunkt vielleicht nicht mehr abgleichen. */
@Composable
fun ReminderSyncHint(remindAtMillis: Long, synced: Boolean, modifier: Modifier = Modifier) {
    if (synced && remindAtMillis - System.currentTimeMillis() < REMINDER_SYNC_HINT_MILLIS) {
        Text(
            stringResource(R.string.reminders_syncHint),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = modifier,
        )
    }
}

/**
 * Holt vor dem Anlegen einer Erinnerung die nötigen Erlaubnisse und ruft danach die Aktion auf:
 * Mitteilungen (ab Android 13) und einmalig das Angebot, pünktliche Alarme zu erlauben. Eine
 * Ablehnung hält die Aktion nicht auf; ohne Mitteilungen meldet `ReminderService` den Fehler.
 */
@Composable
fun rememberReminderPermissionGate(): (action: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }

    fun proceed() {
        pending?.invoke()
        pending = null
    }

    val alarmSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { proceed() }

    fun checkExactAlarm() {
        val prefs = context.getSharedPreferences("merlin_reminders", Context.MODE_PRIVATE)
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms() &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            !prefs.getBoolean("exact_alarm_offered", false)
        ) {
            prefs.edit().putBoolean("exact_alarm_offered", true).apply()
            showExactAlarmDialog = true
        } else {
            proceed()
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        checkExactAlarm()
    }

    if (showExactAlarmDialog) {
        AlertDialog(
            onDismissRequest = { showExactAlarmDialog = false; proceed() },
            title = { Text(stringResource(R.string.android_reminders_exactAlarm_title)) },
            text = { Text(stringResource(R.string.android_reminders_exactAlarm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showExactAlarmDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        runCatching { alarmSettings.launch(intent) }.onFailure { proceed() }
                    }
                }) { Text(stringResource(R.string.android_reminders_exactAlarm_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { showExactAlarmDialog = false; proceed() }) {
                    Text(stringResource(R.string.android_reminders_exactAlarm_skip))
                }
            },
        )
    }

    return { action ->
        pending = action
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            checkExactAlarm()
        }
    }
}

// MARK: – Datum/Uhrzeit

/** Datums-Dialog; ändert nur den Tag von `millis`. Vergangene Tage sind gesperrt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDatePickerDialog(millis: Long, onConfirm: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = millis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= startOfTodayUtcMillis()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onConfirm(state.selectedDateMillis?.let { combineDateKeepTime(it, millis) } ?: millis)
            }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimePickerDialog(hour: Int, minute: Int, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = hour,
        initialMinute = minute,
        is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
        text = { TimePicker(state = state) },
    )
}

/** Datum in der Sprache der App, z. B. "Di., 17. Nov. 2026" / "Tue, Nov 17, 2026". */
@Composable
fun formatReminderDate(millis: Long): String = format(millis, appLocale(), "EEEdMMMyyyy")

/** Uhrzeit im 24- bzw. 12-Stunden-Format der Geräteeinstellung. */
@Composable
fun formatReminderTime(millis: Long): String =
    format(millis, appLocale(), if (android.text.format.DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hm")

private fun format(millis: Long, locale: Locale, skeleton: String): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
    return SimpleDateFormat(pattern, locale).format(Date(millis))
}

/** Übernimmt Stunde/Minute, behält das Datum. */
fun combineTimeKeepDate(hour: Int, minute: Int, currentMillis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = currentMillis
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Übernimmt Jahr/Monat/Tag aus dem (UTC-basierten) DatePicker-Ergebnis, behält die Uhrzeit. */
private fun combineDateKeepTime(utcDateMillis: Long, currentMillis: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
    return Calendar.getInstance().apply {
        timeInMillis = currentMillis
        set(Calendar.YEAR, utc.get(Calendar.YEAR))
        set(Calendar.MONTH, utc.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** UTC-Mitternacht des heutigen (lokalen) Datums – passend zur UTC-Semantik von [SelectableDates]. */
private fun startOfTodayUtcMillis(): Long {
    val local = Calendar.getInstance()
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
