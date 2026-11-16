package app.shutterspeedlabs.prayasnow.viewmodel

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Question
import app.shutterspeedlabs.prayasnow.data.QuestionReport
import app.shutterspeedlabs.prayasnow.data.QuestionResponse
import app.shutterspeedlabs.prayasnow.data.ReportReason
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.data.TestSession
import app.shutterspeedlabs.prayasnow.data.createAttempt
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import app.shutterspeedlabs.prayasnow.repository.ReportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val testTitle: String = "",
    val examName: String = "",
    val mode: TestMode = TestMode.EXAM,
    val questions: List<Question> = emptyList(),
    val responses: Map<String, QuestionResponse> = emptyMap(),
    val currentIndex: Int = 0,
    val remainingSeconds: Int = 0,
    val timed: Boolean = false,
    val submitting: Boolean = false,
    val submittedAttemptId: String? = null,
    val submitError: String? = null,
    val reportSent: Boolean = false,
    val reportFailed: Boolean = false,
    val reportSending: Boolean = false,
    val practiceFeedback: Boolean = false
) {
    val currentQuestion: Question? get() = questions.getOrNull(currentIndex)
    val total: Int get() = questions.size
    val answeredCount: Int get() = responses.values.count { it.answered }
    val markedCount: Int get() = responses.values.count { it.markedForReview }
    val visitedCount: Int get() = responses.values.count { it.visited }
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val contentRepository: ContentRepository,
    private val attemptRepository: AttemptRepository,
    private val reportRepository: ReportRepository
) : ViewModel() {

    private val testId: String = savedStateHandle["testId"] ?: ""
    private val requestedMode: TestMode = TestMode.from(savedStateHandle.get<String>("mode"))
    private val restart: Boolean = savedStateHandle.get<String>("restart")?.toBoolean() == true

    /**
     * When set, the run is a topic practice built from this test's questions rather than the
     * whole paper. Used by the mistake notebook's "Practise" action, so a weak topic can be
     * drilled without authoring a separate test for it.
     */
    private val topic: String? = savedStateHandle.get<String>("topic")?.takeIf { it.isNotBlank() }

    /**
     * When set, the run is an adaptive practice built from this test's questions filtered to
     * one difficulty band. Used by the adaptive-practice entry point, so a student who has
     * mastered a level is handed the next one rather than the same paper again.
     */
    private val difficulty: String? =
        savedStateHandle.get<String>("difficulty")?.takeIf { it.isNotBlank() }

    /** True for either generated run: both are revision, not a ranked exam attempt. */
    private val isGenerated: Boolean get() = topic != null || difficulty != null
    private val uid = authRepository.currentUserId

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var test: Test? = null
    private var session: TestSession? = null
    private var ticker: Job? = null
    private var autoSubmitStarted = false
    private var lastTickPersistAt = 0L

    /**
     * Per-question stopwatch. [enteredAtElapsedMs] is a monotonic [SystemClock.elapsedRealtime]
     * reading for the question currently on screen, so the accumulated time cannot go
     * backwards when the device clock is corrected by NTP or moved by the user mid-test.
     */
    private var enteredAtElapsedMs = 0L
    private var pendingQuestionId: String? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val loadedTest = contentRepository.test(testId)
            val user = uid
            if (loadedTest == null || user == null) {
                _uiState.update {
                    it.copy(loading = false, error = "This test is no longer available.")
                }
                return@launch
            }
            val questions = contentRepository.questions(testId)
                .filter { it.isActive && it.isTakeable }
                // Chapter first, then question order inside the chapter.
                .sortedWith(compareBy({ it.sectionId }, { it.orderIndex }))
            if (questions.isEmpty()) {
                _uiState.update {
                    it.copy(loading = false, error = "This test has no questions yet.")
                }
                return@launch
            }

            val exam = contentRepository.exam(loadedTest.examId)
            val requested = questions
            val served = when {
                topic != null -> {
                    // A topic drill is untimed and unranked: it is revision, not an exam, so
                    // a running clock would only punish the student for looking things up.
                    requested.filter { it.topic.equals(topic, ignoreCase = true) }
                        .ifEmpty { requested }
                }

                difficulty != null -> {
                    // An adaptive drill serves one band. Falling back to the whole test would
                    // quietly defeat the point: the student would get the easy questions they
                    // have already mastered mixed back in.
                    requested.filter {
                        it.difficulty.equals(difficulty, ignoreCase = true)
                    }.ifEmpty { requested }
                }

                else -> requested
            }
            if (restart) attemptRepository.resetSession(user, testId)
            val stored = if (restart) null else attemptRepository.session(user, testId)
            val mode = if (isGenerated) TestMode.PRACTICE else stored?.mode ?: requestedMode
            val now = System.currentTimeMillis()
            val remaining = if (loadedTest.timed && mode == TestMode.EXAM) {
                val elapsedSeconds = elapsedSecondsSince(stored?.updatedAtMs, now)
                val base = stored?.remainingSeconds ?: (loadedTest.durationMinutes * 60)
                (base - elapsedSeconds).coerceAtLeast(0)
            } else {
                0
            }
            val index = (stored?.currentIndex ?: 0).coerceIn(0, served.lastIndex)
            val base = stored ?: TestSession(
                testId = testId,
                examId = loadedTest.examId,
                mode = mode,
                startedAtMs = now,
                updatedAtMs = now,
                remainingSeconds = if (loadedTest.timed && mode == TestMode.EXAM) {
                    loadedTest.durationMinutes * 60
                } else {
                    0
                }
            )
            // Responses for questions that are no longer active (removed or deactivated
            // since the run started) must not leak into the player: the palette counts
            // and the grading would count ghosts.
            val allowedIds = served.map { it.id }.toSet()
            val resumed = base.copy(
                testId = testId,
                examId = loadedTest.examId,
                mode = mode,
                currentIndex = index,
                remainingSeconds = remaining,
                updatedAtMs = now,
                responses = base.responses.filterKeys { it in allowedIds }
            )
            session = resumed
            test = loadedTest
            enteredAtElapsedMs = SystemClock.elapsedRealtime()
            pendingQuestionId = served[index].id

            _uiState.value = PlayerUiState(
                loading = false,
                testTitle = when {
                    topic != null -> "$topic · ${loadedTest.title}"
                    difficulty != null -> "$difficulty · ${loadedTest.title}"
                    else -> loadedTest.title
                },
                examName = exam?.name.orEmpty(),
                mode = mode,
                questions = served,
                responses = resumed.responses,
                currentIndex = index,
                remainingSeconds = remaining,
                timed = loadedTest.timed && mode == TestMode.EXAM,
                practiceFeedback = mode == TestMode.PRACTICE &&
                    resumed.responses[served[index].id]?.answered == true
            )
            markVisited(index)

            if (loadedTest.timed && mode == TestMode.EXAM) {
                if (remaining <= 0) {
                    submit()
                    return@launch
                }
                startTicker()
            }
            persist()
        }
    }

    fun selectAnswer(optionIndex: Int) {
        val state = _uiState.value
        if (state.submitting) return
        val question = state.currentQuestion ?: return
        if (optionIndex !in question.options.indices) return
        val existing = state.responses[question.id] ?: QuestionResponse(question.id)
        val response = existing.copy(
            selectedIndex = optionIndex,
            visited = true,
            updatedAtMs = System.currentTimeMillis()
        )
        _uiState.update {
            it.copy(
                responses = it.responses + (question.id to response),
                practiceFeedback = it.mode == TestMode.PRACTICE
            )
        }
        persist()
    }

    fun clearAnswer() {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        val existing = state.responses[question.id] ?: return
        val response = existing.copy(selectedIndex = -1, updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                responses = it.responses + (question.id to response),
                practiceFeedback = false
            )
        }
        persist()
    }

    fun toggleMarkForReview() {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        val existing = state.responses[question.id] ?: QuestionResponse(question.id)
        val response = existing.copy(
            markedForReview = !existing.markedForReview,
            updatedAtMs = System.currentTimeMillis()
        )
        _uiState.update {
            it.copy(responses = it.responses + (question.id to response))
        }
        persist()
    }

    fun goTo(index: Int) {
        val state = _uiState.value
        if (index !in state.questions.indices) return
        // Bank the time spent on the question being left before the index moves.
        val withTime = accumulateTime(state)
        _uiState.update { current ->
            val latest = withTime
            current.copy(
                responses = latest.responses,
                currentIndex = index,
                practiceFeedback = current.mode == TestMode.PRACTICE &&
                    current.responses[current.questions[index].id]?.answered == true
            )
        }
        enteredAtElapsedMs = SystemClock.elapsedRealtime()
        pendingQuestionId = state.questions[index].id
        markVisited(index)
        persist()
    }

    fun next() = goTo(_uiState.value.currentIndex + 1)

    fun previous() = goTo(_uiState.value.currentIndex - 1)

    private fun markVisited(index: Int) {
        val state = _uiState.value
        val question = state.questions.getOrNull(index) ?: return
        val existing = state.responses[question.id] ?: QuestionResponse(question.id)
        if (existing.visited) return
        val response = existing.copy(visited = true, updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            it.copy(responses = it.responses + (question.id to response))
        }
    }

    fun submit() {
        val state = _uiState.value
        val currentTest = test ?: return
        val user = uid ?: return
        if (state.submitting || state.submittedAttemptId != null) return
        // The question on screen when Submit is pressed still has un-banked time.
        val finalState = accumulateTime(state)
        _uiState.update { it.copy(responses = finalState.responses) }
        _uiState.update { it.copy(submitting = true, submitError = null) }
        val now = System.currentTimeMillis()
        val attempt = createAttempt(
            test = currentTest,
            examName = state.examName,
            questions = state.questions,
            responses = finalState.responses,
            mode = state.mode,
            startedAtMs = session?.startedAtMs ?: now,
            submittedAtMs = now
        )
        viewModelScope.launch {
            attemptRepository.submit(user, attempt)
                .onSuccess {
                    ticker?.cancel()
                    _uiState.update {
                        it.copy(submitting = false, submittedAttemptId = attempt.attemptId)
                    }
                }
                .onFailure { failure ->
                    _uiState.update {
                        it.copy(
                            submitting = false,
                            submitError = failure.message ?: "Could not submit the test. Try again."
                        )
                    }
                }
        }
    }

    fun dismissSubmitError() = _uiState.update { it.copy(submitError = null) }

    /**
     * Files a flag on the question currently on screen. The question text and the marked
     * answer are copied into the report so an admin sees what the reporter saw, even after
     * the catalogue entry has been edited or retired.
     */
    fun reportQuestion(reason: ReportReason, comment: String) {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        val user = uid ?: return
        // One report per question view: an in-flight send cannot be double-fired.
        if (state.reportSending) return
        val selectedIndex = state.responses[question.id]?.selectedIndex ?: -1
        _uiState.update {
            it.copy(reportSending = true, reportSent = false, reportFailed = false)
        }
        viewModelScope.launch {
            val outcome = reportRepository.submit(
                QuestionReport(
                    questionId = question.id,
                    testId = testId,
                    examId = question.examId,
                    uid = user,
                    reason = reason,
                    comment = comment.trim(),
                    questionText = question.text,
                    // What the reporter picked, not the answer key: the admin triaging a
                    // wrong-answer flag needs to see the answer being complained about.
                    markedAnswer = question.options.getOrElse(selectedIndex) { "" }
                )
            )
            _uiState.update {
                it.copy(
                    reportSending = false,
                    reportSent = outcome.isSuccess,
                    reportFailed = outcome.isFailure
                )
            }
        }
    }

    fun dismissReportStatus() =
        _uiState.update { it.copy(reportSent = false, reportFailed = false) }

    /**
     * Called when the player leaves the foreground. Persisting here is what makes a
     * backgrounded or killed run lose at most a fraction of a second: the ticker only
     * writes every [PERSIST_EVERY_MS], so without this a user who answers and immediately
     * switches apps could lose the last answers and up to 15 seconds of clock.
     */
    fun onStop() {
        val state = _uiState.value
        if (state.loading || state.error != null) return
        val banked = accumulateTime(state)
        _uiState.update { it.copy(responses = banked.responses) }
        persist()
    }

    /**
     * Adds the time elapsed since [enteredAtElapsedMs] to [pendingQuestionId]'s response
     * and resets the stopwatch. Pure except for reading the monotonic clock, so the
     * accumulation itself is unit-testable through [accumulateInto].
     */
    private fun accumulateTime(state: PlayerUiState): PlayerUiState {
        val questionId = pendingQuestionId ?: return state
        val delta = (SystemClock.elapsedRealtime() - enteredAtElapsedMs).coerceAtLeast(0L)
        enteredAtElapsedMs = SystemClock.elapsedRealtime()
        if (delta == 0L) return state
        val responses = accumulateInto(state.responses, questionId, delta)
        return if (responses === state.responses) state else state.copy(responses = responses)
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                val state = _uiState.value
                if (state.mode != TestMode.EXAM || !state.timed) continue
                val next = (state.remainingSeconds - 1).coerceAtLeast(0)
                _uiState.update { it.copy(remainingSeconds = next) }
                syncSession(state.copy(remainingSeconds = next))
                val now = System.currentTimeMillis()
                if (now - lastTickPersistAt > PERSIST_EVERY_MS) persist()
                if (next == 0 && !autoSubmitStarted) {
                    autoSubmitStarted = true
                    submit()
                    break
                }
            }
        }
    }

    private fun syncSession(state: PlayerUiState) {
        val base = session ?: return
        session = base.copy(
            responses = state.responses,
            currentIndex = state.currentIndex,
            remainingSeconds = state.remainingSeconds,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private fun persist() {
        val user = uid ?: return
        viewModelScope.launch {
            val state = _uiState.value
            val base = session ?: return@launch
            val updated = base.copy(
                responses = state.responses,
                currentIndex = state.currentIndex,
                remainingSeconds = state.remainingSeconds,
                updatedAtMs = System.currentTimeMillis()
            )
            session = updated
            lastTickPersistAt = System.currentTimeMillis()
            attemptRepository.saveSession(user, updated)
        }
    }

    private companion object {
        const val PERSIST_EVERY_MS = 15_000L
    }
}

/**
 * Adds [deltaMs] to [questionId]'s response. A question with no response row yet (visited
 * but never answered) still gets one, because time-on-question is meaningful for skipped
 * questions too — that is exactly where a student loses time.
 *
 * Returns the original map when nothing changed, so callers can skip a state update.
 */
internal fun accumulateInto(
    responses: Map<String, QuestionResponse>,
    questionId: String,
    deltaMs: Long
): Map<String, QuestionResponse> {
    if (deltaMs <= 0L) return responses
    val existing = responses[questionId] ?: QuestionResponse(questionId)
    return responses + (questionId to existing.copy(timeSpentMs = existing.timeSpentMs + deltaMs))
}

/**
 * Seconds that elapsed between [fromMs] and [toMs] on a persisted wall clock.
 *
 * A persisted stamp has to be wall-clock (it must survive a reboot), which means it can move
 * backwards when the device clock is corrected. A negative result is therefore clamped to
 * zero: a test whose clock appears to run backwards must never *gain* time.
 */
internal fun elapsedSecondsSince(fromMs: Long?, toMs: Long): Int {
    if (fromMs == null) return 0
    return ((toMs - fromMs) / 1000L).toInt().coerceAtLeast(0)
}
