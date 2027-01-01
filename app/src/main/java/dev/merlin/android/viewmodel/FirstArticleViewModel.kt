package dev.merlin.android.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.R
import dev.merlin.android.data.ArticleCacheService
import dev.merlin.android.data.FirstRunStore
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.data.UnsupportedSiteException
import dev.merlin.android.data.createCheckedArticle
import dev.merlin.android.data.userMessage
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.stats.StatsService
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Schritt „Dein erster Artikel“: eine Adresse speichern oder auf später verschieben. */
@HiltViewModel
class FirstArticleViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: MerlinApi,
    private val articleCacheService: ArticleCacheService,
    private val statsService: StatsService,
    private val firstRunStore: FirstRunStore,
    preferencesStore: PreferencesStore,
) : ViewModel() {

    val accentColorHex = preferencesStore.accentProgressColorHex

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun clearError() {
        _error.value = null
    }

    fun later() = firstRunStore.setStep(FirstRunStore.Step.DONE)

    fun save(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || _isSaving.value) return
        _isSaving.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                val article = api.createCheckedArticle(trimmed, emptyList())
                statsService.reportLocation(article.id, "save")
                articleCacheService.upsert(article)
                later()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = when (e) {
                    is UnsupportedSiteException -> e.userMessage(context)
                    is IOException -> context.getString(R.string.firstRun_connect_offline)
                    else -> null
                } ?: context.getString(R.string.api_error_unknown)
            } finally {
                _isSaving.value = false
            }
        }
    }
}
