package app.shutterspeedlabs.prayasnow

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Debug builds only. When the Firebase emulator suite is reachable through `adb reverse`
 * on the device, point the SDKs at it so instrumented tests can exercise the real rules
 * without touching the production project. Release builds compile the no-op variant in
 * app/src/release.
 */
internal fun configureEmulators() {
    if (emulatorConfigured) return
    if (!authPortOpen()) {
        emulatorBootstrap = "nothing listening on $HOST:$AUTH_PORT"
        return
    }
    emulatorBootstrap = runCatching {
        FirebaseAuth.getInstance().useEmulator(HOST, AUTH_PORT)
        FirebaseFirestore.getInstance().useEmulator(HOST, FIRESTORE_PORT)
    }.exceptionOrNull()?.let {
        // Reaching here means an SDK instance already exists, so its channel was built
        // against production before the emulator was known about.
        "could not repoint the SDKs: $it"
    } ?: "emulator at $HOST:$AUTH_PORT/$FIRESTORE_PORT"
}

/** Why the SDKs are or are not on the emulator, in the words the test suite reports. */
@Volatile
internal var emulatorBootstrap: String = "not attempted"
    private set

internal val emulatorConfigured: Boolean
    get() = emulatorBootstrap.startsWith("emulator at")

/**
 * The probe opens a socket, which throws `NetworkOnMainThreadException` on the main thread,
 * and the answer is only wanted as "open the port or give up", so it runs on a throwaway
 * thread with a deadline instead.
 */
private fun authPortOpen(): Boolean {
    val open = AtomicBoolean(false)
    val probe = Thread {
        runCatching {
            Socket().use { socket -> socket.connect(InetSocketAddress(HOST, AUTH_PORT), PROBE_TIMEOUT_MS.toInt()) }
            open.set(true)
        }
    }
    probe.start()
    probe.join(PROBE_TIMEOUT_MS + 100)
    return open.get()
}

private const val HOST = "127.0.0.1"
private const val AUTH_PORT = 9099
private const val FIRESTORE_PORT = 8080
private const val PROBE_TIMEOUT_MS = 400L
