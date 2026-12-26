package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Phonelink
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Phonelink
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.PhoneBridgeViewModel
import com.example.ui.screens.BridgeHubScreen
import com.example.ui.screens.CallsAndSmsScreen
import com.example.ui.screens.ClipboardAndFilesScreen
import com.example.ui.screens.RemoteAccessScreen
import com.example.ui.theme.PhoneBridgeTheme

enum class BridgeTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HUB(R.string.nav_bridge, Icons.Filled.Hub, Icons.Outlined.Hub, "nav_tab_bridge"),
    CALLS_SMS(R.string.nav_calls_sms, Icons.Filled.Call, Icons.Outlined.Call, "nav_tab_calls_sms"),
    CLIPS_FILES(R.string.nav_clips_files, Icons.Filled.ContentPaste, Icons.Outlined.ContentPaste, "nav_tab_clips_files"),
    REMOTE(R.string.nav_remote, Icons.Filled.Phonelink, Icons.Outlined.Phonelink, "nav_tab_remote"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhoneBridgeTheme {
                PhoneBridgeApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneBridgeApp(
    viewModel: PhoneBridgeViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(BridgeTab.HUB) }
    val snackbarHostState = remember { SnackbarHostState() }

    if (currentTab != BridgeTab.HUB) {
        BackHandler { currentTab = BridgeTab.HUB }
    }

    LaunchedEffect(uiState.statusBanner) {
        val message = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusBanner()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        BridgeTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail {
                        BridgeTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                when (currentTab) {
                    BridgeTab.HUB -> BridgeHubScreen(
                        uiState = uiState,
                        onSaveProfile = viewModel::savePhoneProfile,
                        onTogglePortal = viewModel::toggleWebPortal,
                        onRegeneratePin = viewModel::regeneratePin,
                        onCopyText = viewModel::copyToClipboard,
                        onToggleFlashlight = viewModel::toggleFlashlight,
                        onToggleRing = viewModel::toggleRing,
                        onAdjustVolume = viewModel::adjustVolume,
                        onOpenUrl = { url -> viewModel.openUrl(url, null) },
                        modifier = Modifier.weight(1f),
                    )

                    BridgeTab.CALLS_SMS -> CallsAndSmsScreen(
                        uiState = uiState,
                        onLaunchDial = viewModel::launchDial,
                        onLaunchSms = viewModel::launchSms,
                        onOpenUrl = viewModel::openUrl,
                        onDeleteAction = viewModel::deletePendingAction,
                        onAddContact = viewModel::addQuickContact,
                        onImportContactUri = viewModel::importPickedContact,
                        onDeleteContact = viewModel::deleteQuickContact,
                        modifier = Modifier.weight(1f),
                    )

                    BridgeTab.CLIPS_FILES -> ClipboardAndFilesScreen(
                        uiState = uiState,
                        onPullClipboard = viewModel::pullFromPhoneClipboard,
                        onAddClip = viewModel::addClipOrNote,
                        onCopyClip = viewModel::copyToClipboard,
                        onOpenUrl = { url -> viewModel.openUrl(url, null) },
                        onDeleteClip = viewModel::deleteClipboardItem,
                        onStageUri = viewModel::stageSharedUri,
                        onShareFile = viewModel::shareLocalFile,
                        onDeleteFile = viewModel::deleteSharedFile,
                        modifier = Modifier.weight(1f),
                    )

                    BridgeTab.REMOTE -> RemoteAccessScreen(
                        uiState = uiState,
                        onConnect = viewModel::connectToRemotePhone,
                        onRefresh = viewModel::refreshRemotePhone,
                        onDisconnect = viewModel::disconnectRemotePhone,
                        onRemoteToggleFlashlight = viewModel::remoteToggleFlashlight,
                        onRemoteToggleRing = viewModel::remoteToggleRing,
                        onRemoteAdjustVolume = viewModel::remoteAdjustVolume,
                        onRemotePushClipboard = viewModel::remotePushClipboard,
                        onRemoteQueueAction = viewModel::remoteQueueAction,
                        onOpenRemoteDownload = { url -> viewModel.openUrl(url, null) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
