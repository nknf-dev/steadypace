package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ai.ByokAiConfig
import com.example.data.ai.ByokEndpointValidation
import com.example.data.ai.ByokEndpointValidator
import com.example.data.ai.ByokProvider
import com.example.domain.LocalAppStrings
import com.example.ui.ByokTestUiState

/**
 * 100% FOSS opt-in BYOK (Bring Your Own Key) configuration card.
 * Disabled by default; supports Gemini REST API, OpenAI-compatible APIs, and local Ollama.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ByokAiSettingsCard(
    config: ByokAiConfig,
    testState: ByokTestUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectProvider: (ByokProvider) -> Unit,
    onUpdateEndpoint: (String) -> Unit,
    onUpdateModel: (String) -> Unit,
    onUpdateApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestConnection: () -> Unit,
    onAcceptCloudConsent: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    var showApiKey by remember { mutableStateOf(false) }
    var pendingCloudConsentAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val endpointValidation = remember(config.endpointUrl) {
        ByokEndpointValidator.validate(config.endpointUrl)
    }

    fun isNonLoopbackUrl(url: String): Boolean {
        val check = ByokEndpointValidator.validate(url)
        return check is ByokEndpointValidation.Valid && !check.isLoopback
    }

    fun requestCloudConsentOrRun(providerLabel: String, action: () -> Unit) {
        if (config.cloudConsentAccepted) {
            action()
        } else {
            pendingCloudConsentAction = providerLabel to action
        }
    }

    pendingCloudConsentAction?.let { (providerLabel, action) ->
        AlertDialog(
            onDismissRequest = { pendingCloudConsentAction = null },
            modifier = Modifier.testTag("byok_cloud_consent_dialog"),
            title = {
                Text(
                    text = s.byokCloudConsentTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = s.byokCloudConsentBody(providerLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCloudConsentAction = null },
                    modifier = Modifier.testTag("byok_cloud_consent_cancel")
                ) {
                    Text(s.cancel)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAcceptCloudConsent()
                        pendingCloudConsentAction = null
                        action()
                    },
                    modifier = Modifier.testTag("byok_cloud_consent_confirm")
                ) {
                    Text(s.byokCloudConsentAccept)
                }
            }
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_byok_ai_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = s.byokCardTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = s.byokCardSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled && isNonLoopbackUrl(config.endpointUrl) && !config.cloudConsentAccepted) {
                            requestCloudConsentOrRun(config.provider.label(s.lang)) {
                                onToggleEnabled(true)
                            }
                        } else {
                            onToggleEnabled(wantEnabled)
                        }
                    },
                    modifier = Modifier.testTag("byok_enable_switch")
                )
            }

            Text(
                text = if (!config.enabled) s.byokDescDisabled else s.byokDescEnabled,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (config.enabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Text(
                    text = s.byokProviderLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ByokProvider.entries.forEach { provider ->
                        FilterChip(
                            selected = config.provider == provider,
                            onClick = {
                                if (isNonLoopbackUrl(provider.defaultEndpointUrl) && !config.cloudConsentAccepted) {
                                    requestCloudConsentOrRun(provider.label(s.lang)) {
                                        onSelectProvider(provider)
                                    }
                                } else {
                                    onSelectProvider(provider)
                                }
                            },
                            label = { Text(provider.label(s.lang)) },
                            modifier = Modifier.testTag("byok_provider_${provider.id}")
                        )
                    }
                }

                OutlinedTextField(
                    value = config.endpointUrl,
                    onValueChange = { nextUrl ->
                        if (isNonLoopbackUrl(nextUrl) && !isNonLoopbackUrl(config.endpointUrl) && !config.cloudConsentAccepted) {
                            requestCloudConsentOrRun(nextUrl.trim()) {
                                onUpdateEndpoint(nextUrl)
                            }
                        } else {
                            onUpdateEndpoint(nextUrl)
                        }
                    },
                    label = { Text(s.byokEndpointLabel) },
                    singleLine = true,
                    isError = endpointValidation is ByokEndpointValidation.Invalid,
                    supportingText = {
                        when (endpointValidation) {
                            is ByokEndpointValidation.Invalid -> {
                                Text(
                                    text = endpointValidation.message(s.lang),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            is ByokEndpointValidation.Valid -> {
                                Text(
                                    text = if (endpointValidation.isLoopback) {
                                        s.byokEndpointLoopbackHint
                                    } else {
                                        s.byokEndpointCloudHint
                                    }
                                )
                            }
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byok_endpoint_input")
                )

                OutlinedTextField(
                    value = config.modelName,
                    onValueChange = onUpdateModel,
                    label = { Text(s.byokModelLabel) },
                    placeholder = { Text(config.provider.defaultModel) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byok_model_input")
                )

                OutlinedTextField(
                    value = config.apiKey,
                    onValueChange = onUpdateApiKey,
                    label = {
                        Text(
                            if (config.provider.requiresApiKey) {
                                s.byokApiKeyRequiredLabel
                            } else {
                                s.byokApiKeyOptionalLabel
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = { showApiKey = !showApiKey },
                            modifier = Modifier.testTag("byok_toggle_key_visibility")
                        ) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = s.byokToggleVisibilityCd
                            )
                        }
                    },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byok_api_key_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTestConnection,
                        enabled = testState !is ByokTestUiState.Testing && endpointValidation is ByokEndpointValidation.Valid,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("byok_test_connection_button")
                    ) {
                        if (testState is ByokTestUiState.Testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(s.byokTestingBtn, maxLines = 1, softWrap = false)
                        } else {
                            Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.byokTestConnectionBtn, maxLines = 1, softWrap = false)
                        }
                    }

                    if (config.apiKey.isNotBlank()) {
                        OutlinedButton(
                            onClick = onClearApiKey,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("byok_clear_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = s.byokClearKeyCd,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                when (testState) {
                    is ByokTestUiState.Success -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = testState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    is ByokTestUiState.Error -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = testState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}
