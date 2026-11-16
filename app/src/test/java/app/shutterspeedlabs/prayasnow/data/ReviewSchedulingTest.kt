package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The spaced-repetition rules. These run over weeks in production, so they are pinned here
 * where a mistake is visible in a millisecond instead of after a month of forgotten questions.
 */
class ReviewSchedulingTest {

    private val now = 1_700_000_000_000L

    private fun item(
        ease: Double = ReviewItem.INITIAL_EASE,
        intervalDays: Int = 0,
        lapses: Int = 0
    ) = ReviewItem(
        uid = "u1",
        questionId = "q1",
        testId = "t1",
        ease = ease,
        intervalDays = intervalDays,
        dueAtMs = now,
        lapses = lapses
    )

    @Test
    fun `a new item reviewed good comes back after the first interval times ease`() {
        val next = scheduleNext(item(), ReviewGrade.GOOD, now)

        // 1 day * ease 2.5 = 2 days. The first recall has no interval to multiply, so it
        // uses a fixed base day rather than jumping straight to a month.
        assertEquals(2, next.intervalDays)
        assertEquals(now + 2 * 86_400_000L, next.dueAtMs)
    }

    @Test
    fun `an established interval grows by ease`() {
        val next = scheduleNext(
            item(intervalDays = 10, ease = 2.5),
            ReviewGrade.GOOD,
            now
        )

        // 10 * 2.5 = 25 days.
        assertEquals(25, next.intervalDays)
    }

    @Test
    fun `easy stretches the interval more than good`() {
        val good = scheduleNext(item(intervalDays = 10), ReviewGrade.GOOD, now)
        val easy = scheduleNext(item(intervalDays = 10), ReviewGrade.EASY, now)

        assertTrue("easy must come back later than good", easy.intervalDays > good.intervalDays)
    }

    @Test
    fun `hard shortens the interval`() {
        val next = scheduleNext(item(intervalDays = 10), ReviewGrade.HARD, now)

        // 10 * 2.5 * 0.6, asserted with a tolerance because the factor is a Double.
        assertTrue(
            "expected ~15 days, got ${next.intervalDays}",
            kotlin.math.abs(next.intervalDays - 15) <= 1
        )
    }

    @Test
    fun `hard shortens the interval below good`() {
        val hard = scheduleNext(item(intervalDays = 10), ReviewGrade.HARD, now)
        val good = scheduleNext(item(intervalDays = 10), ReviewGrade.GOOD, now)

        assertTrue("hard must come back sooner than good", hard.intervalDays < good.intervalDays)
    }

    @Test
    fun `again brings the item back in the same sitting`() {
        val next = scheduleNext(item(intervalDays = 30), ReviewGrade.AGAIN, now)

        assertEquals(0, next.intervalDays)
        assertEquals(now + 600_000L, next.dueAtMs)
    }

    @Test
    fun `again counts a lapse`() {
        val next = scheduleNext(item(intervalDays = 30, lapses = 1), ReviewGrade.AGAIN, now)

        assertEquals(2, next.lapses)
    }

    @Test
    fun `again lowers the ease factor`() {
        val next = scheduleNext(item(ease = 2.5), ReviewGrade.AGAIN, now)

        assertEquals(2.3, next.ease, 0.001)
    }

    @Test
    fun `ease never falls below the floor`() {
        // A run of failures must not make the item come back every minute forever.
        val next = scheduleNext(item(ease = 1.3), ReviewGrade.AGAIN, now)

        assertEquals(1.3, next.ease, 0.001)
    }

    @Test
    fun `ease never rises above the ceiling`() {
        val next = scheduleNext(
            item(ease = 2.8, intervalDays = 50),
            ReviewGrade.EASY,
            now
        )

        assertEquals(2.8, next.ease, 0.001)
    }

    @Test
    fun `the interval never drops below one day`() {
        // A very low ease with HARD must not produce a zero-day interval.
        val next = scheduleNext(
            item(ease = 1.3, intervalDays = 1),
            ReviewGrade.HARD,
            now
        )

        assertEquals(1, next.intervalDays)
    }

    @Test
    fun `the interval is capped at a year`() {
        val next = scheduleNext(
            item(ease = 2.8, intervalDays = 300),
            ReviewGrade.EASY,
            now
        )

        assertEquals(365, next.intervalDays)
    }

    @Test
    fun `reviewing records when it happened`() {
        val next = scheduleNext(item(), ReviewGrade.GOOD, now)

        assertEquals(now, next.lastReviewedAtMs)
    }

    @Test
    fun `grade falls back to good when unrecognised`() {
        assertEquals(ReviewGrade.GOOD, ReviewGrade.from(99))
        assertEquals(ReviewGrade.AGAIN, ReviewGrade.from(0))
    }

    @Test
    fun `a good run of reviews pushes the interval out`() {
        // 2 -> 5 -> 12 -> 30 -> 75: the shape of a real spaced-repetition curve, widening
        // by the ease factor each time rather than by a fixed step.
        var current = item()
        val intervals = mutableListOf<Int>()
        repeat(5) {
            current = scheduleNext(current, ReviewGrade.GOOD, now)
            intervals += current.intervalDays
        }

        assertEquals(listOf(2, 5, 12, 30, 75), intervals)
        assertTrue("intervals must widen", intervals.zipWithNext().all { it.second > it.first })
    }
}