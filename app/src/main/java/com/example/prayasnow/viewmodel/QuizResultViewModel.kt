package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.Quiz
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.repository.UserProgressRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One row of the review list. */
data class ReviewRow(
    val question: String,
    val options: List<String>,
    val yourAnswer: String?,
    val correctAnswer: String,
    val isCorrect: Boolean,
    val explanation: String
)

data class ResultUiState(
    val isLoading: Boolean = true,
    val attempt: QuizAttempt? = null,
    val review: List<ReviewRow> = emptyList(),
    val error: String? = null
)

/**
 * The result screen re-fetches by quiz id rather than receiving state through nav args,
 * so a process death or a direct deep link still renders instead of showing a blank page.
 */
@HiltViewModel
class QuizResultViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val progressRepository: UserProgressRepository,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _uiState = MutableStateFlow(ResultUiState())
    val uiState: StateFlow<ResultUiState> = _uiState.asStateFlow()

    fun load(quizId: String) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, error = "You are not signed in.") }
            return
        }
        _uiState.update { ResultUiState(isLoading = true) }
        viewModelScope.launch {
            // The attempt write is started when the quiz finishes; navigation can
            // arrive a beat earlier, so give that write a short window to land.
            var attempt = progressRepository.latestAttempt(uid, quizId)
            var attempts = 0
            while (attempt == null && attempts < SUBMIT_RETRIES) {
                delay(500)
                attempt = progressRepository.latestAttempt(uid, quizId)
                attempts++
            }
            val questions = runCatching { quizRepository.getQuizQuestions(quizId) }
                .getOrDefault(emptyList())

            if (attempt == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "No finished attempt was found for this quiz."
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    attempt = attempt,
                    review = questions.map { question -> attempt.reviewRowFor(question) },
                    error = null
                )
            }
        }
    }

    private fun QuizAttempt.reviewRowFor(question: Quiz): ReviewRow {
        val questionId = if (question.firebaseId.isNotEmpty()) question.firebaseId else "q_${question.id}"
        val selectedIndex = selections[questionId]
        val chosen = selectedIndex?.let { question.options.getOrNull(it) }
        return ReviewRow(
            question = question.question,
            options = question.options,
            yourAnswer = chosen,
            correctAnswer = question.answer,
            isCorrect = chosen?.trim() == question.answer.trim(),
            explanation = question.explanation
        )
    }

    private companion object {
        const val SUBMIT_RETRIES = 6
    }
}
