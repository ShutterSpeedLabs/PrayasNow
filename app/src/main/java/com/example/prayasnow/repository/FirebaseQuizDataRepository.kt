package com.example.prayasnow.repository

import com.example.prayasnow.data.FirebaseQuestion
import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.data.FirebaseSubject
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Admin-side content writes.
 *
 * A question belongs to exactly one quiz through its `quizId` field, and the quiz
 * mirrors that membership in `questionIds`. Both are written in one batch so the
 * admin list and the student query can never disagree about what a quiz contains.
 * `totalQuestions` is treated as a legacy display field: the array is authoritative.
 */
@Singleton
class FirebaseQuizDataRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {

    private val subjects get() = firestore.collection(SUBJECTS_COLLECTION)
    private val quizzes get() = firestore.collection(QUIZZES_COLLECTION)
    private val questions get() = firestore.collection(QUESTIONS_COLLECTION)

    // ==================== SUBJECTS ====================

    fun getSubjectsFlow(): Flow<List<FirebaseSubject>> = callbackFlow {
        val registration = subjects
            .whereEqualTo("isActive", true)
            .orderBy("sortOrder")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toSubjects().orEmpty())
            }
        awaitClose { registration.remove() }
    }

    suspend fun createSubject(subject: FirebaseSubject) {
        subjects.document(subject.id).set(subject).await()
    }

    /** Merge so editing a subject keeps its createdAt, colour and sort order. */
    suspend fun updateSubject(subject: FirebaseSubject) {
        subjects.document(subject.id).set(
            mapOf(
                "name" to subject.name,
                "description" to subject.description,
                "iconName" to subject.iconName,
                "isActive" to subject.isActive,
                "updatedAt" to Timestamp.now()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteSubject(subjectId: String) {
        subjects.document(subjectId).update(
            mapOf("isActive" to false, "updatedAt" to Timestamp.now())
        ).await()
    }

    // ==================== QUIZZES ====================

    /**
     * Every quiz, including drafts and deactivated ones — this feed is only used by
     * the admin panel. Sorted client-side so documents written from the console
     * without a `createdAt` still show up.
     */
    fun getAllQuizzesFlow(): Flow<List<FirebaseQuiz>> = callbackFlow {
        val registration = quizzes.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.toQuizzes().orEmpty()
                .sortedByDescending { it.createdAt.toDate().time }
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    /** Quizzes for one subject, drafts and deactivated included. */
    fun getQuizzesFlow(subjectId: String): Flow<List<FirebaseQuiz>> = callbackFlow {
        val registration = quizzes
            .whereEqualTo("subjectId", subjectId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.toQuizzes().orEmpty()
                    .sortedByDescending { it.createdAt.toDate().time }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    suspend fun createQuiz(quiz: FirebaseQuiz) {
        quizzes.document(quiz.id).set(
            editableFields(quiz) + mapOf(
                "id" to quiz.id,
                "questionIds" to emptyList<String>(),
                "totalQuestions" to 0,
                "isPublished" to quiz.isPublished,
                "createdAt" to Timestamp.now(),
                "createdBy" to authorUid()
            )
        ).await()
    }

    private fun authorUid(): String = auth.currentUser?.uid ?: "system"

    /*
     * Firestore's POJO mapper does not populate a field from the document id. Older
     * quiz documents have no `id` field at all, so taking it from the snapshot is what
     * lets an edit target the existing document instead of creating a second one.
     */
    private fun QuerySnapshot.toSubjects(): List<FirebaseSubject> =
        documents.mapNotNull { document ->
            document.toObject(FirebaseSubject::class.java)?.copy(id = document.id)
        }

    private fun QuerySnapshot.toQuizzes(): List<FirebaseQuiz> =
        documents.mapNotNull { document ->
            document.toObject(FirebaseQuiz::class.java)?.copy(id = document.id)
        }

    private fun QuerySnapshot.toQuestions(): List<FirebaseQuestion> =
        documents.mapNotNull { document ->
            document.toObject(FirebaseQuestion::class.java)?.copy(id = document.id)
        }

    /**
     * Only the fields the quiz form owns are written. Merging keeps `questionIds`
     * (maintained by question saves) and the original `createdAt` intact, so editing
     * a title cannot detach the quiz's questions or reset its history.
     */
    suspend fun updateQuiz(quiz: FirebaseQuiz) {
        quizzes.document(quiz.id).set(editableFields(quiz), SetOptions.merge()).await()
    }

    private fun editableFields(quiz: FirebaseQuiz): Map<String, Any> = mapOf(
        "title" to quiz.title,
        "description" to quiz.description,
        "subjectId" to quiz.subjectId,
        "difficulty" to quiz.difficulty,
        "timeLimit" to quiz.timeLimit,
        "isActive" to quiz.isActive,
        "updatedAt" to Timestamp.now()
    )

    suspend fun deleteQuiz(quizId: String) {
        quizzes.document(quizId).update(
            mapOf("isActive" to false, "updatedAt" to Timestamp.now())
        ).await()
    }

    // ==================== QUESTIONS ====================

    fun getAllQuestionsFlow(): Flow<List<FirebaseQuestion>> = callbackFlow {
        val registration = questions
            .whereEqualTo("isActive", true)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toQuestions().orEmpty())
            }
        awaitClose { registration.remove() }
    }

    suspend fun createQuestion(question: FirebaseQuestion) {
        require(question.quizId.isNotBlank()) {
            "Choose the quiz this question belongs to."
        }
        val batch = firestore.batch()
        batch.set(
            questions.document(question.id),
            question.copy(createdBy = authorUid())
        )
        batch.update(
            quizzes.document(question.quizId),
            mapOf(
                "questionIds" to FieldValue.arrayUnion(question.id),
                "updatedAt" to Timestamp.now()
            )
        )
        batch.commit().await()
    }

    /**
     * Overwrites the question form's fields, keeps the fields it does not edit, and
     * moves the id between quizzes when the quiz selection changed.
     */
    suspend fun updateQuestion(question: FirebaseQuestion) {
        require(question.quizId.isNotBlank()) {
            "Choose the quiz this question belongs to."
        }
        val document = questions.document(question.id)
        val existing = document.get().await()
        check(existing.exists()) { "This question no longer exists." }

        val previousQuizId = existing.getString("quizId").orEmpty()
        // Points are form-owned; only metadata the form does not expose is preserved.
        val preserved = question.copy(
            createdAt = existing.getTimestamp("createdAt") ?: question.createdAt,
            createdBy = existing.getString("createdBy") ?: question.createdBy,
            imageUrl = existing.getString("imageUrl") ?: question.imageUrl
        )

        val batch = firestore.batch()
        batch.set(document, preserved.copy(updatedAt = Timestamp.now()))
        if (previousQuizId.isNotEmpty() && previousQuizId != preserved.quizId) {
            batch.update(
                quizzes.document(previousQuizId),
                mapOf("questionIds" to FieldValue.arrayRemove(question.id))
            )
            batch.update(
                quizzes.document(preserved.quizId),
                mapOf("questionIds" to FieldValue.arrayUnion(question.id))
            )
        }
        batch.commit().await()
    }

    suspend fun deleteQuestion(question: FirebaseQuestion) {
        val batch = firestore.batch()
        batch.update(
            questions.document(question.id),
            mapOf("isActive" to false, "updatedAt" to Timestamp.now())
        )
        if (question.quizId.isNotEmpty()) {
            batch.update(
                quizzes.document(question.quizId),
                mapOf("questionIds" to FieldValue.arrayRemove(question.id))
            )
        }
        batch.commit().await()
    }

    private companion object {
        const val SUBJECTS_COLLECTION = "subjects"
        const val QUIZZES_COLLECTION = "quizzes"
        const val QUESTIONS_COLLECTION = "questions"
    }
}
