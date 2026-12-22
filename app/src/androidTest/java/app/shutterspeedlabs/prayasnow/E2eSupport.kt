package app.shutterspeedlabs.prayasnow

import android.content.Context
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.espresso.Espresso
import org.junit.Assume.assumeTrue

/**
 * Every instrumented test must run on the emulator suite, and `configureEmulators()` only
 * repoints the SDKs when the suite is bridged to the device with `adb reverse`. Without that
 * bridge the app silently keeps talking to the production project, and a UI test would then
 * create real accounts and real documents there, so each test asserts the repoint happened
 * before it does anything else.
 */
fun requireEmulatorBridge() {
    configureEmulators()
    assumeTrue(
        "Firebase is not on the emulator ($emulatorBootstrap). Start the suite with " +
            "`npx firebase emulators:start --only auth,firestore` and bridge it to the device " +
            "under test with `adb -s <device> reverse tcp:9099 tcp:9099` and " +
            "`adb -s <device> reverse tcp:8080 tcp:8080`.",
        emulatorConfigured
    )
}

/**
 * Compose throws `IllegalStateException` from `fetchSemanticsNodes` while no composition
 * exists — during the first frames after a launch, and again after the runner finishes the
 * activity at the end of a class. These helpers turn that into "nothing yet", so a poll
 * keeps waiting instead of failing the test.
 */
fun SemanticsNodeInteractionCollection.existsAny(): Boolean =
    runCatching { fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

fun SemanticsNodeInteractionCollection.missing(): Boolean = !existsAny()

fun SemanticsNodeInteractionCollection.countOrZero(): Int =
    runCatching { fetchSemanticsNodes().size }.getOrDefault(0)

/**
 * Puts the app into a known signed-in state with a throwaway account owned by [tag].
 *
 * The flow classes share one installed app, and Gradle may start any of them after a class
 * that signed out or deleted its account — which left the catalogue screens unreachable and
 * the first assertion timing out on the login screen. Creating a fresh profile instead of
 * inheriting whatever session happens to be there makes each flow independent of execution
 * order, and a new account is also the state the flow assertions assume: no attempts or
 * bookmarks yet.
 */
fun ComposeTestRule.signedInAs(tag: String, context: Context) {
    fun text(id: Int) = context.getString(id)
    fun showing(value: String) = onAllNodesWithText(value).existsAny()

    val home = text(R.string.home_tagline)
    val login = text(R.string.login_welcome_subtitle)
    waitUntil(40_000) { showing(home) || showing(login) }

    if (showing(home)) {
        onAllNodes(hasText(text(R.string.nav_profile)) and hasClickAction()).onLast().performClick()
        waitUntil(20_000) { showing(text(R.string.profile_menu_title)) }
        // The Profile menu is a scrolling LazyColumn and has grown (mistakes, reminders), so
        // the destructive row at the bottom may not be composed. Scroll to the end first: a
        // fixed index would be wrong for the admin menu, which has more rows.
        onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(10)
        waitUntil(10_000) { showing(text(R.string.action_sign_out)) }
        onAllNodesWithText(text(R.string.action_sign_out)).onFirst().performClick()
        waitUntil(10_000) { showing(text(R.string.profile_sign_out_title)) }
        onAllNodesWithText(text(R.string.action_sign_out)).onLast().performClick()
        waitUntil(30_000) { showing(login) }
    }

    // The login form keeps its state (rememberSaveable) across flows, so it may already be in
    // sign-up mode; only click the toggle when the sign-up form is not showing.
    if (!showing(text(R.string.login_create_subtitle))) {
        onAllNodesWithText(text(R.string.login_create_account)).onFirst().performClick()
    }
    waitUntil(10_000) { showing(text(R.string.login_create_subtitle)) }
    waitUntil(10_000) { onAllNodes(hasSetTextAction()).countOrZero() == 3 }
    val fields = onAllNodes(hasSetTextAction())
    // Replace instead of appending: stale text from the previous flow would otherwise make
    // the email invalid and the sign-up button would silently do nothing.
    fields[0].performTextReplacement("Flow Tester")
    fields[1].performTextReplacement("prayas.$tag.${System.currentTimeMillis()}@example.com")
    fields[2].performTextReplacement("Prayas#2026")
    // The password field keeps the IME open, and on small screens it covers the submit
    // button, so the click would land on the keyboard instead.
    Espresso.closeSoftKeyboard()
    onAllNodesWithText(text(R.string.login_sign_up)).onFirst().performClick()
    try {
        waitUntil(40_000) { showing(home) }
    } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
        // Print the screen so a timeout in CI says what it was stuck on, not just where.
        println("signedInAs($tag) timed out after sign-up:\n" + onRoot().printToString())
        throw e
    }
}
