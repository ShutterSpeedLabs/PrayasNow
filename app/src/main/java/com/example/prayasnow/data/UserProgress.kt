package com.example.prayasnow.data

/** Where the user is in a given quiz. Stored as a string in Firestore. */
enum class AttemptState {
    IN_PROGRESS, SUBMITTED;

    companion object {
        fun from(value: String?): AttemptState =
            entries.firstOrNull { it.name == value } ?: IN_PROGRESS
    }
}

/** One answered question. Answers are keyed by question id, never by list index. */
data class AnswerEntry(
    val questionId: String,
    val selectedIndex: Int,
    val selectedText: String,
    val answeredAtMs: Long,
    val timeSpentMs: Long = 0L
)

/**
 * Resumable state for one user in one quiz.
 * Lives at `users/{uid}/progress/{quizId}`. Score is not stored here; it is derived
 * when the attempt is submitted, so an admin editing answers cannot leave a stale
 * score behind.
 */
data class QuizResume(
    val quizId: String,
    val quizVersion: Int,
    val totalQuestions: Int,
    val maxScore: Int,
    val answers: Map<String, AnswerEntry> = emptyMap(),
    val nextQuestionIndex: Int = 0,
    val state: AttemptState = AttemptState.IN_PROGRESS,
    val startedAtMs: Long,
    val updatedAtMs: Long = startedAtMs
) {
    val answeredCount: Int get() = answers.size

    /** A quiz whose question set shrank under a saved attempt still resumes safely. */
    val resumeIndex: Int get() = nextQuestionIndex.coerceIn(0, (totalQuestions - 1).coerceAtLeast(0))
}

/**
 * Immutable record of one finished quiz.
 * Lives at `users/{uid}/attempts/{attemptId}` and is never written again after submit,
 * which is what makes "best score", history and a future leaderboard trustworthy.
 */
data class QuizAttempt(
    val attemptId: String,
    val quizId: String,
    val quizTitle: String,
    val subjectId: String,
    val quizVersion: Int,
    val totalQuestions: Int,
    val correctCount: Int,
    val score: Int,
    val maxScore: Int,
    val selections: Map<String, Int>,
    val timeSpentSeconds: Int,
    val startedAtMs: Long,
    val submittedAtMs: Long
) {
    val percent: Int
        get() = if (maxScore <= 0) 0 else (score.toFloat() / maxScore * 100).toInt().coerceIn(0, 100)
}

/** One row of the browse list: a published quiz the user can start. */
data class QuizListing(
    val quizId: String,
    val title: String,
    val difficulty: String,
    val totalQuestions: Int
)

/** Aggregated numbers for Home and Profile. Everything here is derived from attempts. */
data class UserQuizStats(
    val attemptedQuizzes: Int = 0,
    val completedQuizzes: Int = 0,
    val availableQuizzes: Int = 0,
    val averagePercent: Int = 0,
    val streakDays: Int = 0
)

/**
 * Firestore wire format. Shared by the direct write path and the offline outbox so both
 * produce byte-identical documents, and both keep numeric fields as numbers rather than
 * JSON-fluent doubles.
 */
internal fun AnswerEntry.toStorage(): Map<String, Any> = mapOf(
    "questionId" to questionId,
    "selectedIndex" to selectedIndex,
    "selectedText" to selectedText,
    "answeredAtMs" to answeredAtMs,
    "timeSpentMs" to timeSpentMs
)

internal fun QuizResume.toStorage(): Map<String, Any> = mapOf(
    "quizId" to quizId,
    "quizVersion" to quizVersion,
    "totalQuestions" to totalQuestions,
    "maxScore" to maxScore,
    "answers" to answers.mapValues { (_, answer) -> answer.toStorage() },
    "nextQuestionIndex" to nextQuestionIndex,
    "state" to state.name,
    "startedAtMs" to startedAtMs,
    "updatedAtMs" to updatedAtMs
)

internal fun QuizAttempt.toStorage(): Map<String, Any> = mapOf(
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
