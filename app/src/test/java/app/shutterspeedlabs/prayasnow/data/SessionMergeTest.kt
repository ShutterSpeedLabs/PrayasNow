package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Test as JUnitTest

class SessionMergeTest {

    private fun session(
        updatedAtMs: Long,
        vararg responses: QuestionResponse
    ) = TestSession(
        testId = "t1",
        examId = "e1",
        mode = TestMode.EXAM,
        responses = responses.associateBy { it.questionId },
        startedAtMs = 0L,
        updatedAtMs = updatedAtMs
    )

    private fun response(questionId: String, selected: Int, stamp: Long) = QuestionResponse(
        questionId = questionId,
        selectedIndex = selected,
        updatedAtMs = stamp
    )

    @JUnitTest
    fun `the later edit of a shared question wins`() {
        val a = session(100, response("q1", 1, 100))
        val b = session(200, response("q1", 3, 200))
        assertEquals(3, mergeSessions(a, b).responses["q1"]?.selectedIndex)
    }

    @JUnitTest
    fun `answers to different questions union`() {
        val a = session(100, response("q1", 1, 100))
        val b = session(200, response("q2", 2, 200))
        val merged = mergeSessions(a, b)
        assertEquals(1, merged.responses["q1"]?.selectedIndex)
        assertEquals(2, merged.responses["q2"]?.selectedIndex)
    }

    @JUnitTest
    fun `merging is commutative on responses`() {
        val a = session(100, response("q1", 1, 100), response("q3", 0, 90))
        val b = session(200, response("q1", 2, 150), response("q2", 3, 200))
        assertEquals(
            mergeSessions(a, b).responses,
            mergeSessions(b, a).responses
        )
    }

    @JUnitTest
    fun `merging with the same snapshot again changes nothing`() {
        val a = session(100, response("q1", 1, 100))
        val b = session(200, response("q1", 2, 200))
        val once = mergeSessions(a, b)
        val twice = mergeSessions(once, b)
        assertEquals(once, twice)
    }

    @JUnitTest
    fun `a submission from either side ends the run`() {
        val a = session(100, response("q1", 1, 100))
        val submitted = session(200, response("q1", 2, 200))
            .copy(state = SessionState.SUBMITTED)
        assertEquals(SessionState.SUBMITTED, mergeSessions(a, submitted).state)
        assertEquals(SessionState.SUBMITTED, mergeSessions(submitted, a).state)
    }
}
