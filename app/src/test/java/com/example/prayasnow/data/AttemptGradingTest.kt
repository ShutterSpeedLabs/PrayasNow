package com.example.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttemptGradingTest {

    @Test
    fun `every correct answer adds its points`() {
        val questions = listOf(
            question("q1", answer = "Delhi", points = 2),
            question("q2", answer = "H2O", points = 3)
        )
        val answers = mapOf(
            "q1" to answer("q1", "Delhi", selectedIndex = 0),
            "q2" to answer("q2", "H2O", selectedIndex = 1)
        )

        val graded = gradeAttempt(questions, answers)

        assertEquals(2, graded.correctCount)
        assertEquals(5, graded.score)
        assertEquals(5, graded.maxScore)
        assertEquals(mapOf("q1" to 0, "q2" to 1), graded.selections)
    }

    @Test
    fun `wrong and unanswered questions score nothing`() {
        val questions = listOf(
            question("q1", answer = "Delhi", points = 2),
            question("q2", answer = "H2O", points = 3),
            question("q3", answer = "Mars", points = 5)
        )
        val answers = mapOf(
            "q1" to answer("q1", "Mumbai", selectedIndex = 1),
            "q2" to answer("q2", "H2O", selectedIndex = 2)
        )

        val graded = gradeAttempt(questions, answers)

        assertEquals(1, graded.correctCount)
        assertEquals(3, graded.score)
        assertEquals(10, graded.maxScore)
        assertEquals(setOf("q1", "q2"), graded.selections.keys)
    }

    @Test
    fun `answers are matched by question id, not by position`() {
        val questions = listOf(
            question("q1", answer = "Delhi", points = 1),
            question("q2", answer = "H2O", points = 1, options = listOf("CO2", "H2O"))
        )
        val answers = mapOf(
            "q2" to answer("q2", "H2O", selectedIndex = 1),
            "q1" to answer("q1", "Delhi", selectedIndex = 1)
        )

        val graded = gradeAttempt(questions, answers)

        assertEquals(2, graded.correctCount)
        assertEquals(2, graded.score)
        assertEquals(mapOf("q1" to 1, "q2" to 1), graded.selections)
    }

    @Test
    fun `a question without a firestore id is keyed by its row id`() {
        val databaseOnly = question("", answer = "Mars", points = 4).copy(id = 7)
        val answers = mapOf("q_7" to answer("q_7", "Mars", selectedIndex = 4))

        val graded = gradeAttempt(listOf(databaseOnly), answers)

        assertEquals(1, graded.correctCount)
        assertEquals(4, graded.score)
        assertEquals(mapOf("q_7" to 4), graded.selections)
    }

    @Test
    fun `surrounding whitespace does not change correctness`() {
        val questions = listOf(question("q1", answer = " Delhi ", points = 1))
        val answers = mapOf("q1" to answer("q1", "Delhi", selectedIndex = 0))

        val graded = gradeAttempt(questions, answers)

        assertEquals(1, graded.correctCount)
        assertEquals(1, graded.score)
    }

    @Test
    fun `answers for a question outside the served set are ignored`() {
        val questions = listOf(question("q1", answer = "Delhi", points = 1))
        val answers = mapOf("q9" to answer("q9", "Delhi", selectedIndex = 0))

        val graded = gradeAttempt(questions, answers)

        assertEquals(0, graded.correctCount)
        assertEquals(0, graded.score)
        assertTrue(graded.selections.isEmpty())
    }

    @Test
    fun `an empty quiz grades to zero`() {
        val graded = gradeAttempt(emptyList(), emptyMap())

        assertEquals(0, graded.correctCount)
        assertEquals(0, graded.score)
        assertEquals(0, graded.maxScore)
        assertTrue(graded.selections.isEmpty())
    }

    private fun question(
        firebaseId: String,
        answer: String,
        points: Int,
        options: List<String> = listOf(answer, "other")
    ) = Quiz(
        firebaseId = firebaseId,
        subjectId = "science",
        title = "Quiz",
        question = "Question?",
        options = options,
        answer = answer,
        points = points
    )

    private fun answer(questionId: String, text: String, selectedIndex: Int) = AnswerEntry(
        questionId = questionId,
        selectedIndex = selectedIndex,
        selectedText = text,
        answeredAtMs = 0L
    )
}
