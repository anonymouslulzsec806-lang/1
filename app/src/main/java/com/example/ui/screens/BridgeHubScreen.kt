package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.PhoneBridgeUiState

@Composable
fun BridgeHubScreen(
    uiState: PhoneBridgeUiState,
    onSaveProfile: (phoneNumber: String, deviceName: String) -> Unit,
    onTogglePortal: (Boolean) -> Unit,
    onRegeneratePin: () -> Unit,
    onCopyText: (label: String, content: String) -> Unit,
    onToggleFlashlight: () -> Unit,
    onToggleRing: () -> Unit,
    onAdjustVolume: (Int) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingProfile by rememberSaveable { mutableStateOf(!uiState.profile.isPhoneNumberConfigured) }
    var phoneInput by rememberSaveable { mutableStateOf(uiState.profile.phoneNumber) }
    var deviceInput by rememberSaveable { mutableStateOf(uiState.profile.deviceName) }

    LaunchedEffect(uiState.profile.phoneNumber, uiState.profile.deviceName) {
        if (phoneInput.isBlank() && uiState.profile.phoneNumber.isNotBlank()) {
            phoneInput = uiState.profile.phoneNumber
        }
        if (deviceInput.isBlank() && uiState.profile.deviceName.isNotBlank()) {
            deviceInput = uiState.profile.deviceName
        }
        if (uiState.profile.isPhoneNumberConfigured && phoneInput == uiState.profile.phoneNumber) {
            editingProfile = false
        }
    }

    val portalUrl = "http://${uiState.telemetry.localIpAddress}:${uiState.profile.serverPort}"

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
            item {
                HeroBridgeCard(uiState = uiState)
            }

            item {
                PhoneIdentityCard(
                    uiState = uiState,
                    editing = editingProfile,
                    phoneInput = phoneInput,
                    deviceInput = deviceInput,
                    onPhoneChange = { phoneInput = it },
                    onDeviceChange = { deviceInput = it },
                    onEditToggle = { editingProfile = !editingProfile },
                    onSave = {
                        onSaveProfile(phoneInput, deviceInput)
                        if (phoneInput.filter { it.isDigit() }.length >= 7) {
                            editingProfile = false
                        }
                    },
                )
            }

            item {
                ComputerPortalCard(
                    isRunning = uiState.isPortalRunning,
                    portalUrl = portalUrl,
                    pairingPin = uiState.profile.pairingPin,
                    portalError = uiState.portalError,
                    onTogglePortal = onTogglePortal,
                    onCopyUrl = { onCopyText("Portal URL", portalUrl) },
                    onCopyPin = { onCopyText("Pairing PIN", uiState.profile.pairingPin) },
                    onRegeneratePin = onRegeneratePin,
                    onOpenPreview = { onOpenUrl(portalUrl) },
                )
            }

            item {
                DeviceControlsCard(
                    uiState = uiState,
                    onToggleFlashlight = onToggleFlashlight,
                    onToggleRing = onToggleRing,
                    onAdjustVolume = onAdjustVolume,
                )
            }
        }
    }
}

@Composable
private fun HeroBridgeCard(uiState: PhoneBridgeUiState) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_bridge_hero_1798265519877)
    } else {
        null
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_bridge_hero_1798265519877,
                contentDescription = stringResource(R.string.hero_banner_desc),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.isPortalRunning) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.outline
                            )
                    )
                    Text(
                        text = if (uiState.isPortalRunning) {
                            stringResource(R.string.portal_active)
                        } else {
                            stringResource(R.string.portal_inactive)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (uiState.profile.isPhoneNumberConfigured) {
                        uiState.profile.phoneNumber
                    } else {
                        "Link Your Phone Number"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${uiState.profile.deviceName} • ${uiState.telemetry.networkLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PhoneIdentityCard(
    uiState: PhoneBridgeUiState,
    editing: Boolean,
    phoneInput: String,
    deviceInput: String,
    onPhoneChange: (String) -> Unit,
    onDeviceChange: (String) -> Unit,
    onEditToggle: () -> Unit,
    onSave: () -> Unit,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.PhoneAndroid,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Phone Identity",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (uiState.profile.isPhoneNumberConfigured) {
                                "Linked: ${uiState.profile.phoneNumber}"
                            } else {
                                "Enter your phone number to identify this device"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (uiState.profile.isPhoneNumberConfigured) {
                    IconButton(
                        onClick = onEditToggle,
                        modifier = Modifier.testTag("edit_phone_identity_button"),
                    ) {
                        Icon(
                            imageVector = if (editing) Icons.Default.CheckCircle else Icons.Default.Edit,
                            contentDescription = "Edit phone identity",
                        )
                    }
                }
            }

            AnimatedVisibility(visible = editing || !uiState.profile.isPhoneNumberConfigured) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = onPhoneChange,
                        label = { Text(stringResource(R.string.phone_number_label)) },
                        placeholder = { Text(stringResource(R.string.phone_number_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_number_input"),
                    )
                    OutlinedTextField(
                        value = deviceInput,
                        onValueChange = onDeviceChange,
                        label = { Text(stringResource(R.string.device_name_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_name_input"),
                    )
                    Button(
                        onClick = onSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_phone_profile_button"),
                    ) {
                        Text(stringResource(R.string.save_phone_profile))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComputerPortalCard(
    isRunning: Boolean,
    portalUrl: String,
    pairingPin: String,
    portalError: String?,
    onTogglePortal: (Boolean) -> Unit,
    onCopyUrl: () -> Unit,
    onCopyPin: () -> Unit,
    onRegeneratePin: () -> Unit,
    onOpenPreview: () -> Unit,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Column {
                        Text(
                            text = "Computer & Browser Console",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Open on any computer or second Android browser on Wi-Fi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = isRunning,
                    onCheckedChange = onTogglePortal,
                    modifier = Modifier.testTag("portal_toggle_switch"),
                )
            }

            if (portalError != null) {
                Text(
                    text = portalError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CONSOLE ADDRESS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = portalUrl,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = onCopyUrl,
                            modifier = Modifier.testTag("copy_portal_url_button"),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy console URL")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "6-DIGIT PAIRING PIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = pairingPin.ifBlank { "------" },
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onCopyPin,
                                modifier = Modifier.testTag("copy_pin_button"),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy pairing PIN")
                            }
                            IconButton(
                                onClick = onRegeneratePin,
                                modifier = Modifier.testTag("regenerate_pin_button"),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Regenerate PIN")
                            }
                        }
                    }
                }
            }

            if (isRunning) {
                OutlinedButton(
                    onClick = onOpenPreview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_local_console_button"),
                ) {
                    Text("Open Web Console in Browser")
                }
            }
        }
    }
}

@Composable
private fun DeviceControlsCard(
    uiState: PhoneBridgeUiState,
    onToggleFlashlight: () -> Unit,
    onToggleRing: () -> Unit,
    onAdjustVolume: (Int) -> Unit,
) {
    val t = uiState.telemetry
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Live Phone Status & Hardware",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TelemetryChip(
                    icon = if (t.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryFull,
                    label = "Battery",
                    value = "${t.batteryPercent}%",
                    modifier = Modifier.weight(1f),
                )
                TelemetryChip(
                    icon = Icons.Default.Storage,
                    label = "Free Space",
                    value = "${String.format("%.1f", t.freeStorageGb)} GB",
                    modifier = Modifier.weight(1f),
                )
                TelemetryChip(
                    icon = Icons.Default.Wifi,
                    label = "Ringer",
                    value = t.ringerModeLabel,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onToggleFlashlight,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("toggle_flashlight_button"),
                ) {
                    Icon(
                        imageVector = if (t.flashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (t.flashlightOn) "Torch ON" else "Torch OFF")
                }

                FilledTonalButton(
                    onClick = onToggleRing,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("toggle_ring_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (t.isRinging) "Stop Ring" else "Ring Phone")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Media Volume: ${t.mediaVolumePercent}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onAdjustVolume(-1) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("volume_down_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Volume down")
                    }
                    OutlinedButton(
                        onClick = { onAdjustVolume(1) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("volume_up_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume up")
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
