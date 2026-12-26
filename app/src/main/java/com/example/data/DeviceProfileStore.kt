package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.random.Random

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "phonebridge_profile"
)

data class DeviceProfile(
    val phoneNumber: String = "",
    val deviceName: String = defaultDeviceName(),
    val pairingPin: String = "",
    val serverPort: Int = 8765,
    val peerHostAddress: String = "",
    val peerPhoneNumber: String = "",
    val peerPin: String = "",
) {
    val isPhoneNumberConfigured: Boolean
        get() = phoneNumber.filter { it.isDigit() }.length >= 7
}

fun defaultDeviceName(): String {
    val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    val model = Build.MODEL
    return if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
}

class DeviceProfileStore(private val context: Context) {
    private object Keys {
        val PHONE_NUMBER = stringPreferencesKey("phone_number")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val PAIRING_PIN = stringPreferencesKey("pairing_pin")
        val SERVER_PORT = intPreferencesKey("server_port")
        val PEER_HOST_ADDRESS = stringPreferencesKey("peer_host_address")
        val PEER_PHONE_NUMBER = stringPreferencesKey("peer_phone_number")
        val PEER_PIN = stringPreferencesKey("peer_pin")
    }

    val profileFlow: Flow<DeviceProfile> = context.profileDataStore.data.map { prefs ->
        val existingPin = prefs[Keys.PAIRING_PIN]
        DeviceProfile(
            phoneNumber = prefs[Keys.PHONE_NUMBER].orEmpty(),
            deviceName = prefs[Keys.DEVICE_NAME] ?: defaultDeviceName(),
            pairingPin = existingPin ?: generateSixDigitPin(),
            serverPort = prefs[Keys.SERVER_PORT] ?: 8765,
            peerHostAddress = prefs[Keys.PEER_HOST_ADDRESS].orEmpty(),
            peerPhoneNumber = prefs[Keys.PEER_PHONE_NUMBER].orEmpty(),
            peerPin = prefs[Keys.PEER_PIN].orEmpty(),
        )
    }

    suspend fun ensurePinInitialized() {
        context.profileDataStore.edit { prefs ->
            if (prefs[Keys.PAIRING_PIN].isNullOrBlank()) {
                prefs[Keys.PAIRING_PIN] = generateSixDigitPin()
            }
            if (prefs[Keys.DEVICE_NAME].isNullOrBlank()) {
                prefs[Keys.DEVICE_NAME] = defaultDeviceName()
            }
        }
    }

    suspend fun savePhoneProfile(phoneNumber: String, deviceName: String) {
        val cleanedNumber = phoneNumber.trim()
        val cleanedName = deviceName.trim().ifBlank { defaultDeviceName() }
        context.profileDataStore.edit { prefs ->
            prefs[Keys.PHONE_NUMBER] = cleanedNumber
            prefs[Keys.DEVICE_NAME] = cleanedName
            if (prefs[Keys.PAIRING_PIN].isNullOrBlank()) {
                prefs[Keys.PAIRING_PIN] = generateSixDigitPin()
            }
        }
    }

    suspend fun regeneratePairingPin(): String {
        val newPin = generateSixDigitPin()
        context.profileDataStore.edit { prefs ->
            prefs[Keys.PAIRING_PIN] = newPin
        }
        return newPin
    }

    suspend fun savePeerConnection(hostAddress: String, peerPhoneNumber: String, peerPin: String) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.PEER_HOST_ADDRESS] = hostAddress.trim()
            prefs[Keys.PEER_PHONE_NUMBER] = peerPhoneNumber.trim()
            prefs[Keys.PEER_PIN] = peerPin.trim()
        }
    }

    companion object {
        fun generateSixDigitPin(): String = Random.nextInt(100000, 999999).toString()

        fun normalizePhoneDigits(raw: String): String = raw.filter { it.isDigit() }
    }
}
