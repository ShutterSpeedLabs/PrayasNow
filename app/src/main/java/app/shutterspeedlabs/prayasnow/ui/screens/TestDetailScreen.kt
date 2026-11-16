package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.data.descriptionFor
import app.shutterspeedlabs.prayasnow.data.titleFor
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.ConfirmDialog
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.label
import app.shutterspeedlabs.prayasnow.ui.components.TypeBadge
import app.shutterspeedlabs.prayasnow.ui.LocalAppLanguage
import app.shutterspeedlabs.prayasnow.ui.formatDate
import app.shutterspeedlabs.prayasnow.ui.formatMarks
import app.shutterspeedlabs.prayasnow.viewmodel.TestDetailViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestDetailScreen(
    onBack: () -> Unit,
    onOpenResult: (String) -> Unit,
    onStart: (testId: String, mode: TestMode, restart: Boolean) -> Unit,
    viewModel: TestDetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var pendingRestart by rememberSaveable { mutableStateOf<TestMode?>(null) }

    pendingRestart?.let { mode ->
        ConfirmDialog(
            title = stringResource(R.string.test_start_over_title),
            message = stringResource(R.string.test_start_over_message),
            confirmLabel = stringResource(R.string.test_start_over),
            destructive = true,
            onConfirm = {
                pendingRestart = null
                onStart(viewModel.testId, mode, true)
            },
            onDismiss = { pendingRestart = null }
        )
    }

    Scaffold(
        topBar = {
            AppTopBar(title = stringResource(R.string.test_detail_title), onBack = onBack)
        }
    ) { padding ->
        val test = state.test
        val language = LocalAppLanguage.current
        if (state.loading) {
            LoadingBox(modifier = Modifier.padding(padding))
        } else if (test == null) {
            Column(modifier = Modifier.padding(padding)) {
                app.shutterspeedlabs.prayasnow.ui.components.EmptyState(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.test_missing_title),
                    message = state.error ?: stringResource(R.string.test_missing_message),
                    actionLabel = stringResource(R.string.action_back),
                    action = onBack
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = state.examName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = test.titleFor(language),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (test.descriptionFor(language).isNotBlank()) {
                    Text(
                        text = test.descriptionFor(language),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TypeBadge(test.type)
                    InfoChip(pluralStringResource(R.plurals.test_questions, test.questionCount, test.questionCount))
                    InfoChip(
                        if (test.timed) stringResource(R.string.test_minutes, test.durationMinutes)
                        else stringResource(R.string.test_untimed)
                    )
                    InfoChip(
                        if (test.hasNegativeMarking) {
                            stringResource(R.string.test_negative, test.negativeMarkingPercent)
                        } else {
                            stringResource(R.string.test_no_negative)
                        }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.test_max_marks,
                            formatMarks(test.maxMarks * 100)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 8.dp)
                    )
                    DownloadButton(
                        downloaded = state.downloaded,
                        downloading = state.downloading,
                        onDownload = viewModel::download,
                        onRemove = viewModel::removeDownload
                    )
                }
                state.downloadError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                state.lastAttempt?.let { attempt ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.test_last_attempt),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = stringResource(
                                        R.string.test_last_attempt_score,
                                        attempt.percent,
                                        formatDate(attempt.submittedAtMs)
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            TextButton(onClick = { onOpenResult(attempt.attemptId) }) {
                                Text(stringResource(R.string.test_view_result))
                            }
                        }
                    }
                }

                state.session?.let { session ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.test_resume_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = stringResource(
                                    R.string.test_resume_meta,
                                    session.answeredCount,
                                    session.mode.label()
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = {
                                    onStart(viewModel.testId, session.mode, false)
                                }) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        stringResource(R.string.test_resume),
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                }
                                OutlinedButton(onClick = {
                                    pendingRestart = session.mode
                                }) {
                                    Text(stringResource(R.string.test_start_over))
                                }
                            }
                        }
                    }
                }

                SectionModeCard(
                    title = stringResource(R.string.test_mode_exam),
                    description = stringResource(R.string.test_mode_exam_desc),
                    bullets = listOf(
                        stringResource(
                            if (test.timed) R.string.test_mode_exam_time
                            else R.string.test_mode_exam_untimed,
                            test.durationMinutes
                        ),
                        stringResource(
                            if (test.hasNegativeMarking) R.string.test_mode_exam_negative
                            else R.string.test_mode_exam_no_negative,
                            test.negativeMarkingPercent
                        ),
                        stringResource(R.string.test_mode_exam_palette)
                    ),
                    buttonLabel = stringResource(R.string.test_start_exam),
                    enabled = !state.loading,
                    onClick = {
                        if (state.session != null) pendingRestart = TestMode.EXAM
                        else onStart(viewModel.testId, TestMode.EXAM, false)
                    },
                    modifier = Modifier.padding(top = 18.dp)
                )

                SectionModeCard(
                    title = stringResource(R.string.test_mode_practice),
                    description = stringResource(R.string.test_mode_practice_desc),
                    bullets = listOf(
                        stringResource(R.string.test_mode_practice_instant),
                        stringResource(R.string.test_mode_practice_retry),
                        stringResource(R.string.test_mode_practice_negative)
                    ),
                    buttonLabel = stringResource(R.string.test_start_practice),
                    enabled = !state.loading,
                    onClick = {
                        if (state.session != null) pendingRestart = TestMode.PRACTICE
                        else onStart(viewModel.testId, TestMode.PRACTICE, false)
                    },
                    modifier = Modifier.padding(top = 12.dp, bottom = 24.dp)
                )
            }
        }
    }
}

/**
 * Offline download control. Kept to a single icon-plus-label button so it can sit on the
 * existing marks row: a separate card pushed the mode buttons below the fold on a phone,
 * which is exactly where a student decides whether to start.
 */
@Composable
private fun DownloadButton(
    downloaded: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
    onRemove: () -> Unit
) {
    when {
        downloading -> CircularProgressIndicator(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(18.dp),
            strokeWidth = 2.dp
        )

        downloaded -> OutlinedButton(
            onClick = onRemove,
            modifier = Modifier.padding(top = 4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                Icons.Default.CloudDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.download_remove),
                style = MaterialTheme.typography.labelMedium
            )
        }

        else -> OutlinedButton(
            onClick = onDownload,
            modifier = Modifier.padding(top = 4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                Icons.Default.CloudOff,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.download_action),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun SectionModeCard(
    title: String,
    description: String,
    bullets: List<String>,
    buttonLabel: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            bullets.forEach { bullet ->
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun InfoChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
