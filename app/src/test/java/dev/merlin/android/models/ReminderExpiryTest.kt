package dev.merlin.android.models

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderExpiryTest {
    private val now = 10_000_000L
    private fun at(triggerAt: Long) = Reminder(articleId = 1, articleTitle = "a", triggerAt = triggerAt)

    @Test
    fun dueForOneHourThenExpired() {
        assertFalse(at(now + 1).isDue(now))
        assertTrue(at(now).isDue(now))
        assertFalse(at(now - Reminder.LIFETIME_MILLIS + 1).isExpired(now))
        assertTrue(at(now - Reminder.LIFETIME_MILLIS).isExpired(now))
    }
}
