package com.example.prayasnow.sync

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
import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.data.OfflineJson
import com.example.prayasnow.data.OutboxEntry
import com.example.prayasnow.data.OutboxKind
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.QuizResume
import com.example.prayasnow.data.toStorage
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
 * The write half of the offline mirror.
 *
 * Every change is written to Room first and appended to the `outbox` table. This class
 * drains that queue into Firestore, which is what makes answers and finished attempts
 * survive a dead connection instead of being silently dropped by an `await()` that could
 * never complete.
 *
 * Progress entries are keyed per quiz, so only the latest snapshot is ever sent. Attempts
 * are keyed per attempt id; Firestore rules allow create only, so an attempt that already
 * exists is treated as delivered.
 */
@Singleton
class OutboxSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    suspend fun enqueueProgress(uid: String, resume: QuizResume) = put(
        uid = uid,
        kind = OutboxKind.PROGRESS,
        docId = resume.quizId,
        payload = OfflineJson.encodeResume(resume)
    )

    suspend fun enqueueAttempt(uid: String, attempt: QuizAttempt) = put(
        uid = uid,
        kind = OutboxKind.ATTEMPT,
        docId = attempt.attemptId,
        payload = OfflineJson.encodeAttempt(attempt)
    )

    suspend fun enqueueReset(uid: String, quizId: String) {
        database.outboxDao().put(
            OutboxEntry(
                id = "${OutboxKind.RESET.name}|$uid|$quizId",
                uid = uid,
                kind = OutboxKind.RESET.name,
                docId = quizId,
                payloadJson = "",
                createdAtMs = nextTimestamp(uid)
            )
        )
    }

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

            var allSucceeded = true
            for (entry in batch) {
                val failure = runCatching { apply(entry) }.exceptionOrNull()
                if (failure == null) {
                    dao.delete(entry.id)
                    continue
                }
                allSucceeded = false
                if (isPermanent(failure)) {
                    // A rejected payload will be rejected forever; retrying it only
                    // hides the real problem. The local mirror keeps the user's data.
                    Log.w(TAG, "Dropping ${entry.kind} entry ${entry.id}: rejected", failure)
                    dao.delete(entry.id)
                    continue
                }
                dao.countFailure(entry.id)
                val attempts = dao.attempts(entry.id) ?: 0
                if (attempts >= MAX_ATTEMPTS) {
                    Log.w(TAG, "Dropping ${entry.kind} entry ${entry.id} after $attempts attempts", failure)
                    dao.delete(entry.id)
                }
            }
            if (!allSucceeded) return@withContext false
        }
        dao.pendingCount(uid) == 0
    }

    private suspend fun apply(entry: OutboxEntry) {
        when (OutboxKind.valueOf(entry.kind)) {
            OutboxKind.PROGRESS -> {
                val resume = OfflineJson.decodeResume(entry.payloadJson)
                progress(entry.uid)
                    .document(resume.quizId)
                    .set(resume.toStorage(), SetOptions.merge())
                    .await()
            }

            OutboxKind.RESET -> progress(entry.uid).document(entry.docId).delete().await()

            OutboxKind.ATTEMPT -> {
                val attempt = OfflineJson.decodeAttempt(entry.payloadJson)
                val ref = attempts(entry.uid).document(attempt.attemptId)
                // Create-only rules: a retry after a timeout would otherwise be denied.
                if (!ref.get().await().exists()) ref.set(attempt.toStorage()).await()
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

    private fun progress(uid: String) =
        firestore.collection("users").document(uid).collection("progress")

    private fun attempts(uid: String) =
        firestore.collection("users").document(uid).collection("attempts")

    /**
     * Connectivity and quota failures clear up on their own; a permission or payload
     * failure never will. Non-Firestore exceptions mean the stored payload is corrupt.
     */
    private fun isPermanent(failure: Throwable): Boolean {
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
        const val WORK_NAME = "quiz-outbox-sync"
        const val BATCH_SIZE = 20
        const val MAX_BATCHES = 10

        /** Failed attempts are retried with WorkManager's backoff, then dropped. */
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
