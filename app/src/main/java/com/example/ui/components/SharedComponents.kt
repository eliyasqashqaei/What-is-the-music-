package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RecognitionFailure
import com.example.model.RecognitionSource

@Composable
fun MissingApiKeyBanner(
    visible: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.api_key_missing_banner_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(R.string.api_key_missing_banner_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                        modifier = Modifier.testTag("banner_open_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.action_open_settings))
                    }
                }
            }
        }
    }
}

@Composable
fun FailureMessageCard(
    failure: RecognitionFailure,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onGoToFileTab: () -> Unit,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isNoMatch = failure is RecognitionFailure.NoMatch
    val icon = when (failure) {
        is RecognitionFailure.NoMatch -> Icons.Outlined.MusicOff
        is RecognitionFailure.NoInternet -> Icons.Outlined.WifiOff
        is RecognitionFailure.MissingApiKey,
        is RecognitionFailure.InvalidApiKey -> Icons.Outlined.Key
        is RecognitionFailure.LinkAudioUnreadable -> Icons.Outlined.AudioFile
        else -> Icons.Outlined.ErrorOutline
    }

    val titleText = when (failure) {
        is RecognitionFailure.NoMatch -> stringResource(R.string.error_no_match_title)
        is RecognitionFailure.MissingApiKey -> stringResource(R.string.api_key_missing_banner_title)
        else -> stringResource(R.string.error_generic_title)
    }

    val bodyText = when (failure) {
        is RecognitionFailure.MissingApiKey -> stringResource(R.string.error_missing_api_key)
        is RecognitionFailure.NoInternet -> stringResource(R.string.error_no_internet)
        is RecognitionFailure.InvalidApiKey -> stringResource(R.string.error_invalid_api_key)
        is RecognitionFailure.RateLimitExceeded -> stringResource(R.string.error_rate_limit)
        is RecognitionFailure.Timeout -> stringResource(R.string.error_network_timeout)
        is RecognitionFailure.NoMatch -> when (failure.source) {
            RecognitionSource.MICROPHONE -> stringResource(R.string.error_no_match_mic)
            RecognitionSource.FILE -> stringResource(R.string.error_no_match_file)
            RecognitionSource.LINK -> stringResource(R.string.error_no_match_link)
        }
        is RecognitionFailure.LinkAudioUnreadable -> stringResource(R.string.link_read_failed)
        is RecognitionFailure.InvalidUrl -> stringResource(R.string.link_invalid_url)
        is RecognitionFailure.FileReadError -> stringResource(R.string.file_read_error)
        is RecognitionFailure.NoAudioTrack -> stringResource(R.string.file_no_audio_track)
        is RecognitionFailure.FileTooLarge -> stringResource(R.string.file_too_large_error)
        is RecognitionFailure.RecordingFailed -> stringResource(R.string.error_recording_failed)
        is RecognitionFailure.RecordingTooShort -> stringResource(R.string.error_recording_too_short)
        is RecognitionFailure.ServerError -> stringResource(R.string.error_server_generic, failure.code)
    }

    val containerColor = if (isNoMatch) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
    }
    val borderColor = if (isNoMatch) {
        MaterialTheme.colorScheme.outline
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    }
    val iconTint = if (isNoMatch) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.error
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("failure_message_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("failure_dismiss_button"),
                ) {
                    Text(stringResource(R.string.action_close))
                }

                when (failure) {
                    is RecognitionFailure.MissingApiKey,
                    is RecognitionFailure.InvalidApiKey,
                    is RecognitionFailure.RateLimitExceeded -> {
                        Button(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("failure_open_settings_button"),
                        ) {
                            Text(stringResource(R.string.action_open_settings))
                        }
                    }
                    is RecognitionFailure.LinkAudioUnreadable -> {
                        Button(
                            onClick = onGoToFileTab,
                            modifier = Modifier.testTag("failure_go_to_file_button"),
                        ) {
                            Text(stringResource(R.string.action_go_to_file))
                        }
                    }
                    is RecognitionFailure.NoMatch -> {
                        if (failure.source == RecognitionSource.LINK) {
                            OutlinedButton(
                                onClick = onGoToFileTab,
                                modifier = Modifier.testTag("failure_go_to_file_button"),
                            ) {
                                Text(stringResource(R.string.action_go_to_file))
                            }
                        } else if (onRetry != null) {
                            Button(
                                onClick = onRetry,
                                modifier = Modifier.testTag("failure_retry_button"),
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                    else -> {
                        if (onRetry != null) {
                            Button(
                                onClick = onRetry,
                                modifier = Modifier.testTag("failure_retry_button"),
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }
            }
        }
    }
}
