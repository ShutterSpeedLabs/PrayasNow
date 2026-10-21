package com.example.prayasnow.data

/**
 * In-session state for taking one quiz. Score is not accumulated while answering —
 * it is derived once, at submit time, from [answers] against the question set, so
 * re-tapping an option can no longer inflate it.
 */
data class QuizState(
    val currentQuestionIndex: Int = 0,
    val totalQuestions: Int = 0,
    val selectedAnswer: String? = null,
    val isAnswerSelected: Boolean = false,
    val isAnswerCorrect: Boolean = false,
    val score: Int = 0,
    val maxScore: Int = 0,
    val answers: Map<String, AnswerEntry> = emptyMap(),
    /** 0 when the quiz is untimed. */
    val timeLimitSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val completed: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
) {
    val percent: Int get() = if (maxScore <= 0) 0 else (score * 100 / maxScore).coerceIn(0, 100)

    val isLastQuestion: Boolean
        get() = totalQuestions == 0 || currentQuestionIndex >= totalQuestions - 1

    val progress: Float
        get() = if (totalQuestions <= 0) 0f
        else (currentQuestionIndex + 1).toFloat() / totalQuestions.toFloat()
}
