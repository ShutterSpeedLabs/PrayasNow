package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.*
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.repository.ProgressRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class QuizViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val progressRepository: ProgressRepository
) : ViewModel() {
    private val _quizState = MutableStateFlow(QuizState())
    val quizState = _quizState.asStateFlow()

    private val _allQuestions = MutableStateFlow<List<Quiz>>(emptyList())
    val allQuestions = _allQuestions.asStateFlow()

    private val _currentQuiz = MutableStateFlow<Quiz?>(null)
    val currentQuiz = _currentQuiz.asStateFlow()

    private var currentQuizId: String? = null
    // Prevent re-running startQuiz() on every currentQuiz change
    private var hasStarted: Boolean = false

    fun loadQuiz(quizId: String) {
        // Ensure we're using the correct quiz ID format
        currentQuizId = quizId
        // Reset started flag when loading a new quiz
        hasStarted = false
        println("🔍 QuizViewModel: Loading quiz with ID: $quizId")
        viewModelScope.launch {
            try {
                val questions = quizRepository.getQuizQuestions(quizId)
                println("✅ QuizViewModel: Successfully loaded ${questions.size} questions")
                _allQuestions.value = questions
                
                // Set the first question as current
                if (questions.isNotEmpty()) {
                    _currentQuiz.value = questions[0]
                    _quizState.update { 
                        it.copy(
                            currentQuestionIndex = 0,
                            totalQuestions = questions.size,
                            completed = false
                        )
                    }
                    
                    // Log the first question's Firebase ID for debugging
                    questions[0].firebaseId.let { firebaseId ->
                        println("ℹ️ First question Firebase ID: $firebaseId")
                    }
                }
            } catch (e: Exception) {
                println("❌ QuizViewModel: Error loading quiz $quizId: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    fun startQuiz(quiz: Quiz) {
        // If already initialized for this quiz session, do nothing
        if (hasStarted) return
        viewModelScope.launch {
            val userId = Firebase.auth.currentUser?.uid ?: return@launch
            
            // Load existing progress if any
            // Use the same unique quiz ID as saveProgress()
            val uniqueQuizId = currentQuizId ?: quiz.firebaseId.ifEmpty { quiz.id.toString() }
            val progress = progressRepository.getQuizProgress(userId, uniqueQuizId)
            val currentIndex = progress?.currentQuestionIndex ?: 0
            
            _quizState.update { 
                it.copy(
                    userAnswers = progress?.userAnswers ?: emptyMap(),
                    score = progress?.score ?: 0,
                    currentQuestionIndex = currentIndex,
                    completed = progress?.completed ?: false
                )
            }
            
            // CRITICAL FIX: Update the current quiz to match the saved progress index
            val allQuestions = _allQuestions.value
            if (allQuestions.isNotEmpty() && currentIndex < allQuestions.size) {
                _currentQuiz.value = allQuestions[currentIndex]
                println("✅ QuizViewModel: Restored quiz to question ${currentIndex + 1}/${allQuestions.size}")
            }
            // Mark as started so subsequent currentQuiz changes (e.g., Next) won't re-run this
            hasStarted = true
        }
    }

    fun selectAnswer(answer: String) {
        _currentQuiz.value?.let { quiz ->
            val currentIndex = _quizState.value.currentQuestionIndex
            val isCorrect = answer == quiz.answer
            val newScore = if (isCorrect) _quizState.value.score + 1 else _quizState.value.score
            
            // Get the current Firebase question for unique ID tracking
            val allQuestions = _allQuestions.value
            val currentFirebaseQuestion = if (currentIndex < allQuestions.size) allQuestions[currentIndex] else null
            
            _quizState.update { state ->
                val updatedUserAnswers = if (currentFirebaseQuestion != null) {
                    // Use unique Firebase question ID as key
                    state.userAnswers + (currentFirebaseQuestion.firebaseId to answer)
                } else {
                    // Fallback to index-based tracking
                    state.userAnswers + (currentIndex.toString() to answer)
                }
                
                val updatedQuestionAnswers = if (currentFirebaseQuestion != null) {
                    // Enhanced tracking with unique question ID
                    val questionAnswer = QuestionAnswer(
                        questionId = currentFirebaseQuestion.firebaseId,
                        selectedAnswer = answer,
                        isCorrect = isCorrect,
                        timeSpent = 0, // TODO: Implement time tracking
                        answeredAt = java.util.Date()
                    )
                    state.questionAnswers + (currentFirebaseQuestion.firebaseId to questionAnswer)
                } else {
                    state.questionAnswers
                }
                
                state.copy(
                    selectedAnswer = answer,
                    isAnswerSelected = true,
                    isAnswerCorrect = isCorrect,
                    score = newScore,
                    userAnswers = updatedUserAnswers,
                    questionAnswers = updatedQuestionAnswers
                )
            }
            
            println("✅ QuizViewModel: Answer selected for question ${currentFirebaseQuestion?.firebaseId ?: currentIndex} - Answer: $answer, Correct: $isCorrect")
            saveProgress()
        }
    }

    fun nextQuestion() {
        val currentState = _quizState.value
        val allQuestions = _allQuestions.value
        val nextIndex = currentState.currentQuestionIndex + 1
        
        if (nextIndex < allQuestions.size) {
            // Move to next question
            _currentQuiz.value = allQuestions[nextIndex]
            _quizState.update { 
                it.copy(
                    currentQuestionIndex = nextIndex,
                    selectedAnswer = "",
                    isAnswerSelected = false,
                    isAnswerCorrect = false
                )
            }
            saveProgress()
        } else {
            // Quiz completed
            _quizState.update { it.copy(completed = true) }
            saveProgress(true)
        }
    }

    private fun saveProgress(isComplete: Boolean = false) {
        viewModelScope.launch {
            try {
                val quiz = _currentQuiz.value ?: return@launch
                val state = _quizState.value
                val userId = Firebase.auth.currentUser?.uid ?: return@launch
                
                // Ensure we have a valid quiz ID
                val uniqueQuizId = currentQuizId.let { id ->
                    when {
                        !id.isNullOrEmpty() -> id
                        quiz.firebaseId.isNotEmpty() -> quiz.firebaseId
                        else -> quiz.id.toString()
                    }
                }
                
                if (uniqueQuizId.isBlank()) {
                    println("❌ QuizViewModel: Cannot save progress - no valid quiz ID found")
                    return@launch
                }
                
                val finalCompleted = isComplete || state.completed
                
                val progress = QuizProgress(
                    userId = userId, // Set the userId
                    quizId = uniqueQuizId,
                    score = state.score,
                    currentQuestionIndex = state.currentQuestionIndex,
                    userAnswers = state.userAnswers,
                    questionAnswers = state.questionAnswers,
                    completed = finalCompleted,
                    lastUpdated = Date() // Use Date object instead of timestamp
                )
                
                // Debug logging
                println("\n💾 QuizViewModel: Saving progress...")
                println("   - User ID: $userId")
                println("   - Quiz ID: $uniqueQuizId")
                println("   - Current Question: ${state.currentQuestionIndex + 1}/${state.totalQuestions}")
                println("   - Score: ${state.score}/${state.totalQuestions}")
                println("   - Completed: $finalCompleted")
                println("   - User Answers: ${state.userAnswers.size}")
                println("   - Question Answers: ${state.questionAnswers.size}")
                
                // Save progress to Firestore
                progressRepository.saveQuizProgress(userId, uniqueQuizId, progress)
                
                // Verify the save
                val savedProgress = progressRepository.getQuizProgress(userId, uniqueQuizId)
                if (savedProgress != null) {
                    println("✅ QuizViewModel: Progress verified in Firestore")
                    println("   - Saved Score: ${savedProgress.score}")
                    println("   - Saved Progress: ${savedProgress.currentQuestionIndex + 1}/${state.totalQuestions}")
                } else {
                    println("⚠️ QuizViewModel: Progress save verification failed")
                }
            } catch (e: Exception) {
                println("❌ QuizViewModel: Error saving progress: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    fun resetQuiz() {
        _currentQuiz.value?.let { quiz ->
            _quizState.value = QuizState()
            saveProgress(false)
        }
    }
}
