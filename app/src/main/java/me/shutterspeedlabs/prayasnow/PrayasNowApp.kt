package me.shutterspeedlabs.prayasnow

import android.app.Application
import me.shutterspeedlabs.prayasnow.notify.Reminders
import me.shutterspeedlabs.prayasnow.sync.OutboxSync
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PrayasNowApp : Application() {
    @Inject lateinit var outboxSync: OutboxSync

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        configureEmulators()
        // Delivers writes left over from a previous offline session.
        outboxSync.schedule()
        Reminders.schedule(this)
    }
}
