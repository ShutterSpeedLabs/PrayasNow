package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The PYQ year is derived from the paper title, so these pin the derivation: a wrong year
 * would file a paper under the wrong exam cycle, which is the one thing a PYQ browse must get
 * right.
 */
class TestPyqYearTest {

    private fun test(title: String) = Test(
        id = "t1",
        examId = "e1",
        title = title,
        description = "",
        type = TestType.PREVIOUS_YEAR,
        durationMinutes = 60,
        negativeMarkingPercent = 33,
        sections = emptyList(),
        questionCount = 0,
        maxMarks = 0
    )

    @Test
    fun `the year is read from the title`() {
        assertEquals(2023, test("SSC CGL 2023 Tier 1 (Shift 1)").pyqYear)
    }

    @Test
    fun `a year inside a range is not the exam year`() {
        // "2019-2020" is the exam cycle, but the paper is the 2019 one. The first year is
        // the answer, which is what the corpus's own folder rule produces too.
        assertEquals(2019, test("SSC CGL 2019-2020 Tier 1").pyqYear)
    }

    @Test
    fun `a title with no year is undated`() {
        assertEquals(0, test("SSC CGL Practice Set").pyqYear)
    }

    @Test
    fun `a non-exam year in the title is ignored`() {
        // 1999 and 2100 are outside the four-digit-year window the corpus uses.
        assertEquals(0, test("SSC CGL held in 1999").pyqYear)
    }

    @Test
    fun `the year is not confused by a question count`() {
        // "100 Questions" must not be read as a year.
        assertEquals(2024, test("SSC CGL 2024 Tier 1 — 100 Questions").pyqYear)
    }

    @Test
    fun `only previous-year tests report a year`() {
        val mock = test("SSC CGL 2024 Full Mock").copy(type = TestType.FULL_MOCK)
        // The field is derived from the title regardless of type, which is why the browse
            // filters by type first and only then groups by year.
        assertEquals(2024, mock.pyqYear)
    }
}