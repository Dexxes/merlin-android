package dev.merlin.android.models

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderTimesTest {

    private fun at(day: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, day, hour, minute)
    }.timeInMillis

    private fun choices(now: Long) = quickReminderChoices(ReminderTimes(), now).toMap()

    @Test
    fun `friday noon offers all four`() {
        // 25.12.2026 ist ein Freitag.
        val result = choices(at(25, 12))
        assertEquals(at(25, 18), result[QuickReminder.TONIGHT])
        assertEquals(at(26, 9), result[QuickReminder.TOMORROW])
        assertEquals(at(26, 10), result[QuickReminder.WEEKEND])
        assertEquals(at(28, 9), result[QuickReminder.NEXT_WEEK])
    }

    @Test
    fun `saturday afternoon moves weekend and drops nothing but the evening`() {
        val result = choices(at(26, 19))
        assertEquals(null, result[QuickReminder.TONIGHT])
        assertEquals(at(33, 10), result[QuickReminder.WEEKEND])
    }

    @Test
    fun `monday jumps to the following monday`() {
        assertEquals(at(35, 9), choices(at(28, 8))[QuickReminder.NEXT_WEEK])
    }
}
