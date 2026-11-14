package me.shutterspeedlabs.prayasnow

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
 * The mistake notebook needs wrong answers to exist, so this flow deliberately answers every
 * question with option A: some will be right and some wrong, which is the mix the notebook
 * is built from. It then checks the notebook lists a weak topic to practise.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MistakesFlowTest {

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
            .executeShellCommand("am start -n me.shutterspeedlabs.prayasnow/.MainActivity")
        FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        pfd.close()
        awaitComposeRoot()
        composeRule.signedInAs("mistakes", context)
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

    @Test
    fun notebookListsMistakesAndLaunchesTopicPractice() {
        // The nav label sits inside a NavigationBarItem, so it has to be matched with a
        // click action and the last of the matches (the bar, not a heading).
        composeRule.onAllNodes(hasText(context.getString(R.string.nav_exams)) and hasClickAction())
            .onLast().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.exams_search_hint)).existsAny()
        }
        composeRule.onAllNodesWithText("CBSE Class 6").onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText("Science Essentials").existsAny()
        }
        composeRule.onAllNodesWithText("Science Essentials").onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.test_start_practice)).existsAny()
        }
        composeRule.onNodeWithText(context.getString(R.string.test_start_practice))
            .performScrollTo()
            .performClick()

        val total = 10
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(
                context.getString(R.string.player_question_counter, 1, total)
            ).existsAny()
        }
        for (index in 1..total) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodes(hasText("A") and hasClickAction()).existsAny()
            }
            composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()
            composeRule.waitUntil(15_000) {
                composeRule.onAllNodesWithText(context.getString(R.string.player_practice_correct)).existsAny() ||
                    composeRule.onAllNodesWithText(context.getString(R.string.player_practice_incorrect)).existsAny()
            }
            composeRule.onNodeWithText(context.getString(R.string.action_next)).performClick()
        }
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.player_submit_title)).existsAny()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.player_submit_confirm))
            .onLast().performClick()
        composeRule.waitUntil(40_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.result_title)).existsAny()
        }

        // Back to Home via the result screen's Home action (pressBack can land on the
        // player or the test detail depending on the back stack). The notebook card appears
        // only when there is something to revise, which is the assertion: this run produced
        // at least one wrong answer.
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText(context.getString(R.string.result_back_home)) and hasClickAction())
                .existsAny()
        }
        composeRule.onAllNodes(hasText(context.getString(R.string.result_back_home)) and hasClickAction())
            .onLast().performClick()
        composeRule.waitUntil(25_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.home_tagline)).existsAny() ||
                composeRule.onAllNodesWithText(context.getString(R.string.mistakes_title)).existsAny()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.mistakes_title)).onFirst().performClick()

        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.mistakes_notebook_title)).existsAny()
        }
        assertTrue(
            "the notebook must offer a practice action for a weak topic",
            composeRule.onAllNodesWithText(context.getString(R.string.mistakes_practise)).existsAny()
        )
    }
}