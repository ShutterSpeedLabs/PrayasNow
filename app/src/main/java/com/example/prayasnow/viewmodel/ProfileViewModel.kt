package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.UserQuizStats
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

data class ProfileUiState(
    val isLoading: Boolean = true,
    val stats: UserQuizStats = UserQuizStats(),
    val error: String? = null
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val progressRepository: UserProgressRepository,
    private val quizRepository: QuizRepository,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    fun load() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, error = "You are not signed in.") }
            return
        }
        _uiState.update { ProfileUiState(isLoading = true) }
        viewModelScope.launch {
            val available = runCatching { quizRepository.countPublishedQuizzes() }.getOrDefault(0)
            val stats = progressRepository.stats(uid, available)
            _uiState.update { it.copy(isLoading = false, stats = stats) }
        }
    }
}
