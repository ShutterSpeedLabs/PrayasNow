package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.Question
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.data.explanationFor
import app.shutterspeedlabs.prayasnow.data.optionsFor
import app.shutterspeedlabs.prayasnow.data.textFor
import app.shutterspeedlabs.prayasnow.ui.components.ConfirmDialog
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.components.QuestionImage
import app.shutterspeedlabs.prayasnow.ui.components.QuestionLatex
import app.shutterspeedlabs.prayasnow.ui.components.QuestionReferenceLine
import app.shutterspeedlabs.prayasnow.ui.components.ReportQuestionDialog
import app.shutterspeedlabs.prayasnow.ui.LocalAppLanguage
import app.shutterspeedlabs.prayasnow.ui.formatClock
import app.shutterspeedlabs.prayasnow.viewmodel.PlayerUiState
import app.shutterspeedlabs.prayasnow.viewmodel.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onExit: () -> Unit,
    onFinished: (String) -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }
    var showSubmitDialog by rememberSaveable { mutableStateOf(false) }
    var showPalette by rememberSaveable { mutableStateOf(false) }
    var showReportDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.submittedAttemptId) {
        state.submittedAttemptId?.let(onFinished)
    }

    // The ticker only persists every PERSIST_EVERY_MS, so a user who answers and immediately
    // backgrounds the app could lose the last answer and up to 15 seconds of clock. Persist
    // once on the way out; the view model ignores it while loading or errored.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.onStop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler { if (!state.submitting) showLeaveDialog = true }

    if (showLeaveDialog) {
        ConfirmDialog(
            title = stringResource(R.string.player_leave_title),
            message = stringResource(R.string.player_leave_message),
            confirmLabel = stringResource(R.string.player_leave_confirm),
            onConfirm = {
                showLeaveDialog = false
                onExit()
            },
            onDismiss = { showLeaveDialog = false }
        )
    }

    if (showSubmitDialog) {
        val unanswered = state.total - state.answeredCount
        ConfirmDialog(
            title = stringResource(R.string.player_submit_title),
            message = stringResource(R.string.player_submit_message, unanswered),
            confirmLabel = stringResource(R.string.player_submit_confirm),
            onConfirm = {
                showSubmitDialog = false
                viewModel.submit()
            },
            onDismiss = { showSubmitDialog = false }
        )
    }

    state.submitError?.let { message ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissSubmitError() },
            title = { Text(stringResource(R.string.player_submit_failed)) },
            text = { Text(message) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { viewModel.dismissSubmitError() }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showReportDialog) {
        ReportQuestionDialog(
            sent = state.reportSent,
            failed = state.reportFailed,
            sending = state.reportSending,
            onSend = { reason, comment -> viewModel.reportQuestion(reason, comment) },
            onDismiss = {
                showReportDialog = false
                viewModel.dismissReportStatus()
            }
        )
    }

    if (showPalette) {
        ModalBottomSheet(onDismissRequest = { showPalette = false }) {
            PaletteSheet(
                state = state,
                onSubmit = {
                    showPalette = false
                    showSubmitDialog = true
                },
                onSelect = { index ->
                    showPalette = false
                    viewModel.goTo(index)
                }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.testTitle.ifBlank { stringResource(R.string.player_title) },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.mode == TestMode.PRACTICE) {
                                stringResource(R.string.player_mode_practice)
                            } else {
                                stringResource(R.string.player_mode_exam)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (!state.submitting) showLeaveDialog = true }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    if (state.timed && state.mode == TestMode.EXAM) {
                        TimerChip(state.remainingSeconds)
                    }
                    // Every question carries the flag: a reporter is looking at the one
                    // question they think is wrong, and the snapshot is taken from here.
                    if (state.currentQuestion != null) {
                        IconButton(onClick = { showReportDialog = true }) {
                            Icon(
                                Icons.Outlined.Flag,
                                contentDescription = stringResource(R.string.cd_report_question)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!state.loading && state.error == null) {
                PlayerBottomBar(
                    state = state,
                    onPrevious = viewModel::previous,
                    onMark = viewModel::toggleMarkForReview,
                    onPalette = { showPalette = true },
                    onNext = {
                        if (state.currentIndex == state.total - 1) showSubmitDialog = true
                        else viewModel.next()
                    },
                    onSubmit = { showSubmitDialog = true }
                )
            }
        }
    ) { padding ->
        when {
            state.loading -> LoadingBox(modifier = Modifier.padding(padding))
            state.error != null -> EmptyState(
                icon = Icons.Default.Info,
                title = stringResource(R.string.player_unavailable_title),
                message = state.error.orEmpty(),
                modifier = Modifier.padding(padding),
                actionLabel = stringResource(R.string.action_back),
                action = onExit
            )
            else -> QuestionContent(
                state = state,
                padding = padding,
                onSelect = viewModel::selectAnswer,
                onClear = viewModel::clearAnswer
            )
        }
    }
}

@Composable
private fun TimerChip(seconds: Int) {
    val warning = seconds <= 300
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (warning) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = formatClock(seconds),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (warning) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun QuestionContent(
    state: PlayerUiState,
    padding: PaddingValues,
    onSelect: (Int) -> Unit,
    onClear: () -> Unit
) {
    val question = state.currentQuestion ?: return
    val response = state.responses[question.id]
    val selected = response?.selectedIndex ?: -1
    val reveal = state.mode == TestMode.PRACTICE && state.practiceFeedback && selected >= 0
    val language = LocalAppLanguage.current
    val options = question.optionsFor(language)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        R.string.player_question_counter,
                        state.currentIndex + 1,
                        state.total
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = pluralStringResource(R.plurals.player_marks, question.points, question.points),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = question.textFor(language),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)
            )
            if (question.formulaDisplay.isNotBlank() || question.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = question.latexFormula,
                    displayFormula = question.formulaDisplay,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
            // A question may carry a formula and an illustration together; render both.
            // QuestionImage early-returns on an empty URL.
            QuestionImage(
                imageUrl = question.imageUrl,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        items(
            items = options.withIndex().toList(),
            key = { "${question.id}-${it.index}" }
        ) { (index, optionText) ->
            val optionState = when {
                reveal && index == question.correctIndex -> OptionState.CORRECT
                reveal && index == selected -> OptionState.WRONG
                index == selected -> OptionState.SELECTED
                else -> OptionState.IDLE
            }
            OptionRow(
                index = index,
                text = optionText,
                state = optionState,
                enabled = !state.submitting,
                onClick = { onSelect(index) },
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        if (selected >= 0 && !reveal) {
            item {
                Row(modifier = Modifier.padding(top = 2.dp)) {
                    OutlinedButton(onClick = onClear) {
                        Text(stringResource(R.string.player_clear))
                    }
                }
            }
        }

        if (reveal) {
            item {
                val correct = selected == question.correctIndex
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (correct) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (correct) {
                                stringResource(R.string.player_practice_correct)
                            } else {
                                stringResource(R.string.player_practice_incorrect)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (correct) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                        if (!correct) {
                            Text(
                                text = stringResource(
                                    R.string.player_correct_answer,
                                    options.getOrElse(question.correctIndex) { "" }
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Text(
                            text = question.explanationFor(language).ifBlank {
                                stringResource(R.string.player_no_explanation)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (correct) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.padding(top = 10.dp)
                        )
                        if (question.sectionName.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.player_chapter_label, question.sectionName),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (correct) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                },
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                        QuestionReferenceLine(
                            reference = question.reference,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
            }
        }

        if (state.mode == TestMode.PRACTICE && !reveal) {
            item {
                Text(
                    text = stringResource(R.string.player_practice_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

private enum class OptionState { IDLE, SELECTED, CORRECT, WRONG }

@Composable
private fun OptionRow(
    index: Int,
    text: String,
    state: OptionState,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = when (state) {
        OptionState.IDLE -> MaterialTheme.colorScheme.surface
        OptionState.SELECTED -> MaterialTheme.colorScheme.primaryContainer
        OptionState.CORRECT -> MaterialTheme.colorScheme.primaryContainer
        OptionState.WRONG -> MaterialTheme.colorScheme.errorContainer
    }
    val border = when (state) {
        OptionState.IDLE -> MaterialTheme.colorScheme.outlineVariant
        OptionState.SELECTED -> MaterialTheme.colorScheme.primary
        OptionState.CORRECT -> MaterialTheme.colorScheme.primary
        OptionState.WRONG -> MaterialTheme.colorScheme.error
    }
    val content = when (state) {
        OptionState.WRONG -> MaterialTheme.colorScheme.onErrorContainer
        OptionState.SELECTED, OptionState.CORRECT -> MaterialTheme.colorScheme.onPrimaryContainer
        OptionState.IDLE -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(1.2.dp, border),
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { selected = state == OptionState.SELECTED }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        color = border.copy(alpha = 0.16f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ('A' + index).toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = content
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = content,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            )
            if (state == OptionState.CORRECT) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = stringResource(R.string.q_correct),
                    tint = content,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerBottomBar(
    state: PlayerUiState,
    onPrevious: () -> Unit,
    onMark: () -> Unit,
    onPalette: () -> Unit,
    onNext: () -> Unit,
    onSubmit: () -> Unit
) {
    val marked = state.currentQuestion?.let { state.responses[it.id]?.markedForReview == true } == true
    // Next is always active in both modes: students may skip a question and come back
    // via the palette (skipped questions stay visible there as visited). The explanation
    // still only appears after a choice is made — skipping just defers it, not hides it.
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onPrevious, enabled = state.currentIndex > 0) {
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = stringResource(R.string.action_previous)
                )
            }
            IconButton(onClick = onMark) {
                Icon(
                    if (marked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(
                        if (marked) R.string.player_unmark else R.string.player_mark
                    ),
                    tint = if (marked) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPalette) {
                Icon(
                    Icons.Default.GridView,
                    contentDescription = stringResource(R.string.player_palette)
                )
            }
            Text(
                text = stringResource(
                    R.string.player_answered_short,
                    state.answeredCount,
                    state.total
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
            Spacer(modifier = Modifier.weight(1f))
            if (state.mode == TestMode.EXAM) {
                OutlinedButton(onClick = onSubmit) {
                    Text(stringResource(R.string.player_submit))
                }
            }
            if (state.mode == TestMode.PRACTICE || state.currentIndex < state.total - 1) {
                Button(onClick = onNext) {
                    Text(stringResource(R.string.action_next))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteSheet(
    state: PlayerUiState,
    onSubmit: () -> Unit,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = stringResource(R.string.player_palette),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = if (state.timed) formatClock(state.remainingSeconds) else "",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LegendDot(
                color = MaterialTheme.colorScheme.primaryContainer,
                label = stringResource(R.string.player_legend_answered)
            )
            LegendDot(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                label = stringResource(R.string.player_legend_marked)
            )
            LegendDot(
                color = MaterialTheme.colorScheme.surfaceVariant,
                label = stringResource(R.string.player_legend_visited)
            )
            LegendDot(
                color = MaterialTheme.colorScheme.surface,
                label = stringResource(R.string.player_legend_unseen),
                bordered = true
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            modifier = Modifier.heightIn(max = 300.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(state.questions, key = { _, question -> question.id }) { index, question ->
                val response = state.responses[question.id]
                val answered = response?.answered == true
                val marked = response?.markedForReview == true
                val visited = response?.visited == true
                val container = when {
                    marked -> MaterialTheme.colorScheme.tertiaryContainer
                    answered -> MaterialTheme.colorScheme.primaryContainer
                    visited -> MaterialTheme.colorScheme.surfaceVariant
                    else -> MaterialTheme.colorScheme.surface
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = container,
                    border = BorderStroke(
                        1.dp,
                        if (visited || answered || marked) Color.Transparent
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .clickable { onSelect(index) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    R.string.player_palette_counts,
                    state.answeredCount,
                    state.markedCount,
                    state.total - state.answeredCount
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = onSubmit) {
                Text(stringResource(R.string.player_submit))
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, bordered: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(color = color, shape = CircleShape)
                .then(
                    if (bordered) Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    ) else Modifier
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 5.dp)
        )
    }
}
