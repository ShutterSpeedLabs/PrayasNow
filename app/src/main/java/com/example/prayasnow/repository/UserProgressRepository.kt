package com.example.prayasnow.repository

import com.example.prayasnow.data.AnswerEntry
import com.example.prayasnow.data.AttemptState
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.QuizResume
import com.example.prayasnow.data.UserQuizStats
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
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
 * Documents are parsed field by field instead of with `toObject`, because a Kotlin data
 * class with non-null defaults deserializes missing fields to nulls silently.
 */
@Singleton
class UserProgressRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    /**
     * Progress docs we have already confirmed to exist this session. Lets an answer save
     * be a single `update` instead of an existence read plus a write. Entries are only
     * ever added, never removed, because these documents are not deleted while running.
     */
    private val knownProgressDocs: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    suspend fun loadResume(uid: String, quizId: String): QuizResume? = io {
        val doc = progressCollection(uid).document(quizId).get().await()
        if (!doc.exists()) null else doc.toResume(quizId).also { knownProgressDocs.add(cacheKey(uid, quizId)) }
    }.getOrNull()

    /**
     * Records one answer. Once the progress doc exists this is a single field-path
     * `update`, so answering question B can no longer clobber question A's entry the way
     * the previous whole-map read-modify-write did.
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
        val ref = progressCollection(uid).document(quizId)
        val now = System.currentTimeMillis()
        val scalars = mapOf(
            "quizId" to quizId,
            "quizVersion" to quizVersion,
            "totalQuestions" to totalQuestions,
            "maxScore" to maxScore,
            "nextQuestionIndex" to nextQuestionIndex,
            "state" to AttemptState.IN_PROGRESS.name,
            "updatedAtMs" to now
        )

        if (knownProgressDocs.contains(cacheKey(uid, quizId))) {
            // Keys are interpreted as field paths, so "answers.<questionId>" touches only
            // that one entry. Admin-generated question ids contain no dots.
            ref.update(
                scalars + mapOf("answers.${answer.questionId}" to answer.toStorage())
            ).await()
        } else {
            ref.set(
                scalars + mapOf(
                    "startedAtMs" to now,
                    KEY_ANSWERS to mapOf(answer.questionId to answer.toStorage())
                ),
                SetOptions.merge()
            ).await()
            knownProgressDocs.add(cacheKey(uid, quizId))
        }
    }

    /** Writes the finished attempt, then marks the resume doc submitted. */
    suspend fun submitAttempt(uid: String, attempt: QuizAttempt): Result<Unit> = io {
        attemptsCollection(uid).document(attempt.attemptId).set(attempt.toStorage()).await()
        progressCollection(uid).document(attempt.quizId).set(
            mapOf(
                "state" to AttemptState.SUBMITTED.name,
                "submittedAtMs" to attempt.submittedAtMs,
                "updatedAtMs" to attempt.submittedAtMs,
                "totalQuestions" to attempt.totalQuestions,
                "maxScore" to attempt.maxScore,
                "quizVersion" to attempt.quizVersion
            ),
            SetOptions.merge()
        ).await()
    }

    /**
     * Every attempt for a user, newest first. Callers that need per-quiz best/last
     * should use this and group in memory rather than issuing one query per quiz.
     */
    suspend fun allAttempts(uid: String): List<QuizAttempt> = io {
        attemptsCollection(uid)
            .orderBy("submittedAtMs", Query.Direction.DESCENDING)
            .get()
            .await()
            .documents
            .mapNotNull { it.toAttempt() }
    }.getOrElse { emptyList() }

    suspend fun recentAttempts(uid: String, limit: Int = 20): List<QuizAttempt> = io {
        attemptsCollection(uid)
            .orderBy("submittedAtMs", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .await()
            .documents
            .mapNotNull { it.toAttempt() }
    }.getOrElse { emptyList() }

    /** The most recent submission for a quiz — what the result screen renders. */
    suspend fun latestAttempt(uid: String, quizId: String): QuizAttempt? = io {
        attemptsCollection(uid)
            .whereEqualTo("quizId", quizId)
            .orderBy("submittedAtMs", Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .await()
            .documents
            .firstOrNull()
            ?.toAttempt()
    }.getOrNull()

    suspend fun bestPercent(uid: String, quizId: String): Int? = io {
        attemptsCollection(uid).whereEqualTo("quizId", quizId).get().await()
            .documents.mapNotNull { it.toAttempt() }
            .maxByOrNull { it.percent }?.percent
    }.getOrNull()

    /** Everything Home and Profile show as "stats", derived from real attempts. */
    suspend fun stats(uid: String, availableQuizzes: Int): UserQuizStats = io {
        val attempts = attemptsCollection(uid).get().await().documents.mapNotNull { it.toAttempt() }
        UserQuizStats(
            attemptedQuizzes = attempts.map { it.quizId }.toSet().size,
            completedQuizzes = attempts.size,
            availableQuizzes = availableQuizzes,
            averagePercent = if (attempts.isEmpty()) 0 else attempts.sumOf { it.percent } / attempts.size,
            streakDays = streakDays(attempts.map { it.submittedAtMs })
        )
    }.getOrElse { UserQuizStats(availableQuizzes = availableQuizzes) }

    /**
     * Removes the resumable doc so a retry starts with an empty answer map. Without this,
     * field-path updates would merge new answers into the previous submitted run's answers.
     */
    suspend fun resetResume(uid: String, quizId: String): Result<Unit> = io {
        progressCollection(uid).document(quizId).delete().await()
        knownProgressDocs.remove(cacheKey(uid, quizId))
    }

    /** Wipes the cached existence set when the user changes, so a new uid re-reads. */
    fun onUserChanged() = knownProgressDocs.clear()

    private fun progressCollection(uid: String) =
        firestore.collection("users").document(uid).collection(KEY_PROGRESS)

    private fun attemptsCollection(uid: String) =
        firestore.collection("users").document(uid).collection(KEY_ATTEMPTS)

    private fun cacheKey(uid: String, quizId: String) = "$uid/$quizId"

    private fun AnswerEntry.toStorage() = mapOf(
        "questionId" to questionId,
        "selectedIndex" to selectedIndex,
        "selectedText" to selectedText,
        "answeredAtMs" to answeredAtMs,
        "timeSpentMs" to timeSpentMs
    )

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

    private fun QuizAttempt.toStorage() = mapOf(
        "attemptId" to attemptId,
        "quizId" to quizId,
        "quizTitle" to quizTitle,
        "subjectId" to subjectId,
        "quizVersion" to quizVersion,
        "totalQuestions" to totalQuestions,
        "correctCount" to correctCount,
        "score" to score,
        "maxScore" to maxScore,
        "selections" to selections,
        "timeSpentSeconds" to timeSpentSeconds,
        "startedAtMs" to startedAtMs,
        "submittedAtMs" to submittedAtMs
    )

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
        const val KEY_PROGRESS = "progress"
        const val KEY_ATTEMPTS = "attempts"
        const val KEY_ANSWERS = "answers"
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
