package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestSession
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TestDetailUiState(
    val loading: Boolean = true,
    val test: Test? = null,
    val examName: String = "",
    val session: TestSession? = null,
    val lastAttempt: Attempt? = null,
    val error: String? = null,
    val downloaded: Boolean = false,
    val downloading: Boolean = false,
    val downloadError: String? = null
)

@HiltViewModel
class TestDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val contentRepository: ContentRepository,
    private val attemptRepository: AttemptRepository
) : ViewModel() {

    val testId: String = savedStateHandle["testId"] ?: ""
    private val _uiState = MutableStateFlow(TestDetailUiState())
    val uiState: StateFlow<TestDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val test = contentRepository.test(testId)
            if (test == null) {
                _uiState.update {
                    it.copy(loading = false, error = "This test is no longer available.")
                }
                return@launch
            }
            val exam = contentRepository.exam(test.examId)
            val uid = authRepository.currentUserId
            val last = uid?.let { attemptRepository.latestAttempt(it, testId) }
            _uiState.update {
                it.copy(
                    loading = false,
                    test = test,
                    examName = exam?.name.orEmpty(),
                    lastAttempt = last
                )
            }
            if (uid != null) {
                // The last-attempt card must follow new submissions live: reading it once
                // went stale when the user returned to this screen after finishing the
                // test again.
                viewModelScope.launch {
                    attemptRepository.attemptsForTest(uid, testId).collect { rows ->
                        _uiState.update { it.copy(lastAttempt = rows.firstOrNull()) }
                    }
                }
                // The mode buttons refuse a fresh start while a session is open, so that
                // check has to follow the session live. Reading it once here went stale when
                // the screen was re-shown from the backstack, and "Start practice" then
                // silently resumed the exam attempt that was really in progress.
                attemptRepository.sessionForTest(uid, testId).collect { live ->
                    if (live == null) {
                        // Empty mirror: pull the remote session into Room, which re-emits.
                        attemptRepository.session(uid, testId)
                    }
                    _uiState.update { it.copy(session = live) }
                }
            }
        }
        // Downloads are device-global rather than per-user, so the marker is its own
        // collection. It cannot follow the session collect above: that flow never completes,
        // so anything written after it would never run.
        viewModelScope.launch {
            contentRepository.downloads.collect { downloaded ->
                _uiState.update { it.copy(downloaded = testId in downloaded) }
            }
        }
    }

    /** Fetches and caches every question so the test opens with no connection. */
    fun download() {
        if (_uiState.value.downloading) return
        _uiState.update { it.copy(downloading = true, downloadError = null) }
        viewModelScope.launch {
            contentRepository.downloadTest(testId)
                .onSuccess {
                    _uiState.update { it.copy(downloading = false, downloaded = true) }
                }
                .onFailure { failure ->
                    _uiState.update {
                        it.copy(
                            downloading = false,
                            downloadError = failure.message
                                ?: "Could not download this test. Check your connection."
                        )
                    }
                }
        }
    }

    fun removeDownload() {
        viewModelScope.launch {
            contentRepository.removeDownload(testId)
            _uiState.update { it.copy(downloaded = false) }
        }
    }

    fun clearDownloadError() = _uiState.update { it.copy(downloadError = null) }
}
