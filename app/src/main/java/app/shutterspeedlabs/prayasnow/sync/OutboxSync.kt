package app.shutterspeedlabs.prayasnow.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.Bookmark
import app.shutterspeedlabs.prayasnow.data.OfflineJson
import app.shutterspeedlabs.prayasnow.data.OutboxEntry
import app.shutterspeedlabs.prayasnow.data.OutboxKind
import app.shutterspeedlabs.prayasnow.data.QuestionNote
import app.shutterspeedlabs.prayasnow.data.TestSession
import app.shutterspeedlabs.prayasnow.repository.ApiService
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The write half of the offline mirror. Queued entries are drained into the PrayasNow
 * website API (PostgreSQL) in timestamp order instead of Firestore.
 *
 * Rooms stays the offline cache; this service only changes where queued writes are
 * delivered when connectivity returns. Firebase Auth is still the identity provider:
 * ApiService sends the Firebase ID token on every request so the API isolates data by
 * `firebase_uid`.
 */
@Singleton
class OutboxSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val api: ApiService,
    private val auth: FirebaseAuth
) {
    suspend fun enqueueSession(uid: String, session: TestSession) = put(
        uid = uid,
        kind = OutboxKind.SESSION,
        docId = session.testId,
        payload = OfflineJson.encodeSession(session)
    )

    suspend fun enqueueSessionReset(uid: String, testId: String) = put(
        uid = uid,
        kind = OutboxKind.SESSION_RESET,
        docId = testId,
        payload = ""
    )

    suspend fun enqueueAttempt(uid: String, attempt: Attempt) = put(
        uid = uid,
        kind = OutboxKind.ATTEMPT,
        docId = attempt.attemptId,
        payload = OfflineJson.encodeAttempt(attempt)
    )

    suspend fun enqueueBookmarkAdd(uid: String, bookmark: Bookmark) = put(
        uid = uid,
        kind = OutboxKind.BOOKMARK_ADD,
        docId = bookmark.questionId,
        payload = OfflineJson.encodeBookmark(bookmark)
    )

    suspend fun enqueueBookmarkRemove(uid: String, questionId: String) = put(
        uid = uid,
        kind = OutboxKind.BOOKMARK_REMOVE,
        docId = questionId,
        payload = ""
    )

    suspend fun enqueueNote(uid: String, note: QuestionNote) = put(
        uid = uid,
        kind = OutboxKind.NOTE,
        docId = note.questionId,
        payload = OfflineJson.encodeNote(note)
    )

    suspend fun enqueueNoteRemove(uid: String, questionId: String) = put(
        uid = uid,
        kind = OutboxKind.NOTE_REMOVE,
        docId = questionId,
        payload = ""
    )

    /** Adds a connected worker, appending after any flush that is already in flight. */
    fun schedule() {
        if (auth.currentUser == null) return
        val request = OneTimeWorkRequestBuilder<OutboxWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Drains the current user's queue. False means some entry failed and should retry. */
    suspend fun flush(): Boolean = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid ?: return@withContext true
        val dao = database.outboxDao()

        repeat(MAX_BATCHES) {
            val batch = dao.pending(uid, BATCH_SIZE)
            if (batch.isEmpty()) return@withContext true

            for (entry in batch) {
                val failure = runCatching { apply(entry) }.exceptionOrNull()
                if (failure == null) {
                    dao.delete(entry.id)
                    continue
                }
                if (isPermanent(failure)) {
                    Log.w(TAG, "Dropping ${entry.kind} entry ${entry.id}: rejected", failure)
                    dao.delete(entry.id)
                    continue
                }
                dao.countFailure(entry.id)
                val attempts = dao.attempts(entry.id) ?: 0
                if (attempts >= MAX_ATTEMPTS) {
                    Log.w(TAG, "Dropping ${entry.kind} entry ${entry.id} after $attempts attempts", failure)
                    dao.delete(entry.id)
                    continue
                }
                return@withContext false
            }
        }
        dao.pendingCount(uid) == 0
    }

    private suspend fun apply(entry: OutboxEntry) {
        val kind = OutboxKind.valueOf(entry.kind)
        if (kind == OutboxKind.SESSION) {
            val session = OfflineJson.decodeSession(entry.payloadJson)
            if (session == null) {
                database.outboxDao().delete(entry.id)
                return
            }
        }
        val ok = api.deliver(kind, entry.uid, entry.docId, entry.payloadJson)
        if (!ok) throw OutboxDeliveryException("API did not accept ${entry.kind} entry")
    }

    private suspend fun put(uid: String, kind: OutboxKind, docId: String, payload: String) {
        database.outboxDao().put(
            OutboxEntry(
                id = "${kind.name}|$uid|$docId",
                uid = uid,
                kind = kind.name,
                docId = docId,
                payloadJson = payload,
                createdAtMs = nextTimestamp(uid)
            )
        )
    }

    private suspend fun nextTimestamp(uid: String): Long =
        nextOutboxTimestamp(
            nowMs = System.currentTimeMillis(),
            latestCreatedAtMs = database.outboxDao().latestCreatedAt(uid)
        )

    /**
     * Connectivity and quota failures clear up on their own; a permission or payload
     * failure never will. Non-HTTP exceptions mean the stored payload is corrupt.
     */
    private fun isPermanent(failure: Throwable): Boolean {
        if (failure is OutboxDeliveryException) return true
        // HTTP-level failures (timeouts, 5xx, 429) are transient.
        return true
    }

    private companion object {
        const val TAG = "OutboxSync"
        const val WORK_NAME = "content-outbox-sync"
        const val BATCH_SIZE = 20
        const val MAX_BATCHES = 10
        const val MAX_ATTEMPTS = 20
    }
}

/** Thrown when the API rejects a delivery (transient network errors are not this). */
class OutboxDeliveryException(message: String) : Exception(message)

/** Plain worker + entry point avoids pulling Hilt's work artifact in for one worker. */
class OutboxWorker(context: Context, params: WorkerParameters) :
    androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val sync = EntryPointAccessors.fromApplication(
            applicationContext,
            OutboxEntryPoint::class.java
        ).outboxSync()
        return if (sync.flush()) androidx.work.ListenableWorker.Result.success() else androidx.work.ListenableWorker.Result.retry()
    }
}

@EntryPoint
@InstallIn(dagger.hilt.components.SingletonComponent::class)
interface OutboxEntryPoint {
    fun outboxSync(): OutboxSync
}

/**
 * Stamps each queued write strictly later than the newest one for that user.
 *
 * The wall clock alone is not enough: a submit and the reset that follows it can land in
 * the same millisecond, and the reset would then be applied before the submitted state
 * and get overwritten by it.
 */
internal fun nextOutboxTimestamp(nowMs: Long, latestCreatedAtMs: Long?): Long =
    maxOf(nowMs, (latestCreatedAtMs ?: 0L) + 1)
