package dev.merlin.android.ui.firstrun

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.R
import dev.merlin.android.viewmodel.FirstArticleViewModel
import kotlinx.coroutines.launch

/** Schritt „Dein erster Artikel“: erklärt das Teilen und speichert eine eingefügte Adresse. */
@Composable
fun FirstArticleScreen(viewModel: FirstArticleViewModel = hiltViewModel()) {
    val accentHex by viewModel.accentColorHex.collectAsState(initial = "#FF3B30")
    val isSaving by viewModel.isSaving.collectAsState()
    val error by viewModel.error.collectAsState()
    var url by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    FirstRunPage(
        accentHex = accentHex,
        topBar = {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = viewModel::later, enabled = !isSaving) {
                Text(stringResource(R.string.firstRun_article_later))
            }
        },
        bottom = {
            FirstRunButton(
                stringResource(R.string.firstRun_article_save),
                onClick = { viewModel.save(url) },
                enabled = url.isNotBlank(),
                busy = isSaving,
            )
        },
    ) {
        FirstRunTitle(stringResource(R.string.firstRun_article_title))
        Text(
            stringResource(R.string.firstRun_article_shareAndroid),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
        ShareIllustration(Modifier.padding(top = 16.dp))
        Text(
            stringResource(R.string.firstRun_article_orPaste),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
        OutlinedTextField(
            value = url,
            onValueChange = {
                url = it
                viewModel.clearError()
            },
            label = { Text(stringResource(R.string.firstRun_article_linkLabel)) },
            placeholder = { Text("https://…") },
            singleLine = true,
            isError = error != null,
            enabled = !isSaving,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { viewModel.save(url) }),
            trailingIcon = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        scope.launch {
                            val text = clipboard.getClipEntry()?.clipData
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                            if (!text.isNullOrEmpty()) {
                                url = text
                                viewModel.clearError()
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.firstRun_article_paste))
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
