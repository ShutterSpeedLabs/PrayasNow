package app.shutterspeedlabs.prayasnow.notify

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.shutterspeedlabs.prayasnow.work.ReminderWorker
import java.util.concurrent.TimeUnit

/**
 * Schedules the reminder check.
 *
 * Periodic at WorkManager's minimum interval (15 minutes), which is coarse by design: a
 * reminder that fires "around 7 pm" is fine, and a shorter interval would drain battery for
 * no user-visible gain. The worker itself decides whether anything is actually due, so a
 * frequent check costs one Room read and usually no notification.
 */
object Reminders {

    /**
     * Registers the periodic check. Idempotent: re-registering replaces the existing
     * schedule rather than adding a second one.
     *
     * No network constraint: the worker reads only Room, so it must run offline — a student
     * on a train is exactly who needs a reminder to sync later.
     */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(CHECK_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setConstraints(
                androidx.work.Constraints.Builder()
                    // Battery not low: a reminder that drains the last 5% is not welcome.
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            // KEEP, not UPDATE: the app has no per-run parameters to change, and UPDATE
            // would reset the period on every launch, so a student opening the app hourly
                            // would never actually be checked.
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private const val WORK_NAME = "prayasnow_reminders"
    private const val CHECK_INTERVAL_MINUTES = 15L
}