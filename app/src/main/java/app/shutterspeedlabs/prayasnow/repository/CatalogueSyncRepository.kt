package app.shutterspeedlabs.prayasnow.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.catalogueSyncDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "catalogue_sync_prefs")

/**
 * Persists when the content catalogue last synced from Firestore.
 *
 * The catalogue is device-global (exams/tests/questions, not per user), so one
 * timestamp per install is enough. HomeViewModel reads [isStale] on cold start and
 * only re-reads exams+tests from Firestore when the catalogue has never synced or
 * the last sync is older than [MAX_AGE_HOURS]; a plain cold-start sync on every
 * launch was a full catalogue re-read for content that changes rarely.
 */
@Singleton
class CatalogueSyncRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * True when the catalogue must be re-read from Firestore: never synced (timestamp 0,
     * e.g. a fresh install) or the last successful sync is older than [MAX_AGE_HOURS].
     */
    suspend fun isStale(): Boolean {
        val last = context.catalogueSyncDataStore.data
            .map { it[KEY_LAST_SYNC_MS] ?: 0L }
            .first()
        if (last == 0L) return true
        return System.currentTimeMillis() - last >= MAX_AGE_HOURS * 60 * 60 * 1000
    }

    /** Records a successful sync. A failed sync must not update the timestamp, or the
     *  next launch would skip the retry until the age window elapses. */
    suspend fun markSynced() {
        context.catalogueSyncDataStore.edit { it[KEY_LAST_SYNC_MS] = System.currentTimeMillis() }
    }

    private companion object {
        val KEY_LAST_SYNC_MS = longPreferencesKey("last_sync_ms")
        const val MAX_AGE_HOURS = 6L
    }
}