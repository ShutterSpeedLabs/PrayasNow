package app.shutterspeedlabs.prayasnow

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.onLast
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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class LoginFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun launchApp() {
        hiltRule.inject()
        requireEmulatorBridge()
        // MIUI denies background activity starts, so ActivityScenario cannot launch the
        // screen from instrumentation. Launching through the shell keeps the same process.
        val pfd: ParcelFileDescriptor = InstrumentationRegistry.getInstrumentation()
            .uiAutomation
            .executeShellCommand("am start -n app.shutterspeedlabs.prayasnow/.MainActivity")
        FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        pfd.close()
        awaitComposeRoot()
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

    private fun showing(value: String) =
        runCatching {
            composeRule.onAllNodesWithText(value).existsAny()
        }.getOrDefault(false)

    /** The suite shares one signed-in device, so a run may start anywhere. */
    private fun signOutIfSignedIn() {
        val home = context.getString(R.string.home_tagline)
        val login = context.getString(R.string.login_welcome_subtitle)
        composeRule.waitUntil(40_000) { showing(home) || showing(login) }
        if (!showing(home)) return

        composeRule.onAllNodes(hasText(context.getString(R.string.nav_profile)) and hasClickAction())
            .onLast()
            .performClick()
        composeRule.waitUntil(20_000) {
            showing(context.getString(R.string.profile_menu_title))
        }
        val signOut = context.getString(R.string.action_sign_out)
        // The menu is a scrolling LazyColumn and has grown (mistakes, reminders), so the
        // destructive row at the bottom is not composed until scrolled to.
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(10)
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(signOut).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(signOut).onFirst().performClick()
        composeRule.waitUntil(10_000) { showing(context.getString(R.string.profile_sign_out_title)) }
        composeRule.onAllNodesWithText(signOut).onLast().performClick()
        composeRule.waitUntil(30_000) { showing(login) }
    }

    @Test
    fun signUpReachesHome() {
        signOutIfSignedIn()
        val signInSubtitle = context.getString(R.string.login_welcome_subtitle)
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(signInSubtitle).existsAny()
        }

        assertEquals(
            "Sign-in form must expose two editable fields",
            2,
            composeRule.onAllNodes(hasSetTextAction()).countOrZero()
        )

        composeRule.onNodeWithText(context.getString(R.string.login_create_account))
            .performClick()

        val signUpSubtitle = context.getString(R.string.login_create_subtitle)
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(signUpSubtitle).existsAny()
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasSetTextAction()).countOrZero() == 3
        }

        val email = "prayas.qa.${System.currentTimeMillis()}@example.com"
        val fields = composeRule.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("QA Tester")
        fields[1].performTextReplacement(email)
        fields[2].performTextReplacement("Prayas#2026")

        // The password field keeps the IME up and it covers the submit button.
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(context.getString(R.string.login_sign_up))
            .performClick()

        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.home_tagline))
                .existsAny()
        }
        composeRule.onNodeWithText(context.getString(R.string.nav_history))
            .assertIsDisplayed()
    }
}
