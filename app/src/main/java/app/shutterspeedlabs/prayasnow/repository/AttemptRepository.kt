package app.shutterspeedlabs.prayasnow.repository

import androidx.room.withTransaction
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.Bookmark
import app.shutterspeedlabs.prayasnow.data.CachedAttempt
import app.shutterspeedlabs.prayasnow.data.CachedBookmark
import app.shutterspeedlabs.prayasnow.data.CachedNote
import app.shutterspeedlabs.prayasnow.data.CachedSession
import app.shutterspeedlabs.prayasnow.data.OfflineJson
import app.shutterspeedlabs.prayasnow.data.QuestionNote
import app.shutterspeedlabs.prayasnow.data.OutboxKind
import app.shutterspeedlabs.prayasnow.data.SessionState
import app.shutterspeedlabs.prayasnow.data.TestSession
import app.shutterspeedlabs.prayasnow.data.UserStats
import app.shutterspeedlabs.prayasnow.data.calculateStats
import app.shutterspeedlabs.prayasnow.data.mergeSessions
import app.shutterspeedlabs.prayasnow.data.toAttemptOrNull
import app.shutterspeedlabs.prayasnow.data.toBookmarkOrNull
import app.shutterspeedlabs.prayasnow.data.toSessionOrNull
import app.shutterspeedlabs.prayasnow.data.toWire
import app.shutterspeedlabs.prayasnow.sync.OutboxSync
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * The only place a user's sessions, attempts and bookmarks are read or written.
 *
 * Layout:
 *  - `users/{uid}/sessions/{testId}`     resumable run, one per test
 *  - `users/{uid}/attempts/{attemptId}`  append-only submissions
 *  - `users/{uid}/bookmarks/{questionId}` revision snapshots
 *
 * Every write lands in Room and the outbox first. [OutboxSync] delivers it, so a user
 * can answer, submit and review a test with no connection.
 */
@Singleton
class AttemptRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val database: AppDatabase,
    private val outbox: OutboxSync,
    private val network: NetworkState
) {
    private val userData get() = database.userDataDao()
    private val writeLock = Mutex()

    fun attempts(uid: String): Flow<List<Attempt>> =
        userData.attemptsFlow(uid).map { rows -> rows.mapNotNull { it.toModel() } }

    fun attemptsForTest(uid: String, testId: String): Flow<List<Attempt>> =
        userData.attemptsForTestFlow(uid, testId).map { rows -> rows.mapNotNull { it.toModel() } }

    fun attemptsForExam(uid: String, examId: String): Flow<List<Attempt>> =
        userData.attemptsForExamFlow(uid, examId).map { rows -> rows.mapNotNull { it.toModel() } }

    fun bookmarks(uid: String): Flow<List<Bookmark>> =
        userData.bookmarksFlow(uid).map { rows -> rows.mapNotNull { it.toModel() } }

    fun latestActiveSession(uid: String): Flow<TestSession?> =
        userData.latestActiveSessionFlow(uid).map { row ->
            row?.let { OfflineJson.decodeSession(it.payloadJson) }
        }

    fun sessionForTest(uid: String, testId: String): Flow<TestSession?> =
        userData.sessionForTestFlow(uid, testId).map { row ->
            row?.let { OfflineJson.decodeSession(it.payloadJson) }
        }

    fun stats(uid: String): Flow<UserStats> =
        combine(attempts(uid), userData.bookmarkCountFlow(uid)) { attempts, bookmarks ->
            calculateStats(attempts, bookmarks)
        }

    suspend fun session(uid: String, testId: String): TestSession? = withContext(Dispatchers.IO) {
        val local = userData.session(uid, testId)?.let { row ->
            runCatching { OfflineJson.decodeSession(row.payloadJson) }.getOrNull()
        }
        if (local != null) {
            return@withContext local.takeIf { it.state == SessionState.IN_PROGRESS }
        }

        val fresh = network.remoteIfOnline {
            val snapshot = sessionsCollection(uid).document(testId).get().await()
            if (snapshot.exists()) snapshot.toSessionOrNull() else null
        } ?: return@withContext null
        if (fresh.state != SessionState.IN_PROGRESS) return@withContext null
        userData.upsertSession(fresh.toCacheRow(uid))
        fresh
    }

    suspend fun saveSession(uid: String, session: TestSession): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writeLock.withLock {
                    database.withTransaction {
                        userData.upsertSession(session.toCacheRow(uid))
                        outbox.enqueueSession(uid, session)
                    }
                }
                outbox.schedule()
            }
        }

    /** Drops the saved run locally and remotely, so a retry starts empty. */
    suspend fun resetSession(uid: String, testId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writeLock.withLock {
                    database.withTransaction {
                        userData.deleteSession(uid, testId)
                        outbox.enqueueSessionReset(uid, testId)
                    }
                }
                outbox.schedule()
            }
        }

    /**
     * Stores the immutable attempt and removes the resumable session, both in one
     * transaction. The attempt is what result and history screens read from.
     */
    suspend fun submit(uid: String, attempt: Attempt): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writeLock.withLock {
                    database.withTransaction {
                        userData.upsertAttempt(attempt.toCacheRow(uid))
                        userData.deleteSession(uid, attempt.testId)
                        // Autosaves queued before the submit are superseded: the session
                        // is over, and draining them after the reset would re-create a
                        // finished run's document on the server.
                        database.outboxDao().deleteSessionWrites(
                            uid, OutboxKind.SESSION.name, attempt.testId
                        )
                        outbox.enqueueAttempt(uid, attempt)
                        outbox.enqueueSessionReset(uid, attempt.testId)
                    }
                }
                outbox.schedule()
            }
        }

    suspend fun attempt(uid: String, attemptId: String): Attempt? =
        withContext(Dispatchers.IO) {
            userData.attempt(attemptId)?.toModel() ?: run {
                val snapshot = network.remoteIfOnline {
                    attemptsCollection(uid).document(attemptId).get().await()
                }
                val remote = snapshot?.takeIf { it.exists() }?.toAttemptOrNull()
                remote?.also { userData.upsertAttempt(it.toCacheRow(uid)) }
            }
        }

    suspend fun latestAttempt(uid: String, testId: String): Attempt? =
        withContext(Dispatchers.IO) {
            userData.latestAttempt(uid, testId)?.toModel() ?: run {
                val snapshot = network.remoteIfOnline {
                    attemptsCollection(uid)
                        .whereEqualTo("testId", testId)
                        .orderBy("submittedAtMs", Query.Direction.DESCENDING)
                        .limit(1)
                        .get()
                        .await()
                        .documents
                        .firstOrNull()
                }
                val remote = snapshot?.toAttemptOrNull()
                remote?.also { userData.upsertAttempt(it.toCacheRow(uid)) }
            }
        }

    suspend fun setBookmark(uid: String, bookmark: Bookmark, add: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writeLock.withLock {
                    database.withTransaction {
                        if (add) {
                            userData.upsertBookmark(bookmark.toCacheRow(uid))
                            outbox.enqueueBookmarkAdd(uid, bookmark)
                        } else {
                            userData.deleteBookmark(uid, bookmark.questionId)
                            outbox.enqueueBookmarkRemove(uid, bookmark.questionId)
                        }
                    }
                }
                outbox.schedule()
            }
        }

    /**
     * Notes are private and local-first in the same way as bookmarks: the row and its outbox
     * entry land in one transaction, so a note written offline still reaches Firestore.
     */
    fun notes(uid: String): Flow<List<QuestionNote>> = userData.notesFlow(uid).map { rows ->
        rows.mapNotNull { row ->
            runCatching { OfflineJson.decodeNote(row.payloadJson) }.getOrNull()
        }
    }

    suspend fun saveNote(uid: String, note: QuestionNote): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writeLock.withLock {
                    database.withTransaction {
                        userData.upsertNote(note.toCacheRow(uid))
                        outbox.enqueueNote(uid, note)
                    }
                }
                outbox.schedule()
            }
        }

    suspend fun deleteNote(uid: String, questionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writeLock.withLock {
                    database.withTransaction {
                        userData.deleteNote(uid, questionId)
                        outbox.enqueueNoteRemove(uid, questionId)
                    }
                }
                outbox.schedule()
            }
        }

    /**
     * Pulls remote history into the mirror. Best-effort: a failed pull leaves local
     * data untouched and is not surfaced as an error.
     */
    suspend fun refresh(uid: String): Unit = withContext(Dispatchers.IO) {
        network.remoteIfOnline {
            val remoteAttempts = attemptsCollection(uid)
                .orderBy("submittedAtMs", Query.Direction.DESCENDING).get().await()
                .documents
                .mapNotNull { it.toAttemptOrNull() }
            if (remoteAttempts.isNotEmpty()) {
                userData.upsertAttempts(remoteAttempts.map { it.toCacheRow(uid) })
            }
            // A submission removed remotely is authoritative once this device has
            // nothing queued for it; otherwise a cross-device cleanup would never
            // reach the mirror.
            val remoteAttemptIds = remoteAttempts.map { it.attemptId }.toSet()
            userData.attempts(uid)
                .filter { it.attemptId !in remoteAttemptIds }
                .forEach { stale ->
                    val pending = database.outboxDao().pendingCount(
                        uid, OutboxKind.ATTEMPT.name, stale.attemptId
                    )
                    if (pending == 0) userData.deleteAttempt(uid, stale.attemptId)
                }
        }

        network.remoteIfOnline {
            val remoteSessions = sessionsCollection(uid).get().await().documents
                .mapNotNull { it.toSessionOrNull() }
            val remoteIds = remoteSessions.map { it.testId }.toSet()
            remoteSessions.forEach { remote ->
                val local = userData.session(uid, remote.testId)
                    ?.let { runCatching { OfflineJson.decodeSession(it.payloadJson) }.getOrNull() }
                if (remote.state == SessionState.IN_PROGRESS) {
                    // Do not resurrect a run this device already ended. A queued reset
                    // means "this run is gone". A local submission at or after the remote
                    // snapshot's last save means the remote view is stale. (A queued
                    // attempt cannot be matched by docId — ATTEMPT outbox ids use the
                    // attempt id, not the test id — so the timestamp comparison is the
                    // pending-submit test.)
                    if (database.outboxDao().pendingCount(
                            uid, OutboxKind.SESSION_RESET.name, remote.testId
                        ) > 0
                    ) {
                        return@forEach
                    }
                    val submittedAtMs =
                        userData.latestAttempt(uid, remote.testId)?.submittedAtMs ?: 0L
                    if (submittedAtMs >= remote.updatedAtMs) return@forEach
                    // Merge per question so a newer snapshot from another device adds its
                    // answers instead of discarding the ones only this device has.
                    val merged = if (local == null) remote else mergeSessions(local, remote)
                    if (local == null || merged != local) {
                        userData.upsertSession(merged.toCacheRow(uid))
                    }
                } else {
                    // The run finished elsewhere; drop the local mirror unless a local
                    // write for it is still queued. When the local mirror also agrees
                    // the run is over, the queued write is a leftover autosave — delete
                    // it so the next drain cannot re-create a finished run's document.
                    val pending = database.outboxDao().pendingCount(
                        uid, OutboxKind.SESSION.name, remote.testId
                    )
                    when {
                        pending == 0 -> userData.deleteSession(uid, remote.testId)
                        local?.state == SessionState.SUBMITTED ->
                            database.outboxDao().deleteSessionWrites(
                                uid, OutboxKind.SESSION.name, remote.testId
                            )
                    }
                }
            }
            // A remote delete is authoritative only when there is no pending local
            // write for that test; queued entries are left alone.
            userData.sessions(uid)
                .filter { it.testId !in remoteIds && it.state == SessionState.IN_PROGRESS.name }
                .forEach { stale ->
                    val pending = database.outboxDao().pendingCount(
                        uid,
                        OutboxKind.SESSION.name,
                        stale.testId
                    )
                    if (pending == 0) userData.deleteSession(uid, stale.testId)
                }
        }

        network.remoteIfOnline {
            val remoteBookmarks = bookmarksCollection(uid).get().await().documents
                .mapNotNull { it.toBookmarkOrNull() }
            if (remoteBookmarks.isNotEmpty()) {
                userData.upsertBookmarks(remoteBookmarks.map { it.toCacheRow(uid) })
            }
            // Same rule as attempts: a bookmark deleted on another device is
            // authoritative once no add/remove for it is queued here.
            val remoteBookmarkIds = remoteBookmarks.map { it.questionId }.toSet()
            userData.bookmarks(uid)
                .filter { it.questionId !in remoteBookmarkIds }
                .forEach { stale ->
                    val pending = database.outboxDao().pendingCountForDoc(
                        uid,
                        stale.questionId,
                        listOf(OutboxKind.BOOKMARK_ADD.name, OutboxKind.BOOKMARK_REMOVE.name)
                    )
                    if (pending == 0) userData.deleteBookmark(uid, stale.questionId)
                }
        }
        Unit
    }

    private fun sessionsCollection(uid: String) =
        firestore.collection("users").document(uid).collection("sessions")

    private fun attemptsCollection(uid: String) =
        firestore.collection("users").document(uid).collection("attempts")

    private fun bookmarksCollection(uid: String) =
        firestore.collection("users").document(uid).collection("bookmarks")

    private fun TestSession.toCacheRow(uid: String) = CachedSession(
        uid = uid,
        testId = testId,
        examId = examId,
        mode = mode.name,
        state = state.name,
        updatedAtMs = updatedAtMs,
        payloadJson = OfflineJson.encodeSession(this)
    )

    private fun Attempt.toCacheRow(uid: String) = CachedAttempt(
        attemptId = attemptId,
        uid = uid,
        testId = testId,
        examId = examId,
        submittedAtMs = submittedAtMs,
        payloadJson = OfflineJson.encodeAttempt(this)
    )

    private fun CachedAttempt.toModel(): Attempt? =
        runCatching { OfflineJson.decodeAttempt(payloadJson) }.getOrNull()

    private fun QuestionNote.toCacheRow(uid: String) = CachedNote(
        uid = uid,
        questionId = questionId,
        updatedAtMs = updatedAtMs,
        payloadJson = OfflineJson.encodeNote(this)
    )

    private fun Bookmark.toCacheRow(uid: String) = CachedBookmark(
        uid = uid,
        questionId = questionId,
        testId = testId,
        createdAtMs = createdAtMs,
        payloadJson = OfflineJson.encodeBookmark(this)
    )

    private fun CachedBookmark.toModel(): Bookmark? =
        runCatching { OfflineJson.decodeBookmark(payloadJson) }.getOrNull()
}
