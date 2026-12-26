package dev.merlin.android.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Knopf „Ignorieren“ an der Erinnerungs-Mitteilung. */
@AndroidEntryPoint
class ReminderDismissReceiver : BroadcastReceiver() {

    @Inject
    lateinit var reminderService: ReminderService

    override fun onReceive(context: Context, intent: Intent) {
        val articleId = intent.getIntExtra(ReminderBroadcastReceiver.EXTRA_ARTICLE_ID, -1)
        val remindAt = intent.getLongExtra(ReminderBroadcastReceiver.EXTRA_REMIND_AT, 0)
        if (articleId == -1 || remindAt == 0L) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminderService.dismiss(articleId, remindAt)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
