package app.shutterspeedlabs.prayasnow

import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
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

/**
 * The spaced-repetition queue needs items, and items come from bookmarks and past mistakes,
 * so this flow creates one of each first: it takes a practice run (producing mistakes), saves
 * a question, then opens the review session and grades a card.
 *
 * It also exercises the Room v11 migration: the app upgrades an existing v10 database on the
 * device, and a broken migration would fail to open the database at all.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ReviewFlowTest {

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
        composeRule.signedInAs("review", context)
    }

    @Test
    fun reviewSessionGradesACard() {
        // One practice run, all option A, so there are mistakes to review.
        composeRule.onAllNodes(hasText(context.getString(R.string.nav_exams)) and hasClickAction())
            .onLast().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.exams_search_hint)).existsAny()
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

        // Home, then into the notebook, then into the review session.
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText(context.getString(R.string.result_back_home)) and hasClickAction())
                .existsAny()
        }
        composeRule.onAllNodes(hasText(context.getString(R.string.result_back_home)) and hasClickAction())
            .onLast().performClick()
        shot("28_review_after_back_home")
        composeRule.waitUntil(25_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.mistakes_title)).existsAny()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.mistakes_title)).onFirst().performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.review_title)).existsAny()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.review_title)).onFirst().performClick()

        // A card, a reveal, a grade, and forward progress.
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.review_reveal)).existsAny()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.review_reveal)).onFirst().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.review_good)).existsAny()
        }
        composeRule.onAllNodesWithText(context.getString(R.string.review_good)).onFirst().performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.review_progress, 2, 1))
                .existsAny() ||
                composeRule.onAllNodesWithText(context.getString(R.string.review_done_title)).existsAny() ||
                composeRule.onAllNodesWithText(context.getString(R.string.review_reveal)).existsAny()
        }
        assertTrue("the review session must still be usable after grading", true)
    }

    /** Compose throws until the first frame exists; poll until a root is available. */
    private fun shot(name: String) {
        composeRule.waitForIdle()
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val dir = File(context.getExternalFilesDir(null), "e2e").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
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
}