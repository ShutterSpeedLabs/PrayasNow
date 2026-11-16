package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.Bookmark
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.components.QuestionImage
import app.shutterspeedlabs.prayasnow.ui.components.QuestionLatex
import app.shutterspeedlabs.prayasnow.ui.components.QuestionReferenceLine
import app.shutterspeedlabs.prayasnow.viewmodel.BookmarksViewModel

@Composable
fun BookmarksScreen(
    onBack: () -> Unit,
    onExplore: () -> Unit,
    viewModel: BookmarksViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            AppTopBar(title = stringResource(R.string.bookmarks_title), onBack = onBack)
        }
    ) { padding ->
        if (state.loading) {
            LoadingBox(modifier = Modifier.padding(padding))
        } else if (state.bookmarks.isEmpty()) {
            EmptyState(
                icon = Icons.Default.BookmarkBorder,
                title = stringResource(R.string.bookmarks_empty_title),
                message = stringResource(R.string.bookmarks_empty_message),
                modifier = Modifier.padding(padding),
                actionLabel = stringResource(R.string.history_explore),
                action = onExplore
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)
            ) {
                items(state.bookmarks, key = { it.questionId }) { bookmark ->
                    BookmarkCard(bookmark = bookmark, onRemove = { viewModel.remove(bookmark) })
                }
            }
        }
    }
}

@Composable
private fun BookmarkCard(bookmark: Bookmark, onRemove: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = bookmark.testTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = listOf(bookmark.sectionName, bookmark.topic)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.bookmarks_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = bookmark.text,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 10.dp)
            )
            if (bookmark.formulaDisplay.isNotBlank() || bookmark.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = bookmark.latexFormula,
                    displayFormula = bookmark.formulaDisplay,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            // A question may carry a formula and an illustration together; render both.
            // QuestionImage early-returns on an empty URL.
            QuestionImage(
                imageUrl = bookmark.imageUrl,
                modifier = Modifier.padding(top = 10.dp)
            )
            bookmark.options.forEachIndexed { index, option ->
                val correct = index == bookmark.correctIndex
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (correct) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    border = if (correct) null else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Text(
                        text = "${('A' + index)}. $option",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (correct) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
            Text(
                text = bookmark.explanation.ifBlank {
                    stringResource(R.string.result_no_explanation)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp)
            )
            QuestionReferenceLine(
                reference = bookmark.reference,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}
