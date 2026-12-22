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
import app.shutterspeedlabs.prayasnow.data.fromJsonMap
import app.shutterspeedlabs.prayasnow.data.mergeSessions
import app.shutterspeedlabs.prayasnow.data.toAttemptOrNull
import app.shutterspeedlabs.prayasnow.data.toBookmarkOrNull
import app.shutterspeedlabs.prayasnow.data.toSessionOrNull
import app.shutterspeedlabs.prayasnow.sync.OutboxSync
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The only place a user's sessions, attempts and bookmarks are read or written.
 *
 * Layout on the website API:
 *  - GET/POST/DELETE /api/user/sessions/{testId}     resumable run, one per test
 *  - GET/POST /api/user/attempts                     append-only submissions
 *  - GET/POST/DELETE /api/user/bookmarks/{questionId} revision snapshots
 *  - GET/POST/DELETE /api/user/notes/{questionId}    private notes
 *
 * Every write lands in Room and the outbox first. [OutboxSync] delivers it to the
 * website API, so a user can answer, submit and review a test with no connection.
 * Reads are Room-first; the API is consulted for the newest copy when online.
 */
@Singleton
class AttemptRepository @Inject constructor(
    private val api: ApiService,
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
            val json = api.getSession(testId)
            if (json == null) null else {
                val map = json?.let { fromJsonMap(it) } ?: return@remoteIfOnline null
                val sessionMap = map["session"] as? Map<String, *> ?: return@remoteIfOnline null
                sessionMap.toSessionOrNull()
            }
        } ?: return@withContext null
        if (fresh == null || fresh.state != SessionState.IN_PROGRESS) return@withContext null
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
                val json = network.remoteIfOnline { api.getAttempt(attemptId) }
                val map = json?.let { fromJsonMap(it) } ?: return@withContext null
                val attemptMap = map["attempt"] as? Map<String, *> ?: return@withContext null
                val remote = attemptMap.toAttemptOrNull()
                remote?.also { userData.upsertAttempt(it.toCacheRow(uid)) }
            }
        }

    suspend fun latestAttempt(uid: String, testId: String): Attempt? =
        withContext(Dispatchers.IO) {
            userData.latestAttempt(uid, testId)?.toModel() ?: run {
                val json = network.remoteIfOnline { api.getAttempts(testId) }
                val map = json?.let { fromJsonMap(it) } ?: return@withContext null
                val list = map["attempts"] as? List<*> ?: return@withContext null
                val remote = list.mapNotNull { (it as? Map<String, *>)?.toAttemptOrNull() }
                    .maxByOrNull { it.submittedAtMs }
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
     * entry land in one transaction, so a note written offline still reaches the API.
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
     * Pulls remote history into the mirror from the API. Best-effort.
     */
    suspend fun refresh(uid: String): Unit = withContext(Dispatchers.IO) {
        network.remoteIfOnline {
            val json = api.getAttempts(null)
            val map = json?.let { fromJsonMap(it) } ?: return@remoteIfOnline
            val list = map["attempts"] as? List<*> ?: return@remoteIfOnline
            val remoteAttempts = list.mapNotNull { (it as? Map<String, *>)?.toAttemptOrNull() }
            if (remoteAttempts.isNotEmpty()) {
                userData.upsertAttempts(remoteAttempts.map { it.toCacheRow(uid) })
            }
        }

        network.remoteIfOnline {
            val json = api.getBookmarks()
            val map = json?.let { fromJsonMap(it) } ?: return@remoteIfOnline
            val list = map["bookmarks"] as? List<*> ?: return@remoteIfOnline
            val remoteBookmarks = list.mapNotNull { (it as? Map<String, *>)?.toBookmarkOrNull() }
            if (remoteBookmarks.isNotEmpty()) {
                userData.upsertBookmarks(remoteBookmarks.map { it.toCacheRow(uid) })
            }
        }
        Unit
    }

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
