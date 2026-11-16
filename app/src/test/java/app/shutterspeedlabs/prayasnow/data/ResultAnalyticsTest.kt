package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The result analytics read only a frozen attempt, so every rule here is pure and testable
 * without a device. The cases that matter are the honest ones: an attempt written before
 * time was recorded, and an attempt with no hard questions at all.
 */
class ResultAnalyticsTest {

    private fun attemptQuestion(
        id: String,
        correct: Int,
        difficulty: String,
        points: Int = 1
    ) = AttemptQuestion(
        id = id,
        sectionId = "s1",
        sectionName = "Section",
        text = "Question $id?",
        options = listOf("A", "B", "C", "D"),
        correctIndex = correct,
        explanation = "Because.",
        points = points,
        topic = "Topic",
        difficulty = difficulty
    )

    private fun attempt(
        questions: List<AttemptQuestion>,
        responses: Map<String, QuestionResponse>
    ) = Attempt(
        attemptId = "a1",
        testId = "t1",
        examId = "e1",
        examName = "Exam",
        testTitle = "Test",
        testType = TestType.FULL_MOCK,
        mode = TestMode.EXAM,
        startedAtMs = 0L,
        submittedAtMs = 600_000L,
        timeSpentSeconds = 600,
        totalQuestions = questions.size,
        correctCount = 0,
        incorrectCount = 0,
        unattemptedCount = 0,
        scoreHundredths = 0,
        maxScoreHundredths = 0,
        accuracyPercent = 0,
        responses = responses,
        questions = questions,
        sectionResults = emptyList(),
        topicResults = emptyList()
    )

    // ==================== question timings ====================

    @Test
    fun `timings follow display order and classify each outcome`() {
        val attempt = attempt(
            questions = listOf(
                attemptQuestion("q1", correct = 0, difficulty = "EASY"),
                attemptQuestion("q2", correct = 1, difficulty = "MEDIUM"),
                attemptQuestion("q3", correct = 2, difficulty = "HARD")
            ),
            responses = mapOf(
                "q1" to QuestionResponse("q1", selectedIndex = 0, timeSpentMs = 4_000L),
                "q2" to QuestionResponse("q2", selectedIndex = 3, timeSpentMs = 9_000L),
                "q3" to QuestionResponse("q3", selectedIndex = -1, timeSpentMs = 0L)
            )
        )

        val timings = questionTimings(attempt)

        assertEquals(3, timings.size)
        assertEquals(0, timings[0].index)
        assertEquals(4_000L, timings[0].timeSpentMs)
        assertEquals(AnswerOutcome.CORRECT, timings[0].outcome)
        assertEquals(AnswerOutcome.INCORRECT, timings[1].outcome)
        assertEquals(AnswerOutcome.UNATTEMPTED, timings[2].outcome)
    }

    @Test
    fun `an attempt from before time was recorded reports no timings`() {
        val attempt = attempt(
            questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "EASY")),
            responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0))
        )

        assertFalse("A legacy attempt must not claim to have timing data", hasQuestionTiming(attempt))
        assertEquals(0L, questionTimings(attempt).single().timeSpentMs)
    }

    @Test
    fun `an attempt with recorded time reports it`() {
        val attempt = attempt(
            questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "EASY")),
            responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0, timeSpentMs = 2_500L))
        )

        assertTrue(hasQuestionTiming(attempt))
    }

    // ==================== difficulty ====================

    @Test
    fun `difficulty bands are ordered easy to hard`() {
        val attempt = attempt(
            questions = listOf(
                attemptQuestion("q1", correct = 0, difficulty = "HARD"),
                attemptQuestion("q2", correct = 0, difficulty = "EASY"),
                attemptQuestion("q3", correct = 0, difficulty = "MEDIUM")
            ),
            responses = mapOf(
                "q1" to QuestionResponse("q1", selectedIndex = 0),
                "q2" to QuestionResponse("q2", selectedIndex = 0),
                "q3" to QuestionResponse("q3", selectedIndex = 0)
            )
        )

        assertEquals(
            listOf("EASY", "MEDIUM", "HARD"),
            difficultyBreakdown(attempt).map { it.difficulty }
        )
    }

    @Test
    fun `accuracy ignores unattempted questions`() {
        val attempt = attempt(
            questions = listOf(
                attemptQuestion("q1", correct = 0, difficulty = "EASY"),
                attemptQuestion("q2", correct = 1, difficulty = "EASY"),
                attemptQuestion("q3", correct = 2, difficulty = "EASY")
            ),
            responses = mapOf(
                "q1" to QuestionResponse("q1", selectedIndex = 0),
                "q2" to QuestionResponse("q2", selectedIndex = 3),
                "q3" to QuestionResponse("q3", selectedIndex = -1)
            )
        )

        val easy = difficultyBreakdown(attempt).single()

        assertEquals(1, easy.correct)
        assertEquals(1, easy.incorrect)
        assertEquals(1, easy.unattempted)
        // 1 of 2 attempted, not 1 of 3 served.
        assertEquals(50, easy.accuracyPercent)
    }

    @Test
    fun `a band with nothing attempted reads as zero percent without dividing by zero`() {
        val attempt = attempt(
            questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "HARD")),
            responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = -1))
        )

        val hard = difficultyBreakdown(attempt).single()

        assertEquals(0, hard.accuracyPercent)
        assertEquals(0, hard.attempted)
    }

    @Test
    fun `a band the test does not contain is omitted`() {
        val attempt = attempt(
            questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "EASY")),
            responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0))
        )

        val bands = difficultyBreakdown(attempt).map { it.difficulty }

        // Showing "HARD: 0%" would read as a failure rather than an absence.
        assertEquals(listOf("EASY"), bands)
    }

    @Test
    fun `an unknown difficulty is treated as medium`() {
        val attempt = attempt(
            questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "")),
            responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0))
        )

        assertEquals("MEDIUM", difficultyBreakdown(attempt).single().difficulty)
    }

    @Test
    fun `difficulty scoring honours the question's points`() {
        val attempt = attempt(
            questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "HARD", points = 3)),
            responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0))
        )

        val hard = difficultyBreakdown(attempt).single()

        assertEquals(300, hard.scoreHundredths)
        assertEquals(300, hard.maxScoreHundredths)
    }

    // ==================== comparison ====================

    @Test
    fun `percent delta compares the two scores`() {
        fun attemptWith(percent: Int): Attempt {
            val base = attempt(
                questions = listOf(attemptQuestion("q1", correct = 0, difficulty = "EASY")),
                responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0))
            )
            // percent is derived, so the delta is exercised through the clamped helper.
            return base.copy(
                scoreHundredths = percent * 100,
                maxScoreHundredths = 10_000
            )
        }

        assertEquals(20, percentDelta(attemptWith(70), attemptWith(50)))
        assertEquals(-15, percentDelta(attemptWith(35), attemptWith(50)))
    }
}