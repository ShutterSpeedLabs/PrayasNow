package com.example.prayasnow.viewmodel

import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.data.Question
import com.example.prayasnow.data.QuizState
import com.example.prayasnow.repository.ProgressRepository
import com.example.prayasnow.repository.QuizRepository
import io.mockk.*
import io.mockk.impl.annotations.MockK
import io.mockk.junit4.MockKRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.util.*

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(JUnit4::class)
class QuizViewModelTest {

    @get:Rule
    val mockkRule = MockKRule(this)

    @MockK
    private lateinit var quizRepository: QuizRepository

    @MockK
    private lateinit var progressRepository: ProgressRepository

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: QuizViewModel

    private val testQuiz = FirebaseQuiz(
        id = "test_quiz_1",
        title = "Test Quiz",
        description = "A test quiz",
        subject = "test",
        difficulty = "easy",
        timeLimit = 600,
        questions = listOf(
            Question(
                question = "What is 2+2?",
                options = listOf("3", "4", "5"),
                answer = "4",
                explanation = "2+2 equals 4"
            ),
            Question(
                question = "What is the capital of France?",
                options = listOf("London", "Berlin", "Paris"),
                answer = "Paris",
                explanation = "Paris is the capital of France"
            )
        )
    )

    @Before
    fun setup() {
        MockKAnnotations.init(this)
        Dispatchers.setMain(testDispatcher)
        
        coEvery { quizRepository.getQuiz(any()) } returns testQuiz
        coEvery { progressRepository.getQuizProgress(any()) } returns null
        coEvery { progressRepository.saveQuizProgress(any(), any(), any()) } returns Unit
        
        viewModel = QuizViewModel(quizRepository, progressRepository, testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun `loadQuiz should update currentQuiz and reset state`() = runTest {
        // When
        viewModel.loadQuiz("test_quiz_1")
        
        // Then
        assertEquals(testQuiz, viewModel.currentQuiz.value)
        assertEquals(0, viewModel.quizState.value.currentQuestionIndex)
        assertEquals(0, viewModel.quizState.value.score)
        assertFalse(viewModel.quizState.value.completed)
    }

    @Test
    fun `selectAnswer should update state when answer is correct`() = runTest {
        // Given
        viewModel.loadQuiz("test_quiz_1")
        
        // When
        viewModel.selectAnswer("4")
        
        // Then
        assertTrue(viewModel.quizState.value.isAnswerSelected)
        assertTrue(viewModel.quizState.value.isAnswerCorrect)
        assertEquals(1, viewModel.quizState.value.score)
    }

    @Test
    fun `selectAnswer should update state when answer is incorrect`() = runTest {
        // Given
        viewModel.loadQuiz("test_quiz_1")
        
        // When
        viewModel.selectAnswer("3") // Incorrect answer
        
        // Then
        assertTrue(viewModel.quizState.value.isAnswerSelected)
        assertFalse(viewModel.quizState.value.isAnswerCorrect)
        assertEquals(0, viewModel.quizState.value.score)
    }

    @Test
    fun `nextQuestion should move to next question`() = runTest {
        // Given
        viewModel.loadQuiz("test_quiz_1")
        
        // When
        viewModel.nextQuestion()
        
        // Then
        assertEquals(1, viewModel.quizState.value.currentQuestionIndex)
    }

    @Test
    fun `nextQuestion on last question should complete quiz`() = runTest {
        // Given
        viewModel.loadQuiz("test_quiz_1")
        viewModel.nextQuestion() // Move to last question
        
        // When
        viewModel.nextQuestion() // Complete quiz
        
        // Then
        assertTrue(viewModel.quizState.value.completed)
        verify(exactly = 1) { progressRepository.saveQuizProgress(any(), any(), any()) }
    }

    @Test
    fun `resetQuiz should reset state`() = runTest {
        // Given
        viewModel.loadQuiz("test_quiz_1")
        viewModel.selectAnswer("4")
        viewModel.nextQuestion()
        
        // When
        viewModel.resetQuiz()
        
        // Then
        assertEquals(0, viewModel.quizState.value.currentQuestionIndex)
        assertEquals(0, viewModel.quizState.value.score)
        assertFalse(viewModel.quizState.value.completed)
        assertFalse(viewModel.quizState.value.isAnswerSelected)
    }

    @Test
    fun `loadProgress should restore previous progress`() = runTest {
        // Given
        val savedProgress = QuizState(
            currentQuestionIndex = 1,
            score = 1,
            userAnswers = mapOf(0 to "4"),
            completed = false
        )
        
        coEvery { progressRepository.getQuizProgress(any()) } returns savedProgress
        
        // When
        viewModel.loadQuiz("test_quiz_1")
        
        // Then
        assertEquals(1, viewModel.quizState.value.currentQuestionIndex)
        assertEquals(1, viewModel.quizState.value.score)
        assertEquals("4", viewModel.quizState.value.userAnswers[0])
    }
}
