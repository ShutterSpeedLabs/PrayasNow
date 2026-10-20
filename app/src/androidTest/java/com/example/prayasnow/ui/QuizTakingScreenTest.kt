package com.example.prayasnow.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.compose.rememberNavController
import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.data.Question
import com.example.prayasnow.viewmodel.QuizViewModel
import org.junit.Rule
import org.junit.Test

@ExperimentalTestApi
class QuizTakingScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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

    @Test
    fun whenScreenLoaded_showFirstQuestion() {
        // Given
        val viewModel = mockViewModel()
        
        // When
        composeTestRule.setContent {
            QuizTakingScreen(
                quizId = "test_quiz_1",
                onQuizCompleted = {},
                onBackPressed = {},
                viewModel = viewModel
            )
        }
        
        // Then
        composeTestRule.onNodeWithText("Question 1/2").assertIsDisplayed()
        composeTestRule.onNodeWithText("What is 2+2?").assertIsDisplayed()
        composeTestRule.onNodeWithText("3").assertIsDisplayed()
        composeTestRule.onNodeWithText("4").assertIsDisplayed()
        composeTestRule.onNodeWithText("5").assertIsDisplayed()
    }

    @Test
    fun whenAnswerSelected_showFeedback() {
        // Given
        val viewModel = mockViewModel()
        
        composeTestRule.setContent {
            QuizTakingScreen(
                quizId = "test_quiz_1",
                onQuizCompleted = {},
                onBackPressed = {},
                viewModel = viewModel
            )
        }
        
        // When - Select correct answer
        composeTestRule.onNodeWithText("4").performClick()
        
        // Then
        composeTestRule.onNodeWithText("Correct! 🎉").assertIsDisplayed()
        composeTestRule.onNodeWithText("2+2 equals 4").assertIsDisplayed()
        composeTestRule.onNodeWithText("Next Question").assertIsDisplayed()
    }

    @Test
    fun whenAllQuestionsAnswered_navigateToResults() {
        // Given
        var quizCompleted = false
        val viewModel = mockViewModel()
        
        composeTestRule.setContent {
            QuizTakingScreen(
                quizId = "test_quiz_1",
                onQuizCompleted = { quizCompleted = true },
                onBackPressed = {},
                viewModel = viewModel
            )
        }
        
        // When - Answer first question
        composeTestRule.onNodeWithText("4").performClick()
        composeTestRule.onNodeWithText("Next Question").performClick()
        
        // Answer second (last) question
        composeTestRule.onNodeWithText("Paris").performClick()
        composeTestRule.onNodeWithText("Finish Quiz").performClick()
        
        // Then
        assert(quizCompleted)
    }

    @Test
    fun whenBackButtonPressed_navigateBack() {
        // Given
        var backPressed = false
        val viewModel = mockViewModel()
        
        composeTestRule.setContent {
            QuizTakingScreen(
                quizId = "test_quiz_1",
                onQuizCompleted = {},
                onBackPressed = { backPressed = true },
                viewModel = viewModel
            )
        }
        
        // When
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        
        // Then
        assert(backPressed)
    }

    @Test
    fun whenAnswerSelected_cannotSelectAnotherAnswer() {
        // Given
        val viewModel = mockViewModel()
        
        composeTestRule.setContent {
            QuizTakingScreen(
                quizId = "test_quiz_1",
                onQuizCompleted = {},
                onBackPressed = {},
                viewModel = viewModel
            )
        }
        
        // When - Select an answer
        composeTestRule.onNodeWithText("4").performClick()
        
        // Then - Other options should be disabled
        composeTestRule.onNodeWithText("3")
            .assertIsNotEnabled()
        composeTestRule.onNodeWithText("5")
            .assertIsNotEnabled()
    }

    private fun mockViewModel(): QuizViewModel {
        return object : QuizViewModel(
            quizRepository = mockk(relaxed = true),
            progressRepository = mockk(relaxed = true)
        ) {
            override val currentQuiz = mutableStateOf(testQuiz)
            
            override fun selectAnswer(answer: String) {
                // Mock the answer selection
                _quizState.value = _quizState.value.copy(
                    isAnswerSelected = true,
                    isAnswerCorrect = answer == currentQuiz.value?.questions?.get(0)?.answer,
                    score = if (answer == currentQuiz.value?.questions?.get(0)?.answer) 1 else 0
                )
            }
            
            override fun nextQuestion() {
                // Mock moving to next question
                val currentIndex = _quizState.value.currentQuestionIndex
                if (currentIndex < (currentQuiz.value?.questions?.size?.minus(1) ?: 0)) {
                    _quizState.value = _quizState.value.copy(
                        currentQuestionIndex = currentIndex + 1,
                        isAnswerSelected = false,
                        isAnswerCorrect = false
                    )
                } else {
                    // Quiz completed
                    _quizState.value = _quizState.value.copy(completed = true)
                }
            }
        }
    }
}
