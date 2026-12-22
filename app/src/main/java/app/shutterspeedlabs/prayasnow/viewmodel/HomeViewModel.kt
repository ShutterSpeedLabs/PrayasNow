package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.data.TestType
import app.shutterspeedlabs.prayasnow.data.UserStats
import app.shutterspeedlabs.prayasnow.data.mistakeNotebook
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.CatalogueSyncRepository
import app.shutterspeedlabs.prayasnow.repository.SearchRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContinueTest(
    val testId: String,
    val testTitle: String,
    val mode: TestMode,
    val answered: Int,
    val total: Int
)

data class HomeUiState(
    val loading: Boolean = true,
    val exams: List<Exam> = emptyList(),
    val tests: List<Test> = emptyList(),
    val dailyTest: Test? = null,
    val recommended: List<Test> = emptyList(),
    val recentAttempts: List<Attempt> = emptyList(),
    val stats: UserStats = UserStats(),
    val testCountByExam: Map<String, Int> = emptyMap(),
    val continueTest: ContinueTest? = null,
    /** Distinct questions answered wrong, for the "mistakes to revise" card. */
    val mistakeCount: Int = 0
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val contentRepository: ContentRepository,
    attemptRepository: AttemptRepository,
    private val catalogueSyncRepository: CatalogueSyncRepository,
    private val searchRepository: SearchRepository
) : ViewModel() {

    private val uid = authRepository.currentUserId

    val uiState: StateFlow<HomeUiState> = if (uid == null) {
        MutableStateFlow(HomeUiState(loading = false))
    } else {
        combine(
            contentRepository.exams,
            contentRepository.publishedTests,
            attemptRepository.stats(uid),
            attemptRepository.attempts(uid),
            attemptRepository.latestActiveSession(uid)
        ) { exams, tests, stats, attempts, session ->
            val daily = tests.firstOrNull { it.type == TestType.DAILY_QUIZ }
                ?: tests.firstOrNull { it.type == TestType.PRACTICE }
                ?: tests.firstOrNull()
            val continueTest = session?.let { active ->
                // A session whose test has been deactivated or deleted must not produce
                // a "continue" card for a test that cannot be opened.
                val test = tests.firstOrNull { it.id == active.testId } ?: return@let null
                ContinueTest(
                    testId = active.testId,
                    testTitle = test.title,
                    mode = active.mode,
                    answered = active.answeredCount,
                    total = test.questionCount
                )
            }
            HomeUiState(
                loading = false,
                exams = exams,
                tests = tests,
                dailyTest = daily,
                recommended = tests.filter { it.id != daily?.id }.take(4),
                recentAttempts = attempts.take(3),
                stats = stats,
                testCountByExam = tests.groupingBy { it.examId }.eachCount(),
                continueTest = continueTest,
                mistakeCount = mistakeNotebook(attempts).size
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            HomeUiState()
        )
    }

    init {
        if (uid != null) {
            viewModelScope.launch {
                contentRepository.seedIfEmpty()
                // A cold start used to re-read the whole catalogue from Firestore on every
                // launch; the persisted timestamp keeps that to at most once per window.
                if (catalogueSyncRepository.isStale()) {
                    refreshCatalogue()
                }
                attemptRepository.refresh(uid)
            }
        }
    }

    /**
     * Force-syncs the catalogue from the website API, bypassing the staleness gate
     * (pull-to-refresh), then rebuilds the search index over the settled catalogue.
     * Rebuilding before the sync indexed the old catalogue and then again immediately
     * after, which meant two full table scans per cold start — 148k rows at full PYQ scale.
     */
    suspend fun refreshCatalogue() {
        if (contentRepository.syncCatalogue()) {
            catalogueSyncRepository.markSynced()
        }
        searchRepository.rebuildIndex()
    }
}
