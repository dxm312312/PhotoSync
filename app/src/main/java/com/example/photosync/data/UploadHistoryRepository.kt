package com.example.photosync.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.uploadHistoryDataStore: DataStore<Preferences> by preferencesDataStore(name = "upload_history")

class UploadHistoryRepository(context: Context) {

    private val dataStore = context.applicationContext.uploadHistoryDataStore

    suspend fun getUploadedKeys(): Set<String> =
        dataStore.data.map { it[KEY_UPLOADED] ?: emptySet() }.first()

    suspend fun markUploaded(key: String) {
        dataStore.edit { prefs ->
            val cur = prefs[KEY_UPLOADED] ?: emptySet()
            prefs[KEY_UPLOADED] = cur + key
        }
    }

    companion object {
        private val KEY_UPLOADED = stringSetPreferencesKey("uploaded_keys")
    }
}
