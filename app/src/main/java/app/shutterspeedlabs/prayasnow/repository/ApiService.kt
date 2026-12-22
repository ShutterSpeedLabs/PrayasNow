package app.shutterspeedlabs.prayasnow.repository

import android.util.Log
import app.shutterspeedlabs.prayasnow.BuildConfig
import app.shutterspeedlabs.prayasnow.data.OutboxKind
import com.google.firebase.auth.FirebaseAuth
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Thin HTTP client for the PrayasNow website API
 * (https://prayasnow.shutterspeedlabs.com).
 *
 * Every authenticated request carries the current Firebase ID token as
 * `Authorization: Bearer <token>`, so the API can verify identity and isolate
 * per-user data by `firebase_uid`. The Android app keeps Firebase Auth for
 * sign-in; the website owns all content + user data in PostgreSQL.
 *
 * Offline behaviour is unchanged: Room is the cache and the Outbox queues
 * writes for later delivery. This service is only the transport to the API.
 */
@javax.inject.Singleton
class ApiService @Inject constructor(
    private val auth: FirebaseAuth
) {
    private val TAG = "ApiService"

    /** Base URL of the website API. Override via res/values or BuildConfig if needed. */
    private val baseUrl: String
        get() = BuildConfig.API_BASE_URL

    /** The Firebase ID token for the current user, or null if unsigned. */
    private suspend fun idToken(): String? = withContext(Dispatchers.IO) {
        auth.currentUser?.let { u ->
            try {
                u.getIdToken(false /* forceRefresh */).await().token
            } catch (e: Exception) {
                // Token may be null or expired; force a refresh.
                u.getIdToken(true).await().token
            }
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        body: Any? = null,
        authRequired: Boolean = true
    ): String? = withContext(Dispatchers.IO) {
        val url = URL("$baseUrl$path")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "PrayasNow-Android/1.0")
        conn.doOutput = body != null

        if (authRequired) {
            idToken()?.let { token ->
                conn.setRequestProperty("Authorization", "Bearer $token")
            }
        }

        body?.let { payload ->
            val json = when (payload) {
                is String -> payload
                else -> app.shutterspeedlabs.prayasnow.data.toJson(payload)
            }
            conn.outputStream.use { os ->
                os.write(json.toByteArray())
            }
        }

        suspendCoroutine<String?> { cont ->
            conn.connect()
            try {
                val code = conn.responseCode
                val isError = code >= 400
                val stream = if (isError) conn.errorStream else conn.inputStream
                val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code == HttpURLConnection.HTTP_NO_CONTENT) {
                    cont.resume(null)
                } else if (isError) {
                    Log.w(TAG, "$method $path -> $code $response")
                    cont.resume(null) // caller handles absence
                } else {
                    cont.resume(response)
                }
            } catch (e: Exception) {
                Log.e(TAG, "$method $path failed", e)
                cont.resume(null)
            } finally {
                conn.disconnect()
            }
        }
    }

    // ---------- Content (public, read-only) ----------

    suspend fun getExams(): String? = request("GET", "/api/exams", authRequired = false)
    suspend fun getExam(examId: String): String? = request("GET", "/api/exams/$examId", authRequired = false)
    suspend fun getTestsForExam(examId: String): String? = request("GET", "/api/exams/$examId/tests", authRequired = false)
    suspend fun getTest(testId: String): String? = request("GET", "/api/tests/$testId", authRequired = false)
    suspend fun getQuestionsForTest(testId: String): String? = request("GET", "/api/tests/$testId/questions", authRequired = false)

    // ---------- User data (auth required) ----------

    /** Create-or-update the local user record from Firebase identity, then fetch it. */
    suspend fun syncProfile(): String? = request("POST", "/api/auth/verify", body = null)
    suspend fun getMe(): String? = request("GET", "/api/auth/me")
    suspend fun patchMe(body: Map<String, Any?>): String? = request("PATCH", "/api/auth/profile", body)

    suspend fun getAttempts(testId: String? = null): String? =
        request("GET", "/api/user/attempts${if (testId != null) "?testId=$testId" else ""}")
    suspend fun submitAttempt(body: Map<String, Any?>): String? = request("POST", "/api/user/attempts", body)
    suspend fun getAttempt(attemptId: String): String? = request("GET", "/api/user/attempts/$attemptId")

    suspend fun getSession(testId: String): String? = request("GET", "/api/user/sessions/$testId")
    suspend fun saveSession(body: Map<String, Any?>): String? = request("POST", "/api/user/sessions", body)
    suspend fun deleteSession(testId: String): String? = request("DELETE", "/api/user/sessions/$testId")

    suspend fun getBookmarks(): String? = request("GET", "/api/user/bookmarks")
    suspend fun saveBookmark(body: Map<String, Any?>): String? = request("POST", "/api/user/bookmarks", body)
    suspend fun removeBookmark(questionId: String): String? = request("DELETE", "/api/user/bookmarks/$questionId")

    suspend fun getNotes(): String? = request("GET", "/api/user/notes")
    suspend fun saveNote(body: Map<String, Any?>): String? = request("POST", "/api/user/notes", body)
    suspend fun removeNote(questionId: String): String? = request("DELETE", "/api/user/notes/$questionId")

    suspend fun getDownloads(): String? = request("GET", "/api/user/downloads")
    suspend fun saveDownload(body: Map<String, Any?>): String? = request("POST", "/api/user/downloads", body)
    suspend fun removeDownload(testId: String): String? = request("DELETE", "/api/user/downloads/$testId")

    // ---------- Leaderboards (read-only) ----------

    suspend fun getLeaderboard(examId: String): String? = request("GET", "/api/leaderboard/$examId", authRequired = false)
    suspend fun getLeaderboardWeekly(examId: String): String? = request("GET", "/api/leaderboard/$examId/weekly", authRequired = false)

    // ---------- Question reports (auth required) ----------

    suspend fun getReports(): String? = request("GET", "/api/user/reports")
    suspend fun createReport(body: Map<String, Any?>): String? = request("POST", "/api/user/reports", body)

    // ---------- Admin (content writes) ----------

    suspend fun saveExam(body: Map<String, Any?>): String? = request("POST", "/api/admin/exams", body)
    suspend fun deleteExam(examId: String): String? = request("DELETE", "/api/admin/exams/$examId")
    suspend fun saveTest(body: Map<String, Any?>): String? = request("POST", "/api/admin/tests", body)
    suspend fun deleteTest(testId: String): String? = request("DELETE", "/api/admin/tests/$testId")
    suspend fun saveQuestion(body: Map<String, Any?>): String? = request("POST", "/api/admin/questions", body)
    suspend fun deleteQuestion(questionId: String): String? = request("DELETE", "/api/admin/questions/$questionId")

    // ---------- Outbox write path (replaces direct Firestore writes) ----------

    /** Send one queued outbox entry to the API. */
    suspend fun deliver(entryKind: OutboxKind, uid: String, docId: String, payloadJson: String): Boolean =
        withContext(Dispatchers.IO) {
            val result = when (entryKind) {
                OutboxKind.SESSION -> {
                    // session payload is a full TestSession wire map
                    saveSession(mapOf("testId" to docId, "examId" to "", "mode" to "PRACTICE", "state" to "IN_PROGRESS", "payload" to payloadJson))
                }
                OutboxKind.SESSION_RESET -> deleteSession(docId)
                OutboxKind.ATTEMPT -> {
                    // attempt payload is a full Attempt wire map; decode testId/examId/mode from it
                    val attemptMap = app.shutterspeedlabs.prayasnow.data.fromJson<Map<*, *>>(payloadJson) ?: emptyMap<Any?, Any?>()
                    submitAttempt(mapOf(
                        "testId" to attemptMap["testId"],
                        "examId" to attemptMap["examId"],
                        "mode" to attemptMap["mode"],
                        "scoreHundredths" to attemptMap["scoreHundredths"],
                        "maxScoreHundredths" to attemptMap["maxScoreHundredths"],
                        "correctCount" to attemptMap["correctCount"],
                        "totalQuestions" to attemptMap["totalQuestions"],
                        "payload" to attemptMap["payload"]
                    ))
                }
                OutboxKind.BOOKMARK_ADD -> {
                    val bm = app.shutterspeedlabs.prayasnow.data.fromJson<Map<*, *>>(payloadJson) ?: emptyMap<Any?, Any?>()
                    saveBookmark(mapOf("questionId" to bm["questionId"], "testId" to bm["testId"], "payload" to bm["payload"]))
                }
                OutboxKind.BOOKMARK_REMOVE -> removeBookmark(docId)
                OutboxKind.NOTE -> {
                    val note = app.shutterspeedlabs.prayasnow.data.fromJson<Map<*, *>>(payloadJson) ?: emptyMap<Any?, Any?>()
                    saveNote(mapOf("questionId" to note["questionId"], "payload" to note["payload"]))
                }
                OutboxKind.NOTE_REMOVE -> removeNote(docId)
            }
            result != null
        }
}
