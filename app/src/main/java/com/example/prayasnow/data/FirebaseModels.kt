package com.example.prayasnow.data

import com.google.firebase.Timestamp
import java.util.*

/**
 * Firebase-ready Question model with unique ID
 */
data class FirebaseQuestion(
    val id: String = UUID.randomUUID().toString(), // Unique question ID
    val quizId: String = "", // Reference to the quiz this question belongs to
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctAnswer: String = "",
    val explanation: String = "",
    val difficulty: String = "MEDIUM", // EASY, MEDIUM, HARD
    val tags: List<String> = emptyList(),
    val imageUrl: String = "", // Optional question image
    val timeLimit: Int = 60, // Time limit in seconds
    val points: Int = 10, // Points for correct answer
    val createdAt: Timestamp = Timestamp.now(),
    val updatedAt: Timestamp = Timestamp.now(),
    val createdBy: String = "system",
    val isActive: Boolean = true,
    val version: Int = 1
) {
    // No-argument constructor for Firebase
    constructor() : this(
        id = "",
        quizId = "",
        question = "",
        options = emptyList(),
        correctAnswer = "",
        explanation = "",
        difficulty = "MEDIUM",
        tags = emptyList(),
        imageUrl = "",
        timeLimit = 60,
        points = 10,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now(),
        createdBy = "system",
        isActive = true,
        version = 1
    )
}

/**
 * Firebase-ready Quiz model containing multiple questions
 */
data class FirebaseQuiz(
    val id: String = UUID.randomUUID().toString(), // Unique quiz ID
    val title: String = "",
    val description: String = "",
    val subjectId: String = "", // e.g., "science", "history"
    val category: String = "", // e.g., "physics", "chemistry"
    val questionIds: List<String> = emptyList(), // References to FirebaseQuestion IDs
    val totalQuestions: Int = 0,
    val totalPoints: Int = 0,
    val timeLimit: Int = 0, // Total time limit in seconds
    val difficulty: String = "MEDIUM",
    val tags: List<String> = emptyList(),
    val thumbnailUrl: String = "", // Optional quiz thumbnail
    val isPublished: Boolean = true,
    val isActive: Boolean = true,
    val createdAt: Timestamp = Timestamp.now(),
    val updatedAt: Timestamp = Timestamp.now(),
    val createdBy: String = "system",
    val version: Int = 1,
    val metadata: Map<String, Any> = emptyMap() // Additional metadata
) {
    // No-argument constructor for Firebase
    constructor() : this(
        id = "",
        title = "",
        description = "",
        subjectId = "",
        category = "",
        questionIds = emptyList(),
        totalQuestions = 0,
        totalPoints = 0,
        timeLimit = 0,
        difficulty = "MEDIUM",
        tags = emptyList(),
        thumbnailUrl = "",
        isPublished = true,
        isActive = true,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now(),
        createdBy = "system",
        version = 1,
        metadata = emptyMap()
    )
}

/**
 * Subject model for organizing quizzes
 */
data class FirebaseSubject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
    val iconName: String = "", // Icon identifier
    val color: String = "#4CAF50", // Hex color code
    val categories: List<String> = emptyList(), // Sub-categories
    val quizCount: Int = 0, // Number of quizzes in this subject
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Timestamp = Timestamp.now(),
    val updatedAt: Timestamp = Timestamp.now()
) {
    constructor() : this(
        id = "",
        name = "",
        description = "",
        iconName = "",
        color = "#4CAF50",
        categories = emptyList(),
        quizCount = 0,
        isActive = true,
        sortOrder = 0,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now()
    )
}

/**
 * Quiz attempt/session model for tracking user progress
 */
data class FirebaseQuizAttempt(
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val quizId: String = "",
    val questionAnswers: Map<String, String> = emptyMap(), // questionId -> selectedAnswer
    val score: Int = 0,
    val totalQuestions: Int = 0,
    val correctAnswers: Int = 0,
    val timeSpent: Int = 0, // Time spent in seconds
    val isCompleted: Boolean = false,
    val completedAt: Timestamp? = null,
    val startedAt: Timestamp = Timestamp.now(),
    val lastUpdated: Timestamp = Timestamp.now()
) {
    constructor() : this(
        id = "",
        userId = "",
        quizId = "",
        questionAnswers = emptyMap(),
        score = 0,
        totalQuestions = 0,
        correctAnswers = 0,
        timeSpent = 0,
        isCompleted = false,
        completedAt = null,
        startedAt = Timestamp.now(),
        lastUpdated = Timestamp.now()
    )
}
