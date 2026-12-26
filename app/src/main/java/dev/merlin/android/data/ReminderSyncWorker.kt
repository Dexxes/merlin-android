package dev.merlin.android.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Holt etwa alle 15 Minuten (dem kürzesten Intervall von WorkManager) die Erinnerungen, die auf
 * anderen Geräten gesetzt oder gelöscht wurden. Einen Push-Dienst gibt es bewusst nicht.
 */
@HiltWorker
class ReminderSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val reminderService: ReminderService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { reminderService.sync() }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("reminder_sync", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
