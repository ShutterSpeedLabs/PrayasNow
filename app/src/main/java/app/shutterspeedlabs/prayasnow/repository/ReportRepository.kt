package app.shutterspeedlabs.prayasnow.repository

import app.shutterspeedlabs.prayasnow.data.QuestionReport
import app.shutterspeedlabs.prayasnow.data.ReportStatus
import app.shutterspeedlabs.prayasnow.data.toReportOrNull
import app.shutterspeedlabs.prayasnow.data.toWire
import com.google.firebase.firestore.FirebaseFirestore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Question reports, stored at `questionReports/{id}`.
 *
 * A report is written straight to Firestore and the caller is told the outcome, instead of
 * going through the outbox like attempts do. A flag that quietly never arrives is the worst
 * failure mode here: the reporter keeps believing they told someone, and the queue never
 * sees it. Offline, the send fails and the dialog says so.
 */
@Singleton
class ReportRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    private val reports get() = firestore.collection("questionReports")

    suspend fun submit(report: QuestionReport): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            remoteCall { reports.add(report.toWire()).await() }
            Unit
        }
    }

    /**
     * The pending queue, newest first. Ordered here rather than with `orderBy` because a
     * status equality plus a `createdAtMs` sort needs a composite index, and an admin queue
     * that silently returns nothing when the index is missing is worse than one that sorts
     * a bounded page itself.
     */
    suspend fun pending(limit: Long = PENDING_LIMIT): List<QuestionReport> =
        withContext(Dispatchers.IO) {
            // remoteCall, not remote: an empty queue and a failed load must not look
            // the same. A network error throws so the admin sees an error message.
            remoteCall {
                reports
                    .whereEqualTo("status", ReportStatus.OPEN.name)
                    .limit(limit)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toReportOrNull() }
            }.sortedByDescending { it.createdAtMs }
        }

    /** Admin-only. The rules refuse this for anyone without an `admins/{uid}` document. */
    suspend fun setStatus(
        reportId: String,
        status: ReportStatus,
        adminUid: String,
        note: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            remoteCall {
                reports.document(reportId)
                    .update(
                        mapOf(
                            "status" to status.name,
                            "updatedAtMs" to System.currentTimeMillis(),
                            "resolvedBy" to adminUid,
                            "resolutionNote" to note
                        )
                    )
                    .await()
            }
            Unit
        }
    }

    private companion object {
        const val PENDING_LIMIT = 200L
    }
}
