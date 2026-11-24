package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The on-device percentile.
 *
 * This exists because Cloud Functions need the Blaze plan and the project is on Spark, so
 * there is no server to rank students. The rules that matter are the honest ones: a
 * percentile is only shown when there is enough history for it to mean something, and ties
 * never beat each other.
 */
class LocalStandingTest {

    @Test
    fun `percentile is the share strictly below`() {
        // 40 beats 10 and 20 but not 80: 2 of 4, so 50.
        assertEquals(50, percentileWithin(40, listOf(10, 20, 40, 80)))
    }

    @Test
    fun `a top score beats everyone it can`() {
        // 100 is the top of the sample, but it equals one attempt, and ties do not beat each
        // other — so 3 of 4, not 4 of 4.
        assertEquals(75, percentileWithin(100, listOf(50, 60, 70, 100)))
    }

    @Test
    fun `ties do not beat each other`() {
        // Four attempts all at 50: none is below, so the percentile is 0 rather than an
        // arbitrary 75. Repeating a score is not progress.
        assertEquals(0, percentileWithin(50, listOf(50, 50, 50, 50)))
    }

    @Test
    fun `the lowest score beats nothing`() {
        assertEquals(0, percentileWithin(10, listOf(10, 20, 30)))
    }

    @Test
    fun `an empty sample has no percentile rather than a bottom-of-field one`() {
        assertEquals(0, percentileWithin(50, emptyList()))
    }

    @Test
    fun `a single attempt is not a meaningful sample`() {
        val standing = localStanding(listOf(75))
        assertEquals(75, standing.bestPercent)
        assertEquals(0, standing.percentile)
        assertEquals(1, standing.sampleSize)
        assertFalse("one attempt cannot support a percentile", standing.isMeaningful)
    }

    @Test
    fun `four attempts is still below the threshold`() {
        assertFalse(localStanding(listOf(10, 20, 30, 40)).isMeaningful)
    }

    @Test
    fun `five attempts is enough to show a percentile`() {
        val standing = localStanding(listOf(10, 20, 30, 40, 100))
        assertTrue(standing.isMeaningful)
        assertEquals(100, standing.bestPercent)
        assertEquals(80, standing.percentile)
        assertEquals(5, standing.sampleSize)
    }

    @Test
    fun `the best percentage is derived when not supplied`() {
        assertEquals(90, localStanding(listOf(40, 90, 55)).bestPercent)
    }

    @Test
    fun `an explicit best percentage is used even when it is not in the sample`() {
        // A previous best that is no longer in the visible window still defines the standing,
        // and since 95 is above every attempt in the window, it beats all of them.
        val standing = localStanding(listOf(40, 50), bestPercent = 95)
        assertEquals(95, standing.bestPercent)
        assertEquals(100, standing.percentile)
    }

    @Test
    fun `no attempts yields a zero standing, not a crash`() {
        val standing = localStanding(emptyList())
        assertEquals(0, standing.bestPercent)
        assertEquals(0, standing.percentile)
        assertEquals(0, standing.sampleSize)
        assertFalse(standing.isMeaningful)
    }
}