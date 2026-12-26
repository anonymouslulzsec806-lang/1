package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BridgeDatabase
import com.example.data.BridgeRepository
import com.example.data.ClipboardItemEntity
import com.example.data.DeviceProfile
import com.example.data.DeviceProfileStore
import com.example.data.PendingActionEntity
import com.example.data.QuickContactEntity
import com.example.data.SharedFileEntity
import com.example.hardware.DeviceHardwareController
import com.example.hardware.DeviceTelemetry
import com.example.network.LocalWebPortalServer
import com.example.network.PeerBridgeClient
import com.example.network.RemotePhoneSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PhoneBridgeUiState(
    val profile: DeviceProfile = DeviceProfile(),
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val isPortalRunning: Boolean = false,
    val portalError: String? = null,
    val clipboardItems: List<ClipboardItemEntity> = emptyList(),
    val quickContacts: List<QuickContactEntity> = emptyList(),
    val pendingActions: List<PendingActionEntity> = emptyList(),
    val sharedFiles: List<SharedFileEntity> = emptyList(),
    val remoteSnapshot: RemotePhoneSnapshot? = null,
    val isRemoteConnecting: Boolean = false,
    val remoteError: String? = null,
    val statusBanner: String? = null,
)

class PhoneBridgeViewModel(application: Application) : AndroidViewModel(application) {
    private val profileStore = DeviceProfileStore(application)
    private val repository = BridgeRepository(
        context = application,
        dao = BridgeDatabase.getInstance(application).bridgeDao(),
    )
    private val hardware = DeviceHardwareController(application)
    private val peerClient = PeerBridgeClient()

    private val latestProfile = MutableStateFlow(DeviceProfile())
    private val telemetryState = MutableStateFlow(hardware.readTelemetry())
    private val remoteState = MutableStateFlow<RemotePhoneSnapshot?>(null)
    private val remoteConnecting = MutableStateFlow(false)
    private val remoteError = MutableStateFlow<String?>(null)
    private val statusBanner = MutableStateFlow<String?>(null)

    private val portalServer = LocalWebPortalServer(
        repository = repository,
        hardware = hardware,
        profileProvider = { latestProfile.value },
        scope = viewModelScope,
        onRemoteChange = { refreshTelemetry() },
    )

    val uiState: StateFlow<PhoneBridgeUiState> = combine(
        profileStore.profileFlow,
        telemetryState,
        portalServer.isRunning,
        portalServer.lastError,
        repository.clipboardItems,
        repository.quickContacts,
        repository.pendingActions,
        repository.sharedFiles,
        remoteState,
        remoteConnecting,
        remoteError,
        statusBanner,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profile = values[0] as DeviceProfile
        val telemetry = values[1] as DeviceTelemetry
        val portalRunning = values[2] as Boolean
        val portalErr = values[3] as String?
        @Suppress("UNCHECKED_CAST")
        val clips = values[4] as List<ClipboardItemEntity>
        @Suppress("UNCHECKED_CAST")
        val contacts = values[5] as List<QuickContactEntity>
        @Suppress("UNCHECKED_CAST")
        val actions = values[6] as List<PendingActionEntity>
        @Suppress("UNCHECKED_CAST")
        val files = values[7] as List<SharedFileEntity>
        val remote = values[8] as RemotePhoneSnapshot?
        val connecting = values[9] as Boolean
        val remErr = values[10] as String?
        val banner = values[11] as String?

        latestProfile.value = profile
        PhoneBridgeUiState(
            profile = profile,
            telemetry = telemetry,
            isPortalRunning = portalRunning,
            portalError = portalErr,
            clipboardItems = clips,
            quickContacts = contacts,
            pendingActions = actions,
            sharedFiles = files,
            remoteSnapshot = remote,
            isRemoteConnecting = connecting,
            remoteError = remErr,
            statusBanner = banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PhoneBridgeUiState(),
    )

    init {
        viewModelScope.launch {
            profileStore.ensurePinInitialized()
        }
        viewModelScope.launch {
            combine(hardware.flashlightOn, hardware.isRinging) { _, _ -> Unit }.collect {
                refreshTelemetry()
            }
        }
        viewModelScope.launch {
            while (isActive) {
                refreshTelemetry()
                delay(5_000)
            }
        }
    }

    override fun onCleared() {
        portalServer.stop()
        hardware.release()
        super.onCleared()
    }

    fun refreshTelemetry() {
        telemetryState.value = hardware.readTelemetry()
    }

    fun clearStatusBanner() {
        statusBanner.value = null
    }

    fun savePhoneProfile(phoneNumber: String, deviceName: String) {
        val digits = DeviceProfileStore.normalizePhoneDigits(phoneNumber)
        if (digits.length < 7) {
            statusBanner.value = "Enter a valid phone number with at least 7 digits."
            return
        }
        viewModelScope.launch {
            profileStore.savePhoneProfile(phoneNumber, deviceName)
            statusBanner.value = "Phone identity saved and linked to your bridge."
        }
    }

    fun toggleWebPortal(enabled: Boolean) {
        if (enabled) {
            portalServer.start(latestProfile.value.serverPort)
            refreshTelemetry()
        } else {
            portalServer.stop()
        }
    }

    fun regeneratePin() {
        viewModelScope.launch {
            val pin = profileStore.regeneratePairingPin()
            statusBanner.value = "New pairing PIN generated: $pin"
        }
    }

    fun toggleFlashlight() {
        val ok = hardware.toggleFlashlight()
        if (!ok) {
            statusBanner.value = "Flashlight hardware not available on this device."
        }
        refreshTelemetry()
    }

    fun toggleRing() {
        hardware.toggleRing()
        refreshTelemetry()
    }

    fun adjustVolume(delta: Int) {
        hardware.adjustMediaVolume(delta)
        refreshTelemetry()
    }

    fun pullFromPhoneClipboard() {
        val text = hardware.readForegroundClipboard()
        if (text.isNullOrBlank()) {
            statusBanner.value = "System clipboard is currently empty."
            return
        }
        viewModelScope.launch {
            repository.addClipboardOrNote(
                content = text,
                label = "Phone Clipboard",
                sourceDevice = latestProfile.value.deviceName,
            )
            statusBanner.value = "Pulled clipboard into PhoneBridge."
        }
    }

    fun addClipOrNote(content: String, label: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.addClipboardOrNote(
                content = content,
                label = label,
                sourceDevice = latestProfile.value.deviceName,
            )
            hardware.writeClipboard(label.ifBlank { "PhoneBridge" }, content.trim())
            statusBanner.value = "Saved & copied to clipboard."
        }
    }

    fun copyToClipboard(label: String, content: String) {
        hardware.writeClipboard(label, content)
        statusBanner.value = "Copied to clipboard."
    }

    fun deleteClipboardItem(id: Long) {
        viewModelScope.launch {
            repository.deleteClipboardItem(id)
        }
    }

    fun addQuickContact(name: String, phoneNumber: String, tag: String) {
        if (name.isBlank() || phoneNumber.isBlank()) return
        viewModelScope.launch {
            repository.addQuickContact(name, phoneNumber, tag)
            statusBanner.value = "Added $name to quick contacts."
        }
    }

    fun importPickedContact(contactUri: Uri) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            resolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0).orEmpty().ifBlank { "Contact" }
                    val number = cursor.getString(1).orEmpty()
                    if (number.isNotBlank()) {
                        addQuickContact(name, number, "Imported")
                    }
                }
            }
        }.onFailure {
            statusBanner.value = "Could not read selected contact; enter it manually."
        }
    }

    fun deleteQuickContact(id: Long) {
        viewModelScope.launch { repository.deleteQuickContact(id) }
    }

    fun launchDial(phoneNumber: String, actionId: Long? = null) {
        if (phoneNumber.isBlank()) return
        hardware.launchDialer(phoneNumber)
        if (actionId != null) {
            viewModelScope.launch { repository.markActionDone(actionId) }
        }
    }

    fun launchSms(phoneNumber: String, body: String, actionId: Long? = null) {
        if (phoneNumber.isBlank()) return
        hardware.launchSmsComposer(phoneNumber, body)
        if (actionId != null) {
            viewModelScope.launch { repository.markActionDone(actionId) }
        }
    }

    fun openUrl(url: String, actionId: Long? = null) {
        if (url.isBlank()) return
        hardware.openExternalUrl(url)
        if (actionId != null) {
            viewModelScope.launch { repository.markActionDone(actionId) }
        }
    }

    fun deletePendingAction(id: Long) {
        viewModelScope.launch { repository.deleteAction(id) }
    }

    fun stageSharedUri(uri: Uri) {
        viewModelScope.launch {
            repository.stageSharedUri(uri)
                .onSuccess { file ->
                    statusBanner.value = "${file.displayName} is now available on your Web Console."
                }
                .onFailure {
                    statusBanner.value = "Unable to stage file: ${it.message}"
                }
        }
    }

    fun shareLocalFile(file: SharedFileEntity) {
        hardware.shareFile(file.localPath, file.mimeType)
    }

    fun deleteSharedFile(file: SharedFileEntity) {
        viewModelScope.launch { repository.deleteSharedFile(file) }
    }

    // --- Remote Peer Mode (Access another Android phone from this Android phone) ---

    fun connectToRemotePhone(hostAddress: String, phoneNumber: String, pin: String) {
        if (hostAddress.isBlank() || pin.isBlank()) {
            remoteError.value = "Enter the host phone IP address and 6-digit PIN."
            return
        }
        viewModelScope.launch {
            remoteConnecting.value = true
            remoteError.value = null
            peerClient.authenticateAndFetch(hostAddress, phoneNumber, pin)
                .onSuccess { snapshot ->
                    profileStore.savePeerConnection(hostAddress, phoneNumber, pin)
                    remoteState.value = snapshot
                }
                .onFailure { err ->
                    remoteError.value = err.message ?: "Unable to connect to remote phone"
                }
            remoteConnecting.value = false
        }
    }

    fun refreshRemotePhone() {
        val profile = latestProfile.value
        if (profile.peerHostAddress.isBlank() || profile.peerPin.isBlank()) return
        viewModelScope.launch {
            peerClient.fetchState(profile.peerHostAddress, profile.peerPin)
                .onSuccess { remoteState.value = it }
                .onFailure { remoteError.value = it.message }
        }
    }

    fun disconnectRemotePhone() {
        remoteState.value = null
        remoteError.value = null
    }

    fun remoteToggleFlashlight() {
        val profile = latestProfile.value
        viewModelScope.launch {
            peerClient.toggleFlashlight(profile.peerHostAddress, profile.peerPin)
                .onSuccess { refreshRemotePhone() }
                .onFailure { remoteError.value = it.message }
        }
    }

    fun remoteToggleRing() {
        val profile = latestProfile.value
        viewModelScope.launch {
            peerClient.toggleRing(profile.peerHostAddress, profile.peerPin)
                .onSuccess { refreshRemotePhone() }
                .onFailure { remoteError.value = it.message }
        }
    }

    fun remoteAdjustVolume(delta: Int) {
        val profile = latestProfile.value
        viewModelScope.launch {
            peerClient.adjustVolume(profile.peerHostAddress, profile.peerPin, delta)
                .onSuccess { refreshRemotePhone() }
                .onFailure { remoteError.value = it.message }
        }
    }

    fun remotePushClipboard(content: String, label: String) {
        val profile = latestProfile.value
        if (content.isBlank()) return
        viewModelScope.launch {
            peerClient.pushClipboard(
                hostAddress = profile.peerHostAddress,
                pin = profile.peerPin,
                content = content,
                label = label,
                sourceDevice = profile.deviceName,
            ).onSuccess {
                statusBanner.value = "Sent to remote phone clipboard."
                refreshRemotePhone()
            }.onFailure {
                remoteError.value = it.message
            }
        }
    }

    fun remoteQueueAction(actionType: String, target: String, messageBody: String) {
        val profile = latestProfile.value
        if (target.isBlank()) return
        viewModelScope.launch {
            peerClient.queueRemoteAction(
                hostAddress = profile.peerHostAddress,
                pin = profile.peerPin,
                actionType = actionType,
                target = target,
                messageBody = messageBody,
                requestedBy = profile.deviceName,
            ).onSuccess {
                statusBanner.value = "Action queued on remote phone."
                refreshRemotePhone()
            }.onFailure {
                remoteError.value = it.message
            }
        }
    }
}
