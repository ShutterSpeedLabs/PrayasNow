package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The adaptive engine's rules. The cases that matter are the ones where a naive
 * implementation would trap the student: being promoted too early, being demoted to nothing,
 * or being shown a band they have never been measured on.
 */
class AdaptivePracticeTest {

    private fun question(
        id: String,
        difficulty: String,
        topic: String = "Light",
        correct: Int = 0,
        testId: String = "t1",
        orderIndex: Int = 0
    ) = Question(
        id = id,
        testId = testId,
        examId = "e1",
        sectionId = "s1",
        sectionName = "Physics",
        text = "Q$id?",
        options = listOf("A", "B", "C", "D"),
        correctIndex = correct,
        explanation = "Because.",
        points = 1,
        topic = topic,
        difficulty = difficulty,
        orderIndex = orderIndex
    )

    private fun attempt(
        questions: List<AttemptQuestion>,
        answers: Map<String, Int>
    ) = Attempt(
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
        questions = questions,
        sectionResults = emptyList(),
        topicResults = emptyList()
    )

    private fun frozen(q: Question) = q.toAttemptQuestion()

    /** Builds [count] attempts of one band with [correctOutOf] correct each. */
    private fun history(
        band: String,
        count: Int,
        correctOutOf: Int,
        prefix: String = "q"
    ): List<Attempt> = (1..count).map { n ->
        val qs = (1..4).map { frozen(question("$prefix$n-$it", band, orderIndex = it)) }
        val answers = (1..4).associate { i ->
            "$prefix$n-$i" to if (i <= correctOutOf) 0 else 1
        }
        attempt(qs, answers)
    }

    // ==================== difficulty accuracy ====================

    @Test
    fun `accuracy is reported per band`() {
        val attempts = history("MEDIUM", 1, 3)

        val medium = difficultyAccuracy(attempts).single()

        assertEquals("MEDIUM", medium.difficulty)
        assertEquals(3, medium.correct)
        assertEquals(1, medium.incorrect)
        assertEquals(75, medium.accuracyPercent)
    }

    @Test
    fun `bands are ordered easy to hard`() {
        val attempts = listOf(
            attempt(listOf(frozen(question("h", "HARD"))), mapOf("h" to 1)),
            attempt(listOf(frozen(question("e", "EASY"))), mapOf("e" to 1)),
            attempt(listOf(frozen(question("m", "MEDIUM"))), mapOf("m" to 1))
        )

        assertEquals(
            listOf("EASY", "MEDIUM", "HARD"),
            difficultyAccuracy(attempts).map { it.difficulty }
        )
    }

    @Test
    fun `a band never attempted is omitted rather than reported as zero`() {
        // Only MEDIUM attempted. Reporting HARD as 0% would read as "you failed every hard
        // question", which would make the engine refuse to ever introduce hard material.
        val attempts = history("MEDIUM", 2, 4)

        val bands = difficultyAccuracy(attempts).map { it.difficulty }

        assertEquals(listOf("MEDIUM"), bands)
    }

    // ==================== target difficulty ====================

    @Test
    fun `a student with no history starts at medium`() {
        assertEquals("MEDIUM", targetDifficulty(emptyList()))
    }

    @Test
    fun `a student below the threshold on one band is not promoted`() {
        val attempts = history("MEDIUM", 3, 2) // 50%

        assertEquals("MEDIUM", targetDifficulty(attempts, masteryThreshold = 75))
    }

    @Test
    fun `mastery of medium promotes to hard`() {
        // Medium 80%, hard never attempted → the next band to try is hard.
        val attempts = history("MEDIUM", 3, 4) // 100%

        assertEquals("HARD", targetDifficulty(attempts, masteryThreshold = 75))
    }

    @Test
    fun `mastery of hard stays at hard`() {
        val attempts = history("HARD", 3, 4)

        assertEquals("HARD", targetDifficulty(attempts, masteryThreshold = 75))
    }

    @Test
    fun `a student failing everything is sent to the easiest band they have met`() {
        // Hard 20%, medium 30%: neither is mastered, so start at the easier of the two.
        val attempts = history("HARD", 3, 1) + history("MEDIUM", 3, 1)

        assertEquals("MEDIUM", targetDifficulty(attempts, masteryThreshold = 75))
    }

    @Test
    fun `a band with too few attempts does not count as measured`() {
        // One lucky hard attempt (100%) must not promote the student to hard.
        val attempts = history("HARD", 1, 1) + history("MEDIUM", 4, 2)

        val target = targetDifficulty(attempts, masteryThreshold = 75, minAttemptsPerBand = 3)

        assertEquals("MEDIUM", target)
    }

    @Test
    fun `an unknown difficulty string is treated as medium`() {
        // An unknown value would otherwise become its own band, so TRICKY and MEDIUM would be
        // measured separately even though the engine treats both as medium.
        val attempts = listOf(
            attempt(listOf(frozen(question("x", "TRICKY"))), mapOf("x" to 0)),
            attempt(listOf(frozen(question("y", "MEDIUM"))), mapOf("y" to 0))
        )

        val bands = difficultyAccuracy(attempts).map { it.difficulty }

        assertEquals(listOf("MEDIUM"), bands)
    }

    // ==================== adaptive selection ====================

    @Test
    fun `selection prefers the target band`() {
        val bank = listOf(
            question("e1", "EASY", orderIndex = 1),
            question("m1", "MEDIUM", orderIndex = 2),
            question("h1", "HARD", orderIndex = 3)
        )
        // Mastered medium → target hard.
        val attempts = history("MEDIUM", 3, 4)

        val picked = selectAdaptiveQuestions(bank, attempts, limit = 1)

        assertEquals("h1", picked.single().id)
    }

    @Test
    fun `selection fills from the nearest band when the target is exhausted`() {
        val bank = listOf(
            question("m1", "MEDIUM", orderIndex = 2),
            question("h1", "HARD", orderIndex = 1)
        )
        val attempts = history("MEDIUM", 3, 4) // target hard

        val picked = selectAdaptiveQuestions(bank, attempts, limit = 2)

        // Target band first, then the nearest band down (medium) to fill the set.
        assertEquals(listOf("h1", "m1"), picked.map { it.id })
    }

    @Test
    fun `wrong questions come before unseen ones in the same band`() {
        val bank = listOf(
            question("q1", "MEDIUM", orderIndex = 1),
            question("q2", "MEDIUM", orderIndex = 2)
        )
        // q1 was answered wrong.
        val attempts = listOf(
            attempt(
                listOf(frozen(question("q1", "MEDIUM", orderIndex = 1))),
                mapOf("q1" to 1)
            )
        )

        val picked = selectAdaptiveQuestions(bank, attempts, limit = 2)

        assertEquals("q1", picked.first().id)
    }

    @Test
    fun `selection is deterministic`() {
        val bank = (1..6).map { question("q$it", "MEDIUM", orderIndex = it) }
        val attempts = history("MEDIUM", 2, 2)

        val first = selectAdaptiveQuestions(bank, attempts, limit = 3).map { it.id }
        val second = selectAdaptiveQuestions(bank, attempts, limit = 3).map { it.id }

        assertEquals(first, second)
    }

    @Test
    fun `selection respects the limit`() {
        val bank = (1..20).map { question("q$it", "MEDIUM", orderIndex = it) }

        assertEquals(5, selectAdaptiveQuestions(bank, emptyList(), limit = 5).size)
    }

    @Test
    fun `a topic filter restricts the pool`() {
        val bank = listOf(
            question("a1", "MEDIUM", topic = "Light", orderIndex = 1),
            question("b1", "MEDIUM", topic = "Heat", orderIndex = 2)
        )

        val picked = selectAdaptiveQuestions(
            bank, emptyList(), limit = 5, topic = "Light"
        )

        assertEquals(listOf("a1"), picked.map { it.id })
    }

    @Test
    fun `an empty bank returns nothing rather than guessing`() {
        assertTrue(selectAdaptiveQuestions(emptyList(), emptyList(), limit = 5).isEmpty())
    }

    // ==================== test resolution ====================

    @Test
    fun `the richest test for a band is chosen`() {
        val bank = listOf(
            question("a1", "HARD", testId = "small", orderIndex = 1),
            question("b1", "HARD", testId = "big", orderIndex = 2),
            question("b2", "HARD", testId = "big", orderIndex = 3)
        )

        assertEquals("big", testIdForDifficulty(bank, "HARD"))
    }

    @Test
    fun `no questions in a band resolves to nothing`() {
        val bank = listOf(question("a1", "EASY"))

        assertEquals(null, testIdForDifficulty(bank, "HARD"))
    }
}