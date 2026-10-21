package com.example.prayasnow.data

import com.google.firebase.Timestamp
import java.util.UUID

/**
 * Form state for the admin panel. These types are UI-only; the repository writes
 * explicit field maps rather than serialising them, so adding a field here never
 * silently changes what a save does.
 */

data class SubjectForm(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val iconName: String = "quiz",
    val isActive: Boolean = true
) {
    fun toFirebaseSubject(): FirebaseSubject = FirebaseSubject(
        id = id.ifEmpty { UUID.randomUUID().toString() },
        name = name.trim(),
        description = description.trim(),
        iconName = iconName.trim(),
        color = "#4CAF50",
        categories = emptyList(),
        quizCount = 0,
        isActive = isActive,
        sortOrder = 0,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now()
    )

    companion object {
        fun fromFirebaseSubject(subject: FirebaseSubject) = SubjectForm(
            id = subject.id,
            name = subject.name,
            description = subject.description,
            iconName = subject.iconName,
            isActive = subject.isActive
        )
    }
}

data class QuizForm(
    val id: String = "",
    val subjectId: String = "",
    val title: String = "",
    val description: String = "",
    val difficulty: String = "MEDIUM",
    val timeLimit: Int = 30,
    val isActive: Boolean = true
) {
    fun toFirebaseQuiz(): FirebaseQuiz = FirebaseQuiz(
        id = id.ifEmpty { UUID.randomUUID().toString() },
        subjectId = subjectId,
        title = title.trim(),
        description = description.trim(),
        difficulty = difficulty,
        timeLimit = timeLimit,
        questionIds = emptyList(),
        isActive = isActive,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now()
    )

    companion object {
        fun fromFirebaseQuiz(quiz: FirebaseQuiz) = QuizForm(
            id = quiz.id,
            subjectId = quiz.subjectId,
            title = quiz.title,
            description = quiz.description,
            difficulty = quiz.difficulty.uppercase(),
            timeLimit = if (quiz.timeLimit > 0) quiz.timeLimit else 30,
            isActive = quiz.isActive
        )
    }
}

data class QuestionForm(
    val id: String = "",
    val quizId: String = "",
    val question: String = "",
    val options: List<String> = listOf("", "", "", ""),
    val correctAnswer: String = "",
    val explanation: String = "",
    val difficulty: String = "MEDIUM",
    val points: Int = 1,
    val isActive: Boolean = true
) {
    fun toFirebaseQuestion(): FirebaseQuestion = FirebaseQuestion(
        id = id.ifEmpty { UUID.randomUUID().toString() },
        quizId = quizId,
        question = question.trim(),
        options = options.map { it.trim() }.filter { it.isNotEmpty() },
        correctAnswer = correctAnswer.trim(),
        explanation = explanation.trim(),
        difficulty = difficulty,
        points = points,
        isActive = isActive,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now()
    )

    companion object {
        const val MAX_OPTIONS = 6

        fun fromFirebaseQuestion(question: FirebaseQuestion): QuestionForm {
            // The editor always shows four option rows, even for legacy questions
            // that were saved with fewer.
            val options = question.options.toMutableList()
            while (options.size < 4) options.add("")
            return QuestionForm(
                id = question.id,
                quizId = question.quizId,
                question = question.question,
                options = options,
                correctAnswer = question.correctAnswer,
                explanation = question.explanation,
                difficulty = question.difficulty.uppercase(),
                points = question.points.coerceAtLeast(1),
                isActive = question.isActive
            )
        }
    }
}

enum class AdminScreen {
    SUBJECTS,
    QUIZZES,
    QUESTIONS
}
