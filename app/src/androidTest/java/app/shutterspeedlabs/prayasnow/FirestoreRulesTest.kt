package app.shutterspeedlabs.prayasnow

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.shutterspeedlabs.prayasnow.data.TestMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks the rules the SDK is actually pointed at — the emulator's copy of `firestore.rules`
 * when one is reachable through `adb reverse`, which is the only mode this runs in. Every
 * read and write the app performs on a normal (non-admin) account is exercised here, so a
 * rule that drifted from the client fails a build rather than silently breaking account
 * deletion or content sync in production.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class FirestoreRulesTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    private val firestore get() = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    @Before
    fun setUp() {
        runBlocking {
            hiltRule.inject()
            requireEmulatorBridge()
            // The Auth emulator keeps its accounts in memory, so a session the app persisted on
            // the device from an earlier run carries a token this emulator never issued. Firestore
            // then reaches the rules anonymously for every request, not just the first one, so the
            // probe always signs in again and asks for a token minted by the running emulator.
            auth.signOut()
            val signedIn = runCatching { auth.signInWithEmailAndPassword(PROBE_EMAIL, PROBE_PASSWORD).await() }
                .recoverCatching { auth.createUserWithEmailAndPassword(PROBE_EMAIL, PROBE_PASSWORD).await() }
            assumeTrue("Could not sign in as the probe account: ${signedIn.exceptionOrNull()}", signedIn.isSuccess)
            val token = runCatching { auth.currentUser!!.getIdToken(true).await() }
            assumeTrue("The probe account has no usable token: ${token.exceptionOrNull()}", token.isSuccess)

            // Firestore builds its channel before that credential propagates to it, so the first
            // calls go out with an empty bearer; the emulator answers those with PERMISSION_DENIED,
            // or with UNKNOWN when it chokes parsing the blank header.
            awaitAuthenticatedQuery()
        }
    }

    private suspend fun awaitAuthenticatedQuery() {
        val deadline = System.currentTimeMillis() + 20_000
        var last: Throwable? = null
        while (System.currentTimeMillis() < deadline) {
            val outcome = runCatching { firestore.collection("exams").get().await() }
            last = outcome.exceptionOrNull()
            if (outcome.isSuccess) return
            val code = (last as? FirebaseFirestoreException)?.code
            val stillAnonymous = code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                code == FirebaseFirestoreException.Code.UNKNOWN
            // Anything else is a genuine problem, and the measured paths report it themselves.
            if (!stillAnonymous) return
            Thread.sleep(250)
        }
        // The bridge is guaranteed by requireEmulatorBridge() and `tools/rules-test` proves the
        // same rules accept this read, so a credential the emulator will not act on is a real
        // break rather than a missing environment.
        error("Firestore rejected the emulator-minted credential for 20s; last error: $last")
    }

    private suspend fun attempt(label: String, expectAllowed: Boolean, problems: MutableList<String>, block: suspend () -> Unit) {
        val outcome = runCatching { withTimeout(20_000) { block() } }
        val denied = (outcome.exceptionOrNull() as? FirebaseFirestoreException)?.code ==
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        val otherFailure = outcome.exceptionOrNull() != null && !denied
        val allowed = outcome.isSuccess
        when {
            expectAllowed && !allowed -> problems +=
                "$label must be allowed but was ${if (denied) "denied by the deployed rules" else "rejected: " + outcome.exceptionOrNull()?.message}"
            !expectAllowed && allowed -> problems += "$label must be denied but the rules allowed it"
            otherFailure -> problems += "$label failed for a non-rule reason: ${outcome.exceptionOrNull()?.message}"
        }
    }

    @Test
    fun deployedRulesCoverEveryClientPath() = runBlocking {
        val uid = auth.currentUser?.uid
        val user = requireNotNull(uid) { "setUp() should have signed the probe account in" }
        val problems = mutableListOf<String>()
        val userDoc = firestore.collection("users").document(user)

        attempt("read exams", true, problems) { firestore.collection("exams").get().await() }
        attempt("read tests", true, problems) { firestore.collection("tests").get().await() }
        attempt(
            "read questions by testId",
            true,
            problems
        ) { firestore.collection("questions").whereEqualTo("testId", "probe-test").get().await() }
        attempt("read own admins entry", true, problems) {
            firestore.collection("admins").document(user).get().await()
        }
        attempt("write own profile", true, problems) {
            userDoc.set(
                mapOf("uid" to user, "updatedAt" to System.currentTimeMillis()),
                com.google.firebase.firestore.SetOptions.merge()
            ).await()
        }

        val sessionDoc = userDoc.collection("sessions").document("probe-test")
        attempt("create session", true, problems) {
            sessionDoc.set(
                mapOf(
                    "testId" to "probe-test",
                    "examId" to "probe-exam",
                    "mode" to TestMode.PRACTICE.name,
                    "state" to "IN_PROGRESS",
                    "startedAtMs" to System.currentTimeMillis(),
                    "updatedAtMs" to System.currentTimeMillis()
                )
            ).await()
        }
        attempt("read session", true, problems) { sessionDoc.get().await() }
        attempt("delete session", true, problems) { sessionDoc.delete().await() }

        val bookmarkDoc = userDoc.collection("bookmarks").document("probe-question")
        attempt("create bookmark", true, problems) {
            bookmarkDoc.set(
                mapOf(
                    "questionId" to "probe-question",
                    "testId" to "probe-test",
                    "text" to "Probe question",
                    "options" to listOf("a", "b"),
                    "correctIndex" to 0,
                    "createdAtMs" to System.currentTimeMillis()
                )
            ).await()
        }
        attempt("delete bookmark", true, problems) { bookmarkDoc.delete().await() }

        val attemptDoc = userDoc.collection("attempts").document(UUID.randomUUID().toString())
        attempt("create attempt", true, problems) {
            attemptDoc.set(
                mapOf(
                    "attemptId" to attemptDoc.id,
                    "testId" to "probe-test",
                    "examId" to "probe-exam",
                    "mode" to TestMode.EXAM.name,
                    "submittedAtMs" to System.currentTimeMillis(),
                    "totalQuestions" to 1,
                    "correctCount" to 0,
                    "incorrectCount" to 1,
                    "unattemptedCount" to 0,
                    "scoreHundredths" to -33,
                    "maxScoreHundredths" to 100,
                    "accuracyPercent" to 0,
                    "createdAtMs" to System.currentTimeMillis()
                )
            ).await()
        }
        attempt("read attempt", true, problems) { attemptDoc.get().await() }
        attempt("delete attempt", true, problems) { attemptDoc.delete().await() }

        // A signed-in student must never be able to edit the catalogue or another account.
        attempt("write exams as a student", false, problems) {
            firestore.collection("exams").document("probe-exam-" + System.currentTimeMillis())
                .set(mapOf("name" to "Probe", "isActive" to true)).await()
        }
        attempt("write another profile", false, problems) {
            firestore.collection("users").document("someone-else").set(mapOf("email" to "x@y.z")).await()
        }
        attempt("write the admin registry", false, problems) {
            firestore.collection("admins").document(user).set(mapOf("grantedAt" to 1)).await()
        }

        // Per-test standing is written only by the Cloud Function, so a client read is the
        // whole contract and any client write must be refused.
        attempt("read test scores", true, problems) {
            firestore.collection("testScores").document("probe-test")
                .collection("entries").document(user).get().await()
        }
        attempt("read test score meta", true, problems) {
            firestore.collection("testScores").document("probe-test")
                .collection("meta").document("standing").get().await()
        }
        attempt("write a test score as a student", false, problems) {
            firestore.collection("testScores").document("probe-test")
                .collection("entries").document(user)
                .set(mapOf("uid" to user, "bestPercent" to 100.0, "entrants" to 1)).await()
        }

        // Notes are private and owner-writable, like bookmarks: a note written by someone
        // else must never be readable, and the length cap is what keeps the document small.
        attempt("write own note", true, problems) {
            userDoc.collection("notes").document("probe-question")
                .set(
                    mapOf(
                        "questionId" to "probe-question",
                        "testId" to "probe-test",
                        "examId" to "probe-exam",
                        "body" to "Probe note",
                        "updatedAtMs" to System.currentTimeMillis()
                    )
                ).await()
        }
        attempt("read own note", true, problems) {
            userDoc.collection("notes").document("probe-question").get().await()
        }
        attempt("delete own note", true, problems) {
            userDoc.collection("notes").document("probe-question").delete().await()
        }
        attempt("write someone else's note", false, problems) {
            firestore.collection("users").document("someone-else")
                .collection("notes").document("q")
                .set(
                    mapOf(
                        "questionId" to "q",
                        "body" to "x",
                        "updatedAtMs" to 1L
                    )
                ).await()
        }

        // Documents the pre-remediation client wrote. Nothing may add to them, but
        // deleteAccount() has to be able to clear them or they outlive the account.
        val legacyDoc = userDoc.collection("progress").document("probe-quiz")
        attempt("write a legacy progress document", false, problems) {
            legacyDoc.set(mapOf("score" to 1)).await()
        }
        attempt("delete a legacy progress document", true, problems) { legacyDoc.delete().await() }

        assertTrue(
            "The rules the SDK is running against do not match the client:\n" +
                problems.joinToString("\n"),
            problems.isEmpty()
        )
    }

    private companion object {
        // Lives only in the emulator's auth store; the test refuses to run without one.
        const val PROBE_EMAIL = "rules-probe@example.com"
        const val PROBE_PASSWORD = "rules-probe-password"
    }
}
