package com.example.ui.screens

import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PendingActionEntity
import com.example.data.QuickContactEntity
import com.example.ui.PhoneBridgeUiState

@Composable
fun CallsAndSmsScreen(
    uiState: PhoneBridgeUiState,
    onLaunchDial: (phoneNumber: String, actionId: Long?) -> Unit,
    onLaunchSms: (phoneNumber: String, body: String, actionId: Long?) -> Unit,
    onOpenUrl: (url: String, actionId: Long?) -> Unit,
    onDeleteAction: (Long) -> Unit,
    onAddContact: (name: String, phone: String, tag: String) -> Unit,
    onImportContactUri: (Uri) -> Unit,
    onDeleteContact: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dialOrSmsNumber by rememberSaveable { mutableStateOf("") }
    var smsBody by rememberSaveable { mutableStateOf("") }
    var showAddContactDialog by rememberSaveable { mutableStateOf(false) }

    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        result.data?.data?.let(onImportContactUri)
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
            if (uiState.pendingActions.isNotEmpty()) {
                item {
                    Text(
                        text = "Incoming Requests from Computer / Peer",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(uiState.pendingActions, key = { it.id }) { action ->
                    QueuedActionCard(
                        action = action,
                        onExecute = {
                            when (action.actionType) {
                                "DIAL" -> onLaunchDial(action.target, action.id)
                                "SMS" -> onLaunchSms(action.target, action.messageBody, action.id)
                                "OPEN_URL" -> onOpenUrl(action.target, action.id)
                            }
                        },
                        onDelete = { onDeleteAction(action.id) },
                    )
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
                        Text(
                            text = "Quick Dial & SMS Launcher",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Launches your system phone dialer or messages app cleanly with one tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = dialOrSmsNumber,
                            onValueChange = { dialOrSmsNumber = it },
                            label = { Text("Phone Number") },
                            placeholder = { Text("+1 555 234 5678") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dial_sms_number_input"),
                        )
                        OutlinedTextField(
                            value = smsBody,
                            onValueChange = { smsBody = it },
                            label = { Text("Message Text (optional for SMS)") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sms_body_input"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { onLaunchDial(dialOrSmsNumber, null) },
                                enabled = dialOrSmsNumber.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("launch_dialer_button"),
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Call")
                            }
                            FilledTonalButton(
                                onClick = { onLaunchSms(dialOrSmsNumber, smsBody, null) },
                                enabled = dialOrSmsNumber.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("launch_sms_button"),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Text SMS")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Quick Contacts",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_PICK,
                                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                )
                                runCatching { contactPicker.launch(intent) }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("import_contact_button"),
                        ) {
                            Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                        FilledTonalButton(
                            onClick = { showAddContactDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_quick_contact_button"),
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add")
                        }
                    }
                }
            }

            if (uiState.quickContacts.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.Contacts,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "No quick contacts saved",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Add favorite contacts so they appear on your Computer Web Console and Remote Android device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(uiState.quickContacts, key = { it.id }) { contact ->
                    QuickContactCard(
                        contact = contact,
                        onCall = { onLaunchDial(contact.phoneNumber, null) },
                        onSms = {
                            dialOrSmsNumber = contact.phoneNumber
                            onLaunchSms(contact.phoneNumber, smsBody, null)
                        },
                        onDelete = { onDeleteContact(contact.id) },
                    )
                }
            }
        }
    }

    if (showAddContactDialog) {
        AddQuickContactDialog(
            onDismiss = { showAddContactDialog = false },
            onConfirm = { name, number, tag ->
                onAddContact(name, number, tag)
                showAddContactDialog = false
            },
        )
    }
}

@Composable
private fun QueuedActionCard(
    action: PendingActionEntity,
    onExecute: () -> Unit,
    onDelete: () -> Unit,
) {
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
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${action.actionType} • ${action.target}",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (action.messageBody.isNotBlank()) {
                    Text(
                        text = action.messageBody,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    text = "From ${action.requestedBy} • ${action.status}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = onExecute,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open action",
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Open")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete queued action")
                }
            }
        }
    }
}

@Composable
private fun QuickContactCard(
    contact: QuickContactEntity,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onDelete: () -> Unit,
) {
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
            Column(modifier = Modifier.weight(1f)) {
                Text(text = contact.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = contact.phoneNumber,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCall) {
                    Icon(Icons.Default.Call, contentDescription = "Call ${contact.name}")
                }
                IconButton(onClick = onSms) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Message ${contact.name}")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove ${contact.name}")
                }
            }
        }
    }
}

@Composable
private fun AddQuickContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, number: String, tag: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("Personal") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Quick Contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("Tag (e.g. Work, Family)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, number, tag) },
                enabled = name.isNotBlank() && number.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
