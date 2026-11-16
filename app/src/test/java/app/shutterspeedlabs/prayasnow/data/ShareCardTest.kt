package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The share text is the one piece of the app that leaves the device, so its wording and its
 * omissions are pinned here. The card is rendered from the same strings, but this is what
 * ends up in the share intent's text extra.
 */
class ShareCardTest {

    private fun attempt(
        testTitle: String = "Geography Sectional",
        examName: String = "UPSC Civil Services",
        percent: Int = 72,
        scoreHundredths: Int = 7200,
        maxScoreHundredths: Int = 10000,
        correct: Int = 8,
        incorrect: Int = 1,
        unattempted: Int = 1
    ) = Attempt(
        attemptId = "a1",
        testId = "t1",
        examId = "e1",
        examName = examName,
        testTitle = testTitle,
        testType = TestType.SECTIONAL,
        mode = TestMode.EXAM,
        startedAtMs = 0L,
        submittedAtMs = 600_000L,
        timeSpentSeconds = 600,
        totalQuestions = 10,
        correctCount = correct,
        incorrectCount = incorrect,
        unattemptedCount = unattempted,
        scoreHundredths = scoreHundredths,
        maxScoreHundredths = maxScoreHundredths,
        accuracyPercent = 80,
        responses = emptyMap(),
        questions = emptyList(),
        sectionResults = emptyList(),
        topicResults = emptyList()
    )

    private fun score(
        percentile: Double = 88.0,
        entrants: Int = 1200
    ) = TestScore(
        uid = "u1",
        testId = "t1",
        bestPercent = 72.0,
        bestScoreHundredths = 7200,
        bestMaxScoreHundredths = 10000,
        attempts = 1,
        percentile = percentile,
        entrants = entrants,
        updatedAtMs = 1L
    )

    private fun card(
        attempt: Attempt,
        rank: TestScore?
    ) = buildShareCard(
        attempt = attempt,
        rank = rank,
        // 7200 hundredths is "72.00" through this formatter, which is what the real
        // formatMarks produces for a whole number of tenths.
        formatScore = { "%d.%02d".format(it / 100, it % 100) },
        formatStats = { c, i, u -> "$c/$i/$u" },
        appLabel = "PrayasNow"
    )

    @Test
    fun `the card carries the score, percentage and counts`() {
        val content = card(attempt(), rank = null)

        assertEquals("72.00 / 100.00", content.scoreLine)
        assertEquals("72%", content.percentLine)
        assertEquals("8/1/1", content.statsLine)
    }

    @Test
    fun `the card omits rank when the function has not written one`() {
        // A just-submitted attempt has no entry yet; "rank —" would read as a score of zero.
        assertNull(card(attempt(), rank = null).rankLine)
    }

    @Test
    fun `the card includes rank when it exists`() {
        val content = card(attempt(), rank = score())

        assertEquals("All-India rank 144 · 88th percentile of 1200", content.rankLine)
    }

    @Test
    fun `rank is derived from percentile and field size`() {
        // 88% of 1200 is 1056 beaten, so rank is 1200 - 1056 = 144.
        assertEquals(144, score(percentile = 88.0, entrants = 1200).estimatedRank)
    }

    @Test
    fun `the top score is rank one`() {
        assertEquals(1, score(percentile = 100.0, entrants = 500).estimatedRank)
    }

    @Test
    fun `the share text includes title, exam, score and counts`() {
        val text = card(attempt(), rank = score()).toShareText()

        assertTrue(text.contains("Geography Sectional"))
        assertTrue(text.contains("UPSC Civil Services"))
        assertTrue(text.contains("72.00 / 100.00"))
        assertTrue(text.contains("8/1/1"))
    }

    @Test
    fun `the share text omits rank when there is none`() {
        val text = card(attempt(), rank = null).toShareText()

        assertTrue("a share must not claim a rank it does not have", !text.contains("All-India"))
    }

    @Test
    fun `a missing exam name does not leave a dangling separator`() {
        val text = card(attempt(examName = ""), rank = null).toShareText()

        assertTrue(text.startsWith("Geography Sectional\n"))
    }

    @Test
    fun `the footer names the app`() {
        assertEquals("PrayasNow", card(attempt(), rank = null).footer)
    }
}