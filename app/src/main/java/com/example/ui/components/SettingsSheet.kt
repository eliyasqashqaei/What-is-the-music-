package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    uiState: MainUiState,
    onSaveAcrCloud: (host: String, accessKey: String, accessSecret: String) -> Unit,
    onDeleteAcrCloud: () -> Unit,
    onSaveAuddKey: (String) -> Unit,
    onDeleteAuddKey: () -> Unit,
    onSaveLinkExtractor: (String) -> Unit,
    onDeleteLinkExtractor: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val openLinkError = stringResource(R.string.open_link_error)

    var acrHost by remember { mutableStateOf(uiState.acrHostPreview) }
    var acrAccessKey by remember { mutableStateOf("") }
    var acrAccessSecret by remember { mutableStateOf("") }
    var showAcrSecrets by remember { mutableStateOf(false) }
    var showAcrGuide by remember { mutableStateOf(!uiState.hasAcrCloud) }

    var auddToken by remember { mutableStateOf("") }
    var showAuddToken by remember { mutableStateOf(false) }
    var showAuddGuide by remember { mutableStateOf(!uiState.hasAuddKey) }

    var extractorUrl by remember { mutableStateOf(uiState.linkExtractorPreview) }
    var showExtractorGuide by remember { mutableStateOf(false) }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_close_button"),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.settings_pipeline_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp),
                )
            }

            // -----------------------------------------------------------------
            // 1. ACRCloud (Recommended Bot Engine)
            // -----------------------------------------------------------------
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    1.dp,
                    if (uiState.hasAcrCloud) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EngineHeaderRow(
                        title = stringResource(R.string.settings_acr_title),
                        badge = stringResource(R.string.settings_acr_badge),
                        configured = uiState.hasAcrCloud,
                        icon = Icons.Outlined.Key,
                    )

                    if (uiState.hasAcrCloud) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${uiState.acrHostPreview} • ${uiState.maskedAcrAccessKey}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    TextButton(
                        onClick = { showAcrGuide = !showAcrGuide },
                        modifier = Modifier.testTag("settings_toggle_acr_guide"),
                    ) {
                        Text(if (showAcrGuide) "بستن آموزش" else "مشاهده آموزش گرفتن کلید رایگان")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showAcrGuide) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    AnimatedVisibility(visible = showAcrGuide) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.settings_acr_guide),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = {
                                    openUrl(context, "https://console.acrcloud.com/", openLinkError)
                                },
                                modifier = Modifier.testTag("settings_open_acrcloud_button"),
                            ) {
                                Text(stringResource(R.string.settings_acr_get_button))
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = acrHost,
                            onValueChange = { acrHost = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.settings_acr_host_label)) },
                            placeholder = { Text(stringResource(R.string.settings_acr_host_hint)) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_acr_host_input"),
                        )
                        OutlinedTextField(
                            value = acrAccessKey,
                            onValueChange = { acrAccessKey = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.settings_acr_access_key_label)) },
                            visualTransformation = if (showAcrSecrets) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_acr_access_key_input"),
                        )
                        OutlinedTextField(
                            value = acrAccessSecret,
                            onValueChange = { acrAccessSecret = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.settings_acr_access_secret_label)) },
                            visualTransformation = if (showAcrSecrets) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showAcrSecrets = !showAcrSecrets },
                                    modifier = Modifier.testTag("settings_toggle_acr_visibility"),
                                ) {
                                    Icon(
                                        imageVector = if (showAcrSecrets) Icons.Outlined.VisibilityOff
                                        else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(
                                            if (showAcrSecrets) R.string.settings_key_hide
                                            else R.string.settings_key_show
                                        ),
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_acr_access_secret_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (uiState.hasAcrCloud) {
                            OutlinedButton(
                                onClick = {
                                    acrHost = ""
                                    acrAccessKey = ""
                                    acrAccessSecret = ""
                                    onDeleteAcrCloud()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_delete_acr_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_key_delete))
                            }
                        }
                        Button(
                            onClick = {
                                onSaveAcrCloud(acrHost, acrAccessKey, acrAccessSecret)
                                acrAccessKey = ""
                                acrAccessSecret = ""
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("settings_save_acr_button"),
                        ) {
                            Text(stringResource(R.string.settings_key_save))
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // 2. AudD API (Fallback & Direct URL)
            // -----------------------------------------------------------------
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    1.dp,
                    if (uiState.hasAuddKey) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EngineHeaderRow(
                        title = stringResource(R.string.settings_key_section_title),
                        badge = stringResource(R.string.settings_audd_badge),
                        configured = uiState.hasAuddKey,
                        icon = Icons.Outlined.Key,
                    )

                    if (uiState.hasAuddKey && uiState.maskedAuddKey.isNotEmpty()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = uiState.maskedAuddKey,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    TextButton(
                        onClick = { showAuddGuide = !showAuddGuide },
                        modifier = Modifier.testTag("settings_toggle_audd_guide"),
                    ) {
                        Text(if (showAuddGuide) "بستن آموزش" else "مشاهده آموزش گرفتن کلید رایگان")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showAuddGuide) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    AnimatedVisibility(visible = showAuddGuide) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.settings_guide_steps),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = {
                                    openUrl(context, "https://dashboard.audd.io/", openLinkError)
                                },
                                modifier = Modifier.testTag("settings_open_audd_button"),
                            ) {
                                Text(stringResource(R.string.settings_get_key_button))
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = auddToken,
                            onValueChange = { auddToken = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.settings_key_label)) },
                            placeholder = { Text(stringResource(R.string.settings_key_hint)) },
                            visualTransformation = if (showAuddToken) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showAuddToken = !showAuddToken },
                                    modifier = Modifier.testTag("settings_toggle_key_visibility"),
                                ) {
                                    Icon(
                                        imageVector = if (showAuddToken) Icons.Outlined.VisibilityOff
                                        else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(
                                            if (showAuddToken) R.string.settings_key_hide
                                            else R.string.settings_key_show
                                        ),
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_api_key_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (uiState.hasAuddKey) {
                            OutlinedButton(
                                onClick = {
                                    auddToken = ""
                                    onDeleteAuddKey()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_delete_key_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_key_delete))
                            }
                        }
                        Button(
                            onClick = {
                                onSaveAuddKey(auddToken)
                                auddToken = ""
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("settings_save_key_button"),
                        ) {
                            Text(stringResource(R.string.settings_key_save))
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // 3. Optional Link Extractor Server (YouTube / Instagram / TikTok)
            // -----------------------------------------------------------------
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
                    EngineHeaderRow(
                        title = stringResource(R.string.settings_extractor_title),
                        badge = "اختیاری",
                        configured = uiState.hasLinkExtractor,
                        icon = Icons.Outlined.Link,
                    )

                    TextButton(
                        onClick = { showExtractorGuide = !showExtractorGuide },
                        modifier = Modifier.testTag("settings_toggle_extractor_guide"),
                    ) {
                        Text(if (showExtractorGuide) "بستن توضیح" else "این بخش چه کاربردی دارد؟")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showExtractorGuide) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    AnimatedVisibility(visible = showExtractorGuide) {
                        Text(
                            text = stringResource(R.string.settings_extractor_guide),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = extractorUrl,
                            onValueChange = { extractorUrl = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.settings_extractor_label)) },
                            placeholder = { Text(stringResource(R.string.settings_extractor_hint)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_extractor_url_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (uiState.hasLinkExtractor) {
                            OutlinedButton(
                                onClick = {
                                    extractorUrl = ""
                                    onDeleteLinkExtractor()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_delete_extractor_button"),
                            ) {
                                Text(stringResource(R.string.settings_key_delete))
                            }
                        }
                        Button(
                            onClick = { onSaveLinkExtractor(extractorUrl) },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("settings_save_extractor_button"),
                        ) {
                            Text(stringResource(R.string.settings_key_save))
                        }
                    }
                }
            }

            // Security note
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_security_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Category coverage transparency note
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_coverage_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.settings_coverage_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineHeaderRow(
    title: String,
    badge: String,
    configured: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Surface(
                color = if (configured) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (configured) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = stringResource(
                            if (configured) R.string.settings_key_status_saved
                            else R.string.settings_key_status_empty
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (configured) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

private fun openUrl(context: android.content.Context, url: String, errorMsg: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
    }
}
