package app.shutterspeedlabs.prayasnow.repository

import app.shutterspeedlabs.prayasnow.data.LeaderboardEntry
import app.shutterspeedlabs.prayasnow.data.TestScore
import app.shutterspeedlabs.prayasnow.data.fromJsonMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the leaderboard from the website API, computed from each user's own attempts.
 * There is no client write path on purpose: a board anyone could post to ranks people by
 * how well they forge a document. Boards are ordered by `bestPercent`.
 */
@Singleton
class LeaderboardRepository @Inject constructor(
    private val api: ApiService
) {
    suspend fun allTimeBoard(examId: String, limit: Int = 50): List<LeaderboardEntry> =
        withContext(Dispatchers.IO) {
            val json = api.getLeaderboard(examId) ?: return@withContext emptyList()
            val map = fromJsonMap(json) ?: return@withContext emptyList()
            val list = (map["entries"] as? List<*>) ?: return@withContext emptyList()
            list.mapNotNull { (it as? Map<String, *>)?.toEntryOrNull() }.take(limit)
        }

    suspend fun weeklyBoard(examId: String, limit: Int = 50): List<LeaderboardEntry> =
        withContext(Dispatchers.IO) {
            val json = api.getLeaderboardWeekly(examId) ?: return@withContext emptyList()
            val map = fromJsonMap(json) ?: return@withContext emptyList()
            val list = (map["entries"] as? List<*>) ?: return@withContext emptyList()
            list.mapNotNull { (it as? Map<String, *>)?.toEntryOrNull() }.take(limit)
        }

    /**
     * The signed-in user's standing on one test. Not yet wired to a per-test API endpoint;
     * returns null so the caller hides the rank chip rather than showing a fabricated score.
     */
    suspend fun myTestScore(testId: String, uid: String): TestScore? = null
}

internal fun Map<String, *>.toEntryOrNull(): LeaderboardEntry? {
    val alias = (get("alias") as? String)?.takeIf { it.isNotBlank() }
        ?: (get("uid") as? String)?.let { "Prayas-${it.take(6)}" } ?: return null
    return LeaderboardEntry(
        uid = get("uid") as? String ?: "",
        alias = alias,
        examId = (get("examId") as? String).orEmpty(),
        bestScoreHundredths = ((get("bestScoreHundredths") as? Number)?.toInt()) ?: 0,
        maxScoreHundredths = ((get("maxScoreHundredths") as? Number)?.toInt()) ?: 0,
        bestPercent = ((get("bestPercent") as? Number)?.toDouble()) ?: 0.0,
        attempts = ((get("attempts") as? Number)?.toInt()) ?: 0,
        accuracyPercent = ((get("accuracyPercent") as? Number)?.toDouble()) ?: 0.0,
        updatedAtMs = ((get("updatedAt") as? String)?.let { milliseconds(it) }) ?: 0L
    )
}

private fun milliseconds(iso: String): Long {
    return java.time.Instant.parse(iso).toEpochMilli()
}
