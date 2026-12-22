package app.shutterspeedlabs.prayasnow.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Full-text index over the offline question mirror.
 *
 * FTS4 rather than a `LIKE` scan: it is a real inverted index, so search stays fast as the
 * bank grows, and it is rebuilt locally from Room rather than fetched. That is the point —
 * search that works with no connection, which is the one thing the big platforms cannot offer
 * without a round trip.
 *
 * The table is a *denormalised* copy of `cached_questions` (it carries the exam name rather
 * than a join), because the index is rebuilt whenever the catalogue changes and a join at
 * query time would make the search depend on tables that can be out of sync.
 */
@Fts4
@Entity(tableName = "question_fts")
data class QuestionFts(
    val questionId: String,
    val text: String,
    val topic: String,
    val sectionName: String,
    val examId: String,
    val examName: String
)

@Dao
interface QuestionFtsDao {
    @Query("SELECT * FROM question_fts WHERE question_fts MATCH :query")
    suspend fun match(query: String): List<QuestionFts>

    @Query("SELECT COUNT(*) FROM question_fts")
    suspend fun count(): Int

    /** Reactive count, so the UI tracks an index rebuild instead of a stale one-shot read. */
    @Query("SELECT COUNT(*) FROM question_fts")
    fun countFlow(): Flow<Int>

    @Query("DELETE FROM question_fts")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<QuestionFts>)
}

/**
 * True when a character belongs in a search term.
 *
 * `Character.isLetterOrDigit` is not enough for Devanagari: the virama (U+094D) that forms
 * conjuncts like प्र versus र is a *combining mark*, not a letter, so filtering on
 * isLetterOrDigit would silently rewrite a Hindi search term. The Unicode combining-mark
 * categories are therefore allowed through, which covers vowel signs and conjuncts across
 * scripts rather than Devanagari alone.
 */
private fun Char.isSearchTermChar(): Boolean {
    val type = Character.getType(this).toInt()
    return Character.isLetterOrDigit(this) ||
        type == Character.COMBINING_SPACING_MARK.toInt() ||
        type == Character.NON_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt()
}

/**
 * Turns a user's search box text into a safe FTS4 MATCH expression.
 *
 * FTS4 syntax treats `"`, `*`, `-`, `(`, `)` and `AND`/`OR`/`NOT` as operators, so raw input
 * can raise a syntax error. Every character that is not a letter, digit or combining mark is
 * dropped, so the expression is only words and spaces — safe, and still useful for Hindi.
 *
 * Each word becomes a prefix term (`photosyn*`). In FTS4 the `AND`/`OR`/`NOT` operators must
 * *not* be followed by `*`, so a capitalised word that happens to spell an operator is
 * harmless as a prefix term rather than being read as one.
 */
internal fun toFtsQuery(raw: String): String? {
    val words = raw.trim()
        .filter { it.isSearchTermChar() || it.isWhitespace() }
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    if (words.isEmpty()) return null
    return words.joinToString(" ") { "$it*" }
}