package dev.merlin.android.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.tts.OfflineAudioStore
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Größe des lokalen Speichers für die Anzeige in den Einstellungen (Pendant zu
 * `LocalStorageService.swift`): `cacheDir` (Bilder, PDFs, geteilte Dateien), die
 * Room-Datenbank (Artikel, Markierungen) und das heruntergeladene Vorlese-Audio.
 */
@Singleton
class LocalStorageService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val offlineAudioStore: OfflineAudioStore,
) {
    suspend fun totalCacheBytes(): Long = withContext(Dispatchers.IO) {
        val database = context.getDatabasePath(DatabaseModule.DATABASE_NAME)
        val databaseBytes = listOf("", "-wal", "-shm").sumOf { File(database.path + it).length() }
        size(context.cacheDir) + size(offlineAudioStore.directory) + databaseBytes
    }

    private fun size(directory: File): Long =
        directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
