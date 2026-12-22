package app.shutterspeedlabs.prayasnow

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
 * The syllabus tracker renders coverage for an exam.
 *
 * For a new account nothing is met, so the honest expectation is a full "not started" list
 * rather than an empty screen: that is the tracker doing its job on day one.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SyllabusFlowTest {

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
        composeRule.signedInAs("syllabus", context)
    }

    @Test
    fun syllabusShowsCoverage() {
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
            composeRule.onAllNodesWithText(text(R.string.syllabus_title)).existsAny()
        }
        composeRule.onAllNodesWithText(text(R.string.syllabus_title)).onFirst().performClick()

        // Either the coverage card (some attempts) or the "nothing to track" state (none) --
        // but never a blank screen.
        composeRule.waitUntil(25_000) {
            composeRule.onAllNodesWithText(text(R.string.syllabus_overall)).existsAny() ||
                composeRule.onAllNodesWithText(text(R.string.syllabus_empty_title)).existsAny() ||
                composeRule.onAllNodesWithText(text(R.string.syllabus_all_title)).existsAny()
        }
        assertTrue(
            "syllabus must render coverage, a topic list, or an honest empty state",
            composeRule.onAllNodesWithText(text(R.string.syllabus_overall)).existsAny() ||
                composeRule.onAllNodesWithText(text(R.string.syllabus_all_title)).existsAny() ||
                composeRule.onAllNodesWithText(text(R.string.syllabus_empty_title)).existsAny()
        )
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
}