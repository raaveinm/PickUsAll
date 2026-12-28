package com.raaveinm.picasso.data.repository

import com.raaveinm.core.datastore.settings.BehaviourSettingsStore
import com.raaveinm.core.datastore.settings.StoredChord
import kotlinx.coroutines.flow.map

class KeyBindingRepository(private val store: BehaviourSettingsStore) {
    val bindings = store.chordSettings.map { it.keyBindings }

    suspend fun rebind(command: String, chord: StoredChord) = store.saveKeyBinding(command, chord)
    suspend fun reset(command: String) = store.resetKeyBinding(command)
}
