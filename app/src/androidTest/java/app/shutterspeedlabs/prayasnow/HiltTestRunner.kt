package app.shutterspeedlabs.prayasnow

import android.app.Application
import android.content.Context
import androidx.test.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import androidx.work.Configuration
import androidx.work.WorkManager
import com.google.firebase.FirebaseApp
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Hilt swaps the production [PrayasNowApp] out during instrumentation, which also skips its
 * Firebase bootstrap, so instrumented tests would otherwise talk to the production project.
 * `HiltTestApplication` is final and cannot be subclassed, so the bootstrap happens here.
 *
 * It runs in [onStart] rather than [newApplication]: the Firebase SDKs self-initialise from a
 * content provider once the process is bound, and forcing `FirebaseApp.initializeApp` earlier,
 * while the analytics connector has no registry yet, crashes the process before it starts.
 */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        cl: ClassLoader?,
        className: String?,
        context: Context?
    ): Application = super.newApplication(cl, HiltTestApplication::class.java.name, context)

    override fun onStart() {
        // Before `super.onStart()`, which starts the thread that runs the tests: once a test
        // touches FirebaseAuth or FirebaseFirestore the channel is bound to whatever host was
        // configured, and `useEmulator` on an instance that already exists is rejected.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) FirebaseApp.initializeApp(appContext)
        // No-op unless the emulator suite is reachable through `adb reverse`.
        configureEmulators()
        // The production Application initializes WorkManager on demand; the Hilt test
        // Application does not implement Configuration.Provider, so do it here. Every flow
        // that signs in schedules the outbox, which would otherwise crash.
        runCatching { WorkManager.initialize(appContext, Configuration.Builder().build()) }
        super.onStart()
    }
}
