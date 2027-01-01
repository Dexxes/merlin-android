package dev.merlin.android.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room-Datenbank für Abschnitt 4 (Persistenz/Offline-First). Bündelt
 * Artikel-Cache, Bild-Cache-Index und Offline-Mutation-Queue in einer Datei,
 * analog zu den separaten aber gemeinsam im App-Sandbox liegenden
 * `article-cache.json`/`img-index.json`/`merlin_pending_mutations_v1` auf iOS.
 */
@Database(
    entities = [
        ArticleEntity::class,
        ImageCacheIndexEntity::class,
        PendingMutationEntity::class,
        ReminderEntity::class,
        HighlightEntity::class,
        PendingHighlightMutationEntity::class,
    ],
    // v3 → v4: ArticleEntity.cachedAt ergänzt (Offline-Retention-Einstellung),
    // destruktiver Fallback wie bei v1 → v2 – reiner Cache, verlustfrei neu befüllbar.
    // v4 → v5: PendingMutationEntity.tagIdsJson (volles Ziel-Tag-Set) durch
    // addTagIdsJson/removeTagIdsJson (Delta) ersetzt, um einen Tag-Overwrite-Bug
    // zu fixen (siehe Doc-Kommentar dort). Destruktiver Fallback: verlorene
    // Zeilen sind höchstens einzelne noch nicht synchronisierte Offline-Edits.
    // v5 → v6: ReminderEntity.dirty (Abgleich mit dem Server), echte Migration
    // ([MIGRATION_5_6]), damit bestehende Erinnerungen erhalten bleiben.
    // v6 → v7: PendingMutationEntity.contextJson (Lesestatistik), [MIGRATION_6_7].
    version = 7,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun articleDao(): ArticleDao
    abstract fun imageCacheIndexDao(): ImageCacheIndexDao
    abstract fun mutationDao(): MutationDao
    abstract fun reminderDao(): ReminderDao
    abstract fun highlightDao(): HighlightDao
    abstract fun pendingHighlightMutationDao(): PendingHighlightMutationDao
}

/** Bestehende wartende Erinnerungen gelten als noch nicht hochgeladen, der erste Abgleich holt das nach. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reminders ADD COLUMN dirty INTEGER NOT NULL DEFAULT 1")
        db.execSQL("UPDATE reminders SET dirty = 0 WHERE status != 'PENDING'")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE pending_mutations ADD COLUMN contextJson TEXT")
    }
}
