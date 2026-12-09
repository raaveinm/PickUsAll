package com.raaveinm.core.datastore.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.raaveinm.core.datastore.SHOW_MESSAGE_TEXT_IN_NOTIFICATIONS
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ApplicationSettingsStore(private val dataStore: DataStore<Preferences>) {
    val showMessageTextInNotifications: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[SHOW_MESSAGE_TEXT_IN_NOTIFICATIONS] ?: false
    }

    suspend fun setShowMessageTextInNotifications(show: Boolean) {
        dataStore.edit { preferences -> preferences[SHOW_MESSAGE_TEXT_IN_NOTIFICATIONS] = show }
    }
}
