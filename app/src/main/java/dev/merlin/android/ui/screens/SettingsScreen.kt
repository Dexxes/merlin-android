package dev.merlin.android.ui.screens

import dev.merlin.android.ui.tour.shareLink
import dev.merlin.android.ui.tour.THUNDERBIRD_ADDON_URL
import dev.merlin.android.ui.tour.FIREFOX_ADDON_URL
import dev.merlin.android.ui.tour.EDGE_ADDON_URL
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Devices
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.BuildConfig
import dev.merlin.android.R
import dev.merlin.android.models.ArticleFilter
import dev.merlin.android.models.ContentGroup
import dev.merlin.android.models.ProgressEdge
import dev.merlin.android.models.ReminderTimes
import dev.merlin.android.ui.components.AudioRetentionDialog
import dev.merlin.android.ui.components.ReminderTimePickerDialog
import dev.merlin.android.ui.components.combineTimeKeepDate
import dev.merlin.android.ui.components.formatReminderTime
import dev.merlin.android.ui.reader.PaperAndQuoteControls
import dev.merlin.android.ui.reader.ProgressBarControls
import dev.merlin.android.ui.reader.TypographyControls
import dev.merlin.android.ui.reader.fontLabel
import dev.merlin.android.ui.reader.themeLabel
import dev.merlin.android.viewmodel.AppearanceViewModel
import dev.merlin.android.viewmodel.SettingsViewModel

/** Unterseiten der Einstellungen; „Zugangsdaten für Websites“ ist ein eigener Screen. */
private enum class SettingsPage(@StringRes val title: Int, val icon: ImageVector) {
    ACCOUNT(R.string.settings_account_sectionHeader, Icons.Filled.Info),
    READING(R.string.android_settings_reading, Icons.Filled.FormatSize),
    LIBRARY(R.string.android_settings_library, Icons.AutoMirrored.Filled.LibraryBooks),
    REMINDERS(R.string.reminders_settings_title, Icons.Filled.Notifications),
    OFFLINE(R.string.android_settings_offline, Icons.Filled.DownloadForOffline),
    APPS(R.string.settings_apps_title, Icons.Filled.Devices),
    ABOUT(R.string.settings_about_sectionHeader, Icons.Filled.Info),
}

/**
 * Äquivalent zu `SettingsView.swift`, aber als kurze Übersicht mit Unterseiten: jede Zeile
 * zeigt den aktuellen Stand. Nach dem Abmelden zeigt `MainActivity` den `OnboardingScreen`,
 * da sie `CredentialsStore.isConfiguredFlow` beobachtet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSiteCredentialsClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    appearanceViewModel: AppearanceViewModel = hiltViewModel(),
) {
    // Überlebt Drehen und den Abstecher zu den Website-Zugangsdaten.
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = page != null) { page = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(page?.title ?: R.string.common_settings)) },
                navigationIcon = {
                    IconButton(onClick = { if (page == null) onBack() else page = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        // Eigener Scrollstand je Seite, sonst öffnete eine Unterseite mitten im Inhalt.
        val scroll = remember(page) { ScrollState(0) }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                null -> Overview(viewModel, appearanceViewModel, onOpen = { page = it }, onSiteCredentialsClick)
                SettingsPage.ACCOUNT -> AccountPage(viewModel)
                SettingsPage.READING -> ReadingPage(viewModel, appearanceViewModel)
                SettingsPage.LIBRARY -> LibraryPage(viewModel)
                SettingsPage.REMINDERS -> RemindersPage(viewModel)
                SettingsPage.OFFLINE -> OfflinePage(viewModel)
                SettingsPage.APPS -> AppsPage(viewModel)
                SettingsPage.ABOUT -> AboutPage(viewModel)
            }
        }
    }
}

// MARK: – Übersicht

@Composable
private fun Overview(
    viewModel: SettingsViewModel,
    appearanceViewModel: AppearanceViewModel,
    onOpen: (SettingsPage) -> Unit,
    onSiteCredentialsClick: () -> Unit,
) {
    val context = LocalContext.current
    val theme by appearanceViewModel.readerTheme.collectAsState()
    val font by appearanceViewModel.readerFont.collectAsState()
    val customFont by appearanceViewModel.readerCustomFontFamily.collectAsState()
    val fontSize by appearanceViewModel.readerFontSize.collectAsState()
    val defaultFilter by viewModel.preferencesStore.defaultFilter.collectAsState(initial = ArticleFilter.DEFAULT)
    val reminderTimes by viewModel.preferencesStore.reminderTimes.collectAsState(initial = ReminderTimes())
    val retention by viewModel.retention.collectAsState()
    val serverBytes by viewModel.serverStorageBytes.collectAsState()
    val localBytes by viewModel.localStorageBytes.collectAsState()

    Card(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            colors = transparentItem(),
            modifier = Modifier.clickable { onOpen(SettingsPage.ACCOUNT) },
            leadingContent = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                ) {
                    Text(
                        viewModel.username.take(1).uppercase(),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            },
            headlineContent = { Text(viewModel.username) },
            supportingContent = { Text(viewModel.serverUrl.removePrefix("https://")) },
            trailingContent = { Chevron() },
        )
    }

    val fontName = customFont ?: stringResource(font.fontLabel())
    val startView = "${stringResource(defaultFilter.group.label)} · ${stringResource(defaultFilter.label)}"
    val retentionSummary = retention?.let {
        stringResource(R.string.android_settings_retentionSummary, retentionValue(it.days, it.maxDays))
    }
    val reminders = listOf(reminderTimes.evening, reminderTimes.morning, reminderTimes.weekend, reminderTimes.nextWeek)
        .map { formatTime(it) }
        .joinToString(" · ")

    Card(modifier = Modifier.fillMaxWidth()) {
        PageRow(SettingsPage.READING, "${stringResource(theme.themeLabel())} · $fontName · $fontSize", onOpen)
        PageRow(
            SettingsPage.LIBRARY,
            listOfNotNull(stringResource(R.string.android_settings_startSummary, startView), retentionSummary).joinToString("\n"),
            onOpen,
        )
        PageRow(SettingsPage.REMINDERS, reminders, onOpen)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        NavigationRow(
            icon = Icons.Filled.Lock,
            title = stringResource(R.string.settings_paywall_rowTitle),
            summary = stringResource(R.string.android_settings_paywallSummary),
            onClick = onSiteCredentialsClick,
        )
        val storage = listOfNotNull(
            serverBytes?.let { "${stringResource(R.string.settings_storage_serverLabel)} ${Formatter.formatShortFileSize(context, it)}" },
            localBytes?.let { "${stringResource(R.string.settings_storage_localLabel)} ${Formatter.formatShortFileSize(context, it)}" },
        ).joinToString(" · ")
        PageRow(SettingsPage.OFFLINE, storage, onOpen)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        PageRow(SettingsPage.APPS, "Web · Firefox · Edge · Thunderbird", onOpen)
        PageRow(SettingsPage.ABOUT, "${stringResource(R.string.settings_about_versionLabel)} ${BuildConfig.VERSION_NAME}", onOpen)
    }
}

@Composable
private fun PageRow(page: SettingsPage, summary: String, onOpen: (SettingsPage) -> Unit) {
    NavigationRow(page.icon, stringResource(page.title), summary) { onOpen(page) }
}

@Composable
private fun NavigationRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    ListItem(
        colors = transparentItem(),
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = if (summary.isEmpty()) null else ({ Text(summary) }),
        trailingContent = { Chevron() },
    )
}

// MARK: – Konto

@Composable
private fun AccountPage(viewModel: SettingsViewModel) {
    val isTesting by viewModel.isTestingConnection.collectAsState()
    val testResult by viewModel.testResult.collectAsState()
    var showLogoutConfirm by remember { mutableStateOf(false) }

    SettingsCard {
        ValueRow(stringResource(R.string.android_settings_account_loggedInAs, viewModel.username), viewModel.serverUrl)
    }
    Button(
        onClick = { viewModel.testConnection() },
        enabled = !isTesting && viewModel.isConfigured,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (isTesting) CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp).size(18.dp))
        Text(stringResource(R.string.settings_testConnection_button))
    }
    testResult?.let { result ->
        val (text, color) = when (result) {
            is SettingsViewModel.TestResult.Success -> result.message to MaterialTheme.colorScheme.primary
            is SettingsViewModel.TestResult.Failure -> result.message to MaterialTheme.colorScheme.error
        }
        Text(text, color = color, style = MaterialTheme.typography.bodySmall)
    }
    OutlinedButton(onClick = { showLogoutConfirm = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.common_logout), color = MaterialTheme.colorScheme.error)
    }

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.settings_account_logoutDialogTitle),
            message = stringResource(R.string.settings_account_logoutDialogMessage),
            confirm = stringResource(R.string.common_logout),
            onConfirm = { viewModel.logout() },
            onDismiss = { showLogoutConfirm = false },
        )
    }
}

// MARK: – Lesen

@Composable
private fun ReadingPage(viewModel: SettingsViewModel, appearanceViewModel: AppearanceViewModel) {
    val saveProgress by viewModel.preferencesStore.saveProgress.collectAsState(initial = true)
    val resumeOnOpen by viewModel.preferencesStore.resumeOnOpen.collectAsState(initial = true)

    SectionHeader(stringResource(R.string.android_settings_display))
    SettingsCard { TypographyControls(appearanceViewModel) }
    SettingsCard { PaperAndQuoteControls(appearanceViewModel) }
    SectionHeader(stringResource(R.string.android_settings_readingProgress))
    SettingsCard { ProgressBarControls(appearanceViewModel) }
    SettingsCard {
        SettingsToggleRow(stringResource(R.string.settings_preferences_saveProgressLabel), saveProgress) {
            viewModel.setSaveProgress(it)
        }
        SettingsToggleRow(stringResource(R.string.settings_preferences_resumeOnOpenLabel), resumeOnOpen) {
            viewModel.setResumeOnOpen(it)
        }
    }
    Footer(stringResource(R.string.android_settings_readingFooter))
}

// MARK: – Bibliothek

@Composable
private fun LibraryPage(viewModel: SettingsViewModel) {
    val defaultFilter by viewModel.preferencesStore.defaultFilter.collectAsState(initial = ArticleFilter.DEFAULT)
    val retention by viewModel.retention.collectAsState()
    val saveFailed by viewModel.retentionSaveFailed.collectAsState()

    SettingsCard {
        Text(stringResource(R.string.settings_preferences_defaultViewLabel), style = MaterialTheme.typography.labelLarge)
        // Wie der Picker in SettingsView.swift: alle Ansichten außer Weiterlesen/-schauen/-hören
        // (dynamische, oft leere Listen – als Startansicht ausgeschlossen), gruppiert nach Medienart.
        Box {
            var expanded by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { expanded = true }) {
                Text("${stringResource(defaultFilter.group.label)} · ${stringResource(defaultFilter.label)}")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                // Dateien nur mit merlin-nextcloud (der Standalone-Server kennt keine Datei-Einträge).
                ArticleFilter.entries
                    .filterNot { it.isContinue }
                    .filter { it.group != ContentGroup.FILES || viewModel.supportsNextcloudOnlyFeatures }
                    .forEach { filter ->
                        DropdownMenuItem(
                            text = { Text("${stringResource(filter.group.label)} · ${stringResource(filter.label)}") },
                            onClick = {
                                expanded = false
                                viewModel.setDefaultFilter(filter)
                            },
                        )
                    }
            }
        }
    }

    retention?.let { current ->
        SectionHeader(stringResource(R.string.settings_retention_sectionHeader))
        SettingsCard {
            RetentionChoice(R.string.settings_retention_articlesLabel, current.days, current.maxDays) {
                viewModel.setRetentionDays(favorites = false, days = it)
            }
            RetentionChoice(R.string.settings_retention_favoritesLabel, current.favoritesDays, current.favoritesMaxDays) {
                viewModel.setRetentionDays(favorites = true, days = it)
            }
        }
        if (saveFailed) {
            Text(
                stringResource(R.string.settings_retention_saveFailed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Footer(stringResource(R.string.settings_retention_footer))
    }
}

/** `0` = so lange wie erlaubt: „Maximum (N Tage)“ bei Admin-Vorgabe, sonst „Nie löschen“. */
@Composable
private fun retentionValue(days: Int, maxDays: Int): String = when {
    days != 0 && (maxDays == 0 || days < maxDays) -> pluralStringResource(R.plurals.settings_retention_afterDays, days, days)
    maxDays > 0 -> pluralStringResource(R.plurals.settings_retention_maximum, maxDays, maxDays)
    else -> stringResource(R.string.settings_retention_never)
}

@Composable
private fun RetentionChoice(@StringRes label: Int, days: Int, maxDays: Int, onChange: (Int) -> Unit) {
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
    DaysChips(
        selected = if (maxDays > 0 && days >= maxDays) 0 else days,
        presets = listOf(7, 30, 90, 365).filter { maxDays == 0 || it < maxDays },
        zeroLabel = retentionValue(0, maxDays),
        // Die Tastatureingabe über dem Admin-Maximum gilt als „Maximum“.
        onChange = { onChange(if (maxDays > 0 && it >= maxDays) 0 else it) },
    )
}

// MARK: – Erinnerungen

@Composable
private fun RemindersPage(viewModel: SettingsViewModel) {
    val times by viewModel.preferencesStore.reminderTimes.collectAsState(initial = ReminderTimes())
    SettingsCard {
        ReminderTimeRow(R.string.reminders_quick_tonight, times.evening) { viewModel.setReminderTimes(times.copy(evening = it)) }
        ReminderTimeRow(R.string.reminders_quick_tomorrow, times.morning) { viewModel.setReminderTimes(times.copy(morning = it)) }
        ReminderTimeRow(R.string.reminders_quick_weekend, times.weekend) { viewModel.setReminderTimes(times.copy(weekend = it)) }
        ReminderTimeRow(R.string.reminders_quick_nextWeek, times.nextWeek) { viewModel.setReminderTimes(times.copy(nextWeek = it)) }
    }
    Footer(stringResource(R.string.reminders_settings_footer))
}

// MARK: – Offline & Speicher

@Composable
private fun OfflinePage(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val serverBytes by viewModel.serverStorageBytes.collectAsState()
    val serverError by viewModel.serverStorageError.collectAsState()
    val localBytes by viewModel.localStorageBytes.collectAsState()
    val wifiOnly by viewModel.preferencesStore.prefetchImagesOnWifiOnly.collectAsState(initial = true)
    val cacheDays by viewModel.preferencesStore.cacheRetentionDays.collectAsState(initial = 30)
    val audioDays by viewModel.preferencesStore.offlineAudioDays.collectAsState(initial = null)
    val cacheCleared by viewModel.cacheCleared.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }

    SectionHeader(stringResource(R.string.settings_storage_sectionHeader))
    SettingsCard {
        ValueRow(
            stringResource(R.string.settings_storage_serverLabel),
            serverBytes?.let { Formatter.formatShortFileSize(context, it) }
                ?: if (serverError) stringResource(R.string.settings_storage_loadError) else "…",
        )
        ValueRow(
            stringResource(R.string.settings_storage_localLabel),
            localBytes?.let { Formatter.formatShortFileSize(context, it) } ?: "…",
        )
    }
    Footer(stringResource(R.string.settings_storage_footer))

    SectionHeader(stringResource(R.string.android_settings_downloads))
    SettingsCard {
        SettingsToggleRow(stringResource(R.string.settings_cache_wifiOnlyToggle), wifiOnly) { viewModel.setPrefetchWifiOnly(it) }
        Text(stringResource(R.string.settings_cache_retentionLabel), style = MaterialTheme.typography.labelLarge)
        DaysChips(
            selected = cacheDays,
            presets = listOf(7, 30, 365),
            zeroLabel = stringResource(R.string.settings_cache_retentionOff),
            onChange = { viewModel.setCacheRetentionDays(it) },
        )
    }

    // Erst sichtbar, nachdem beim ersten Download gewählt wurde.
    audioDays?.let { days ->
        SectionHeader(stringResource(R.string.settings_offlineAudio_sectionHeader))
        SettingsCard {
            Text(stringResource(R.string.settings_offlineAudio_retentionLabel), style = MaterialTheme.typography.labelLarge)
            DaysChips(
                selected = days,
                presets = listOf(7),
                zeroLabel = stringResource(R.string.tts_offline_untilArchived),
                onChange = { viewModel.setOfflineAudioDays(it) },
            )
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            colors = transparentItem(),
            modifier = Modifier.clickable { showClearConfirm = true },
            headlineContent = {
                Text(stringResource(R.string.settings_cache_clearButton), color = MaterialTheme.colorScheme.error)
            },
            supportingContent = { Text(stringResource(R.string.android_settings_cache_footer)) },
        )
    }
    if (cacheCleared) {
        Text(
            stringResource(R.string.settings_cache_clearedSuccess),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.settings_cache_clearDialogTitle),
            message = stringResource(R.string.android_settings_cache_dialogMessage),
            confirm = stringResource(R.string.settings_cache_clearDialogConfirm),
            onConfirm = { viewModel.clearCache() },
            onDismiss = { showClearConfirm = false },
        )
    }
}

// MARK: – Merlin-Apps und Erweiterungen

/**
 * Die anderen Merlin-Apps mit denselben Links wie im Tour-Schritt „Zusammenspiel“: Die
 * Web-Oberfläche öffnet sich, Erweiterungen installiert man am Rechner, deshalb wird ihr
 * Store-Link geteilt.
 */
@Composable
private fun AppsPage(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val shareTitle = stringResource(R.string.onboarding_crossPromo_shareLink)
    Card(modifier = Modifier.fillMaxWidth()) {
        viewModel.webUrl?.let { url ->
            AppRow(Icons.Filled.Public, stringResource(R.string.onboarding_crossPromo_web),
                stringResource(R.string.onboarding_crossPromo_webAction)) {
                runCatching { uriHandler.openUri(url) }
            }
        }
        AppRow(Icons.Filled.Extension, stringResource(R.string.onboarding_crossPromo_firefox), shareTitle) {
            shareLink(context, FIREFOX_ADDON_URL, shareTitle)
        }
        AppRow(Icons.Filled.Extension, stringResource(R.string.onboarding_crossPromo_edge), shareTitle) {
            shareLink(context, EDGE_ADDON_URL, shareTitle)
        }
        AppRow(Icons.Filled.Email, stringResource(R.string.onboarding_crossPromo_thunderbird), shareTitle) {
            shareLink(context, THUNDERBIRD_ADDON_URL, shareTitle)
        }
    }
    Footer(stringResource(R.string.settings_apps_footer))
}

@Composable
private fun AppRow(icon: ImageVector, title: String, action: String, onClick: () -> Unit) {
    ListItem(
        colors = transparentItem(),
        modifier = Modifier.clickable(onClickLabel = action, onClick = onClick),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = { Text(action) },
    )
}

// MARK: – Über

@Composable
private fun AboutPage(viewModel: SettingsViewModel) {
    val developerMode by viewModel.preferencesStore.developerMode.collectAsState(initial = false)

    SettingsCard {
        ValueRow(stringResource(R.string.settings_about_versionLabel), BuildConfig.VERSION_NAME)
        PrivacyPolicyLink()
        ContactDeveloperLink()
        SourceCodeLink()
    }
    SectionHeader(stringResource(R.string.settings_developer_sectionHeader))
    SettingsCard {
        SettingsToggleRow(stringResource(R.string.settings_developer_modeToggle), developerMode) {
            viewModel.setDeveloperMode(it)
        }
        if (developerMode) {
            Text("serverUrl: ${viewModel.serverUrl}", style = MaterialTheme.typography.bodySmall)
            Text("username: ${viewModel.username}", style = MaterialTheme.typography.bodySmall)
            Text("nextcloud: ${viewModel.supportsNextcloudOnlyFeatures}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

// MARK: – Bausteine

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

@Composable
private fun transparentItem() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun Chevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
}

@Composable
private fun Footer(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ValueRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label)
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/** Auswahl einer Dauer in Tagen: `0`, feste Werte oder eine eigene Anzahl. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaysChips(selected: Int, presets: List<Int>, zeroLabel: String, onChange: (Int) -> Unit) {
    var askCustom by remember { mutableStateOf(false) }
    val custom = selected != 0 && selected !in presets
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected == 0, onClick = { onChange(0) }, label = { Text(zeroLabel) })
        presets.forEach { days ->
            FilterChip(
                selected = selected == days,
                onClick = { onChange(days) },
                label = { Text(pluralStringResource(R.plurals.tts_offline_days, days, days)) },
            )
        }
        FilterChip(
            selected = custom,
            onClick = { askCustom = true },
            label = {
                Text(
                    if (custom) {
                        pluralStringResource(R.plurals.tts_offline_days, selected, selected)
                    } else {
                        stringResource(R.string.tts_offline_custom)
                    },
                )
            },
        )
    }
    if (askCustom) {
        AudioRetentionDialog(
            customOnly = true,
            onChoose = {
                askCustom = false
                onChange(it)
            },
            onDismiss = { askCustom = false },
        )
    }
}

@Composable
private fun ConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun formatTime(time: String): String {
    val parts = time.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return formatReminderTime(combineTimeKeepDate(hour, minute, System.currentTimeMillis()))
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
        verticalAlignment = Alignment.CenterVertically,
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
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun SettingsToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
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
