package com.ryuisaka.appletvremote.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ryuisaka.appletvremote.discovery.AppleTvDiscovery
import com.ryuisaka.appletvremote.protocol.CompanionClient
import com.ryuisaka.appletvremote.protocol.DiscoveredAppleTv
import com.ryuisaka.appletvremote.protocol.HidCommand
import com.ryuisaka.appletvremote.protocol.ItunesBundleResolver
import com.ryuisaka.appletvremote.protocol.PresetApps
import com.ryuisaka.appletvremote.protocol.TouchpadMode
import com.ryuisaka.appletvremote.protocol.TvAppInfo
import com.ryuisaka.appletvremote.storage.CredentialStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    PAIRING_PIN_REQUIRED,
    VERIFYING_PIN,
    CONNECTED
}

data class RemoteUiState(
    val discoveredDevices: List<DiscoveredAppleTv> = emptyList(),
    val selectedDevice: DiscoveredAppleTv? = null,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val statusMessage: String = "같은 와이파이에서 Apple TV 검색 중...",
    val errorMessage: String? = null,
    val touchpadMode: TouchpadMode = TouchpadMode.SWIPE_STEP,
    val installedApps: List<TvAppInfo> = emptyList(),
    val resolvedStoreBundles: Map<Long, String> = emptyMap(),
    val pinnedBundleIds: List<String> = emptyList(),
    val isLoadingApps: Boolean = false,
    val showDeviceSheet: Boolean = false,
    val showAppsSheet: Boolean = false,
    val useHardwareVolumeKeys: Boolean = true,
    val isSleeping: Boolean = false
) {
    val allAvailableApps: List<TvAppInfo>
        get() {
            if (installedApps.isNotEmpty()) return installedApps
            return PresetApps.presets.map { preset ->
                PresetApps.buildPresetAppInfo(preset, resolvedStoreBundles)
            }
        }

    val quickShortcutApps: List<TvAppInfo>
        get() {
            val catalog = allAvailableApps
            val byBundle = catalog.associateBy { it.bundleId }
            val pinned = pinnedBundleIds.mapNotNull { pinId ->
                byBundle[pinId] ?: catalog.firstOrNull { app ->
                    app.candidateBundleIds.any { it.equals(pinId, ignoreCase = true) }
                }
            }
            if (pinned.isNotEmpty()) return pinned

            if (installedApps.isEmpty()) {
                return catalog.take(8)
            }

            // Auto-pick popular Korean OTTs + B tv + YouTube + Netflix installed on this Apple TV
            val matched = ArrayList<TvAppInfo>()
            for (preset in PresetApps.presets) {
                val presetInfo = PresetApps.buildPresetAppInfo(preset, resolvedStoreBundles)
                val found = installedApps.firstOrNull { app ->
                    presetInfo.candidateBundleIds.any { it.equals(app.bundleId, ignoreCase = true) } ||
                        app.name.contains(preset.displayName, ignoreCase = true) ||
                        (preset.key == "btv" && (app.name.contains("b tv", ignoreCase = true) || app.bundleId.contains("btv", ignoreCase = true)))
                }
                if (found != null && matched.none { it.bundleId == found.bundleId }) {
                    matched.add(found)
                }
            }
            if (matched.size < 6) {
                for (app in installedApps) {
                    if (matched.none { it.bundleId == app.bundleId }) {
                        matched.add(app)
                    }
                    if (matched.size >= 8) break
                }
            }
            return matched
        }
}

class RemoteViewModel(application: Application) : AndroidViewModel(application) {

    private val discovery = AppleTvDiscovery(application)
    private val store = CredentialStore(application)

    private val _uiState = MutableStateFlow(
        RemoteUiState(
            touchpadMode = store.loadTouchpadMode(),
            pinnedBundleIds = store.loadPinnedBundleIds() ?: emptyList(),
            resolvedStoreBundles = store.loadResolvedStoreBundles()
        )
    )
    val uiState: StateFlow<RemoteUiState> = _uiState.asStateFlow()

    private var activeClient: CompanionClient? = null
    private var discoveryJob: Job? = null
    private var autoConnectedOnce = false
    private var lastTouchSentAtMs = 0L

    init {
        val last = store.loadLastDevice()
        if (last != null) {
            _uiState.update { it.copy(selectedDevice = last) }
        }
        resolveOfficialAppStoreBundleIds()
        startDiscovery()
    }

    private fun resolveOfficialAppStoreBundleIds() {
        viewModelScope.launch {
            val neededIds = PresetApps.presets.flatMap { it.appStoreTrackIds }.distinct()
            val cached = _uiState.value.resolvedStoreBundles
            if (neededIds.all { cached.containsKey(it) }) return@launch

            val fetched = ItunesBundleResolver.lookupBundleIds(neededIds)
            if (fetched.isNotEmpty()) {
                val merged = LinkedHashMap<Long, String>(cached).apply { putAll(fetched) }
                store.saveResolvedStoreBundles(merged)
                _uiState.update { it.copy(resolvedStoreBundles = merged) }
            }
        }
    }

    fun startDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            discovery.discoverDevices().collect { devices ->
                _uiState.update { state ->
                    val updatedSelected = state.selectedDevice?.let { sel ->
                        devices.firstOrNull { it.id == sel.id || it.host == sel.host } ?: sel
                    } ?: devices.firstOrNull()

                    state.copy(
                        discoveredDevices = devices,
                        selectedDevice = updatedSelected,
                        statusMessage = when {
                            state.connectionState == ConnectionState.CONNECTED ->
                                "${updatedSelected?.name ?: "Apple TV"} 연결됨"
                            devices.isEmpty() -> "Apple TV를 찾는 중... (우측 상단에서 기기 선택)"
                            else -> "발견된 Apple TV ${devices.size}대"
                        }
                    )
                }

                val current = _uiState.value
                if (!autoConnectedOnce && current.connectionState == ConnectionState.DISCONNECTED) {
                    val target = current.selectedDevice
                    if (target != null && store.loadCredentials(target.id) != null) {
                        autoConnectedOnce = true
                        connectToDevice(target)
                    } else if (devices.size == 1 && store.loadCredentials(devices.first().id) != null) {
                        autoConnectedOnce = true
                        connectToDevice(devices.first())
                    }
                }
            }
        }
    }

    fun connectToDevice(device: DiscoveredAppleTv, forceNewPairing: Boolean = false) {
        viewModelScope.launch {
            activeClient?.close()
            if (forceNewPairing) {
                store.clearCredentials(device.id)
            }
            store.saveLastDevice(device)
            _uiState.update {
                it.copy(
                    selectedDevice = device,
                    connectionState = ConnectionState.CONNECTING,
                    statusMessage = "${device.name}에 연결 중...",
                    errorMessage = null,
                    showDeviceSheet = false
                )
            }

            val client = CompanionClient(device.host, device.port)
            client.onDisconnected = { reason ->
                viewModelScope.launch {
                    _uiState.update { state ->
                        if (state.connectionState == ConnectionState.CONNECTED) {
                            state.copy(
                                connectionState = ConnectionState.DISCONNECTED,
                                statusMessage = "연결이 종료되었습니다${reason?.let { " ($it)" } ?: ""}"
                            )
                        } else state
                    }
                }
            }
            activeClient = client

            val existingCreds = store.loadCredentials(device.id)
            if (existingCreds != null && !forceNewPairing) {
                try {
                    client.connectAndVerify(existingCreds)
                    onConnectedSuccessfully(device, client)
                } catch (e: Exception) {
                    client.close()
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.DISCONNECTED,
                            statusMessage = "연결 실패",
                            errorMessage = e.message ?: "연결 중 오류가 발생했습니다. 기기 목록에서 '재페어링'을 눌러보세요."
                        )
                    }
                }
            } else {
                try {
                    client.startPairing()
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.PAIRING_PIN_REQUIRED,
                            statusMessage = "TV 화면에 표시된 4자리 PIN 번호를 입력하세요",
                            errorMessage = null
                        )
                    }
                } catch (e: Exception) {
                    client.close()
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.DISCONNECTED,
                            statusMessage = "페어링 요청 실패",
                            errorMessage = e.message ?: "Apple TV와 통신할 수 없습니다 (${device.host}:${device.port})"
                        )
                    }
                }
            }
        }
    }

    fun submitPairingPin(pin: String) {
        val device = _uiState.value.selectedDevice ?: return
        val client = activeClient ?: return
        if (pin.length != 4) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.VERIFYING_PIN,
                    statusMessage = "PIN 번호 확인 중...",
                    errorMessage = null
                )
            }
            try {
                val creds = client.finishPairing(pin)
                store.saveCredentials(device.id, creds)

                val verifiedClient = CompanionClient(device.host, device.port)
                verifiedClient.onDisconnected = client.onDisconnected
                activeClient = verifiedClient
                verifiedClient.connectAndVerify(creds)
                onConnectedSuccessfully(device, verifiedClient)
            } catch (e: Exception) {
                client.close()
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        statusMessage = "페어링 실패",
                        errorMessage = e.message ?: "PIN 인증에 실패했습니다. 다시 시도해 주세요."
                    )
                }
            }
        }
    }

    fun cancelPairing() {
        activeClient?.close()
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                statusMessage = "페어링이 취소되었습니다."
            )
        }
    }

    fun connectManualIp(ip: String, portStr: String, name: String = "Apple TV ($ip)") {
        val cleanIp = ip.trim()
        val port = portStr.trim().toIntOrNull() ?: 49152
        if (cleanIp.isBlank()) return
        val manualDevice = DiscoveredAppleTv(
            id = "manual_$cleanIp",
            name = name,
            host = cleanIp,
            port = port
        )
        connectToDevice(manualDevice)
    }

    private suspend fun onConnectedSuccessfully(device: DiscoveredAppleTv, client: CompanionClient) {
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTED,
                statusMessage = "${device.name} 연결됨",
                errorMessage = null,
                isSleeping = false
            )
        }
        refreshInstalledApps(client)
    }

    fun refreshInstalledApps(clientOverride: CompanionClient? = null) {
        val client = clientOverride ?: activeClient ?: return
        if (!client.isConnected) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = client.fetchLaunchableApps()
            _uiState.update { state ->
                val seededPins = if (state.pinnedBundleIds.isEmpty() && apps.isNotEmpty()) {
                    val defaults = ArrayList<String>()
                    for (preset in PresetApps.presets) {
                        val presetInfo = PresetApps.buildPresetAppInfo(preset, state.resolvedStoreBundles)
                        val match = apps.firstOrNull { app ->
                            presetInfo.candidateBundleIds.any { it.equals(app.bundleId, ignoreCase = true) } ||
                                app.name.contains(preset.displayName, ignoreCase = true) ||
                                (preset.key == "btv" && (app.name.contains("b tv", ignoreCase = true) || app.bundleId.contains("btv", ignoreCase = true)))
                        }
                        if (match != null && !defaults.contains(match.bundleId)) {
                            defaults.add(match.bundleId)
                        }
                    }
                    if (defaults.isNotEmpty()) {
                        store.savePinnedBundleIds(defaults)
                    }
                    defaults
                } else {
                    state.pinnedBundleIds
                }

                state.copy(
                    installedApps = apps,
                    pinnedBundleIds = seededPins,
                    isLoadingApps = false
                )
            }
        }
    }

    fun launchApp(app: TvAppInfo) {
        val client = activeClient
        if (client == null || !client.isConnected) {
            _uiState.update { it.copy(showDeviceSheet = true, errorMessage = "먼저 Apple TV에 연결해 주세요.") }
            return
        }
        viewModelScope.launch {
            try {
                val state = _uiState.value
                val candidates = ArrayList<String>()

                // 1. Exact match from Apple TV's live installedApps list (highest priority)
                if (state.installedApps.isNotEmpty()) {
                    val liveMatch = state.installedApps.firstOrNull { installed ->
                        installed.bundleId.equals(app.bundleId, ignoreCase = true) ||
                            app.candidateBundleIds.any { it.equals(installed.bundleId, ignoreCase = true) } ||
                            installed.name.equals(app.name, ignoreCase = true) ||
                            (app.name == "B tv" && (installed.name.contains("b tv", ignoreCase = true) || installed.bundleId.contains("btv", ignoreCase = true)))
                    }
                    if (liveMatch != null) {
                        candidates.add(liveMatch.bundleId)
                    }
                }

                // 2. App Store Lookup resolved bundle IDs + all preset candidates
                val matchingPreset = PresetApps.presets.firstOrNull { preset ->
                    preset.displayName.equals(app.name, ignoreCase = true) ||
                        preset.bundleIds.any { it.equals(app.bundleId, ignoreCase = true) }
                }
                if (matchingPreset != null) {
                    val enriched = PresetApps.buildPresetAppInfo(matchingPreset, state.resolvedStoreBundles)
                    candidates.addAll(enriched.candidateBundleIds)
                }
                candidates.addAll(app.candidateBundleIds)
                candidates.add(app.bundleId)

                val schemes = matchingPreset?.urlSchemes ?: app.urlSchemes
                client.launchAppSmart(candidates, schemes)

                _uiState.update {
                    it.copy(
                        statusMessage = "'${app.name}' 실행됨",
                        showAppsSheet = false,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = "'${app.name}' 실행 실패: ${e.message ?: "설치 여부를 확인해 주세요"}")
                }
            }
        }
    }

    fun togglePinApp(bundleId: String) {
        _uiState.update { state ->
            val current = state.pinnedBundleIds.toMutableList()
            if (current.contains(bundleId)) {
                current.remove(bundleId)
            } else {
                current.add(bundleId)
            }
            store.savePinnedBundleIds(current)
            state.copy(pinnedBundleIds = current)
        }
    }

    fun setTouchpadMode(mode: TouchpadMode) {
        store.saveTouchpadMode(mode)
        _uiState.update { it.copy(touchpadMode = mode) }
    }

    fun sendButton(command: HidCommand) {
        val client = activeClient
        if (client == null || !client.isConnected) {
            _uiState.update { it.copy(showDeviceSheet = true) }
            return
        }
        viewModelScope.launch {
            runCatching { client.sendHidClick(command) }
        }
    }

    fun sendButtonLongPress(command: HidCommand, holdMs: Long = 800L) {
        val client = activeClient ?: return
        if (!client.isConnected) return
        viewModelScope.launch {
            runCatching { client.sendHidLongPress(command, holdMs) }
        }
    }

    fun sendButtonState(command: HidCommand, pressed: Boolean) {
        val client = activeClient ?: return
        if (!client.isConnected) return
        viewModelScope.launch {
            runCatching { client.sendHidButtonState(command, pressed) }
        }
    }

    fun sendFluidTouch(normX: Int, normY: Int, phase: Int) {
        val client = activeClient ?: return
        if (!client.isConnected) return
        val now = System.currentTimeMillis()
        if (phase == 3 && now - lastTouchSentAtMs < 18L) return
        lastTouchSentAtMs = now
        viewModelScope.launch {
            runCatching { client.sendTouchEvent(normX, normY, phase) }
        }
    }

    fun skipSeconds(seconds: Double) {
        val client = activeClient ?: return
        if (!client.isConnected) return
        viewModelScope.launch {
            runCatching { client.sendSkipBy(seconds) }
        }
    }

    fun togglePower(longPressSleep: Boolean = false) {
        val client = activeClient
        if (client == null || !client.isConnected) {
            _uiState.update { it.copy(showDeviceSheet = true) }
            return
        }
        viewModelScope.launch {
            val sleeping = _uiState.value.isSleeping
            if (longPressSleep || !sleeping) {
                runCatching { client.sendHidClick(HidCommand.Sleep) }
                _uiState.update { it.copy(isSleeping = true, statusMessage = "Apple TV 잠자기 전환됨") }
            } else {
                runCatching { client.sendHidClick(HidCommand.Wake) }
                delay(150)
                runCatching { client.sendHidClick(HidCommand.Home) }
                _uiState.update { it.copy(isSleeping = false, statusMessage = "Apple TV 깨우기 전송됨") }
            }
        }
    }

    fun wakeAppleTv() {
        val client = activeClient ?: return
        if (!client.isConnected) return
        viewModelScope.launch {
            runCatching { client.sendHidClick(HidCommand.Wake) }
            _uiState.update { it.copy(isSleeping = false, statusMessage = "Apple TV 깨우기 전송됨") }
        }
    }

    fun setShowDeviceSheet(show: Boolean) {
        _uiState.update { it.copy(showDeviceSheet = show) }
    }

    fun setShowAppsSheet(show: Boolean) {
        _uiState.update { it.copy(showAppsSheet = show) }
        if (show && _uiState.value.installedApps.isEmpty()) {
            refreshInstalledApps()
        }
    }

    fun toggleHardwareVolumeKeys() {
        _uiState.update { it.copy(useHardwareVolumeKeys = !it.useHardwareVolumeKeys) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        discoveryJob?.cancel()
        activeClient?.close()
    }
}
