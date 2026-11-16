package app.shutterspeedlabs.prayasnow.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentPackTest {

    @Test
    fun `bundled packs parse with the expected catalogue`() {
        val school = parseAsset("sample_content_school.json")
        val competitive = parseAsset("sample_content_competitive.json")

        assertEquals(5, school.exams.size)
        assertEquals(5, school.tests.size)
        assertEquals(60, school.questions.size)

        assertEquals(5, competitive.exams.size)
        assertEquals(8, competitive.tests.size)
        assertEquals(95, competitive.questions.size)
    }

    @Test
    fun `every bundled question is takeable and belongs to a parsed test`() {
        val packs = listOf(
            parseAsset("sample_content_school.json"),
            parseAsset("sample_content_competitive.json")
        )
        val tests = packs.flatMap { it.tests }.associateBy { it.id }
        val questions = packs.flatMap { it.questions }

        assertEquals(tests.size, tests.keys.size)
        assertEquals(questions.size, questions.map { it.id }.distinct().size)
        questions.forEach { question ->
            assertTrue("${question.id} is not takeable", question.isTakeable)
            assertTrue("${question.id} has no explanation", question.explanation.isNotBlank())
            assertTrue("${question.id} has no topic", question.topic.isNotBlank())
            val test = tests[question.testId]
            assertNotNull("${question.id} points at a missing test", test)
            assertEquals(question.examId, test!!.examId)
        }
        tests.values.forEach { test ->
            assertEquals(test.questionCount, questions.count { it.testId == test.id })
            assertEquals(test.maxMarks, questions.filter { it.testId == test.id }.sumOf { it.points })
        }
    }

    @Test
    fun `correct answer text is converted to an option index`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","tests":[{
              "id":"t1","title":"Test","type":"PRACTICE","sectionName":"General",
              "questions":[{
                "id":"q1","text":"Capital of India?","options":["Mumbai","New Delhi"],
                "correctAnswer":"New Delhi"
              }]
            }]}]}
            """.trimIndent()
        )

        assertTrue(result.errors.joinToString(), result.isSuccess)
        assertEquals(1, result.pack!!.questions.single().correctIndex)
    }

    @Test
    fun `a bad correct index rejects the pack`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","tests":[{
              "id":"t1","title":"Test","type":"PRACTICE",
              "questions":[{"id":"q1","text":"Q?","options":["A","B"],"correctIndex":2}]
            }]}]}
            """.trimIndent()
        )

        assertFalse(result.isSuccess)
        assertNull(result.pack)
        assertTrue(result.errors.any { it.contains("correctIndex") })
    }

    @Test
    fun `duplicate question ids across tests are rejected`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","tests":[
              {"id":"t1","title":"One","type":"PRACTICE",
               "questions":[{"id":"q1","text":"Q?","options":["A","B"],"correctIndex":0}]},
              {"id":"t2","title":"Two","type":"PRACTICE",
               "questions":[{"id":"q1","text":"Q?","options":["A","B"],"correctIndex":0}]}
            ]}]}
            """.trimIndent()
        )

        assertFalse(result.isSuccess)
        assertTrue(result.errors.any { it.contains("duplicate question id") })
    }

    @Test
    fun `blank options and missing exams are reported`() {
        val result = parseContentPack("""{"exams":[]}""")

        assertFalse(result.isSuccess)
        assertTrue(result.errors.any { it.contains("No exams") })
    }

    private fun currentAffairsPack(reference: String) =
        """
        {"exams":[{"id":"ca","name":"Current Affairs","category":"CURRENT_AFFAIRS","tests":[{
          "id":"ca-2026-11","title":"November 2026","type":"PRACTICE",
          "questions":[{"id":"q1","text":"Who was appointed X?","options":["A","B"],
            "correctIndex":0$reference}]}]}]}
        """.trimIndent()

    @Test
    fun `an undated current affairs question is rejected`() {
        val result = parseContentPack(currentAffairsPack(""))

        assertFalse(result.isSuccess)
        assertTrue(result.errors.any { it.contains("current-affairs") })
    }

    @Test
    fun `a dated and sourced current affairs question parses`() {
        val result = parseContentPack(
            currentAffairsPack(
                ""","reference":{"sourceType":"WEB","source":"Press Information Bureau",
                   "url":"https://pib.gov.in/press","date":"2026-11-01"}"""
            )
        )

        assertTrue(result.errors.joinToString(), result.isSuccess)
        val reference = result.pack!!.questions.single().reference!!
        assertEquals("2026-11-01", reference.date)
        assertTrue(reference.display, reference.display.startsWith("1 Nov 2026"))
        assertTrue(reference.display, reference.display.contains("Press Information Bureau"))
    }

    @Test
    fun `a malformed reference date is rejected with the expected format`() {
        val result = parseContentPack(
            currentAffairsPack(""","reference":{"source":"PIB","date":"01-11-2026"}""")
        )

        assertFalse(result.isSuccess)
        assertTrue(result.errors.any { it.contains("yyyy-MM-dd") })
    }

    @Test
    fun `an image url with a valid scheme is accepted`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","tests":[{
              "id":"t1","title":"Test","type":"PRACTICE","sectionName":"General",
              "questions":[{"id":"q1","text":"Q?","options":["A","B"],"correctIndex":0,
                "imageUrl":"https://example.com/diagram.png"}]}]}]}
            """.trimIndent()
        )

        assertTrue(result.errors.joinToString(), result.isSuccess)
        assertEquals("https://example.com/diagram.png", result.pack!!.questions.single().imageUrl)
    }

    @Test
    fun `an image url with an invalid scheme is rejected`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","tests":[{
              "id":"t1","title":"Test","type":"PRACTICE","sectionName":"General",
              "questions":[{"id":"q1","text":"Q?","options":["A","B"],"correctIndex":0,
                "imageUrl":"ftp://files.example.com/diagram.png"}]}]}]}
            """.trimIndent()
        )

        assertFalse(result.isSuccess)
        assertNull(result.pack)
        assertTrue(result.errors.any { it.contains("imageUrl") })
    }

    @Test
    fun `a non current affairs question may still have no reference`() {
        val result = parseContentPack(
            """
            {"exams":[{"id":"e1","name":"Exam","category":"COMPETITIVE","tests":[{
              "id":"t1","title":"Test","type":"PRACTICE",
              "questions":[{"id":"q1","text":"Q?","options":["A","B"],"correctIndex":0}]}]}]}
            """.trimIndent()
        )

        assertTrue(result.errors.joinToString(), result.isSuccess)
        assertNull(result.pack!!.questions.single().reference)
    }

    @Test
    fun `the current affairs pack is dated and sourced throughout`() {
        val pack = parseAsset("current_affairs_2026.json")

        assertTrue("no current affairs questions", pack.questions.isNotEmpty())
        assertEquals(1, pack.exams.size)
        assertEquals(ExamCategory.CURRENT_AFFAIRS, pack.exams.single().category)
        pack.questions.forEach { question ->
            val reference = question.reference
            assertNotNull("${question.id} has no reference", reference)
            assertTrue("${question.id} has no source", reference!!.source.isNotBlank())
            assertTrue("${question.id} has no url", reference.url.isNotBlank())
            assertTrue("${question.id} has no date", reference.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
            assertTrue("${question.id} leaks the answer into the stem",
                question.text.contains("______"))
            assertTrue("${question.id} options are not distinct",
                question.options.map { it.lowercase() }.distinct().size == question.options.size)
        }
        pack.tests.forEach { test ->
            assertEquals(test.questionCount, pack.questions.count { it.testId == test.id })
        }
    }

    private fun parseAsset(name: String): ContentPack {
        val file = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        ).firstOrNull { it.exists() } ?: error("Could not find asset $name")
        val result = parseContentPack(file.readText())
        assertTrue(result.errors.joinToString("\n"), result.isSuccess)
        return result.pack!!
    }
}
