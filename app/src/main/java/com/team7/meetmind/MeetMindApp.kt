package com.team7.meetmind

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestore
import com.team7.meetmind.data.local.CloudSyncPreferences
import com.team7.meetmind.di.appModules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class MeetMindApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@MeetMindApp)
            modules(appModules)
        }
        val cloudSyncPreferences: CloudSyncPreferences = get()
        val firestore: FirebaseFirestore = get()
        appScope.launch {
            val enabled = runCatching { cloudSyncPreferences.cloudSyncEnabled.first() }.getOrDefault(true)
            if (!enabled) {
                firestore.disableNetwork()
            }
        }
    }
}
