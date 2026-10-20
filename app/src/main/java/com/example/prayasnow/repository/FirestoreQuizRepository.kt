package com.example.prayasnow.repository

import com.example.prayasnow.data.FirebaseQuiz
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ktx.toObject
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreQuizRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    
    private val quizzesCollection = firestore.collection("quizzes")
    
    suspend fun getQuiz(quizId: String): FirebaseQuiz {
        return quizzesCollection
            .document(quizId)
            .get()
            .await()
            .toObject<FirebaseQuiz>()
            ?.copy(id = quizId)
            ?: throw Exception("Quiz not found")
    }
    
    suspend fun getQuizzesBySubject(subject: String): List<FirebaseQuiz> {
        return quizzesCollection
            .whereEqualTo("subject", subject)
            .get()
            .await()
            .map { document ->
                document.toObject(FirebaseQuiz::class.java)
                    .copy(id = document.id)
            }
    }
}
