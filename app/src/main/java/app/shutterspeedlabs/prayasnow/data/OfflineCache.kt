package app.shutterspeedlabs.prayasnow.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow

/**
 * Room mirror. Firestore remains authoritative for content and for a user's history;
 * these tables make every screen open instantly and work without a connection. Writes
 * go to the mirror and the outbox first, then [app.shutterspeedlabs.prayasnow.sync.OutboxSync]
 * delivers them.
 */

@Entity(tableName = "cached_exams")
data class CachedExam(
    @PrimaryKey val id: String,
    val name: String,
    val shortName: String,
    val description: String,
    val category: String,
    val groupName: String,
    val iconName: String,
    val color: String,
    val sortOrder: Int,
    val isActive: Boolean
)

@Entity(
    tableName = "cached_tests",
    indices = [Index("examId"), Index("examId", "isActive", "isPublished", "sortOrder")]
)
data class CachedTest(
    @PrimaryKey val id: String,
    val examId: String,
    val title: String,
    val description: String,
    val type: String,
    val durationMinutes: Int,
    val negativeMarkingPercent: Int,
    val sectionsJson: String,
    val questionCount: Int,
    val maxMarks: Int,
    val difficulty: String,
    val isPublished: Boolean,
    val isActive: Boolean,
    val scheduledForMs: Long?,
    val sortOrder: Int,
    val titleHi: String,
    val descriptionHi: String
)

@Entity(
    tableName = "cached_questions",
    indices = [Index("testId"), Index("examId"), Index("testId", "isActive", "orderIndex")]
)
data class CachedQuestion(
    @PrimaryKey val id: String,
    val testId: String,
    val examId: String,
    val sectionId: String,
    val sectionName: String,
    val text: String,
    val optionsJson: String,
    val correctIndex: Int,
    val explanation: String,
    val points: Int,
    val topic: String,
    val difficulty: String,
    val orderIndex: Int,
    val isActive: Boolean,
    val textHi: String,
    val optionsHiJson: String,
    val explanationHi: String,
    val referenceJson: String = "",
    val imageUrl: String = "",
    val latexFormula: String = "",
    val formulaDisplay: String = ""
)

@Entity(
    tableName = "sessions",
    primaryKeys = ["uid", "testId"],
    indices = [Index("uid"), Index("uid", "state", "updatedAtMs")]
)
data class CachedSession(
    val uid: String,
    val testId: String,
    val examId: String,
    val mode: String,
    val state: String,
    val updatedAtMs: Long,
    val payloadJson: String
)

@Entity(
    tableName = "attempts",
    indices = [
        Index("uid"),
        Index("uid", "testId"),
        Index("uid", "submittedAtMs"),
        Index("uid", "testId", "submittedAtMs")
    ]
)
data class CachedAttempt(
    @PrimaryKey val attemptId: String,
    val uid: String,
    val testId: String,
    val examId: String,
    val submittedAtMs: Long,
    val payloadJson: String
)

@Entity(tableName = "bookmarks", primaryKeys = ["uid", "questionId"], indices = [Index("uid")])
data class CachedBookmark(
    val uid: String,
    val questionId: String,
    val testId: String,
    val createdAtMs: Long,
    val payloadJson: String
)

@Entity(
    tableName = "question_notes",
    primaryKeys = ["uid", "questionId"],
    indices = [Index(value = ["uid"])]
)
data class CachedNote(
    val uid: String,
    val questionId: String,
    val updatedAtMs: Long,
    val payloadJson: String
)

/**
 * A test the student explicitly downloaded for offline use.
 *
 * The catalogue sync only mirrors exams and tests, never their questions: a test opened for
 * the first time with no connection has an empty question cache and shows "no questions yet".
 * Marking a download is what separates "this will work on a train" from "this might work".
 */
@Entity(tableName = "cached_downloads")
data class CachedDownload(
    @PrimaryKey val testId: String,
    val examId: String,
    val questionCount: Int,
    val downloadedAtMs: Long
)

/**
 * One question in the spaced-repetition queue.
 *
 * The schedule is a simplified SM-2: an ease factor (how hard the student finds it) and an
 * interval in days, both adjusted on each review. The question itself is *not* copied here —
 * the notebook reads it from the attempt and question caches, so an edited question is always
 * shown as it currently reads rather than as a frozen snapshot.
 */
@Entity(
    tableName = "review_items",
    primaryKeys = ["uid", "questionId"],
    indices = [Index("uid", "dueAtMs")]
)
data class ReviewItem(
    val uid: String,
    val questionId: String,
    val testId: String,
    /** SM-2 ease factor; starts at [INITIAL_EASE] and drifts with recall quality. */
    val ease: Double = INITIAL_EASE,
    val intervalDays: Int = 0,
    val dueAtMs: Long = 0L,
    val lastReviewedAtMs: Long = 0L,
    /** How many times the student failed to recall this item. */
    val lapses: Int = 0
) {
    companion object {
        const val INITIAL_EASE = 2.5
    }
}

/**
 * One pending write. The key is `kind|uid|docId`, so queueing the same logical write
 * again replaces the payload instead of growing the queue while a user works offline.
 */
@Entity(tableName = "outbox", indices = [Index("uid"), Index("uid", "createdAtMs")])
data class OutboxEntry(
    @PrimaryKey val id: String,
    val uid: String,
    val kind: String,
    val docId: String,
    val payloadJson: String,
    val createdAtMs: Long,
    val attempts: Int = 0
)

enum class OutboxKind { SESSION, SESSION_RESET, ATTEMPT, BOOKMARK_ADD, BOOKMARK_REMOVE, NOTE, NOTE_REMOVE }

@Dao
interface ContentDao {
    @Query("SELECT * FROM cached_exams WHERE isActive = 1 ORDER BY sortOrder ASC, name ASC")
    fun examsFlow(): Flow<List<CachedExam>>

    @Query("SELECT * FROM cached_exams ORDER BY sortOrder ASC, name ASC")
    fun examsAdminFlow(): Flow<List<CachedExam>>

    @Query("SELECT * FROM cached_exams WHERE id = :id")
    suspend fun exam(id: String): CachedExam?

    @Query("SELECT COUNT(*) FROM cached_exams")
    suspend fun examCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExams(exams: List<CachedExam>)

    @Query("DELETE FROM cached_exams")
    suspend fun clearExams()

    @Query(
        "SELECT * FROM cached_tests WHERE isActive = 1 AND isPublished = 1 " +
            "ORDER BY sortOrder ASC, title ASC"
    )
    fun publishedTestsFlow(): Flow<List<CachedTest>>

    @Query(
        "SELECT * FROM cached_tests WHERE examId = :examId AND isActive = 1 " +
            "AND isPublished = 1 ORDER BY sortOrder ASC, title ASC"
    )
    fun testsForExamFlow(examId: String): Flow<List<CachedTest>>

    @Query(
        "SELECT * FROM cached_tests WHERE examId = :examId " +
            "ORDER BY sortOrder ASC, title ASC"
    )
    fun testsForExamAdminFlow(examId: String): Flow<List<CachedTest>>

    @Query("SELECT * FROM cached_tests WHERE id = :id")
    suspend fun test(id: String): CachedTest?

    @Query("SELECT * FROM cached_tests WHERE examId = :examId")
    suspend fun testsForExamOnce(examId: String): List<CachedTest>

    @Query("SELECT * FROM cached_tests")
    suspend fun allTests(): List<CachedTest>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTests(tests: List<CachedTest>)

    @Query("DELETE FROM cached_tests")
    suspend fun clearTests()

    @Query("UPDATE cached_tests SET questionCount = :count, maxMarks = :maxMarks WHERE id = :testId")
    suspend fun updateTestAggregates(testId: String, count: Int, maxMarks: Int)

    @Query(
        "SELECT * FROM cached_questions WHERE testId = :testId AND isActive = 1 " +
            "ORDER BY orderIndex ASC"
    )
    suspend fun questionsForTest(testId: String): List<CachedQuestion>

    @Query(
        "SELECT * FROM cached_questions WHERE testId = :testId " +
            "ORDER BY orderIndex ASC"
    )
    suspend fun questionsForTestAdmin(testId: String): List<CachedQuestion>

    @Query("SELECT * FROM cached_questions WHERE id = :id")
    suspend fun question(id: String): CachedQuestion?

    @Query("SELECT * FROM cached_questions WHERE isActive = 1")
    suspend fun allActiveQuestions(): List<CachedQuestion>

    @Query("SELECT COUNT(*) FROM cached_questions WHERE testId = :testId AND isActive = 1")
    suspend fun activeQuestionCount(testId: String): Int

    @Query(
        "SELECT COALESCE(SUM(points), 0) FROM cached_questions " +
            "WHERE testId = :testId AND isActive = 1"
    )
    suspend fun activePointsTotal(testId: String): Int

    @Query(
        "SELECT COALESCE(MAX(orderIndex), -1) FROM cached_questions WHERE testId = :testId"
    )
    suspend fun maxQuestionOrder(testId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuestions(questions: List<CachedQuestion>)

    @Query("DELETE FROM cached_questions WHERE testId = :testId")
    suspend fun deleteQuestionsForTest(testId: String)

    @Query("DELETE FROM cached_questions")
    suspend fun clearQuestions()
}

@Dao
interface UserDataDao {
    @Query("SELECT * FROM sessions WHERE uid = :uid ORDER BY updatedAtMs DESC")
    fun sessionsFlow(uid: String): Flow<List<CachedSession>>

    @Query(
        "SELECT * FROM sessions WHERE uid = :uid AND state = 'IN_PROGRESS' " +
            "ORDER BY updatedAtMs DESC LIMIT 1"
    )
    fun latestActiveSessionFlow(uid: String): Flow<CachedSession?>

    @Query("SELECT * FROM sessions WHERE uid = :uid AND testId = :testId")
    suspend fun session(uid: String, testId: String): CachedSession?

    /**
     * In-progress sessions whose newest change is older than [cutoff].
     *
     * A run the student is actively answering is excluded, so a reminder only ever reaches
     * abandoned runs rather than interrupting a test in progress.
     */
    @Query(
        "SELECT * FROM sessions WHERE uid = :uid AND state = 'IN_PROGRESS' " +
            "AND updatedAtMs < :cutoff"
    )
    suspend fun staleSessions(uid: String, cutoff: Long): List<CachedSession>

    @Query("SELECT * FROM attempts WHERE uid = :uid ORDER BY submittedAtMs DESC")
    suspend fun attemptsOnce(uid: String): List<CachedAttempt>

    @Query("SELECT * FROM sessions WHERE uid = :uid AND state = 'IN_PROGRESS'")
    suspend fun activeSessions(uid: String): List<CachedSession>

    @Query("SELECT COUNT(*) FROM bookmarks WHERE uid = :uid")
    suspend fun bookmarkCountOnce(uid: String): Int

    @Query(
        "SELECT * FROM sessions WHERE uid = :uid AND testId = :testId AND state = 'IN_PROGRESS' " +
            "ORDER BY updatedAtMs DESC LIMIT 1"
    )
    fun sessionForTestFlow(uid: String, testId: String): Flow<CachedSession?>

    @Query("SELECT * FROM sessions WHERE uid = :uid")
    suspend fun sessions(uid: String): List<CachedSession>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: CachedSession)

    @Query("DELETE FROM sessions WHERE uid = :uid AND testId = :testId")
    suspend fun deleteSession(uid: String, testId: String)

    @Query("DELETE FROM sessions WHERE uid = :uid")
    suspend fun clearSessions(uid: String)

    @Query("SELECT * FROM attempts WHERE uid = :uid ORDER BY submittedAtMs DESC")
    fun attemptsFlow(uid: String): Flow<List<CachedAttempt>>

    @Query("SELECT * FROM attempts WHERE uid = :uid ORDER BY submittedAtMs DESC")
    suspend fun attempts(uid: String): List<CachedAttempt>

    @Query("SELECT * FROM attempts WHERE uid = :uid AND testId = :testId ORDER BY submittedAtMs DESC")
    fun attemptsForTestFlow(uid: String, testId: String): Flow<List<CachedAttempt>>

    @Query("SELECT * FROM attempts WHERE uid = :uid AND examId = :examId ORDER BY submittedAtMs DESC")
    fun attemptsForExamFlow(uid: String, examId: String): Flow<List<CachedAttempt>>

    @Query("SELECT * FROM attempts WHERE attemptId = :attemptId")
    suspend fun attempt(attemptId: String): CachedAttempt?

    @Query(
        "SELECT * FROM attempts WHERE uid = :uid AND testId = :testId " +
            "ORDER BY submittedAtMs DESC LIMIT 1"
    )
    suspend fun latestAttempt(uid: String, testId: String): CachedAttempt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(attempt: CachedAttempt)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempts(attempts: List<CachedAttempt>)

    @Query("DELETE FROM attempts WHERE uid = :uid")
    suspend fun clearAttempts(uid: String)

    @Query("DELETE FROM attempts WHERE uid = :uid AND attemptId = :attemptId")
    suspend fun deleteAttempt(uid: String, attemptId: String)

    @Query("SELECT * FROM bookmarks WHERE uid = :uid ORDER BY createdAtMs DESC")
    fun bookmarksFlow(uid: String): Flow<List<CachedBookmark>>

    @Query("SELECT COUNT(*) FROM bookmarks WHERE uid = :uid")
    fun bookmarkCountFlow(uid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: CachedBookmark)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmarks(bookmarks: List<CachedBookmark>)

    @Query("DELETE FROM bookmarks WHERE uid = :uid AND questionId = :questionId")
    suspend fun deleteBookmark(uid: String, questionId: String)

    @Query("DELETE FROM bookmarks WHERE uid = :uid")
    suspend fun clearBookmarks(uid: String)

    @Query("SELECT * FROM bookmarks WHERE uid = :uid ORDER BY createdAtMs DESC")
    suspend fun bookmarks(uid: String): List<CachedBookmark>

    @Query("SELECT * FROM question_notes WHERE uid = :uid ORDER BY updatedAtMs DESC")
    fun notesFlow(uid: String): Flow<List<CachedNote>>

    @Query("SELECT * FROM question_notes WHERE uid = :uid AND questionId = :questionId")
    suspend fun note(uid: String, questionId: String): CachedNote?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: CachedNote)

    @Query("DELETE FROM question_notes WHERE uid = :uid AND questionId = :questionId")
    suspend fun deleteNote(uid: String, questionId: String)

    @Query("DELETE FROM question_notes WHERE uid = :uid")
    suspend fun clearNotes(uid: String)
}

@Dao
interface OutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: OutboxEntry)

    @Query("SELECT * FROM outbox WHERE uid = :uid ORDER BY createdAtMs ASC LIMIT :limit")
    suspend fun pending(uid: String, limit: Int): List<OutboxEntry>

    @Query("SELECT COUNT(*) FROM outbox WHERE uid = :uid")
    suspend fun pendingCount(uid: String): Int

    @Query("SELECT MAX(createdAtMs) FROM outbox WHERE uid = :uid")
    suspend fun latestCreatedAt(uid: String): Long?

    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE outbox SET attempts = attempts + 1 WHERE id = :id")
    suspend fun countFailure(id: String)

    @Query("SELECT attempts FROM outbox WHERE id = :id")
    suspend fun attempts(id: String): Int?

    @Query(
        "SELECT COUNT(*) FROM outbox WHERE uid = :uid AND kind = :kind AND docId = :docId"
    )
    suspend fun pendingCount(uid: String, kind: String, docId: String): Int

    @Query("DELETE FROM outbox WHERE uid = :uid")
    suspend fun clear(uid: String)

    /** Deletes queued session writes for one test; used when a run is finished locally. */
    @Query("DELETE FROM outbox WHERE uid = :uid AND kind = :kind AND docId = :testId")
    suspend fun deleteSessionWrites(uid: String, kind: String, testId: String)

    /** Any queued write for a document, restricted to the given kinds. */
    @Query("SELECT COUNT(*) FROM outbox WHERE uid = :uid AND docId = :docId AND kind IN (:kinds)")
    suspend fun pendingCountForDoc(uid: String, docId: String, kinds: List<String>): Int
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM cached_downloads")
    fun downloadsFlow(): Flow<List<CachedDownload>>

    @Query("SELECT * FROM cached_downloads WHERE testId = :testId")
    suspend fun download(testId: String): CachedDownload?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(download: CachedDownload)

    @Query("DELETE FROM cached_downloads WHERE testId = :testId")
    suspend fun delete(testId: String)

    @Query("DELETE FROM cached_downloads")
    suspend fun clear()
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM review_items WHERE uid = :uid ORDER BY dueAtMs ASC")
    fun itemsFlow(uid: String): Flow<List<ReviewItem>>

    @Query("SELECT * FROM review_items WHERE uid = :uid AND dueAtMs <= :now ORDER BY dueAtMs ASC")
    suspend fun due(uid: String, now: Long): List<ReviewItem>

    @Query("SELECT * FROM review_items WHERE uid = :uid AND questionId = :questionId")
    suspend fun item(uid: String, questionId: String): ReviewItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ReviewItem)

    @Query("DELETE FROM review_items WHERE uid = :uid AND questionId = :questionId")
    suspend fun delete(uid: String, questionId: String)

    @Query("DELETE FROM review_items WHERE uid = :uid")
    suspend fun clear(uid: String)

    @Query("SELECT COUNT(*) FROM review_items WHERE uid = :uid AND dueAtMs <= :now")
    fun dueCountFlow(uid: String, now: Long): Flow<Int>
}

/** JSON encoding for mirror rows and outbox payloads. */
internal object OfflineJson {
    private val gson = Gson()
    private val sectionListType = object : TypeToken<List<TestSection>>() {}.type
    private val stringListType = object : TypeToken<List<String>>() {}.type

    fun encodeSession(session: TestSession): String = gson.toJson(session)
    /** A payload that will not decode is a dropped row, not a crashed drain loop. */
    fun decodeSession(json: String): TestSession? = when {
        json.isBlank() -> null
        else -> runCatching { gson.fromJson(json, TestSession::class.java) }.getOrNull()
    }

    fun encodeAttempt(attempt: Attempt): String = gson.toJson(attempt)
    fun decodeAttempt(json: String): Attempt = gson.fromJson(json, Attempt::class.java)

    fun encodeBookmark(bookmark: Bookmark): String = gson.toJson(bookmark)
    fun decodeBookmark(json: String): Bookmark = gson.fromJson(json, Bookmark::class.java)

    fun encodeNote(note: QuestionNote): String = gson.toJson(note)
    fun decodeNote(json: String): QuestionNote? =
        if (json.isBlank()) null
        else runCatching { gson.fromJson(json, QuestionNote::class.java) }.getOrNull()

    fun encodeSections(sections: List<TestSection>): String = gson.toJson(sections)
    fun decodeSections(json: String): List<TestSection> =
        runCatching { gson.fromJson<List<TestSection>>(json, sectionListType) }.getOrNull().orEmpty()

    fun encodeStrings(values: List<String>): String = gson.toJson(values)
    fun decodeStrings(json: String): List<String> =
        runCatching { gson.fromJson<List<String>>(json, stringListType) }.getOrNull().orEmpty()

    fun encodeReference(reference: QuestionReference): String = gson.toJson(reference)

    /**
     * Rows written before the reference column existed hold an empty string, which means
     * "no citation" rather than a citation nobody checked. A payload that will not decode is
     * treated the same way instead of failing the whole read.
     */
    fun decodeReference(json: String): QuestionReference? =
        if (json.isBlank()) {
            null
        } else {
            runCatching { gson.fromJson(json, QuestionReference::class.java) }.getOrNull()
        }
}
