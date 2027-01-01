package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppTab
import com.example.model.RecognitionResultState
import com.example.ui.components.ResultBottomSheet
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.FileScreen
import com.example.ui.screens.LinkScreen
import com.example.ui.screens.MicrophoneScreen
import com.example.ui.theme.WhatIsThisMusicTheme
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            WhatIsThisMusicTheme(darkTheme = true) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                WhatIsThisMusicApp(
                    uiState = uiState,
                    onSelectTab = viewModel::selectTab,
                    onOpenSettings = viewModel::openSettings,
                    onCloseSettings = viewModel::closeSettings,
                    onSaveAcrCloud = viewModel::saveAcrCloudCredentials,
                    onDeleteAcrCloud = viewModel::deleteAcrCloudCredentials,
                    onSaveAuddKey = viewModel::saveAuddKey,
                    onDeleteAuddKey = viewModel::deleteAuddKey,
                    onSaveLinkExtractor = viewModel::saveLinkExtractorUrl,
                    onDeleteLinkExtractor = viewModel::deleteLinkExtractorUrl,
                    onClearResult = viewModel::clearResult,
                    onConsumeMessage = viewModel::consumeMessage,
                    onSelectMicDuration = viewModel::setMicDurationSec,
                    onStartMic = viewModel::startMicrophoneRecognition,
                    onStopMicEarly = viewModel::stopMicrophoneEarlyAndRecognize,
                    onCancelMic = viewModel::cancelMicrophone,
                    onFilePicked = viewModel::onFilePicked,
                    onStartAutoFileScan = viewModel::startAutoFileRecognition,
                    onStartManualFileScan = viewModel::startManualSegmentRecognition,
                    onCancelFileScan = viewModel::cancelFileRecognition,
                    onManualStartChanged = viewModel::updateManualStartSec,
                    onToggleManualPicker = viewModel::toggleManualSegmentPicker,
                    onLinkChanged = viewModel::onLinkChanged,
                    onClearLink = viewModel::clearLink,
                    onSubmitLink = viewModel::startLinkRecognition,
                    onCancelLink = viewModel::cancelLinkRecognition,
                    onGoToFileFromLink = viewModel::switchToFileTabFromLinkError,
                )
            }
        }
    }
}

private data class TabNavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val primaryTabs = listOf(
    TabNavItem(
        tab = AppTab.MICROPHONE,
        labelRes = R.string.nav_microphone,
        selectedIcon = Icons.Rounded.Mic,
        unselectedIcon = Icons.Outlined.Mic,
        testTag = "nav_tab_microphone",
    ),
    TabNavItem(
        tab = AppTab.FILE,
        labelRes = R.string.nav_file,
        selectedIcon = Icons.Rounded.AudioFile,
        unselectedIcon = Icons.Outlined.AudioFile,
        testTag = "nav_tab_file",
    ),
    TabNavItem(
        tab = AppTab.LINK,
        labelRes = R.string.nav_link,
        selectedIcon = Icons.Rounded.Link,
        unselectedIcon = Icons.Outlined.Link,
        testTag = "nav_tab_link",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatIsThisMusicApp(
    uiState: MainUiState,
    onSelectTab: (AppTab) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onSaveAcrCloud: (String, String, String) -> Unit,
    onDeleteAcrCloud: () -> Unit,
    onSaveAuddKey: (String) -> Unit,
    onDeleteAuddKey: () -> Unit,
    onSaveLinkExtractor: (String) -> Unit,
    onDeleteLinkExtractor: () -> Unit,
    onClearResult: () -> Unit,
    onConsumeMessage: () -> Unit,
    onSelectMicDuration: (Int) -> Unit,
    onStartMic: () -> Unit,
    onStopMicEarly: () -> Unit,
    onCancelMic: () -> Unit,
    onFilePicked: (android.net.Uri) -> Unit,
    onStartAutoFileScan: () -> Unit,
    onStartManualFileScan: () -> Unit,
    onCancelFileScan: () -> Unit,
    onManualStartChanged: (Float) -> Unit,
    onToggleManualPicker: (Boolean) -> Unit,
    onLinkChanged: (String) -> Unit,
    onClearLink: () -> Unit,
    onSubmitLink: () -> Unit,
    onCancelLink: () -> Unit,
    onGoToFileFromLink: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Return to Microphone tab on back press when on File or Link
    BackHandler(enabled = uiState.selectedTab != AppTab.MICROPHONE && !uiState.showSettingsSheet) {
        onSelectTab(AppTab.MICROPHONE)
    }

    LaunchedEffect(uiState.messageRes) {
        val msgRes = uiState.messageRes ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(msgRes))
        onConsumeMessage()
    }

    val bg = MaterialTheme.colorScheme.background
    val primaryGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val secondaryGlow = MaterialTheme.colorScheme.secondary.copy(alpha = 0.06f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow, bg.copy(alpha = 0f)),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.maxDimension * 0.55f,
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryGlow, bg.copy(alpha = 0f)),
                        center = Offset(size.width * 0.1f, size.height * 0.85f),
                        radius = size.maxDimension * 0.5f,
                    ),
                    radius = size.maxDimension * 0.5f,
                    center = Offset(size.width * 0.1f, size.height * 0.85f),
                )
            }
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    title = {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("topbar_settings_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.action_settings),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(24.dp),
                                )
                                if (uiState.apiKeyLoaded && !uiState.hasApiKey) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.TopEnd)
                                            .background(
                                                color = MaterialTheme.colorScheme.secondary,
                                                shape = CircleShape,
                                            )
                                    )
                                }
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                        tonalElevation = 0.dp,
                    ) {
                        primaryTabs.forEach { item ->
                            val selected = uiState.selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(item.testTag),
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
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.foundation.layout.Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                primaryTabs.forEach { item ->
                                    val selected = uiState.selectedTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { onSelectTab(item.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = stringResource(item.labelRes),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(item.labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        ),
                                        modifier = Modifier.testTag(item.testTag),
                                    )
                                }
                            }
                        }
                    }
                }

                Crossfade(
                    targetState = uiState.selectedTab,
                    label = "tab_crossfade",
                    modifier = Modifier.weight(1f),
                ) { tab ->
                    when (tab) {
                        AppTab.MICROPHONE -> MicrophoneScreen(
                            uiState = uiState,
                            onSelectDuration = onSelectMicDuration,
                            onStartRecording = onStartMic,
                            onStopEarly = onStopMicEarly,
                            onCancelRecording = onCancelMic,
                            onOpenSettings = onOpenSettings,
                            onGoToFileTab = { onSelectTab(AppTab.FILE) },
                            onDismissFailure = onClearResult,
                        )
                        AppTab.FILE -> FileScreen(
                            uiState = uiState,
                            onFilePicked = onFilePicked,
                            onStartAutoScan = onStartAutoFileScan,
                            onStartManualScan = onStartManualFileScan,
                            onCancelScan = onCancelFileScan,
                            onManualStartChanged = onManualStartChanged,
                            onToggleManualPicker = onToggleManualPicker,
                            onOpenSettings = onOpenSettings,
                            onDismissFailure = onClearResult,
                        )
                        AppTab.LINK -> LinkScreen(
                            uiState = uiState,
                            onLinkChanged = onLinkChanged,
                            onClearLink = onClearLink,
                            onSubmitLink = onSubmitLink,
                            onCancelLink = onCancelLink,
                            onOpenSettings = onOpenSettings,
                            onGoToFileTab = onGoToFileFromLink,
                            onDismissFailure = onClearResult,
                        )
                    }
                }
            }
        }
    }

    // Track result bottom sheet
    val found = uiState.resultState as? RecognitionResultState.Found
    if (found != null) {
        ResultBottomSheet(
            track = found.track,
            onDismiss = onClearResult,
        )
    }

    // Personal API keys & optional link extractor settings bottom sheet
    if (uiState.showSettingsSheet) {
        SettingsBottomSheet(
            uiState = uiState,
            onSaveAcrCloud = onSaveAcrCloud,
            onDeleteAcrCloud = onDeleteAcrCloud,
            onSaveAuddKey = onSaveAuddKey,
            onDeleteAuddKey = onDeleteAuddKey,
            onSaveLinkExtractor = onSaveLinkExtractor,
            onDeleteLinkExtractor = onDeleteLinkExtractor,
            onDismiss = onCloseSettings,
        )
    }
}
