package dev.merlin.android.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.merlin.android.models.Article
import dev.merlin.android.models.Reminder
import dev.merlin.android.network.CredentialsStore
import dev.merlin.android.network.MerlinApi
import dev.merlin.android.network.ReminderRequest
import dev.merlin.android.network.ServerReminder
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

/**
 * Äquivalent zu `ReminderService.swift`. Persistiert Reminder in Room und plant Alarme über
 * [AlarmManager] – Android kennt keinen "Termin-Notification"-Mechanismus, daher feuert der Alarm
 * [ReminderBroadcastReceiver], der die Notification baut und den Reminder als `FIRED` markiert.
 *
 * Erinnerungen gelten auf allen Geräten: [sync] schickt lokale Änderungen ([ReminderEntity.dirty])
 * an den Server, übernimmt dessen Liste und plant die Alarme dazu. Der Server benachrichtigt nicht
 * selbst. Gegen einen Server ohne die Routen bleibt alles lokal.
 */
@Singleton
class ReminderService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderDao: ReminderDao,
    private val api: MerlinApi,
    private val credentialsStore: CredentialsStore,
    private val preferencesStore: PreferencesStore,
) {
    private val mutex = Mutex()
    private val notificationManager get() = NotificationManagerCompat.from(context)
    private val alarmManager get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Wartende und seit höchstens einer Stunde fällige Reminder, nach Auslösezeitpunkt sortiert
     * (am nächsten zuerst).
     */
    suspend fun all(): List<Reminder> = mutex.withLock { active().sortedBy { it.triggerAt } }

    /** Der wartende Reminder für einen bestimmten Artikel, oder null. */
    suspend fun reminder(articleId: Int): Reminder? = mutex.withLock { pending().firstOrNull { it.articleId == articleId } }

    suspend fun schedule(article: Article, triggerAtMillis: Long) = schedule(article.id, article.displayTitle, triggerAtMillis)

    /**
     * Ersetzt einen ggf. bestehenden Reminder für den Artikel, plant den Alarm und gleicht ab.
     * Ohne Mitteilungs-Berechtigung wird nichts angelegt.
     */
    suspend fun schedule(articleId: Int, title: String, triggerAtMillis: Long) {
        if (!hasNotificationPermission()) throw ReminderError.PermissionDenied
        mutex.withLock { replace(articleId, title, triggerAtMillis, dirty = true) }
        sync()
    }

    /** Storniert den Reminder eines Artikels (No-op, falls keiner existiert). */
    suspend fun cancel(articleId: Int) {
        mutex.withLock {
            val existing = active().firstOrNull { it.articleId == articleId } ?: return
            cancelAlarm(existing)
            withdrawNotifications { id, _ -> id != articleId }
            reminderDao.upsert(existing.copy(status = Reminder.Status.CANCELLED).toEntity(dirty = true))
        }
        sync()
    }

    /**
     * „Ignorieren“ oder Öffnen aus der Mitteilung: erledigt die Erinnerung mit genau diesem Termin
     * (Unix-Sekunden) auf allen Geräten. Eine inzwischen neu gesetzte bleibt.
     */
    suspend fun dismiss(articleId: Int, remindAt: Long) {
        mutex.withLock {
            notificationManager.cancel(NOTIFICATION_TAG, articleId)
            val entity = reminderDao.getAll().firstOrNull {
                it.articleId == articleId && it.triggerAt / 1000 == remindAt && it.status != Reminder.Status.CANCELLED
            } ?: return
            cancelAlarm(entity.toModel())
            reminderDao.upsert(entity.copy(status = Reminder.Status.CANCELLED, dirty = true))
        }
        sync()
    }

    /** Beim Abmelden: die Erinnerungen gehören zu Artikeln des bisherigen Kontos. */
    suspend fun removeAll() = mutex.withLock {
        pending().forEach(::cancelAlarm)
        withdrawNotifications { _, _ -> false }
        reminderDao.deleteAll()
        preferencesStore.setRemindersSynced(false)
    }

    /** Wird vom [ReminderBroadcastReceiver] aufgerufen, sobald die Notification gepostet wurde. */
    suspend fun markFired(reminderId: String) = mutex.withLock {
        val entity = reminderDao.getById(reminderId) ?: return@withLock
        reminderDao.upsert(entity.copy(status = Reminder.Status.FIRED))
    }

    /** Nach Neustart, App-Update oder geänderter Alarm-Berechtigung: alle wartenden Alarme neu planen. */
    suspend fun rescheduleAll() = mutex.withLock { pending().forEach(::scheduleAlarm) }

    /**
     * Abgleich mit dem Server. Fehler (offline, abgemeldet) lassen den lokalen Stand stehen,
     * der nächste Lauf holt das nach.
     */
    suspend fun sync() = mutex.withLock {
        if (!credentialsStore.isConfigured) return@withLock
        try {
            // Zuerst die Liste: ein Server ohne die Routen antwortet 404, dann bleibt alles lokal.
            api.getReminders()
        } catch (e: HttpException) {
            if (e.code() == 404) preferencesStore.setRemindersSynced(false)
            return@withLock
        } catch (e: IOException) {
            return@withLock
        }
        preferencesStore.setRemindersSynced(true)
        try {
            pushChanges()
            val now = System.currentTimeMillis()
            apply(api.getReminders().reminders.filter { it.remindAt * 1000 > now - Reminder.LIFETIME_MILLIS })
            preferencesStore.loadReminderTimes(api.getSettings())
        } catch (e: IOException) {
            // Nächster Lauf.
        } catch (e: HttpException) {
            // Nächster Lauf.
        }
    }

    private suspend fun pushChanges() {
        val now = System.currentTimeMillis()
        for (entity in reminderDao.getAll().filter { it.dirty }) {
            val response = when {
                // Bei fälligen nur genau diesen Termin löschen („Ignorieren“).
                entity.status == Reminder.Status.CANCELLED -> api.deleteReminder(
                    entity.articleId, (entity.triggerAt / 1000).takeIf { entity.triggerAt <= now },
                )
                // Inzwischen vorbei: der Server nimmt keine Vergangenheit an.
                entity.triggerAt <= now -> null
                else -> api.setReminder(entity.articleId, ReminderRequest(entity.triggerAt / 1000))
            }
            when {
                response == null || response.isSuccessful -> reminderDao.upsert(entity.copy(dirty = false))
                // Artikel gibt es nicht mehr.
                response.code() == 404 -> {
                    cancelAlarm(entity.toModel())
                    reminderDao.upsert(entity.copy(status = Reminder.Status.CANCELLED, dirty = false))
                }
            }
        }
    }

    private suspend fun apply(remote: List<ServerReminder>) {
        val entities = reminderDao.getAll()
        val dirtyArticles = entities.filter { it.dirty }.map { it.articleId }.toSet()
        val local = entities.filter { it.status == Reminder.Status.PENDING }.associateBy { it.articleId }
        val now = System.currentTimeMillis()

        for (item in remote) {
            if (item.articleId in dirtyArticles) continue
            val triggerAt = item.remindAt * 1000
            val existing = local[item.articleId]
            val title = item.title.ifEmpty { item.url }
            val unchanged = existing != null && existing.triggerAt / 1000 == item.remindAt && existing.articleTitle == title
            if (unchanged) continue
            // Vergangenes nicht neu anlegen: es hat hier oder auf einem anderen Gerät schon erinnert.
            if (triggerAt > now) replace(item.articleId, title, triggerAt, dirty = false)
        }

        val remoteTimes = remote.associate { it.articleId to it.remindAt }
        for (entity in entities) {
            if (entity.status == Reminder.Status.CANCELLED) continue
            if (entity.articleId in remoteTimes || entity.articleId in dirtyArticles) continue
            cancelAlarm(entity.toModel())
            reminderDao.upsert(entity.copy(status = Reminder.Status.CANCELLED, dirty = false))
        }
        // Auf anderen Geräten ignoriert, geändert oder abgelaufen: angezeigte Mitteilungen zurückziehen.
        val unsent = entities.filter { it.dirty && it.status != Reminder.Status.CANCELLED }
            .map { it.articleId to it.triggerAt / 1000 }.toSet()
        withdrawNotifications { id, remindAt -> remoteTimes[id] == remindAt || (id to remindAt) in unsent }
    }

    private fun withdrawNotifications(keep: (articleId: Int, remindAt: Long) -> Boolean) {
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications
        for (status in shown) {
            if (status.tag != NOTIFICATION_TAG) continue
            val remindAt = status.notification.extras.getLong(ReminderBroadcastReceiver.EXTRA_REMIND_AT)
            if (!keep(status.id, remindAt)) notificationManager.cancel(NOTIFICATION_TAG, status.id)
        }
    }

    private suspend fun replace(articleId: Int, title: String, triggerAtMillis: Long, dirty: Boolean) {
        for (old in reminderDao.getAll().filter { it.articleId == articleId }) {
            if (old.status != Reminder.Status.CANCELLED) {
                cancelAlarm(old.toModel())
                reminderDao.upsert(old.copy(status = Reminder.Status.CANCELLED, dirty = false))
            } else if (old.dirty) {
                reminderDao.upsert(old.copy(dirty = false))
            }
        }
        val reminder = Reminder(articleId = articleId, articleTitle = title, triggerAt = triggerAtMillis)
        scheduleAlarm(reminder)
        reminderDao.upsert(reminder.toEntity(dirty))
    }

    private suspend fun pending(): List<Reminder> =
        reminderDao.getAll().map { it.toModel() }.filter { it.status == Reminder.Status.PENDING && !it.isExpired() }

    private suspend fun active(): List<Reminder> =
        reminderDao.getAll().map { it.toModel() }.filter { it.status != Reminder.Status.CANCELLED && !it.isExpired() }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return alarmManager.canScheduleExactAlarms()
        }
        return true
    }

    /** Ohne die Erlaubnis für exakte Alarme ein ungefährer: er kann deutlich später kommen. */
    private fun scheduleAlarm(reminder: Reminder) {
        val pendingIntent = pendingIntentFor(reminder)
        if (canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pendingIntent)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pendingIntent)
        }
    }

    private fun cancelAlarm(reminder: Reminder) {
        alarmManager.cancel(pendingIntentFor(reminder))
    }

    private fun pendingIntentFor(reminder: Reminder): PendingIntent {
        val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            putExtra(ReminderBroadcastReceiver.EXTRA_REMINDER_ID, reminder.id)
            putExtra(ReminderBroadcastReceiver.EXTRA_ARTICLE_ID, reminder.articleId)
            putExtra(ReminderBroadcastReceiver.EXTRA_ARTICLE_TITLE, reminder.articleTitle)
            putExtra(ReminderBroadcastReceiver.EXTRA_REMIND_AT, reminder.triggerAt / 1000)
        }
        return PendingIntent.getBroadcast(
            context,
            reminder.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        /** Kennzeichnet die Erinnerungs-Mitteilungen; ihre ID ist die Artikel-ID. */
        const val NOTIFICATION_TAG = "merlin_reminder"
    }
}
