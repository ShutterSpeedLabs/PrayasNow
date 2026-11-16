package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Syllabus coverage rules. The tracker's whole value is the untouched-topic list, so that is
 * what these pin: a topic the student never reached must not be reported as "covered".
 */
class SyllabusCoverageTest {

    private fun q(id: String, topic: String, section: String = "Physics", examId: String = "e1") =
        Question(
            id = id,
            testId = "t1",
            examId = examId,
            sectionId = "s1",
            sectionName = section,
            text = "Q$id?",
            options = listOf("A", "B"),
            correctIndex = 0,
            explanation = "",
            points = 1,
            topic = topic
        )

    private fun attempt(questions: List<Question>, answers: Map<String, Int>) = Attempt(
        attemptId = "a1",
        testId = "t1",
        examId = "e1",
        examName = "Exam",
        testTitle = "Test",
        testType = TestType.PRACTICE,
        mode = TestMode.PRACTICE,
        startedAtMs = 0L,
        submittedAtMs = 60_000L,
        timeSpentSeconds = 60,
        totalQuestions = questions.size,
        correctCount = 0,
        incorrectCount = 0,
        unattemptedCount = 0,
        scoreHundredths = 0,
        maxScoreHundredths = 0,
        accuracyPercent = 0,
        responses = answers.mapValues { (id, sel) ->
            QuestionResponse(questionId = id, selectedIndex = sel)
        },
        questions = questions.map { it.toAttemptQuestion() },
        sectionResults = emptyList(),
        topicResults = emptyList()
    )

    @Test
    fun `a topic never answered is reported untouched`() {
        val bank = listOf(
            q("q1", "Light"),
            q("q2", "Heat")
        )

        val rows = topicCoverage("e1", bank, emptyList())

        val heat = rows.single { it.topic == "Heat" }
        assertEquals(0, heat.attempted)
        assertEquals(0, heat.coveragePercent)
        assertTrue(heat.untouched)
    }

    @Test
    fun `a partially met topic reports its real coverage`() {
        val bank = listOf(q("q1", "Light"), q("q2", "Light"), q("q3", "Light"), q("q4", "Light"))
        val attempts = listOf(attempt(bank, mapOf("q1" to 0, "q2" to 1)))

        val light = topicCoverage("e1", bank, attempts).single()

        assertEquals(4, light.total)
        assertEquals(2, light.attempted)
        assertEquals(50, light.coveragePercent)
        assertEquals(1, light.correct)
        assertEquals(1, light.incorrect)
        assertEquals(50, light.accuracyPercent)
    }

    @Test
    fun `a fully met topic reports full coverage`() {
        val bank = listOf(q("q1", "Light"), q("q2", "Light"))
        val attempts = listOf(attempt(bank, mapOf("q1" to 0, "q2" to 0)))

        val light = topicCoverage("e1", bank, attempts).single()

        assertEquals(100, light.coveragePercent)
        assertEquals(100, light.accuracyPercent)
    }

    @Test
    fun `untouched topics sort above touched ones`() {
        // The point of the tracker: the gap comes first, not the material already practised.
        val bank = listOf(q("q1", "Light"), q("q2", "Heat"))
        val attempts = listOf(attempt(listOf(q("q1", "Light")), mapOf("q1" to 0)))

        val rows = topicCoverage("e1", bank, attempts)

        assertEquals("Heat", rows.first().topic)
    }

    @Test
    fun `exam coverage totals across topics`() {
        val bank = listOf(q("q1", "Light"), q("q2", "Heat"), q("q3", "Heat"))
        val attempts = listOf(attempt(bank, mapOf("q1" to 0)))

        val coverage = examCoverage("e1", bank, attempts)

        assertEquals(3, coverage?.total)
        assertEquals(1, coverage?.attempted)
        assertEquals(33, coverage?.coveragePercent)
    }

    @Test
    fun `an exam with no questions reports nothing rather than an empty card`() {
        assertEquals(null, examCoverage("e1", emptyList(), emptyList()))
    }

    @Test
    fun `a question answered wrong then right counts as met and correct`() {
        // Coverage is "has the student met it"; being right at least once is the credit.
        val bank = listOf(q("q1", "Light"))
        val attempts = listOf(
            attempt(bank, mapOf("q1" to 1)),
            attempt(bank, mapOf("q1" to 0))
        )

        val light = topicCoverage("e1", bank, attempts).single()

        assertEquals(1, light.attempted)
        assertEquals(1, light.correct)
        assertEquals(0, light.incorrect)
        assertEquals(100, light.accuracyPercent)
    }

    @Test
    fun `a topic with no name is grouped under General`() {
        val bank = listOf(q("q1", ""))

        assertEquals("General", topicCoverage("e1", bank, emptyList()).single().topic)
    }
}