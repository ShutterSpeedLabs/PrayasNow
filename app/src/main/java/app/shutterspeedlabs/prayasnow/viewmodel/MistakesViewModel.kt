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
import app.shutterspeedlabs.prayasnow.data.MistakeEntry
import app.shutterspeedlabs.prayasnow.data.Question
import app.shutterspeedlabs.prayasnow.data.TopicMastery
import app.shutterspeedlabs.prayasnow.data.mistakeNotebook
import app.shutterspeedlabs.prayasnow.data.selectAdaptiveQuestions
import app.shutterspeedlabs.prayasnow.data.targetDifficulty
import app.shutterspeedlabs.prayasnow.data.testIdForDifficulty
import app.shutterspeedlabs.prayasnow.data.weakestTopics
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository

data class MistakesUiState(
    val loading: Boolean = true,
    val mistakes: List<MistakeEntry> = emptyList(),
    val weakTopics: List<TopicMastery> = emptyList(),
    /** Ids the student has cleared, so the notebook can be tidied without losing history. */
    val dismissed: Set<String> = emptySet(),
    val error: String? = null
) {
    val visibleMistakes: List<MistakeEntry> get() = mistakes.filter { it.question.id !in dismissed }
    val isEmpty: Boolean get() = !loading && visibleMistakes.isEmpty()
}

/**
 * The wrong-answer notebook and the weak-topic ladder.
 *
 * Both are derived on the device from the attempt history: no new Firestore reads, no new
 * collections, and the notebook is identical whether the student is online or not.
 */
@HiltViewModel
class MistakesViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val attemptRepository: AttemptRepository,
    private val contentRepository: ContentRepository
) : ViewModel() {

    private val uid: String? = authRepository.currentUserId
    private val _uiState = MutableStateFlow(MistakesUiState())
    val uiState: StateFlow<MistakesUiState> = _uiState.asStateFlow()

    init {
        val user = uid
        if (user == null) {
            _uiState.value = MistakesUiState(loading = false, error = "You are not signed in.")
        } else {
            viewModelScope.launch {
                val attempts = attemptRepository.attempts(user).first()
                _uiState.update {
                    it.copy(
                        loading = false,
                        mistakes = mistakeNotebook(attempts),
                        weakTopics = weakestTopics(attempts),
                        error = null
                    )
                }
            }
        }
    }

    fun dismiss(questionId: String) =
        _uiState.update { it.copy(dismissed = it.dismissed + questionId) }

    fun restoreDismissed() = _uiState.update { it.copy(dismissed = emptySet()) }

    /**
     * The test whose questions best cover [topic], for the player to run.
     *
     * The player serves questions by test id and filters them by topic, so a topic drill
     * needs a test that actually contains questions on it. Returns null when the offline bank
     * has none, which the UI reports as "nothing to practise yet" rather than an empty run.
     */
    suspend fun testIdForTopic(topic: String): String? {
        val questions = contentRepository.allQuestions()
        return questions
            .filter { it.topic.equals(topic, ignoreCase = true) }
            .groupBy { it.testId }
            .maxByOrNull { it.value.size }
            ?.key
    }

    /**
     * The band and test for an adaptive session, or null when there is nothing to run.
     *
     * The band comes from the student's own measured accuracy, and the test is the one whose
     * questions best cover it, so the session is full rather than falling back to a different
     * level. Returns null only when the offline bank has no questions in the target band.
     */
    suspend fun adaptiveRun(limit: Int = 10): AdaptiveRun? {
        val user = uid ?: return null
        val attempts = attemptRepository.attempts(user).first()
        val bank = contentRepository.allQuestions()

        val target = targetDifficulty(attempts)
        val testId = testIdForDifficulty(bank, target) ?: return null
        val questions = selectAdaptiveQuestions(bank, attempts, limit = limit)
        return AdaptiveRun(
            testId = testId,
            difficulty = target,
            questionCount = questions.size
        )
    }
}

/** A resolved adaptive session: which test to run, and at what level. */
data class AdaptiveRun(
    val testId: String,
    val difficulty: String,
    val questionCount: Int
)