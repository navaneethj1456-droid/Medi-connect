package com.medpulse.app

import android.app.Application
import com.medpulse.app.notifications.NotificationHelper
import com.medpulse.app.notifications.RefillCheckWorker

class MedPulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        RefillCheckWorker.schedulePeriodicCheck(this)
    }
}
