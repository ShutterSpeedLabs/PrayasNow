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
    val points: Int = 1, // Points awarded for a correct answer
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
        points = 1,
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
    val timeLimit: Int = 30, // Total time limit in minutes; 0 = untimed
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
        timeLimit = 30,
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
