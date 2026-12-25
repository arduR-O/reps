package app.reps

import android.app.Application
import app.reps.data.sync.RepsSyncWorker

/** Application entry point scheduling the 4-hour periodic WorkManager sync. */
class RepsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RepsSyncWorker.schedulePeriodic(this)
    }
}
