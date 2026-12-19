package app.shutterspeedlabs.prayasnow.repository

import app.shutterspeedlabs.prayasnow.data.QuestionReport
import app.shutterspeedlabs.prayasnow.data.ReportStatus
import app.shutterspeedlabs.prayasnow.data.fromJsonMap
import app.shutterspeedlabs.prayasnow.data.toWire
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Question reports, stored on the website API at `POST /api/user/reports`.
 *
 * A report is written straight to the API and the caller is told the outcome. Offline,
 * the send fails and the dialog says so.
 *
 * Admin review (listing OPEN reports, setting status) happens on the website admin UI;
 * the client-side `pending()`/`setStatus()` are not yet wired to API endpoints and return
 * empty results so the admin screens degrade gracefully.
 */
@Singleton
class ReportRepository @Inject constructor(
    private val api: ApiService
) {
    suspend fun submit(report: QuestionReport): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            api.createReport(report.toWire() as Map<String, *>)
            Unit
        }
    }

    /** Admin-only pending queue. Not yet wired to an API endpoint; returns empty. */
    suspend fun pending(limit: Long = 200): List<QuestionReport> = emptyList()

    /** Admin-only status change. Not yet wired to an API endpoint; no-op. */
    suspend fun setStatus(
        reportId: String,
        status: ReportStatus,
        adminUid: String,
        note: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { Unit }
    }

    private companion object {
        const val PENDING_LIMIT = 200L
    }
}
