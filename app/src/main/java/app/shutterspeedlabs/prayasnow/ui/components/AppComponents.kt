package app.shutterspeedlabs.prayasnow.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import app.shutterspeedlabs.prayasnow.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.QuestionReference
import app.shutterspeedlabs.prayasnow.data.ReportReason
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestType
import app.shutterspeedlabs.prayasnow.data.descriptionFor
import app.shutterspeedlabs.prayasnow.data.titleFor
import app.shutterspeedlabs.prayasnow.ui.LocalAppLanguage
import app.shutterspeedlabs.prayasnow.ui.durationLabel
import app.shutterspeedlabs.prayasnow.ui.label
import coil.compose.SubcomposeAsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            } else {
                // Root screens spend the slot the detail screens use for Back on the brand
                // mark, so the title never slides sideways between them. It is decorative:
                // the title beside it already names the app, and a second label would make
                // TalkBack read "PrayasNow, PrayasNow".
                Image(
                    painter = painterResource(R.drawable.ic_prayasnow_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .size(28.dp)
                )
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}

/**
 * The four choices a reporter picks from, then a free-text note. The reason is required:
 * a queue of "this is wrong" with no idea what is wrong is a queue nobody triages.
 */
@Composable
fun ReportQuestionDialog(
    sent: Boolean,
    failed: Boolean,
    sending: Boolean = false,
    onDismiss: () -> Unit,
    onSend: (ReportReason, String) -> Unit
) {
    var reason by remember { mutableStateOf<ReportReason?>(null) }
    var comment by remember { mutableStateOf("") }
    val finished = sent || failed

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        sent -> R.string.report_sent
                        failed -> R.string.report_failed
                        else -> R.string.report_title
                    }
                )
            )
        },
        text = {
            if (finished) {
                Text(
                    text = stringResource(R.string.report_subtitle),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.report_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ReportReason.entries.forEach { entry ->
                        FilterChip(
                            selected = reason == entry,
                            onClick = { reason = entry },
                            label = { Text(reportReasonLabel(entry)) },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(stringResource(R.string.report_comment_label)) },
                        placeholder = { Text(stringResource(R.string.report_comment_placeholder)) },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                    )
                    if (reason == null) {
                        Text(
                            text = stringResource(R.string.report_reason_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (finished) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            } else {
                TextButton(
                    onClick = { reason?.let { onSend(it, comment) } },
                    enabled = reason != null && !sending
                ) {
                    Text(
                        stringResource(
                            if (sending) R.string.report_sending else R.string.report_submit
                        )
                    )
                }
            }
        },
        dismissButton = {
            if (!finished) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}

@Composable
fun reportReasonLabel(reason: ReportReason): String = stringResource(
    when (reason) {
        ReportReason.WRONG_ANSWER -> R.string.report_reason_wrong_answer
        ReportReason.BAD_REFERENCE -> R.string.report_reason_bad_reference
        ReportReason.LANGUAGE -> R.string.report_reason_language
        ReportReason.OUT_OF_SCOPE -> R.string.report_reason_scope
    }
)

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/**
 * Pull-to-refresh wrapper using the material3 1.2 container API (PullToRefreshBox needs 1.3).
 * [onRefresh] runs when a pull passes the threshold; the spinner stays until it returns.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefreshBox(
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val state = rememberPullToRefreshState()
    LaunchedEffect(state.isRefreshing) {
        if (state.isRefreshing) {
            onRefresh()
            state.endRefresh()
        }
    }
    Box(modifier = modifier.nestedScroll(state.nestedScrollConnection)) {
        content()
        PullToRefreshContainer(
            modifier = Modifier.align(Alignment.TopCenter),
            state = state
        )
    }
}

/**
 * The citation under an answer. Renders nothing when the question carries no reference:
 * an authored practice question has no source to claim, and an empty "Reference" line
 * would read like a citation that went missing rather than one that was never there.
 */
@Composable
fun QuestionReferenceLine(reference: QuestionReference?, modifier: Modifier = Modifier) {
    val display = reference?.display.orEmpty()
    if (display.isBlank()) return
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.question_reference_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = display,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/**
 * The optional image above a question's options. Renders nothing for a text-only question,
 * and says so when the image cannot be fetched (offline, dead link) rather than leaving a
 * silent gap the student reads as a broken question.
 */
@Composable
fun QuestionImage(imageUrl: String?, modifier: Modifier = Modifier) {
    val url = imageUrl?.trim().orEmpty()
    if (url.isEmpty()) return
    SubcomposeAsyncImage(
        model = url,
        contentDescription = stringResource(R.string.question_image_cd),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        loading = {
            Box(
                modifier = Modifier.fillMaxWidth().height(160.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        },
        error = {
            Box(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.question_image_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

/**
 * Displays a formula using Unicode characters (e.g., "H₂O", "CO₂", "2H₂ + O₂ → 2H₂O").
 * Falls back to the LaTeX source if no Unicode display is available.
 * Shows nothing when the formula is empty.
 */
@Composable
fun QuestionLatex(latexFormula: String?, modifier: Modifier = Modifier, displayFormula: String? = null) {
    val display = displayFormula?.trim().orEmpty().ifEmpty { latexFormula?.trim().orEmpty() }
    if (display.isEmpty()) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = display,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    action: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && action != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = action) { Text(actionLabel) }
        }
    }
}

/**
 * Shown on a test that is deliberately available offline. Distinct from "happens to be
 * cached": a download is a promise the student can act on before losing signal.
 */
@Composable
fun OfflineBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.CloudDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.offline_ready),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun TypeBadge(type: TestType, modifier: Modifier = Modifier) {
    val color = when (type) {
        TestType.FULL_MOCK -> MaterialTheme.colorScheme.primary
        TestType.SECTIONAL -> MaterialTheme.colorScheme.tertiary
        TestType.PREVIOUS_YEAR -> MaterialTheme.colorScheme.secondary
        TestType.DAILY_QUIZ -> MaterialTheme.colorScheme.secondary
        TestType.PRACTICE -> MaterialTheme.colorScheme.primary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f)
    ) {
        Text(
            text = type.label(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

fun examIcon(name: String): ImageVector = when (name) {
    "school" -> Icons.Default.School
    "book" -> Icons.Default.Book
    "menu_book" -> Icons.Default.MenuBook
    "psychology" -> Icons.Default.Psychology
    "bank" -> Icons.Default.AccountBalance
    else -> Icons.Default.Quiz
}

fun parseExamColor(value: String): Color = runCatching {
    val hex = value.removePrefix("#")
    when (hex.length) {
        6 -> Color(0xFF000000 or hex.toLong(16))
        8 -> Color(hex.toLong(16))
        else -> Color(0xFF156C4B)
    }
}.getOrDefault(Color(0xFF156C4B))

/**
 * Test tag prefix for an exam card, followed by the exam name.
 *
 * The name alone is ambiguous in a test: the search field shows the query text, so a text
 * match cannot tell a result card from the field the student typed into.
 */
internal const val EXAM_CARD_TAG_PREFIX = "exam_card_"

@Composable
fun ExamCard(
    exam: Exam,
    testCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        // A test tag, because the exam name alone is ambiguous: the search field shows the
        // query text, so a text match cannot tell a result card from the field the student
        // typed into. The tag is the card.
        modifier = modifier.fillMaxWidth().testTag(EXAM_CARD_TAG_PREFIX + exam.name),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(
                        color = parseExamColor(exam.color).copy(alpha = 0.15f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = examIcon(exam.iconName),
                    contentDescription = null,
                    tint = parseExamColor(exam.color),
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = exam.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = exam.groupName.ifBlank { exam.description },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = pluralStringResource(R.plurals.exam_test_count, testCount, testCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun TestCard(
    test: Test,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bestPercent: Int? = null,
    attemptCount: Int = 0
) {
    val language = LocalAppLanguage.current
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeBadge(type = test.type)
                Spacer(modifier = Modifier.weight(1f))
                if (bestPercent != null) {
                    Text(
                        text = stringResource(R.string.badge_best, bestPercent),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (attemptCount == 0) {
                    Text(
                        text = stringResource(R.string.badge_new),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = test.titleFor(language),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (test.descriptionFor(language).isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = test.descriptionFor(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetaDot(stringResource(R.string.test_questions_short, test.questionCount), first = true)
                MetaDot(test.durationLabel())
                MetaDot(
                    if (test.hasNegativeMarking) {
                        stringResource(R.string.test_negative_short, test.negativeMarkingPercent)
                    } else {
                        stringResource(R.string.test_no_negative_short)
                    }
                )
            }
        }
    }
}

@Composable
private fun MetaDot(text: String, first: Boolean = false) {
    Text(
        text = if (first) text else "• $text",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel,
                    color = if (destructive) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun ScoreRing(
    percent: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(132.dp)
            .background(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.result_score_short),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
