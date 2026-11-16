package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentPackRoundTripTest {

    @Test
    fun `formula and image fields survive the pack parser`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","tests":[{
              "id":"t1","title":"Test","type":"PRACTICE","sectionName":"General",
              "questions":[{
                "id":"q1","text":"Capital of India?","options":["Mumbai","New Delhi"],
                "correctAnswer":"New Delhi",
                "latexFormula":"\\frac{a}{b}",
                "formulaDisplay":"a/b",
                "imageUrl":"https://example.com/x.png"
              }]
            }]}]}
            """.trimIndent()
        )

        assertTrue(result.errors.joinToString(), result.isSuccess)
        val question = result.pack!!.questions.single()
        assertEquals("\\frac{a}{b}", question.latexFormula)
        assertEquals("a/b", question.formulaDisplay)
        assertEquals("https://example.com/x.png", question.imageUrl)
    }
}
