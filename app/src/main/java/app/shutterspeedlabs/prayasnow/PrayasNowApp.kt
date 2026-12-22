package app.shutterspeedlabs.prayasnow

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.shutterspeedlabs.prayasnow.notify.Reminders
import app.shutterspeedlabs.prayasnow.sync.OutboxSync
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PrayasNowApp : Application(), Configuration.Provider {
    @Inject lateinit var outboxSync: OutboxSync

    // @HiltWorker constructors (ReminderWorker) take injected dependencies, so WorkManager
    // must be initialized on demand with Hilt's factory instead of its default initializer.
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        configureEmulators()
        // Delivers writes left over from a previous offline session.
        outboxSync.schedule()
        Reminders.schedule(this)
    }
}
