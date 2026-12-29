package com.example.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.ByokAiConfig
import com.example.data.ai.ByokProvider
import com.example.data.health.HealthConnectSyncState
import com.example.data.local.ExportedFileResult
import com.example.data.local.ImportedBackupPayload
import com.example.data.local.LocalExportManager
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings
import com.example.domain.ThemeMode
import com.example.domain.label
import com.example.notifications.NotificationPreferences
import com.example.ui.ByokTestUiState
import com.example.ui.EquilibreUiState
import com.example.ui.components.ByokAiSettingsCard
import com.example.ui.components.NotificationSettingsCard
import com.example.ui.components.SamsungHealthCard

/**
 * Technical Settings screen (gear icon):
 * - Strictly FR / EN language switcher (preserving English title SteadyPace: Gentle Weight & Meal Coach)
 * - Appearance (System / Light / Dark)
 * - Samsung Health / Health Connect (connect, sync, 7/30-day manual backfill, pause)
 * - Local Data & Export (JSON / CSV + reinforced 2-step Delete confirmation)
 * - SteadyPace Medical Notice
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    uiState: EquilibreUiState,
    healthConnectState: HealthConnectSyncState,
    lastExportResult: ExportedFileResult?,
    onBack: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAppLanguage: (AppLanguage) -> Unit,
    onRequestSamsungHealthConnect: () -> Unit,
    onSyncSamsungHealthNow: () -> Unit,
    onBackfillSamsungHealth: (Int) -> Unit,
    onDisconnectSamsungHealth: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onClearExportResult: () -> Unit,
    onDeleteAllLocalData: () -> Unit,
    notificationPrefs: NotificationPreferences = NotificationPreferences(),
    hasNotificationPermission: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    onUpdateNotificationPrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit = {},
    onToggleHealthConnectWriteMeals: (Boolean) -> Unit = {},
    onToggleHealthConnectBackgroundSync: (Boolean) -> Unit = {},
    onRequestExtendedHealthConnectHistory: () -> Unit = {},
    onExportJsonToUri: (Uri) -> Unit = {},
    onExportCsvToUri: (Uri) -> Unit = {},
    onPreviewImportBackupUri: (Uri) -> Unit = {},
    pendingImportPreview: ImportedBackupPayload? = null,
    onConfirmImportBackup: (Boolean) -> Unit = {},
    onDismissImportPreview: () -> Unit = {},
    byokConfig: ByokAiConfig = ByokAiConfig(),
    byokTestState: ByokTestUiState = ByokTestUiState.Idle,
    onToggleByokEnabled: (Boolean) -> Unit = {},
    onSelectByokProvider: (ByokProvider) -> Unit = {},
    onUpdateByokEndpoint: (String) -> Unit = {},
    onUpdateByokModel: (String) -> Unit = {},
    onUpdateByokApiKey: (String) -> Unit = {},
    onClearByokApiKey: () -> Unit = {},
    onTestByokConnection: () -> Unit = {},
    onAcceptByokCloudConsent: () -> Unit = {}
) {
    val profile = uiState.profile ?: return
    val s = LocalAppStrings.current
    val context = LocalContext.current
    // 0 = closed, 1 = backup reminder step, 2 = keyword confirmation step
    var deleteStep by remember { mutableIntStateOf(0) }
    var deleteConfirmInput by remember { mutableStateOf("") }

    val safCreateJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJsonToUri(uri)
    }

    val safCreateCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportCsvToUri(uri)
    }

    val safOpenBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPreviewImportBackupUri(uri)
    }

    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header with Back Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.back)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.technicalSettingsTitle, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = s.technicalSettingsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 1. Language Selector Card (FR / EN ONLY)
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.languageCardTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppLanguage.entries.forEachIndexed { idx, langOption ->
                            SegmentedButton(
                                selected = profile.appLanguage == langOption,
                                onClick = { onSetAppLanguage(langOption) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = AppLanguage.entries.size
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("lang_chip_${langOption.code}")
                            ) {
                                Text(
                                    text = langOption.nativeLabel,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = s.languageCardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Appearance Card (System / Light / Dark)
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.appearanceCardTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = profile.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label(s.lang)) },
                                modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // 3. Notifications & Gentle Reminders (opt-in only)
        item {
            NotificationSettingsCard(
                prefs = notificationPrefs,
                hasPermission = hasNotificationPermission,
                neutralMode = profile.neutralWellnessMode,
                onRequestPermission = onRequestNotificationPermission,
                onUpdatePreferences = onUpdateNotificationPrefs
            )
        }

        // 4. Samsung Health (Health Connect) Technical Card
        item {
            SamsungHealthCard(
                state = healthConnectState,
                onRequestConnect = onRequestSamsungHealthConnect,
                onSyncNow = onSyncSamsungHealthNow,
                onBackfillDays = onBackfillSamsungHealth,
                onDisconnect = onDisconnectSamsungHealth,
                neutralMode = profile.neutralWellnessMode,
                onToggleWriteMeals = onToggleHealthConnectWriteMeals,
                onToggleBackgroundSync = onToggleHealthConnectBackgroundSync,
                onRequestExtendedHistory = onRequestExtendedHealthConnectHistory,
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }

        // 5. Optional FOSS BYOK AI Assistant Card (disabled by default)
        item {
            ByokAiSettingsCard(
                config = byokConfig,
                testState = byokTestState,
                onToggleEnabled = onToggleByokEnabled,
                onSelectProvider = onSelectByokProvider,
                onUpdateEndpoint = onUpdateByokEndpoint,
                onUpdateModel = onUpdateByokModel,
                onUpdateApiKey = onUpdateByokApiKey,
                onClearApiKey = onClearByokApiKey,
                onTestConnection = onTestByokConnection,
                onAcceptCloudConsent = onAcceptByokCloudConsent,
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }

        // 6. Local Data & Export Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.dataExportCardTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = s.dataSummaryLine(uiState.allMeals.size, uiState.weights.size, uiState.dailyLogs.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    safCreateJsonLauncher.launch(LocalExportManager.buildDefaultExportFileName(asCsv = false))
                                }.onFailure { onExportJson() }
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_json_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("JSON", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    safCreateCsvLauncher.launch(LocalExportManager.buildDefaultExportFileName(asCsv = true))
                                }.onFailure { onExportCsv() }
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CSV", maxLines = 1, softWrap = false)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                safOpenBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_json_backup_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = s.importJsonSafBtn,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            deleteConfirmInput = ""
                            deleteStep = 1
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_all_data_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.deleteAllDataBtn)
                    }
                }
            }
        }

        // 7. Dedicated "Sources & limitations" Card (EBM transparency, zero fabricated DOIs)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .testTag("settings_sources_limits_card"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = s.sourcesLimitsTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = s.sourcesReferencesHeading,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = s.sourcesReferencesBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Text(
                        text = s.sourcesLimitationsHeading,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = s.sourcesLimitationsBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 8. Medical Notice (SteadyPace: Gentle Weight & Meal Coach)
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(
                            text = s.medicalNoticeTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = s.medicalNoticeBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }

    lastExportResult?.let { exported ->
        AlertDialog(
            onDismissRequest = onClearExportResult,
            title = { Text(s.exportReadyTitle(exported.fileName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = s.exportCacheNote,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = exported.previewContent.take(700) + if (exported.previewContent.length > 700) "\n..." else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = exported.mimeType
                            putExtra(Intent.EXTRA_STREAM, exported.uri)
                            putExtra(Intent.EXTRA_SUBJECT, s.exportShareSubject(exported.fileName))
                            clipData = ClipData.newRawUri(exported.fileName, exported.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(shareIntent, s.exportShareChooser).apply {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(chooser) }
                    }
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.share)
                }
            },
            dismissButton = {
                TextButton(onClick = onClearExportResult) { Text(s.close) }
            }
        )
    }

    // Reinforced 2-step deletion flow
    if (deleteStep == 1) {
        AlertDialog(
            onDismissRequest = { deleteStep = 0 },
            title = { Text(s.deleteStep1Title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(s.deleteStep1Body, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = {
                            deleteStep = 0
                            onExportJson()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_step1_export_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.deleteStep1ExportFirstBtn)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { deleteStep = 2 },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("delete_step1_continue_btn")
                ) {
                    Text(s.deleteStep1ContinueBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteStep = 0 }) { Text(s.cancel) }
            }
        )
    }

    if (deleteStep == 2) {
        val keywordMatches = deleteConfirmInput.trim().equals(s.deleteConfirmKeyword, ignoreCase = true)
        AlertDialog(
            onDismissRequest = { deleteStep = 0 },
            title = { Text(s.deleteStep2Title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.deleteStep2Body, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = deleteConfirmInput,
                        onValueChange = { deleteConfirmInput = it },
                        label = { Text(s.deleteStep2InputLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("delete_confirm_keyword_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteStep = 0
                        onDeleteAllLocalData()
                        onBack()
                    },
                    enabled = keywordMatches,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("delete_step2_confirm_btn")
                ) {
                    Text(s.deleteStep2ConfirmBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteStep = 0 }) { Text(s.cancel) }
            }
        )
    }

    pendingImportPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = onDismissImportPreview,
            title = {
                Text(s.restoreBackupTitle)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = s.restoreBackupSummary(
                            preview.meals.size,
                            preview.weights.size,
                            preview.dailyLogs.size
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = s.restoreBackupHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmImportBackup(false) },
                    modifier = Modifier.testTag("confirm_import_merge_button")
                ) {
                    Text(s.restoreMergeBtn)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onDismissImportPreview) { Text(s.cancel) }
                    TextButton(
                        onClick = { onConfirmImportBackup(true) },
                        modifier = Modifier.testTag("confirm_import_replace_button")
                    ) {
                        Text(
                            text = s.restoreReplaceBtn,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        )
    }
}
