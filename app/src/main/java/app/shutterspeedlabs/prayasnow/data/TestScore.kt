package app.shutterspeedlabs.prayasnow.data

/**
 * One student's standing on a single test.
 *
 * Written only by the Cloud Function from that user's own attempts (`functions/index.js`),
 * never by a client — `firestore.rules` refuses every client write to `testScores`. A board
 * anyone could post to would rank people by how well they forge a document.
 *
 * [percentile] is the share of the field this best score beat, so 100 means top of the
 * field and 0 means bottom. [entrants] is the number of distinct students with an entry,
 * which is what makes the percentile meaningful rather than a bare number.
 */
data class TestScore(
    val uid: String,
    val testId: String,
    val bestPercent: Double,
    val bestScoreHundredths: Int,
    val bestMaxScoreHundredths: Int,
    val attempts: Int,
    val percentile: Double,
    val entrants: Int,
    val updatedAtMs: Long
) {
    /** Whole-number rank, 1-based, derived from the percentile. */
    val estimatedRank: Int
        get() {
            if (entrants <= 0) return 0
            val beaten = (percentile / 100.0 * entrants).toInt().coerceIn(0, entrants)
            return (entrants - beaten).coerceIn(1, entrants)
        }
}