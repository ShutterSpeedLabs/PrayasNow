package app.shutterspeedlabs.prayasnow.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.time.ZoneId
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.OfflineJson
import app.shutterspeedlabs.prayasnow.data.ReminderContext
import app.shutterspeedlabs.prayasnow.data.ReminderKind
import app.shutterspeedlabs.prayasnow.data.calculateStats
import app.shutterspeedlabs.prayasnow.data.chooseReminder
import app.shutterspeedlabs.prayasnow.notify.Notifications
import app.shutterspeedlabs.prayasnow.repository.ReminderRepository

/**
 * Decides whether a reminder is due, and posts it.
 *
 * Scheduled periodically (WorkManager's minimum is 15 minutes), so this runs a few times an
 * hour and must be cheap: it reads Room, never Firestore, and exits immediately when the
 * student has asked for nothing.
 *
 * The *decision* is a pure function (`chooseReminder`) so it can be unit-tested; this class
 * only gathers the inputs and renders the result.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val database: AppDatabase,
    private val reminders: ReminderRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = reminders.current()
        if (!settings.dailyEnabled && !settings.streakEnabled && !settings.resumeEnabled) {
            return Result.success()
        }

        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        val appContext = applicationContext

        // The DAO returns mirror rows; decode them the way the repository does.
        val attempts = database.userDataDao().attemptsOnce(uid).mapNotNull { row ->
            runCatching { OfflineJson.decodeAttempt(row.payloadJson) }.getOrNull()
        }
        val stats = calculateStats(attempts, database.userDataDao().bookmarkCountOnce(uid))

        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val submittedToday = attempts.any {
            Instant.ofEpochMilli(it.submittedAtMs).atZone(zone).toLocalDate() == today
        }

        // A run untouched for an hour is abandoned; one the student is answering now is not.
        val stale = database.userDataDao().staleSessions(uid, now - STALE_AFTER_MS)
        val active = database.userDataDao().activeSessions(uid)

        val kind = chooseReminder(
            ReminderContext(
                streakDays = stats.streakDays,
                submittedToday = submittedToday,
                localHour = Instant.ofEpochMilli(now).atZone(zone).hour,
                dailyEnabled = settings.dailyEnabled,
                streakEnabled = settings.streakEnabled,
                resumeEnabled = settings.resumeEnabled,
                // Resume is offered only when a run is genuinely stale AND nothing is being
                // answered right now, so the student mid-test is not interrupted.
                hasStaleSession = stale.isNotEmpty() && active.isEmpty(),
                reminderHour = settings.hour
            )
        )

        when (kind) {
            ReminderKind.STREAK_AT_RISK -> Notifications.post(
                appContext,
                Notifications.Channel.STREAK,
                Notifications.Ids.STREAK_AT_RISK,
                appContext.getString(R.string.notify_streak_title, stats.streakDays),
                appContext.getString(R.string.notify_streak_body)
            )

            ReminderKind.DAILY_QUIZ -> Notifications.post(
                appContext,
                Notifications.Channel.DAILY,
                Notifications.Ids.DAILY_QUIZ,
                appContext.getString(R.string.notify_daily_title),
                appContext.getString(R.string.notify_daily_body)
            )

            ReminderKind.RESUME_TEST -> Notifications.post(
                appContext,
                Notifications.Channel.RESUME,
                Notifications.Ids.RESUME_TEST,
                appContext.getString(R.string.notify_resume_title),
                appContext.getString(R.string.notify_resume_body)
            )

            ReminderKind.NONE -> Unit
        }
        return Result.success()
    }

    private companion object {
        /** A run left untouched this long is "abandoned" rather than "in progress". */
        const val STALE_AFTER_MS = 60 * 60 * 1000L
    }
}