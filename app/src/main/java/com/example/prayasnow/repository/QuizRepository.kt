package com.example.prayasnow.repository

import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.data.Quiz
import com.example.prayasnow.data.QuizListing
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Reads quiz content and mirrors it into Room for offline use.
 *
 * Content lives in three top-level collections written by the admin panel:
 * `subjects/{id}`, `quizzes/{id}` and `questions/{id}` (each question carries a
 * `quizId` back-reference). The previous version read `quizzes/{id}/questions`,
 * a subcollection nothing ever wrote, so every lookup missed and the code returned
 * hardcoded "2 + 2" sample questions instead of reporting the miss.
 */
@Singleton
class QuizRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val database: AppDatabase
) {
    private val questions get() = firestore.collection("questions")
    private val quizzes get() = firestore.collection("quizzes")
    private val subjects get() = firestore.collection("subjects")

    /** Question rows for one quiz, in the order the quiz declares them. */
    suspend fun getQuizQuestions(quizId: String): List<Quiz> = withContext(Dispatchers.IO) {
        val cached = database.quizDao().getQuestionsForQuiz(quizId)
        if (cached.isNotEmpty()) return@withContext cached

        val snapshot = questions
            .whereEqualTo("quizId", quizId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .get()
            .await()

        if (snapshot.isEmpty) {
            throw QuizContentException(
                quizId,
                "This quiz has no questions yet. It may still be a draft, or its " +
                    "questions were written under a different quiz id."
            )
        }

        val rows = snapshot.documents.mapNotNull { document ->
            document.data?.let { QuestionCodec.decode(document.id, quizId, it) }
        }
        if (rows.isEmpty()) throw QuizContentException(quizId, "No readable questions for this quiz.")

        // Refresh rather than append: `id` is an autoincrement key, so inserting the same
        // questions again would duplicate them in the cache.
        database.quizDao().deleteQuestionsForQuiz(quizId)
        database.quizDao().insertQuizzes(rows)
        rows
    }

    /** Titles of the published quizzes in a subject — what the browse screen lists. */
    suspend fun getQuizzesForSubject(subjectId: String): List<QuizListing> = withContext(Dispatchers.IO) {
        quizzes
            .whereEqualTo("subjectId", subjectId)
            .whereEqualTo("isActive", true)
            .whereEqualTo("isPublished", true)
            .get()
            .await()
            .documents
            .mapNotNull { document ->
                val title = document.getString("title") ?: return@mapNotNull null
                @Suppress("UNCHECKED_CAST")
                val declaredCount = (document.data?.get("questionIds") as? List<*>)?.size
                QuizListing(
                    quizId = document.id,
                    title = title,
                    difficulty = document.getString("difficulty") ?: "MEDIUM",
                    totalQuestions = document.getLong("totalQuestions")?.toInt() ?: declaredCount ?: 0
                )
            }
    }

    suspend fun getAvailableSubjects(): List<String> = withContext(Dispatchers.IO) {
        subjects
            .whereEqualTo("isActive", true)
            .orderBy("sortOrder", Query.Direction.ASCENDING)
            .get()
            .await()
            .documents
            .mapNotNull { it.id }
    }

    suspend fun getQuizTitle(quizId: String): String? = withContext(Dispatchers.IO) {
        quizzes.document(quizId).get().await().getString("title")
    }

    suspend fun countPublishedQuizzes(): Int = withContext(Dispatchers.IO) {
        quizzes.whereEqualTo("isActive", true).whereEqualTo("isPublished", true).get().await().count()
    }

    /** Narrow on purpose: a question with no options cannot be taken, so it is dropped. */
    internal object QuestionCodec {
        fun decode(documentId: String, quizId: String, data: Map<String, Any?>): Quiz? {
            val text = data["question"] as? String ?: return null
            @Suppress("UNCHECKED_CAST")
            val options = (data["options"] as? List<Any?>)?.map { it.toString() }.orEmpty()
            if (options.isEmpty()) return null
            return Quiz(
                firebaseId = documentId,
                quizId = quizId,
                subjectId = data["subjectId"] as? String ?: quizId,
                title = data["quizTitle"] as? String ?: quizId,
                question = text,
                options = options,
                answer = data["correctAnswer"] as? String ?: data["answer"] as? String ?: "",
                explanation = data["explanation"] as? String ?: "",
                difficulty = data["difficulty"] as? String ?: "MEDIUM",
                isActive = data["isActive"] as? Boolean ?: true,
                timestamp = (data["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time
                    ?: System.currentTimeMillis(),
                version = (data["version"] as? Number)?.toLong() ?: 1L
            )
        }
    }
}

/** Raised when a quiz exists but has no takeable content, so the UI can say why. */
class QuizContentException(quizId: String, message: String) :
    Exception("Quiz '$quizId': $message")
