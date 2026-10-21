package com.example.prayasnow.repository

import androidx.room.withTransaction
import com.example.prayasnow.data.AnswerEntry
import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.data.AttemptState
import com.example.prayasnow.data.CachedAttempt
import com.example.prayasnow.data.CachedResume
import com.example.prayasnow.data.OfflineJson
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.QuizResume
import com.example.prayasnow.data.UserQuizStats
import com.example.prayasnow.data.toStorage
import com.example.prayasnow.sync.OutboxSync
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
/**
 * The only place per-user quiz data is read or written.
 *
 * Layout:
 *  - `users/{uid}/progress/{quizId}`    resumable state, one doc per quiz
 *  - `users/{uid}/attempts/{attemptId}` append-only submissions, never mutated
 *
 * Both hang off the signing-in user's own document, so a user can only reach their own
 * data and listing them needs no composite index.
 *
 * Reads are mirror-first: whatever Firestore returns is copied into Room, and whenever
 * it cannot be reached the copy is served instead. Writes go to Room and the outbox
 * first, then [OutboxSync] delivers them; a user can therefore answer, finish and review
 * a quiz with no connection, and the result screen never races the network.
 */
@Singleton
class UserProgressRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val database: AppDatabase,
    private val outbox: OutboxSync
) {
    private val userCache get() = database.userCacheDao()

    /** Serialises the read-modify-write on the local resume row. */
    private val localWriteLock = Mutex()

    suspend fun loadResume(uid: String, quizId: String): QuizResume? = io {
        val cached = userCache.resume(uid, quizId)
            ?.let { OfflineJson.decodeResume(it.payloadJson) }

        val remote = runCatching {
            val snapshot = progressCollection(uid).document(quizId).get().await()
            if (snapshot.exists()) snapshot.toResume(quizId) else null
        }.getOrNull()

        when {
            remote == null -> cached
            cached == null || remote.updatedAtMs >= cached.updatedAtMs -> {
                userCache.upsertResume(remote.toCacheRow(uid))
                remote
            }
            else -> cached
        }
    }.getOrNull()

    /**
     * Records one answer locally and queues it for Firestore. The whole resume snapshot
     * is rewritten, so answer B can never clobber answer A the way a partial remote
     * update could when the two writes raced.
     */
    suspend fun recordAnswer(
        uid: String,
        quizId: String,
        quizVersion: Int,
        totalQuestions: Int,
        maxScore: Int,
        answer: AnswerEntry,
        nextQuestionIndex: Int
    ): Result<Unit> = io {
        localWriteLock.withLock {
            val existing = userCache.resume(uid, quizId)
                ?.let { OfflineJson.decodeResume(it.payloadJson) }
            // A late write from the previous run must not resurrect a submitted quiz.
            if (existing?.state == AttemptState.SUBMITTED) return@withLock

            val now = System.currentTimeMillis()
            val resume = QuizResume(
                quizId = quizId,
                quizVersion = quizVersion,
                totalQuestions = totalQuestions,
                maxScore = maxScore,
                answers = existing?.answers.orEmpty() + (answer.questionId to answer),
                nextQuestionIndex = nextQuestionIndex,
                state = AttemptState.IN_PROGRESS,
                startedAtMs = existing?.startedAtMs ?: now,
                updatedAtMs = now
            )
            database.withTransaction {
                userCache.upsertResume(resume.toCacheRow(uid))
                outbox.enqueueProgress(uid, resume)
            }
        }
        outbox.schedule()
    }

    /** Writes the finished attempt locally, then queues both the attempt and its state. */
    suspend fun submitAttempt(uid: String, attempt: QuizAttempt): Result<Unit> = io {
        localWriteLock.withLock {
            val previous = userCache.resume(uid, attempt.quizId)
                ?.let { OfflineJson.decodeResume(it.payloadJson) }
            val submitted = QuizResume(
                quizId = attempt.quizId,
                quizVersion = attempt.quizVersion,
                totalQuestions = attempt.totalQuestions,
                maxScore = attempt.maxScore,
                answers = previous?.answers.orEmpty(),
                nextQuestionIndex = 0,
                state = AttemptState.SUBMITTED,
                startedAtMs = attempt.startedAtMs,
                updatedAtMs = attempt.submittedAtMs
            )
            database.withTransaction {
                userCache.upsertAttempt(attempt.toCacheRow(uid))
                userCache.upsertResume(submitted.toCacheRow(uid))
                outbox.enqueueAttempt(uid, attempt)
                outbox.enqueueProgress(uid, submitted)
            }
        }
        outbox.schedule()
    }

    /**
     * Every attempt for a user, newest first. Uses the mirror after refreshing it, so a
     * just-submitted attempt and a full offline history both render.
     */
    suspend fun allAttempts(uid: String): List<QuizAttempt> = io {
        refreshAttempts(uid)
        userCache.attempts(uid).mapNotNull { it.toModel() }
    }.getOrElse { emptyList() }

    suspend fun recentAttempts(uid: String, limit: Int = 20): List<QuizAttempt> = io {
        refreshAttempts(uid)
        userCache.recentAttempts(uid, limit).mapNotNull { it.toModel() }
    }.getOrElse { emptyList() }

    /** The most recent submission for a quiz — what the result screen renders. */
    suspend fun latestAttempt(uid: String, quizId: String): QuizAttempt? = io {
        userCache.latestAttempt(uid, quizId)?.toModel() ?: run {
            val remote = attemptsCollection(uid)
                .whereEqualTo("quizId", quizId)
                .orderBy("submittedAtMs", Query.Direction.DESCENDING)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()
                ?.toAttempt()
            remote?.also { userCache.upsertAttempt(it.toCacheRow(uid)) }
        }
    }.getOrNull()

    suspend fun bestPercent(uid: String, quizId: String): Int? =
        allAttempts(uid).filter { it.quizId == quizId }.maxOfOrNull { it.percent }

    /** Everything Home and Profile show as "stats", derived from real attempts. */
    suspend fun stats(uid: String, availableQuizzes: Int): UserQuizStats = io {
        val attempts = allAttempts(uid)
        UserQuizStats(
            attemptedQuizzes = attempts.map { it.quizId }.toSet().size,
            completedQuizzes = attempts.size,
            availableQuizzes = availableQuizzes,
            averagePercent = if (attempts.isEmpty()) 0 else attempts.sumOf { it.percent } / attempts.size,
            streakDays = streakDays(attempts.map { it.submittedAtMs })
        )
    }.getOrElse { UserQuizStats(availableQuizzes = availableQuizzes) }

    /**
     * Removes the resumable state so a retry starts with an empty answer map. Queued as
     * a delete rather than an overwrite: merging a fresh run into a submitted run would
     * bring the old answers back.
     */
    suspend fun resetResume(uid: String, quizId: String): Result<Unit> = io {
        localWriteLock.withLock {
            database.withTransaction {
                userCache.deleteResume(uid, quizId)
                outbox.enqueueReset(uid, quizId)
            }
        }
        outbox.schedule()
    }

    /** Copies Firestore's attempt history into the mirror; leaves unsynced local rows. */
    private suspend fun refreshAttempts(uid: String) {
        val remote = runCatching {
            attemptsCollection(uid)
                .orderBy("submittedAtMs", Query.Direction.DESCENDING)
                .get()
                .await()
                .documents
                .mapNotNull { it.toAttempt() }
        }.getOrNull() ?: return
        if (remote.isNotEmpty()) {
            userCache.upsertAttempts(remote.map { it.toCacheRow(uid) })
        }
    }

    private fun progressCollection(uid: String) =
        firestore.collection("users").document(uid).collection("progress")

    private fun attemptsCollection(uid: String) =
        firestore.collection("users").document(uid).collection("attempts")

    private fun QuizResume.toCacheRow(uid: String) = CachedResume(
        uid = uid,
        quizId = quizId,
        payloadJson = OfflineJson.encodeResume(this),
        updatedAtMs = updatedAtMs
    )

    private fun QuizAttempt.toCacheRow(uid: String) = CachedAttempt(
        attemptId = attemptId,
        uid = uid,
        quizId = quizId,
        submittedAtMs = submittedAtMs,
        payloadJson = OfflineJson.encodeAttempt(this)
    )

    private fun CachedAttempt.toModel(): QuizAttempt? = runCatching {
        OfflineJson.decodeAttempt(payloadJson)
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toResume(quizId: String): QuizResume {
        val raw = get(KEY_ANSWERS) as? Map<String, Any?> ?: emptyMap()
        return QuizResume(
            quizId = getString("quizId") ?: quizId,
            quizVersion = number("quizVersion", 1),
            totalQuestions = number("totalQuestions"),
            maxScore = number("maxScore"),
            answers = raw.mapNotNull { (key, value) ->
                val entry = value as? Map<String, Any?> ?: return@mapNotNull null
                key to AnswerEntry(
                    questionId = entry["questionId"] as? String ?: key,
                    selectedIndex = (entry["selectedIndex"] as? Number)?.toInt() ?: -1,
                    selectedText = entry["selectedText"] as? String ?: "",
                    answeredAtMs = (entry["answeredAtMs"] as? Number)?.toLong() ?: 0L,
                    timeSpentMs = (entry["timeSpentMs"] as? Number)?.toLong() ?: 0L
                )
            }.toMap(),
            nextQuestionIndex = number("nextQuestionIndex"),
            state = AttemptState.from(getString("state")),
            startedAtMs = (getLong("startedAtMs") ?: System.currentTimeMillis()),
            updatedAtMs = (getLong("updatedAtMs") ?: System.currentTimeMillis())
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toAttempt(): QuizAttempt? {
        val quizId = getString("quizId") ?: return null
        return QuizAttempt(
            attemptId = id,
            quizId = quizId,
            quizTitle = getString("quizTitle") ?: "",
            subjectId = getString("subjectId") ?: "",
            quizVersion = number("quizVersion", 1),
            totalQuestions = number("totalQuestions"),
            correctCount = number("correctCount"),
            score = number("score"),
            maxScore = number("maxScore"),
            selections = (get("selections") as? Map<String, Any?>)
                ?.mapNotNull { (key, value) -> (value as? Number)?.let { key to it.toInt() } }
                ?.toMap()
                ?: emptyMap(),
            timeSpentSeconds = number("timeSpentSeconds"),
            startedAtMs = getLong("startedAtMs") ?: 0L,
            submittedAtMs = getLong("submittedAtMs") ?: 0L
        )
    }

    /** Consecutive calendar days with a submission; a gap older than yesterday resets it. */
    private fun streakDays(submittedAtMs: List<Long>): Int {
        if (submittedAtMs.isEmpty()) return 0
        val days = submittedAtMs.map { it / MILLIS_PER_DAY }.distinct().sortedDescending()
        val today = System.currentTimeMillis() / MILLIS_PER_DAY
        if (today - days.first() > 1) return 0
        var streak = 1
        var cursor = days.first()
        for (day in days.drop(1)) {
            if (cursor - day == 1L) {
                streak++
                cursor = day
            } else break
        }
        return streak
    }

    private fun DocumentSnapshot.number(field: String, default: Int = 0): Int =
        (get(field) as? Number)?.toInt() ?: default

    private suspend fun <T> io(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) { runCatching { block() } }

    private companion object {
        const val KEY_ANSWERS = "answers"
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
