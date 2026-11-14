package me.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import me.shutterspeedlabs.prayasnow.data.Attempt
import me.shutterspeedlabs.prayasnow.data.AttemptQuestion
import me.shutterspeedlabs.prayasnow.data.Bookmark
import me.shutterspeedlabs.prayasnow.repository.AttemptRepository
import me.shutterspeedlabs.prayasnow.repository.AuthRepository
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
    val bookmarkedIds: Set<String> = emptySet(),
    val error: String? = null
)

@HiltViewModel
class ResultViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val attemptRepository: AttemptRepository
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
}
