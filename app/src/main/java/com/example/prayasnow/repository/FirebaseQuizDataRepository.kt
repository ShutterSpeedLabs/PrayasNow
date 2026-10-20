package com.example.prayasnow.repository

import com.example.prayasnow.data.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseQuizDataRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    
    companion object {
        private const val USERS_COLLECTION = "users"
        private const val SUBJECTS_COLLECTION = "subjects"
        private const val QUIZZES_COLLECTION = "quizzes"
        private const val QUESTIONS_COLLECTION = "questions"
        private const val QUIZ_ATTEMPTS_COLLECTION = "quiz_attempts"
    }

    // ==================== SUBJECTS ====================
    
    suspend fun createSubject(subject: FirebaseSubject): String {
        try {
            val docRef = firestore.collection(SUBJECTS_COLLECTION).document(subject.id)
            docRef.set(subject).await()
            println("✅ Firebase: Subject created with ID: ${subject.id}")
            return subject.id
        } catch (e: Exception) {
            println("❌ Firebase: Error creating subject: ${e.message}")
            throw e
        }
    }
    
    suspend fun getSubjects(): List<FirebaseSubject> {
        return try {
            val snapshot = firestore.collection(SUBJECTS_COLLECTION)
                .whereEqualTo("isActive", true)
                .orderBy("sortOrder")
                .get()
                .await()
            
            val subjects = snapshot.toObjects(FirebaseSubject::class.java)
            println("✅ Firebase: Retrieved ${subjects.size} subjects")
            subjects
        } catch (e: Exception) {
            println("❌ Firebase: Error getting subjects: ${e.message}")
            emptyList()
        }
    }
    
    fun getSubjectsFlow(): Flow<List<FirebaseSubject>> = callbackFlow {
        val listener = firestore.collection(SUBJECTS_COLLECTION)
            .whereEqualTo("isActive", true)
            .orderBy("sortOrder")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    println("❌ Firebase: Error in subjects listener: ${error.message}")
                    return@addSnapshotListener
                }
                
                val subjects = snapshot?.toObjects(FirebaseSubject::class.java) ?: emptyList()
                println("🔄 Firebase: Real-time subjects update - ${subjects.size} subjects")
                trySend(subjects)
            }
        
        awaitClose { listener.remove() }
    }

    // ==================== QUIZZES ====================
    
    suspend fun createQuiz(quiz: FirebaseQuiz): String {
        try {
            val docRef = firestore.collection(QUIZZES_COLLECTION).document(quiz.id)
            docRef.set(quiz).await()
            println("✅ Firebase: Quiz created with ID: ${quiz.id}")
            return quiz.id
        } catch (e: Exception) {
            println("❌ Firebase: Error creating quiz: ${e.message}")
            throw e
        }
    }
    
    suspend fun getQuizzesBySubject(subjectId: String): List<FirebaseQuiz> {
        return try {
            val snapshot = firestore.collection(QUIZZES_COLLECTION)
                .whereEqualTo("subjectId", subjectId)
                .whereEqualTo("isActive", true)
                .whereEqualTo("isPublished", true)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .await()
            
            val quizzes = snapshot.toObjects(FirebaseQuiz::class.java)
            println("✅ Firebase: Retrieved ${quizzes.size} quizzes for subject: $subjectId")
            quizzes
        } catch (e: Exception) {
            println("❌ Firebase: Error getting quizzes for subject $subjectId: ${e.message}")
            emptyList()
        }
    }
    
    suspend fun getQuiz(quizId: String): FirebaseQuiz? {
        return try {
            val snapshot = firestore.collection(QUIZZES_COLLECTION)
                .document(quizId)
                .get()
                .await()
            
            val quiz = snapshot.toObject(FirebaseQuiz::class.java)
            println("✅ Firebase: Retrieved quiz: $quizId")
            quiz
        } catch (e: Exception) {
            println("❌ Firebase: Error getting quiz $quizId: ${e.message}")
            null
        }
    }
    
    fun getQuizzesFlow(subjectId: String): Flow<List<FirebaseQuiz>> = callbackFlow {
        val listener = firestore.collection(QUIZZES_COLLECTION)
            .whereEqualTo("subjectId", subjectId)
            .whereEqualTo("isActive", true)
            .whereEqualTo("isPublished", true)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    println("❌ Firebase: Error in quizzes listener: ${error.message}")
                    return@addSnapshotListener
                }
                
                val quizzes = snapshot?.toObjects(FirebaseQuiz::class.java) ?: emptyList()
                println("🔄 Firebase: Real-time quizzes update for $subjectId - ${quizzes.size} quizzes")
                trySend(quizzes)
            }
        
        awaitClose { listener.remove() }
    }

    // ==================== QUESTIONS ====================
    
    suspend fun createQuestion(question: FirebaseQuestion): String {
        try {
            val docRef = firestore.collection(QUESTIONS_COLLECTION).document(question.id)
            docRef.set(question).await()
            println("✅ Firebase: Question created with ID: ${question.id}")
            return question.id
        } catch (e: Exception) {
            println("❌ Firebase: Error creating question: ${e.message}")
            throw e
        }
    }
    
    suspend fun getQuestions(questionIds: List<String>): List<FirebaseQuestion> {
        if (questionIds.isEmpty()) return emptyList()
        
        return try {
            // Firebase 'in' queries are limited to 10 items, so we need to batch
            val questions = mutableListOf<FirebaseQuestion>()
            
            questionIds.chunked(10).forEach { batch ->
                val snapshot = firestore.collection(QUESTIONS_COLLECTION)
                    .whereIn("id", batch)
                    .whereEqualTo("isActive", true)
                    .get()
                    .await()
                
                questions.addAll(snapshot.toObjects(FirebaseQuestion::class.java))
            }
            
            // Sort questions to match the order in questionIds
            val questionMap = questions.associateBy { it.id }
            val sortedQuestions = questionIds.mapNotNull { questionMap[it] }
            
            println("✅ Firebase: Retrieved ${sortedQuestions.size}/${questionIds.size} questions")
            sortedQuestions
        } catch (e: Exception) {
            println("❌ Firebase: Error getting questions: ${e.message}")
            emptyList()
        }
    }
    
    suspend fun getQuestion(questionId: String): FirebaseQuestion? {
        return try {
            val snapshot = firestore.collection(QUESTIONS_COLLECTION)
                .document(questionId)
                .get()
                .await()
            
            val question = snapshot.toObject(FirebaseQuestion::class.java)
            println("✅ Firebase: Retrieved question: $questionId")
            question
        } catch (e: Exception) {
            println("❌ Firebase: Error getting question $questionId: ${e.message}")
            null
        }
    }
    
    fun getQuestionsFlow(questionIds: List<String>): Flow<List<FirebaseQuestion>> = callbackFlow {
        if (questionIds.isEmpty()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        
        val listeners = mutableListOf<ListenerRegistration>()
        val questionsMap = mutableMapOf<String, FirebaseQuestion>()
        
        // Create listeners for each batch of question IDs
        questionIds.chunked(10).forEach { batch ->
            val listener = firestore.collection(QUESTIONS_COLLECTION)
                .whereIn("id", batch)
                .whereEqualTo("isActive", true)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        println("❌ Firebase: Error in questions listener: ${error.message}")
                        return@addSnapshotListener
                    }
                    
                    // Update the questions map with new data
                    snapshot?.toObjects(FirebaseQuestion::class.java)?.forEach { question ->
                        questionsMap[question.id] = question
                    }
                    
                    // Sort questions to match the order in questionIds and send update
                    val sortedQuestions = questionIds.mapNotNull { questionsMap[it] }
                    println("🔄 Firebase: Real-time questions update - ${sortedQuestions.size} questions")
                    trySend(sortedQuestions)
                }
            
            listeners.add(listener)
        }
        
        awaitClose { 
            listeners.forEach { it.remove() }
        }
    }

    // ==================== QUIZ ATTEMPTS ====================
    
    suspend fun createQuizAttempt(attempt: FirebaseQuizAttempt): String {
        try {
            val docRef = firestore.collection(QUIZ_ATTEMPTS_COLLECTION).document(attempt.id)
            docRef.set(attempt).await()
            println("✅ Firebase: Quiz attempt created with ID: ${attempt.id}")
            return attempt.id
        } catch (e: Exception) {
            println("❌ Firebase: Error creating quiz attempt: ${e.message}")
            throw e
        }
    }
    
    suspend fun updateQuizAttempt(attempt: FirebaseQuizAttempt) {
        try {
            val docRef = firestore.collection(QUIZ_ATTEMPTS_COLLECTION).document(attempt.id)
            docRef.set(attempt).await()
            println("✅ Firebase: Quiz attempt updated: ${attempt.id}")
        } catch (e: Exception) {
            println("❌ Firebase: Error updating quiz attempt: ${e.message}")
            throw e
        }
    }
    
    suspend fun getUserQuizAttempts(userId: String): List<FirebaseQuizAttempt> {
        return try {
            val snapshot = firestore.collection(QUIZ_ATTEMPTS_COLLECTION)
                .whereEqualTo("userId", userId)
                .orderBy("startedAt", Query.Direction.DESCENDING)
                .get()
                .await()
            
            val attempts = snapshot.toObjects(FirebaseQuizAttempt::class.java)
            println("✅ Firebase: Retrieved ${attempts.size} quiz attempts for user: $userId")
            attempts
        } catch (e: Exception) {
            println("❌ Firebase: Error getting quiz attempts for user $userId: ${e.message}")
            emptyList()
        }
    }

    // ==================== UTILITY METHODS ====================
    
    suspend fun updateQuiz(quiz: FirebaseQuiz) {
        try {
            val docRef = firestore.collection(QUIZZES_COLLECTION).document(quiz.id)
            docRef.set(quiz.copy(updatedAt = com.google.firebase.Timestamp.now())).await()
            println("✅ Firebase: Quiz updated: ${quiz.id}")
        } catch (e: Exception) {
            println("❌ Firebase: Error updating quiz: ${e.message}")
            throw e
        }
    }
    
    suspend fun updateQuestion(question: FirebaseQuestion) {
        try {
            val docRef = firestore.collection(QUESTIONS_COLLECTION).document(question.id)
            docRef.set(question.copy(updatedAt = com.google.firebase.Timestamp.now())).await()
            println("✅ Firebase: Question updated: ${question.id}")
        } catch (e: Exception) {
            println("❌ Firebase: Error updating question: ${e.message}")
            throw e
        }
    }
    
    suspend fun deleteQuiz(quizId: String) {
        try {
            val docRef = firestore.collection(QUIZZES_COLLECTION).document(quizId)
            docRef.update("isActive", false).await()
            println("✅ Firebase: Quiz deactivated: $quizId")
        } catch (e: Exception) {
            println("❌ Firebase: Error deactivating quiz: ${e.message}")
            throw e
        }
    }
    
    suspend fun updateSubject(subject: FirebaseSubject) {
        try {
            val docRef = firestore.collection(SUBJECTS_COLLECTION).document(subject.id)
            docRef.set(subject.copy(updatedAt = com.google.firebase.Timestamp.now())).await()
            println("✅ Firebase: Subject updated: ${subject.id}")
        } catch (e: Exception) {
            println("❌ Firebase: Error updating subject: ${e.message}")
            throw e
        }
    }
    
    suspend fun deleteSubject(subjectId: String) {
        try {
            val docRef = firestore.collection(SUBJECTS_COLLECTION).document(subjectId)
            docRef.update("isActive", false).await()
            println("✅ Firebase: Subject deactivated: $subjectId")
        } catch (e: Exception) {
            println("❌ Firebase: Error deactivating subject: ${e.message}")
            throw e
        }
    }
    
    fun getAllQuestionsFlow(): Flow<List<FirebaseQuestion>> = callbackFlow {
        var listenerRegistration: ListenerRegistration? = null
        
        try {
            listenerRegistration = firestore.collection(QUESTIONS_COLLECTION)
                .whereEqualTo("isActive", true)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        println("❌ Firebase: Error in questions flow: ${error.message}")
                        close(error)
                        return@addSnapshotListener
                    }
                    
                    if (snapshot != null) {
                        val questions = snapshot.toObjects(FirebaseQuestion::class.java)
                        println("🔄 Firebase: Questions flow updated: ${questions.size} questions")
                        trySend(questions)
                    }
                }
        } catch (e: Exception) {
            println("❌ Firebase: Error setting up questions flow: ${e.message}")
            close(e)
        }
        
        awaitClose {
            listenerRegistration?.remove()
            println("🔄 Firebase: Questions flow listener removed")
        }
    }

    suspend fun deleteQuestion(questionId: String) {
        try {
            val docRef = firestore.collection(QUESTIONS_COLLECTION).document(questionId)
            docRef.update("isActive", false).await()
            println("✅ Firebase: Question deactivated: $questionId")
        } catch (e: Exception) {
            println("❌ Firebase: Error deactivating question: ${e.message}")
            throw e
        }
    }

    suspend fun getDashboardStats(userId: String): DashboardStats {
        return try {
            val attemptsSnapshot = firestore.collection(USERS_COLLECTION)
                .document(userId)
                .collection(QUIZ_ATTEMPTS_COLLECTION)
                .get()
                .await()

            val completedQuizzes = attemptsSnapshot.count { it.getBoolean("isCompleted") == true }
            val totalScore = attemptsSnapshot.sumOf { it.getLong("score")?.toInt() ?: 0 }

            // You might need a way to get the total number of quizzes available.
            // For now, let's assume a fixed number or another query.
            val totalQuizzes = 40 // Placeholder

            DashboardStats(
                totalQuizzes = totalQuizzes,
                completedQuizzes = completedQuizzes,
                totalScore = totalScore,
                currentStreak = 5 // Placeholder for streak
            )
        } catch (e: Exception) {
            println("❌ Firebase: Error getting dashboard stats: ${e.message}")
            DashboardStats() // Return default stats on error
        }
    }
}
