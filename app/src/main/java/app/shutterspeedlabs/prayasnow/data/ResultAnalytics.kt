package app.shutterspeedlabs.prayasnow.data

/**
 * Analytics derived from a frozen attempt.
 *
 * Everything here reads only what [Attempt] already stores — the frozen question snapshots
 * and the responses — so these breakdowns work for attempts written before any of the
 * analytics fields existed, and they need no schema change.
 */

enum class AnswerOutcome { CORRECT, INCORRECT, UNATTEMPTED }

/** One question's place in the run: position, time spent, and how it went. */
data class QuestionTiming(
    val index: Int,
    val questionId: String,
    val timeSpentMs: Long,
    val outcome: AnswerOutcome
)

/** Accuracy and marks for one difficulty band. */
data class DifficultyResult(
    val difficulty: String,
    val correct: Int,
    val incorrect: Int,
    val unattempted: Int,
    val scoreHundredths: Int,
    val maxScoreHundredths: Int
) {
    val attempted: Int get() = correct + incorrect
    val total: Int get() = correct + incorrect + unattempted
    val accuracyPercent: Int get() = if (attempted == 0) 0 else Math.round(correct * 100f / attempted)
}

private fun Attempt.outcomeFor(questionId: String, correctIndex: Int): AnswerOutcome {
    val selected = responses[questionId]?.selectedIndex ?: -1
    return when {
        selected < 0 -> AnswerOutcome.UNATTEMPTED
        selected == correctIndex -> AnswerOutcome.CORRECT
        else -> AnswerOutcome.INCORRECT
    }
}

/**
 * Time spent on each question in display order.
 *
 * `timeSpentMs` is only recorded from schema v9 onward, so an older attempt yields zeros;
 * the chart reports that honestly rather than inventing a distribution.
 */
fun questionTimings(attempt: Attempt): List<QuestionTiming> =
    attempt.questions.mapIndexed { index, question ->
        QuestionTiming(
            index = index,
            questionId = question.id,
            timeSpentMs = attempt.responses[question.id]?.timeSpentMs ?: 0L,
            outcome = attempt.outcomeFor(question.id, question.correctIndex)
        )
    }

/** True when at least one question in the attempt carries recorded time. */
fun hasQuestionTiming(attempt: Attempt): Boolean =
    attempt.questions.any { (attempt.responses[it.id]?.timeSpentMs ?: 0L) > 0L }

/**
 * Accuracy per difficulty band, ordered EASY → MEDIUM → HARD so it reads like a ladder.
 *
 * Bands the attempt does not contain are omitted rather than shown as 0%, which would read
 * as "you scored nothing on hard questions" when the truth is "there were none".
 */
fun difficultyBreakdown(attempt: Attempt): List<DifficultyResult> {
    val order = listOf("EASY", "MEDIUM", "HARD")
    val buckets = LinkedHashMap<String, DifficultyResult>()
    attempt.questions.forEach { question ->
        val band = question.difficulty.uppercase().ifBlank { "MEDIUM" }
        val outcome = attempt.outcomeFor(question.id, question.correctIndex)
        val current = buckets[band]
            ?: DifficultyResult(band, 0, 0, 0, 0, 0)
        val points = question.points.coerceAtLeast(1)
        buckets[band] = when (outcome) {
            AnswerOutcome.CORRECT -> current.copy(
                correct = current.correct + 1,
                scoreHundredths = current.scoreHundredths + points * 100,
                maxScoreHundredths = current.maxScoreHundredths + points * 100
            )

            AnswerOutcome.INCORRECT -> current.copy(
                incorrect = current.incorrect + 1,
                maxScoreHundredths = current.maxScoreHundredths + points * 100
            )

            AnswerOutcome.UNATTEMPTED -> current.copy(
                unattempted = current.unattempted + 1,
                maxScoreHundredths = current.maxScoreHundredths + points * 100
            )
        }
    }
    return buckets.values.sortedBy { order.indexOf(it.difficulty).let { i -> if (i < 0) Int.MAX_VALUE else i } }
}

/** Change in score percentage between two attempts, in percentage points. */
fun percentDelta(current: Attempt, previous: Attempt): Int = current.percent - previous.percent