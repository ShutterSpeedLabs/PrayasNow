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
import app.shutterspeedlabs.prayasnow.data.fromJsonMap
import app.shutterspeedlabs.prayasnow.data.parseContentPack
import app.shutterspeedlabs.prayasnow.data.toCache
import app.shutterspeedlabs.prayasnow.data.toExamOrNull
import app.shutterspeedlabs.prayasnow.data.toModel
import app.shutterspeedlabs.prayasnow.data.toQuestionOrNull
import app.shutterspeedlabs.prayasnow.data.toTestOrNull
import app.shutterspeedlabs.prayasnow.data.toWire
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
 * when a sync lands. The website API is authoritative when reachable. Questions are
 * fetched lazily per test instead of downloading the whole bank on every launch.
 *
 * Firebase Auth is still the identity provider; ApiService sends the Firebase ID token
 * on every request so the API isolates per-user data by firebase_uid. Content reads are
 * public (optional auth) on the API.
 */
@Singleton
class ContentRepository @Inject constructor(
    private val api: ApiService,
    private val database: AppDatabase,
    private val network: NetworkState,
    @ApplicationContext private val context: Context
) {
    private val dao get() = database.contentDao()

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
        api.removeDownload(testId)
    }

    suspend fun exam(examId: String): Exam? = withContext(Dispatchers.IO) {
        dao.exam(examId)?.toModel()
    }

    suspend fun test(testId: String): Test? = withContext(Dispatchers.IO) {
        dao.test(testId)?.toModel()
    }

    /** Active questions for a test, freshest API copy when reachable, cache otherwise. */
    suspend fun questions(testId: String): List<Question> = withContext(Dispatchers.IO) {
        val cached = dao.questionsForTest(testId).map { it.toModel() }
        val fresh = network.remoteIfOnline {
            val json = api.getQuestionsForTest(testId)
            if (json == null) null@runCatching else {
                val list = fromJsonMap(json)?.let { it["questions"] } as? List<*>
                list?.mapNotNull { (it as? Map<String, *>)?.toQuestionOrNull() }
                    ?.filter { it.isActive }
                    ?.sortedWith(compareBy({ it.sectionId }, { it.orderIndex }))
            }.orNull()
        }

        if (fresh != null && fresh.isNotEmpty()) {
            database.withTransaction {
                dao.deleteQuestionsForTest(testId)
                dao.upsertQuestions(fresh.map { it.toCache() })
            }
            return@withContext fresh
        }
        cached
    }

    suspend fun question(questionId: String): Question? = withContext(Dispatchers.IO) {
        dao.question(questionId)?.toModel()
    }

    /** Every active question in the offline mirror. Local read, works offline. */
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
     * Replaces the local catalogue with the API's, if the API has any exams.
     */
    suspend fun syncCatalogue(): Boolean = withContext(Dispatchers.IO) {
        val remoteExamsJson = network.remoteIfOnline { api.getExams() } ?: return@withContext false
        val remoteExams = fromJsonMap(remoteExamsJson)?.let { it["exams"] }
            ?.map { it.toString().toExamOrNull() }?.filterNotNull() ?: return@withContext false
        if (remoteExams.isEmpty()) return@withContext false

        val remoteTestsJson = network.remoteIfOnline {
            // fetch tests for each exam
            val all = mutableListOf<Test>()
            for (e in remoteExams) {
                val tj = api.getTestsForExam(e.id)
                val tests = fromJsonMap(tj)?.let { it["tests"] } as? List<*>
                    ?.mapNotNull { (it as? Map<String, *>)?.toTestOrNull() } ?: emptyList()
                all.addAll(tests)
            }
            all
        } ?: return@withContext false

        if (remoteTests.isEmpty()) return@withContext false

        database.withTransaction {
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
            val pack = readSamplePacks().merge()
            publishPack(pack)
            syncCatalogue()
            pack
        }
    }

    /** Imports a validated pack into the API, then mirrors it locally. */
    suspend fun importContent(json: String): Result<ContentPack> = withContext(Dispatchers.IO) {
        runCatching {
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
            require(exam.id.isNotBlank()) { "Exam id is missing." }
            val wire = exam.toWire()
            api.saveExam(wire as Map<*, *>)  // admin endpoint accepts raw map
            dao.upsertExams(listOf(exam.toCache()))
            exam
        }
    }

    suspend fun deleteExam(examId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            api.deleteExam(examId)
            dao.exam(examId)?.let { dao.upsertExams(listOf(it.copy(isActive = false))) }
            Unit
        }
    }

    suspend fun saveTest(test: Test): Result<Test> = withContext(Dispatchers.IO) {
        runCatching {
            require(test.id.isNotBlank()) { "Test id is missing." }
            require(test.examId.isNotBlank()) { "Choose an exam for this test." }
            val wire = test.toWire()
            api.saveTest(wire as Map<*, *>)
            dao.upsertTests(listOf(test.toCache()))
            test
        }
    }

    suspend fun deleteTest(testId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            api.deleteTest(testId)
            dao.test(testId)?.let { dao.upsertTests(listOf(it.copy(isActive = false))) }
            Unit
        }
    }

    suspend fun saveQuestion(question: Question): Result<Question> = withContext(Dispatchers.IO) {
        runCatching {
            require(question.id.isNotBlank()) { "Question id is missing." }
            require(question.testId.isNotBlank()) { "Choose a test for this question." }
            require(question.isTakeable) { "Mark one of at least two options as correct." }
            val orderIndex = if (question.orderIndex >= 0) question.orderIndex
            else dao.maxQuestionOrder(question.testId) + 1
            val saved = question.copy(orderIndex = orderIndex)
            api.saveQuestion(saved.toWire() as Map<*, *>)
            dao.upsertQuestions(listOf(saved.toCache()))
            refreshTestAggregates(saved.testId)
            saved
        }
    }

    suspend fun deleteQuestion(question: Question): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            api.deleteQuestion(question.id)
            dao.question(question.id)?.let {
                dao.upsertQuestions(listOf(it.copy(isActive = false)))
            }
            refreshTestAggregates(question.testId)
        }
    }

    private suspend fun refreshTestAggregates(testId: String) {
        val count = dao.activeQuestionCount(testId)
        val points = dao.activePointsTotal(testId)
        dao.updateTestAggregates(testId, count, points)
    }

    private suspend fun publishPack(pack: ContentPack) {
        pack.exams.forEach { exam ->
            network.remoteIfOnline {
                api.saveExam(exam.toWire() as Map<*, *>)
            }
        }
        pack.tests.forEach { test ->
            network.remoteIfOnline {
                api.saveTest(test.toWire() as Map<*, *>)
            }
        }
        pack.questions.forEach { question ->
            network.remoteIfOnline {
                api.saveQuestion(question.toWire() as Map<*, *>)
            }
        }
    }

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
    }
}

class ContentException(message: String) : Exception(message)

/** Default single-section builder used by the admin test form. */
fun defaultSection(testId: String, name: String): TestSection =
    TestSection(id = "$testId-s1", name = name.ifBlank { "General" })
