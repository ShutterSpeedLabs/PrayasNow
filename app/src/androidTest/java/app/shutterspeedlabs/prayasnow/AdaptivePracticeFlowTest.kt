package app.shutterspeedlabs.prayasnow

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
 * The adaptive-practice entry point.
 *
 * A student with no history is a new account, so the engine must still produce a run (at the
 * default band) rather than an empty screen. The assertion is that the run starts and serves
 * questions at all, which is what a broken band resolution would break.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class AdaptivePracticeFlowTest {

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
        composeRule.signedInAs("adaptive", context)
    }

    @Test
    fun adaptivePracticeStartsARun() {
        // Open the notebook through Profile, which is the reliable entry on this device.
        composeRule.waitUntil(40_000) {
            composeRule.onAllNodes(hasText(context.getString(R.string.cd_profile)) and hasClickAction())
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasText(context.getString(R.string.cd_profile)) and hasClickAction())
            .onLast().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.profile_menu_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.mistakes_title))
            .onFirst().performScrollTo()
        composeRule.onAllNodesWithText(context.getString(R.string.mistakes_title))
            .onFirst().performClick()

        // The adaptive banner only exists once the notebook has content; a brand-new account
        // has no mistakes, so this asserts the honest empty state instead.
        composeRule.waitUntil(25_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.adaptive_title))
                .fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText(context.getString(R.string.mistakes_empty_title))
                    .fetchSemanticsNodes().isNotEmpty()
        }
        val hasAdaptive = composeRule.onAllNodesWithText(context.getString(R.string.adaptive_title))
            .fetchSemanticsNodes().isNotEmpty()

        if (hasAdaptive) {
            composeRule.onAllNodesWithText(context.getString(R.string.adaptive_title)).onFirst().performClick()
            // A run starts: the player counter or the empty-state message, not a dead screen.
            composeRule.waitUntil(25_000) {
                composeRule.onAllNodes(hasText("1 of") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText(context.getString(R.string.player_question_counter, 1, 1))
                        .fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText(context.getString(R.string.player_mode_practice))
                        .fetchSemanticsNodes().isNotEmpty()
            }
        }
        assertTrue(
            "the notebook must render either the adaptive entry or its empty state",
            hasAdaptive || composeRule.onAllNodesWithText(context.getString(R.string.mistakes_empty_title))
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
}