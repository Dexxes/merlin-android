package dev.merlin.android.models

import java.util.Calendar

/** Uhrzeiten ("HH:mm", Ortszeit) der Schnellauswahl, auf allen Geräten gleich (`/api/settings`). */
data class ReminderTimes(
    val evening: String = "18:00",
    val morning: String = "09:00",
    val weekend: String = "10:00",
    val nextWeek: String = "09:00",
)

enum class QuickReminder { TONIGHT, TOMORROW, WEEKEND, NEXT_WEEK }

/**
 * Dieselben Regeln wie in Weboberfläche, iOS und den Browser-Erweiterungen: „Heute Abend“ entfällt,
 * wenn die Zeit vorbei ist, „Wochenende“ ist der nächste Samstag mit der Zeit in der Zukunft,
 * „Nächste Woche“ der nächste Montag nach heute.
 */
fun quickReminderChoices(times: ReminderTimes, now: Long = System.currentTimeMillis()): List<Pair<QuickReminder, Long>> {
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val weekday = today.get(Calendar.DAY_OF_WEEK)

    fun at(dayOffset: Int, time: String): Long {
        val parts = time.split(":")
        return (today.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, parts.getOrNull(0)?.toIntOrNull() ?: 9)
            set(Calendar.MINUTE, parts.getOrNull(1)?.toIntOrNull() ?: 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val toSaturday = (Calendar.SATURDAY - weekday + 7) % 7
    val weekend = at(toSaturday, times.weekend).let { if (it <= now) at(toSaturday + 7, times.weekend) else it }
    val toMonday = ((Calendar.MONDAY - weekday + 7) % 7).let { if (it == 0) 7 else it }

    return listOf(
        QuickReminder.TONIGHT to at(0, times.evening),
        QuickReminder.TOMORROW to at(1, times.morning),
        QuickReminder.WEEKEND to weekend,
        QuickReminder.NEXT_WEEK to at(toMonday, times.nextWeek),
    ).filter { it.second > now }
}

/** So kurz vor der Erinnerung gleichen andere Geräte vielleicht nicht mehr rechtzeitig ab. */
const val REMINDER_SYNC_HINT_MILLIS = 30 * 60 * 1000L
