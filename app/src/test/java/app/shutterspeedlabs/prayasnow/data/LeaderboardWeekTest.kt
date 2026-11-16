package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Test as JUnitTest

/**
 * The weekly board is written by the Cloud Function under a key it computes in JavaScript
 * and read by the app under a key it computes here. If the two ever disagree the app reads
 * a week nobody wrote to and shows an empty board with no error, so the cases below are the
 * same instants the function was run against, including the ISO year-boundary rules that
 * ordinary week counting gets wrong.
 */
class LeaderboardWeekTest {

    private fun utcMillis(year: Int, month: Int, day: Int): Long =
        java.time.LocalDate.of(year, month, day).toEpochDay() * 86_400_000L + 12 * 3_600_000L

    @JUnitTest
    fun `matches the keys the aggregation function writes`() {
        assertEquals("2026-W45", LeaderboardWeek.key(utcMillis(2026, 11, 2)))
        assertEquals("2026-W01", LeaderboardWeek.key(utcMillis(2026, 1, 1)))
        assertEquals("2026-W10", LeaderboardWeek.key(utcMillis(2026, 3, 2)))
        assertEquals("2026-W53", LeaderboardWeek.key(utcMillis(2026, 12, 31)))
    }

    @JUnitTest
    fun `a week that straddles the new year belongs to the iso year it ends in`() {
        // 30 Dec 2024 is a Monday in ISO week 1 of 2025, and 3 Jan 2021 is the last week
        // of 2020. Both are the cases a naive "year of the date" calculation gets wrong.
        assertEquals("2025-W01", LeaderboardWeek.key(utcMillis(2024, 12, 30)))
        assertEquals("2025-W01", LeaderboardWeek.key(utcMillis(2025, 1, 1)))
        assertEquals("2020-W53", LeaderboardWeek.key(utcMillis(2021, 1, 3)))
    }
}
