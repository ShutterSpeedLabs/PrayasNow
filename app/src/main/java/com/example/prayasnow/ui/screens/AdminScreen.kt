package com.example.prayasnow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.prayasnow.data.*
import com.example.prayasnow.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    adminViewModel: AdminViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToDebug: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val subjects by adminViewModel.subjects.collectAsStateWithLifecycle()
    val selectedSubject by adminViewModel.selectedSubject.collectAsStateWithLifecycle()
    val subjectQuizzes by adminViewModel.subjectQuizzes.collectAsStateWithLifecycle()
    val allQuestions by adminViewModel.allQuestions.collectAsStateWithLifecycle()
    val isLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    val errorMessage by adminViewModel.errorMessage.collectAsStateWithLifecycle()
    val successMessage by adminViewModel.successMessage.collectAsStateWithLifecycle()
    val adminScreen by adminViewModel.adminScreen.collectAsStateWithLifecycle()
    val hasAdminAccess by adminViewModel.hasAdminAccess.collectAsStateWithLifecycle()
    
    var showSubjectDialog by remember { mutableStateOf(false) }
    var showQuizDialog by remember { mutableStateOf(false) }
    var showQuestionDialog by remember { mutableStateOf(false) }
    
    // Check admin access
    if (!hasAdminAccess) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Admin Access Required",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                "You need admin privileges to access this screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Admin Panel",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Debug Button
                IconButton(onClick = onNavigateToDebug) {
                    Icon(Icons.Default.BugReport, contentDescription = "Debug")
                }
                
                if (isLoading) {
                    Spacer(modifier = Modifier.width(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
        
        // Error/Success Messages
        errorMessage?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Error, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { adminViewModel.clearMessages() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        successMessage?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Green.copy(alpha = 0.1f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.Green)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(message, color = Color.Green)
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { adminViewModel.clearMessages() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Navigation Tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminScreen.values().forEach { screen ->
                FilterChip(
                    onClick = { adminViewModel.setAdminScreen(screen) },
                    label = { Text(screen.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    selected = adminScreen == screen,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Content based on selected screen
        when (adminScreen) {
            AdminScreen.SUBJECTS -> {
                SubjectsContent(
                    subjects = subjects,
                    selectedSubject = selectedSubject,
                    onSubjectSelect = { adminViewModel.selectSubject(it) },
                    onAddSubject = {
                        adminViewModel.startAddingSubject()
                        showSubjectDialog = true
                    },
                    onEditSubject = { subject ->
                        adminViewModel.startEditingSubject(subject)
                        showSubjectDialog = true
                    },
                    onDeleteSubject = { adminViewModel.deleteSubject(it) }
                )
            }
            AdminScreen.QUIZZES -> {
                QuizzesContent(
                    subjects = subjects,
                    selectedSubject = selectedSubject,
                    quizzes = subjectQuizzes,
                    onSubjectSelect = { adminViewModel.selectSubject(it) },
                    onAddQuiz = { subjectId ->
                        adminViewModel.startAddingQuiz(subjectId)
                        showQuizDialog = true
                    },
                    onEditQuiz = { quiz ->
                        adminViewModel.startEditingQuiz(quiz)
                        showQuizDialog = true
                    },
                    onDeleteQuiz = { adminViewModel.deleteQuiz(it) }
                )
            }
            AdminScreen.QUESTIONS -> {
                QuestionsContent(
                    questions = allQuestions,
                    onAddQuestion = {
                        adminViewModel.startAddingQuestion()
                        showQuestionDialog = true
                    },
                    onEditQuestion = { question ->
                        adminViewModel.startEditingQuestion(question)
                        showQuestionDialog = true
                    },
                    onDeleteQuestion = { adminViewModel.deleteQuestion(it) }
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Loading indicator
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        
        // Error message
        errorMessage?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        // Success message
        successMessage?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        // Content
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Subjects List
            Card(
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Subjects",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    LazyColumn {
                        items(subjects) { subject ->
                            SubjectItem(
                                subject = subject,
                                isSelected = selectedSubject?.id == subject.id,
                                onSelect = { adminViewModel.selectSubject(subject) },
                                onEdit = {
                                    adminViewModel.startEditingSubject(subject)
                                    showSubjectDialog = true
                                },
                                onDelete = { adminViewModel.deleteSubject(subject) }
                            )
                        }
                    }
                }
            }
            
            // Quizzes List
            Card(
                modifier = Modifier.weight(2f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = selectedSubject?.let { subject ->
                            "Quizzes in ${subject.name}"
                        } ?: "Select a subject to view quizzes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    if (selectedSubject != null) {
                        LazyColumn {
                            items(subjectQuizzes) { quiz ->
                                QuizItem(
                                    quiz = quiz,
                                    onEdit = {
                                        adminViewModel.startEditingQuiz(quiz)
                                        showQuizDialog = true
                                    },
                                    onDelete = { adminViewModel.deleteQuiz(quiz) }
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Select a subject from the left to manage its quizzes",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    
    // Dialogs
    if (showSubjectDialog) {
        SubjectFormDialog(
            adminViewModel = adminViewModel,
            onDismiss = {
                showSubjectDialog = false
                adminViewModel.cancelEdit()
            }
        )
    }
    
    if (showQuizDialog) {
        QuizFormDialog(
            adminViewModel = adminViewModel,
            onDismiss = {
                showQuizDialog = false
                adminViewModel.cancelEdit()
            }
        )
    }
    
    if (showQuestionDialog) {
        // QuestionFormDialog will be added to AdminFormDialogs.kt
        AlertDialog(
            onDismissRequest = {
                showQuestionDialog = false
                adminViewModel.cancelEdit()
            },
            title = { Text("Question Management") },
            text = { Text("Question form dialog is being implemented...") },
            confirmButton = {
                Button(onClick = {
                    showQuestionDialog = false
                    adminViewModel.cancelEdit()
                }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
fun SubjectItem(
    subject: FirebaseSubject,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) 
                MaterialTheme.colorScheme.primaryContainer 
            else MaterialTheme.colorScheme.surface
        ),
        onClick = onSelect
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subject.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit Subject",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete Subject",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun QuizItem(
    quiz: FirebaseQuiz,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = quiz.title.ifEmpty { "Untitled Quiz" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = quiz.description.take(100) + if (quiz.description.length > 100) "..." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        AssistChip(
                            onClick = { },
                            label = { Text(quiz.difficulty) }
                        )
                        AssistChip(
                            onClick = { },
                            label = { Text("${quiz.totalQuestions} questions") }
                        )
                    }
                }
                
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit Quiz",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete Quiz",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
