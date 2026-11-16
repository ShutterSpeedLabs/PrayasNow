package app.shutterspeedlabs.prayasnow.viewmodel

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
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.data.Bookmark
import app.shutterspeedlabs.prayasnow.data.ReviewGrade
import app.shutterspeedlabs.prayasnow.data.ReviewItem
import app.shutterspeedlabs.prayasnow.data.mistakeNotebook
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.ReviewRepository

/** One card in the review session: the question, and the schedule behind it. */
data class ReviewCard(
    val questionId: String,
    val testId: String,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val topic: String,
    val ease: Double,
    val intervalDays: Int,
    val lapses: Int
)

data class ReviewUiState(
    val loading: Boolean = true,
    /** The queue for this session, already shuffled deterministically per day. */
    val queue: List<ReviewCard> = emptyList(),
    val index: Int = 0,
    val revealed: Boolean = false,
    val reviewedCount: Int = 0,
    val error: String? = null
) {
    val current: ReviewCard? get() = queue.getOrNull(index)
    val finished: Boolean get() = !loading && queue.isNotEmpty() && index >= queue.size
    val isEmpty: Boolean get() = !loading && queue.isEmpty()
    val total: Int get() = queue.size
}

/**
 * The spaced-repetition review session.
 *
 * The queue is built from saved questions and from questions the student has already got
 * wrong, so the two things a student most needs to see again are the two that come up. The
 * schedule itself is local: nothing here is uploaded.
 */
@HiltViewModel
class ReviewViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val attemptRepository: AttemptRepository,
    private val reviewRepository: ReviewRepository
) : ViewModel() {

    private val uid: String? = authRepository.currentUserId
    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    init {
        val user = uid
        if (user == null) {
            _uiState.value = ReviewUiState(loading = false, error = "You are not signed in.")
        } else {
            viewModelScope.launch { buildQueue(user) }
        }
    }

    private suspend fun buildQueue(user: String) {
        _uiState.update { it.copy(loading = true, error = null) }

        // Bookmarks are the student's own "show me this again" list, so they lead the queue.
        val bookmarks = attemptRepository.bookmarks(user).first()
        val byId = bookmarks.associateBy { it.questionId }

        // Mistakes fill the rest: a question answered wrong is worth seeing again even if it
        // was never saved.
        val mistakes = mistakeNotebook(attemptRepository.attempts(user).first())
        val orderedIds = (bookmarks.map { it.questionId } + mistakes.map { it.question.id })
            .distinct()

        val cards = orderedIds.mapNotNull { id ->
            val source = byId[id] ?: mistakes.firstOrNull { it.question.id == id }?.let {
                Bookmark(
                    questionId = it.question.id,
                    testId = it.attemptId,
                    examId = "",
                    examName = it.examName,
                    testTitle = it.testTitle,
                    sectionName = it.question.sectionName,
                    topic = it.question.topic,
                    text = it.question.text,
                    options = it.question.options,
                    correctIndex = it.question.correctIndex,
                    explanation = it.question.explanation
                )
            } ?: return@mapNotNull null

            val item = reviewRepository.item(user, id)
            ReviewCard(
                questionId = id,
                testId = source.testId,
                text = source.text,
                options = source.options,
                correctIndex = source.correctIndex,
                explanation = source.explanation,
                topic = source.topic,
                ease = item?.ease ?: ReviewItem.INITIAL_EASE,
                intervalDays = item?.intervalDays ?: 0,
                lapses = item?.lapses ?: 0
            )
        }

        _uiState.value = ReviewUiState(loading = false, queue = cards)
    }

    fun reveal() = _uiState.update { it.copy(revealed = true) }

    fun grade(grade: ReviewGrade) {
        val state = _uiState.value
        val card = state.current ?: return
        val user = uid ?: return
        viewModelScope.launch {
            val item = reviewRepository.item(user, card.questionId)
                ?: ReviewItem(
                    uid = user,
                    questionId = card.questionId,
                    testId = card.testId
                )
            // First time through, the item may not be queued yet; enqueue and review in one
            // step so the grade is not lost.
            reviewRepository.enqueue(user, card.testId, card.questionId, System.currentTimeMillis())
            reviewRepository.review(user, card.questionId, grade, System.currentTimeMillis())
            _uiState.update {
                it.copy(
                    index = it.index + 1,
                    revealed = false,
                    reviewedCount = it.reviewedCount + 1
                )
            }
        }
    }

    fun restart() {
        _uiState.value = _uiState.value.copy(index = 0, revealed = false, reviewedCount = 0)
    }
}