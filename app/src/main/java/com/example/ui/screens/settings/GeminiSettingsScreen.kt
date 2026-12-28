package com.example.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.config.AppConfig
import com.example.data.model.GeminiConnectionStatus
import com.example.data.model.UserAiSettings
import com.example.ui.components.ObsidianOutlinedButton
import com.example.ui.components.ObsidianSurfaceCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VelvetPrimaryButton
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.viewmodel.ConnectionActionState
import com.google.firebase.auth.FirebaseUser
import java.text.DateFormat

@Composable
fun GeminiSettingsScreen(
    user: FirebaseUser,
    aiSettings: UserAiSettings,
    selectedModelId: String,
    actionState: ConnectionActionState,
    onBack: () -> Unit,
    onReplaceKey: () -> Unit,
    onTestConnection: () -> Unit,
    onDisconnectGemini: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showDisconnectDialog by remember { mutableStateOf(false) }

    val status = aiSettings.connectionStatus
    val isConnected = aiSettings.connected && status == GeminiConnectionStatus.CONNECTED

    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(stringResource(R.string.settings_disconnect_confirm_title)) },
            text = { Text(stringResource(R.string.settings_disconnect_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisconnectDialog = false
                        onDisconnectGemini()
                    },
                    modifier = Modifier.testTag("confirm_disconnect_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_disconnect),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text(
                        text = stringResource(R.string.settings_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Account Section
                ObsidianSurfaceCard(contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = stringResource(R.string.settings_account_section).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val photoUrl = user.photoUrl?.toString()
                        if (!photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = user.displayName ?: "Account photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = user.displayName ?: "Storyteller",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = user.email.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Gemini Connection Section
                ObsidianSurfaceCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_connection_section).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        when {
                            isConnected -> StatusPill(
                                label = stringResource(R.string.settings_status_connected),
                                containerColor = StatusSuccessContainer,
                                contentColor = StatusSuccess,
                                icon = Icons.Outlined.CheckCircle
                            )
                            status == GeminiConnectionStatus.INVALID_OR_REVOKED -> StatusPill(
                                label = stringResource(R.string.settings_status_invalid),
                                containerColor = StatusErrorContainer,
                                contentColor = StatusError,
                                icon = Icons.Outlined.ErrorOutline
                            )
                            actionState.backendMissing -> StatusPill(
                                label = stringResource(R.string.settings_status_backend_pending),
                                containerColor = StatusWarningContainer,
                                contentColor = StatusWarning,
                                icon = Icons.Outlined.CloudOff
                            )
                            else -> StatusPill(
                                label = stringResource(R.string.settings_status_disconnected),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (isConnected && !aiSettings.keyLast4.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.settings_key_ending, aiSettings.keyLast4),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        aiSettings.lastValidatedAt?.toDate()?.let { date ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.settings_last_validated,
                                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (actionState.backendMissing) {
                        Text(
                            text = stringResource(R.string.settings_no_backend_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StatusWarning
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.home_ai_locked_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = actionState.feedbackMessage != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            shape = MaterialTheme.shapes.small,
                            color = if (actionState.feedbackIsError) StatusErrorContainer else StatusSuccessContainer,
                            border = BorderStroke(
                                1.dp,
                                (if (actionState.feedbackIsError) StatusError else StatusSuccess).copy(alpha = 0.45f)
                            )
                        ) {
                            Text(
                                text = actionState.feedbackMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (actionState.feedbackIsError) StatusError else StatusSuccess,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    VelvetPrimaryButton(
                        text = stringResource(R.string.settings_replace_key),
                        leadingIcon = Icons.Outlined.Key,
                        onClick = onReplaceKey,
                        modifier = Modifier.testTag("settings_replace_key_button")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ObsidianOutlinedButton(
                        text = if (actionState.isTesting) "Testing connection…" else stringResource(R.string.settings_test_connection),
                        leadingIcon = Icons.Outlined.Refresh,
                        enabled = !actionState.isTesting && !actionState.isDisconnecting,
                        onClick = onTestConnection,
                        modifier = Modifier.testTag("settings_test_connection_button")
                    )

                    if (isConnected) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ObsidianOutlinedButton(
                            text = if (actionState.isDisconnecting) "Disconnecting…" else stringResource(R.string.settings_disconnect),
                            leadingIcon = Icons.Outlined.LinkOff,
                            enabled = !actionState.isDisconnecting && !actionState.isTesting,
                            contentColor = MaterialTheme.colorScheme.error,
                            onClick = { showDisconnectDialog = true },
                            modifier = Modifier.testTag("settings_disconnect_button")
                        )
                    }
                }

                // Model selection section
                ObsidianSurfaceCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_model_section).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        if (actionState.isSavingModel) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    AppConfig.SUPPORTED_MODELS.forEachIndexed { index, model ->
                        val selected = selectedModelId == model.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectModel(model.id) }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("model_option_${model.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectModel(model.id) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = MaterialTheme.colorScheme.primary,
                                    unselectedColor = MaterialTheme.colorScheme.outline
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = model.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (model.recommended) {
                                        Text(
                                            text = "RECOMMENDED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                Text(
                                    text = model.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index != AppConfig.SUPPORTED_MODELS.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }

                // Sign out button
                ObsidianOutlinedButton(
                    text = stringResource(R.string.settings_sign_out),
                    leadingIcon = Icons.AutoMirrored.Outlined.Logout,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = onSignOut,
                    modifier = Modifier.testTag("settings_sign_out_button")
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
