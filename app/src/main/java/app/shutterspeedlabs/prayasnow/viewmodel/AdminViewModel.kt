package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.Question
import app.shutterspeedlabs.prayasnow.data.QuestionReport
import app.shutterspeedlabs.prayasnow.data.ReportStatus
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import app.shutterspeedlabs.prayasnow.repository.ReportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminUiState(
    val checkingAccess: Boolean = true,
    val isAdmin: Boolean = false,
    val exams: List<Exam> = emptyList(),
    val selectedExamId: String? = null,
    val tests: List<Test> = emptyList(),
    val selectedTest: Test? = null,
    val questions: List<Question> = emptyList(),
    val reports: List<QuestionReport> = emptyList(),
    val reportsLoading: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val importErrors: List<String> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AdminViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val contentRepository: ContentRepository,
    private val reportRepository: ReportRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    private val selectedExamId = MutableStateFlow<String?>(null)
    private val selectedTestId = MutableStateFlow<String?>(null)
    private val uid = authRepository.currentUserId

    init {
        viewModelScope.launch {
            val admin = uid?.let { authRepository.isAdmin(it) } == true
            _uiState.update { it.copy(checkingAccess = false, isAdmin = admin) }
            if (!admin) return@launch
            loadReports()
            contentRepository.allExams.collect { exams ->
                _uiState.update { it.copy(exams = exams) }
            }
        }
        viewModelScope.launch {
            selectedExamId.flatMapLatest { examId ->
                if (examId == null) flowOf(emptyList()) else contentRepository.adminTestsForExam(examId)
            }.collect { tests ->
                _uiState.update { state ->
                    state.copy(
                        tests = tests,
                        selectedTest = state.selectedTest?.let { current ->
                            tests.firstOrNull { it.id == current.id }
                        }
                    )
                }
            }
        }
    }

    /**
     * Pulls the pending queue. Reports are not mirrored in Room: the queue is an admin
     * surface that only exists while connected, and a stale offline list of things to fix
     * would invite an admin to act on reports that were already closed elsewhere.
     */
    fun loadReports() {
        viewModelScope.launch {
            _uiState.update { it.copy(reportsLoading = true) }
            // pending() throws on failure (remoteCall); an empty queue and a failed
            // load must not look identical to the admin.
            runCatching { reportRepository.pending() }
                .onSuccess { loaded ->
                    _uiState.update { it.copy(reports = loaded, reportsLoading = false) }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            reports = emptyList(),
                            reportsLoading = false,
                            error = "Could not load the report queue. Check your connection and try again."
                        )
                    }
                }
        }
    }

    fun resolveReport(reportId: String) = closeReport(reportId, ReportStatus.RESOLVED)

    fun dismissReport(reportId: String) = closeReport(reportId, ReportStatus.DISMISSED)

    private fun closeReport(reportId: String, status: ReportStatus) {
        val admin = uid ?: return
        viewModelScope.launch {
            val outcome = reportRepository.setStatus(reportId, status, admin)
            if (outcome.isFailure) {
                _uiState.update { it.copy(error = "Could not update the report.") }
            }
            loadReports()
        }
    }

    fun selectExam(examId: String) {
        if (_uiState.value.selectedExamId == examId) return
        selectedExamId.value = examId
        selectedTestId.value = null
        _uiState.update {
            it.copy(selectedExamId = examId, selectedTest = null, questions = emptyList())
        }
    }

    fun selectTest(testId: String) {
        val test = _uiState.value.tests.firstOrNull { it.id == testId } ?: return
        selectedTestId.value = testId
        _uiState.update { it.copy(selectedTest = test, questions = emptyList()) }
        loadQuestions(testId)
    }

    fun saveExam(exam: Exam) = runAction(
        success = "Exam saved.",
        action = { contentRepository.saveExam(exam).getOrThrow() }
    )

    fun deactivateExam(exam: Exam) = runAction(
        success = "Exam deactivated.",
        action = {
            contentRepository.deleteExam(exam.id).getOrThrow()
            if (_uiState.value.selectedExamId == exam.id) {
                selectedExamId.value = null
                selectedTestId.value = null
                _uiState.update {
                    it.copy(selectedExamId = null, selectedTest = null, questions = emptyList())
                }
            }
        }
    )

    fun saveTest(test: Test) = runAction(
        success = "Test saved.",
        action = {
            contentRepository.saveTest(test).getOrThrow()
            selectedExamId.value = test.examId
            selectedTestId.value = test.id
            _uiState.update {
                it.copy(selectedExamId = test.examId, selectedTest = test)
            }
            loadQuestions(test.id)
        }
    )

    fun deactivateTest(test: Test) = runAction(
        success = "Test deactivated.",
        action = {
            contentRepository.deleteTest(test.id).getOrThrow()
            if (_uiState.value.selectedTest?.id == test.id) {
                selectedTestId.value = null
                _uiState.update { it.copy(selectedTest = null, questions = emptyList()) }
            }
        }
    )

    fun saveQuestion(question: Question) = runAction(
        success = "Question saved.",
        action = {
            contentRepository.saveQuestion(question).getOrThrow()
            loadQuestions(question.testId)
        }
    )

    fun deactivateQuestion(question: Question) = runAction(
        success = "Question removed.",
        action = {
            contentRepository.deleteQuestion(question).getOrThrow()
            loadQuestions(question.testId)
        }
    )

    fun importJson(json: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(busy = true, error = null, message = null, importErrors = emptyList())
            }
            contentRepository.importContent(json)
                .onSuccess { pack ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            message = "Imported ${pack.exams.size} exams, " +
                                "${pack.tests.size} tests and ${pack.questions.size} questions."
                        )
                    }
                }
                .onFailure { failure ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            importErrors = failure.message?.lines()?.filter { line ->
                                line.isNotBlank()
                            }.orEmpty(),
                            error = "Import failed. Fix the problems below and try again."
                        )
                    }
                }
        }
    }

    fun publishStarterContent() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(busy = true, error = null, message = null, importErrors = emptyList())
            }
            contentRepository.publishStarterContent()
                .onSuccess { pack ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            message = "Published ${pack.exams.size} exams, " +
                                "${pack.tests.size} tests and ${pack.questions.size} questions."
                        )
                    }
                }
                .onFailure { failure ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            error = failure.message ?: "Could not publish starter content."
                        )
                    }
                }
        }
    }

    fun clearMessages() = _uiState.update {
        it.copy(message = null, error = null, importErrors = emptyList())
    }

    private fun loadQuestions(testId: String) {
        viewModelScope.launch {
            val questions = contentRepository.questions(testId)
                .filter { it.isActive }
                .sortedBy { it.orderIndex }
            if (selectedTestId.value == testId) {
                _uiState.update { it.copy(questions = questions) }
            }
        }
    }

    private fun runAction(success: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, error = null, message = null) }
            runCatching { action() }
                .onSuccess {
                    _uiState.update { it.copy(busy = false, message = success) }
                }
                .onFailure { failure ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            error = failure.message ?: "Something went wrong. Try again."
                        )
                    }
                }
        }
    }
}
