package app.shutterspeedlabs.prayasnow

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
class AccountLifecycleTest {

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
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(value).existsAny()
        }
    }

    private fun isShowing(value: String): Boolean =
        composeRule.onAllNodesWithText(value).existsAny()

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

    private fun signOutIfSignedIn() {
        composeRule.waitUntil(30_000) {
            isShowing(text(R.string.home_tagline)) || isShowing(text(R.string.login_welcome_subtitle))
        }
        assertTrue(
            "Neither Home nor the login screen appeared",
            isShowing(text(R.string.home_tagline)) || isShowing(text(R.string.login_welcome_subtitle))
        )
        if (!isShowing(text(R.string.home_tagline))) return

        clickNav(text(R.string.nav_profile))
        waitForValue(text(R.string.profile_menu_title))
        // The menu is a scrolling LazyColumn and has grown (mistakes, reminders), so scroll
        // before looking for the row at the bottom.
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(10)
        waitForValue(text(R.string.action_sign_out))
        composeRule.onAllNodesWithText(text(R.string.action_sign_out)).onFirst().performClick()
        waitForValue(text(R.string.profile_sign_out_title))
        composeRule.onAllNodesWithText(text(R.string.action_sign_out)).onLast().performClick()
        waitForValue(text(R.string.login_welcome_subtitle))
    }

    /**
     * Relaunches the activity after a sign-out.
     *
     * MIUI blocks background activity starts, and sign-out finishes the task, so the login
     * screen can be gone by the time the next step runs. `am start` through the shell is the
     * documented workaround (see README), and it is idempotent: an already-running activity is
     * just brought forward.
     */
    private fun relaunchIfNeeded() {
        runCatching {
            val pfd: ParcelFileDescriptor = instrumentation.uiAutomation
                .executeShellCommand("am start -n app.shutterspeedlabs.prayasnow/.MainActivity")
            FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
            pfd.close()
        }
        awaitComposeRoot()
    }

    private fun signUp(name: String, email: String, password: String) {
        // The form state survives across tests (rememberSaveable), so only toggle to
        // sign-up mode when it is not already showing.
        if (!isShowing(text(R.string.login_create_subtitle))) {
            composeRule.onAllNodesWithText(text(R.string.login_create_account)).onFirst().performClick()
        }
        waitForValue(text(R.string.login_create_subtitle))
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasSetTextAction()).countOrZero() == 3
        }
        val fields = composeRule.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement(name)
        fields[1].performTextReplacement(email)
        fields[2].performTextReplacement(password)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onAllNodesWithText(text(R.string.login_sign_up)).onFirst().performClick()
        waitForValue(text(R.string.home_tagline), 40_000)
    }

    @Test
    fun signUpSignInAndDeleteAccount() {
        val email = "prayas.del.${System.currentTimeMillis()}@example.com"
        val password = "Prayas#2026"

        signOutIfSignedIn()
        shot("30_login")
        relaunchIfNeeded()

        signUp("Delete Me", email, password)
        shot("31_signed_up_home")

        signOutIfSignedIn()
        relaunchIfNeeded()

        // Sign back in with the same credentials: this is the path a returning user takes.
        // The form may still be in sign-up mode (rememberSaveable), where fields[0] would
        // be the name field — toggle back to sign-in first.
        if (isShowing(text(R.string.login_create_subtitle))) {
            composeRule.onAllNodesWithText(text(R.string.login_create_account)).onFirst().performClick()
            waitForValue(text(R.string.login_welcome_subtitle))
        }
        val fields = composeRule.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement(email)
        fields[1].performTextReplacement(password)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onAllNodesWithText(text(R.string.login_sign_in)).onFirst().performClick()
        waitForValue(text(R.string.home_tagline), 40_000)
        shot("32_signed_in_home")

        clickNav(text(R.string.nav_profile))
        waitForValue(text(R.string.profile_menu_title))
        // The menu is a scrolling list and now has one more row than before (the mistake
        // notebook), so the destructive action at the bottom may need a scroll.
        composeRule.onAllNodesWithText(text(R.string.profile_delete_account)).fetchSemanticsNodes()
        if (composeRule.onAllNodesWithText(text(R.string.profile_delete_account)).fetchSemanticsNodes().isEmpty()) {
            composeRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(6)
            composeRule.waitForIdle()
        }
        composeRule.onAllNodesWithText(text(R.string.profile_delete_account)).onFirst().performClick()
        waitForValue(text(R.string.profile_delete_title))
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasSetTextAction()).existsAny()
        }
        composeRule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(password)
        shot("33_delete_dialog")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onAllNodesWithText(text(R.string.profile_delete_confirm)).onLast().performClick()

        val deadline = System.currentTimeMillis() + 60_000
        var rejected: String? = null
        var deleted = false
        while (System.currentTimeMillis() < deadline) {
            if (isShowing(text(R.string.login_welcome_subtitle))) {
                deleted = true
                break
            }
            rejected = REJECTION_MESSAGES.firstOrNull { isShowing(it) } ?: rejected
            Thread.sleep(500)
        }
        shot("33b_delete_outcome")
        assertTrue(
            "Account deletion did not complete (${rejected ?: "no result within 60s"}). A generic " +
                "\"Something went wrong\" here almost always means the Firestore rules deployed to " +
                "the project still deny deleting users/{uid}/sessions, /attempts or /bookmarks: " +
                "run `firebase deploy --only firestore:rules` and retry.",
            deleted
        )
        waitForValue(text(R.string.login_account_deleted), 10_000)
        shot("34_after_deletion")

        // The deleted account must not be able to sign in again.
        val signInFields = composeRule.onAllNodes(hasSetTextAction())
        signInFields[0].performTextInput(email)
        signInFields[1].performTextInput(password)
        composeRule.onAllNodesWithText(text(R.string.login_sign_in)).onFirst().performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodes(SemanticsMatcher("shows the deleted account error") { node ->
                val texts = if (node.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)) {
                    node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                } else {
                    emptyList()
                }
                texts.any { it.text.contains("couldn't find that account", ignoreCase = true) }
            }).existsAny()
        }
        shot("35_deleted_account_rejected")
    }

    private companion object {
        val REJECTION_MESSAGES = listOf(
            "Something went wrong",
            "The server did not respond in time"
        )
    }
}
