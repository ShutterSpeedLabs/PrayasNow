package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.*
import com.example.prayasnow.repository.AuthRepository
import com.example.prayasnow.repository.FirebaseQuizDataRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for admin operations - managing subjects, quizzes, and questions with Firebase
 */
@HiltViewModel
class AdminViewModel @Inject constructor(
    private val firebaseQuizRepository: FirebaseQuizDataRepository,
    private val authRepository: AuthRepository,
    private val auth: FirebaseAuth
) : ViewModel() {
    
    // Admin access control
    private val _hasAdminAccess = MutableStateFlow(false)
    val hasAdminAccess: StateFlow<Boolean> = _hasAdminAccess.asStateFlow()
    
    // UI State
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    
    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()
    
    // Data State
    private val _subjects = MutableStateFlow<List<FirebaseSubject>>(emptyList())
    val subjects: StateFlow<List<FirebaseSubject>> = _subjects.asStateFlow()
    
    private val _allQuizzes = MutableStateFlow<List<FirebaseQuiz>>(emptyList())
    val allQuizzes: StateFlow<List<FirebaseQuiz>> = _allQuizzes.asStateFlow()
    
    private val _allQuestions = MutableStateFlow<List<FirebaseQuestion>>(emptyList())
    val allQuestions: StateFlow<List<FirebaseQuestion>> = _allQuestions.asStateFlow()
    
    private val _selectedSubject = MutableStateFlow<FirebaseSubject?>(null)
    val selectedSubject: StateFlow<FirebaseSubject?> = _selectedSubject.asStateFlow()
    
    private val _subjectQuizzes = MutableStateFlow<List<FirebaseQuiz>>(emptyList())
    val subjectQuizzes: StateFlow<List<FirebaseQuiz>> = _subjectQuizzes.asStateFlow()
    
    // Form State
    private val _currentSubjectForm = MutableStateFlow(SubjectForm())
    val currentSubjectForm: StateFlow<SubjectForm> = _currentSubjectForm.asStateFlow()
    
    private val _currentQuizForm = MutableStateFlow(QuizForm())
    val currentQuizForm: StateFlow<QuizForm> = _currentQuizForm.asStateFlow()
    
    private val _currentQuestionForm = MutableStateFlow(QuestionForm())
    val currentQuestionForm: StateFlow<QuestionForm> = _currentQuestionForm.asStateFlow()
    
    private val _isEditMode = MutableStateFlow(false)
    val isEditMode: StateFlow<Boolean> = _isEditMode.asStateFlow()
    
    private val _adminScreen = MutableStateFlow(AdminScreen.SUBJECTS)
    val adminScreen: StateFlow<AdminScreen> = _adminScreen.asStateFlow()
    
    init {
        checkAdminAccess()
        loadData()
    }
    
    // ==================== ADMIN ACCESS ====================
    
    private fun checkAdminAccess() {
        viewModelScope.launch {
            val uid = auth.currentUser?.uid
            _hasAdminAccess.value = uid != null && authRepository.isAdmin(uid)
        }
    }
    
    // ==================== DATA LOADING ====================
    
    private fun loadData() {
        viewModelScope.launch {
            try {
                // Load subjects with real-time updates
                firebaseQuizRepository.getSubjectsFlow().collect { subjectList ->
                    _subjects.value = subjectList.filter { it.isActive }
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load subjects: ${e.message}"
            }
        }
        
        viewModelScope.launch {
            try {
                // Load all questions
                val questions = firebaseQuizRepository.getAllQuestionsFlow()
                questions.collect { questionList ->
                    _allQuestions.value = questionList
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load questions: ${e.message}"
            }
        }
    }
    
    fun selectSubject(subject: FirebaseSubject) {
        _selectedSubject.value = subject
        loadQuizzesForSubject(subject.id)
    }
    
    private fun loadQuizzesForSubject(subjectId: String) {
        viewModelScope.launch {
            try {
                firebaseQuizRepository.getQuizzesFlow(subjectId).collect { quizList ->
                    _subjectQuizzes.value = quizList
                    _allQuizzes.value = quizList
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load quizzes: ${e.message}"
            }
        }
    }
    
    fun clearSelection() {
        _selectedSubject.value = null
        _subjectQuizzes.value = emptyList()
    }
    
    fun setAdminScreen(screen: AdminScreen) {
        _adminScreen.value = screen
        clearMessages()
    }
    
    // ==================== SUBJECT OPERATIONS ====================
    
    fun startAddingSubject() {
        _currentSubjectForm.value = SubjectForm()
        _isEditMode.value = false
        clearMessages()
    }
    
    fun startEditingSubject(subject: FirebaseSubject) {
        _currentSubjectForm.value = SubjectForm.fromFirebaseSubject(subject)
        _isEditMode.value = true
        clearMessages()
    }
    
    fun updateSubjectForm(form: SubjectForm) {
        _currentSubjectForm.value = form
    }
    
    fun saveSubject() {
        viewModelScope.launch {
            if (!validateSubjectForm()) return@launch
            
            _isLoading.value = true
            clearMessages()
            
            try {
                val form = _currentSubjectForm.value
                val firebaseSubject = form.toFirebaseSubject()
                
                if (_isEditMode.value) {
                    firebaseQuizRepository.updateSubject(firebaseSubject)
                    _successMessage.value = "Subject updated successfully"
                } else {
                    firebaseQuizRepository.createSubject(firebaseSubject)
                    _successMessage.value = "Subject created successfully"
                }
                
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save subject: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun deleteSubject(subject: FirebaseSubject) {
        viewModelScope.launch {
            _isLoading.value = true
            clearMessages()
            
            try {
                firebaseQuizRepository.deleteSubject(subject.id)
                _successMessage.value = "Subject deleted successfully"
                if (_selectedSubject.value?.id == subject.id) {
                    clearSelection()
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to delete subject: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    private fun validateSubjectForm(): Boolean {
        val form = _currentSubjectForm.value
        
        if (form.name.isBlank()) {
            _errorMessage.value = "Subject name is required"
            return false
        }
        
        if (form.description.isBlank()) {
            _errorMessage.value = "Subject description is required"
            return false
        }
        
        return true
    }
    
    // ==================== QUIZ OPERATIONS ====================
    
    fun startAddingQuiz(subjectId: String) {
        _currentQuizForm.value = QuizForm(subjectId = subjectId)
        _isEditMode.value = false
        clearMessages()
    }
    
    fun startEditingQuiz(quiz: FirebaseQuiz) {
        _currentQuizForm.value = QuizForm.fromFirebaseQuiz(quiz)
        _isEditMode.value = true
        clearMessages()
    }
    
    fun updateQuizForm(form: QuizForm) {
        _currentQuizForm.value = form
    }
    
    fun saveQuiz() {
        viewModelScope.launch {
            if (!validateQuizForm()) return@launch
            
            _isLoading.value = true
            clearMessages()
            
            try {
                val form = _currentQuizForm.value
                val firebaseQuiz = form.toFirebaseQuiz()
                
                if (_isEditMode.value) {
                    firebaseQuizRepository.updateQuiz(firebaseQuiz)
                    _successMessage.value = "Quiz updated successfully"
                } else {
                    firebaseQuizRepository.createQuiz(firebaseQuiz)
                    _successMessage.value = "Quiz created successfully"
                }
                
                _currentQuizForm.value = QuizForm()
                _isEditMode.value = false
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save quiz: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun deleteQuiz(quiz: FirebaseQuiz) {
        viewModelScope.launch {
            _isLoading.value = true
            clearMessages()
            
            try {
                firebaseQuizRepository.deleteQuiz(quiz.id)
                _successMessage.value = "Quiz deleted successfully"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to delete quiz: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    private fun validateQuizForm(): Boolean {
        val form = _currentQuizForm.value
        
        if (form.title.isBlank()) {
            _errorMessage.value = "Quiz title is required"
            return false
        }
        
        if (form.description.isBlank()) {
            _errorMessage.value = "Quiz description is required"
            return false
        }
        
        if (form.subjectId.isBlank()) {
            _errorMessage.value = "Subject selection is required"
            return false
        }
        
        if (form.timeLimit <= 0) {
            _errorMessage.value = "Time limit must be greater than 0"
            return false
        }
        
        return true
    }
    
    // ==================== QUESTION OPERATIONS ====================
    
    fun startAddingQuestion(quizId: String = "") {
        _currentQuestionForm.value = QuestionForm(quizId = quizId)
        _isEditMode.value = false
        clearMessages()
    }
    
    fun startEditingQuestion(question: FirebaseQuestion) {
        _currentQuestionForm.value = QuestionForm.fromFirebaseQuestion(question)
        _isEditMode.value = true
        clearMessages()
    }
    
    fun updateQuestionForm(form: QuestionForm) {
        _currentQuestionForm.value = form
    }
    
    fun saveQuestion() {
        viewModelScope.launch {
            if (!validateQuestionForm()) return@launch
            
            _isLoading.value = true
            clearMessages()
            
            try {
                val form = _currentQuestionForm.value
                val firebaseQuestion = form.toFirebaseQuestion()
                
                if (_isEditMode.value) {
                    firebaseQuizRepository.updateQuestion(firebaseQuestion)
                    _successMessage.value = "Question updated successfully"
                } else {
                    firebaseQuizRepository.createQuestion(firebaseQuestion)
                    _successMessage.value = "Question created successfully"
                }
                
                _currentQuestionForm.value = QuestionForm()
                _isEditMode.value = false
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save question: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun deleteQuestion(question: FirebaseQuestion) {
        viewModelScope.launch {
            _isLoading.value = true
            clearMessages()
            
            try {
                firebaseQuizRepository.deleteQuestion(question.id)
                _successMessage.value = "Question deleted successfully"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to delete question: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    private fun validateQuestionForm(): Boolean {
        val form = _currentQuestionForm.value
        
        if (form.question.isBlank()) {
            _errorMessage.value = "Question text is required"
            return false
        }
        
        val validOptions = form.options.filter { it.isNotBlank() }
        if (validOptions.size < 2) {
            _errorMessage.value = "At least 2 options are required"
            return false
        }
        
        if (form.correctAnswer.isBlank()) {
            _errorMessage.value = "Correct answer is required"
            return false
        }
        
        if (!validOptions.contains(form.correctAnswer)) {
            _errorMessage.value = "Correct answer must be one of the options"
            return false
        }
        
        return true
    }
    
    // ==================== UTILITY FUNCTIONS ====================
    
    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
    }
    
    fun cancelEdit() {
        _currentSubjectForm.value = SubjectForm()
        _currentQuizForm.value = QuizForm()
        _currentQuestionForm.value = QuestionForm()
        _isEditMode.value = false
        clearMessages()
    }
    
    fun getDifficultyLevels(): List<String> {
        return listOf("easy", "medium", "hard")
    }
    
    fun getAvailableSubjects(): List<FirebaseSubject> {
        return _subjects.value
    }
    
    fun getQuestionsForQuiz(quizId: String): List<FirebaseQuestion> {
        return _allQuestions.value.filter { it.quizId == quizId }
    }
    
    fun getAvailableQuestions(): List<FirebaseQuestion> {
        return _allQuestions.value.filter { it.isActive }
    }
}
