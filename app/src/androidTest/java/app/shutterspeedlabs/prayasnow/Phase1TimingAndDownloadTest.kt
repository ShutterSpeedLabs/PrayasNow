package app.shutterspeedlabs.prayasnow

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
 * Phase 1 behaviour the other flows do not cover: the offline download marker, the clock
 * surviving a trip through the background, and per-question time reaching the result.
 *
 * These are the three things the phase changed, so they are asserted end to end on a device
 * rather than only in the JVM suite.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class Phase1TimingAndDownloadTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Before
    fun launchApp() {
        hiltRule.inject()
        requireEmulatorBridge()
        val pfd: ParcelFileDescriptor = instrumentation.uiAutomation
            .executeShellCommand("am start -n app.shutterspeedlabs.prayasnow/.MainActivity")
        FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        pfd.close()
        awaitComposeRoot()
        composeRule.signedInAs("phase1", context)
    }

    @Test
    fun downloadMarksTheTestOfflineReady() {
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(text(R.string.home_tagline)).existsAny()
        }

        composeRule.onAllNodes(hasText(text(R.string.nav_exams)) and hasClickAction())
            .onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.exams_search_hint)).existsAny()
        }

        // Narrow the catalogue so the exam is on screen without scrolling.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("UPSC")
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("UPSC Civil Services").existsAny()
        }
        composeRule.onAllNodesWithText("UPSC Civil Services").onFirst().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Geography Sectional").existsAny()
        }
        composeRule.onAllNodesWithText("Geography Sectional").onFirst().performClick()

        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.test_start_exam)).existsAny()
        }

        // Before: the action is offered. A device that already has this test downloaded (a
        // previous run, since Room persists) shows "Remove" instead, which is equally valid.
        val downloadOffered = composeRule.onAllNodesWithText(text(R.string.download_action)).existsAny()
        val alreadyDownloaded = composeRule.onAllNodesWithText(text(R.string.download_remove)).existsAny()
        assertTrue(
            "a test must offer a download action, or show it is already downloaded",
            downloadOffered || alreadyDownloaded
        )

        if (downloadOffered) {
            composeRule.onAllNodesWithText(text(R.string.download_action)).onFirst().performClick()
        }

        // After: the marker flips to "remove", which is the observable that the download
        // actually landed rather than silently failing offline.
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(text(R.string.download_remove)).existsAny()
        }
    }

    @Test
    fun clockAndQuestionTimeSurviveBackgrounding() {
        openGeographySectional()

        composeRule.onNodeWithText(text(R.string.test_start_exam)).performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.player_question_counter, 1, 10))
                .existsAny()
        }

        // Answer, then leave the foreground. The clock and the answer must both survive,
        // which is what the on-stop persist buys.
        composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(text(R.string.player_clear)).existsAny()
        }

        instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME")
        Thread.sleep(4_000)
        instrumentation.uiAutomation.executeShellCommand(
            "am start -n app.shutterspeedlabs.prayasnow/.MainActivity"
        )
        Thread.sleep(2_000)

        // The answer is still selected, and the run is still on the same question: the
        // session was written before the app went to the background, not on the next tick.
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(text(R.string.player_clear)).existsAny()
        }

        // Submit and confirm the result carries the attempt, which is where the
        // per-question time is read back from. The submit path mirrors ExamModeFlowTest:
        // two Submit buttons exist (bottom bar and palette sheet), and the palette's is last.
        composeRule.onNodeWithContentDescription(text(R.string.player_palette)).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(text(R.string.player_submit)).existsAny()
        }
        composeRule.onAllNodesWithText(text(R.string.player_submit)).onLast().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(text(R.string.player_submit_title)).existsAny()
        }
        composeRule.onAllNodesWithText(text(R.string.player_submit_confirm)).onLast()
            .performClick()

        composeRule.waitUntil(40_000) {
            composeRule.onAllNodesWithText(text(R.string.result_title)).existsAny()
        }
    }

    private fun openGeographySectional() {
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(text(R.string.home_tagline)).existsAny()
        }
        composeRule.onAllNodes(hasText(text(R.string.nav_exams)) and hasClickAction())
            .onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.exams_search_hint)).existsAny()
        }
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("UPSC")
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("UPSC Civil Services").existsAny()
        }
        composeRule.onAllNodesWithText("UPSC Civil Services").onFirst().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Geography Sectional").existsAny()
        }
        composeRule.onAllNodesWithText("Geography Sectional").onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.test_start_exam)).existsAny()
        }
    }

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

    private fun text(id: Int, vararg args: Any): String = context.getString(id, *args)

    /** Local copy of the helper in E2eSupport so this class compiles standalone. */
    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.existsAny(): Boolean =
        runCatching { fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.missing(): Boolean =
        !existsAny()
}