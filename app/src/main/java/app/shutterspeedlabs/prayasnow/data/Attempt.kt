package app.shutterspeedlabs.prayasnow.data

import java.util.UUID

enum class TestMode {
    /** Answers are hidden and the clock runs. */
    EXAM,

    /** Instant feedback, explanations, no clock, no negative marking. */
    PRACTICE;

    companion object {
        fun from(value: String?): TestMode =
            entries.firstOrNull { it.name == value?.uppercase() } ?: EXAM
    }
}

enum class SessionState {
    IN_PROGRESS,
    SUBMITTED;

    companion object {
        fun from(value: String?): SessionState =
            entries.firstOrNull { it.name == value?.uppercase() } ?: IN_PROGRESS
    }
}

/** State of one question inside a saved session. */
data class QuestionResponse(
    val questionId: String,
    val selectedIndex: Int = -1,
    val markedForReview: Boolean = false,
    val visited: Boolean = false,
    val timeSpentMs: Long = 0L,
    /**
     * When this response last changed on the device that wrote it. Two devices editing
     * the same run merge per question by this stamp instead of clobbering the whole
     * session; 0 means a legacy response written before the stamp existed.
     */
    val updatedAtMs: Long = 0L
) {
    val answered: Boolean get() = selectedIndex >= 0
}

/**
 * Resumable test run. Stored at `users/{uid}/sessions/{testId}` and mirrored in Room.
 * One session per test per user: starting again replaces it.
 */
data class TestSession(
    val testId: String,
    val examId: String,
    val mode: TestMode,
    val responses: Map<String, QuestionResponse> = emptyMap(),
    val currentIndex: Int = 0,
    val startedAtMs: Long,
    val updatedAtMs: Long = startedAtMs,
    val remainingSeconds: Int = 0,
    val state: SessionState = SessionState.IN_PROGRESS
) {
    val answeredCount: Int get() = responses.values.count { it.answered }
    val markedCount: Int get() = responses.values.count { it.markedForReview }
    val visitedCount: Int get() = responses.values.count { it.visited }
}

/** Frozen copy of a question so an attempt can be reviewed after content changes. */
data class AttemptQuestion(
    val id: String,
    val sectionId: String,
    val sectionName: String,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val points: Int,
    val topic: String,
    val difficulty: String,
    val reference: QuestionReference? = null,
    val imageUrl: String = "",
    val latexFormula: String = "",
    val formulaDisplay: String = ""
)

data class SectionResult(
    val sectionId: String,
    val name: String,
    val correct: Int,
    val incorrect: Int,
    val unattempted: Int,
    val scoreHundredths: Int,
    val maxScoreHundredths: Int,
    /** Milliseconds the student spent on this section's questions; 0 for older attempts. */
    val timeSpentMs: Long = 0L
) {
    val attempted: Int get() = correct + incorrect
    val accuracyPercent: Int
        get() = if (attempted == 0) 0 else Math.round(correct * 100f / attempted)
}

data class TopicResult(
    val topic: String,
    val correct: Int,
    val incorrect: Int,
    val unattempted: Int,
    val scoreHundredths: Int,
    val maxScoreHundredths: Int
) {
    val attempted: Int get() = correct + incorrect
    val accuracyPercent: Int
        get() = if (attempted == 0) 0 else Math.round(correct * 100f / attempted)
}

/**
 * Immutable record of a finished test. Stored at `users/{uid}/attempts/{attemptId}` and
 * never updated, so history and best-score calculations stay trustworthy.
 *
 * Scores use hundredths of a mark so a 1/3 penalty can be represented exactly.
 */
data class Attempt(
    val attemptId: String = UUID.randomUUID().toString(),
    val testId: String,
    val examId: String,
    val examName: String,
    val testTitle: String,
    val testType: TestType,
    val mode: TestMode,
    val startedAtMs: Long,
    val submittedAtMs: Long,
    val timeSpentSeconds: Int,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val unattemptedCount: Int,
    val scoreHundredths: Int,
    val maxScoreHundredths: Int,
    val accuracyPercent: Int,
    val responses: Map<String, QuestionResponse>,
    val questions: List<AttemptQuestion>,
    val sectionResults: List<SectionResult>,
    val topicResults: List<TopicResult>
) {
    val attemptedCount: Int get() = correctCount + incorrectCount
    val score: Double get() = scoreHundredths / 100.0
    val maxScore: Double get() = maxScoreHundredths / 100.0

    /** Clamped for progress visuals; the signed score itself is shown separately. */
    val percent: Int
        get() = if (maxScoreHundredths <= 0) 0
        else ((scoreHundredths.toLong() * 100 / maxScoreHundredths).toInt()).coerceIn(0, 100)

    fun responseFor(questionId: String): QuestionResponse? = responses[questionId]
}

/** A saved question with enough snapshot data to revise without the network. */
data class Bookmark(
    val questionId: String,
    val testId: String,
    val examId: String,
    val examName: String,
    val testTitle: String,
    val sectionName: String,
    val topic: String,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val reference: QuestionReference? = null,
    val imageUrl: String = "",
    val latexFormula: String = "",
    val formulaDisplay: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * A student's own note on a question.
 *
 * Notes are private and owner-writable, and they are the one piece of user content that is
 * *not* derived from an attempt: a note is written before or after a run and lives as long as
 * the student keeps it. Mirrors the bookmark pattern (owner-only, create/update/delete), and
 * like bookmarks it is a revision aid rather than an assessment record.
 */
data class QuestionNote(
    val questionId: String,
    val testId: String,
    val examId: String,
    val body: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** Aggregated numbers for Home and Profile, derived from the attempt history. */
data class UserStats(
    val testsAttempted: Int = 0,
    val totalAttempts: Int = 0,
    val averagePercent: Int = 0,
    val bestPercent: Int = 0,
    val accuracyPercent: Int = 0,
    val studyMinutes: Int = 0,
    val streakDays: Int = 0,
    val bookmarked: Int = 0
)
