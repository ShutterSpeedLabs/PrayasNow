package com.example.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.Attempt
import com.example.prayasnow.data.AttemptQuestion
import com.example.prayasnow.data.Bookmark
import com.example.prayasnow.repository.AttemptRepository
import com.example.prayasnow.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ResultUiState(
    val loading: Boolean = true,
    val attempt: Attempt? = null,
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
                _uiState.update {
                    it.copy(
                        loading = false,
                        attempt = attempt,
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
            latexFormula = question.latexFormula
        )
        viewModelScope.launch {
            attemptRepository.setBookmark(uid, bookmark, add)
        }
    }
}
