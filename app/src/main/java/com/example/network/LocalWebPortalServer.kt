package com.example.network

import android.util.Log
import com.example.data.BridgeRepository
import com.example.data.DeviceProfile
import com.example.data.DeviceProfileStore
import com.example.hardware.DeviceHardwareController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class LocalWebPortalServer(
    private val repository: BridgeRepository,
    private val hardware: DeviceHardwareController,
    private val profileProvider: () -> DeviceProfile,
    private val scope: CoroutineScope,
    private val onRemoteChange: () -> Unit,
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    fun start(port: Int = 8765) {
        if (_isRunning.value) return
        _lastError.value = null
        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val socket = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                serverSocket = socket
                _isRunning.value = true
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            } catch (e: Exception) {
                Log.e("LocalWebPortal", "Server failed", e)
                _lastError.value = e.message ?: "Unable to start local web portal"
            } finally {
                _isRunning.value = false
                runCatching { serverSocket?.close() }
                serverSocket = null
            }
        }
    }

    fun stop() {
        _isRunning.value = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 10_000
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val fullTarget = parts[1]
            val qIdx = fullTarget.indexOf('?')
            val path = if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget
            val queryParams = if (qIdx >= 0) parseQuery(fullTarget.substring(qIdx + 1)) else emptyMap()

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    headers[name] = value
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1_048_576) ?: 0
            val bodyString = if (contentLength > 0) {
                val buf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = input.read(buf, readTotal, contentLength - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                String(buf, 0, readTotal, StandardCharsets.UTF_8)
            } else {
                ""
            }

            if (method == "OPTIONS") {
                writeResponse(output, 204, "text/plain", ByteArray(0))
                return
            }

            if (method == "GET" && (path == "/" || path == "/index.html")) {
                val html = buildWebConsoleHtml(profileProvider())
                writeResponse(output, 200, "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8))
                return
            }

            val profile = profileProvider()
            val suppliedPin = headers["x-bridge-pin"] ?: queryParams["pin"].orEmpty()

            if (method == "POST" && path == "/api/auth") {
                val json = runCatching { JSONObject(bodyString) }.getOrNull() ?: JSONObject()
                val pin = json.optString("pin", suppliedPin).trim()
                val phone = json.optString("phoneNumber", "").trim()
                val pinOk = pin == profile.pairingPin
                val phoneOk = if (phone.isBlank() || !profile.isPhoneNumberConfigured) {
                    true
                } else {
                    val registeredDigits = DeviceProfileStore.normalizePhoneDigits(profile.phoneNumber)
                    val inputDigits = DeviceProfileStore.normalizePhoneDigits(phone)
                    inputDigits.isNotEmpty() && (
                        registeredDigits == inputDigits ||
                            registeredDigits.endsWith(inputDigits.takeLast(7)) ||
                            inputDigits.endsWith(registeredDigits.takeLast(7))
                        )
                }
                if (pinOk && phoneOk) {
                    val ok = JSONObject().put("authorized", true).put("deviceName", profile.deviceName)
                    writeJson(output, 200, ok)
                } else {
                    val err = JSONObject()
                        .put("authorized", false)
                        .put("error", if (!pinOk) "Invalid 6-digit pairing PIN" else "Phone number does not match this device")
                    writeJson(output, 401, err)
                }
                return
            }

            if (suppliedPin != profile.pairingPin) {
                writeJson(output, 401, JSONObject().put("error", "Unauthorized: valid X-Bridge-Pin required"))
                return
            }

            when {
                method == "GET" && path == "/api/state" -> {
                    val payload = buildStateJson(profile)
                    writeJson(output, 200, payload)
                }

                method == "POST" && path == "/api/clipboard" -> {
                    val json = runCatching { JSONObject(bodyString) }.getOrNull() ?: JSONObject()
                    val content = json.optString("content", "").trim()
                    val label = json.optString("label", "")
                    val source = json.optString("sourceDevice", "Computer Browser")
                    if (content.isBlank()) {
                        writeJson(output, 400, JSONObject().put("error", "Content cannot be empty"))
                    } else {
                        repository.addClipboardOrNote(content, label, source)
                        runCatching { hardware.writeClipboard(label.ifBlank { "PhoneBridge" }, content) }
                        onRemoteChange()
                        writeJson(output, 200, JSONObject().put("ok", true))
                    }
                }

                method == "DELETE" && path == "/api/clipboard" -> {
                    val id = queryParams["id"]?.toLongOrNull()
                    if (id == null) {
                        writeJson(output, 400, JSONObject().put("error", "Missing id"))
                    } else {
                        repository.deleteClipboardItem(id)
                        onRemoteChange()
                        writeJson(output, 200, JSONObject().put("ok", true))
                    }
                }

                method == "POST" && path == "/api/actions" -> {
                    val json = runCatching { JSONObject(bodyString) }.getOrNull() ?: JSONObject()
                    val actionType = json.optString("actionType", "").uppercase()
                    val target = json.optString("target", "").trim()
                    val messageBody = json.optString("messageBody", "")
                    val requestedBy = json.optString("requestedBy", "Computer Browser")
                    if (actionType !in listOf("DIAL", "SMS", "OPEN_URL") || target.isBlank()) {
                        writeJson(output, 400, JSONObject().put("error", "Invalid action payload"))
                    } else {
                        repository.queueRemoteAction(actionType, target, messageBody, requestedBy)
                        onRemoteChange()
                        writeJson(output, 200, JSONObject().put("ok", true))
                    }
                }

                method == "POST" && path == "/api/control/flashlight" -> {
                    val json = runCatching { JSONObject(bodyString) }.getOrNull()
                    val newState = if (json != null && json.has("enabled")) {
                        val desired = json.optBoolean("enabled")
                        hardware.setFlashlight(desired)
                        hardware.flashlightOn.value
                    } else {
                        hardware.toggleFlashlight()
                        hardware.flashlightOn.value
                    }
                    onRemoteChange()
                    writeJson(output, 200, JSONObject().put("flashlightOn", newState))
                }

                method == "POST" && path == "/api/control/ring" -> {
                    val json = runCatching { JSONObject(bodyString) }.getOrNull()
                    when (json?.optString("action", "toggle")) {
                        "start" -> hardware.startRing()
                        "stop" -> hardware.stopRing()
                        else -> hardware.toggleRing()
                    }
                    onRemoteChange()
                    writeJson(output, 200, JSONObject().put("isRinging", hardware.isRinging.value))
                }

                method == "POST" && path == "/api/control/volume" -> {
                    val json = runCatching { JSONObject(bodyString) }.getOrNull() ?: JSONObject()
                    val delta = json.optInt("delta", 0).coerceIn(-3, 3)
                    hardware.adjustMediaVolume(delta)
                    onRemoteChange()
                    val t = hardware.readTelemetry()
                    writeJson(output, 200, JSONObject().put("mediaVolumePercent", t.mediaVolumePercent))
                }

                method == "GET" && path == "/api/files/download" -> {
                    val id = queryParams["id"]?.toLongOrNull()
                    val entity = if (id != null) repository.getSharedFileById(id) else null
                    val file = entity?.let { File(it.localPath) }
                    if (entity == null || file == null || !file.exists()) {
                        writeJson(output, 404, JSONObject().put("error", "File not found"))
                    } else {
                        val bytes = file.readBytes()
                        val extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"${entity.displayName.replace("\"", "")}\""
                        )
                        writeResponse(output, 200, entity.mimeType, bytes, extraHeaders)
                    }
                }

                else -> writeJson(output, 404, JSONObject().put("error", "Not found"))
            }
        }
    }

    private suspend fun buildStateJson(profile: DeviceProfile): JSONObject {
        val telemetry = hardware.readTelemetry()
        val clips = repository.getClipboardItemsSnapshot()
        val contacts = repository.getQuickContactsSnapshot()
        val actions = repository.getPendingActionsSnapshot()
        val files = repository.getSharedFilesSnapshot()

        return JSONObject().apply {
            put("deviceName", profile.deviceName)
            put("phoneNumber", profile.phoneNumber.ifBlank { "Not linked yet" })
            put("telemetry", JSONObject().apply {
                put("batteryPercent", telemetry.batteryPercent)
                put("isCharging", telemetry.isCharging)
                put("networkLabel", telemetry.networkLabel)
                put("localIpAddress", telemetry.localIpAddress)
                put("freeStorageGb", String.format("%.1f", telemetry.freeStorageGb).toDouble())
                put("totalStorageGb", String.format("%.1f", telemetry.totalStorageGb).toDouble())
                put("ringerModeLabel", telemetry.ringerModeLabel)
                put("mediaVolumePercent", telemetry.mediaVolumePercent)
                put("flashlightAvailable", telemetry.flashlightAvailable)
                put("flashlightOn", telemetry.flashlightOn)
                put("isRinging", telemetry.isRinging)
            })
            put("clipboardItems", JSONArray().apply {
                clips.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("content", item.content)
                        put("label", item.label)
                        put("sourceDevice", item.sourceDevice)
                        put("isUrl", item.isUrl)
                        put("createdAt", item.createdAt)
                    })
                }
            })
            put("contacts", JSONArray().apply {
                contacts.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("phoneNumber", c.phoneNumber)
                        put("tag", c.tag)
                    })
                }
            })
            put("pendingActions", JSONArray().apply {
                actions.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("actionType", a.actionType)
                        put("target", a.target)
                        put("messageBody", a.messageBody)
                        put("requestedBy", a.requestedBy)
                        put("status", a.status)
                        put("createdAt", a.createdAt)
                    })
                }
            })
            put("sharedFiles", JSONArray().apply {
                files.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("displayName", f.displayName)
                        put("mimeType", f.mimeType)
                        put("sizeBytes", f.sizeBytes)
                    })
                }
            })
        }
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        return baos.toString(StandardCharsets.UTF_8.name())
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun writeJson(output: OutputStream, status: Int, json: JSONObject) {
        writeResponse(
            output = output,
            status = status,
            contentType = "application/json; charset=utf-8",
            body = json.toString().toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun writeResponse(
        output: OutputStream,
        status: Int,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val statusText = when (status) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Error"
        }
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(status).append(' ').append(statusText).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Access-Control-Allow-Headers: Content-Type, X-Bridge-Pin\r\n")
        sb.append("Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS\r\n")
        sb.append("Connection: close\r\n")
        extraHeaders.forEach { (k, v) ->
            sb.append(k).append(": ").append(v).append("\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        if (body.isNotEmpty()) {
            output.write(body)
        }
        output.flush()
    }

    private fun buildWebConsoleHtml(profile: DeviceProfile): String {
        val escapedDevice = escapeHtml(profile.deviceName)
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>PhoneBridge Console — $escapedDevice</title>
  <style>
    :root {
      --bg: #0b1320;
      --surface: #111c2e;
      --surface2: #19273f;
      --border: #2a3c5c;
      --cyan: #22d3ee;
      --indigo: #818cf8;
      --emerald: #34d399;
      --text: #f1f5f9;
      --muted: #9fb0c9;
    }
    * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
    body { margin: 0; background: radial-gradient(circle at top right, #162744, var(--bg) 60%); color: var(--text); min-height: 100vh; }
    .wrap { max-width: 1080px; margin: 0 auto; padding: 24px 16px 48px; }
    .header { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 24px; }
    .brand { display: flex; align-items: center; gap: 12px; }
    .badge { padding: 6px 12px; border-radius: 999px; background: rgba(52, 211, 153, 0.14); color: var(--emerald); border: 1px solid rgba(52, 211, 153, 0.35); font-size: 13px; font-weight: 600; }
    h1 { margin: 0; font-size: 24px; letter-spacing: -0.02em; }
    .sub { color: var(--muted); font-size: 14px; margin-top: 2px; }
    .card { background: var(--surface); border: 1px solid var(--border); border-radius: 18px; padding: 18px; margin-bottom: 16px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(290px, 1fr)); gap: 16px; }
    .stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 10px; }
    .stat { background: var(--surface2); border-radius: 12px; padding: 12px; }
    .stat-label { color: var(--muted); font-size: 12px; margin-bottom: 4px; }
    .stat-val { font-size: 18px; font-weight: 700; color: var(--cyan); }
    input, textarea, select { width: 100%; background: var(--surface2); border: 1px solid var(--border); color: var(--text); border-radius: 10px; padding: 10px 12px; font-size: 14px; margin-top: 6px; margin-bottom: 10px; }
    button { background: linear-gradient(135deg, var(--cyan), var(--indigo)); color: #08121f; border: none; border-radius: 10px; padding: 10px 16px; font-weight: 700; font-size: 14px; cursor: pointer; }
    button.secondary { background: var(--surface2); color: var(--text); border: 1px solid var(--border); }
    button.danger { background: #ef4444; color: #fff; }
    .row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .item { background: var(--surface2); border: 1px solid rgba(255,255,255,0.06); border-radius: 12px; padding: 12px; margin-top: 10px; }
    .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 13px; }
    .hidden { display: none; }
    .err { color: #fca5a5; font-size: 13px; margin-top: 6px; }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="header">
      <div class="brand">
        <div>
          <h1>PhoneBridge Web Console</h1>
          <div class="sub" id="deviceSubtitle">$escapedDevice</div>
        </div>
      </div>
      <div class="badge" id="connBadge">Locked — Enter PIN</div>
    </div>

    <div id="authCard" class="card" style="max-width:440px;margin:40px auto;">
      <h2 style="margin-top:0;">Connect to Your Phone</h2>
      <p class="sub">Enter your linked phone number (optional verification) and the 6-digit pairing PIN shown on PhoneBridge.</p>
      <label>Your Phone Number (optional)</label>
      <input id="phoneInput" placeholder="+1 555 234 5678" />
      <label>6-Digit Pairing PIN</label>
      <input id="pinInput" placeholder="123456" maxlength="6" />
      <button onclick="unlock()">Connect Console</button>
      <div id="authErr" class="err"></div>
    </div>

    <div id="dashboard" class="hidden">
      <div class="card">
        <div class="stats" id="statsGrid"></div>
        <div class="row" style="margin-top:14px;">
          <button onclick="toggleFlashlight()" id="flashBtn">Toggle Flashlight</button>
          <button onclick="toggleRing()" id="ringBtn" class="secondary">Ring Phone</button>
          <button onclick="adjustVol(-1)" class="secondary">Vol -</button>
          <button onclick="adjustVol(1)" class="secondary">Vol +</button>
          <button onclick="refreshState()" class="secondary">Refresh</button>
        </div>
      </div>

      <div class="grid">
        <div class="card">
          <h3 style="margin-top:0;">Clipboard & Quick Notes</h3>
          <input id="clipLabel" placeholder="Label (e.g. Meeting Link, Code)" />
          <textarea id="clipText" rows="3" placeholder="Paste text or URL to send to your phone..."></textarea>
          <button onclick="sendClip()">Send to Phone Clipboard</button>
          <div id="clipsList"></div>
        </div>

        <div class="card">
          <h3 style="margin-top:0;">Calls, SMS & Links Launcher</h3>
          <select id="actionType">
            <option value="SMS">Draft SMS on Phone</option>
            <option value="DIAL">Queue Call Dial on Phone</option>
            <option value="OPEN_URL">Open URL on Phone</option>
          </select>
          <input id="actionTarget" placeholder="Phone number or https://..." />
          <textarea id="actionBody" rows="2" placeholder="Message body (for SMS)..."></textarea>
          <button onclick="queueAction()">Send Action to Phone</button>
          <div id="actionsList"></div>
        </div>
      </div>

      <div class="grid">
        <div class="card">
          <h3 style="margin-top:0;">Quick Contacts</h3>
          <div id="contactsList"></div>
        </div>
        <div class="card">
          <h3 style="margin-top:0;">Shared Files from Phone</h3>
          <div id="filesList"></div>
        </div>
      </div>
    </div>
  </div>

  <script>
    let pin = localStorage.getItem('pb_pin') || '';
    let pollTimer = null;

    if (pin) {
      document.getElementById('pinInput').value = pin;
      unlock(true);
    }

    async function unlock(silent = false) {
      const enteredPin = document.getElementById('pinInput').value.trim();
      const phoneNumber = document.getElementById('phoneInput').value.trim();
      const errEl = document.getElementById('authErr');
      errEl.textContent = '';
      try {
        const res = await fetch('/api/auth', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ pin: enteredPin, phoneNumber })
        });
        const data = await res.json();
        if (!res.ok || !data.authorized) {
          if (!silent) errEl.textContent = data.error || 'Connection failed';
          localStorage.removeItem('pb_pin');
          return;
        }
        pin = enteredPin;
        localStorage.setItem('pb_pin', pin);
        document.getElementById('authCard').classList.add('hidden');
        document.getElementById('dashboard').classList.remove('hidden');
        document.getElementById('connBadge').textContent = 'Connected';
        await refreshState();
        if (pollTimer) clearInterval(pollTimer);
        pollTimer = setInterval(refreshState, 5000);
      } catch (e) {
        if (!silent) errEl.textContent = 'Unable to reach phone';
      }
    }

    async function api(path, options = {}) {
      const res = await fetch(path, {
        ...options,
        headers: {
          'Content-Type': 'application/json',
          'X-Bridge-Pin': pin,
          ...(options.headers || {})
        }
      });
      if (res.status === 401) {
        localStorage.removeItem('pb_pin');
        location.reload();
        throw new Error('Unauthorized');
      }
      return res.json();
    }

    async function refreshState() {
      const s = await api('/api/state');
      document.getElementById('deviceSubtitle').textContent = s.deviceName + ' • ' + s.phoneNumber;
      const t = s.telemetry;
      document.getElementById('flashBtn').textContent = t.flashlightOn ? 'Flashlight: ON' : 'Flashlight: OFF';
      document.getElementById('ringBtn').textContent = t.isRinging ? 'Stop Ringing' : 'Ring Phone';
      document.getElementById('statsGrid').innerHTML = [
        ['Battery', t.batteryPercent + '% ' + (t.isCharging ? '⚡' : '')],
        ['Network', t.networkLabel],
        ['Storage Free', t.freeStorageGb + ' / ' + t.totalStorageGb + ' GB'],
        ['Ringer / Vol', t.ringerModeLabel + ' • ' + t.mediaVolumePercent + '%']
      ].map(([k, v]) => '<div class="stat"><div class="stat-label">' + k + '</div><div class="stat-val">' + esc(v) + '</div></div>').join('');

      document.getElementById('clipsList').innerHTML = s.clipboardItems.length === 0
        ? '<p class="sub">No synced items yet.</p>'
        : s.clipboardItems.map(c => '<div class="item"><div class="row" style="justify-content:space-between;"><strong>' + esc(c.label) + '</strong><span class="sub">' + esc(c.sourceDevice) + '</span></div><div class="mono" style="margin-top:6px;word-break:break-word;">' + esc(c.content) + '</div><div class="row" style="margin-top:8px;"><button class="secondary" onclick="copyText(' + JSON.stringify(c.content) + ')">Copy</button><button class="danger" onclick="delClip(' + c.id + ')">Delete</button></div></div>').join('');

      document.getElementById('actionsList').innerHTML = s.pendingActions.length === 0
        ? '<p class="sub">No queued phone actions.</p>'
        : s.pendingActions.map(a => '<div class="item"><strong>' + esc(a.actionType) + ' → ' + esc(a.target) + '</strong><div class="sub">' + esc(a.messageBody || a.status) + '</div></div>').join('');

      document.getElementById('contactsList').innerHTML = s.contacts.length === 0
        ? '<p class="sub">Add quick contacts on your phone to dial or text from here.</p>'
        : s.contacts.map(c => '<div class="item"><div class="row" style="justify-content:space-between;"><div><strong>' + esc(c.name) + '</strong><div class="mono sub">' + esc(c.phoneNumber) + '</div></div><div class="row"><button class="secondary" onclick="prefill(\'DIAL\',\'' + escAttr(c.phoneNumber) + '\')">Call</button><button class="secondary" onclick="prefill(\'SMS\',\'' + escAttr(c.phoneNumber) + '\')">SMS</button></div></div></div>').join('');

      document.getElementById('filesList').innerHTML = s.sharedFiles.length === 0
        ? '<p class="sub">Stage a photo or document on your phone to download it here.</p>'
        : s.sharedFiles.map(f => '<div class="item"><div class="row" style="justify-content:space-between;"><div><strong>' + esc(f.displayName) + '</strong><div class="sub">' + Math.max(1, Math.round(f.sizeBytes / 1024)) + ' KB</div></div><a href="/api/files/download?id=' + f.id + '&pin=' + encodeURIComponent(pin) + '" target="_blank"><button>Download</button></a></div></div>').join('');
    }

    async function sendClip() {
      const content = document.getElementById('clipText').value.trim();
      const label = document.getElementById('clipLabel').value.trim();
      if (!content) return;
      await api('/api/clipboard', { method: 'POST', body: JSON.stringify({ content, label, sourceDevice: 'Computer Browser' }) });
      document.getElementById('clipText').value = '';
      document.getElementById('clipLabel').value = '';
      refreshState();
    }

    async function delClip(id) {
      await api('/api/clipboard?id=' + id, { method: 'DELETE' });
      refreshState();
    }

    async function queueAction() {
      const actionType = document.getElementById('actionType').value;
      const target = document.getElementById('actionTarget').value.trim();
      const messageBody = document.getElementById('actionBody').value.trim();
      if (!target) return;
      await api('/api/actions', { method: 'POST', body: JSON.stringify({ actionType, target, messageBody, requestedBy: 'Computer Browser' }) });
      document.getElementById('actionTarget').value = '';
      document.getElementById('actionBody').value = '';
      refreshState();
    }

    function prefill(type, number) {
      document.getElementById('actionType').value = type;
      document.getElementById('actionTarget').value = number;
    }

    async function toggleFlashlight() { await api('/api/control/flashlight', { method: 'POST', body: '{}' }); refreshState(); }
    async function toggleRing() { await api('/api/control/ring', { method: 'POST', body: '{}' }); refreshState(); }
    async function adjustVol(delta) { await api('/api/control/volume', { method: 'POST', body: JSON.stringify({ delta }) }); refreshState(); }
    function copyText(txt) { navigator.clipboard?.writeText(txt); }
    function esc(s) { return String(s).replace(/[&<>"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m])); }
    function escAttr(s) { return String(s).replace(/'/g, "\\'"); }
  </script>
</body>
</html>
""".trimIndent()
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
