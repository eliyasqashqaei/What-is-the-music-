package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RecognitionResultState
import com.example.ui.components.FailureMessageCard
import com.example.ui.components.MissingApiKeyBanner
import com.example.util.Formatters
import com.example.viewmodel.MainUiState

@Composable
fun FileScreen(
    uiState: MainUiState,
    onFilePicked: (android.net.Uri) -> Unit,
    onStartAutoScan: () -> Unit,
    onStartManualScan: () -> Unit,
    onCancelScan: () -> Unit,
    onManualStartChanged: (Float) -> Unit,
    onToggleManualPicker: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissFailure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Zero-permission document picker for audio and video files (Play Policy compliant)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onFilePicked(uri)
        }
    }

    val scrollState = rememberScrollState()
    val media = uiState.selectedFile

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MissingApiKeyBanner(
                visible = uiState.apiKeyLoaded && !uiState.hasApiKey,
                onOpenSettings = onOpenSettings,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.file_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.file_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            // Pick or display selected file card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(
                    1.dp,
                    if (media != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (uiState.isInspectingFile) {
                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                    } else if (media == null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.file_auto_segments_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = {
                                filePickerLauncher.launch(arrayOf("audio/*", "video/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("file_pick_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AudioFile,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.file_pick_button))
                        }
                    } else {
                        val isVideo = media.mimeType.startsWith("video/", ignoreCase = true)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                color = if (isVideo) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(54.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Outlined.VideoFile else Icons.Outlined.AudioFile,
                                        contentDescription = null,
                                        tint = if (isVideo) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.file_selected_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = media.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val durationText = if (media.durationMs > 0L) {
                                    Formatters.formatDurationMs(media.durationMs)
                                } else {
                                    stringResource(R.string.file_unknown_duration)
                                }
                                val sizeText = Formatters.formatFileSize(media.sizeBytes)
                                val metaLine = listOf(
                                    stringResource(R.string.file_duration_value, durationText),
                                    sizeText,
                                ).filter { it.isNotBlank() }.joinToString(" • ")
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (!uiState.isFileScanning) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        filePickerLauncher.launch(arrayOf("audio/*", "video/*"))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("file_change_button"),
                                ) {
                                    Text(stringResource(R.string.file_change_button))
                                }
                                Button(
                                    onClick = onStartAutoScan,
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .testTag("file_start_scan_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.file_start_recognition))
                                }
                            }

                            if (media.durationMs > 14_000L) {
                                TextButton(
                                    onClick = { onToggleManualPicker(!uiState.showManualSegmentPicker) },
                                    modifier = Modifier.testTag("file_toggle_manual_segment_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.file_try_another_segment))
                                }
                            }
                        }
                    }
                }
            }

            // Active multi-segment scan progress
            val progress = uiState.fileScanProgress
            AnimatedVisibility(visible = uiState.isFileScanning && progress != null) {
                if (progress != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val statusMessage = if (progress.isExtracting) {
                                Formatters.toPersianDigits(
                                    stringResource(
                                        R.string.file_extracting_segment,
                                        progress.currentSegment,
                                        progress.totalSegments,
                                    )
                                )
                            } else {
                                Formatters.toPersianDigits(
                                    stringResource(
                                        R.string.file_scanning_segment,
                                        progress.currentSegment,
                                        progress.totalSegments,
                                        Formatters.formatDurationMs(progress.startMs),
                                        Formatters.formatDurationMs(progress.endMs),
                                    )
                                )
                            }
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            LinearProgressIndicator(
                                progress = {
                                    val base = (progress.currentSegment - 1).toFloat() /
                                        progress.totalSegments.coerceAtLeast(1).toFloat()
                                    val step = if (progress.isExtracting) 0.35f else 0.75f
                                    (base + step / progress.totalSegments.coerceAtLeast(1).toFloat())
                                        .coerceIn(0.05f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                OutlinedButton(
                                    onClick = onCancelScan,
                                    modifier = Modifier.testTag("file_cancel_scan_button"),
                                ) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            }
                        }
                    }
                }
            }

            // Manual segment selector when user wants to retry an exact 12s window
            AnimatedVisibility(
                visible = media != null &&
                    media.durationMs > 14_000L &&
                    uiState.showManualSegmentPicker &&
                    !uiState.isFileScanning
            ) {
                if (media != null) {
                    val maxStartSec = ((media.durationMs / 1000f) - 12f).coerceAtLeast(1f)
                    val safeValue = uiState.manualStartSec.coerceIn(0f, maxStartSec)
                    val startMs = (safeValue * 1000f).toLong()
                    val endMs = (startMs + 12_000L).coerceAtMost(media.durationMs)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                Text(
                                    text = stringResource(R.string.file_manual_start_label),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${Formatters.formatDurationMs(startMs)} تا ${Formatters.formatDurationMs(endMs)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = safeValue,
                                onValueChange = onManualStartChanged,
                                valueRange = 0f..maxStartSec,
                                modifier = Modifier.testTag("file_manual_segment_slider"),
                            )
                            Button(
                                onClick = onStartManualScan,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("file_manual_recognize_button"),
                            ) {
                                Text(stringResource(R.string.file_manual_recognize))
                            }
                        }
                    }
                }
            }

            // Failure card
            val failed = uiState.resultState as? RecognitionResultState.Failed
            if (failed != null) {
                FailureMessageCard(
                    failure = failed.failure,
                    onDismiss = onDismissFailure,
                    onOpenSettings = onOpenSettings,
                    onGoToFileTab = {},
                    onRetry = if (media != null) onStartAutoScan else null,
                )
            }

            // Format info note
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.file_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.supported_categories_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}
