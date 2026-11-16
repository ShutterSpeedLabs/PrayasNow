package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test as JUnitTest

class OfflineJsonDecodeTest {

    @JUnitTest
    fun `a blank or corrupt session payload decodes to null`() {
        assertNull(OfflineJson.decodeSession(""))
        assertNull(OfflineJson.decodeSession("null"))
        assertNull(OfflineJson.decodeSession("not json at all"))
    }

    @JUnitTest
    fun `a valid session payload round-trips`() {
        val session = TestSession(
            testId = "t1",
            examId = "e1",
            mode = TestMode.EXAM,
            responses = mapOf("q1" to QuestionResponse("q1", 1, updatedAtMs = 5L)),
            startedAtMs = 1L,
            updatedAtMs = 2L,
            remainingSeconds = 60
        )
        assertEquals(session, OfflineJson.decodeSession(OfflineJson.encodeSession(session)))
    }

    @JUnitTest
    fun `corrupt section and string lists decode to empty`() {
        assertEquals(emptyList<TestSection>(), OfflineJson.decodeSections("nope"))
        assertEquals(emptyList<String>(), OfflineJson.decodeStrings("[1,"))
    }
}
