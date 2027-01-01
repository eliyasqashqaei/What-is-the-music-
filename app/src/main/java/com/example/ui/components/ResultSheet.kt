package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.RecognizedTrack
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ResultBottomSheet(
    track: RecognizedTrack,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val placeholderPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_album_placeholder_1798753544389)
    } else {
        painterResource(R.drawable.img_album_placeholder_1798753544389)
    }
    val openLinkErrorMsg = stringResource(R.string.open_link_error)
    val shareNoAppMsg = stringResource(R.string.share_no_app)
    val shareTemplate = stringResource(R.string.share_song_template, track.title, track.artist)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Found badge
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.result_found_badge),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                track.engineName?.takeIf { it.isNotBlank() }?.let { engine ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = stringResource(R.string.result_engine_label, engine),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Cover art
            Surface(
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(190.dp)
                    .aspectRatio(1f),
            ) {
                AsyncImage(
                    model = track.artworkUrl ?: R.drawable.img_album_placeholder_1798753544389,
                    contentDescription = stringResource(R.string.result_cover_desc),
                    placeholder = placeholderPainter,
                    error = placeholderPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(22.dp)),
                )
            }

            // Title & artist
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("result_song_title"),
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("result_song_artist"),
                )
            }

            // Metadata card
            val hasMeta = !track.album.isNullOrBlank() ||
                !track.releaseDate.isNullOrBlank() ||
                !track.timecode.isNullOrBlank() ||
                !track.label.isNullOrBlank() ||
                !track.matchedSegmentLabel.isNullOrBlank()

            if (hasMeta) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        track.album?.let {
                            MetaInfoRow(
                                icon = Icons.Outlined.Album,
                                label = stringResource(R.string.result_album_label),
                                value = it,
                            )
                        }
                        track.releaseDate?.let {
                            MetaInfoRow(
                                icon = Icons.Outlined.CalendarToday,
                                label = stringResource(R.string.result_release_label),
                                value = Formatters.toPersianDigits(it),
                            )
                        }
                        track.label?.let {
                            MetaInfoRow(
                                icon = Icons.Outlined.MusicNote,
                                label = stringResource(R.string.result_label_label),
                                value = it,
                            )
                        }
                        val matchInfo = listOfNotNull(
                            track.timecode?.let { Formatters.toPersianDigits(it) },
                            track.matchedSegmentLabel,
                        ).joinToString(" • ")
                        if (matchInfo.isNotBlank()) {
                            MetaInfoRow(
                                icon = Icons.Outlined.GraphicEq,
                                label = stringResource(R.string.result_timecode_label),
                                value = matchInfo,
                            )
                        }
                    }
                }
            }

            // Streaming service links
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.result_listen_on),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    track.spotifyUrl?.let { url ->
                        StreamingServiceButton(
                            label = stringResource(R.string.service_spotify),
                            onClick = { openExternalUrl(context, url, openLinkErrorMsg) },
                            testTag = "open_spotify_button",
                        )
                    }
                    track.appleMusicUrl?.let { url ->
                        StreamingServiceButton(
                            label = stringResource(R.string.service_apple_music),
                            onClick = { openExternalUrl(context, url, openLinkErrorMsg) },
                            testTag = "open_apple_music_button",
                        )
                    }
                    track.youtubeMusicUrl?.let { url ->
                        StreamingServiceButton(
                            label = stringResource(R.string.service_youtube_music),
                            onClick = { openExternalUrl(context, url, openLinkErrorMsg) },
                            testTag = "open_youtube_music_button",
                        )
                    }
                    track.deezerUrl?.let { url ->
                        StreamingServiceButton(
                            label = stringResource(R.string.service_deezer),
                            onClick = { openExternalUrl(context, url, openLinkErrorMsg) },
                            testTag = "open_deezer_button",
                        )
                    }
                    track.soundCloudUrl?.let { url ->
                        StreamingServiceButton(
                            label = stringResource(R.string.service_soundcloud),
                            onClick = { openExternalUrl(context, url, openLinkErrorMsg) },
                            testTag = "open_soundcloud_button",
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Primary actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val shareText = buildString {
                            append(shareTemplate)
                            track.album?.let { append("\n${it}") }
                            track.songLink?.let { append("\n$it") }
                                ?: track.spotifyUrl?.let { append("\n$it") }
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, null))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, shareNoAppMsg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("result_share_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share))
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("result_recognize_another_button"),
                ) {
                    Text(stringResource(R.string.action_recognize_another))
                }
            }
        }
    }
}

@Composable
private fun MetaInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StreamingServiceButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun openExternalUrl(context: Context, rawUrl: String, errorMessage: String) {
    val safeUrl = Formatters.sanitizeExternalUrl(rawUrl) ?: run {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    }
}
