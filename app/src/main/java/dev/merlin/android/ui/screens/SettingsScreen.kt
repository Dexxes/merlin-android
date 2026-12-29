package dev.merlin.android.ui.screens

import dev.merlin.android.ui.components.AudioRetentionDialog
import android.text.format.Formatter
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.BuildConfig
import dev.merlin.android.R
import dev.merlin.android.models.ReminderTimes
import dev.merlin.android.ui.components.ReminderTimePickerDialog
import dev.merlin.android.ui.components.combineTimeKeepDate
import dev.merlin.android.ui.components.formatReminderTime
import dev.merlin.android.ui.components.LoginWebViewDialog
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.models.ContentGroup
import dev.merlin.android.models.ProgressEdge
import dev.merlin.android.network.CredentialsStore
import dev.merlin.android.viewmodel.SettingsViewModel

/**
 * Äquivalent zu `SettingsView.swift`: Account (Login/Logout per Nextcloud Login Flow v2),
 * Verbindungstest, App-Präferenzen (mit Server-Sync), Cache, Über, Entwickler.
 *
 * Statt iOS' `Form`/`Section`-Liste mit Sheet-Präsentation ein einfaches gescrolltes
 * `Column` in einem eigenen `Scaffold` mit Zurück-Pfeil (eigene Navigation-Route statt
 * `.sheet`+`dismiss()`, analog zu `RemindersScreen`). Nach Logout oder Cache leeren zeigt
 * `MainActivity` automatisch den `OnboardingScreen`, da sie `CredentialsStore.isConfiguredFlow`
 * beobachtet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSiteCredentialsClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {

    val nextcloudUrl by viewModel.nextcloudUrl.collectAsState()
    val backendKind by viewModel.backendKind.collectAsState()
    val username by viewModel.username.collectAsState()
    val isConfigured by viewModel.isConfigured.collectAsState()
    val isLoginLoading by viewModel.isLoginLoading.collectAsState()
    val loginUrl by viewModel.loginUrl.collectAsState()
    val loginError by viewModel.loginError.collectAsState()
    val loginSuccess by viewModel.loginSuccess.collectAsState()
    val isTestingConnection by viewModel.isTestingConnection.collectAsState()
    val testResult by viewModel.testResult.collectAsState()
    val cacheCleared by viewModel.cacheCleared.collectAsState()
    val serverStorageBytes by viewModel.serverStorageBytes.collectAsState()
    val serverStorageError by viewModel.serverStorageError.collectAsState()
    val localStorageBytes by viewModel.localStorageBytes.collectAsState()

    val defaultFilter by viewModel.preferencesStore.defaultFilter.collectAsState(initial = ArticleFilter.DEFAULT)
    val progressEdge by viewModel.preferencesStore.progressEdge.collectAsState(initial = ProgressEdge.LEFT)
    val saveProgress by viewModel.preferencesStore.saveProgress.collectAsState(initial = true)
    val resumeOnOpen by viewModel.preferencesStore.resumeOnOpen.collectAsState(initial = true)
    val prefetchWifiOnly by viewModel.preferencesStore.prefetchImagesOnWifiOnly.collectAsState(initial = true)
    val cacheRetentionDays by viewModel.preferencesStore.cacheRetentionDays.collectAsState(initial = 30)
    val offlineAudioDays by viewModel.preferencesStore.offlineAudioDays.collectAsState(initial = null)
    var askOfflineAudioDays by remember { mutableStateOf(false) }
    val developerMode by viewModel.preferencesStore.developerMode.collectAsState(initial = false)

    val reminderTimes by viewModel.preferencesStore.reminderTimes.collectAsState(initial = ReminderTimes())
    var serverUrlInput by remember(nextcloudUrl) { mutableStateOf(nextcloudUrl.ifEmpty { "https://" }) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }

    // Sobald der Server eine Login-URL liefert, die Login-Seite im Vollbild öffnen (siehe `OnboardingScreen`).
    loginUrl?.let { url ->
        LoginWebViewDialog(url = url, onCancel = { viewModel.cancelLogin() })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.common_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // MARK: – Nextcloud-Konto
            SectionHeader(stringResource(R.string.settings_account_sectionHeader))
            // "Nextcloud" ist ein Eigenname und bleibt unübersetzt.
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = backendKind == CredentialsStore.BackendKind.NEXTCLOUD,
                    onClick = { viewModel.setBackendKind(CredentialsStore.BackendKind.NEXTCLOUD) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    enabled = !isLoginLoading,
                ) { Text("Nextcloud") }
                SegmentedButton(
                    selected = backendKind == CredentialsStore.BackendKind.STANDALONE,
                    onClick = { viewModel.setBackendKind(CredentialsStore.BackendKind.STANDALONE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    enabled = !isLoginLoading,
                ) { Text(stringResource(R.string.settings_account_backendStandalone)) }
            }
            OutlinedTextField(
                value = serverUrlInput,
                onValueChange = { serverUrlInput = it },
                label = { Text(stringResource(R.string.settings_account_urlLabel)) },
                placeholder = { Text(stringResource(R.string.settings_account_urlPlaceholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                enabled = !isLoginLoading,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { viewModel.startLogin(serverUrlInput) },
                enabled = !isLoginLoading && serverUrlInput.isNotBlank() && serverUrlInput.trim() != "https://",
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        if (backendKind == CredentialsStore.BackendKind.STANDALONE) {
                            R.string.settings_account_loginButtonStandalone
                        } else {
                            R.string.settings_account_loginButton
                        },
                    ),
                )
            }
            if (isLoginLoading) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
                    Text(
                        stringResource(R.string.settings_account_waitingForBrowser),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { viewModel.cancelLogin() }) { Text(stringResource(R.string.common_cancel)) }
                }
            }
            if (loginSuccess) {
                Text(
                    stringResource(R.string.settings_account_loggedInSuccess),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            loginError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (isConfigured) {
                Text(
                    stringResource(R.string.android_settings_account_loggedInAs, username),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { showLogoutConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.common_logout), color = MaterialTheme.colorScheme.error)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Paywall-Site-Zugangsdaten (getrennt vom Nextcloud-/Server-Login oben,
            // siehe `SiteCredentialsScreen`/`SiteCredentialsViewModel`).
            SectionHeader(stringResource(R.string.settings_paywall_rowTitle))
            OutlinedButton(
                onClick = onSiteCredentialsClick,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.android_settings_paywall_manageButton))
            }
            Text(
                stringResource(R.string.settings_paywall_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Verbindung testen
            SectionHeader(stringResource(R.string.settings_testConnection_button))
            Button(
                onClick = { viewModel.testConnection() },
                enabled = !isTestingConnection && isConfigured,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isTestingConnection) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
                }
                Text(stringResource(R.string.settings_testConnection_button))
            }
            testResult?.let { result ->
                val (text, color) = when (result) {
                    is SettingsViewModel.TestResult.Success -> result.message to MaterialTheme.colorScheme.primary
                    is SettingsViewModel.TestResult.Failure -> result.message to MaterialTheme.colorScheme.error
                }
                Text(text, color = color, style = MaterialTheme.typography.bodySmall)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Präferenzen
            SectionHeader(stringResource(R.string.settings_preferences_sectionHeader))
            Text(stringResource(R.string.settings_preferences_defaultViewLabel), style = MaterialTheme.typography.labelLarge)
            // Wie der Picker in SettingsView.swift: alle Ansichten außer Weiterlesen/-schauen/-hören
            // (dynamische, oft leere Listen – als Startansicht ausgeschlossen), gruppiert nach Medienart.
            Box {
                var defaultViewMenuExpanded by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { defaultViewMenuExpanded = true }) {
                    Text("${stringResource(defaultFilter.group.label)} · ${stringResource(defaultFilter.label)}")
                }
                DropdownMenu(expanded = defaultViewMenuExpanded, onDismissRequest = { defaultViewMenuExpanded = false }) {
                    // Dateien nur mit merlin-nextcloud (der Standalone-Server kennt keine Datei-Einträge).
                    ArticleFilter.entries
                        .filterNot { it.isContinue }
                        .filter { it.group != ContentGroup.FILES || backendKind == CredentialsStore.BackendKind.NEXTCLOUD }
                        .forEach { filter ->
                        DropdownMenuItem(
                            text = { Text("${stringResource(filter.group.label)} · ${stringResource(filter.label)}") },
                            onClick = {
                                defaultViewMenuExpanded = false
                                viewModel.setDefaultFilter(filter)
                            },
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.settings_preferences_progressBarLabel),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressEdge.entries.forEach { edge ->
                    FilterChip(
                        selected = edge == progressEdge,
                        onClick = { viewModel.setProgressEdge(edge) },
                        label = { Text(stringResource(edge.labelRes())) },
                    )
                }
            }
            SettingsToggleRow(
                label = stringResource(R.string.settings_preferences_saveProgressLabel),
                checked = saveProgress,
                onCheckedChange = { viewModel.setSaveProgress(it) },
            )
            SettingsToggleRow(
                label = stringResource(R.string.settings_preferences_resumeOnOpenLabel),
                checked = resumeOnOpen,
                onCheckedChange = { viewModel.setResumeOnOpen(it) },
            )
            Text(
                stringResource(R.string.settings_preferences_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Erinnerungen
            SectionHeader(stringResource(R.string.reminders_settings_title))
            ReminderTimeRow(R.string.reminders_quick_tonight, reminderTimes.evening) { viewModel.setReminderTimes(reminderTimes.copy(evening = it)) }
            ReminderTimeRow(R.string.reminders_quick_tomorrow, reminderTimes.morning) { viewModel.setReminderTimes(reminderTimes.copy(morning = it)) }
            ReminderTimeRow(R.string.reminders_quick_weekend, reminderTimes.weekend) { viewModel.setReminderTimes(reminderTimes.copy(weekend = it)) }
            ReminderTimeRow(R.string.reminders_quick_nextWeek, reminderTimes.nextWeek) { viewModel.setReminderTimes(reminderTimes.copy(nextWeek = it)) }
            Text(
                stringResource(R.string.reminders_settings_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Offline-Audio (erst sichtbar, nachdem beim ersten Download gewählt wurde)
            offlineAudioDays?.let { days ->
                SectionHeader(stringResource(R.string.settings_offlineAudio_sectionHeader))
                Text(stringResource(R.string.settings_offlineAudio_retentionLabel))
                OfflineAudioChoice(stringResource(R.string.tts_offline_untilArchived), days == 0) {
                    viewModel.setOfflineAudioDays(0)
                }
                OfflineAudioChoice(pluralStringResource(R.plurals.tts_offline_days, 7, 7), days == 7) {
                    viewModel.setOfflineAudioDays(7)
                }
                val custom = days != 0 && days != 7
                OfflineAudioChoice(
                    if (custom) {
                        pluralStringResource(R.plurals.tts_offline_days, days, days)
                    } else {
                        stringResource(R.string.tts_offline_custom)
                    },
                    custom,
                ) { askOfflineAudioDays = true }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            }

            // MARK: – Cache
            SectionHeader(stringResource(R.string.settings_cache_sectionHeader))
            SettingsToggleRow(
                label = stringResource(R.string.settings_cache_wifiOnlyToggle),
                checked = prefetchWifiOnly,
                onCheckedChange = { viewModel.setPrefetchWifiOnly(it) },
            )
            Text(stringResource(R.string.settings_cache_retentionLabel))
            Slider(
                value = cacheRetentionDays.toFloat(),
                onValueChange = { viewModel.setCacheRetentionDays(it.toInt()) },
                valueRange = 0f..365f,
                steps = 364,
            )
            Text(
                if (cacheRetentionDays == 0) {
                    stringResource(R.string.settings_cache_retentionOff)
                } else {
                    stringResource(R.string.settings_cache_retentionDaysFormat, cacheRetentionDays)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { showClearCacheConfirm = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_cache_clearButton), color = MaterialTheme.colorScheme.error)
            }
            if (cacheCleared) {
                Text(
                    stringResource(R.string.settings_cache_clearedSuccess),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                stringResource(R.string.settings_cache_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Speicher
            val context = LocalContext.current
            SectionHeader(stringResource(R.string.settings_storage_sectionHeader))
            StorageRow(
                label = stringResource(R.string.settings_storage_serverLabel),
                value = serverStorageBytes?.let { Formatter.formatShortFileSize(context, it) }
                    ?: when {
                        serverStorageError -> stringResource(R.string.settings_storage_loadError)
                        isConfigured -> "…"
                        else -> "–"
                    },
            )
            StorageRow(
                label = stringResource(R.string.settings_storage_localLabel),
                value = localStorageBytes?.let { Formatter.formatShortFileSize(context, it) } ?: "…",
            )
            Text(
                stringResource(R.string.settings_storage_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Über
            SectionHeader(stringResource(R.string.settings_about_sectionHeader))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.settings_about_versionLabel))
                Text(BuildConfig.VERSION_NAME, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PrivacyPolicyLink()
            ContactDeveloperLink()
            SourceCodeLink()

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // MARK: – Entwickler
            SectionHeader(stringResource(R.string.settings_developer_sectionHeader))
            SettingsToggleRow(
                label = stringResource(R.string.settings_developer_modeToggle),
                checked = developerMode,
                onCheckedChange = { viewModel.setDeveloperMode(it) },
            )
            if (developerMode) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Text("nextcloudUrl: $nextcloudUrl", style = MaterialTheme.typography.bodySmall)
                    Text("username: ${username.ifEmpty { "–" }}", style = MaterialTheme.typography.bodySmall)
                    Text("isConfigured: $isConfigured", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (askOfflineAudioDays) {
        AudioRetentionDialog(
            customOnly = true,
            onChoose = {
                askOfflineAudioDays = false
                viewModel.setOfflineAudioDays(it)
            },
            onDismiss = { askOfflineAudioDays = false },
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text(stringResource(R.string.settings_account_logoutDialogTitle)) },
            text = { Text(stringResource(R.string.settings_account_logoutDialogMessage)) },
            confirmButton = {
                TextButton(onClick = { showLogoutConfirm = false; viewModel.logout() }) {
                    Text(stringResource(R.string.common_logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text(stringResource(R.string.settings_cache_clearDialogTitle)) },
            text = { Text(stringResource(R.string.settings_cache_clearDialogMessage)) },
            confirmButton = {
                TextButton(onClick = { showClearCacheConfirm = false; viewModel.clearCache() }) {
                    Text(stringResource(R.string.settings_cache_clearDialogConfirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

/** Eine Uhrzeit der Schnellauswahl ("HH:mm"); Tippen öffnet den Uhrzeit-Dialog. */
@Composable
private fun ReminderTimeRow(@StringRes label: Int, time: String, onChange: (String) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val parts = time.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(stringResource(label))
        OutlinedButton(onClick = { showPicker = true }) {
            Text(formatReminderTime(combineTimeKeepDate(hour, minute, System.currentTimeMillis())))
        }
    }
    if (showPicker) {
        ReminderTimePickerDialog(
            hour = hour,
            minute = minute,
            onConfirm = { h, m ->
                showPicker = false
                // Locale.ROOT: der Server erwartet lateinische Ziffern.
                onChange(String.format(java.util.Locale.ROOT, "%02d:%02d", h, m))
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun SettingsToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Beschriftung einer Fortschrittsbalken-Position, geteilt mit dem `AppearanceSheet`. */
@StringRes
fun ProgressEdge.labelRes(): Int = when (this) {
    ProgressEdge.LEFT -> R.string.android_progressEdge_left
    ProgressEdge.RIGHT -> R.string.android_progressEdge_right
    ProgressEdge.TOP -> R.string.android_progressEdge_top
    ProgressEdge.BOTTOM -> R.string.android_progressEdge_bottom
    ProgressEdge.OFF -> R.string.android_progressEdge_off
}

@Composable
private fun OfflineAudioChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(vertical = 8.dp))
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}
