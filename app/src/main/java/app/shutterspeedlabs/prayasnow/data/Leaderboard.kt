package app.shutterspeedlabs.prayasnow.data

/**
 * One row of a leaderboard. Written by the Cloud Function, never by a client, so
 * [alias] is the only identity here by design: no email, no display name, no attempt
 * contents. A board that showed those would be the first place in the app where one
 * user's private profile becomes visible to another.
 */
data class LeaderboardEntry(
    val uid: String,
    val alias: String,
    val examId: String,
    val bestScoreHundredths: Int,
    val maxScoreHundredths: Int,
    val bestPercent: Double,
    val attempts: Int,
    val accuracyPercent: Double,
    val updatedAtMs: Long
)

/** ISO-8601 week key, e.g. `2026-W45`. */
object LeaderboardWeek {
    /**
     * Derived from the UTC calendar day, because the function that writes the weekly
     * entries computes the same key in JavaScript. Using the device's local zone here
     * would make a Sunday-night submission land in a different week on the phone than on
     * the server, and the app would then read a board that has nothing on it.
     */
    fun key(millis: Long): String {
        val date = java.time.LocalDate.ofEpochDay(millis / MILLIS_PER_DAY)
        val week = date.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
        val year = date.get(java.time.temporal.WeekFields.ISO.weekBasedYear())
        return "%04d-W%02d".format(year, week)
    }

    fun currentKey(): String = key(System.currentTimeMillis())

    private const val MILLIS_PER_DAY = 86_400_000L
}
