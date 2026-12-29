package com.mayjohn.notes

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class MayJohnApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.HAS_GOOGLE_SERVICES) {
            runCatching {
                FirebaseApp.initializeApp(this)
                if (FirebaseApp.getApps(this).isNotEmpty()) {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                        .build()
                    FirebaseFirestore.getInstance().firestoreSettings = settings
                }
            }
        }
    }
}
