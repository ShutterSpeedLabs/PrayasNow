package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.LeaderboardEntry
import app.shutterspeedlabs.prayasnow.data.LeaderboardWeek
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import app.shutterspeedlabs.prayasnow.repository.LeaderboardRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LeaderboardUiState(
    val loading: Boolean = true,
    val examName: String = "",
    val myUid: String? = null,
    val showWeekly: Boolean = false,
    val weekKey: String = "",
    val allTime: List<LeaderboardEntry> = emptyList(),
    val weekly: List<LeaderboardEntry> = emptyList(),
    val error: String? = null
) {
    val entries: List<LeaderboardEntry> get() = if (showWeekly) weekly else allTime
}

/**
 * Both boards are fetched together: they are two small reads, and switching tabs should
 * not spin. Neither is cached in Room - a stale leaderboard is worse than none, because it
 * tells people where they stand against a board that has moved.
 */
@HiltViewModel
class LeaderboardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val contentRepository: ContentRepository,
    private val leaderboardRepository: LeaderboardRepository
) : ViewModel() {

    private val examId: String = savedStateHandle["examId"] ?: ""
    private val _uiState = MutableStateFlow(LeaderboardUiState())
    val uiState: StateFlow<LeaderboardUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun selectWeekly(weekly: Boolean) =
        _uiState.update { it.copy(showWeekly = weekly) }

    private fun load() {
        val uid = authRepository.currentUserId
        val weekKey = LeaderboardWeek.currentKey()
        viewModelScope.launch {
            val exam = contentRepository.exam(examId)
            val boards = runCatching {
                Pair(
                    leaderboardRepository.allTimeBoard(examId),
                    leaderboardRepository.weeklyBoard(weekKey, examId)
                )
            }
            boards.onSuccess { (allTime, weeklyRows) ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        examName = exam?.name.orEmpty(),
                        myUid = uid,
                        weekKey = weekKey,
                        allTime = allTime,
                        weekly = weeklyRows
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(loading = false, error = "The leaderboard could not be loaded.")
                }
            }
        }
    }
}
