package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.QuizListing
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.repository.UserProgressRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuizCard(
    val listing: QuizListing,
    val bestPercent: Int?,
    val lastScore: Int?,
    val maxScore: Int?
) {
    val started: Boolean get() = bestPercent != null
}

data class SubjectQuizzesState(
    val isLoading: Boolean = true,
    val quizzes: List<QuizCard> = emptyList(),
    val error: String? = null
)

/**
 * Lists the published quizzes for one subject with the user's real best score.
 * The screen it replaces rendered hardcoded titles and always claimed
 * "Not started • 10 questions".
 */
@HiltViewModel
class SubjectQuizListViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val progressRepository: UserProgressRepository,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubjectQuizzesState())
    val uiState: StateFlow<SubjectQuizzesState> = _uiState.asStateFlow()

    fun load(subjectId: String) {
        _uiState.update { SubjectQuizzesState(isLoading = true) }
        viewModelScope.launch {
            val listings = runCatching { quizRepository.getQuizzesForSubject(subjectId) }
            val quizzes = listings.getOrElse { emptyList() }
            val uid = auth.currentUser?.uid

            // One read for the whole subject, grouped in memory, instead of two queries
            // per quiz.
            val attempts: List<com.example.prayasnow.data.QuizAttempt> =
                if (uid == null) emptyList() else progressRepository.allAttempts(uid)
            val byQuiz = attempts.groupBy { it.quizId }

            val cards = quizzes.map { listing ->
                val attemptsForQuiz = byQuiz[listing.quizId].orEmpty()
                QuizCard(
                    listing = listing,
                    bestPercent = attemptsForQuiz.maxOfOrNull { it.percent },
                    lastScore = attemptsForQuiz.firstOrNull()?.score,
                    maxScore = attemptsForQuiz.firstOrNull()?.maxScore
                )
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    quizzes = cards,
                    error = listings.exceptionOrNull()?.message
                )
            }
        }
    }
}
