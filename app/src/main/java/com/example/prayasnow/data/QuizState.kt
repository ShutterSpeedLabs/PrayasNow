package com.example.prayasnow.data

data class QuizState(
    val currentQuestionIndex: Int = 0,
    val totalQuestions: Int = 1,
    val selectedAnswer: String? = null,
    val isAnswerSelected: Boolean = false,
    val isAnswerCorrect: Boolean = false,
    val score: Int = 0,
    val showResult: Boolean = false,
    val userAnswers: Map<String, String> = emptyMap(), // Legacy: questionIndex/questionId to answer
    val questionAnswers: Map<String, QuestionAnswer> = emptyMap(), // Enhanced: questionId to detailed answer
    val completed: Boolean = false
)
