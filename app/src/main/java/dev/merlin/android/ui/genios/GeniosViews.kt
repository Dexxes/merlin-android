package dev.merlin.android.ui.genios

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import dev.merlin.android.R
import dev.merlin.android.data.userMessage
import dev.merlin.android.models.GeniosLink
import dev.merlin.android.viewmodel.GeniosViewModel

/** „Bei Genios suchen“: ein Button, bei mehreren Bibliotheken ein Menü zur Auswahl. */
@Composable
fun GeniosButton(links: List<GeniosLink>, modifier: Modifier = Modifier) {
    if (links.isEmpty()) return
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    }
    Box(modifier) {
        OutlinedButton(onClick = { if (links.size > 1) expanded = true else open(links.first().url) }) {
            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(R.string.articleReader_searchOnGenios))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            links.forEach { link ->
                DropdownMenuItem(
                    text = { Text(link.name) },
                    onClick = {
                        expanded = false
                        open(link.url)
                    },
                )
            }
        }
    }
}

/** Abschnitt im Zugangsdaten-Screen: angehakte Bibliotheken und Einstieg in die Auswahl. */
@Composable
fun GeniosSection(viewModel: GeniosViewModel, modifier: Modifier = Modifier) {
    val libraries by viewModel.libraries.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val loadError by viewModel.loadError.collectAsState()
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.AccountBalance, contentDescription = null)
            Text(stringResource(R.string.genios_title), style = MaterialTheme.typography.titleMedium)
        }
        // Immer sichtbar: Fehlt die Liste, steht hier der Grund.
        if (libraries.isNotEmpty()) {
            libraries.filter { it.id in selectedIds }.forEach {
                Text(it.name, style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = { showPicker = true }) { Text(stringResource(R.string.onboarding_genios_choose)) }
        } else {
            val error = loadError
            if (error != null) {
                Text(
                    error.userMessage(context) ?: error.toString(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                CircularProgressIndicator()
            }
        }
        Text(
            stringResource(R.string.genios_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showPicker) GeniosLibraryPickerDialog(viewModel, onDismiss = { showPicker = false })
}

/** Bibliotheken mit GENIOS eBib zum Anhaken, mit Suche; die angehakten stehen oben. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeniosLibraryPickerDialog(viewModel: GeniosViewModel, onDismiss: () -> Unit) {
    val libraries by viewModel.libraries.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    // Beim Öffnen Angehaktes steht oben. Fest, damit beim Antippen keine Zeile wegspringt.
    val pinned = remember { viewModel.selectedIds.value.toSet() }
    LaunchedEffect(Unit) { viewModel.refresh() }

    val needle = query.trim()
    val matches = remember(libraries, needle) {
        libraries.filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) }
            .sortedBy { it.id !in pinned }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.genios_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.genios_searchPrompt)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                Text(
                    stringResource(R.string.genios_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (matches.isEmpty()) {
                    Text(stringResource(R.string.genios_noLibraryFound), modifier = Modifier.padding(16.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(matches, key = { it.id }) { library ->
                        val selected = library.id in selectedIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(value = selected, role = Role.Checkbox) { viewModel.toggle(library.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(library.name, modifier = Modifier.weight(1f))
                            Checkbox(checked = selected, onCheckedChange = null)
                        }
                    }
                }
            }
        }
    }
}
