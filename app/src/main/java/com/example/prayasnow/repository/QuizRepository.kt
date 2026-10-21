package com.example.prayasnow.repository

import androidx.room.withTransaction
import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.data.CachedQuiz
import com.example.prayasnow.data.CachedSubject
import com.example.prayasnow.data.FirebaseSubject
import com.example.prayasnow.data.Quiz
import com.example.prayasnow.data.QuizListing
import com.google.firebase.firestore.DocumentSnapshot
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
        val dao = database.quizDao()
        val cached = dao.getQuestionsForQuiz(quizId)
        val cacheAge = System.currentTimeMillis() - (cached.maxOfOrNull { it.lastUpdated } ?: 0L)
        if (cached.isNotEmpty() && cacheAge in 0 until CACHE_TTL_MS) {
            return@withContext cached
        }

        val snapshot = try {
            questions
                .whereEqualTo("quizId", quizId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .get()
                .await()
        } catch (e: Exception) {
            // Stale content beats no content when the network is unavailable.
            if (cached.isNotEmpty()) return@withContext cached
            throw e
        }

        // Deactivated questions are filtered here rather than in the query so this
        // still works against older documents that predate the `isActive` field.
        val rows = snapshot.documents
            .mapNotNull { document ->
                document.data?.let { QuestionCodec.decode(document.id, quizId, it) }
            }
            .filter { it.isActive }

        if (rows.isEmpty()) {
            if (cached.isNotEmpty()) dao.deleteQuestionsForQuiz(quizId)
            throw QuizContentException(
                quizId,
                "This quiz has no active questions yet. Add questions to it in the " +
                    "admin panel."
            )
        }

        // Refresh rather than append: `id` is an autoincrement key, so inserting the
        // same questions again would duplicate them in the cache.
        dao.deleteQuestionsForQuiz(quizId)
        dao.insertQuizzes(rows)
        rows
    }

    /** Titles of the published quizzes in a subject — what the browse screen lists. */
    suspend fun getQuizzesForSubject(subjectId: String): List<QuizListing> = withContext(Dispatchers.IO) {
        val rows = runCatching {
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
                    // The parent's questionIds array is maintained by question saves;
                    // totalQuestions is a legacy field that can drift.
                    CachedQuiz(
                        quizId = document.id,
                        subjectId = subjectId,
                        title = title,
                        difficulty = document.getString("difficulty") ?: "MEDIUM",
                        totalQuestions = declaredCount
                            ?: document.getLong("totalQuestions")?.toInt()
                            ?: 0,
                        timeLimitMinutes = document.getLong("timeLimit")?.toInt()
                            ?.coerceAtLeast(0) ?: 0
                    )
                }
        }.getOrNull()

        val dao = database.contentCacheDao()
        if (rows == null) {
            // Offline: the last successful browse of this subject.
            return@withContext dao.quizzesForSubject(subjectId).map { it.toListing() }
        }
        database.withTransaction {
            dao.clearQuizzesForSubject(subjectId)
            if (rows.isNotEmpty()) dao.upsertQuizzes(rows)
        }
        rows.map { it.toListing() }
    }

    /** Active subjects for the home screen, cached so it opens without a network. */
    suspend fun getActiveSubjects(): List<FirebaseSubject> = withContext(Dispatchers.IO) {
        val remote = runCatching {
            subjects
                .whereEqualTo("isActive", true)
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .get()
                .await()
                .documents
                .mapNotNull { it.toSubject() }
        }.getOrNull()

        val dao = database.contentCacheDao()
        if (remote == null) return@withContext dao.subjects().map { it.toModel() }
        database.withTransaction {
            dao.clearSubjects()
            if (remote.isNotEmpty()) dao.upsertSubjects(remote.map { it.toCacheRow() })
        }
        remote
    }

    suspend fun countPublishedQuizzes(): Int = withContext(Dispatchers.IO) {
        runCatching {
            quizzes.whereEqualTo("isActive", true).whereEqualTo("isPublished", true)
                .get().await().count()
        }.getOrNull() ?: database.contentCacheDao().quizCount()
    }

    /**
     * Title, subject and time limit for a quiz. Used for attempt history (questions do
     * not store their quiz title) and for the taking screen's timer. Falls back to the
     * cached listing, and null is still non-fatal for the taking screen.
     */
    suspend fun getQuizMeta(quizId: String): QuizMeta? = withContext(Dispatchers.IO) {
        val document = runCatching { quizzes.document(quizId).get().await() }.getOrNull()
        if (document != null && document.exists()) {
            val meta = QuizMeta(
                quizId = document.id,
                title = document.getString("title") ?: document.id,
                subjectId = document.getString("subjectId").orEmpty(),
                timeLimitMinutes = document.getLong("timeLimit")?.toInt()?.coerceAtLeast(0) ?: 0
            )
            database.contentCacheDao().updateQuizMeta(quizId, meta.title, meta.timeLimitMinutes)
            return@withContext meta
        }
        database.contentCacheDao().quiz(quizId)?.let {
            QuizMeta(
                quizId = it.quizId,
                title = it.title,
                subjectId = it.subjectId,
                timeLimitMinutes = it.timeLimitMinutes
            )
        }
    }

    private fun CachedQuiz.toListing() = QuizListing(
        quizId = quizId,
        title = title,
        difficulty = difficulty,
        totalQuestions = totalQuestions
    )

    private fun CachedSubject.toModel() = FirebaseSubject(
        id = id,
        name = name,
        description = description,
        iconName = iconName,
        color = color,
        sortOrder = sortOrder
    )

    private fun FirebaseSubject.toCacheRow() = CachedSubject(
        id = id,
        name = name,
        description = description,
        iconName = iconName,
        color = color,
        sortOrder = sortOrder
    )

    private fun DocumentSnapshot.toSubject(): FirebaseSubject? {
        val name = getString("name") ?: return null
        return FirebaseSubject(
            id = id,
            name = name,
            description = getString("description").orEmpty(),
            iconName = getString("iconName").orEmpty(),
            color = getString("color") ?: "#4CAF50",
            quizCount = getLong("quizCount")?.toInt() ?: 0,
            isActive = getBoolean("isActive") ?: true,
            sortOrder = getLong("sortOrder")?.toInt() ?: 0
        )
    }

    /** Narrow on purpose: a question with no options cannot be taken, so it is dropped. */
    internal object QuestionCodec {
        fun decode(documentId: String, quizId: String, data: Map<String, Any?>): Quiz? {
            val text = data["question"] as? String ?: return null
            @Suppress("UNCHECKED_CAST")
            val options = (data["options"] as? List<Any?>)?.map { it.toString() }.orEmpty()
            if (options.isEmpty()) return null
            val now = System.currentTimeMillis()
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
                points = (data["points"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
                isActive = data["isActive"] as? Boolean ?: true,
                timestamp = (data["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time
                    ?: now,
                version = (data["version"] as? Number)?.toLong() ?: 1L,
                lastUpdated = now
            )
        }
    }

    private companion object {
        /** Content edits are rare, so a short cache avoids a read on every quiz open. */
        const val CACHE_TTL_MS = 5 * 60 * 1000L
    }
}

/** Raised when a quiz exists but has no takeable content, so the UI can say why. */
class QuizContentException(quizId: String, message: String) :
    Exception("Quiz '$quizId': $message")

/** Quiz-level values that live on the parent document, not on individual questions. */
data class QuizMeta(
    val quizId: String,
    val title: String,
    val subjectId: String,
    val timeLimitMinutes: Int
)
