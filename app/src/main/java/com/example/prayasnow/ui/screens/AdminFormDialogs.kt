package com.example.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.prayasnow.R
import com.example.prayasnow.data.QuestionForm
import com.example.prayasnow.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectFormDialog(
    adminViewModel: AdminViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val form by adminViewModel.currentSubjectForm.collectAsStateWithLifecycle()
    val isEditMode by adminViewModel.isEditMode.collectAsStateWithLifecycle()
    val isLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    val errorMessage by adminViewModel.errorMessage.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { adminViewModel.saved.collect { onDismiss() } }

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                FormHeader(
                    title = if (isEditMode) {
                        stringResource(R.string.form_edit_subject)
                    } else {
                        stringResource(R.string.form_add_subject)
                    },
                    onClose = onDismiss,
                    enabled = !isLoading
                )

                errorMessage?.let { FormError(it) }

                OutlinedTextField(
                    value = form.name,
                    onValueChange = { adminViewModel.updateSubjectForm(form.copy(name = it)) },
                    label = { Text(stringResource(R.string.form_subject_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = form.description,
                    onValueChange = { adminViewModel.updateSubjectForm(form.copy(description = it)) },
                    label = { Text(stringResource(R.string.form_description)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    minLines = 2,
                    maxLines = 4
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = form.iconName,
                    onValueChange = { adminViewModel.updateSubjectForm(form.copy(iconName = it)) },
                    label = { Text(stringResource(R.string.form_icon_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.form_icon_placeholder)) }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = form.isActive,
                        onCheckedChange = {
                            adminViewModel.updateSubjectForm(form.copy(isActive = it))
                        },
                        enabled = !isLoading
                    )
                    Text(stringResource(R.string.form_visible_to_students))
                }

                Spacer(modifier = Modifier.height(24.dp))

                DialogButtons(
                    isLoading = isLoading,
                    onCancel = onDismiss,
                    onSave = adminViewModel::saveSubject,
                    saveLabel = if (isEditMode) {
                        stringResource(R.string.form_update)
                    } else {
                        stringResource(R.string.form_create)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizFormDialog(
    adminViewModel: AdminViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val form by adminViewModel.currentQuizForm.collectAsStateWithLifecycle()
    val isEditMode by adminViewModel.isEditMode.collectAsStateWithLifecycle()
    val isLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    val errorMessage by adminViewModel.errorMessage.collectAsStateWithLifecycle()
    val availableSubjects = adminViewModel.getAvailableSubjects()
    val difficultyLevels = adminViewModel.getDifficultyLevels()

    var showSubjectDropdown by remember { mutableStateOf(false) }
    var showDifficultyDropdown by remember { mutableStateOf(false) }
    var timeLimitText by remember { mutableStateOf(form.timeLimit.toString()) }

    LaunchedEffect(Unit) { adminViewModel.saved.collect { onDismiss() } }

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                FormHeader(
                    title = if (isEditMode) {
                        stringResource(R.string.form_edit_quiz)
                    } else {
                        stringResource(R.string.form_add_quiz)
                    },
                    onClose = onDismiss,
                    enabled = !isLoading
                )

                errorMessage?.let { FormError(it) }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    ExposedDropdownMenuBox(
                        expanded = showSubjectDropdown,
                        onExpandedChange = {
                            if (!isLoading) showSubjectDropdown = !showSubjectDropdown
                        }
                    ) {
                        OutlinedTextField(
                            value = availableSubjects.find { it.id == form.subjectId }?.name
                                ?: stringResource(R.string.admin_select_subject),
                            onValueChange = { },
                            readOnly = true,
                            label = { Text(stringResource(R.string.admin_subject_label)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(showSubjectDropdown)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            enabled = !isLoading
                        )
                        ExposedDropdownMenu(
                            expanded = showSubjectDropdown,
                            onDismissRequest = { showSubjectDropdown = false }
                        ) {
                            availableSubjects.forEach { subject ->
                                DropdownMenuItem(
                                    text = { Text(subject.name) },
                                    onClick = {
                                        adminViewModel.updateQuizForm(
                                            form.copy(subjectId = subject.id)
                                        )
                                        showSubjectDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = form.title,
                        onValueChange = { adminViewModel.updateQuizForm(form.copy(title = it)) },
                        label = { Text(stringResource(R.string.form_quiz_title)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = form.description,
                        onValueChange = {
                            adminViewModel.updateQuizForm(form.copy(description = it))
                        },
                        label = { Text(stringResource(R.string.form_description)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        minLines = 2,
                        maxLines = 4
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = timeLimitText,
                        onValueChange = { input ->
                            timeLimitText = input.filter { it.isDigit() }.take(3)
                            timeLimitText.toIntOrNull()?.let {
                                adminViewModel.updateQuizForm(form.copy(timeLimit = it))
                            }
                        },
                        label = { Text(stringResource(R.string.form_time_limit)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    ExposedDropdownMenuBox(
                        expanded = showDifficultyDropdown,
                        onExpandedChange = {
                            if (!isLoading) showDifficultyDropdown = !showDifficultyDropdown
                        }
                    ) {
                        OutlinedTextField(
                            value = form.difficulty.lowercase()
                                .replaceFirstChar { it.uppercase() },
                            onValueChange = { },
                            readOnly = true,
                            label = { Text(stringResource(R.string.form_difficulty)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(showDifficultyDropdown)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            enabled = !isLoading
                        )
                        ExposedDropdownMenu(
                            expanded = showDifficultyDropdown,
                            onDismissRequest = { showDifficultyDropdown = false }
                        ) {
                            difficultyLevels.forEach { difficulty ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            difficulty.lowercase()
                                                .replaceFirstChar { it.uppercase() }
                                        )
                                    },
                                    onClick = {
                                        adminViewModel.updateQuizForm(
                                            form.copy(difficulty = difficulty)
                                        )
                                        showDifficultyDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = form.isActive,
                            onCheckedChange = {
                                adminViewModel.updateQuizForm(form.copy(isActive = it))
                            },
                            enabled = !isLoading
                        )
                        Text(stringResource(R.string.form_visible_to_students))
                    }

                    if (isEditMode) {
                        Text(
text = stringResource(R.string.form_quiz_questions_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                DialogButtons(
                    isLoading = isLoading,
                    onCancel = onDismiss,
                    onSave = adminViewModel::saveQuiz,
                    saveLabel = if (isEditMode) {
                        stringResource(R.string.form_update)
                    } else {
                        stringResource(R.string.form_create)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionFormDialog(
    adminViewModel: AdminViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val form by adminViewModel.currentQuestionForm.collectAsStateWithLifecycle()
    val isEditMode by adminViewModel.isEditMode.collectAsStateWithLifecycle()
    val isLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    val errorMessage by adminViewModel.errorMessage.collectAsStateWithLifecycle()
    val quizzes by adminViewModel.allQuizzes.collectAsStateWithLifecycle()
    val subjects by adminViewModel.subjects.collectAsStateWithLifecycle()
    val difficultyLevels = adminViewModel.getDifficultyLevels()

    var showQuizDropdown by remember { mutableStateOf(false) }
    var showDifficultyDropdown by remember { mutableStateOf(false) }
    var pointsText by remember(form.id) { mutableStateOf(form.points.toString()) }

    LaunchedEffect(Unit) { adminViewModel.saved.collect { onDismiss() } }

    val selectableQuizzes = remember(quizzes) { quizzes.filter { it.isActive } }
    val selectedQuizLabel = selectableQuizzes.find { it.id == form.quizId }?.let { quiz ->
        val subjectName = subjects.find { it.id == quiz.subjectId }?.name
        if (subjectName.isNullOrBlank()) quiz.title else "${quiz.title} · $subjectName"
    } ?: stringResource(R.string.form_select_quiz)

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                FormHeader(
                    title = if (isEditMode) {
                        stringResource(R.string.form_edit_question)
                    } else {
                        stringResource(R.string.form_add_question)
                    },
                    onClose = onDismiss,
                    enabled = !isLoading
                )

                errorMessage?.let { FormError(it) }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    ExposedDropdownMenuBox(
                        expanded = showQuizDropdown,
                        onExpandedChange = {
                            if (!isLoading) showQuizDropdown = !showQuizDropdown
                        }
                    ) {
                        OutlinedTextField(
                            value = selectedQuizLabel,
                            onValueChange = { },
                            readOnly = true,
                            label = { Text(stringResource(R.string.form_quiz)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(showQuizDropdown)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            enabled = !isLoading
                        )
                        ExposedDropdownMenu(
                            expanded = showQuizDropdown,
                            onDismissRequest = { showQuizDropdown = false }
                        ) {
                            if (selectableQuizzes.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.form_create_quiz_first)) },
                                    onClick = { showQuizDropdown = false },
                                    enabled = false
                                )
                            }
                            selectableQuizzes.forEach { quiz ->
                                val subjectName = subjects.find { it.id == quiz.subjectId }?.name
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (subjectName.isNullOrBlank()) quiz.title
                                            else "${quiz.title} · $subjectName"
                                        )
                                    },
                                    onClick = {
                                        adminViewModel.updateQuestionForm(
                                            form.copy(quizId = quiz.id)
                                        )
                                        showQuizDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = form.question,
                        onValueChange = {
                            adminViewModel.updateQuestionForm(form.copy(question = it))
                        },
                        label = { Text(stringResource(R.string.form_question)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        minLines = 2,
                        maxLines = 5
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.form_options),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.form_options_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    form.options.forEachIndexed { index, option ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = form.correctAnswer == option && option.isNotBlank(),
                                onClick = {
                                    adminViewModel.updateQuestionForm(
                                        form.copy(correctAnswer = option)
                                    )
                                },
                                enabled = !isLoading && option.isNotBlank()
                            )
                            OutlinedTextField(
                                value = option,
                                onValueChange = { newValue ->
                                    val oldValue = form.options[index]
                                    val options = form.options.toMutableList().also {
                                        it[index] = newValue
                                    }
                                    // Keep the key in step with the text it points at.
                                    val correct = if (
                                        oldValue.isNotBlank() && form.correctAnswer == oldValue
                                    ) newValue else form.correctAnswer
                                    adminViewModel.updateQuestionForm(
                                        form.copy(options = options, correctAnswer = correct)
                                    )
                                },
                                label = { Text(stringResource(R.string.form_option_number, index + 1)) },
                                modifier = Modifier.weight(1f),
                                enabled = !isLoading,
                                singleLine = true
                            )
                            if (form.options.size > 2) {
                                IconButton(
                                    onClick = {
                                        val removed = form.options[index]
                                        val options = form.options.toMutableList()
                                            .also { it.removeAt(index) }
                                        val correct = if (form.correctAnswer == removed) "" 
                                        else form.correctAnswer
                                        adminViewModel.updateQuestionForm(
                                            form.copy(options = options, correctAnswer = correct)
                                        )
                                    },
                                    enabled = !isLoading
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.form_remove_option, index + 1)
                                    )
                                }
                            }
                        }
                    }

                    if (form.options.size < QuestionForm.MAX_OPTIONS) {
                        TextButton(
                            onClick = {
                                adminViewModel.updateQuestionForm(
                                    form.copy(options = form.options + "")
                                )
                            },
                            enabled = !isLoading
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.form_add_option))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = form.explanation,
                        onValueChange = {
                            adminViewModel.updateQuestionForm(form.copy(explanation = it))
                        },
                        label = { Text(stringResource(R.string.form_explanation)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        minLines = 2,
                        maxLines = 4
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = pointsText,
                        onValueChange = { input ->
                            pointsText = input.filter { it.isDigit() }.take(3)
                            pointsText.toIntOrNull()?.let {
                                adminViewModel.updateQuestionForm(form.copy(points = it))
                            }
                        },
                        label = { Text(stringResource(R.string.form_points)) },
                        supportingText = { Text(stringResource(R.string.form_points_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    ExposedDropdownMenuBox(
                        expanded = showDifficultyDropdown,
                        onExpandedChange = {
                            if (!isLoading) showDifficultyDropdown = !showDifficultyDropdown
                        }
                    ) {
                        OutlinedTextField(
                            value = form.difficulty.lowercase()
                                .replaceFirstChar { it.uppercase() },
                            onValueChange = { },
                            readOnly = true,
                            label = { Text(stringResource(R.string.form_difficulty)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(showDifficultyDropdown)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            enabled = !isLoading
                        )
                        ExposedDropdownMenu(
                            expanded = showDifficultyDropdown,
                            onDismissRequest = { showDifficultyDropdown = false }
                        ) {
                            difficultyLevels.forEach { difficulty ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            difficulty.lowercase()
                                                .replaceFirstChar { it.uppercase() }
                                        )
                                    },
                                    onClick = {
                                        adminViewModel.updateQuestionForm(
                                            form.copy(difficulty = difficulty)
                                        )
                                        showDifficultyDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = form.isActive,
                            onCheckedChange = {
                                adminViewModel.updateQuestionForm(form.copy(isActive = it))
                            },
                            enabled = !isLoading
                        )
                        Text(stringResource(R.string.form_visible_to_students))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                DialogButtons(
                    isLoading = isLoading,
                    onCancel = onDismiss,
                    onSave = adminViewModel::saveQuestion,
                    saveLabel = if (isEditMode) {
                        stringResource(R.string.form_update)
                    } else {
                        stringResource(R.string.form_add_question)
                    }
                )
            }
        }
    }
}

@Composable
private fun FormHeader(
    title: String,
    onClose: () -> Unit,
    enabled: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        IconButton(onClick = onClose, enabled = enabled) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun FormError(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun DialogButtons(
    isLoading: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saveLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f),
            enabled = !isLoading
        ) {
            Text(stringResource(R.string.action_cancel))
        }
        Button(
            onClick = onSave,
            modifier = Modifier.weight(1f),
            enabled = !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text(saveLabel)
            }
        }
    }
}
