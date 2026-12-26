package dev.merlin.android.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.merlin.android.MainActivity
import dev.merlin.android.R
import dev.merlin.android.models.Reminder
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Vom [AlarmManager]-Alarm ausgelöster Empfänger – Android kennt anders als
 * `UNCalendarNotificationTrigger` (iOS) keine vom System selbst gepostete
 * Termin-Notification, daher baut/postet dieser Receiver sie manuell und
 * markiert den Reminder anschließend als `FIRED` (Äquivalent zu
 * `AppDelegate.userNotificationCenter(didReceive:)` + `ReminderService.markFired`).
 */
@AndroidEntryPoint
class ReminderBroadcastReceiver : BroadcastReceiver() {

    @Inject
    lateinit var reminderService: ReminderService

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val articleId = intent.getIntExtra(EXTRA_ARTICLE_ID, -1)
        val articleTitle = intent.getStringExtra(EXTRA_ARTICLE_TITLE) ?: return
        if (articleId == -1) return

        val remindAt = intent.getLongExtra(EXTRA_REMIND_AT, System.currentTimeMillis() / 1000)
        // Ein ungefährer Alarm kann stark verspätet kommen: nach einer Stunde nichts mehr zeigen.
        val remaining = remindAt * 1000 + Reminder.LIFETIME_MILLIS - System.currentTimeMillis()
        if (remaining > 0) {
            ensureChannel(context)
            postNotification(context, articleId, articleTitle, remindAt, remaining)
        }

        // onReceive läuft synchron auf dem Main-Thread – goAsync() hält den
        // Receiver-Prozess am Leben, bis die suspend-Persistenz fertig ist.
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminderService.markFired(reminderId)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postNotification(context: Context, articleId: Int, articleTitle: String, remindAt: Long, remaining: Long) {
        // Deep-Link: MainActivity öffnet direkt den Artikel (Äquivalent zu
        // AppNavigator.articleIdToOpen, gesetzt über den Intent-Extra) und erledigt die Erinnerung.
        // `data` hält die PendingIntents der Erinnerungen auseinander.
        val target = Uri.parse("merlin-reminder://$articleId/$remindAt")
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = target
            putExtra(MainActivity.EXTRA_OPEN_ARTICLE_ID, articleId)
            putExtra(MainActivity.EXTRA_DISMISS_REMIND_AT, remindAt)
        }
        val open = PendingIntent.getActivity(
            context,
            articleId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissIntent = Intent(context, ReminderDismissReceiver::class.java).apply {
            data = target
            putExtra(EXTRA_ARTICLE_ID, articleId)
            putExtra(EXTRA_REMIND_AT, remindAt)
        }
        val dismiss = PendingIntent.getBroadcast(
            context,
            articleId,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Der Satz endet mit einem Doppelpunkt, der Name des Gespeicherten folgt darauf.
        val text = "${context.getString(R.string.reminders_notification_body)} $articleTitle"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            // Platzhalter-Icon, bis ein eigenes App-/Statusbar-Icon hinterlegt ist
            // (siehe Structure.md "Bekannte offene Punkte").
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Merlin")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.reminders_action_open), open)
            .addAction(0, context.getString(R.string.reminders_action_dismiss), dismiss)
            .addExtras(Bundle().apply { putLong(EXTRA_REMIND_AT, remindAt) })
            .setTimeoutAfter(remaining)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(ReminderService.NOTIFICATION_TAG, articleId, notification)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Bewusst auch bei bestehendem Kanal aufrufen: Android übernimmt dann Name und
        // Beschreibung neu, sodass sie nach einem Sprachwechsel zur App-Sprache passen.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminders_list_title),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.android_reminders_channelDescription)
            },
        )
    }

    companion object {
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_ARTICLE_ID = "article_id"
        const val EXTRA_ARTICLE_TITLE = "article_title"
        const val EXTRA_REMIND_AT = "remind_at"
        private const val CHANNEL_ID = "merlin_reminders"
    }
}
