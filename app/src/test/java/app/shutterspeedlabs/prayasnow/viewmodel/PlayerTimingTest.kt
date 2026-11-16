package app.shutterspeedlabs.prayasnow.data

import app.shutterspeedlabs.prayasnow.viewmodel.accumulateInto
import app.shutterspeedlabs.prayasnow.viewmodel.elapsedSecondsSince
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The per-question stopwatch and the persisted clock clamp. Both are pure so the rules that
 * matter — no double-banking, no time gained from a clock moving backwards — are checked
 * without a device.
 */
class PlayerTimingTest {

    @Test
    fun `accumulateInto adds elapsed time to an existing response`() {
        val start = mapOf("q1" to QuestionResponse("q1", timeSpentMs = 5_000L))

        val result = accumulateInto(start, "q1", 2_500L)

        assertEquals(7_500L, result.getValue("q1").timeSpentMs)
    }

    @Test
    fun `accumulateInto creates a row for a question that was only visited`() {
        val result = accumulateInto(emptyMap(), "q1", 1_200L)

        val response = result.getValue("q1")
        assertEquals("q1", response.questionId)
        assertEquals(1_200L, response.timeSpentMs)
        // A question with recorded time but no answer is a skip, not an attempt.
        assertEquals(-1, response.selectedIndex)
    }

    @Test
    fun `accumulateInto keeps the answer and review flags`() {
        val start = mapOf(
            "q1" to QuestionResponse(
                questionId = "q1",
                selectedIndex = 2,
                markedForReview = true,
                visited = true,
                timeSpentMs = 1_000L
            )
        )

        val result = accumulateInto(start, "q1", 500L)

        val response = result.getValue("q1")
        assertEquals(2, response.selectedIndex)
        assertTrue(response.markedForReview)
        assertEquals(1_500L, response.timeSpentMs)
    }

    @Test
    fun `accumulateInto never counts backwards`() {
        val start = mapOf("q1" to QuestionResponse("q1", timeSpentMs = 900L))

        val result = accumulateInto(start, "q1", -5_000L)

        assertEquals(900L, result.getValue("q1").timeSpentMs)
    }

    @Test
    fun `accumulateInto returns the same map when there is nothing to add`() {
        val start = mapOf("q1" to QuestionResponse("q1", timeSpentMs = 900L))

        val result = accumulateInto(start, "q1", 0L)

        assertSame(start, result)
    }

    @Test
    fun `elapsedSecondsSince truncates to whole seconds`() {
        assertEquals(90, elapsedSecondsSince(1_000_000L, 1_090_999L))
    }

    @Test
    fun `elapsedSecondsSince is zero without a stored stamp`() {
        assertEquals(0, elapsedSecondsSince(null, 1_090_999L))
    }

    @Test
    fun `elapsedSecondsSince clamps a clock that moved backwards`() {
        // The persisted stamp is wall-clock; an NTP correction can move it backwards.
        // A test whose clock appears to run backwards must not gain time.
        assertEquals(0, elapsedSecondsSince(2_000_000L, 1_000_000L))
    }

    @Test
    fun `elapsedSecondsSince reports a forward clock jump`() {
        // Documented limitation: a wall-clock jump forward is charged to the student,
        // because the alternative is letting a user pause the exam by changing the clock.
        assertEquals(3_600, elapsedSecondsSince(1_000_000L, 4_600_000L))
    }
}