package com.example.prayasnow.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.viewmodel.QuizViewModel

@Composable
fun QuizResultScreen(
    quizId: String,
    viewModel: QuizViewModel = hiltViewModel(),
    onRetry: () -> Unit,
    onBackToQuizzes: () -> Unit
) {
    val quiz by viewModel.currentQuiz.collectAsState()
    val quizState by viewModel.quizState.collectAsState()
    
    LaunchedEffect(quizId) {
        if (quiz == null) {
            viewModel.loadQuiz(quizId)
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Text(
            text = "Quiz Completed!",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Score Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Your Score",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = "${quizState.score} / 1",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                val percentage = if (quiz != null) {
                    (quizState.score.toFloat() / 1) * 100
                } else 0f
                
                Text(
                    text = "${percentage.toInt()}%",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                val message = when {
                    percentage >= 80 -> "Excellent! 🎉"
                    percentage >= 60 -> "Good job! 👍"
                    percentage >= 40 -> "Not bad! 😊"
                    else -> "Keep practicing! 💪"
                }
                
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Review Section
        Text(
            text = "Review Answers",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Question Result (single question)
        quiz?.let { singleQuiz ->
            val userAnswer = quizState.userAnswers["0"]
            val isCorrect = userAnswer == singleQuiz.answer
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isCorrect) {
                        Color(0xFFE8F5E9)
                    } else {
                        Color(0xFFFFEBEE)
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    // Question
                    Text(
                        text = "1. ${singleQuiz.question}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                            
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            // User's Answer
                            Text(
                                text = "Your answer: $userAnswer",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCorrect) Color(0xFF2E7D32) else Color(0xFFC62828)
                            )
                            
                            // Correct Answer (if wrong)
                            if (!isCorrect) {
                                Text(
                                    text = "Correct answer: ${singleQuiz.answer}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                            
                            // Explanation
                            if (singleQuiz.explanation.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "💡 ${singleQuiz.explanation}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF616161)
                                )
                            }
                }
            }
        }
        
        // Bottom Buttons
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Retry Button
            Button(
                onClick = {
                    viewModel.resetQuiz()
                    onRetry()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Try Again")
            }
            
            // Back to Quizzes Button
            OutlinedButton(
                onClick = onBackToQuizzes,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Back to Quizzes")
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
    }
}
