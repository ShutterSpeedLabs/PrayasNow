package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.AnswerEntry
import com.example.prayasnow.data.Quiz
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.QuizState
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

/**
 * Drives taking one quiz.
 *
 * Note on naming: `currentQuiz` is a single [Quiz] row, which in this schema *is* one
 * question. That inversion is pre-existing and is addressed by the content model work;
 * this class keeps the old property name so the taking screen stays stable.
 */
@HiltViewModel
class QuizViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val progressRepository: UserProgressRepository,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _quizState = MutableStateFlow(QuizState(isLoading = true))
    val quizState: StateFlow<QuizState> = _quizState.asStateFlow()

    private val _currentQuiz = MutableStateFlow<Quiz?>(null)
    val currentQuiz: StateFlow<Quiz?> = _currentQuiz.asStateFlow()

    private val _submittedAttempt = MutableStateFlow<QuizAttempt?>(null)
    val submittedAttempt: StateFlow<QuizAttempt?> = _submittedAttempt.asStateFlow()

    private var quizId: String = ""
    private var questions: List<Quiz> = emptyList()
    private var quizVersion: Int = 1
    private var startedAtMs: Long = 0L

    fun loadQuiz(quizId: String) {
        this.quizId = quizId
        _quizState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val loaded = runCatching { quizRepository.getQuizQuestions(quizId) }
            val loadedQuestions = loaded.getOrDefault(emptyList())
            if (loadedQuestions.isEmpty()) {
                _quizState.update {
                    it.copy(
                        isLoading = false,
                        error = loaded.exceptionOrNull()?.message
                            ?: "This quiz has no questions yet."
                    )
                }
                return@launch
            }

            questions = loadedQuestions
            quizVersion = questions.first().version.toInt()
            startedAtMs = System.currentTimeMillis()
            val uid = auth.currentUser?.uid

            val resume = uid?.let { progressRepository.loadResume(it, quizId) }
            val submittedBefore = resume?.state == com.example.prayasnow.data.AttemptState.SUBMITTED
            val resuming = resume != null && !submittedBefore
            // A submitted run must not carry its old answers into a retry.
            val answers = if (resuming) resume?.answers.orEmpty() else emptyMap()
            val index = if (resuming) resume?.resumeIndex ?: 0 else 0

            if (submittedBefore && uid != null) {
                progressRepository.resetResume(uid, quizId)
            }

            _quizState.update {
                it.copy(
                    isLoading = false,
                    totalQuestions = questions.size,
                    maxScore = questions.size,
                    currentQuestionIndex = index,
                    answers = answers,
                    completed = false,
                    selectedAnswer = answers[questions.getOrNull(index).questionKey()]?.selectedText,
                    isAnswerSelected = answers.containsKey(questions.getOrNull(index).questionKey()),
                    error = null
                )
            }
            _currentQuiz.update { questions.getOrNull(index) }
        }
    }

    /**
     * Records the choice for the current question. The score is not touched here —
     * grading happens once in [finish], so a double tap cannot inflate it.
     */
    fun selectAnswer(answer: String) {
        val question = _currentQuiz.value ?: return
        val state = _quizState.value
        if (state.isAnswerSelected) return

        val correct = answer.trim() == question.answer.trim()
        val entry = AnswerEntry(
            questionId = question.questionKey(),
            selectedIndex = question.options.indexOf(answer),
            selectedText = answer,
            answeredAtMs = System.currentTimeMillis()
        )
        val updatedAnswers = state.answers + (entry.questionId to entry)

        _quizState.update {
            it.copy(
                answers = updatedAnswers,
                selectedAnswer = answer,
                isAnswerSelected = true,
                isAnswerCorrect = correct
            )
        }

        val uid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            progressRepository.recordAnswer(
                uid = uid,
                quizId = quizId,
                quizVersion = quizVersion,
                totalQuestions = state.totalQuestions,
                maxScore = state.maxScore,
                answer = entry,
                nextQuestionIndex = (state.currentQuestionIndex + 1).coerceAtMost(state.totalQuestions - 1)
            )
        }
    }

    fun nextQuestion() {
        val state = _quizState.value
        if (state.isLastQuestion) {
            finish()
            return
        }
        val nextIndex = state.currentQuestionIndex + 1
        val next = questions.getOrNull(nextIndex) ?: return
        val key = next.questionKey()
        val existing = state.answers[key]

        _currentQuiz.update { next }
        _quizState.update {
            it.copy(
                currentQuestionIndex = nextIndex,
                selectedAnswer = existing?.selectedText,
                isAnswerSelected = existing != null,
                isAnswerCorrect = existing != null &&
                    existing.selectedText.trim() == next.answer.trim()
            )
        }
    }

    /** Grades every stored answer against the question set and writes one attempt. */
    fun finish() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            _quizState.update { it.copy(error = "You need to be signed in to save your result.") }
            return
        }
        val state = _quizState.value
        val submittedAt = System.currentTimeMillis()
        var correct = 0
        val selections = mutableMapOf<String, Int>()

        questions.forEach { question ->
            val entry = state.answers[question.questionKey()] ?: return@forEach
            selections[question.questionKey()] = entry.selectedIndex
            if (entry.selectedText.trim() == question.answer.trim()) correct++
        }

        val attempt = QuizAttempt(
            attemptId = "$uid-$quizId-$submittedAt",
            quizId = quizId,
            quizTitle = questions.firstOrNull()?.title.orEmpty(),
            subjectId = questions.firstOrNull()?.subjectId.orEmpty(),
            quizVersion = quizVersion,
            totalQuestions = questions.size,
            correctCount = correct,
            score = correct,
            maxScore = questions.size,
            selections = selections,
            timeSpentSeconds = ((submittedAt - startedAtMs) / 1000).toInt().coerceAtLeast(0),
            startedAtMs = startedAtMs,
            submittedAtMs = submittedAt
        )

        _quizState.update {
            it.copy(
                score = attempt.score,
                maxScore = attempt.maxScore,
                completed = true,
                isLoading = false
            )
        }
        _submittedAttempt.update { attempt }

        viewModelScope.launch {
            progressRepository.submitAttempt(uid, attempt)
                .onFailure { error ->
                    _quizState.update { it.copy(error = "Couldn't save your result: ${error.message}") }
                }
        }
    }

    fun startFresh() {
        _quizState.update { QuizState(isLoading = true) }
        _submittedAttempt.update { null }
        loadQuiz(quizId)
    }
}

/** Stable identity for a question row, preferring the Firestore id. */
private fun Quiz?.questionKey(): String =
    this?.let { if (it.firebaseId.isNotEmpty()) it.firebaseId else "q_${it.id}" } ?: ""
