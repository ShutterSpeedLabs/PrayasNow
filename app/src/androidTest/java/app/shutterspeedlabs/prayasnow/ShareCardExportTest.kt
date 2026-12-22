package app.shutterspeedlabs.prayasnow

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The share card must produce a real PNG.
 *
 * The unit tests pin the *text*; this pins the *image*: a file is written into the share
 * cache, it is a valid PNG, and it has plausible dimensions. Without this the share action
 * could silently export a blank or zero-byte file and every other test would still pass.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ShareCardExportTest {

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
        composeRule.signedInAs("share", context)
    }

    @Test
    fun shareCardIsAValidPng() {
        // Same navigation as PracticeFlowTest, which is known to reach the test detail
        // screen on this device: Exams → CBSE Class 6 → Science Essentials.
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(text(R.string.home_tagline)).existsAny()
        }
        composeRule.onAllNodes(hasText(text(R.string.nav_exams)) and hasClickAction())
            .onLast().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.exams_search_hint)).existsAny()
        }
        // The catalogue now holds duplicate-named school exams (CBSE class 6 and
        // CBSE Class 6), so the exact-named card can be below the fold; filter via search.
        // The field's own text also matches the exact selector, so the card is the last match.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("CBSE Class 6")
        composeRule.waitUntil(20_000) {
            runCatching { composeRule.onAllNodesWithText("CBSE Class 6").fetchSemanticsNodes().size }
                .getOrDefault(0) == 2
        }
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onAllNodesWithText("CBSE Class 6").onLast().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText("Science Essentials").existsAny()
        }
        composeRule.onAllNodesWithText("Science Essentials").onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.test_start_practice)).existsAny()
        }
        composeRule.onNodeWithText(text(R.string.test_start_practice))
            .performScrollTo()
            .performClick()

        // Practice mode: after answering, the Next button on the last question opens the
        // submit confirmation rather than a Submit button in the bar.
        val questionTotal = 10
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(
                text(R.string.player_question_counter, 1, questionTotal)
            ).existsAny()
        }
        for (index in 1..questionTotal) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodes(hasText("A") and hasClickAction()).existsAny()
            }
            composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()
            composeRule.waitUntil(15_000) {
                composeRule.onAllNodesWithText(text(R.string.player_practice_correct)).existsAny() ||
                    composeRule.onAllNodesWithText(text(R.string.player_practice_incorrect)).existsAny()
            }
            composeRule.onNodeWithText(text(R.string.action_next)).performClick()
        }
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(text(R.string.player_submit_title)).existsAny()
        }
        composeRule.onAllNodesWithText(text(R.string.player_submit_confirm)).onLast().performClick()

        composeRule.waitUntil(40_000) {
            composeRule.onAllNodesWithText(text(R.string.result_title)).existsAny()
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(text(R.string.share_result)).existsAny()
        }

        // The share intent opens a system chooser, so the file is checked on disk rather
        // than through the UI: the chooser is outside this instrumentation's control.
        val before = shareDir().listFiles()?.size ?: 0
        composeRule.onAllNodesWithText(text(R.string.share_result)).onFirst().performClick()
        // The chooser appears over the app; give the export a moment to land.
        Thread.sleep(3_000)

        val files = shareDir().listFiles()?.filter { it.name.endsWith(".png") }.orEmpty()
        assertTrue(
            "sharing must write a PNG into the share cache (had $before before, ${files.size} after)",
            files.isNotEmpty()
        )
        val png = files.maxBy { it.lastModified() }
        val bytes = png.readBytes()
        assertTrue("the shared image must not be empty", bytes.isNotEmpty())
        // PNG signature: 89 50 4E 47 0D 0A 1A 0A
        assertEquals(0x89.toByte(), bytes[0])
        assertEquals(0x50.toByte(), bytes[1])
        assertEquals(0x4E.toByte(), bytes[2])
        assertEquals(0x47.toByte(), bytes[3])
        assertTrue("a share card should be more than a few kilobytes", bytes.size > 2_000)
    }

    private fun shareDir(): File = File(context.cacheDir, "shared_cards")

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

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.existsAny(): Boolean =
        runCatching { fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
}