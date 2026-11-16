package app.shutterspeedlabs.prayasnow.repository

import app.shutterspeedlabs.prayasnow.data.LeaderboardEntry
import app.shutterspeedlabs.prayasnow.data.TestScore
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Reads the leaderboard. There is no write path here on purpose: the entries are computed
 * by the Cloud Function from each user's own attempts, and the rules refuse every client
 * write. A board anyone could post to ranks people by how well they forge a document.
 *
 * Boards are ordered by `bestPercent` rather than raw marks, so a 9/10 and a 27/30 are
 * comparable, and a single-field sort needs no composite index.
 */
@Singleton
class LeaderboardRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    private val allTimeEntries: CollectionReference
        get() = firestore.collection("leaderboard")

    private fun allTime(examId: String) =
        allTimeEntries.document(examId).collection(ENTRIES)

    private fun weekly(weekKey: String, examId: String) =
        firestore.collection("weeklyLeaderboard").document(weekKey)
            .collection("exams").document(examId).collection(ENTRIES)

    suspend fun allTimeBoard(examId: String, limit: Long = PAGE_LIMIT) =
        read(allTime(examId), limit)

    suspend fun weeklyBoard(weekKey: String, examId: String, limit: Long = PAGE_LIMIT) =
        read(weekly(weekKey, examId), limit)

    /**
     * The signed-in user's standing on one test, or null when they have not taken it in a
     * ranked (exam) mode. Returns null rather than an empty entry so the caller can hide the
     * rank chip instead of showing "not ranked" as if it were a score of zero.
     */
    suspend fun myTestScore(testId: String, uid: String): TestScore? =
        withContext(Dispatchers.IO) {
            remoteCall {
                testScores(testId)
                    .document(uid)
                    .get()
                    .await()
                    .takeIf { it.exists() }
                    ?.toTestScoreOrNull()
            }
        }

    private fun testScores(testId: String) =
        firestore.collection("testScores").document(testId).collection("entries")

    private suspend fun read(collection: CollectionReference, limit: Long) =
        withContext(Dispatchers.IO) {
            // remoteCall, not remote: a failed load must surface as an error state, not
            // as an empty board that reads like "nobody has attempted this exam".
            remoteCall {
                collection
                    .orderBy("bestPercent", Query.Direction.DESCENDING)
                    .limit(limit)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toEntryOrNull() }
            }
        }

    private companion object {
        const val PAGE_LIMIT = 50L
        const val ENTRIES = "entries"
    }
}

internal fun DocumentSnapshot.toEntryOrNull(): LeaderboardEntry? {
    val examId = getString("examId") ?: return null
    val uid = getString("uid") ?: id
    return LeaderboardEntry(
        uid = uid,
        alias = getString("alias")?.takeIf { it.isNotBlank() }
            ?: "Prayas-${uid.take(6)}",
        examId = examId,
        bestScoreHundredths = (get("bestScoreHundredths") as? Number)?.toInt() ?: 0,
        maxScoreHundredths = (get("maxScoreHundredths") as? Number)?.toInt() ?: 0,
        bestPercent = (get("bestPercent") as? Number)?.toDouble() ?: 0.0,
        attempts = (get("attempts") as? Number)?.toInt() ?: 0,
        accuracyPercent = (get("accuracyPercent") as? Number)?.toDouble() ?: 0.0,
        updatedAtMs = (get("updatedAtMs") as? Number)?.toLong() ?: 0L
    )
}

internal fun DocumentSnapshot.toTestScoreOrNull(): TestScore? {
    val uid = getString("uid") ?: return null
    return TestScore(
        uid = uid,
        testId = getString("testId") ?: id,
        bestPercent = (get("bestPercent") as? Number)?.toDouble() ?: 0.0,
        bestScoreHundredths = (get("bestScoreHundredths") as? Number)?.toInt() ?: 0,
        bestMaxScoreHundredths = (get("bestMaxScoreHundredths") as? Number)?.toInt() ?: 0,
        attempts = (get("attempts") as? Number)?.toInt() ?: 0,
        percentile = (get("percentile") as? Number)?.toDouble() ?: 0.0,
        entrants = (get("entrants") as? Number)?.toInt() ?: 0,
        updatedAtMs = (get("updatedAtMs") as? Number)?.toLong() ?: 0L
    )
}
