package com.example.network

import com.example.data.ClipboardItemEntity
import com.example.data.PendingActionEntity
import com.example.data.QuickContactEntity
import com.example.data.SharedFileEntity
import com.example.hardware.DeviceTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemotePhoneSnapshot(
    val deviceName: String,
    val phoneNumber: String,
    val telemetry: DeviceTelemetry,
    val clipboardItems: List<ClipboardItemEntity>,
    val contacts: List<QuickContactEntity>,
    val pendingActions: List<PendingActionEntity>,
    val sharedFiles: List<SharedFileEntity>,
)

class PeerBridgeClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(rawHost: String): String {
        val trimmed = rawHost.trim().removeSuffix("/")
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val withoutScheme = withScheme.substringAfter("://")
        return if (withoutScheme.contains(':')) withScheme else "$withScheme:8765"
    }

    suspend fun authenticateAndFetch(
        hostAddress: String,
        phoneNumber: String,
        pin: String,
    ): Result<RemotePhoneSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(hostAddress)
            val authBody = JSONObject()
                .put("pin", pin.trim())
                .put("phoneNumber", phoneNumber.trim())
                .toString()
                .toRequestBody(jsonMedia)
            val authReq = Request.Builder()
                .url("$baseUrl/api/auth")
                .post(authBody)
                .build()
            client.newCall(authReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty()
                    val msg = runCatching { JSONObject(errText).optString("error") }.getOrNull()
                    error(msg?.takeIf { it.isNotBlank() } ?: "Authentication failed (${resp.code})")
                }
            }
            fetchStateInternal(baseUrl, pin.trim())
        }
    }

    suspend fun fetchState(hostAddress: String, pin: String): Result<RemotePhoneSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                fetchStateInternal(normalizeBaseUrl(hostAddress), pin.trim())
            }
        }

    private fun fetchStateInternal(baseUrl: String, pin: String): RemotePhoneSnapshot {
        val req = Request.Builder()
            .url("$baseUrl/api/state")
            .header("X-Bridge-Pin", pin)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val t = json.getJSONObject("telemetry")
            val telemetry = DeviceTelemetry(
                batteryPercent = t.optInt("batteryPercent", 100),
                isCharging = t.optBoolean("isCharging", false),
                networkLabel = t.optString("networkLabel", "Unknown"),
                localIpAddress = t.optString("localIpAddress", ""),
                freeStorageGb = t.optDouble("freeStorageGb", 0.0),
                totalStorageGb = t.optDouble("totalStorageGb", 0.0),
                ringerModeLabel = t.optString("ringerModeLabel", "Normal"),
                mediaVolumePercent = t.optInt("mediaVolumePercent", 50),
                flashlightAvailable = t.optBoolean("flashlightAvailable", false),
                flashlightOn = t.optBoolean("flashlightOn", false),
                isRinging = t.optBoolean("isRinging", false),
            )
            val clips = buildList {
                val arr = json.optJSONArray("clipboardItems")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            ClipboardItemEntity(
                                id = o.optLong("id"),
                                content = o.optString("content"),
                                label = o.optString("label"),
                                sourceDevice = o.optString("sourceDevice"),
                                isUrl = o.optBoolean("isUrl"),
                                createdAt = o.optLong("createdAt"),
                            )
                        )
                    }
                }
            }
            val contacts = buildList {
                val arr = json.optJSONArray("contacts")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            QuickContactEntity(
                                id = o.optLong("id"),
                                name = o.optString("name"),
                                phoneNumber = o.optString("phoneNumber"),
                                tag = o.optString("tag"),
                            )
                        )
                    }
                }
            }
            val actions = buildList {
                val arr = json.optJSONArray("pendingActions")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            PendingActionEntity(
                                id = o.optLong("id"),
                                actionType = o.optString("actionType"),
                                target = o.optString("target"),
                                messageBody = o.optString("messageBody"),
                                requestedBy = o.optString("requestedBy"),
                                status = o.optString("status"),
                                createdAt = o.optLong("createdAt"),
                            )
                        )
                    }
                }
            }
            val files = buildList {
                val arr = json.optJSONArray("sharedFiles")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            SharedFileEntity(
                                id = o.optLong("id"),
                                displayName = o.optString("displayName"),
                                mimeType = o.optString("mimeType"),
                                sizeBytes = o.optLong("sizeBytes"),
                                localPath = "$baseUrl/api/files/download?id=${o.optLong("id")}&pin=$pin",
                            )
                        )
                    }
                }
            }
            return RemotePhoneSnapshot(
                deviceName = json.optString("deviceName", "Remote Phone"),
                phoneNumber = json.optString("phoneNumber", ""),
                telemetry = telemetry,
                clipboardItems = clips,
                contacts = contacts,
                pendingActions = actions,
                sharedFiles = files,
            )
        }
    }

    suspend fun pushClipboard(
        hostAddress: String,
        pin: String,
        content: String,
        label: String,
        sourceDevice: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(hostAddress)
            val body = JSONObject()
                .put("content", content)
                .put("label", label)
                .put("sourceDevice", sourceDevice)
                .toString()
                .toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$baseUrl/api/clipboard")
                .header("X-Bridge-Pin", pin.trim())
                .post(body)
                .build()
            client.newCall(req).execute().use { if (!it.isSuccessful) error("HTTP ${it.code}") }
        }
    }

    suspend fun queueRemoteAction(
        hostAddress: String,
        pin: String,
        actionType: String,
        target: String,
        messageBody: String,
        requestedBy: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(hostAddress)
            val body = JSONObject()
                .put("actionType", actionType)
                .put("target", target)
                .put("messageBody", messageBody)
                .put("requestedBy", requestedBy)
                .toString()
                .toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$baseUrl/api/actions")
                .header("X-Bridge-Pin", pin.trim())
                .post(body)
                .build()
            client.newCall(req).execute().use { if (!it.isSuccessful) error("HTTP ${it.code}") }
        }
    }

    suspend fun toggleFlashlight(hostAddress: String, pin: String): Result<Unit> =
        postControl(hostAddress, pin, "/api/control/flashlight", "{}")

    suspend fun toggleRing(hostAddress: String, pin: String): Result<Unit> =
        postControl(hostAddress, pin, "/api/control/ring", "{}")

    suspend fun adjustVolume(hostAddress: String, pin: String, delta: Int): Result<Unit> =
        postControl(hostAddress, pin, "/api/control/volume", JSONObject().put("delta", delta).toString())

    private suspend fun postControl(
        hostAddress: String,
        pin: String,
        path: String,
        jsonBody: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(hostAddress)
            val req = Request.Builder()
                .url("$baseUrl$path")
                .header("X-Bridge-Pin", pin.trim())
                .post(jsonBody.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { if (!it.isSuccessful) error("HTTP ${it.code}") }
        }
    }
}
