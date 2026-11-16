package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class ExamDetailUiState(
    val loading: Boolean = true,
    val exam: Exam? = null,
    val tests: List<Test> = emptyList(),
    val bestPercentByTest: Map<String, Int> = emptyMap(),
    val attemptsByTest: Map<String, Int> = emptyMap()
)

@HiltViewModel
class ExamDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    authRepository: AuthRepository,
    contentRepository: ContentRepository,
    attemptRepository: AttemptRepository
) : ViewModel() {

    val examId: String = savedStateHandle["examId"] ?: ""
    private val uid = authRepository.currentUserId
    private val attempts: Flow<List<Attempt>> =
        if (uid == null) flowOf(emptyList()) else attemptRepository.attemptsForExam(uid, examId)

    val uiState: StateFlow<ExamDetailUiState> = combine(
        contentRepository.examFlow(examId),
        contentRepository.testsForExam(examId),
        attempts
    ) { exam, tests, attempts ->
        ExamDetailUiState(
            loading = false,
            exam = exam,
            tests = tests,
            bestPercentByTest = attempts
                .groupBy { it.testId }
                .mapValues { (_, rows) -> rows.maxOf { it.percent } },
            attemptsByTest = attempts.groupingBy { it.testId }.eachCount()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ExamDetailUiState()
    )
}
