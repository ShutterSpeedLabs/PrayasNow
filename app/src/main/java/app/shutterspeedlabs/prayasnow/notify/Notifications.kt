package app.shutterspeedlabs.prayasnow.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.shutterspeedlabs.prayasnow.MainActivity
import app.shutterspeedlabs.prayasnow.R

/**
 * Notification channels and posting.
 *
 * One channel per *kind* of interruption, so a student can silence "daily quiz" without
 * also losing "your streak is at risk" — the distinction matters because one is a nudge and
 * the other is a loss warning.
 *
 * Nothing here schedules anything. Deciding *whether* to notify is the worker's job
 * (`ReminderWorker`); this class only knows how to render and deliver a notification the
 * worker has already decided to send.
 */
object Notifications {

    /** The channel a reminder posts on. Idempotent: creating it twice is harmless. */
    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        CHANNELS.forEach { spec ->
            manager.createNotificationChannel(
                NotificationChannel(spec.id, context.getString(spec.nameRes), spec.importance).apply {
                    description = context.getString(spec.descriptionRes)
                    // Silent by default: a reminder that buzzes twice a day is uninstalled.
                    // The student opts into sound per channel in system settings.
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
    }

    /**
     * True when the app may post. On Android 13+ this is a runtime permission the student
     * can revoke at any time, so it is checked at the moment of posting rather than assumed.
     */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Posts a reminder. Returns false when the permission is missing, which the caller uses
     * to fall back to an in-app surface rather than dropping the reminder silently.
     */
    fun post(
        context: Context,
        channel: Channel,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        if (!canPost(context)) return false
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancel(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    /** Notification ids are namespaced by kind so a cancel cannot hit the wrong one. */
    object Ids {
        const val DAILY_QUIZ = 1_001
        const val STREAK_AT_RISK = 1_002
        const val RESUME_TEST = 1_003
    }

    enum class Channel(
        val id: String,
        val nameRes: Int,
        val descriptionRes: Int,
        val importance: Int
    ) {
        DAILY(
            "daily_quiz",
            R.string.notify_channel_daily,
            R.string.notify_channel_daily_desc,
            NotificationManager.IMPORTANCE_DEFAULT
        ),
        STREAK(
            "streak",
            R.string.notify_channel_streak,
            R.string.notify_channel_streak_desc,
            NotificationManager.IMPORTANCE_DEFAULT
        ),
        RESUME(
            "resume",
            R.string.notify_channel_resume,
            R.string.notify_channel_resume_desc,
            NotificationManager.IMPORTANCE_DEFAULT
        )
    }

    private val CHANNELS = Channel.entries.toList()
}