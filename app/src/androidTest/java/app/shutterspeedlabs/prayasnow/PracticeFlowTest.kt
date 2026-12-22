package app.shutterspeedlabs.prayasnow

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class PracticeFlowTest {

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
        composeRule.signedInAs("practice", context)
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

    private fun waitForText(value: String, timeoutMs: Long = 30_000) {
        try {
            composeRule.waitUntil(timeoutMs) {
                composeRule.onAllNodesWithText(value).existsAny()
            }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            val dump = runCatching { composeRule.onRoot().printToString() }
                .getOrElse { "(screen dump unavailable: ${it.message})" }
            println("waitForText timed out waiting for: $value\n$dump")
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
    fun practiceAttemptBookmarkAndHistory() {
        waitForText(text(R.string.home_tagline))
        shot("01_home")

        clickNav(text(R.string.nav_exams))
        waitForText(text(R.string.exams_search_hint))
        shot("02_exams")

        // The catalogue now holds duplicate-named school exams (CBSE class 6 and
        // CBSE Class 6), so the exact-named card can be below the fold; filter via search.
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("CBSE Class 6")
        composeRule.waitUntil(20_000) {
            runCatching { composeRule.onAllNodesWithText("CBSE Class 6").fetchSemanticsNodes().size }
                .getOrDefault(0) == 2
        }
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onAllNodesWithText("CBSE Class 6").onLast().performClick()
        waitForText(text(R.string.exam_tests_title, 1))
        shot("03_exam_detail")

        composeRule.onAllNodesWithText("Science Essentials").onFirst().performClick()
        waitForText(text(R.string.test_start_practice))
        shot("04_test_detail")

        composeRule.onNodeWithText(text(R.string.test_start_practice))
            .performScrollTo()
            .performClick()
        waitForText(text(R.string.player_question_counter, 1, 10))
        shot("05_player_question")

        val questionTotal = 10
        for (index in 1..questionTotal) {
            composeRule.onAllNodes(hasText("A") and hasClickAction()).onFirst().performClick()

            val correct = text(R.string.player_practice_correct)
            val incorrect = text(R.string.player_practice_incorrect)
            composeRule.waitUntil(15_000) {
                composeRule.onAllNodesWithText(correct).existsAny() ||
                    composeRule.onAllNodesWithText(incorrect).existsAny()
            }
            if (index == 1) shot("06_practice_feedback")

            composeRule.onNodeWithText(text(R.string.action_next)).performClick()
            if (index < questionTotal) {
                waitForText(text(R.string.player_question_counter, index + 1, questionTotal))
            }
        }

        waitForText(text(R.string.player_submit_title))
        composeRule.onAllNodesWithText(text(R.string.player_submit_confirm)).onLast().performClick()
        waitForText(text(R.string.result_title), 30_000)
        // The share action must be offered on the result: it is the app's only growth
        // surface, and a result without it is a dead end.
        waitForText(text(R.string.share_result), 10_000)
        shot("07_result_summary")

        composeRule.onNodeWithText(text(R.string.result_tab_analysis)).performClick()
        waitForText(text(R.string.result_analysis_title))
        // The phase-2 analysis blocks: difficulty ladder is always present (the bank tags
        // every question), while the time chart appears only when time was recorded.
        waitForText(text(R.string.result_difficulty_title))
        waitForText(text(R.string.result_time_chart_title), 20_000)
        shot("08_result_analysis")

        composeRule.onNodeWithText(text(R.string.result_tab_solutions)).performClick()
        val save = text(R.string.result_bookmark_add)
        val unsave = text(R.string.result_bookmark_remove)
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithContentDescription(save).existsAny() ||
                composeRule.onAllNodesWithContentDescription(unsave).existsAny()
        }
        // A previous run may already have saved this question, so start from the
        // unsaved side of the toggle.
        if (composeRule.onAllNodesWithContentDescription(save).missing()) {
            composeRule.onAllNodesWithContentDescription(unsave).onFirst().performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithContentDescription(save).existsAny()
            }
        }
        composeRule.onAllNodesWithContentDescription(save).onFirst().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription(unsave).existsAny()
        }
        shot("09_result_solutions")

        composeRule.onNodeWithContentDescription(text(R.string.action_close)).performClick()
        waitForText(text(R.string.home_tagline))
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(text(R.string.home_stat_tests))
                .existsAny()
        }
        shot("10_home_after_attempt")

        clickNav(text(R.string.nav_history))
        waitForText("Science Essentials")
        shot("11_history")

        clickNav(text(R.string.nav_profile))
        waitForText(text(R.string.profile_menu_title))
        shot("12_profile")

        composeRule.onAllNodesWithText(text(R.string.bookmarks_title)).onFirst().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithContentDescription(text(R.string.bookmarks_remove))
                .existsAny()
        }
        shot("13_bookmarks")

        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        waitForText(text(R.string.profile_menu_title))
        composeRule.onNodeWithText(text(R.string.bookmarks_title)).assertIsDisplayed()
    }
}
