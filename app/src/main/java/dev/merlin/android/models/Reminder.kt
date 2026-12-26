package dev.merlin.android.models

import java.util.UUID

/**
 * Äquivalent zu `Reminder.swift`. [triggerAt]/[createdAt] als Epoch-Millis
 * statt `Date`, da das direkt mit `AlarmManager`/`WorkManager` weiterverwendet
 * werden kann (siehe ReminderService-Portierung).
 */
data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val articleId: Int,
    val articleTitle: String,
    var triggerAt: Long,
    var status: Status = Status.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun isDue(now: Long = System.currentTimeMillis()) = triggerAt <= now

    /** Eine Stunde nach dem Termin wird die Erinnerung nirgends mehr angezeigt. */
    fun isExpired(now: Long = System.currentTimeMillis()) = triggerAt <= now - LIFETIME_MILLIS

    companion object {
        /** Dieselbe Frist wie auf dem Server und in den anderen Clients. */
        const val LIFETIME_MILLIS = 60 * 60 * 1000L
    }

    enum class Status {
        PENDING,
        FIRED,
        CANCELLED,
    }
}
