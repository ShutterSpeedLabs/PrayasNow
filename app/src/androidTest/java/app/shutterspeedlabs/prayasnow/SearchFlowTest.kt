package app.shutterspeedlabs.prayasnow

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.FileInputStream
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Offline search must return real results from the bundled bank.
 *
 * The index is built from Room on the home screen, so this also covers the index rebuild: if
 * the FTS table were never populated, the screen would say "no matches" for every query.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SearchFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    @Before
    fun setUp() {
        hiltRule.inject()
        requireEmulatorBridge()
        val pfd: ParcelFileDescriptor = instrumentation.uiAutomation
            .executeShellCommand("am start -n app.shutterspeedlabs.prayasnow/.MainActivity")
        FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        pfd.close()
        awaitComposeRoot()
        composeRule.signedInAs("search", context)
    }

    @Test
    fun searchFindsAKnownQuestion() {
        // The search icon is on Home's top bar, next to the profile icon. It carries its label
        // as a content description, not as text.
        composeRule.waitUntil(40_000) {
            composeRule.onAllNodes(
                hasContentDescription(context.getString(R.string.cd_search)) and hasClickAction()
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(
            hasContentDescription(context.getString(R.string.cd_search)) and hasClickAction()
        ).onFirst().performClick()

        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.search_hint))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // On a fresh install the FTS index is rebuilt asynchronously at launch; typing before
        // that finishes searches an empty index and the results never refresh on their own.
        // The index note ("Searching N questions…") is the screen's own readiness signal.
        val indexedNote = SemanticsMatcher("search index populated") { node ->
            val texts = if (node.config.contains(SemanticsProperties.Text)) {
                node.config[SemanticsProperties.Text]
            } else {
                emptyList()
            }
            texts.any { value -> INDEXED_NOTE.matches(value.text) }
        }
        composeRule.waitUntil(40_000) {
            composeRule.onAllNodes(indexedNote).existsAny()
        }

        // "Light" is a chapter/topic in the bundled science content, so a seeded bank must
        // return something for it. Searching a known word is the assertion that the FTS index
        // was actually populated. Replace (not append): the query survives across tests via
        // rememberSaveable, and "lightlight" would match nothing.
        composeRule.onAllNodesWithText(context.getString(R.string.search_hint))
            .onFirst().performTextReplacement("light")

        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.search_open)).fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertTrue(
            "a query for a bundled topic must produce at least one result",
            composeRule.onAllNodesWithText(context.getString(R.string.search_open))
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    /** Compose throws until the first frame exists; poll until a root is available. */
    private fun awaitComposeRoot(timeoutMs: Long = 40_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                composeRule.onRoot()
                return
            } catch (_: Exception) {
                Thread.sleep(250)
            }
        }
        error("No Compose hierarchy appeared within ${timeoutMs}ms")
    }

    private companion object {
        val INDEXED_NOTE = Regex("^Searching [1-9]\\d* questions saved on this device\\. Works offline\\.$")
    }
}