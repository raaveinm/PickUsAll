package com.raaveinm.picasso.ui.settings.viewmodel

import androidx.compose.ui.input.key.Key
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raaveinm.core.datastore.settings.ApplicationSettingsStore
import com.raaveinm.core.datastore.settings.BehaviourSettingsStore
import com.raaveinm.core.datastore.settings.VisualSettingsList
import com.raaveinm.core.datastore.settings.VisualSettingsStore
import com.raaveinm.core.model.ServerState
import com.raaveinm.core.model.preferences.OnCloseAction
import com.raaveinm.core.model.preferences.ThemeMode
import com.raaveinm.picasso.ui.app.ComposeKeyBindings
import com.raaveinm.picasso.data.server.ServerSettingsService
import com.raaveinm.pickusall.core.designsystem.keybinding.Commands
import com.raaveinm.pickusall.core.designsystem.keybinding.KeyChord
import com.raaveinm.pickusall.core.designsystem.keybinding.KeyMap
import com.raaveinm.pickusall.core.designsystem.keybinding.RebindProblem
import com.raaveinm.pickusall.core.designsystem.utils.WarnLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val servers: ServerSettingsService,
    private val keyBindingRepository: ComposeKeyBindings,
    private val behaviourSettingsStore: BehaviourSettingsStore,
    private val visualSettingsStore: VisualSettingsStore,
    private val applicationSettingsStore: ApplicationSettingsStore,
) : ViewModel() {
    private val recordingFor = MutableStateFlow<Commands?>(null)
    private val notice = MutableStateFlow<Notice?>(null)

    val behaviourState: StateFlow<BehaviourState> = combine(
        keyBindingRepository.keyMap,
        recordingFor,
        notice,
        behaviourSettingsStore.settings
    ) { keyMap, recording, lastNotice, settings ->
        BehaviourState(
            bindings = Commands.entries.mapNotNull { command ->
                val chord: KeyChord = keyMap.chordFor(command) ?: return@mapNotNull null
                ChordBindings(
                    command = command,
                    chord = chord,
                    isDefault = chord == KeyMap.defaultChordFor(command)
                )
            },
            recordingFor = recording,
            notice = lastNotice,
            onCloseSelectedAction = settings.onCloseRequest,
            isTrayIconHidden = settings.isHiddenTrayIcon
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BehaviourState()
    )

    val showMessageTextInNotifications: StateFlow<Boolean> =
        applicationSettingsStore.showMessageTextInNotifications.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    fun setShowMessageTextInNotifications(show: Boolean) {
        viewModelScope.launch { applicationSettingsStore.setShowMessageTextInNotifications(show) }
    }

    val visualSettings: StateFlow<VisualSettingsList> = visualSettingsStore.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VisualSettingsList()
    )

    val serverStates = servers.serverStates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val selectedServer = servers.selectedServer.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    ///////////////////////////////////////////////
    // Behaviour
    ///////////////////////////////////////////////

    fun setOnCloseRequestAction(action: OnCloseAction) =
        viewModelScope.launch { behaviourSettingsStore.setOnCloseRequestAction(action) }
    fun setHiddenTrayIcon(isHidden: Boolean) =
        viewModelScope.launch { behaviourSettingsStore.setHiddenTrayIcon(isHidden) }

    ///////////////////////////////////////////////
    // Key Bindings
    ///////////////////////////////////////////////

    fun startRecording(command: Commands) {
        recordingFor.value = command
        notice.value = null
    }

    fun cancelRecording() {
        recordingFor.value = null
        notice.value = Notice.Cancelled
    }

    /**
     * Receives the chord pressed while [recordingFor] is set. Plain Escape is reserved for aborting,
     * so it can never be bound. Anything [KeyMap.check] refuses ends the attempt with a [Notice.Rejected]
     * instead of being saved; the user hits "Rebind" again to retry.
     */
    fun onChordCaptured(chord: KeyChord) {
        val command: Commands = recordingFor.value ?: return
        recordingFor.value = null // cleared synchronously: a second key event must not start a second save

        if (chord == KeyChord(Key.Escape, isPrimary = false, isShift = false, isAlt = false, isControl = false)) {
            notice.value = Notice.Cancelled
            return
        }

        viewModelScope.launch {
            val problem: RebindProblem? = keyBindingRepository.keyMap.first().check(command, chord)
            if (problem != null) {
                notice.value = Notice.Rejected(command, chord, problem)
                return@launch
            }
            keyBindingRepository.rebind(command, chord)
            notice.value = Notice.Rebound(command, chord)
        }
    }

    fun resetBinding(command: Commands) {
        recordingFor.value = null
        viewModelScope.launch {
            keyBindingRepository.reset(command)
            KeyMap.defaultChordFor(command)?.let { notice.value = Notice.Reset(command, it) }
        }
    }

    /** Called when the Behaviour screen goes away, so a half-finished recording doesn't greet the user next visit. */
    fun clearKeyBindingFeedback() {
        recordingFor.value = null
        notice.value = null
    }

    ///////////////////////////////////////////////
    // Visual
    ///////////////////////////////////////////////

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch { visualSettingsStore.setThemeMode(themeMode) }
    }

    fun setDynamicColor(isDynamicColor: Boolean) {
        viewModelScope.launch { visualSettingsStore.setDynamicColor(isDynamicColor) }
    }

    fun setPFPBackground(pfpBackground: Boolean) {
        viewModelScope.launch { visualSettingsStore.setSteamPFProfileBackgroundMode(pfpBackground) }
    }

    ///////////////////////////////////////////////
    // Server Manipulation
    ///////////////////////////////////////////////

    fun addServer(url: String, name: String) {
        viewModelScope.launch { servers.addServer(url, name) }
    }

    fun updateServer(server: ServerState, url: String, name: String) {
        viewModelScope.launch { servers.updateServer(server, url, name) }
    }

    fun selectServer(server: ServerState) {
        viewModelScope.launch { servers.selectServer(server) }
    }

    fun deleteServer(server: ServerState) {
        viewModelScope.launch { servers.deleteServer(server) }
    }

    fun pingServer(server: ServerState, postMessage: (WarnLevel, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            if (servers.pingServer(server) == ServerSettingsService.PingStatus.ERROR) {
                postMessage(WarnLevel.WARN, "SERVER REACHABILITY ERROR: sp_e100")
            }
        }
    }

    suspend fun getReachableServer(): ServerState? = servers.getReachableServer()
}
