package com.example.photosync.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ftp_settings")

class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.settingsDataStore
    private val passwordStore = SecurePasswordStore(context)

    val formFlow: Flow<FtpFormState> = dataStore.data.map { prefs ->
        FtpFormState(
            host = prefs[KEY_HOST].orEmpty(),
            port = (prefs[KEY_PORT] ?: 21).toString(),
            username = prefs[KEY_USERNAME].orEmpty(),
            password = "",
            remotePath = prefs[KEY_REMOTE_PATH].orEmpty(),
            passiveMode = prefs[KEY_PASSIVE] ?: true,
        )
    }

    suspend fun loadForm(): FtpFormState {
        val prefs = dataStore.data.first()
        return FtpFormState(
            host = prefs[KEY_HOST].orEmpty(),
            port = (prefs[KEY_PORT] ?: 21).toString(),
            username = prefs[KEY_USERNAME].orEmpty(),
            password = passwordStore.getPassword(),
            remotePath = prefs[KEY_REMOTE_PATH].orEmpty(),
            passiveMode = prefs[KEY_PASSIVE] ?: true,
        )
    }

    suspend fun saveForm(form: FtpFormState) {
        val portInt = form.port.trim().toIntOrNull() ?: 21
        dataStore.edit { prefs ->
            prefs[KEY_HOST] = form.host.trim()
            prefs[KEY_PORT] = portInt
            prefs[KEY_USERNAME] = form.username.trim()
            prefs[KEY_REMOTE_PATH] = form.remotePath.trim()
            prefs[KEY_PASSIVE] = form.passiveMode
        }
        passwordStore.setPassword(form.password)
    }

    companion object {
        private val KEY_HOST = stringPreferencesKey("host")
        private val KEY_PORT = intPreferencesKey("port")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_REMOTE_PATH = stringPreferencesKey("remote_path")
        private val KEY_PASSIVE = booleanPreferencesKey("passive")
    }
}
