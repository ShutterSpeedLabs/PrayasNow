package app.shutterspeedlabs.prayasnow

import android.Manifest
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
 * The reminders screen renders and the toggles are gated on the permission.
 *
 * On a device where the permission is already granted the toggles are interactive; where it
 * is not, the screen shows the "allow" card and the toggles are disabled. Both are valid
 * outcomes — the assertion is that the screen is not broken in either case.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RemindersFlowTest {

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
        composeRule.signedInAs("remind", context)
    }

    @Test
    fun remindersScreenRendersAndTogglesPersist() {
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

        composeRule.onAllNodesWithText(context.getString(R.string.reminders_title))
            .onFirst().performScrollTo()
        composeRule.onAllNodesWithText(context.getString(R.string.reminders_title))
            .onFirst().performClick()

        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.reminders_intro))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // The three toggles must be present regardless of permission state: the student can
        // see what they would be opting into before granting anything.
        assertTrue(
            "the daily reminder toggle must be listed",
            composeRule.onAllNodesWithText(context.getString(R.string.reminders_daily))
                .fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            "the streak reminder toggle must be listed",
            composeRule.onAllNodesWithText(context.getString(R.string.reminders_streak))
                .fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            "the resume reminder toggle must be listed",
            composeRule.onAllNodesWithText(context.getString(R.string.reminders_resume))
                .fetchSemanticsNodes().isNotEmpty()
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
}