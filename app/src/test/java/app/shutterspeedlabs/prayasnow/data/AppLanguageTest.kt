package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    private fun question(
        text: String = "English text",
        textHi: String = "",
        options: List<String> = listOf("A", "B"),
        optionsHi: List<String> = emptyList(),
        explanation: String = "English explanation",
        explanationHi: String = ""
    ) = Question(
        id = "q1",
        testId = "t1",
        examId = "e1",
        sectionId = "s1",
        sectionName = "Section",
        text = text,
        options = options,
        correctIndex = 0,
        explanation = explanation,
        textHi = textHi,
        optionsHi = optionsHi,
        explanationHi = explanationHi
    )

    private fun test(titleHi: String = "", descriptionHi: String = "") = Test(
        id = "t1",
        examId = "e1",
        title = "English title",
        description = "English description",
        type = TestType.PRACTICE,
        durationMinutes = 0,
        negativeMarkingPercent = 0,
        sections = emptyList(),
        questionCount = 1,
        maxMarks = 1,
        titleHi = titleHi,
        descriptionHi = descriptionHi
    )

    @Test
    fun `fromTag maps known tags and defaults to English`() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag("hi"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("fr"))
    }

    @Test
    fun `English mode always returns the English copy`() {
        val q = question(textHi = "हिन्दी", explanationHi = "व्याख्या", optionsHi = listOf("क", "ख"))
        assertEquals("English text", q.textFor(AppLanguage.ENGLISH))
        assertEquals("English explanation", q.explanationFor(AppLanguage.ENGLISH))
        assertEquals(listOf("A", "B"), q.optionsFor(AppLanguage.ENGLISH))
    }

    @Test
    fun `Hindi mode uses Hindi copy when present`() {
        val q = question(textHi = "हिन्दी पाठ", explanationHi = "व्याख्या", optionsHi = listOf("क", "ख"))
        assertEquals("हिन्दी पाठ", q.textFor(AppLanguage.HINDI))
        assertEquals("व्याख्या", q.explanationFor(AppLanguage.HINDI))
        assertEquals(listOf("क", "ख"), q.optionsFor(AppLanguage.HINDI))
    }

    @Test
    fun `Hindi mode falls back to English when the Hindi copy is blank`() {
        val q = question()
        assertEquals("English text", q.textFor(AppLanguage.HINDI))
        assertEquals("English explanation", q.explanationFor(AppLanguage.HINDI))
        assertEquals(listOf("A", "B"), q.optionsFor(AppLanguage.HINDI))
    }

    @Test
    fun `options fall back per position so the correct index stays aligned`() {
        val q = question(options = listOf("A", "B", "C"), optionsHi = listOf("क"))
        assertEquals(listOf("क", "B", "C"), q.optionsFor(AppLanguage.HINDI))
    }

    @Test
    fun `test title and description prefer Hindi then fall back`() {
        val translated = test(titleHi = "हिन्दी शीर्षक", descriptionHi = "हिन्दी विवरण")
        assertEquals("हिन्दी शीर्षक", translated.titleFor(AppLanguage.HINDI))
        assertEquals("हिन्दी विवरण", translated.descriptionFor(AppLanguage.HINDI))
        assertEquals("English title", translated.titleFor(AppLanguage.ENGLISH))

        val untranslated = test()
        assertEquals("English title", untranslated.titleFor(AppLanguage.HINDI))
        assertEquals("English description", untranslated.descriptionFor(AppLanguage.HINDI))
    }
}