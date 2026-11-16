package app.shutterspeedlabs.prayasnow.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminderDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "reminder_prefs")

/**
 * When a student wants to be reminded.
 *
 * Off by default. A study app that notifies before being asked is uninstalled; the opt-in
 * lives in Profile → Reminders and the worker reads these values, so turning it off stops the
    // next nudge without needing a code change.
 *
 * The hour is the student's local hour, stored as an int so a time-zone change is a display
 * difference rather than a data migration (the same rule the language and content fields use).
 */
data class ReminderSettings(
    val dailyEnabled: Boolean = false,
    val streakEnabled: Boolean = true,
    val resumeEnabled: Boolean = true,
    val hour: Int = 19
)

@Singleton
class ReminderRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val settings: Flow<ReminderSettings> = context.reminderDataStore.data.map { prefs ->
        ReminderSettings(
            dailyEnabled = prefs[KEY_DAILY] ?: false,
            streakEnabled = prefs[KEY_STREAK] ?: true,
            resumeEnabled = prefs[KEY_RESUME] ?: true,
            hour = (prefs[KEY_HOUR] ?: DEFAULT_HOUR).coerceIn(0, 23)
        )
    }

    suspend fun current(): ReminderSettings = settings.first()

    suspend fun setDaily(enabled: Boolean) = edit { it[KEY_DAILY] = enabled }

    suspend fun setStreak(enabled: Boolean) = edit { it[KEY_STREAK] = enabled }

    suspend fun setResume(enabled: Boolean) = edit { it[KEY_RESUME] = enabled }

    suspend fun setHour(hour: Int) = edit { it[KEY_HOUR] = hour.coerceIn(0, 23) }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.reminderDataStore.edit(block)
    }

    private companion object {
        val KEY_DAILY = booleanPreferencesKey("daily_enabled")
        val KEY_STREAK = booleanPreferencesKey("streak_enabled")
        val KEY_RESUME = booleanPreferencesKey("resume_enabled")
        val KEY_HOUR = intPreferencesKey("reminder_hour")
        const val DEFAULT_HOUR = 19
    }
}