package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.shutterspeedlabs.prayasnow.data.TopicCoverage
import app.shutterspeedlabs.prayasnow.data.examCoverage
import app.shutterspeedlabs.prayasnow.data.topicCoverage
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository

data class SyllabusUiState(
    val loading: Boolean = true,
    val examName: String = "",
    val examCoverage: TopicCoverage? = null,
    val topics: List<TopicCoverage> = emptyList(),
    val error: String? = null
) {
    val untouched: List<TopicCoverage> get() = topics.filter { it.untouched }
}

/**
 * Syllabus coverage for one exam: what the student has met, and what is left.
 *
 * Derived on the device from the attempt history and the question mirror, so it works offline
 * and needs no new collection.
 */
@HiltViewModel
class SyllabusViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    authRepository: AuthRepository,
    attemptRepository: AttemptRepository,
    contentRepository: ContentRepository
) : ViewModel() {

    val examId: String = savedStateHandle["examId"] ?: ""
    private val uid: String? = authRepository.currentUserId

    private val _uiState = MutableStateFlow(SyllabusUiState())
    val uiState: StateFlow<SyllabusUiState> = _uiState.asStateFlow()

    init {
        val user = uid
        if (user == null) {
            _uiState.value = SyllabusUiState(loading = false, error = "You are not signed in.")
        } else {
            viewModelScope.launch {
                val exam = contentRepository.exam(examId)
                val questions = contentRepository.allQuestions()
                val attempts = attemptRepository.attempts(user).first()
                val topics = topicCoverage(examId, questions, attempts)
                _uiState.update {
                    it.copy(
                        loading = false,
                        examName = exam?.name.orEmpty(),
                        examCoverage = examCoverage(examId, questions, attempts),
                        topics = topics,
                        error = if (questions.isEmpty()) "No questions are available offline yet." else null
                    )
                }
            }
        }
    }
}