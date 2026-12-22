package app.shutterspeedlabs.prayasnow

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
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
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ExamModeFlowTest {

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
        composeRule.signedInAs("exam", context)
    }

    /**
     * Compose throws rather than returning an empty list until the first frame exists, so
     * every poll has a root to look at before it starts. The activity is finished between
     * test classes, which makes this the only reliable way to run more than one in a
     * single instrumentation.
     */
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

    private fun waitForValue(value: String, timeoutMs: Long = 30_000) {
        try {
            composeRule.waitUntil(timeoutMs) {
                composeRule.onAllNodesWithText(value).existsAny()
            }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            println("waitForValue timed out waiting for: $value\n" + composeRule.onRoot().printToString())
            throw e
        }
    }

    private fun clickNav(label: String) {
        composeRule.onAllNodes(hasText(label) and hasClickAction()).onLast().performClick()
    }

    private fun shot(name: String) {
        composeRule.waitForIdle()
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val dir = File(context.getExternalFilesDir(null), "e2e").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    @Test
    fun timedExamUsesPaletteMarkingAndNegativeScoring() {
        waitForValue(text(R.string.home_tagline))

        clickNav(text(R.string.nav_exams))
        waitForValue(text(R.string.exams_search_hint))
        // UPSC sits below the fold in the LazyColumn (current-affairs and school groups
        // come first) and off-screen items have no semantics nodes, so narrow the list
        // with the screen's own search field instead of scrolling to an uncomposed item.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("UPSC")
        waitForValue("UPSC Civil Services")
        composeRule.onAllNodesWithText("UPSC Civil Services").onFirst().performClick()
        waitForValue(text(R.string.exam_tests_title, 2))
        composeRule.onAllNodesWithText("Geography Sectional").onFirst().performClick()
        waitForValue(text(R.string.test_start_exam))
        shot("20_exam_test_detail")

        assertTrue(
            "A timed test must show its clock length",
            composeRule.onAllNodesWithText(text(R.string.test_minutes, 10))
                .existsAny()
        )
        assertTrue(
            "A competitive test must warn about negative marking",
            composeRule.onAllNodesWithText(text(R.string.test_negative, 33))
                .existsAny()
        )

        composeRule.onNodeWithText(text(R.string.test_start_exam)).performClick()
        waitForValue(text(R.string.player_question_counter, 1, 10))
        waitForValue(text(R.string.player_mode_exam))
        shot("21_exam_player")

        // The clock is running, so a mm:ss chip must be on screen.
        val clockText = SemanticsMatcher("shows a mm:ss clock") { node ->
            val texts = if (node.config.contains(SemanticsProperties.Text)) {
                node.config[SemanticsProperties.Text]
            } else {
                emptyList()
            }
            texts.any { value -> CLOCK.matches(value.text) }
        }
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodes(clockText).existsAny()
        }

        // Mark for review flips its own action label.
        composeRule.onNodeWithContentDescription(text(R.string.player_mark)).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription(text(R.string.player_unmark))
                .existsAny()
        }

        // Answering in exam mode must not reveal whether the answer is right.
        composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(text(R.string.player_clear)).existsAny()
        }
        assertTrue(
            "Exam mode must not show practice feedback",
            composeRule.onAllNodesWithText(text(R.string.player_practice_correct))
                .missing()
        )
        shot("22_exam_answered")

        composeRule.onNodeWithContentDescription(text(R.string.player_palette)).performClick()
        waitForValue(text(R.string.player_palette_counts, 1, 1, 9), 10_000)
        shot("23_exam_palette")
        composeRule.onNodeWithText("7").performClick()
        waitForValue(text(R.string.player_question_counter, 7, 10))

        composeRule.onNodeWithContentDescription(text(R.string.player_palette)).performClick()
        waitForValue(text(R.string.player_legend_marked))
        composeRule.onAllNodesWithText(text(R.string.player_submit)).onLast().performClick()
        waitForValue(text(R.string.player_submit_title))
        assertTrue(
            "The submit prompt must count what is still blank",
            composeRule.onAllNodesWithText(text(R.string.player_submit_message, 9))
                .existsAny()
        )
        shot("24_exam_submit_dialog")
        composeRule.onAllNodesWithText(text(R.string.player_submit_confirm)).onLast().performClick()

        waitForValue(text(R.string.result_title), 30_000)
        waitForValue(text(R.string.result_mode_exam))
        shot("25_exam_result")
        assertTrue(
            "Nine blanks must be reported as unattempted",
            composeRule.onAllNodesWithText("9").existsAny()
        )

        composeRule.onNodeWithText(text(R.string.result_tab_solutions)).performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithContentDescription(text(R.string.q_correct))
                .existsAny()
        }
        shot("26_exam_solutions")
        // Only the first cards are composed, so the blank answers need a scroll.
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(3)
        waitForValue(text(R.string.result_not_answered), 15_000)
        shot("27_exam_solutions_blank")

        composeRule.onNodeWithContentDescription(text(R.string.action_close)).performClick()
        waitForValue(text(R.string.home_tagline))
    }

    @Test
    fun switchingModeWhileAnExamIsOpenConfirmsFirst() {
        clickNav(text(R.string.nav_exams))
        waitForValue(text(R.string.exams_search_hint))
        // UPSC sits below the fold in the LazyColumn (current-affairs and school groups
        // come first) and off-screen items have no semantics nodes, so narrow the list
        // with the screen's own search field instead of scrolling to an uncomposed item.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("UPSC")
        waitForValue("UPSC Civil Services")
        composeRule.onAllNodesWithText("UPSC Civil Services").onFirst().performClick()
        waitForValue(text(R.string.exam_tests_title, 2))
        composeRule.onAllNodesWithText("Geography Sectional").onFirst().performClick()
        waitForValue(text(R.string.test_start_exam))

        composeRule.onNodeWithText(text(R.string.test_start_exam)).performClick()
        waitForValue(text(R.string.player_question_counter, 1, 10))
        composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()

        // Leaving mid-exam is what puts a session in the way of the next mode choice. The
        // test detail screen survives the round trip, so this is the moment its view of the
        // session has to refresh — it used to read it once, on a screen where no session
        // existed yet, and the tap below then resumed the exam attempt in practice clothing.
        composeRule.onNodeWithContentDescription(text(R.string.action_close)).performClick()
        waitForValue(text(R.string.player_leave_title))
        composeRule.onAllNodesWithText(text(R.string.player_leave_confirm)).onLast().performClick()
        waitForValue(text(R.string.test_resume_title))

        // With the resume card on screen the practice button sits below the fold in the
        // scrollable column; scroll it into view first, like a user would.
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onAllNodes(hasText(text(R.string.test_start_practice)) and hasClickAction())
            .onFirst().performScrollTo().performClick()
        waitForValue(text(R.string.test_start_over_title))

        composeRule.onAllNodesWithText(text(R.string.test_start_over)).onLast().performClick()
        waitForValue(text(R.string.player_mode_practice))

        // Practice answers are graded on the spot; an exam attempt would stay silent.
        composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(text(R.string.player_practice_correct)).existsAny() ||
                composeRule.onAllNodesWithText(text(R.string.player_practice_incorrect)).existsAny()
        }
        shot("30_mode_switch_practice")
    }

    private companion object {
        val CLOCK = Regex("^\\d{1,2}:\\d{2}$")
    }
}
