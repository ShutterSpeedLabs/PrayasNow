package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The FTS4 MATCH expression builder.
 *
 * FTS4 treats quotes, stars, dashes and boolean words as operators, so raw input can raise a
 * syntax error and take the search screen down with it. These cases pin the sanitising rules.
 */
class FtsQueryTest {

    @Test
    fun `a plain word becomes a prefix term`() {
        assertEquals("photosyn*", toFtsQuery("photosyn"))
    }

    @Test
    fun `multiple words become a prefix term each, joined by a space`() {
        // A space in an FTS4 MATCH expression is an implicit AND, so this finds both.
        assertEquals("photosyn* light*", toFtsQuery("photosyn light"))
    }

    @Test
    fun `operator characters are dropped rather than passed through`() {
        // Unbalanced quotes would be an FTS4 syntax error.
        assertEquals("photosyn*", toFtsQuery("\"photosyn"))
        assertEquals("photosyn*", toFtsQuery("photosyn*"))
        assertEquals("photosyn*", toFtsQuery("photosyn-"))
        assertEquals("photosyn*", toFtsQuery("(photosyn)"))
    }

    @Test
    fun `boolean operator words are preserved rather than interpreted`() {
        // AND/OR/NOT are FTS4 operators only when they are *not* followed by `*`; as prefix
        // terms they are ordinary words, so the query stays what the student typed.
        assertEquals("AND* OR* NOT*", toFtsQuery("AND OR NOT"))
    }

    @Test
    fun `a bare operator cannot be smuggled in`() {
        // Unquoted AND is an operator; after prefixing it is a term. This pins that the
        // sanitizer never emits a bare boolean operator that FTS4 would act on.
        val query = toFtsQuery("AND")
        assertEquals("AND*", query)
    }

    @Test
    fun `punctuation-only input yields nothing`() {
        assertNull(toFtsQuery("!!!"))
        assertNull(toFtsQuery("---"))
        assertNull(toFtsQuery("\"\""))
        assertNull(toFtsQuery(""))
        assertNull(toFtsQuery("   "))
    }

    @Test
    fun `surrounding and repeated whitespace is collapsed`() {
        assertEquals("light* shadow*", toFtsQuery("  light   shadow  "))
    }

    @Test
    fun `devanagari conjuncts survive the sanitiser`() {
        // The virama is a combining mark, not a letter: dropping it would rewrite प्र
        // into र and break Hindi search. The whole term must survive intact.
        assertEquals("प्रकाश*", toFtsQuery("प्रकाश"))
    }

    @Test
    fun `digits survive, since years and class numbers are searchable`() {
        assertEquals("class* 10*", toFtsQuery("class 10"))
    }
}