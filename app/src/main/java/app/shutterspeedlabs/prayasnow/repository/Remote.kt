package app.shutterspeedlabs.prayasnow.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Firestore calls have no deadline of their own: while the socket is wedged the awaiting
 * coroutine simply parks. Every screen that reads through this app waits on one, so a
 * single stalled request is enough to leave a spinner turning forever.
 *
 * [remote] is for best-effort traffic where the Room mirror is a valid answer, so any
 * failure — denied, offline or late — is a plain null. [remoteCall] is for traffic the
 * user asked for and must hear back about, so a timeout becomes an error they can act on.
 */
private const val REMOTE_TIMEOUT_MS = 10_000L

/** A remote call that never came back. Message is safe to show as-is. */
class RemoteTimeoutException :
    Exception("The server did not respond in time. Check your connection and try again.")

suspend fun <T> remote(call: suspend () -> T): T? = withContext(Dispatchers.IO) {
    try {
        withTimeout(REMOTE_TIMEOUT_MS) { call() }
    } catch (failure: Exception) {
        when (failure) {
            is TimeoutCancellationException -> null
            is CancellationException -> throw failure
            else -> null
        }
    }
}

suspend fun <T> remoteCall(call: suspend () -> T): T = withContext(Dispatchers.IO) {
    try {
        withTimeout(REMOTE_TIMEOUT_MS) { call() }
    } catch (timeout: TimeoutCancellationException) {
        throw RemoteTimeoutException()
    }
}
