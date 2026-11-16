package app.shutterspeedlabs.prayasnow.data

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test as JUnitTest

class AttemptGradingTest {

    private val test = Test(
        id = "test-1",
        examId = "exam-1",
        title = "Sectional",
        description = "",
        type = TestType.SECTIONAL,
        durationMinutes = 20,
        negativeMarkingPercent = 25,
        sections = listOf(
            TestSection("s1", "Maths"),
            TestSection("s2", "Reasoning")
        ),
        questionCount = 3,
        maxMarks = 5
    )

    @JUnitTest
    fun `negative marking subtracts a quarter of the question points`() {
        val questions = listOf(
            question("q1", "s1", "Maths", correct = 1, points = 2, topic = "Algebra"),
            question("q2", "s1", "Maths", correct = 0, points = 2, topic = "Algebra"),
            question("q3", "s2", "Reasoning", correct = 2, points = 1, topic = "Series")
        )
        val responses = mapOf(
            "q1" to response("q1", 1),
            "q2" to response("q2", 2)
        )

        val graded = gradeAttempt(test, questions, responses, TestMode.EXAM)

        assertEquals(1, graded.correctCount)
        assertEquals(1, graded.incorrectCount)
        assertEquals(1, graded.unattemptedCount)
        assertEquals(150, graded.scoreHundredths)
        assertEquals(500, graded.maxScoreHundredths)
        assertEquals(50, graded.accuracyPercent)
        assertEquals(mapOf("q1" to 1, "q2" to 2), graded.selections)
    }

    @JUnitTest
    fun `a third of a mark is kept to hundredths`() {
        val thirdPenalty = test.copy(negativeMarkingPercent = 33)
        val graded = gradeAttempt(
            thirdPenalty,
            listOf(question("q1", "s1", "Maths", correct = 0)),
            mapOf("q1" to response("q1", 1)),
            TestMode.EXAM
        )

        assertEquals(-33, graded.scoreHundredths)
        assertEquals(100, graded.maxScoreHundredths)
    }

    @JUnitTest
    fun `practice mode never applies negative marking`() {
        val graded = gradeAttempt(
            test,
            listOf(
                question("q1", "s1", "Maths", correct = 0),
                question("q2", "s1", "Maths", correct = 0)
            ),
            mapOf("q1" to response("q1", 1), "q2" to response("q2", 3)),
            TestMode.PRACTICE
        )

        assertEquals(0, graded.scoreHundredths)
        assertEquals(200, graded.maxScoreHundredths)
        assertEquals(0, graded.accuracyPercent)
    }

    @JUnitTest
    fun `an empty run grades to zero without dividing by zero`() {
        val graded = gradeAttempt(test, emptyList(), emptyMap(), TestMode.EXAM)
        assertEquals(0, graded.scoreHundredths)
        assertEquals(0, graded.maxScoreHundredths)

        val attempt = createAttempt(
            test = test,
            examName = "Exam",
            questions = emptyList(),
            responses = emptyMap(),
            mode = TestMode.EXAM,
            startedAtMs = 0L,
            submittedAtMs = 0L
        )
        assertEquals(0, attempt.percent)
    }

    @JUnitTest
    fun `an out of range selection counts as unattempted`() {
        val graded = gradeAttempt(
            test,
            listOf(question("q1", "s1", "Maths", correct = 0)),
            mapOf("q1" to response("q1", 99)),
            TestMode.EXAM
        )

        assertEquals(0, graded.correctCount)
        assertEquals(1, graded.unattemptedCount)
        assertTrue(graded.selections.isEmpty())
    }

    @JUnitTest
    fun `section results follow the declared order and topics keep encounter order`() {
        val questions = listOf(
            question("q1", "s2", "Reasoning", correct = 0, topic = "Series"),
            question("q2", "s1", "Maths", correct = 0, topic = "Algebra"),
            question("q3", "s1", "Maths", correct = 0, topic = "Geometry")
        )
        val graded = gradeAttempt(
            test,
            questions,
            mapOf("q1" to response("q1", 0), "q2" to response("q2", 1)),
            TestMode.EXAM
        )

        assertEquals(listOf("Maths", "Reasoning"), graded.sectionResults.map { it.name })
        assertEquals(listOf("Series", "Algebra", "Geometry"), graded.topicResults.map { it.topic })
        assertEquals(1, graded.sectionResults.first { it.name == "Maths" }.incorrect)
        assertEquals(0, graded.sectionResults.first { it.name == "Maths" }.accuracyPercent)
    }

    @JUnitTest
    fun `penalty is rounded down to whole hundredths`() {
        assertEquals(33, penaltyHundredths(points = 1, percent = 33))
        assertEquals(66, penaltyHundredths(points = 2, percent = 33))
        assertEquals(75, penaltyHundredths(points = 3, percent = 25))
        assertEquals(0, penaltyHundredths(points = 1, percent = 0))
    }

    @JUnitTest
    fun `createAttempt freezes question snapshots and drops untouched responses`() {
        val questions = listOf(
            question("q1", "s1", "Maths", correct = 1, points = 2, topic = "Algebra"),
            question("q2", "s2", "Reasoning", correct = 0, points = 1, topic = "Series")
        )
        val responses = mapOf(
            "q1" to response("q1", 1),
            "q2" to QuestionResponse("q2", selectedIndex = -1, markedForReview = true),
            "q3" to QuestionResponse("q3", selectedIndex = 2, visited = true)
        )

        val attempt = createAttempt(
            test = test,
            examName = "Exam",
            questions = questions,
            responses = responses,
            mode = TestMode.EXAM,
            startedAtMs = 10_000L,
            submittedAtMs = 95_000L,
            attemptId = "attempt-1"
        )

        assertEquals("attempt-1", attempt.attemptId)
        assertEquals(2, attempt.totalQuestions)
        assertEquals(85, attempt.timeSpentSeconds)
        assertEquals(200, attempt.scoreHundredths)
        assertEquals(2, attempt.questions.size)
        assertEquals("q2", attempt.questions[1].id)
        assertEquals(setOf("q1", "q2"), attempt.responses.keys)
        assertFalse(attempt.responses.getValue("q2").answered)
        assertTrue(attempt.responses.getValue("q2").markedForReview)
    }

    @JUnitTest
    fun `percent is clamped when the penalty makes the score negative`() {
        val attempt = attempt(
            testId = "test-1",
            percentQuestions = 1,
            correct = 0,
            incorrect = 1,
            scoreHundredths = -33,
            maxScoreHundredths = 100,
            submittedAtMs = 0L
        )

        assertEquals(0, attempt.percent)
        assertEquals(-0.33, attempt.score, 0.0001)
    }

    @JUnitTest
    fun `stats aggregate distinct tests and whole study minutes`() {
        val first = attempt(
            testId = "a", percentQuestions = 10, correct = 8, incorrect = 2,
            scoreHundredths = 750, maxScoreHundredths = 1000,
            submittedAtMs = 1_000L, timeSpentSeconds = 90
        )
        val second = attempt(
            testId = "a", percentQuestions = 10, correct = 10, incorrect = 0,
            scoreHundredths = 1000, maxScoreHundredths = 1000,
            submittedAtMs = 2_000L, timeSpentSeconds = 60
        )
        val third = attempt(
            testId = "b", percentQuestions = 5, correct = 3, incorrect = 2,
            scoreHundredths = 500, maxScoreHundredths = 1000,
            submittedAtMs = 3_000L, timeSpentSeconds = 30
        )

        val stats = calculateStats(listOf(first, second, third), bookmarkCount = 4, nowMs = 3_000L)

        assertEquals(2, stats.testsAttempted)
        assertEquals(3, stats.totalAttempts)
        assertEquals(75, stats.averagePercent)
        assertEquals(100, stats.bestPercent)
        assertEquals(84, stats.accuracyPercent)
        assertEquals(3, stats.studyMinutes)
        assertEquals(4, stats.bookmarked)
    }

    @JUnitTest
    fun `streak counts consecutive local calendar days ending today`() {
        val zone = ZoneId.systemDefault()
        val now = LocalDate.of(2026, 10, 21).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        fun day(offset: Long) = LocalDate.of(2026, 10, 21)
            .minusDays(offset)
            .atTime(9, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        assertEquals(3, streakDays(listOf(day(0), day(1), day(2)), now))
        assertEquals(2, streakDays(listOf(day(1), day(2), day(4)), now))
        assertEquals(0, streakDays(listOf(day(2), day(3)), now))
        assertEquals(1, streakDays(listOf(day(0), day(0)), now))
        assertEquals(0, streakDays(emptyList(), now))
    }

    private fun attempt(
        testId: String,
        percentQuestions: Int,
        correct: Int,
        incorrect: Int,
        scoreHundredths: Int,
        maxScoreHundredths: Int,
        submittedAtMs: Long,
        timeSpentSeconds: Int = 60
    ) = Attempt(
        attemptId = "attempt-$testId-$submittedAtMs",
        testId = testId,
        examId = "exam-1",
        examName = "Exam",
        testTitle = "Test",
        testType = TestType.SECTIONAL,
        mode = TestMode.EXAM,
        startedAtMs = submittedAtMs - timeSpentSeconds * 1000L,
        submittedAtMs = submittedAtMs,
        timeSpentSeconds = timeSpentSeconds,
        totalQuestions = percentQuestions,
        correctCount = correct,
        incorrectCount = incorrect,
        unattemptedCount = percentQuestions - correct - incorrect,
        scoreHundredths = scoreHundredths,
        maxScoreHundredths = maxScoreHundredths,
        accuracyPercent = 80,
        responses = emptyMap(),
        questions = emptyList(),
        sectionResults = emptyList(),
        topicResults = emptyList()
    )

    private fun question(
        id: String,
        sectionId: String,
        sectionName: String,
        correct: Int,
        points: Int = 1,
        topic: String = ""
    ) = Question(
        id = id,
        testId = "test-1",
        examId = "exam-1",
        sectionId = sectionId,
        sectionName = sectionName,
        text = "Question $id?",
        options = listOf("A", "B", "C", "D"),
        correctIndex = correct,
        explanation = "Because.",
        points = points,
        topic = topic
    )

    private fun response(id: String, selectedIndex: Int) =
        QuestionResponse(questionId = id, selectedIndex = selectedIndex, visited = true)

    // ==================== Section time ====================

    @JUnitTest
    fun `section time is accumulated per section from response time`() {
        val questions = listOf(
            question("q1", "s1", "Maths", correct = 0),
            question("q2", "s2", "Reasoning", correct = 1),
            question("q3", "s1", "Maths", correct = 2)
        )
        val responses = mapOf(
            "q1" to QuestionResponse("q1", selectedIndex = 0, timeSpentMs = 4_000L),
            "q2" to QuestionResponse("q2", selectedIndex = 1, timeSpentMs = 9_000L),
            "q3" to QuestionResponse("q3", selectedIndex = 2, timeSpentMs = 1_500L)
        )

        val graded = gradeAttempt(test, questions, responses, TestMode.EXAM)

        val maths = graded.sectionResults.first { it.sectionId == "s1" }
        val reasoning = graded.sectionResults.first { it.sectionId == "s2" }
        assertEquals(5_500L, maths.timeSpentMs)
        assertEquals(9_000L, reasoning.timeSpentMs)
    }

    @JUnitTest
    fun `section time is zero for a question nobody reached`() {
        val questions = listOf(question("q1", "s1", "Maths", correct = 0))

        val graded = gradeAttempt(test, questions, emptyMap(), TestMode.EXAM)

        assertEquals(0L, graded.sectionResults.single().timeSpentMs)
    }

    @JUnitTest
    fun `createAttempt carries section time into the frozen attempt`() {
        val questions = listOf(question("q1", "s1", "Maths", correct = 0))
        val responses = mapOf("q1" to QuestionResponse("q1", selectedIndex = 0, timeSpentMs = 2_000L))

        val attempt = createAttempt(
            test = test,
            examName = "Exam",
            questions = questions,
            responses = responses,
            mode = TestMode.EXAM,
            startedAtMs = 0L,
            submittedAtMs = 120_000L
        )

        assertEquals(2_000L, attempt.sectionResults.single().timeSpentMs)
    }

    @JUnitTest
    fun `a section result without time decodes as zero`() {
        // Rows written before the field existed must still load.
        val decoded = OfflineJson.decodeAttempt(
            """
            {"attemptId":"a1","testId":"t1","examId":"e1","examName":"E","testTitle":"T",
             "testType":"SECTIONAL","mode":"EXAM","startedAtMs":0,"submittedAtMs":1,
             "timeSpentSeconds":1,"totalQuestions":1,"correctCount":1,"incorrectCount":0,
             "unattemptedCount":0,"scoreHundredths":100,"maxScoreHundredths":100,
             "accuracyPercent":100,"responses":{},"questions":[],
             "sectionResults":[{"sectionId":"s1","name":"Maths","correct":1,"incorrect":0,
             "unattempted":0,"scoreHundredths":100,"maxScoreHundredths":100}],
             "topicResults":[]}
            """.trimIndent()
        )

        assertEquals(0L, decoded.sectionResults.single().timeSpentMs)
    }
}
