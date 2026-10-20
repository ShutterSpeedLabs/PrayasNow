package com.example.prayasnow.utils

import com.example.prayasnow.data.*
import com.example.prayasnow.repository.FirebaseQuizDataRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseSeeder @Inject constructor(
    private val firebaseQuizRepository: FirebaseQuizDataRepository
) {
    
    suspend fun seedDatabase() {
        try {
            println("🌱 Starting Firebase database seeding...")
            
            // Create subjects first
            val subjects = createSubjects()
            
            // Create questions and quizzes for each subject
            subjects.forEach { subject ->
                when (subject.id) {
                    "science" -> seedScienceData(subject.id)
                    "history" -> seedHistoryData(subject.id)
                    "geography" -> seedGeographyData(subject.id)
                    "mathematics" -> seedMathematicsData(subject.id)
                }
            }
            
            println("✅ Firebase database seeding completed successfully!")
        } catch (e: Exception) {
            println("❌ Error seeding Firebase database: ${e.message}")
            throw e
        }
    }
    
    private suspend fun createSubjects(): List<FirebaseSubject> {
        val subjects = listOf(
            FirebaseSubject(
                id = "science",
                name = "Science",
                description = "Physics, Chemistry, Biology",
                iconName = "science",
                color = "#4CAF50",
                categories = listOf("Physics", "Chemistry", "Biology"),
                sortOrder = 1
            ),
            FirebaseSubject(
                id = "history",
                name = "History",
                description = "World History, Ancient Civilizations",
                iconName = "history_edu",
                color = "#9C27B0",
                categories = listOf("World War II", "Ancient History"),
                sortOrder = 2
            ),
            FirebaseSubject(
                id = "geography",
                name = "Geography",
                description = "World Geography, Capitals",
                iconName = "public",
                color = "#2196F3",
                categories = listOf("World Capitals", "Countries"),
                sortOrder = 3
            ),
            FirebaseSubject(
                id = "mathematics",
                name = "Mathematics",
                description = "Algebra, Geometry, Statistics",
                iconName = "calculate",
                color = "#FF9800",
                categories = listOf("Basic Algebra", "Geometry"),
                sortOrder = 4
            )
        )
        
        subjects.forEach { subject ->
            firebaseQuizRepository.createSubject(subject)
        }
        
        return subjects
    }
    
    private suspend fun seedScienceData(subjectId: String) {
        // Physics Questions
        val physicsQuestions = createPhysicsQuestions()
        physicsQuestions.forEach { question ->
            firebaseQuizRepository.createQuestion(question)
        }
        
        val physicsQuiz = FirebaseQuiz(
            id = "quiz_science_physics_basics",
            title = "Basic Physics",
            description = "Fundamental concepts in physics",
            subjectId = subjectId,
            category = "Physics",
            questionIds = physicsQuestions.map { it.id },
            totalQuestions = physicsQuestions.size,
            totalPoints = physicsQuestions.sumOf { it.points },
            timeLimit = physicsQuestions.size * 60,
            difficulty = "MEDIUM",
            tags = listOf("physics", "basics", "fundamentals")
        )
        
        firebaseQuizRepository.createQuiz(physicsQuiz)
    }
    
    private fun createPhysicsQuestions(): List<FirebaseQuestion> {
        return listOf(
            FirebaseQuestion(
                id = "q_physics_001",
                question = "What is the speed of light in vacuum?",
                options = listOf("300,000 km/s", "150,000 km/s", "299,792,458 m/s", "186,000 miles/s"),
                correctAnswer = "299,792,458 m/s",
                explanation = "The speed of light in vacuum is exactly 299,792,458 meters per second.",
                difficulty = "MEDIUM",
                tags = listOf("physics", "light", "constants"),
                points = 10
            ),
            FirebaseQuestion(
                id = "q_physics_002",
                question = "What is Newton's first law of motion?",
                options = listOf(
                    "F = ma",
                    "An object at rest stays at rest unless acted upon by a force",
                    "For every action, there is an equal and opposite reaction",
                    "Energy cannot be created or destroyed"
                ),
                correctAnswer = "An object at rest stays at rest unless acted upon by a force",
                explanation = "Newton's first law states that an object at rest stays at rest and an object in motion stays in motion unless acted upon by an external force.",
                difficulty = "EASY",
                tags = listOf("physics", "newton", "motion"),
                points = 10
            ),
            FirebaseQuestion(
                id = "q_physics_003",
                question = "What is the unit of electric current?",
                options = listOf("Volt", "Ampere", "Ohm", "Watt"),
                correctAnswer = "Ampere",
                explanation = "The ampere (A) is the SI unit of electric current.",
                difficulty = "EASY",
                tags = listOf("physics", "electricity", "units"),
                points = 10
            )
            // Additional questions would be added here...
        )
    }
    
    // Additional seed methods for other subjects would be implemented similarly
    private suspend fun seedHistoryData(subjectId: String) {
        // Implementation for history questions and quizzes
    }
    
    private suspend fun seedGeographyData(subjectId: String) {
        // Implementation for geography questions and quizzes
    }
    
    private suspend fun seedMathematicsData(subjectId: String) {
        // Implementation for mathematics questions and quizzes
    }
}
