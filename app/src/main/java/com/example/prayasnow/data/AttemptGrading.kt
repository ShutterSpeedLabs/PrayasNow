package com.example.prayasnow.data

/** Outcome of grading one finished run. */
data class GradedAttempt(
    val correctCount: Int,
    val score: Int,
    val maxScore: Int,
    val selections: Map<String, Int>
)

/**
 * Grades [answers] against the question set that was served.
 *
 * Answers are matched by stable question id, never by list position, so an edit that
 * reorders questions cannot move an answer onto a different question. A question with
 * no answer is simply worth nothing; it still counts towards [GradedAttempt.maxScore].
 */
fun gradeAttempt(
    questions: List<Quiz>,
    answers: Map<String, AnswerEntry>
): GradedAttempt {
    var correctCount = 0
    var score = 0
    val selections = LinkedHashMap<String, Int>(answers.size)

    for (question in questions) {
        val key = question.questionKey()
        val entry = answers[key] ?: continue
        selections[key] = entry.selectedIndex
        if (entry.selectedText.trim() == question.answer.trim()) {
            correctCount++
            score += question.points
        }
    }

    return GradedAttempt(
        correctCount = correctCount,
        score = score,
        maxScore = questions.sumOf { it.points },
        selections = selections
    )
}

/** Stable identity for a question row, preferring the Firestore id. */
fun Quiz.questionKey(): String = if (firebaseId.isNotEmpty()) firebaseId else "q_$id"
