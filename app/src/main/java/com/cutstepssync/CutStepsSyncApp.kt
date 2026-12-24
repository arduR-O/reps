package com.cutstepssync

import android.app.Application

class CutStepsSyncApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StepsSyncWorker.schedulePeriodicSync(this)
    }
}
