package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.AttemptQuestion
import app.shutterspeedlabs.prayasnow.data.Bookmark
import app.shutterspeedlabs.prayasnow.data.LocalStanding
import app.shutterspeedlabs.prayasnow.data.QuestionNote
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.data.TestScore
import app.shutterspeedlabs.prayasnow.data.localStanding
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.LeaderboardRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ResultUiState(
    val loading: Boolean = true,
    val attempt: Attempt? = null,
    /** The attempt before this one on the same test, for the delta line. */
    val previousAttempt: Attempt? = null,
    /**
     * The student's ranked standing on this test, or null when the run does not qualify
     * (practice mode is not ranked) or it has not reached the server yet.
     */
    val testScore: TestScore? = null,

    /**
     * The same standing computed on this device from the student's own history, which is what
     * a free-tier project can offer without Cloud Functions. Shown with a label that says it
     * is the student's own history, never as an all-India rank.
     */
    val localStanding: LocalStanding? = null,
    val bookmarkedIds: Set<String> = emptySet(),
    /** Per-question notes, keyed by question id. Empty until the student writes one. */
    val notes: Map<String, String> = emptyMap(),
    val error: String? = null
)

@HiltViewModel
class ResultViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val attemptRepository: AttemptRepository,
    private val leaderboardRepository: LeaderboardRepository
) : ViewModel() {

    val attemptId: String = savedStateHandle["attemptId"] ?: ""
    private val _uiState = MutableStateFlow(ResultUiState())
    val uiState: StateFlow<ResultUiState> = _uiState.asStateFlow()

    init {
        val uid = authRepository.currentUserId
        if (uid == null) {
            _uiState.update { it.copy(loading = false, error = "You are not signed in.") }
        } else {
            viewModelScope.launch {
                val attempt = attemptRepository.attempt(uid, attemptId)
                // The previous run on the same test, so the result can say whether this
                // attempt was better. Excluded by id: a retake of the same test produces a
                // different attemptId, but the current one must never be compared to itself.
                val previous = if (attempt == null) null else {
                    attemptRepository.attemptsForTest(uid, attempt.testId)
                        .first()
                        .firstOrNull { it.attemptId != attempt.attemptId }
                }
                _uiState.update {
                    it.copy(
                        loading = false,
                        attempt = attempt,
                        previousAttempt = previous,
                        error = if (attempt == null) "This result is not available offline." else null
                    )
                }
                // Rank is written by the Cloud Function when the attempt lands, so a
                // freshly submitted run usually has no entry yet. That is a "not ranked
                // yet", not an error: the result is fully readable without it.
                if (attempt != null && attempt.mode == TestMode.EXAM) {
                    val score = runCatching {
                        leaderboardRepository.myTestScore(attempt.testId, uid)
                    }.getOrNull()
                    _uiState.update { it.copy(testScore = score) }

                    // The on-device standing comes from history this device already holds, so
                    // it is available immediately and offline. It is a second, honest number
                    // rather than a substitute for the field: it says how this attempt compares
                    // with the student's own past, not with other students.
                    val history = attemptRepository.attemptsForTest(uid, attempt.testId).first()
                    _uiState.update {
                        it.copy(localStanding = localStanding(history.map { a -> a.percent }))
                    }
                }
            }
            // Notes are per-user and local-first, so they follow the mirror and update live as
            // the student writes. Its own collector: the block above suspends on the attempt
            // read and would otherwise delay the first emission.
            viewModelScope.launch {
                attemptRepository.notes(uid).collect { notes ->
                    _uiState.update { state ->
                        state.copy(notes = notes.associate { it.questionId to it.body })
                    }
                }
            }
            viewModelScope.launch {
                attemptRepository.bookmarks(uid).collect { marks ->
                    _uiState.update { it.copy(bookmarkedIds = marks.map { mark -> mark.questionId }.toSet()) }
                }
            }
        }
    }

    fun toggleBookmark(question: AttemptQuestion) {
        val uid = authRepository.currentUserId ?: return
        val attempt = _uiState.value.attempt ?: return
        val add = question.id !in _uiState.value.bookmarkedIds
        val bookmark = Bookmark(
            questionId = question.id,
            testId = attempt.testId,
            examId = attempt.examId,
            examName = attempt.examName,
            testTitle = attempt.testTitle,
            sectionName = question.sectionName,
            topic = question.topic,
            text = question.text,
            options = question.options,
            correctIndex = question.correctIndex,
            explanation = question.explanation,
            reference = question.reference,
            imageUrl = question.imageUrl,
            latexFormula = question.latexFormula,
            formulaDisplay = question.formulaDisplay
        )
        viewModelScope.launch {
            attemptRepository.setBookmark(uid, bookmark, add)
        }
    }

    /**
     * Saves or clears a note on a question.
     *
     * An empty body deletes the note rather than storing a blank one: a note with nothing in
     * it is the student asking for it to be gone.
     */
    fun saveNote(question: AttemptQuestion, body: String) {
        val uid = authRepository.currentUserId ?: return
        val attempt = _uiState.value.attempt ?: return
        viewModelScope.launch {
            if (body.isBlank()) {
                attemptRepository.deleteNote(uid, question.id)
                _uiState.update { it.copy(notes = it.notes - question.id) }
            } else {
                val note = QuestionNote(
                    questionId = question.id,
                    testId = attempt.testId,
                    examId = attempt.examId,
                    body = body.trim(),
                    updatedAtMs = System.currentTimeMillis()
                )
                attemptRepository.saveNote(uid, note)
                _uiState.update { it.copy(notes = it.notes + (question.id to note.body)) }
            }
        }
    }
}
