package com.example.prayasnow.data

/**
 * Data models for admin operations - adding and editing Firebase content
 */

data class SubjectForm(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val iconName: String = "quiz",
    val isActive: Boolean = true
) {
    fun toFirebaseSubject(): FirebaseSubject {
        return FirebaseSubject(
            id = if (id.isEmpty()) generateSubjectId() else id,
            name = name,
            description = description,
            iconName = iconName,
            color = "#4CAF50",
            categories = emptyList(),
            quizCount = 0,
            isActive = isActive,
            sortOrder = 0,
            createdAt = com.google.firebase.Timestamp.now(),
            updatedAt = com.google.firebase.Timestamp.now()
        )
    }
    
    companion object {
        fun fromFirebaseSubject(subject: FirebaseSubject): SubjectForm {
            return SubjectForm(
                id = subject.id,
                name = subject.name,
                description = subject.description,
                iconName = subject.iconName,
                isActive = subject.isActive
            )
        }
        
        private fun generateSubjectId(): String {
            return "subject_${System.currentTimeMillis()}"
        }
    }
}

data class QuizForm(
    val id: String = "",
    val subjectId: String = "",
    val title: String = "",
    val description: String = "",
    val difficulty: String = "medium",
    val timeLimit: Int = 30,
    val questionIds: List<String> = emptyList(),
    val useExistingQuestions: Boolean = false,
    val selectedQuestionIds: List<String> = emptyList(),
    val isActive: Boolean = true
) {
    fun toFirebaseQuiz(): FirebaseQuiz {
        return FirebaseQuiz(
            id = if (id.isEmpty()) generateQuizId() else id,
            subjectId = subjectId,
            title = title,
            description = description,
            difficulty = difficulty,
            timeLimit = timeLimit,
            questionIds = if (useExistingQuestions) selectedQuestionIds else questionIds,
            isActive = isActive,
            createdAt = com.google.firebase.Timestamp.now(),
            updatedAt = com.google.firebase.Timestamp.now()
        )
    }
    
    companion object {
        fun fromFirebaseQuiz(quiz: FirebaseQuiz): QuizForm {
            return QuizForm(
                id = quiz.id,
                subjectId = quiz.subjectId,
                title = quiz.title,
                description = quiz.description,
                difficulty = quiz.difficulty,
                timeLimit = quiz.timeLimit,
                questionIds = quiz.questionIds,
                isActive = quiz.isActive
            )
        }
        
        private fun generateQuizId(): String {
            return "quiz_${System.currentTimeMillis()}"
        }
    }
}

data class QuestionForm(
    val id: String = "",
    val quizId: String = "",
    val question: String = "",
    val options: List<String> = listOf("", "", "", ""),
    val correctAnswer: String = "",
    val explanation: String = "",
    val difficulty: String = "medium",
    val tags: List<String> = emptyList(),
    val isActive: Boolean = true
) {
    fun toFirebaseQuestion(): FirebaseQuestion {
        return FirebaseQuestion(
            id = if (id.isEmpty()) generateQuestionId() else id,
            quizId = quizId,
            question = question,
            options = options.filter { it.isNotBlank() },
            correctAnswer = correctAnswer,
            explanation = explanation,
            difficulty = difficulty,
            tags = tags,
            isActive = isActive,
            createdAt = com.google.firebase.Timestamp.now(),
            updatedAt = com.google.firebase.Timestamp.now()
        )
    }
    
    companion object {
        fun fromFirebaseQuestion(question: FirebaseQuestion): QuestionForm {
            // Ensure we have at least 4 options for the form
            val formOptions = question.options.toMutableList()
            while (formOptions.size < 4) {
                formOptions.add("")
            }
            
            return QuestionForm(
                id = question.id,
                quizId = question.quizId,
                question = question.question,
                options = formOptions,
                correctAnswer = question.correctAnswer,
                explanation = question.explanation,
                difficulty = question.difficulty,
                tags = question.tags,
                isActive = question.isActive
            )
        }
        
        private fun generateQuestionId(): String {
            return "question_${System.currentTimeMillis()}"
        }
    }
}

enum class AdminScreen {
    SUBJECTS,
    QUIZZES,
    QUESTIONS
}

enum class DifficultyLevel(val displayName: String) {
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard"),
    EXPERT("Expert")
}

data class AdminOperationResult(
    val success: Boolean,
    val message: String,
    val data: Any? = null
)
