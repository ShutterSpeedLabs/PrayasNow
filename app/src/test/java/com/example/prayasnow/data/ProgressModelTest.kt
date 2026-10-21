package com.example.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressModelTest {

    @Test
    fun `percent is whole, floored, and never outside zero to one hundred`() {
        assertEquals(0, attempt(score = 0, maxScore = 0).percent)
        assertEquals(0, attempt(score = 0, maxScore = 3).percent)
        assertEquals(33, attempt(score = 1, maxScore = 3).percent)
        assertEquals(100, attempt(score = 3, maxScore = 3).percent)
        assertEquals(100, attempt(score = 4, maxScore = 3).percent)
    }

    @Test
    fun `resume index survives a question set that shrank or grew`() {
        assertEquals(2, resume(totalQuestions = 3, nextQuestionIndex = 9).resumeIndex)
        assertEquals(0, resume(totalQuestions = 3, nextQuestionIndex = -2).resumeIndex)
        assertEquals(1, resume(totalQuestions = 3, nextQuestionIndex = 1).resumeIndex)
        assertEquals(0, resume(totalQuestions = 0, nextQuestionIndex = 4).resumeIndex)
    }

    @Test
    fun `an unknown stored state resumes as in progress`() {
        assertEquals(AttemptState.SUBMITTED, AttemptState.from("SUBMITTED"))
        assertEquals(AttemptState.IN_PROGRESS, AttemptState.from("GARBAGE"))
        assertEquals(AttemptState.IN_PROGRESS, AttemptState.from(null))
    }

    @Test
    fun `the attempt wire format keeps whole numbers numeric`() {
        val stored = attempt(score = 3, maxScore = 5).toStorage()

        assertTrue(stored["score"] is Int)
        assertTrue(stored["maxScore"] is Int)
        assertEquals(3, stored["score"])
        assertEquals(mapOf("q1" to 1), stored["selections"])
    }

    private fun attempt(score: Int, maxScore: Int) = QuizAttempt(
        attemptId = "attempt",
        quizId = "quiz",
        quizTitle = "Quiz",
        subjectId = "science",
        quizVersion = 1,
        totalQuestions = 1,
        correctCount = 1,
        score = score,
        maxScore = maxScore,
        selections = mapOf("q1" to 1),
        timeSpentSeconds = 10,
        startedAtMs = 0L,
        submittedAtMs = 10_000L
    )

    private fun resume(totalQuestions: Int, nextQuestionIndex: Int) = QuizResume(
        quizId = "quiz",
        quizVersion = 1,
        totalQuestions = totalQuestions,
        maxScore = 1,
        nextQuestionIndex = nextQuestionIndex,
        startedAtMs = 0L
    )
}
