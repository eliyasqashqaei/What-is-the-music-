package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.RecognitionResultState
import com.example.ui.components.FailureMessageCard
import com.example.ui.components.MissingApiKeyBanner
import com.example.util.Formatters
import com.example.viewmodel.MainUiState

@Composable
fun MicrophoneScreen(
    uiState: MainUiState,
    onSelectDuration: (Int) -> Unit,
    onStartRecording: () -> Unit,
    onStopEarly: () -> Unit,
    onCancelRecording: () -> Unit,
    onOpenSettings: () -> Unit,
    onGoToFileTab: () -> Unit,
    onDismissFailure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasMicHardware = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }
    var hasMicPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            permissionDeniedOnce = false
            onStartRecording()
        } else {
            permissionDeniedOnce = true
        }
    }

    val primaryActionLabel = stringResource(R.string.mic_tap_to_start)
    val scrollState = rememberScrollState()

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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            MissingApiKeyBanner(
                visible = uiState.apiKeyLoaded && !uiState.hasApiKey,
                onOpenSettings = onOpenSettings,
            )

            // Header copy
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.mic_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.mic_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            if (!hasMicHardware) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MicOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = stringResource(R.string.mic_not_available),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onGoToFileTab) {
                            Text(stringResource(R.string.action_go_to_file))
                        }
                    }
                }
            } else {
                // Hero pulsing sonic orb
                SonicListeningOrb(
                    isRecording = uiState.isRecording,
                    isAnalyzing = uiState.isMicAnalyzing,
                    currentAmplitude = uiState.waveformLevels.lastOrNull() ?: 0.1f,
                    onClick = {
                        when {
                            uiState.isRecording -> onStopEarly()
                            uiState.isMicAnalyzing -> Unit
                            !uiState.hasApiKey -> onOpenSettings()
                            hasMicPermission -> onStartRecording()
                            else -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .size(230.dp)
                        .semantics { contentDescription = primaryActionLabel }
                        .testTag("mic_listen_orb_button"),
                )

                // Status text / Live elapsed counter
                val statusText = when {
                    uiState.isRecording -> {
                        val elapsedSec = ((uiState.recordingElapsedMs / 1000L).toInt()).coerceAtLeast(1)
                        stringResource(
                            R.string.mic_recording_status,
                            elapsedSec,
                            uiState.micDurationSec,
                        )
                    }
                    uiState.isMicAnalyzing -> stringResource(R.string.mic_analyzing_status)
                    else -> stringResource(R.string.mic_tap_to_start)
                }

                Text(
                    text = Formatters.toPersianDigits(statusText),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (uiState.isRecording || uiState.isMicAnalyzing) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )

                // Live amplitude waveform bars
                AnimatedVisibility(visible = uiState.isRecording) {
                    LiveWaveformBars(
                        levels = uiState.waveformLevels,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 12.dp),
                    )
                }

                // Active recording controls
                AnimatedVisibility(visible = uiState.isRecording) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onStopEarly,
                            modifier = Modifier.testTag("mic_stop_recognize_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.mic_stop_and_recognize))
                        }
                        OutlinedButton(
                            onClick = onCancelRecording,
                            modifier = Modifier.testTag("mic_cancel_button"),
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                }

                // Duration selector chips (shown when idle)
                AnimatedVisibility(visible = !uiState.isRecording && !uiState.isMicAnalyzing) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.mic_duration_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(8, 12, 15).forEach { seconds ->
                                    val selected = uiState.micDurationSec == seconds
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectDuration(seconds) },
                                        label = {
                                            Text(
                                                Formatters.toPersianDigits(
                                                    stringResource(R.string.mic_duration_seconds, seconds)
                                                )
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        modifier = Modifier.testTag("mic_duration_${seconds}_chip"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Permission explanation card if denied
                AnimatedVisibility(visible = permissionDeniedOnce && !hasMicPermission) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.mic_permission_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.mic_permission_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null),
                                        )
                                        runCatching { context.startActivity(intent) }
                                    },
                                ) {
                                    Text(stringResource(R.string.mic_permission_open_app_settings))
                                }
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                ) {
                                    Text(stringResource(R.string.mic_permission_grant))
                                }
                            }
                        }
                    }
                }
            }

            // Failure feedback (if any)
            val failed = uiState.resultState as? RecognitionResultState.Failed
            if (failed != null) {
                FailureMessageCard(
                    failure = failed.failure,
                    onDismiss = onDismissFailure,
                    onOpenSettings = onOpenSettings,
                    onGoToFileTab = onGoToFileTab,
                    onRetry = {
                        if (hasMicPermission) onStartRecording()
                        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                )
            }

            // Google Song Search shortcut (opens Google app directly)
            val googleMissingMsg = stringResource(R.string.mic_google_app_missing)
            AnimatedVisibility(visible = !uiState.isRecording && !uiState.isMicAnalyzing) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val musicSearchIntent = Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH").apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                val fallbackIntent = context.packageManager
                                    .getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
                                try {
                                    context.startActivity(musicSearchIntent)
                                } catch (_: ActivityNotFoundException) {
                                    if (fallbackIntent != null) {
                                        runCatching { context.startActivity(fallbackIntent) }
                                            .onFailure {
                                                Toast.makeText(context, googleMissingMsg, Toast.LENGTH_SHORT).show()
                                            }
                                    } else {
                                        Toast.makeText(context, googleMissingMsg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("mic_google_song_search_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.mic_google_song_search))
                        }
                        Text(
                            text = stringResource(R.string.mic_google_song_search_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Tip & universal categories note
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
                        text = stringResource(R.string.mic_tip),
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

@Composable
private fun SonicListeningOrb(
    isRecording: Boolean,
    isAnalyzing: Boolean,
    currentAmplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val transition = rememberInfiniteTransition(label = "orb_pulse")
    val pulseA by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRecording) 1200 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseA",
    )
    val pulseB by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRecording) 1200 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseB",
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.30f
            val ampBoost = if (isRecording) currentAmplitude * size.minDimension * 0.08f else 0f

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isRecording) secondary else primary).copy(alpha = if (isRecording) 0.28f else 0.16f),
                        primary.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = size.minDimension * 0.50f,
                ),
                radius = size.minDimension * 0.50f,
                center = center,
            )

            // Concentric animated rings
            val ringProgressA = pulseA % 1f
            val ringProgressB = pulseB % 1f
            drawCircle(
                color = (if (isRecording) secondary else primary).copy(alpha = (1f - ringProgressA) * 0.45f),
                radius = baseRadius + ringProgressA * (size.minDimension * 0.20f) + ampBoost,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
            )
            drawCircle(
                color = primary.copy(alpha = (1f - ringProgressB) * 0.38f),
                radius = baseRadius + ringProgressB * (size.minDimension * 0.20f) + ampBoost * 0.5f,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
            )
        }

        Surface(
            shape = CircleShape,
            color = when {
                isRecording -> secondary
                isAnalyzing -> surfaceHigh
                else -> primary
            },
            shadowElevation = 12.dp,
            border = BorderStroke(
                width = 2.dp,
                color = if (isAnalyzing) primary else onPrimary.copy(alpha = 0.18f),
            ),
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    enabled = !isAnalyzing,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    isAnalyzing -> {
                        CircularProgressIndicator(
                            color = primary,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    isRecording -> {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.size(52.dp),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = onPrimary,
                            modifier = Modifier.size(54.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveWaveformBars(
    levels: List<Float>,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Canvas(modifier = modifier) {
        if (levels.isEmpty()) return@Canvas
        val barCount = levels.size
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3.dp.toPx())
        val centerY = size.height / 2f

        levels.forEachIndexed { idx, level ->
            val clamped = level.coerceIn(0.08f, 1f)
            val barHeight = (clamped * size.height).coerceAtLeast(6.dp.toPx())
            val x = idx * (barWidth + gap)
            val color = if (clamped > 0.65f) secondary else primary
            drawRoundRect(
                color = color.copy(alpha = 0.55f + clamped * 0.45f),
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
