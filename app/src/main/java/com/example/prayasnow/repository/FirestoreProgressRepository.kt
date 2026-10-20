package com.example.prayasnow.repository

import com.example.prayasnow.data.QuizProgress
import com.example.prayasnow.data.QuestionAnswer
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreProgressRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) : ProgressRepository {
    
    override suspend fun saveQuizProgress(userId: String, quizId: String, progress: QuizProgress) {
        try {
            val progressRef = firestore
                .collection("users")
                .document(userId)
                .collection("quiz_progress")
                .document(quizId)
                
            val progressData = hashMapOf(
                "quizId" to progress.quizId, // Unique Firebase Quiz ID
                "score" to progress.score,
                "currentQuestionIndex" to progress.currentQuestionIndex,
                "userAnswers" to progress.userAnswers, // Legacy tracking
                "questionAnswers" to progress.questionAnswers.mapValues { (_, answer) ->
                    hashMapOf(
                        "questionId" to answer.questionId,
                        "selectedAnswer" to answer.selectedAnswer,
                        "isCorrect" to answer.isCorrect,
                        "timeSpent" to answer.timeSpent,
                        "answeredAt" to com.google.firebase.Timestamp(answer.answeredAt)
                    )
                }, // Enhanced tracking with unique question IDs
                "lastUpdated" to progress.lastUpdated,
                "completed" to progress.completed,
                "attemptedAt" to com.google.firebase.Timestamp.now()
            )
            
            // Use set with merge to preserve other fields if they exist
            progressRef.set(progressData, com.google.firebase.firestore.SetOptions.merge()).await()
            
            println("✅ Firebase: Successfully saved progress for quiz $quizId (completed: ${progress.completed}, score: ${progress.score})")
        } catch (e: Exception) {
            println("❌ Firebase: Error saving progress for quiz $quizId: ${e.message}")
            throw e
        }
    }
    
    override suspend fun getQuizProgress(userId: String, quizId: String): QuizProgress? {
        return try {
            val document = firestore
                .collection("users")
                .document(userId)
                .collection("quiz_progress")
                .document(quizId)
                .get()
                .await()
                
            if (document.exists()) {
                val data = document.data
                if (data != null) {
                    // Parse questionAnswers manually to handle Firebase Timestamp conversion
                    val questionAnswersData = data["questionAnswers"] as? Map<String, Map<String, Any>> ?: emptyMap()
                    val questionAnswers = questionAnswersData.mapValues { (_, answerData) ->
                        QuestionAnswer(
                            questionId = answerData["questionId"] as? String ?: "",
                            selectedAnswer = answerData["selectedAnswer"] as? String ?: "",
                            isCorrect = answerData["isCorrect"] as? Boolean ?: false,
                            timeSpent = (answerData["timeSpent"] as? Number)?.toLong() ?: 0L,
                            answeredAt = (answerData["answeredAt"] as? com.google.firebase.Timestamp)?.toDate() ?: java.util.Date()
                        )
                    }
                    
                    QuizProgress(
                        quizId = data["quizId"] as? String ?: quizId,
                        score = (data["score"] as? Number)?.toInt() ?: 0,
                        currentQuestionIndex = (data["currentQuestionIndex"] as? Number)?.toInt() ?: 0,
                        userAnswers = data["userAnswers"] as? Map<String, String> ?: emptyMap(),
                        questionAnswers = questionAnswers,
                        lastUpdated = (data["lastUpdated"] as? com.google.firebase.Timestamp)?.toDate() ?: java.util.Date(),
                        completed = data["completed"] as? Boolean ?: false
                    )
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            println("❌ Firebase: Error loading progress for quiz $quizId: ${e.message}")
            null
        }
    }
    
    override suspend fun loadProgressLocally(userId: String, quizId: String): QuizProgress? {
        return getQuizProgress(userId, quizId)
    }
    
    override suspend fun canReattempt(userId: String, quizId: String): Boolean {
        val progress = getQuizProgress(userId, quizId)
        return progress?.completed == true
    }
    
    override suspend fun getBestScore(userId: String, quizId: String): Int {
        val progress = getQuizProgress(userId, quizId)
        return progress?.score ?: 0
    }
    
    override suspend fun getAllProgressForUser(userId: String): List<QuizProgress> {
        return try {
            val documents = firestore
                .collection("users")
                .document(userId)
                .collection("quiz_progress")
                .get()
                .await()
                
            documents.mapNotNull { document ->
                document.toObject(QuizProgress::class.java)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
