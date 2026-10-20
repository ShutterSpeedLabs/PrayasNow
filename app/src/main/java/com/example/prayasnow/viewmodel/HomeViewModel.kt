package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.FirebaseSubject
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.UserQuizStats
import com.example.prayasnow.repository.FirebaseQuizDataRepository
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.repository.UserProgressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val subjects: List<FirebaseSubject> = emptyList(),
    val stats: UserQuizStats = UserQuizStats(),
    val recentActivity: List<QuizAttempt> = emptyList(),
    val error: String? = null
)

/**
 * Home is fed entirely by real content and attempt data now. It previously showed
 * hardcoded subject counts (20/8, 10/3) and a fabricated "Recent Activity" list.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val quizDataRepository: FirebaseQuizDataRepository,
    private val quizRepository: QuizRepository,
    private val progressRepository: UserProgressRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun load(userId: String?) {
        if (userId == null) {
            _uiState.update { it.copy(isLoading = false, error = "You are not signed in.") }
            return
        }
        _uiState.update { HomeUiState(isLoading = true) }
        viewModelScope.launch {
            val subjectsResult = runCatching { quizDataRepository.getSubjects() }
            val availableResult = runCatching { quizRepository.countPublishedQuizzes() }

            val subjects = subjectsResult.getOrElse { emptyList() }
            val stats = progressRepository.stats(userId, availableResult.getOrDefault(0))
            val recent = progressRepository.recentAttempts(userId, limit = RECENT_LIMIT)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    subjects = subjects,
                    stats = stats,
                    recentActivity = recent,
                    error = subjectsResult.exceptionOrNull()?.message
                        ?: availableResult.exceptionOrNull()?.message
                )
            }
        }
    }

    private companion object {
        const val RECENT_LIMIT = 5
    }
}
