package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.*
import com.example.prayasnow.repository.FirebaseQuizDataRepository
import com.example.prayasnow.utils.FirebaseSeeder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FirebaseQuizViewModel @Inject constructor(
    private val firebaseQuizRepository: FirebaseQuizDataRepository,
    private val firebaseSeeder: FirebaseSeeder
) : ViewModel() {
    
    // State flows for real-time data
    private val _subjects = MutableStateFlow<List<FirebaseSubject>>(emptyList())
    val subjects: StateFlow<List<FirebaseSubject>> = _subjects.asStateFlow()
    
    private val _quizzes = MutableStateFlow<List<FirebaseQuiz>>(emptyList())
    val quizzes: StateFlow<List<FirebaseQuiz>> = _quizzes.asStateFlow()
    
    private val _questions = MutableStateFlow<List<FirebaseQuestion>>(emptyList())
    val questions: StateFlow<List<FirebaseQuestion>> = _questions.asStateFlow()
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    
    private val _isDatabaseSeeded = MutableStateFlow(false)
    val isDatabaseSeeded: StateFlow<Boolean> = _isDatabaseSeeded.asStateFlow()
    
    init {
        // Start real-time listeners for subjects
        startSubjectsListener()
    }
    
    private fun startSubjectsListener() {
        viewModelScope.launch {
            firebaseQuizRepository.getSubjectsFlow()
                .catch { e ->
                    println("❌ Error in subjects flow: ${e.message}")
                    _error.value = "Failed to load subjects: ${e.message}"
                }
                .collect { subjectsList ->
                    _subjects.value = subjectsList
                    println("🔄 Subjects updated: ${subjectsList.size} subjects")
                    
                    // Check if database needs seeding
                    if (subjectsList.isEmpty() && !_isDatabaseSeeded.value) {
                        seedDatabaseIfNeeded()
                    }
                }
        }
    }
    
    fun loadQuizzesForSubject(subjectId: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                
                // Start real-time listener for quizzes
                firebaseQuizRepository.getQuizzesFlow(subjectId)
                    .catch { e ->
                        println("❌ Error in quizzes flow: ${e.message}")
                        _error.value = "Failed to load quizzes: ${e.message}"
                    }
                    .collect { quizzesList ->
                        _quizzes.value = quizzesList
                        println("🔄 Quizzes updated for $subjectId: ${quizzesList.size} quizzes")
                    }
            } catch (e: Exception) {
                println("❌ Error loading quizzes for subject $subjectId: ${e.message}")
                _error.value = "Failed to load quizzes: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun loadQuestionsForQuiz(questionIds: List<String>) {
        if (questionIds.isEmpty()) {
            _questions.value = emptyList()
            return
        }
        
        viewModelScope.launch {
            try {
                _isLoading.value = true
                
                // Start real-time listener for questions
                firebaseQuizRepository.getQuestionsFlow(questionIds)
                    .catch { e ->
                        println("❌ Error in questions flow: ${e.message}")
                        _error.value = "Failed to load questions: ${e.message}"
                    }
                    .collect { questionsList ->
                        _questions.value = questionsList
                        println("🔄 Questions updated: ${questionsList.size} questions")
                    }
            } catch (e: Exception) {
                println("❌ Error loading questions: ${e.message}")
                _error.value = "Failed to load questions: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    suspend fun getQuiz(quizId: String): FirebaseQuiz? {
        return try {
            firebaseQuizRepository.getQuiz(quizId)
        } catch (e: Exception) {
            println("❌ Error getting quiz $quizId: ${e.message}")
            _error.value = "Failed to get quiz: ${e.message}"
            null
        }
    }
    
    suspend fun getQuestions(questionIds: List<String>): List<FirebaseQuestion> {
        return try {
            firebaseQuizRepository.getQuestions(questionIds)
        } catch (e: Exception) {
            println("❌ Error getting questions: ${e.message}")
            _error.value = "Failed to get questions: ${e.message}"
            emptyList()
        }
    }
    
    fun seedDatabaseIfNeeded() {
        if (_isDatabaseSeeded.value) return
        
        viewModelScope.launch {
            try {
                _isLoading.value = true
                println("🌱 Seeding Firebase database...")
                
                firebaseSeeder.seedDatabase()
                _isDatabaseSeeded.value = true
                
                println("✅ Database seeding completed")
            } catch (e: Exception) {
                println("❌ Error seeding database: ${e.message}")
                _error.value = "Failed to seed database: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun clearError() {
        _error.value = null
    }
    
    // Methods for creating/updating quiz data (for admin functionality)
    suspend fun createQuiz(quiz: FirebaseQuiz): String? {
        return try {
            firebaseQuizRepository.createQuiz(quiz)
        } catch (e: Exception) {
            println("❌ Error creating quiz: ${e.message}")
            _error.value = "Failed to create quiz: ${e.message}"
            null
        }
    }
    
    suspend fun createQuestion(question: FirebaseQuestion): String? {
        return try {
            firebaseQuizRepository.createQuestion(question)
        } catch (e: Exception) {
            println("❌ Error creating question: ${e.message}")
            _error.value = "Failed to create question: ${e.message}"
            null
        }
    }
    
    suspend fun updateQuiz(quiz: FirebaseQuiz) {
        try {
            firebaseQuizRepository.updateQuiz(quiz)
        } catch (e: Exception) {
            println("❌ Error updating quiz: ${e.message}")
            _error.value = "Failed to update quiz: ${e.message}"
        }
    }
    
    suspend fun updateQuestion(question: FirebaseQuestion) {
        try {
            firebaseQuizRepository.updateQuestion(question)
        } catch (e: Exception) {
            println("❌ Error updating question: ${e.message}")
            _error.value = "Failed to update question: ${e.message}"
        }
    }
    
    // Quiz attempt methods
    suspend fun createQuizAttempt(attempt: FirebaseQuizAttempt): String? {
        return try {
            firebaseQuizRepository.createQuizAttempt(attempt)
        } catch (e: Exception) {
            println("❌ Error creating quiz attempt: ${e.message}")
            _error.value = "Failed to create quiz attempt: ${e.message}"
            null
        }
    }
    
    suspend fun updateQuizAttempt(attempt: FirebaseQuizAttempt) {
        try {
            firebaseQuizRepository.updateQuizAttempt(attempt)
        } catch (e: Exception) {
            println("❌ Error updating quiz attempt: ${e.message}")
            _error.value = "Failed to update quiz attempt: ${e.message}"
        }
    }
    
    suspend fun getUserQuizAttempts(userId: String): List<FirebaseQuizAttempt> {
        return try {
            firebaseQuizRepository.getUserQuizAttempts(userId)
        } catch (e: Exception) {
            println("❌ Error getting user quiz attempts: ${e.message}")
            _error.value = "Failed to get quiz attempts: ${e.message}"
            emptyList()
        }
    }
}
