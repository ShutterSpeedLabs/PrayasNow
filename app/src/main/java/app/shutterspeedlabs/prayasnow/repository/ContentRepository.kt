package app.shutterspeedlabs.prayasnow.repository

import android.content.Context
import androidx.room.withTransaction
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.CachedDownload
import app.shutterspeedlabs.prayasnow.data.ContentPack
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.Question
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestSection
import app.shutterspeedlabs.prayasnow.data.parseContentPack
import app.shutterspeedlabs.prayasnow.data.toCache
import app.shutterspeedlabs.prayasnow.data.toExamOrNull
import app.shutterspeedlabs.prayasnow.data.toModel
import app.shutterspeedlabs.prayasnow.data.toQuestionOrNull
import app.shutterspeedlabs.prayasnow.data.toTestOrNull
import app.shutterspeedlabs.prayasnow.data.toWire
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Reads and writes the content catalogue: exams, tests and questions.
 *
 * Reads are Room-first and reactive, so every browse screen works offline and updates
 * when a sync lands. Firestore is authoritative when reachable. Questions are fetched
 * lazily per test instead of downloading the whole bank on every launch.
 */
@Singleton
class ContentRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val database: AppDatabase,
    private val network: NetworkState,
    @ApplicationContext private val context: Context
) {
    private val dao get() = database.contentDao()
    private val examsCollection get() = firestore.collection("exams")
    private val testsCollection get() = firestore.collection("tests")
    private val questionsCollection get() = firestore.collection("questions")

    val exams: Flow<List<Exam>> = dao.examsFlow().map { rows -> rows.map { it.toModel() } }
    val allExams: Flow<List<Exam>> = dao.examsAdminFlow().map { rows -> rows.map { it.toModel() } }
    val publishedTests: Flow<List<Test>> =
        dao.publishedTestsFlow().map { rows -> rows.map { it.toModel() } }

    fun testsForExam(examId: String): Flow<List<Test>> =
        dao.testsForExamFlow(examId).map { rows -> rows.map { it.toModel() } }

    fun adminTestsForExam(examId: String): Flow<List<Test>> =
        dao.testsForExamAdminFlow(examId).map { rows -> rows.map { it.toModel() } }

    fun examFlow(examId: String): Flow<Exam?> = dao.examsAdminFlow().map { rows ->
        rows.firstOrNull { it.id == examId }?.toModel()
    }

    // ==================== OFFLINE DOWNLOADS ====================

    val downloads: Flow<Set<String>> =
        database.downloadDao().downloadsFlow().map { rows -> rows.map { it.testId }.toSet() }

    /**
     * Pulls a test's questions into the mirror and marks it downloaded.
     *
     * `questions(testId)` already fetches from Firestore when online and caches the result,
     * so this is what turns "happens to be cached" into "deliberately available offline".
     */
    suspend fun downloadTest(testId: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val test = dao.test(testId) ?: throw ContentException("This test is no longer available.")
            val questions = questions(testId)
            if (questions.isEmpty()) {
                throw ContentException("This test has no questions to download.")
            }
            database.downloadDao().upsert(
                CachedDownload(
                    testId = testId,
                    examId = test.examId,
                    questionCount = questions.size,
                    downloadedAtMs = System.currentTimeMillis()
                )
            )
            questions.size
        }
    }

    suspend fun removeDownload(testId: String) = withContext(Dispatchers.IO) {
        database.downloadDao().delete(testId)
    }

    suspend fun exam(examId: String): Exam? = withContext(Dispatchers.IO) {
        dao.exam(examId)?.toModel()
    }

    suspend fun test(testId: String): Test? = withContext(Dispatchers.IO) {
        dao.test(testId)?.toModel()
    }

    /** Active questions for a test, newest Firestore copy when reachable, cache otherwise. */
    suspend fun questions(testId: String): List<Question> = withContext(Dispatchers.IO) {
        val cached = dao.questionsForTest(testId).map { it.toModel() }
        val fresh = network.remoteIfOnline {
            questionsCollection.whereEqualTo("testId", testId).get().await()
                .documents
                .mapNotNull { it.toQuestionOrNull() }
                .filter { it.isActive }
                // Chapter first, then question order inside the chapter. Every chapter
                // restarts at orderIndex 1, so sorting by orderIndex alone would place
                // all 15 chapters' first question next to each other.
                .sortedWith(compareBy({ it.sectionId }, { it.orderIndex }))
        }

        if (fresh != null && fresh.isNotEmpty()) {
            database.withTransaction {
                dao.deleteQuestionsForTest(testId)
                dao.upsertQuestions(fresh.map { it.toCache() })
            }
            return@withContext fresh
        }
        // An empty remote result is normal for bundled content that has not been
        // published; keep the local copy rather than emptying the test.
        cached
    }

    suspend fun question(questionId: String): Question? = withContext(Dispatchers.IO) {
        dao.question(questionId)?.toModel()
    }

    /**
     * Every active question in the offline mirror. Used by the weak-topic practice builder,
     * which needs the whole bank to pick a set from; the bank is already cached locally, so
     * this is a local read and works offline.
     */
    suspend fun allQuestions(): List<Question> = withContext(Dispatchers.IO) {
        dao.allActiveQuestions().map { it.toModel() }
    }

    /** Loads the bundled bank once so a fresh install has something to practise. */
    suspend fun seedIfEmpty(): Boolean = withContext(Dispatchers.IO) {
        if (dao.examCount() > 0) return@withContext false
        val pack = runCatching { readSamplePacks().merge() }.getOrNull()
            ?: return@withContext false
        database.withTransaction {
            dao.upsertExams(pack.exams.map { it.toCache() })
            dao.upsertTests(pack.tests.map { it.toCache() })
            dao.upsertQuestions(pack.questions.map { it.toCache() })
        }
        true
    }

    /**
     * Replaces the local catalogue with Firestore's, if Firestore has any exams.
     * Returns false when the catalogue could not be read or is empty, in which case
     * bundled content stays available.
     */
    suspend fun syncCatalogue(): Boolean = withContext(Dispatchers.IO) {
        val remoteExams = network.remoteIfOnline {
            examsCollection.get().await().documents.mapNotNull { it.toExamOrNull() }
        } ?: return@withContext false
        if (remoteExams.isEmpty()) return@withContext false
        val remoteTests = network.remoteIfOnline {
            testsCollection.get().await().documents.mapNotNull { it.toTestOrNull() }
        } ?: return@withContext false
        // An empty test list is not a catalogue to adopt: clearing the mirror here
        // would leave the app test-less until content is republished. Bundled or
        // previously synced content stays until real tests arrive.
        if (remoteTests.isEmpty()) return@withContext false

        database.withTransaction {
            // Question caches for tests that no longer exist remotely would otherwise
            // stay on disk forever; in-test caches for remote tests are refreshed lazily.
            val remoteTestIds = remoteTests.map { it.id }.toSet()
            dao.allTests()
                .map { it.id }
                .filterNot { it in remoteTestIds }
                .forEach { dao.deleteQuestionsForTest(it) }
            dao.clearTests()
            dao.clearExams()
            dao.upsertExams(remoteExams.map { it.toCache() })
            if (remoteTests.isNotEmpty()) dao.upsertTests(remoteTests.map { it.toCache() })
        }
        true
    }

    // ==================== ADMIN ====================

    suspend fun publishStarterContent(): Result<ContentPack> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            val pack = readSamplePacks().merge()
            publishPack(pack)
            syncCatalogue()
            pack
        }
    }

    /** Imports a validated pack into Firestore, then mirrors it locally. */
    suspend fun importContent(json: String): Result<ContentPack> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            val parsed = parseContentPack(json)
            val pack = parsed.pack
                ?: throw ContentException(parsed.errors.take(8).joinToString("\n"))
            publishPack(pack)
            database.withTransaction {
                dao.upsertExams(pack.exams.map { it.toCache() })
                dao.upsertTests(pack.tests.map { it.toCache() })
                pack.tests.forEach { test ->
                    dao.deleteQuestionsForTest(test.id)
                    dao.upsertQuestions(
                        pack.questions.filter { it.testId == test.id }.map { it.toCache() }
                    )
                }
            }
            pack
        }
    }

    suspend fun saveExam(exam: Exam): Result<Exam> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            require(exam.id.isNotBlank()) { "Exam id is missing." }
            remoteCall { examsCollection.document(exam.id).set(exam.toWire()).await() }
            dao.upsertExams(listOf(exam.toCache()))
            exam
        }
    }

    suspend fun deleteExam(examId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            val batch = firestore.batch()
            // set+merge, not update: a document that exists in the mirror but not
            // remotely (seeded locally, never published) must deactivate locally instead
            // of failing the whole batch on a missing document.
            batch.set(
                examsCollection.document(examId),
                mapOf("isActive" to false),
                SetOptions.merge()
            )
            val tests = dao.testsForExamOnce(examId)
            tests.forEach {
                batch.set(
                    testsCollection.document(it.id),
                    mapOf("isActive" to false),
                    SetOptions.merge()
                )
            }
            remoteCall { batch.commit().await() }
            dao.exam(examId)?.let { dao.upsertExams(listOf(it.copy(isActive = false))) }
            dao.upsertTests(tests.map { it.copy(isActive = false) })
        }
    }

    suspend fun saveTest(test: Test): Result<Test> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            require(test.id.isNotBlank()) { "Test id is missing." }
            require(test.examId.isNotBlank()) { "Choose an exam for this test." }
            remoteCall { testsCollection.document(test.id).set(test.toWire()).await() }
            dao.upsertTests(listOf(test.toCache()))
            test
        }
    }

    suspend fun deleteTest(testId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            remoteCall {
                testsCollection.document(testId)
                    .set(mapOf("isActive" to false), SetOptions.merge())
                    .await()
            }
            dao.test(testId)?.let { dao.upsertTests(listOf(it.copy(isActive = false))) }
            Unit
        }
    }

    suspend fun saveQuestion(question: Question): Result<Question> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            require(question.id.isNotBlank()) { "Question id is missing." }
            require(question.testId.isNotBlank()) { "Choose a test for this question." }
            require(question.isTakeable) { "Mark one of at least two options as correct." }
            val orderIndex = if (question.orderIndex >= 0) question.orderIndex
            else dao.maxQuestionOrder(question.testId) + 1
            val saved = question.copy(orderIndex = orderIndex)
            remoteCall { questionsCollection.document(saved.id).set(saved.toWire()).await() }
            dao.upsertQuestions(listOf(saved.toCache()))
            refreshTestAggregates(saved.testId)
            saved
        }
    }

    suspend fun deleteQuestion(question: Question): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            remoteCall {
                questionsCollection.document(question.id)
                    .set(mapOf("isActive" to false), SetOptions.merge())
                    .await()
            }
            dao.question(question.id)?.let {
                dao.upsertQuestions(listOf(it.copy(isActive = false)))
            }
            refreshTestAggregates(question.testId)
        }
    }

    /** Admin writes must not park for ten seconds on a dead network. */
    private fun requireOnline() {
        if (!network.isOnline) {
            throw ContentException("You are offline. Reconnect to publish changes.")
        }
    }

    private suspend fun refreshTestAggregates(testId: String) {
        val count = dao.activeQuestionCount(testId)
        val points = dao.activePointsTotal(testId)
        dao.updateTestAggregates(testId, count, points)
        runCatching {
            remoteCall {
                testsCollection.document(testId)
                    .update(mapOf("questionCount" to count, "maxMarks" to points))
                    .await()
            }
        }
    }

    /**
     * Writes one pack in batches of 400 (Firestore's limit is 500). Exam and test ids
     * are stable, so importing the same file twice updates rather than duplicates.
     */
    private suspend fun publishPack(pack: ContentPack) {
        val writes = buildList {
            pack.exams.forEach {
                add(ContentWrite(examsCollection, it.id, it.toWire()))
            }
            pack.tests.forEach {
                add(ContentWrite(testsCollection, it.id, it.toWire()))
            }
            pack.questions.forEach {
                add(ContentWrite(questionsCollection, it.id, it.toWire()))
            }
        }
        writes.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { write ->
                batch.set(write.collection.document(write.id), write.data)
            }
            remoteCall { batch.commit().await() }
        }
    }

    private data class ContentWrite(
        val collection: com.google.firebase.firestore.CollectionReference,
        val id: String,
        val data: Any
    )

    private fun readSamplePacks(): List<ContentPack> = SAMPLE_ASSETS.map { asset ->
        val json = context.assets.open(asset).bufferedReader().use { it.readText() }
        val parsed = parseContentPack(json)
        parsed.pack ?: throw ContentException(
            "$asset:\n" + parsed.errors.joinToString("\n")
        )
    }

    private fun List<ContentPack>.merge(): ContentPack = ContentPack(
        exams = flatMap { it.exams },
        tests = flatMap { it.tests },
        questions = flatMap { it.questions }
    )

    private companion object {
        val SAMPLE_ASSETS = listOf(
            "sample_content_school.json",
            "sample_content_competitive.json",
            "current_affairs_2026.json"
        )
        const val BATCH_LIMIT = 400
    }
}

class ContentException(message: String) : Exception(message)

/** Default single-section builder used by the admin test form. */
fun defaultSection(testId: String, name: String): TestSection =
    TestSection(id = "$testId-s1", name = name.ifBlank { "General" })
