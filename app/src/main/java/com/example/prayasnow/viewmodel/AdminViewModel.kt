package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.AdminScreen
import com.example.prayasnow.data.FirebaseQuestion
import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.data.FirebaseSubject
import com.example.prayasnow.data.QuestionForm
import com.example.prayasnow.data.QuizForm
import com.example.prayasnow.data.SubjectForm
import com.example.prayasnow.repository.AuthRepository
import com.example.prayasnow.repository.FirebaseQuizDataRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Drives the admin panel: subject, quiz and question authoring. */
@HiltViewModel
class AdminViewModel @Inject constructor(
    private val contentRepository: FirebaseQuizDataRepository,
    private val authRepository: AuthRepository,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _isCheckingAccess = MutableStateFlow(true)
    val isCheckingAccess: StateFlow<Boolean> = _isCheckingAccess.asStateFlow()

    private val _hasAdminAccess = MutableStateFlow(false)
    val hasAdminAccess: StateFlow<Boolean> = _hasAdminAccess.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    /** Emits once per successful save so the open dialog can dismiss itself. */
    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved: SharedFlow<Unit> = _saved.asSharedFlow()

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

    private var subjectQuizzesJob: Job? = null

    init {
        checkAdminAccess()
        loadData()
    }

    // ==================== ACCESS ====================

    private fun checkAdminAccess() {
        viewModelScope.launch {
            val uid = auth.currentUser?.uid
            _hasAdminAccess.value = uid != null && authRepository.isAdmin(uid)
            _isCheckingAccess.value = false
        }
    }

    // ==================== DATA ====================

    private fun loadData() {
        viewModelScope.launch {
            contentRepository.getSubjectsFlow()
                .catch { _errorMessage.value = "Failed to load subjects: ${it.message}" }
                .collect { _subjects.value = it }
        }
        viewModelScope.launch {
            contentRepository.getAllQuizzesFlow()
                .catch { _errorMessage.value = "Failed to load quizzes: ${it.message}" }
                .collect { _allQuizzes.value = it }
        }
        viewModelScope.launch {
            contentRepository.getAllQuestionsFlow()
                .catch { _errorMessage.value = "Failed to load questions: ${it.message}" }
                .collect { _allQuestions.value = it }
        }
    }

    fun selectSubject(subject: FirebaseSubject) {
        _selectedSubject.value = subject
        subjectQuizzesJob?.cancel()
        subjectQuizzesJob = viewModelScope.launch {
            contentRepository.getQuizzesFlow(subject.id)
                .catch { _errorMessage.value = "Failed to load quizzes: ${it.message}" }
                .collect { _subjectQuizzes.value = it }
        }
    }

    fun clearSelection() {
        subjectQuizzesJob?.cancel()
        _selectedSubject.value = null
        _subjectQuizzes.value = emptyList()
    }

    fun setAdminScreen(screen: AdminScreen) {
        _adminScreen.value = screen
        clearMessages()
    }

    // ==================== SUBJECTS ====================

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
        if (!validateSubjectForm()) return
        viewModelScope.launch {
            _isLoading.value = true
            clearMessages()
            try {
                val form = _currentSubjectForm.value
                if (_isEditMode.value) {
                    contentRepository.updateSubject(form.toFirebaseSubject())
                    _successMessage.value = "Subject updated."
                } else {
                    contentRepository.createSubject(form.toFirebaseSubject())
                    _successMessage.value = "Subject created."
                }
                notifySaved()
            } catch (e: Exception) {
                _errorMessage.value = "Could not save subject: ${e.message}"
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
                contentRepository.deleteSubject(subject.id)
                if (_selectedSubject.value?.id == subject.id) clearSelection()
                _successMessage.value = "Subject deactivated."
            } catch (e: Exception) {
                _errorMessage.value = "Could not deactivate subject: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun validateSubjectForm(): Boolean {
        val form = _currentSubjectForm.value
        if (form.name.isBlank()) {
            _errorMessage.value = "Subject name is required."
            return false
        }
        if (form.description.isBlank()) {
            _errorMessage.value = "Subject description is required."
            return false
        }
        return true
    }

    // ==================== QUIZZES ====================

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
        if (!validateQuizForm()) return
        viewModelScope.launch {
            _isLoading.value = true
            clearMessages()
            try {
                val form = _currentQuizForm.value
                if (_isEditMode.value) {
                    contentRepository.updateQuiz(form.toFirebaseQuiz())
                    _successMessage.value = "Quiz updated."
                } else {
                    contentRepository.createQuiz(form.toFirebaseQuiz())
                    _successMessage.value = "Quiz created. Add questions to it next."
                }
                notifySaved()
            } catch (e: Exception) {
                _errorMessage.value = "Could not save quiz: ${e.message}"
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
                contentRepository.deleteQuiz(quiz.id)
                _successMessage.value = "Quiz deactivated."
            } catch (e: Exception) {
                _errorMessage.value = "Could not deactivate quiz: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun validateQuizForm(): Boolean {
        val form = _currentQuizForm.value
        if (form.title.isBlank()) {
            _errorMessage.value = "Quiz title is required."
            return false
        }
        if (form.description.isBlank()) {
            _errorMessage.value = "Quiz description is required."
            return false
        }
        if (form.subjectId.isBlank()) {
            _errorMessage.value = "Choose the subject this quiz belongs to."
            return false
        }
        if (form.timeLimit <= 0) {
            _errorMessage.value = "Time limit must be at least 1 minute."
            return false
        }
        return true
    }

    // ==================== QUESTIONS ====================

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
        if (!validateQuestionForm()) return
        viewModelScope.launch {
            _isLoading.value = true
            clearMessages()
            try {
                val question = _currentQuestionForm.value.toFirebaseQuestion()
                if (_isEditMode.value) {
                    contentRepository.updateQuestion(question)
                    _successMessage.value = "Question updated."
                } else {
                    contentRepository.createQuestion(question)
                    _successMessage.value = "Question added to the quiz."
                }
                notifySaved()
            } catch (e: Exception) {
                _errorMessage.value = "Could not save question: ${e.message}"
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
                contentRepository.deleteQuestion(question)
                _successMessage.value = "Question deactivated."
            } catch (e: Exception) {
                _errorMessage.value = "Could not deactivate question: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun validateQuestionForm(): Boolean {
        val form = _currentQuestionForm.value
        if (form.quizId.isBlank()) {
            _errorMessage.value = "Choose the quiz this question belongs to."
            return false
        }
        if (form.question.isBlank()) {
            _errorMessage.value = "Question text is required."
            return false
        }

        val options = form.options.map { it.trim() }.filter { it.isNotEmpty() }
        if (options.size < 2) {
            _errorMessage.value = "At least two options are required."
            return false
        }
        if (options.size != options.distinct().size) {
            _errorMessage.value = "Options must be different from each other."
            return false
        }

        // Grading compares option text, so the key has to be one of the options.
        val correct = form.correctAnswer.trim()
        if (correct.isEmpty() || options.none { it == correct }) {
            _errorMessage.value = "Mark one of the options as the correct answer."
            return false
        }
        if (form.points !in 1..100) {
            _errorMessage.value = "Points must be between 1 and 100."
            return false
        }
        return true
    }

    // ==================== UTILITY ====================

    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
    }

    fun cancelEdit() {
        _currentSubjectForm.value = SubjectForm()
        _currentQuizForm.value = QuizForm()
        _currentQuestionForm.value = QuestionForm()
        _isEditMode.value = false
        // Keep a success message visible after the dialog closes; only a stale
        // validation error is cleared.
        _errorMessage.value = null
    }

    fun getDifficultyLevels(): List<String> = listOf("EASY", "MEDIUM", "HARD")

    fun getAvailableSubjects(): List<FirebaseSubject> = _subjects.value

    private fun notifySaved() {
        if (_saved.subscriptionCount.value > 0) _saved.tryEmit(Unit)
    }
}
