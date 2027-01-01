package dev.merlin.android.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.BuildConfig
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.di.ApplicationScope
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Ein neueres GitHub-Release mit APK. */
data class AppUpdate(val version: String, val url: String, val size: Long)

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data object UpToDate : UpdateState()
    data object CheckFailed : UpdateState()
    data class Available(val update: AppUpdate) : UpdateState()
    data class Downloading(val update: AppUpdate, val percent: Int) : UpdateState()
    /** [needsPermission]: Android lässt Merlin noch keine Apps installieren. */
    data class Ready(val update: AppUpdate, val file: File, val needsPermission: Boolean = false) : UpdateState()
    data object DownloadFailed : UpdateState()
    data object InstallFailed : UpdateState()
}

@Serializable
private data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
private data class GitHubAsset(
    val name: String,
    val size: Long,
    @SerialName("browser_download_url") val downloadUrl: String,
)

/**
 * Update-Prüfung gegen die GitHub-Releases, Download und Start der Installation.
 *
 * F-Droid erlaubt Selbst-Updates nur nach ausdrücklicher Zustimmung: Ohne den (ab Werk
 * ausgeschalteten) Schalter unter Einstellungen → Über gibt es hier keine Anfrage an GitHub.
 * Installiert wird über den Android-Installer, der nur APKs mit derselben Signatur annimmt.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) {
    // Eigener Client: der App-Client hängt Server-URL und Zugangsdaten an jede Anfrage.
    private val client by lazy { OkHttpClient() }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null
    private var lastAutoCheck: Long? = null

    /**
     * Nicht im Play-Build (verbietet Selbst-Updates), nicht bei Installation aus Google Play und
     * nicht vor Android 7, dessen Installer keine `content://`-Adressen öffnet.
     */
    val isSupported: Boolean by lazy {
        BuildConfig.SELF_UPDATE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && installer() != PLAY_STORE
    }

    /** Beim Öffnen der App: höchstens einmal am Tag, nur wenn eingeschaltet. */
    fun checkAutomatically() {
        if (!isSupported) return
        scope.launch {
            if (!preferencesStore.updateChecksEnabled.first()) return@launch
            val now = System.currentTimeMillis()
            if (now - preferencesStore.lastUpdateCheck.first() in 0 until CHECK_INTERVAL_MILLIS) return@launch
            check(manual = false)
        }
    }

    /** [manual]: Ergebnis und Fehler auch dann zeigen, wenn es kein Update gibt. */
    @Synchronized
    fun check(manual: Boolean = true) {
        if (!isSupported || job?.isActive == true || _state.value is UpdateState.Ready) return
        job = scope.launch {
            if (manual) _state.value = UpdateState.Checking
            try {
                val update = latestUpdate()
                preferencesStore.setLastUpdateCheck(System.currentTimeMillis())
                _state.value = when {
                    update != null -> UpdateState.Available(update)
                    manual -> UpdateState.UpToDate
                    else -> UpdateState.Idle
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = if (manual) UpdateState.CheckFailed else UpdateState.Idle
            }
        }
    }

    @Synchronized
    fun download(update: AppUpdate) {
        if (job?.isActive == true) return
        _state.value = UpdateState.Downloading(update, 0)
        job = scope.launch {
            try {
                val file = fetch(update)
                _state.value = UpdateState.Ready(update, file)
                install()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                folder().deleteRecursively()
                _state.value = UpdateState.DownloadFailed
            }
        }
    }

    /** Öffnet den Android-Installer bzw. zuerst die Einstellung, die Merlin das Installieren erlaubt. */
    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                // Erst nur den Hinweis zeigen, beim zweiten Tippen in die Einstellungen springen.
                if (ready.needsPermission) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } else {
                    _state.value = ready.copy(needsPermission = true)
                }
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", ready.file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, APK_MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            _state.value = UpdateState.InstallFailed
        }
    }

    /** Dialog schließen; ein laufender Download bricht ab. */
    @Synchronized
    fun dismiss() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    private fun latestUpdate(): AppUpdate? {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Merlin-Android")
            .build()
        val release = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            json.decodeFromString<GitHubRelease>(response.body.string())
        }
        val version = release.tagName.removePrefix("v")
        if (!isNewerVersion(version, BuildConfig.VERSION_NAME)) return null
        val apk = release.assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
        return AppUpdate(version, apk.downloadUrl, apk.size)
    }

    private fun folder() = File(context.cacheDir, DOWNLOADS_FOLDER)

    private suspend fun fetch(update: AppUpdate): File {
        val folder = folder()
        folder.deleteRecursively()
        folder.mkdirs()
        val file = File(folder, "merlin-update.apk")
        client.newCall(Request.Builder().url(update.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = SystemClock.elapsedRealtime()
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                        done += read
                        if (update.size > 0 && SystemClock.elapsedRealtime() - shown >= 200) {
                            shown = SystemClock.elapsedRealtime()
                            _state.value = UpdateState.Downloading(update, (done * 100 / update.size).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
        }
        coroutineContext.ensureActive()
        if (update.size > 0 && file.length() != update.size) throw IOException("Incomplete download")
        val info: PackageInfo? = context.packageManager.getPackageArchiveInfo(file.path, 0)
        if (info?.packageName != context.packageName) throw IOException("Not a Merlin APK")
        return file
    }

    @Suppress("DEPRECATION")
    private fun installer(): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            context.packageManager.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()

    private companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/Dexxes/merlin-android/releases/latest"
        /** Muss zu `res/xml/file_paths.xml` passen. */
        const val DOWNLOADS_FOLDER = "merlin-update"
        const val APK_MIME = "application/vnd.android.package-archive"
        const val PLAY_STORE = "com.android.vending"
        const val CHECK_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L
    }
}
