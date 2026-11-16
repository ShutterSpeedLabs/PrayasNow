package app.shutterspeedlabs.prayasnow.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.ReviewGrade
import app.shutterspeedlabs.prayasnow.data.ReviewItem
import app.shutterspeedlabs.prayasnow.data.scheduleNext

/**
 * The spaced-repetition queue.
 *
 * Local-only by design: the schedule is a study aid, not an assessment record, so it lives in
 * the Room mirror and never reaches Firestore. That keeps the sync layer and the security
 * rules untouched, and means the queue works with no connection at all.
 *
 * A review item references a question by id; the question text comes from the attempt and
 * question caches, so an edited question is always shown as it currently reads.
 */
@Singleton
class ReviewRepository @Inject constructor(
    private val database: AppDatabase
) {
    private val dao get() = database.reviewDao()

    fun items(uid: String): Flow<List<ReviewItem>> = dao.itemsFlow(uid)

    fun dueCount(uid: String, nowMs: Long): Flow<Int> = dao.dueCountFlow(uid, nowMs)

    suspend fun due(uid: String, nowMs: Long): List<ReviewItem> = dao.due(uid, nowMs)

    suspend fun item(uid: String, questionId: String): ReviewItem? = dao.item(uid, questionId)

    /** Adds an item to the queue, or resets it to due now if it is already there. */
    suspend fun enqueue(uid: String, testId: String, questionId: String, nowMs: Long) {
        val existing = dao.item(uid, questionId)
        val item = existing?.copy(dueAtMs = nowMs) ?: ReviewItem(
            uid = uid,
            questionId = questionId,
            testId = testId,
            dueAtMs = nowMs
        )
        dao.upsert(item)
    }

    /** Applies a grade and returns the item's next due time, so the UI can advance. */
    suspend fun review(uid: String, questionId: String, grade: ReviewGrade, nowMs: Long): ReviewItem? {
        val existing = dao.item(uid, questionId) ?: return null
        val next = scheduleNext(existing, grade, nowMs)
        dao.upsert(next)
        return next
    }

    suspend fun remove(uid: String, questionId: String) = dao.delete(uid, questionId)

    suspend fun clear(uid: String) = dao.clear(uid)

    /** Items the student has saved but not yet scheduled, newest first. */
    fun queuedQuestionIds(uid: String): Flow<List<String>> =
        dao.itemsFlow(uid).map { rows -> rows.map { it.questionId } }
}