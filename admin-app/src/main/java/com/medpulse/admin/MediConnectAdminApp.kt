package com.medpulse.admin

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class MediConnectAdminApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            val initialized = runCatching { FirebaseApp.initializeApp(this) }.getOrNull()
            if (initialized == null && FirebaseApp.getApps(this).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setProjectId("mediconnect-care-1456")
                    .setApplicationId("1:707792547009:android:b9150d99c11c1ac638f840")
                    .setApiKey("AIzaSyDKPdobIlW0I3PfhXPy15Gsh2MWs2NA0kw")
                    .setGcmSenderId("707792547009")
                    .setStorageBucket("mediconnect-care-1456.firebasestorage.app")
                    .build()
                FirebaseApp.initializeApp(this, options)
            }
        }
    }
}
