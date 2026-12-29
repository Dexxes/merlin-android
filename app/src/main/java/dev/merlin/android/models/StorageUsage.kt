package dev.merlin.android.models

import kotlinx.serialization.Serializable

/** Antwort von `GET /api/storage`: Speicherverbrauch des Nutzers in der Server-Datenbank (wie iOS). */
@Serializable
data class StorageUsage(val totalBytes: Long)
