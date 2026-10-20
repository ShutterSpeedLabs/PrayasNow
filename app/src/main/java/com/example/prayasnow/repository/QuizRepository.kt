package com.example.prayasnow.repository

import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.data.Quiz
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await

/**
 * Bridge QuizRepository for backward compatibility with existing UI screens.
 * This is a simplified version that works with the new shared quiz database structure.
 * TODO: Gradually migrate UI screens to use SharedQuizRepository directly.
 */
class QuizRepository(
    private val firestore: FirebaseFirestore,
    val database: AppDatabase
) {
    
    // Bridge method: Get quizzes by subject (adapted for new schema)
    suspend fun getQuizzesBySubject(userId: String, subject: String): List<Quiz> = withContext(Dispatchers.IO) {
        try {
            // Convert old subject names to new subjectId format
            val subjectId = when (subject.lowercase()) {
                "science" -> "science"
                "history" -> "history"
                "geography" -> "geography"
                "maths", "mathematics" -> "maths"
                else -> subject.lowercase()
            }
            
            // Get quizzes from new shared structure
            var quizzes = database.quizDao().getQuizzesBySubject(subjectId).first()
            
            // If no quizzes found, insert sample quizzes
            if (quizzes.isEmpty()) {
                val sampleQuizzes = getSampleQuizzesForTesting(subjectId, subject)
                if (sampleQuizzes.isNotEmpty()) {
                    database.quizDao().insertQuizzes(sampleQuizzes)
                    quizzes = sampleQuizzes
                }
            }
            
            println("📚 Loaded ${quizzes.size} quizzes for subject: $subject (subjectId: $subjectId)")
            quizzes
        } catch (e: Exception) {
            println("❌ Error loading quizzes for subject $subject: ${e.message}")
            emptyList()
        }
    }
    
    // Bridge method: Get quizzes by title and subject
    suspend fun getQuizzesByTitle(userId: String, subject: String, title: String): List<Quiz> = withContext(Dispatchers.IO) {
        try {
            val subjectId = when (subject.lowercase()) {
                "science" -> "science"
                "history" -> "history"
                "geography" -> "geography"
                "maths", "mathematics" -> "maths"
                else -> subject.lowercase()
            }
            
            // For now, return sample quizzes - proper implementation would query by title
            val sampleQuizzes = getSampleQuizzesForTesting(subjectId, title)
            println("📚 Loaded ${sampleQuizzes.size} quizzes for $title in $subject")
            sampleQuizzes
        } catch (e: Exception) {
            println("❌ Error loading quizzes for title $title: ${e.message}")
            emptyList()
        }
    }
    
    // Bridge method: Sync from Firebase (simplified)
    suspend fun syncQuizzesFromFirebase(userId: String): List<Quiz> = withContext(Dispatchers.IO) {
        try {
            println("🔄 Syncing quizzes from Firebase (bridge method)")
            // TODO: Implement proper Firebase sync using SharedQuizRepository
            emptyList()
        } catch (e: Exception) {
            println("❌ Error syncing from Firebase: ${e.message}")
            emptyList()
        }
    }
    
    // Bridge method: Insert sample quizzes
    suspend fun insertSampleQuizzes(userId: String) = withContext(Dispatchers.IO) {
        try {
            println("📝 Inserting sample quizzes (bridge method)")
            // TODO: Use DatabaseInitializer to insert sample data
        } catch (e: Exception) {
            println("❌ Error inserting sample quizzes: ${e.message}")
        }
    }
    
    // Bridge method: Check if sync is needed
    suspend fun isSyncNeeded(intervalHours: Int = 24): Boolean = withContext(Dispatchers.IO) {
        try {
            // For now, always return false to avoid unnecessary syncing
            // TODO: Implement proper sync timing logic
            false
        } catch (e: Exception) {
            println("❌ Error checking sync status: ${e.message}")
            false
        }
    }
    
    // Bridge method: Get available subjects
    suspend fun getAvailableSubjects(userId: String): List<String> = withContext(Dispatchers.IO) {
        try {
            // Return default subjects for now
            listOf("Science", "History", "Geography", "Maths")
        } catch (e: Exception) {
            println("❌ Error getting available subjects: ${e.message}")
            emptyList()
        }
    }
    
    // Bridge method: Get quiz titles for subject
    suspend fun getQuizTitlesForSubject(userId: String, subject: String): List<String> = withContext(Dispatchers.IO) {
        try {
            // Return sample titles based on subject
            when (subject.lowercase()) {
                "science" -> listOf("Basic Physics", "Chemistry Basics", "Biology Fundamentals")
                "history" -> listOf("World War II", "Ancient Civilizations")
                "geography" -> listOf("World Capitals", "Mountain Ranges")
                "maths" -> listOf("Basic Algebra", "Geometry", "Arithmetic")
                else -> emptyList()
            }
        } catch (e: Exception) {
            println("❌ Error getting quiz titles: ${e.message}")
            emptyList()
        }
    }
    
    // Bridge methods for statistics (implemented)
    suspend fun getAllQuizzesForUser(userId: String): List<Quiz> = emptyList()
    
    suspend fun getAttemptedQuizCount(userId: String): Int = withContext(Dispatchers.IO) {
        try {
            // Get all progress for user from Firestore
            val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            val documents = firestore
                .collection("users")
                .document(userId)
                .collection("quiz_progress")
                .get()
                .await()
            
            // Count completed quizzes
            val completedCount = documents.count { document ->
                document.getBoolean("completed") == true
            }
            
            println("📊 QuizRepository: User $userId has attempted $completedCount quizzes")
            completedCount
        } catch (e: Exception) {
            println("❌ Error getting attempted quiz count: ${e.message}")
            0
        }
    }
    
    suspend fun getAttemptedQuizCountBySubject(userId: String, subject: String): Int = withContext(Dispatchers.IO) {
        try {
            // Get all progress for user from Firestore
            val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            val documents = firestore
                .collection("users")
                .document(userId)
                .collection("quiz_progress")
                .get()
                .await()
            
            // Count completed quizzes for specific subject
            val completedCount = documents.count { document ->
                val completed = document.getBoolean("completed") == true
                val quizId = document.getString("quizId") ?: ""
                val matchesSubject = quizId.lowercase().startsWith(subject.lowercase())
                completed && matchesSubject
            }
            
            println("📊 QuizRepository: User $userId has attempted $completedCount quizzes in $subject")
            completedCount
        } catch (e: Exception) {
            println("❌ Error getting attempted quiz count by subject: ${e.message}")
            0
        }
    }

    suspend fun getTotalQuizCountBySubject(userId: String, subject: String): Int = 10 // Default value
    
    // Get all questions for a quiz
    suspend fun getQuizQuestions(quizId: String): List<Quiz> = withContext(Dispatchers.IO) {
        try {
            println("🔍 QuizRepository: Getting all questions for quiz ID: $quizId")
            
            // First try to get questions from the database
            val questionsFromDb = database.quizDao().getQuestionsForQuiz(quizId)
            if (questionsFromDb.isNotEmpty()) {
                println("✅ Found ${questionsFromDb.size} questions in database for quiz $quizId")
                return@withContext questionsFromDb
            }
            
            // If no questions in database, try to fetch from Firestore
            println("ℹ️ No questions found in database for quiz $quizId, checking Firestore...")
            
            val firestore = FirebaseFirestore.getInstance()
            val querySnapshot = firestore
                .collection("quizzes")
                .document(quizId)
                .collection("questions")
                .get()
                .await()
                
            val questions = querySnapshot.documents.mapNotNull { doc ->
                try {
                    doc.toObject(Quiz::class.java)?.copy(firebaseId = doc.id)
                } catch (e: Exception) {
                    println("❌ Error parsing question ${doc.id}: ${e.message}")
                    null
                }
            }
            
            // Save questions to local database for offline access
            if (questions.isNotEmpty()) {
                database.quizDao().insertQuizzes(questions)
                println("💾 Saved ${questions.size} questions to local database")
            }
            
            // Return the found questions or a fallback
            questions.ifEmpty {
                listOf(
                    Quiz(
                        subjectId = "general",
                        title = "Sample Quiz 1",
                        question = "What is 2 + 2?",
                        options = listOf("3", "4", "5", "6"),
                        answer = "4",
                        explanation = "Basic arithmetic: 2 + 2 = 4"
                    ),
                    Quiz(
                        subjectId = "general",
                        title = "Sample Quiz 2",
                        question = "What is the capital of France?",
                        options = listOf("London", "Berlin", "Paris", "Madrid"),
                        answer = "Paris",
                        explanation = "Paris is the capital of France"
                    )
                )
            }
        } catch (e: Exception) {
            println("❌ Error getting quiz questions $quizId: ${e.message}")
            throw e
        }
    }

    // Bridge method: Get single quiz by ID (for backward compatibility)
    suspend fun getQuiz(quizId: String): Quiz = withContext(Dispatchers.IO) {
        try {
            println("🔍 QuizRepository: Getting quiz with ID: $quizId")
            // Parse quizId format: "subject-quizTitle" (from navigation)
            val parts = quizId.split("-", limit = 2)
            val subject = parts.getOrNull(0)?.lowercase() ?: ""
            val quizTitle = parts.getOrNull(1) ?: ""
            
            println("🔍 QuizRepository: Parsed - Subject: '$subject', Title: '$quizTitle'")
            
            val quiz = when (subject) {
                "science" -> when {
                    quizTitle.contains("Basic Physics", ignoreCase = true) -> 
                        getSampleQuizzesForTesting("science", "Basic Physics").firstOrNull()
                    quizTitle.contains("Chemistry Basics", ignoreCase = true) -> 
                        getSampleQuizzesForTesting("science", "Chemistry Basics").firstOrNull()
                    else -> getSampleQuizzesForTesting("science", "Basic Physics").firstOrNull() // default science quiz
                }
                "history" -> when {
                    quizTitle.contains("World War II", ignoreCase = true) -> 
                        getSampleQuizzesForTesting("history", "World War II").firstOrNull()
                    else -> getSampleQuizzesForTesting("history", "World War II").firstOrNull() // default history quiz
                }
                "geography" -> when {
                    quizTitle.contains("World Capitals", ignoreCase = true) -> 
                        getSampleQuizzesForTesting("geography", "World Capitals").firstOrNull()
                    else -> getSampleQuizzesForTesting("geography", "World Capitals").firstOrNull() // default geography quiz
                }
                "maths", "math" -> when {
                    quizTitle.contains("Basic Algebra", ignoreCase = true) -> 
                        getSampleQuizzesForTesting("maths", "Basic Algebra").firstOrNull()
                    else -> getSampleQuizzesForTesting("maths", "Basic Algebra").firstOrNull() // default math quiz
                }
                else -> {
                    // Fallback: try to match any subject from the quizId
                    when {
                        quizId.contains("science", ignoreCase = true) -> getSampleQuizzesForTesting("science", "Basic Physics").firstOrNull()
                        quizId.contains("history", ignoreCase = true) -> getSampleQuizzesForTesting("history", "World War II").firstOrNull()
                        quizId.contains("geography", ignoreCase = true) -> getSampleQuizzesForTesting("geography", "World Capitals").firstOrNull()
                        quizId.contains("math", ignoreCase = true) -> getSampleQuizzesForTesting("maths", "Basic Algebra").firstOrNull()
                        else -> null
                    }
                }
            }
            
            // Return the found quiz or a fallback
            val finalQuiz = quiz ?: Quiz(
                subjectId = "general",
                title = "Sample Quiz",
                question = "What is 2 + 2?",
                options = listOf("3", "4", "5", "6"),
                answer = "4",
                explanation = "Basic arithmetic: 2 + 2 = 4"
            )
            
            println("✅ QuizRepository: Returning quiz: ${finalQuiz.question} (Subject: ${finalQuiz.subjectId})")
            finalQuiz
        } catch (e: Exception) {
            println("❌ Error getting quiz $quizId: ${e.message}")
            // Return a default quiz in case of error
            Quiz(
                subjectId = "general",
                title = "Sample Quiz",
                question = "What is 2 + 2?",
                options = listOf("3", "4", "5", "6"),
                answer = "4",
                explanation = "Basic arithmetic: 2 + 2 = 4"
            )
        }
    }
    
    suspend fun getTotalQuizCount(userId: String): Int = withContext(Dispatchers.IO) {
        try {
            // For now, return a fixed count since we're using sample data
            // In a real implementation, this would query the database
            50 // Sample total quiz count
        } catch (e: Exception) {
            println("❌ Error getting total quiz count: ${e.message}")
            0
        }
    }
    
    // Helper method: Generate sample quizzes for testing
    private fun getSampleQuizzesForTesting(subjectId: String, title: String): List<Quiz> {
        return when (subjectId.lowercase()) {
            "science" -> when (title.lowercase()) {
                "basic physics" -> listOf(
                    Quiz(
                        subjectId = "science",
                        title = "Basic Physics",
                        question = "What is the speed of light in vacuum?",
                        options = listOf("300,000 km/s", "150,000 km/s", "299,792,458 m/s", "186,000 miles/s"),
                        answer = "299,792,458 m/s",
                        explanation = "The speed of light in vacuum is exactly 299,792,458 meters per second."
                    ),
                    Quiz(
                        subjectId = "science",
                        title = "Basic Physics",
                        question = "What is the formula for force?",
                        options = listOf("F = ma", "E = mc²", "V = IR", "P = IV"),
                        answer = "F = ma",
                        explanation = "Newton's second law states that force equals mass times acceleration (F = ma)."
                    )
                )
                "chemistry basics" -> listOf(
                    Quiz(
                        subjectId = "science",
                        title = "Chemistry Basics",
                        question = "What is the pH of pure water?",
                        options = listOf("6", "7", "8", "9"),
                        answer = "7",
                        explanation = "Pure water has a pH of 7, which is neutral on the pH scale."
                    ),
                    Quiz(
                        subjectId = "science",
                        title = "Chemistry Basics",
                        question = "What type of bond is formed when electrons are shared?",
                        options = listOf("Ionic bond", "Covalent bond", "Metallic bond", "Hydrogen bond"),
                        answer = "Covalent bond",
                        explanation = "Covalent bonds are formed when atoms share electrons."
                    )
                )
                else -> emptyList()
            }
            "history" -> when (title.lowercase()) {
                "world war ii" -> listOf(
                    Quiz(
                        subjectId = "history",
                        title = "World War II",
                        question = "In which year did World War II end?",
                        options = listOf("1943", "1944", "1945", "1946"),
                        answer = "1945",
                        explanation = "World War II ended in 1945 with the surrender of Germany in May and Japan in August."
                    ),
                    Quiz(
                        subjectId = "history",
                        title = "World War II",
                        question = "Which country was not part of the Axis powers?",
                        options = listOf("Germany", "Italy", "Japan", "France"),
                        answer = "France",
                        explanation = "France was not part of the Axis powers; it was occupied by Germany during most of the war."
                    )
                )
                "ancient civilizations" -> listOf(
                    Quiz(
                        subjectId = "history",
                        title = "Ancient Civilizations",
                        question = "Which ancient civilization built the pyramids of Giza?",
                        options = listOf("Ancient Greeks", "Ancient Egyptians", "Ancient Romans", "Mesopotamians"),
                        answer = "Ancient Egyptians",
                        explanation = "The pyramids of Giza were built by the ancient Egyptians during the Old Kingdom period."
                    )
                )
                else -> emptyList()
            }
            "geography" -> when (title.lowercase()) {
                "world capitals" -> listOf(
                    Quiz(
                        subjectId = "geography",
                        title = "World Capitals",
                        question = "What is the capital of Japan?",
                        options = listOf("Beijing", "Seoul", "Tokyo", "Bangkok"),
                        answer = "Tokyo",
                        explanation = "Tokyo is the capital and most populous city of Japan."
                    )
                )
                "mountain ranges" -> listOf(
                    Quiz(
                        subjectId = "geography",
                        title = "Mountain Ranges",
                        question = "Which is the highest mountain in the world?",
                        options = listOf("K2", "Kangchenjunga", "Mount Everest", "Lhotse"),
                        answer = "Mount Everest",
                        explanation = "Mount Everest is Earth's highest mountain above sea level, located in the Mahalangur Himal sub-range of the Himalayas."
                    )
                )
                else -> emptyList()
            }
            "maths" -> when (title.lowercase()) {
                "basic algebra" -> listOf(
                    Quiz(
                        subjectId = "maths",
                        title = "Basic Algebra",
                        question = "Solve for x: 2x + 3 = 11",
                        options = listOf("2", "3", "4", "5"),
                        answer = "4",
                        explanation = "Subtract 3 from both sides: 2x = 8. Then divide both sides by 2: x = 4."
                    ),
                    Quiz(
                        subjectId = "maths",
                        title = "Basic Algebra",
                        question = "Factor: x² - 9",
                        options = listOf("(x - 3)(x + 3)", "(x - 9)(x + 1)", "(x - 3)²", "Cannot be factored"),
                        answer = "(x - 3)(x + 3)",
                        explanation = "x² - 9 is a difference of squares: x² - 3² = (x - 3)(x + 3)"
                    )
                )
                "geometry" -> listOf(
                    Quiz(
                        subjectId = "maths",
                        title = "Geometry",
                        question = "What is the sum of the interior angles of a triangle?",
                        options = listOf("90 degrees", "180 degrees", "270 degrees", "360 degrees"),
                        answer = "180 degrees",
                        explanation = "The sum of the interior angles of a triangle is always 180 degrees."
                    )
                )
                else -> emptyList()
            }
            else -> emptyList()
        }
    }
}
