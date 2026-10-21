package com.example.prayasnow.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.google.gson.Gson

/**
 * Room-side copy of everything the app needs without a network: the content catalogue,
 * the user's resumable state and attempt history, and the queue of writes still to reach
 * Firestore.
 *
 * Firestore stays authoritative. Rows here are refreshed from it whenever a read
 * succeeds, and the outbox replays local writes in order when it does not.
 */

@Entity(tableName = "cached_subjects")
data class CachedSubject(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val iconName: String,
    val color: String,
    val sortOrder: Int
)

@Entity(tableName = "cached_quizzes")
data class CachedQuiz(
    @PrimaryKey val quizId: String,
    val subjectId: String,
    val title: String,
    val difficulty: String,
    val totalQuestions: Int,
    val timeLimitMinutes: Int
)

@Entity(tableName = "cached_resumes", primaryKeys = ["uid", "quizId"])
data class CachedResume(
    val uid: String,
    val quizId: String,
    val payloadJson: String,
    val updatedAtMs: Long
)

@Entity(tableName = "cached_attempts", indices = [Index("uid")])
data class CachedAttempt(
    @PrimaryKey val attemptId: String,
    val uid: String,
    val quizId: String,
    val submittedAtMs: Long,
    val payloadJson: String
)

/**
 * One pending Firestore write. The primary key is `kind|uid|docId`, so enqueueing the
 * same logical write twice replaces the earlier payload and the queue cannot grow while
 * a user answers question after question offline.
 */
@Entity(tableName = "outbox", indices = [Index("uid")])
data class OutboxEntry(
    @PrimaryKey val id: String,
    val uid: String,
    val kind: String,
    val docId: String,
    val payloadJson: String,
    val createdAtMs: Long,
    val attempts: Int = 0
)

enum class OutboxKind { PROGRESS, RESET, ATTEMPT }

@Dao
interface ContentCacheDao {
    @Query("SELECT * FROM cached_subjects ORDER BY sortOrder ASC, name ASC")
    suspend fun subjects(): List<CachedSubject>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjects(subjects: List<CachedSubject>)

    @Query("DELETE FROM cached_subjects")
    suspend fun clearSubjects()

    @Query("SELECT * FROM cached_quizzes WHERE subjectId = :subjectId ORDER BY title ASC")
    suspend fun quizzesForSubject(subjectId: String): List<CachedQuiz>

    @Query("SELECT * FROM cached_quizzes WHERE quizId = :quizId")
    suspend fun quiz(quizId: String): CachedQuiz?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuizzes(quizzes: List<CachedQuiz>)

    @Query("DELETE FROM cached_quizzes WHERE subjectId = :subjectId")
    suspend fun clearQuizzesForSubject(subjectId: String)

    @Query("SELECT COUNT(*) FROM cached_quizzes")
    suspend fun quizCount(): Int

    @Query("UPDATE cached_quizzes SET title = :title, timeLimitMinutes = :minutes WHERE quizId = :quizId")
    suspend fun updateQuizMeta(quizId: String, title: String, minutes: Int)
}

@Dao
interface UserCacheDao {
    @Query("SELECT * FROM cached_resumes WHERE uid = :uid AND quizId = :quizId")
    suspend fun resume(uid: String, quizId: String): CachedResume?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResume(resume: CachedResume)

    @Query("DELETE FROM cached_resumes WHERE uid = :uid AND quizId = :quizId")
    suspend fun deleteResume(uid: String, quizId: String)

    @Query("SELECT * FROM cached_attempts WHERE uid = :uid ORDER BY submittedAtMs DESC")
    suspend fun attempts(uid: String): List<CachedAttempt>

    @Query("SELECT * FROM cached_attempts WHERE uid = :uid ORDER BY submittedAtMs DESC LIMIT :limit")
    suspend fun recentAttempts(uid: String, limit: Int): List<CachedAttempt>

    @Query(
        "SELECT * FROM cached_attempts WHERE uid = :uid AND quizId = :quizId " +
            "ORDER BY submittedAtMs DESC LIMIT 1"
    )
    suspend fun latestAttempt(uid: String, quizId: String): CachedAttempt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempts(attempts: List<CachedAttempt>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(attempt: CachedAttempt)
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
}

/** JSON encoding for the mirror and outbox payloads; models keep their declared types. */
internal object OfflineJson {
    private val gson = Gson()

    fun encodeResume(resume: QuizResume): String = gson.toJson(resume)
    fun decodeResume(json: String): QuizResume = gson.fromJson(json, QuizResume::class.java)

    fun encodeAttempt(attempt: QuizAttempt): String = gson.toJson(attempt)
    fun decodeAttempt(json: String): QuizAttempt = gson.fromJson(json, QuizAttempt::class.java)
}
