package app.shutterspeedlabs.prayasnow.repository

import android.content.Context
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.CachedQuestion
import app.shutterspeedlabs.prayasnow.data.QuestionFts
import app.shutterspeedlabs.prayasnow.data.toFtsQuery

/**
 * Offline full-text search over the question mirror.
 *
 * The index is rebuilt from Room whenever the catalogue changes, so search is a local read and
 * works with no connection. That is the differentiator: a search that only works online is a
 * round trip, and this one is not.
 */
@Singleton
class SearchRepository @Inject constructor(
    private val database: AppDatabase
) {
    private val fts get() = database.questionFtsDao()
    private val content get() = database.contentDao()

    /** How many questions the index can search, so the UI can say what it is searching. */
    suspend fun indexedCount(): Int = fts.count()

    /**
     * The indexed count as a flow. The index is rebuilt asynchronously after a catalogue
     * sync, so a one-shot read at screen entry can snapshot 0 and never recover; the UI
     * must observe rebuilds (and re-run a pending query) instead.
     */
    fun indexedCountFlow(): Flow<Int> = fts.countFlow()

    /** The exam names, for showing where a result came from. */
    suspend fun examName(examId: String): String? =
        content.exam(examId)?.name

    /**
     * Runs a search and returns the matching questions with their exam name.
     *
     * Returns an empty list when the query cannot be expressed (punctuation-only input), which
     * the UI shows as "type something to search" rather than an error.
     */
    suspend fun search(rawQuery: String): List<SearchResult> = withContext(Dispatchers.IO) {
        val match = toFtsQuery(rawQuery) ?: return@withContext emptyList()
        val hits = fts.match(match).take(MAX_RESULTS)
        if (hits.isEmpty()) return@withContext emptyList()

        val questions = content.allActiveQuestions().associateBy { it.id }
        val names = HashMap<String, String>()
        hits.mapNotNull { hit -> questions[hit.questionId]?.let { hit to it } }
            .map { (hit, row) ->
                val exam = names.getOrPut(row.examId) {
                    content.exam(row.examId)?.name.orEmpty()
                }
                SearchResult(
                    questionId = hit.questionId,
                    examId = row.examId,
                    examName = exam,
                    testId = row.testId,
                    text = row.text,
                    topic = row.topic,
                    sectionName = row.sectionName
                )
            }
    }

    /**
     * Rebuilds the index from the question mirror.
     *
     * Called after a catalogue sync and after a download, so a newly available test is
     * searchable immediately. Cheap: it is a delete plus one insert per cached question.
     */
    suspend fun rebuildIndex() = withContext(Dispatchers.IO) {
        val questions: List<CachedQuestion> = content.allActiveQuestions()
        if (questions.isEmpty()) return@withContext
        val names = HashMap<String, String>()
        val rows = questions.map { row ->
            val examName = names.getOrPut(row.examId) {
                content.exam(row.examId)?.name.orEmpty()
            }
            QuestionFts(
                questionId = row.id,
                text = row.text,
                topic = row.topic,
                sectionName = row.sectionName,
                examId = row.examId,
                examName = examName
            )
        }
        fts.clear()
        fts.insertAll(rows)
    }

    private companion object {
        const val MAX_RESULTS = 50
    }
}

/** One search hit. */
data class SearchResult(
    val questionId: String,
    val examId: String,
    val examName: String,
    val testId: String,
    val text: String,
    val topic: String,
    val sectionName: String
)