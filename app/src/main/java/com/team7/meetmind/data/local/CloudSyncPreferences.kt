package com.team7.meetmind.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cloudSyncDataStore by preferencesDataStore(name = "cloud_sync_preferences")

class CloudSyncPreferences(context: Context) {
    private val store = context.applicationContext.cloudSyncDataStore

    val cloudSyncEnabled: Flow<Boolean> = store.data.map { values ->
        values[CLOUD_SYNC_KEY] ?: true
    }

    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        store.edit { it[CLOUD_SYNC_KEY] = enabled }
    }

    private companion object {
        val CLOUD_SYNC_KEY = booleanPreferencesKey("cloud_sync_enabled")
    }
}
