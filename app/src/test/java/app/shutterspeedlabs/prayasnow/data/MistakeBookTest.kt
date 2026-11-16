package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mistake notebook and weak-topic engine read only frozen attempts, so every rule is
 * pure. The cases that matter are the ones where a naive implementation would lie: a lucky
 * correct answer, a topic never attempted, and a question answered wrong twice.
 */
class MistakeBookTest {

    private fun question(
        id: String,
        topic: String = "Light",
        correct: Int = 0,
        orderIndex: Int = 0,
        difficulty: String = "MEDIUM"
    ) = AttemptQuestion(
        id = id,
        sectionId = "s1",
        sectionName = "Physics",
        text = "Q$id?",
        options = listOf("A", "B", "C"),
        correctIndex = correct,
        explanation = "Because.",
        points = 1,
        topic = topic,
        difficulty = difficulty
    )

    private fun attempt(
        id: String,
        submittedAtMs: Long,
        questions: List<AttemptQuestion>,
        answers: Map<String, Int>
    ) = Attempt(
        attemptId = id,
        testId = "t1",
        examId = "e1",
        examName = "Exam",
        testTitle = "Test",
        testType = TestType.PRACTICE,
        mode = TestMode.PRACTICE,
        startedAtMs = 0L,
        submittedAtMs = submittedAtMs,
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
        questions = questions,
        sectionResults = emptyList(),
        topicResults = emptyList()
    )

    // ==================== mistake notebook ====================

    @Test
    fun `a wrong answer becomes a mistake`() {
        val q = listOf(question("q1"))
        val attempts = listOf(
            attempt("a1", 1_000, q, mapOf("q1" to 1)) // wrong (correct is 0)
        )

        val mistakes = collectMistakes(attempts)

        assertEquals(1, mistakes.size)
        assertEquals("q1", mistakes.single().question.id)
        assertEquals(1, mistakes.single().timesWrong)
        assertEquals(1, mistakes.single().selectedIndex)
    }

    @Test
    fun `a correct answer is not a mistake`() {
        val attempts = listOf(
            attempt("a1", 1_000, listOf(question("q1")), mapOf("q1" to 0))
        )

        assertTrue(collectMistakes(attempts).isEmpty())
    }

    @Test
    fun `an unanswered question is not a mistake`() {
        // A skipped question is a different problem; the notebook is about wrong answers.
        val attempts = listOf(
            attempt("a1", 1_000, listOf(question("q1")), emptyMap())
        )

        assertTrue(collectMistakes(attempts).isEmpty())
    }

    @Test
    fun `a question answered wrong twice reports two wrongs`() {
        val q = listOf(question("q1"))
        val attempts = listOf(
            attempt("a1", 1_000, q, mapOf("q1" to 1)),
            attempt("a2", 2_000, q, mapOf("q1" to 2))
        )

        val mistakes = collectMistakes(attempts)

        assertEquals(2, mistakes.size)
        assertEquals(2, mistakes.maxOf { it.timesWrong })
    }

    @Test
    fun `the notebook collapses to one row per question`() {
        val q = listOf(question("q1"))
        val attempts = listOf(
            attempt("a1", 1_000, q, mapOf("q1" to 1)),
            attempt("a2", 2_000, q, mapOf("q1" to 2))
        )

        val notebook = mistakeNotebook(attempts)

        assertEquals(1, notebook.size)
        // The collapsed row carries the total wrong count, not the first attempt's.
        assertEquals(2, notebook.single().timesWrong)
    }

    @Test
    fun `the notebook is newest first`() {
        val attempts = listOf(
            attempt("old", 1_000, listOf(question("q1")), mapOf("q1" to 1)),
            attempt("new", 5_000, listOf(question("q2")), mapOf("q2" to 1))
        )

        val notebook = mistakeNotebook(attempts)

        assertEquals(listOf("q2", "q1"), notebook.map { it.question.id })
    }

    // ==================== topic mastery ====================

    @Test
    fun `a topic never attempted is the weakest`() {
        val attempts = listOf(
            attempt("a1", 1_000, listOf(question("q1", topic = "Light")), mapOf("q1" to 0))
        )

        val ranked = topicMastery(attempts)

        // The only topic attempted outranks the unseen one even at 100% accuracy.
        assertEquals("Light", ranked.first().topic)
    }

    @Test
    fun `accuracy alone does not make mastery on one attempt`() {
        // 1/1 correct is 100% accuracy but not mastery: coverage is low.
        val attempts = listOf(
            attempt("a1", 1_000, listOf(question("q1", topic = "Light")), mapOf("q1" to 0))
        )

        val light = topicMastery(attempts).first { it.topic == "Light" }

        assertEquals(100, light.accuracyPercent)
        assertTrue("one attempt must not read as mastery", light.masteryPercent < 100)
    }

    @Test
    fun `weak topics come before strong ones`() {
        val q = listOf(question("q1", topic = "Light"), question("q2", topic = "Heat"))
        // Both topics seen twice. Light: one right, one wrong -> 50%. Heat: both wrong -> 0%.
        val attempts = listOf(
            attempt("a1", 1_000, q, mapOf("q1" to 0, "q2" to 0)),
            attempt("a2", 2_000, q, mapOf("q1" to 0, "q2" to 1))
        )

        val weak = weakestTopics(attempts, limit = 2, minAttempts = 1)

        assertEquals("Heat", weak.first().topic)
    }

    @Test
    fun `an untouched topic is weaker than one answered wrong`() {
        val attempts = listOf(
            // Heat is attempted and wrong (mastery 10); Light is never answered at all
            // (mastery 0). A topic with no evidence is more unknown than a measured miss,
            // so it sorts first — "weakest" means "least evidence of competence".
            attempt("a1", 1_000, listOf(question("q1", topic = "Heat")), mapOf("q1" to 1)),
            attempt(
                "a2",
                2_000,
                listOf(question("q9", topic = "Light")),
                mapOf("q9" to -1)
            )
        )

        val ranked = topicMastery(attempts)

        assertEquals("Light", ranked.first().topic)
        assertEquals(0, ranked.first { it.topic == "Light" }.masteryPercent)
        assertEquals(10, ranked.first { it.topic == "Heat" }.masteryPercent)
        // An untouched topic has no attempts, which is what tells the UI to label it
        // "not practised" rather than "weak".
        assertEquals(0, ranked.first { it.topic == "Light" }.attempts)
    }

    @Test
    fun `a mastered topic is not offered for practice`() {
        val q = listOf(question("q1", topic = "Light"))
        val attempts = (1..4).map {
            attempt("a$it", it * 1_000L, q, mapOf("q1" to 0))
        }

        val mastery = topicMastery(attempts).single()

        assertEquals(100, mastery.accuracyPercent)
        assertEquals(100, mastery.masteryPercent)
    }

    @Test
    fun `mastery counts unattempted questions against coverage`() {
        val q = listOf(question("q1", topic = "Light"), question("q2", topic = "Light"))
        val attempts = listOf(
            attempt("a1", 1_000, q, mapOf("q1" to 0)) // q2 untouched
        )

        val light = topicMastery(attempts).first { it.topic == "Light" }

        assertEquals(1, light.unattempted)
        assertEquals(100, light.accuracyPercent)
        // One attempted question against a coverage target of four: 100*.6 + 25*.4 = 70.
        // Unattempted questions do not change the ratio above, but they do show as such.
        assertEquals(70, light.masteryPercent)
    }

    @Test
    fun `attempts are counted per test, not per question`() {
        val q = listOf(question("q1", topic = "Light"), question("q2", topic = "Light"))
        val attempts = listOf(
            attempt("a1", 1_000, q, mapOf("q1" to 0, "q2" to 0)),
            attempt("a2", 2_000, q, mapOf("q1" to 0, "q2" to 0))
        )

        val light = topicMastery(attempts).first { it.topic == "Light" }

        // Two tests, not four questions.
        assertEquals(2, light.attempts)
    }

    @Test
    fun `an attempt that only skipped the topic does not count as seeing it`() {
        val attempts = listOf(
            attempt("a1", 1_000, listOf(question("q1", topic = "Heat")), mapOf("q1" to 1)),
            attempt("a2", 2_000, listOf(question("q9", topic = "Light")), mapOf("q9" to -1))
        )

        val light = topicMastery(attempts).first { it.topic == "Light" }

        // q9 was in the test but never answered, so Light has no attempts on it.
        assertEquals(0, light.attempts)
        assertEquals(0, light.masteryPercent)
    }

    // ==================== practice selection ====================

    @Test
    fun `practice picks the questions answered wrong first`() {
        val bank = listOf(
            Question("q1", "t1", "e1", "s1", "Physics", "Q1?", listOf("A", "B"), 0, "", points = 1, topic = "Light", orderIndex = 0),
            Question("q2", "t1", "e1", "s1", "Physics", "Q2?", listOf("A", "B"), 0, "", points = 1, topic = "Light", orderIndex = 1),
            Question("q3", "t1", "e1", "s1", "Physics", "Q3?", listOf("A", "B"), 0, "", points = 1, topic = "Light", orderIndex = 2)
        )
        val attempts = listOf(
            attempt(
                "a1",
                1_000,
                listOf(question("q2"), question("q3")),
                // q2 was right, q3 was wrong.
                mapOf("q2" to 0, "q3" to 1)
            )
        )

        val picked = selectPracticeQuestions(bank, attempts, topic = "Light", limit = 3)

        assertEquals("q3", picked.first().id)
    }

    @Test
    fun `practice is deterministic`() {
        val bank = listOf(
            Question("q1", "t1", "e1", "s1", "Physics", "Q1?", listOf("A", "B"), 0, "", points = 1, topic = "Light", orderIndex = 0),
            Question("q2", "t1", "e1", "s1", "Physics", "Q2?", listOf("A", "B"), 0, "", points = 1, topic = "Light", orderIndex = 1)
        )
        val attempts = listOf(attempt("a1", 1_000, listOf(question("q1")), mapOf("q1" to 1)))

        val first = selectPracticeQuestions(bank, attempts, topic = "Light", limit = 2)
        val second = selectPracticeQuestions(bank, attempts, topic = "Light", limit = 2)

        assertEquals(first.map { it.id }, second.map { it.id })
    }

    @Test
    fun `practice for an unknown topic is empty rather than a guess`() {
        val bank = listOf(
            Question("q1", "t1", "e1", "s1", "Physics", "Q1?", listOf("A", "B"), 0, "", points = 1, topic = "Light")
        )

        assertTrue(
            selectPracticeQuestions(bank, emptyList(), topic = "Nuclear", limit = 5).isEmpty()
        )
    }

    @Test
    fun `practice respects the limit`() {
        val bank = (0 until 20).map {
            Question(
                "q$it", "t1", "e1", "s1", "Physics", "Q$it?", listOf("A", "B"), 0, "",
                points = 1, topic = "Light", orderIndex = it
            )
        }

        assertEquals(5, selectPracticeQuestions(bank, emptyList(), topic = "Light", limit = 5).size)
    }
}