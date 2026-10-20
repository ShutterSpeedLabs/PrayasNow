package com.example.prayasnow.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import java.util.*

@Entity(tableName = "quiz_progress")
@TypeConverters(Converters::class)
data class QuizProgress(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val quizId: String = "", // Unique Firebase Quiz ID
    val score: Int = 0,
    val currentQuestionIndex: Int = 0,
    val userAnswers: Map<String, String> = emptyMap(), // Map of questionId to selectedAnswer
    val questionAnswers: Map<String, QuestionAnswer> = emptyMap(), // Enhanced tracking with unique question IDs
    val lastUpdated: Date = Date(),
    val completed: Boolean = false
)

/**
 * Enhanced answer tracking with unique question ID
 */
data class QuestionAnswer(
    val questionId: String, // Unique Firebase Question ID
    val selectedAnswer: String,
    val isCorrect: Boolean,
    val timeSpent: Long = 0, // Time spent on this question in milliseconds
    val answeredAt: Date = Date()
)