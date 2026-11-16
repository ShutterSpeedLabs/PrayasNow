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
import app.shutterspeedlabs.prayasnow.data.QuestionNote
import app.shutterspeedlabs.prayasnow.data.OutboxEntry
import app.shutterspeedlabs.prayasnow.data.OutboxKind
import app.shutterspeedlabs.prayasnow.data.TestSession
import app.shutterspeedlabs.prayasnow.data.mergeSessions
import app.shutterspeedlabs.prayasnow.data.toSessionOrNull
import app.shutterspeedlabs.prayasnow.data.toWire
import app.shutterspeedlabs.prayasnow.repository.remoteCall
import app.shutterspeedlabs.prayasnow.repository.RemoteTimeoutException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * The write half of the offline mirror. Queued entries are drained into Firestore in
 * timestamp order. Sessions are keyed per test so only the latest snapshot is sent;
 * attempts are create-only in the rules, so a retry after a timeout is treated as done.
 */
@Singleton
class OutboxSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val firestore: FirebaseFirestore,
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
                    // A rejected payload will be rejected forever; retrying only hides
                    // the real problem. The local mirror keeps the user's data.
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
                // Entries are ordered, so a newer write must not overtake an older one
                // that is only waiting for a retry. Stop until the oldest entry resolves.
                return@withContext false
            }
        }
        dao.pendingCount(uid) == 0
    }

    private suspend fun apply(entry: OutboxEntry) {
        when (OutboxKind.valueOf(entry.kind)) {
            OutboxKind.SESSION -> {
                // A payload that will not decode can never be delivered; drop the entry
                // instead of crashing the drain loop (and every later sync with it).
                val session = OfflineJson.decodeSession(entry.payloadJson)
                if (session == null) {
                    database.outboxDao().delete(entry.id)
                    return
                }
                remoteCall {
                    sessions(entry.uid)
                        .document(session.testId)
                        .set(session.toWire(), SetOptions.merge())
                        .await()
                }
            }

            OutboxKind.SESSION_RESET -> remoteCall {
                sessions(entry.uid).document(entry.docId).delete().await()
            }

            OutboxKind.ATTEMPT -> {
                val attempt = OfflineJson.decodeAttempt(entry.payloadJson)
                val ref = attempts(entry.uid).document(attempt.attemptId)
                // Create-only rules: a retry after a timeout would otherwise be denied.
                remoteCall {
                    if (!ref.get().await().exists()) ref.set(attempt.toWire()).await()
                }
            }

            OutboxKind.BOOKMARK_ADD -> {
                val bookmark = OfflineJson.decodeBookmark(entry.payloadJson)
                remoteCall {
                    bookmarks(entry.uid)
                        .document(bookmark.questionId)
                        .set(bookmark.toWire(), SetOptions.merge())
                        .await()
                }
            }

            OutboxKind.BOOKMARK_REMOVE -> remoteCall {
                bookmarks(entry.uid).document(entry.docId).delete().await()
            }

            OutboxKind.NOTE -> {
                val note = OfflineJson.decodeNote(entry.payloadJson)
                if (note == null) {
                    database.outboxDao().delete(entry.id)
                    return
                }
                remoteCall {
                    notes(entry.uid).document(note.questionId).set(note.toWire()).await()
                }
            }

            OutboxKind.NOTE_REMOVE -> remoteCall {
                notes(entry.uid).document(entry.docId).delete().await()
            }
        }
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

    private fun sessions(uid: String) =
        firestore.collection("users").document(uid).collection("sessions")

    private fun attempts(uid: String) =
        firestore.collection("users").document(uid).collection("attempts")

    private fun bookmarks(uid: String) =
        firestore.collection("users").document(uid).collection("bookmarks")

    private fun notes(uid: String) =
        firestore.collection("users").document(uid).collection("notes")

    /**
     * Connectivity and quota failures clear up on their own; a permission or payload
     * failure never will. Non-Firestore exceptions mean the stored payload is corrupt.
     */
    private fun isPermanent(failure: Throwable): Boolean {
        if (failure is RemoteTimeoutException) return false
        val code = (failure as? FirebaseFirestoreException)?.code ?: return true
        return when (code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.INTERNAL,
            FirebaseFirestoreException.Code.UNKNOWN,
            FirebaseFirestoreException.Code.ABORTED,
            FirebaseFirestoreException.Code.CANCELLED,
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> false
            else -> true
        }
    }

    private companion object {
        const val TAG = "OutboxSync"
        const val WORK_NAME = "content-outbox-sync"
        const val BATCH_SIZE = 20
        const val MAX_BATCHES = 10
        const val MAX_ATTEMPTS = 20
    }
}

/** Plain worker + entry point avoids pulling Hilt's work artifact in for one worker. */
class OutboxWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val sync = EntryPointAccessors.fromApplication(
            applicationContext,
            OutboxEntryPoint::class.java
        ).outboxSync()
        return if (sync.flush()) Result.success() else Result.retry()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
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
