package app.shutterspeedlabs.prayasnow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The English and Hindi string resources must stay in lockstep.
 *
 * A key added to `values/` but not `values-hi/` is a string that silently renders in English
 * for Hindi students — the kind of gap that is invisible in review and only shows up in the
 * hands of a user. This test is the gate: it fails on any key present in one file and not the
 * other, and on a count mismatch, so the two cannot drift.
 *
 * Reads the XML directly rather than through the Android resource system, because the point is
 * the source files, not the merged output — and because this runs as a plain JVM test with no
 * device.
 */
class StringResourceParityTest {

    private val enFile = File("src/main/res/values/strings.xml")
    private val hiFile = File("src/main/res/values-hi/strings.xml")

    /** Every `<string name="...">` key, ignoring `translatable="false"` entries. */
    private fun keys(file: File): Map<String, Boolean> {
        val text = file.readText()
        val result = LinkedHashMap<String, Boolean>()
        val pattern = Regex("<string\\s+name=\"([^\"]+)\"([^>]*)>")
        for (match in pattern.findAll(text)) {
            val name = match.groupValues[1]
            val attrs = match.groupValues[2]
            // translatable="false" is deliberately not localised (brand names, units).
            result[name] = !attrs.contains("translatable=\"false\"")
        }
        return result
    }

    @Test
    fun `both files exist where the test expects them`() {
        assertTrue("missing ${enFile.path}", enFile.isFile)
        assertTrue("missing ${hiFile.path}", hiFile.isFile)
    }

    @Test
    fun `every translatable string exists in both languages`() {
        val en = keys(enFile).filterValues { it }.keys
        val hi = keys(hiFile).filterValues { it }.keys
        val missingInHi = (en - hi).sorted()
        val missingInEn = (hi - en).sorted()
        assertTrue(
            "strings present in values/ but missing from values-hi/: $missingInHi",
            missingInHi.isEmpty()
        )
        assertTrue(
            "strings present in values-hi/ but missing from values/: $missingInEn",
            missingInEn.isEmpty()
        )
    }

    @Test
    fun `both files declare the same number of strings`() {
        val en = keys(enFile).size
        val hi = keys(hiFile).size
        assertEquals(
            "values/ and values-hi/ must declare the same number of strings",
            en,
            hi
        )
    }

    @Test
    fun `no string is declared twice in either file`() {
        // A duplicate key silently shadows the first, so the translator's edit appears to do
        // nothing. The regex-based count above would not catch it.
        for (file in listOf(enFile, hiFile)) {
            val names = Regex("<string\\s+name=\"([^\"]+)\"").findAll(file.readText())
                .map { it.groupValues[1] }
                .toList()
            val duplicates = names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            assertTrue("duplicate string keys in ${file.name}: $duplicates", duplicates.isEmpty())
        }
    }
}