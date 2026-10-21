package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.AnswerEntry
import com.example.prayasnow.data.AttemptState
import com.example.prayasnow.data.Quiz
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.data.QuizState
import com.example.prayasnow.repository.QuizMeta
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.repository.UserProgressRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    private var quizMeta: QuizMeta? = null
    private var quizVersion: Int = 1
    private var startedAtMs: Long = 0L
    private var timeLimitSeconds: Int = 0
    private var timerJob: Job? = null
    private var submitting = false

    fun loadQuiz(quizId: String) {
        this.quizId = quizId
        timerJob?.cancel()
        submitting = false
        _quizState.update {
            it.copy(
                isLoading = true,
                error = null,
                completed = false,
                timeLimitSeconds = 0,
                remainingSeconds = 0
            )
        }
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
            quizMeta = quizRepository.getQuizMeta(quizId)
            timeLimitSeconds = (quizMeta?.timeLimitMinutes ?: 0) * 60

            val uid = auth.currentUser?.uid
            val now = System.currentTimeMillis()
            val resume = uid?.let { progressRepository.loadResume(it, quizId) }
            val submittedBefore = resume?.state == AttemptState.SUBMITTED
            val resuming = resume != null && !submittedBefore
            // A submitted run must not carry its old answers into a retry.
            val answers = if (resuming) resume?.answers.orEmpty() else emptyMap()
            val index = if (resuming) {
                (resume?.resumeIndex ?: 0).coerceIn(0, questions.size - 1)
            } else {
                0
            }

            if (submittedBefore && uid != null) {
                progressRepository.resetResume(uid, quizId)
            }

            startedAtMs = if (resuming) resume?.startedAtMs ?: now else now
            val elapsedSeconds = if (resuming) {
                ((now - startedAtMs) / 1000).toInt().coerceAtLeast(0)
            } else {
                0
            }
            val remaining = if (timeLimitSeconds > 0) {
                (timeLimitSeconds - elapsedSeconds).coerceAtLeast(0)
            } else {
                0
            }
            val current = questions[index]
            val selected = answers[current.questionKey()]?.selectedText

            _quizState.update {
                it.copy(
                    isLoading = false,
                    totalQuestions = questions.size,
                    maxScore = questions.sumOf { question -> question.points },
                    currentQuestionIndex = index,
                    answers = answers,
                    completed = false,
                    selectedAnswer = selected,
                    isAnswerSelected = selected != null,
                    isAnswerCorrect = selected != null &&
                        selected.trim() == current.answer.trim(),
                    timeLimitSeconds = timeLimitSeconds,
                    remainingSeconds = remaining,
                    error = null
                )
            }
            _currentQuiz.update { current }

            if (timeLimitSeconds > 0) {
                if (remaining <= 0) finish() else startTimer(remaining)
            }
        }
    }

    /**
     * Records the choice for the current question. The score is not touched here —
     * grading happens once in [finish], so a double tap cannot inflate it.
     */
    fun selectAnswer(answer: String) {
        val question = _currentQuiz.value ?: return
        val state = _quizState.value
        if (state.isAnswerSelected || state.completed || submitting) return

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
                nextQuestionIndex = (state.currentQuestionIndex + 1)
                    .coerceAtMost(state.totalQuestions - 1)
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
        if (submitting || _quizState.value.completed) return
        timerJob?.cancel()
        timerJob = null

        val uid = auth.currentUser?.uid
        if (uid == null) {
            _quizState.update { it.copy(error = "You need to be signed in to save your result.") }
            return
        }
        val state = _quizState.value
        val submittedAt = System.currentTimeMillis()
        var correct = 0
        var score = 0
        val selections = mutableMapOf<String, Int>()

        questions.forEach { question ->
            val entry = state.answers[question.questionKey()] ?: return@forEach
            selections[question.questionKey()] = entry.selectedIndex
            if (entry.selectedText.trim() == question.answer.trim()) {
                correct++
                score += question.points
            }
        }

        val attempt = QuizAttempt(
            attemptId = "$uid-$quizId-$submittedAt",
            quizId = quizId,
            quizTitle = quizMeta?.title ?: questions.firstOrNull()?.title.orEmpty(),
            subjectId = quizMeta?.subjectId ?: questions.firstOrNull()?.subjectId.orEmpty(),
            quizVersion = quizVersion,
            totalQuestions = questions.size,
            correctCount = correct,
            score = score,
            maxScore = questions.sumOf { it.points },
            selections = selections,
            timeSpentSeconds = ((submittedAt - startedAtMs) / 1000).toInt().coerceAtLeast(0),
            startedAtMs = startedAtMs,
            submittedAtMs = submittedAt
        )

        // Navigation is driven by `completed`, so the local write has to land first;
        // otherwise the result screen can open before there is an attempt to show.
        submitting = true
        viewModelScope.launch {
            val result = progressRepository.submitAttempt(uid, attempt)
            submitting = false
            result.onSuccess {
                _quizState.update {
                    it.copy(
                        score = attempt.score,
                        maxScore = attempt.maxScore,
                        completed = true,
                        isLoading = false,
                        error = null
                    )
                }
                _submittedAttempt.update { attempt }
            }.onFailure { failure ->
                _quizState.update {
                    it.copy(error = "Couldn't save your result: ${failure.message}")
                }
            }
        }
    }

    fun startFresh() {
        timerJob?.cancel()
        _quizState.update { QuizState(isLoading = true) }
        _submittedAttempt.update { null }
        loadQuiz(quizId)
    }

    private fun startTimer(seconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                _quizState.update { it.copy(remainingSeconds = remaining) }
                delay(1_000)
                remaining--
            }
            _quizState.update { it.copy(remainingSeconds = 0) }
            // Auto-submit: answers are already stored, so nothing is lost.
            if (!_quizState.value.completed) finish()
        }
    }
}

/** Stable identity for a question row, preferring the Firestore id. */
private fun Quiz?.questionKey(): String =
    this?.let { if (it.firebaseId.isNotEmpty()) it.firebaseId else "q_${it.id}" } ?: ""
