package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phonelink
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.PhoneBridgeUiState

@Composable
fun RemoteAccessScreen(
    uiState: PhoneBridgeUiState,
    onConnect: (hostAddress: String, phoneNumber: String, pin: String) -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onRemoteToggleFlashlight: () -> Unit,
    onRemoteToggleRing: () -> Unit,
    onRemoteAdjustVolume: (Int) -> Unit,
    onRemotePushClipboard: (content: String, label: String) -> Unit,
    onRemoteQueueAction: (actionType: String, target: String, messageBody: String) -> Unit,
    onOpenRemoteDownload: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var hostInput by rememberSaveable { mutableStateOf(uiState.profile.peerHostAddress) }
    var phoneInput by rememberSaveable { mutableStateOf(uiState.profile.peerPhoneNumber) }
    var pinInput by rememberSaveable { mutableStateOf(uiState.profile.peerPin) }

    var remoteClipText by rememberSaveable { mutableStateOf("") }
    var remoteTarget by rememberSaveable { mutableStateOf("") }
    var remoteSmsBody by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(uiState.profile.peerHostAddress, uiState.profile.peerPhoneNumber, uiState.profile.peerPin) {
        if (hostInput.isBlank() && uiState.profile.peerHostAddress.isNotBlank()) {
            hostInput = uiState.profile.peerHostAddress
        }
        if (phoneInput.isBlank() && uiState.profile.peerPhoneNumber.isNotBlank()) {
            phoneInput = uiState.profile.peerPhoneNumber
        }
        if (pinInput.isBlank() && uiState.profile.peerPin.isNotBlank()) {
            pinInput = uiState.profile.peerPin
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val remote = uiState.remoteSnapshot
            if (remote == null) {
                item {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Default.Phonelink,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.remote_connect_title),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Enter your primary phone's number, Wi-Fi address, and 6-digit pairing PIN.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text("Target Phone Number") },
                                placeholder = { Text("+1 555 234 5678") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remote_phone_input"),
                            )
                            OutlinedTextField(
                                value = hostInput,
                                onValueChange = { hostInput = it },
                                label = { Text("Host Address (IP:Port)") },
                                placeholder = { Text("192.168.1.42:8765") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remote_host_input"),
                            )
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { pinInput = it.take(6) },
                                label = { Text("6-Digit Pairing PIN") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remote_pin_input"),
                            )

                            if (uiState.remoteError != null) {
                                Text(
                                    text = uiState.remoteError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            Button(
                                onClick = { onConnect(hostInput, phoneInput, pinInput) },
                                enabled = !uiState.isRemoteConnecting && hostInput.isNotBlank() && pinInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("connect_remote_phone_button"),
                            ) {
                                if (uiState.isRemoteConnecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Connect to Phone")
                            }
                        }
                    }
                }
            } else {
                item {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = remote.deviceName,
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Text(
                                        text = "${remote.phoneNumber} • ${remote.telemetry.batteryPercent}% Battery • ${remote.telemetry.networkLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Row {
                                    IconButton(onClick = onRefresh) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Refresh remote phone")
                                    }
                                    IconButton(onClick = onDisconnect) {
                                        Icon(Icons.Default.LinkOff, contentDescription = "Disconnect remote phone")
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onRemoteToggleFlashlight,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Default.FlashlightOn, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (remote.telemetry.flashlightOn) "Torch ON" else "Torch OFF")
                                }
                                FilledTonalButton(
                                    onClick = onRemoteToggleRing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (remote.telemetry.isRinging) "Stop Ring" else "Ring")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Remote Volume: ${remote.telemetry.mediaVolumePercent}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onRemoteAdjustVolume(-1) },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Volume down")
                                    }
                                    OutlinedButton(
                                        onClick = { onRemoteAdjustVolume(1) },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume up")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Send Clipboard or Action to Remote Phone", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = remoteClipText,
                                onValueChange = { remoteClipText = it },
                                label = { Text("Text or Link to Send") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    onRemotePushClipboard(remoteClipText, "From Peer Phone")
                                    remoteClipText = ""
                                },
                                enabled = remoteClipText.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text("Push to Remote Clipboard")
                            }

                            OutlinedTextField(
                                value = remoteTarget,
                                onValueChange = { remoteTarget = it },
                                label = { Text("Call / SMS Target Number") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = remoteSmsBody,
                                onValueChange = { remoteSmsBody = it },
                                label = { Text("SMS Draft Body (optional)") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        onRemoteQueueAction("DIAL", remoteTarget, "")
                                        remoteTarget = ""
                                    },
                                    enabled = remoteTarget.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Queue Call")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onRemoteQueueAction("SMS", remoteTarget, remoteSmsBody)
                                        remoteTarget = ""
                                        remoteSmsBody = ""
                                    },
                                    enabled = remoteTarget.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Text("Queue SMS")
                                }
                            }
                        }
                    }
                }

                if (remote.clipboardItems.isNotEmpty()) {
                    item {
                        Text("Remote Clipboard & Notes", style = MaterialTheme.typography.titleMedium)
                    }
                    items(remote.clipboardItems, key = { "rclip_${it.id}" }) { clip ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(clip.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(4.dp))
                                Text(clip.content, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                if (remote.sharedFiles.isNotEmpty()) {
                    item {
                        Text("Remote Shared Files", style = MaterialTheme.typography.titleMedium)
                    }
                    items(remote.sharedFiles, key = { "rfile_${it.id}" }) { file ->
                        ElevatedCard(
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(file.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { onOpenRemoteDownload(file.localPath) },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Download")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
