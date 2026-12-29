package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.health.HealthConnectAvailability
import com.example.data.health.HealthConnectManager
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings
import com.example.domain.OFFICIAL_APP_TITLE
import com.example.domain.ThemeMode
import com.example.domain.stringsFor
import com.example.notifications.NotificationDestination
import com.example.notifications.NotificationType
import com.example.notifications.SteadyPaceNotificationManager
import com.example.ui.EquilibreViewModel
import com.example.ui.MealShortcutAction
import com.example.ui.currentEpochDay
import com.example.ui.screens.CoachScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GoalsProfileScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RepasScreen
import com.example.ui.screens.SuiviScreen
import com.example.ui.theme.EquilibreTheme

class MainActivity : ComponentActivity() {
    private val showHealthConnectRationale = mutableStateOf(false)
    private val pendingDeepLink = mutableStateOf<Pair<NotificationDestination, NotificationType?>?>(null)
    private val pendingSharedText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        showHealthConnectRationale.value = isHealthConnectRationaleIntent(intent)
        parseNotificationDeepLink(intent, applicationContext)?.let { pendingDeepLink.value = it }
        parseSharedRecipeOrMealText(intent)?.let { pendingSharedText.value = it }

        enableEdgeToEdge()
        setContent {
            EquilibreAppRoot(
                showHealthConnectRationale = showHealthConnectRationale.value,
                onDismissHealthConnectRationale = { showHealthConnectRationale.value = false },
                pendingDeepLink = pendingDeepLink.value,
                onConsumeDeepLink = { pendingDeepLink.value = null },
                pendingSharedText = pendingSharedText.value,
                onConsumeSharedText = { pendingSharedText.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isHealthConnectRationaleIntent(intent)) {
            showHealthConnectRationale.value = true
        }
        parseNotificationDeepLink(intent, applicationContext)?.let { pendingDeepLink.value = it }
        parseSharedRecipeOrMealText(intent)?.let { pendingSharedText.value = it }
    }

    companion object {
        internal const val MAX_SHARED_TEXT_CHARS = 2000

        internal fun isHealthConnectRationaleIntent(intent: Intent?): Boolean {
            val action = intent?.action ?: return false
            return action == "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" ||
                action == "android.intent.action.VIEW_PERMISSION_USAGE"
        }

        internal fun parseNotificationDeepLink(
            intent: Intent?,
            context: Context? = null
        ): Pair<NotificationDestination, NotificationType?>? {
            if (intent == null) return null
            val isTrustedInternal = context != null &&
                SteadyPaceNotificationManager.isTrustedInternalNotificationIntent(context, intent)
            if (isTrustedInternal) {
                val destFromExtra = NotificationDestination.fromRawString(
                    intent.getStringExtra(SteadyPaceNotificationManager.EXTRA_NOTIFICATION_DESTINATION)
                )
                val dest = destFromExtra ?: NotificationDestination.fromUri(intent.data) ?: return null
                val typeName = intent.getStringExtra(SteadyPaceNotificationManager.EXTRA_NOTIFICATION_TYPE)
                val type = NotificationType.entries.firstOrNull { it.name.equals(typeName, ignoreCase = true) }
                return dest to type
            }

            // Untrusted/external ACTION_VIEW intents (shortcuts, widget, third-party links):
            // ignore internal extras completely so external callers cannot spoof notification telemetry or internal routing.
            if (intent.action != Intent.ACTION_VIEW) return null
            val destFromUri = NotificationDestination.fromUri(intent.data) ?: return null
            return destFromUri to null
        }

        internal fun parseSharedRecipeOrMealText(intent: Intent?): String? {
            if (intent == null || intent.action != Intent.ACTION_SEND) return null
            val mimeType = intent.type.orEmpty()
            if (!mimeType.startsWith("text/", ignoreCase = true)) return null
            val subject = sanitizeSharedText(intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty())
            val text = sanitizeSharedText(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
            val combined = when {
                subject.isNotBlank() && text.isNotBlank() && !text.contains(subject, ignoreCase = true) -> "$subject — $text"
                text.isNotBlank() -> text
                subject.isNotBlank() -> subject
                else -> return null
            }
            return combined.take(MAX_SHARED_TEXT_CHARS)
        }

        private fun sanitizeSharedText(raw: String): String {
            if (raw.isEmpty()) return ""
            val cleaned = buildString(raw.length.coerceAtMost(MAX_SHARED_TEXT_CHARS + 64)) {
                for (ch in raw) {
                    if (ch == '\n' || ch == '\t' || (ch.code >= 0x20 && ch.code != 0x7F)) {
                        append(ch)
                    }
                    if (length >= MAX_SHARED_TEXT_CHARS + 64) break
                }
            }
            return cleaned.trim()
        }
    }
}

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private enum class OverlayScreen {
    NONE,
    TECHNICAL_SETTINGS,
    GOALS_PROFILE
}

@Composable
private fun EquilibreAppRoot(
    showHealthConnectRationale: Boolean = false,
    onDismissHealthConnectRationale: () -> Unit = {},
    pendingDeepLink: Pair<NotificationDestination, NotificationType?>? = null,
    onConsumeDeepLink: () -> Unit = {},
    pendingSharedText: String? = null,
    onConsumeSharedText: () -> Unit = {},
    viewModel: EquilibreViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val mealParseState by viewModel.mealParseState.collectAsStateWithLifecycle()
    val pendingMealDraftText by viewModel.pendingMealDraftText.collectAsStateWithLifecycle()
    val onlineFoodState by viewModel.onlineFoodState.collectAsStateWithLifecycle()
    val autocompleteSuggestions by viewModel.autocompleteSuggestions.collectAsStateWithLifecycle()
    val isAutocompleteLoading by viewModel.isAutocompleteLoading.collectAsStateWithLifecycle()
    val pendingBarcodeProduct by viewModel.pendingBarcodeProduct.collectAsStateWithLifecycle()
    val barcodeLookupState by viewModel.barcodeLookupState.collectAsStateWithLifecycle()
    val recentCachedBarcodeProducts by viewModel.recentCachedBarcodeProducts.collectAsStateWithLifecycle()
    val pendingCoachPrompt by viewModel.pendingCoachPrompt.collectAsStateWithLifecycle()
    val pendingMealShortcutAction by viewModel.pendingMealShortcutAction.collectAsStateWithLifecycle()
    val pendingImportPreview by viewModel.pendingImportPreview.collectAsStateWithLifecycle()
    val healthConnectState by viewModel.healthConnectState.collectAsStateWithLifecycle()
    val coachState by viewModel.coachState.collectAsStateWithLifecycle()
    val exportResult by viewModel.lastExportResult.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val inAppNotificationState by viewModel.inAppNotificationState.collectAsStateWithLifecycle()
    val byokConfig by viewModel.byokConfig.collectAsStateWithLifecycle()
    val byokTestState by viewModel.byokTestState.collectAsStateWithLifecycle()
    val offlineFoodSearchOnly by viewModel.offlineFoodSearchOnly.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(SteadyPaceNotificationManager.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || SteadyPaceNotificationManager.hasNotificationPermission(context)
        viewModel.onNotificationPermissionResult(hasNotificationPermission)
    }

    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = true
            viewModel.onNotificationPermissionResult(true)
        }
    }

    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { grantedPermissions ->
        viewModel.onHealthConnectPermissionsResult(grantedPermissions)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = SteadyPaceNotificationManager.hasNotificationPermission(context)
                viewModel.refreshHealthConnectStatus(autoSyncIfEnabled = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Never re-open Health Connect permission consent screen if permissions are already granted
    val requestSamsungHealthConnect: () -> Unit = {
        viewModel.requestOrSyncSamsungHealth {
            healthConnectPermissionLauncher.launch(HealthConnectManager.READ_PERMISSIONS)
        }
    }

    val darkTheme = when (uiState.profile?.themeMode ?: ThemeMode.DARK) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val activeLang = uiState.profile?.appLanguage ?: AppLanguage.EN
    val activeStrings = remember(context, activeLang) { stringsFor(activeLang, context) }

    CompositionLocalProvider(LocalAppStrings provides activeStrings) {
        EquilibreTheme(darkTheme = darkTheme) {
            if (showHealthConnectRationale) {
                HealthConnectRationaleDialog(
                    onOpenSettings = {
                        runCatching {
                            context.startActivity(HealthConnectManager.buildOpenHealthConnectSettingsIntent())
                        }
                        onDismissHealthConnectRationale()
                    },
                    onDismiss = onDismissHealthConnectRationale
                )
            }
            if (!uiState.isReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@EquilibreTheme
            }

            val profile = uiState.profile
            if (profile == null || !profile.onboardingCompleted) {
                OnboardingScreen(
                    healthConnectState = healthConnectState,
                    onRequestSamsungHealthConnect = requestSamsungHealthConnect,
                    onComplete = { viewModel.completeOnboarding(it) }
                )
                return@EquilibreTheme
            }

            val s = LocalAppStrings.current
            val navTabs = remember(s.lang) {
                listOf(
                    NavTabItem(s.tabHome, Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
                    NavTabItem(s.tabMeals, Icons.Rounded.Restaurant, Icons.Outlined.Restaurant, "nav_tab_meals"),
                    NavTabItem(s.tabTracking, Icons.Rounded.MonitorHeart, Icons.Outlined.MonitorHeart, "nav_tab_tracking"),
                    NavTabItem(s.tabCoach, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_tab_coach")
                )
            }

            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var overlayScreen by rememberSaveable { mutableStateOf(OverlayScreen.NONE) }
            val isOverlayOpen = overlayScreen != OverlayScreen.NONE
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(pendingDeepLink) {
                val link = pendingDeepLink ?: return@LaunchedEffect
                val (destination, type) = link
                viewModel.recordNotificationOpened(type)
                when (destination) {
                    NotificationDestination.HOME,
                    NotificationDestination.HOME_HYDRATION,
                    NotificationDestination.HOME_IF_THEN -> {
                        overlayScreen = OverlayScreen.NONE
                        selectedTab = 0
                    }
                    NotificationDestination.MEALS_OFFLINE_DRAFTS -> {
                        overlayScreen = OverlayScreen.NONE
                        selectedTab = 1
                    }
                    NotificationDestination.MEALS_SCAN -> {
                        overlayScreen = OverlayScreen.NONE
                        selectedTab = 1
                        viewModel.queueMealShortcutAction(MealShortcutAction.OPEN_SCAN)
                    }
                    NotificationDestination.MEALS_QUICK_ADD -> {
                        overlayScreen = OverlayScreen.NONE
                        selectedTab = 1
                        viewModel.queueMealShortcutAction(MealShortcutAction.OPEN_QUICK_MANUAL)
                    }
                    NotificationDestination.GOALS_PROFILE -> {
                        overlayScreen = OverlayScreen.GOALS_PROFILE
                    }
                    NotificationDestination.COACH -> {
                        overlayScreen = OverlayScreen.NONE
                        selectedTab = 3
                    }
                    NotificationDestination.SETTINGS_HEALTH_CONNECT,
                    NotificationDestination.SETTINGS_EXPORT -> {
                        overlayScreen = OverlayScreen.TECHNICAL_SETTINGS
                    }
                }
                onConsumeDeepLink()
            }

            LaunchedEffect(pendingSharedText) {
                val shared = pendingSharedText ?: return@LaunchedEffect
                viewModel.queueSharedTextForCoach(shared)
                overlayScreen = OverlayScreen.NONE
                selectedTab = 3
                onConsumeSharedText()
            }

            LaunchedEffect(statusBanner) {
                statusBanner?.let { msg ->
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearStatusBanner()
                }
            }

            BackHandler(enabled = selectedTab != 0 && !isOverlayOpen) {
                selectedTab = 0
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useNavigationRail && !isOverlayOpen) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                navTabs.forEachIndexed { idx, tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavigationRail && !isOverlayOpen) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                navTabs.forEachIndexed { idx, tab ->
                                    NavigationRailItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (overlayScreen) {
                                OverlayScreen.TECHNICAL_SETTINGS -> {
                                    ProfileScreen(
                                        uiState = uiState,
                                        healthConnectState = healthConnectState,
                                        lastExportResult = exportResult,
                                        onBack = { overlayScreen = OverlayScreen.NONE },
                                        onSetThemeMode = { viewModel.setThemeMode(it) },
                                        onSetAppLanguage = { viewModel.setAppLanguage(it) },
                                        onRequestSamsungHealthConnect = requestSamsungHealthConnect,
                                        onSyncSamsungHealthNow = { viewModel.syncSamsungHealthNow(silent = false) },
                                        onBackfillSamsungHealth = { days ->
                                            viewModel.syncSamsungHealthNow(silent = false, backfillDays = days)
                                        },
                                        onDisconnectSamsungHealth = { viewModel.disconnectHealthConnect() },
                                        onExportJson = { viewModel.exportData(asCsv = false) },
                                        onExportCsv = { viewModel.exportData(asCsv = true) },
                                        onClearExportResult = { viewModel.clearExportResult() },
                                        onDeleteAllLocalData = { viewModel.deleteAllLocalData() },
                                        notificationPrefs = notificationPrefs,
                                        hasNotificationPermission = hasNotificationPermission,
                                        onRequestNotificationPermission = requestNotificationPermission,
                                        onUpdateNotificationPrefs = { viewModel.updateNotificationPreferences(it) },
                                        onToggleHealthConnectWriteMeals = { enabled ->
                                            viewModel.toggleHealthConnectWriteMeals(enabled) { perms ->
                                                healthConnectPermissionLauncher.launch(perms)
                                            }
                                        },
                                        onToggleHealthConnectBackgroundSync = { enabled ->
                                            viewModel.toggleHealthConnectBackgroundSync(enabled) { perms ->
                                                healthConnectPermissionLauncher.launch(perms)
                                            }
                                        },
                                        onRequestExtendedHealthConnectHistory = {
                                            viewModel.requestExtendedHealthConnectHistory { perms ->
                                                healthConnectPermissionLauncher.launch(perms)
                                            }
                                        },
                                        onExportJsonToUri = { uri -> viewModel.exportDataToUri(uri, asCsv = false) },
                                        onExportCsvToUri = { uri -> viewModel.exportDataToUri(uri, asCsv = true) },
                                        onPreviewImportBackupUri = { uri -> viewModel.previewBackupFromUri(uri) },
                                        pendingImportPreview = pendingImportPreview,
                                        onConfirmImportBackup = { replace -> viewModel.confirmImportBackup(replace) },
                                        onDismissImportPreview = { viewModel.dismissImportPreview() },
                                        byokConfig = byokConfig,
                                        byokTestState = byokTestState,
                                        onToggleByokEnabled = { enabled ->
                                            viewModel.updateByokConfig { it.copy(enabled = enabled) }
                                        },
                                        onSelectByokProvider = { provider -> viewModel.selectByokProvider(provider) },
                                        onUpdateByokEndpoint = { url ->
                                            viewModel.updateByokConfig { it.copy(endpointUrl = url) }
                                        },
                                        onUpdateByokModel = { model ->
                                            viewModel.updateByokConfig { it.copy(modelName = model) }
                                        },
                                        onUpdateByokApiKey = { key ->
                                            viewModel.updateByokConfig { it.copy(apiKey = key) }
                                        },
                                        onClearByokApiKey = { viewModel.clearByokApiKey() },
                                        onTestByokConnection = { viewModel.testByokConnection() },
                                        onAcceptByokCloudConsent = { viewModel.acceptByokCloudConsent() }
                                    )
                                }
                                OverlayScreen.GOALS_PROFILE -> {
                                    GoalsProfileScreen(
                                        uiState = uiState,
                                        onBack = { overlayScreen = OverlayScreen.NONE },
                                        onUpdateDeficitSlider = { viewModel.updateDeficitSlider(it) },
                                        onUpdateActivitySliders = { lvl, sessions ->
                                            viewModel.updateActivitySliders(lvl, sessions)
                                        },
                                        onUpdateProfile = { viewModel.updateProfile(it) },
                                        onSetShowMenstrualCycle = { viewModel.setShowMenstrualCycleContext(it) }
                                    )
                                }
                                OverlayScreen.NONE -> {
                                    when (selectedTab) {
                                        0 -> DashboardScreen(
                                            uiState = uiState,
                                            healthConnectState = healthConnectState,
                                            onQuickAddWater = {
                                                viewModel.addWaterDelta(250, epochDay = currentEpochDay())
                                            },
                                            onToggleChecklistHabit = { item ->
                                                viewModel.toggleChecklistHabit(item)
                                            },
                                            onSelectTrendWindow = { viewModel.setTrendWindow(it) },
                                            onOpenSettings = { overlayScreen = OverlayScreen.TECHNICAL_SETTINGS },
                                            onOpenGoalsProfile = { overlayScreen = OverlayScreen.GOALS_PROFILE },
                                            onUpdateIfThenRule = { viewModel.updateIfThenRule(it) },
                                            onRefreshSamsungHealth = { viewModel.syncSamsungHealthNow(silent = false) },
                                            inAppNotificationState = inAppNotificationState,
                                            onSnoozeAdaptiveBanner = { viewModel.snoozeAdaptiveRecalibrationBanner() },
                                            onSnoozeBackupBanner = { viewModel.snoozeLocalBackupReminder() }
                                        )
                                        1 -> RepasScreen(
                                            uiState = uiState,
                                            mealParseState = mealParseState,
                                            onlineFoodState = onlineFoodState,
                                            autocompleteSuggestions = autocompleteSuggestions,
                                            isAutocompleteLoading = isAutocompleteLoading,
                                            pendingMealDraftText = pendingMealDraftText,
                                            onConsumePendingMealDraft = { viewModel.consumePendingMealDraft() },
                                            onChangeDate = { viewModel.selectDateOffset(it) },
                                            onSelectEpochDay = { viewModel.selectEpochDay(it) },
                                            onAddMeal = { meal, draftId -> viewModel.addMeal(meal, draftId) },
                                            onDuplicateMeal = { viewModel.duplicateMeal(it) },
                                            onDeleteMeal = { viewModel.deleteMeal(it) },
                                            onEstimateMealWithGemini = { desc, uri, type ->
                                                viewModel.estimateMealWithGemini(desc, uri, type)
                                            },
                                            onSaveOfflineMealDraft = { prompt, uri, type, reason ->
                                                viewModel.saveOfflineMealDraft(prompt, uri, type, reason)
                                            },
                                            onRetryOfflineDraft = { viewModel.retryOfflineMealDraft(it) },
                                            onDeleteOfflineDraft = { viewModel.deleteOfflineMealDraft(it) },
                                            onDismissMealParse = { viewModel.dismissMealParse() },
                                            onRequestAutocomplete = { viewModel.fetchFoodAutocomplete(it) },
                                            onDismissAutocomplete = { viewModel.dismissAutocomplete() },
                                            onSearchOpenFoodFacts = { viewModel.searchOpenFoodFacts(it) },
                                            onClearOnlineFoodSearch = { viewModel.clearOnlineFoodSearch() },
                                            pendingBarcodeProduct = pendingBarcodeProduct,
                                            onConsumePendingBarcodeProduct = { viewModel.consumePendingBarcodeProduct() },
                                            onLookupBarcode = { viewModel.lookupBarcode(it) },
                                            barcodeLookupState = barcodeLookupState,
                                            recentCachedBarcodeProducts = recentCachedBarcodeProducts,
                                            onDismissBarcodeLookupState = { viewModel.dismissBarcodeLookupState() },
                                            onSaveLocalBarcodeProduct = { viewModel.saveLocalBarcodeProduct(it) },
                                            pendingMealShortcutAction = pendingMealShortcutAction,
                                            onConsumePendingMealShortcutAction = { viewModel.consumePendingMealShortcutAction() },
                                            byokEnabled = byokConfig.isReadyForNetworkCalls,
                                            onOpenByokSettings = { overlayScreen = OverlayScreen.TECHNICAL_SETTINGS },
                                            offlineFoodSearchOnly = offlineFoodSearchOnly,
                                            onToggleOfflineFoodSearchOnly = { viewModel.setOfflineFoodSearchOnly(it) }
                                        )
                                        2 -> SuiviScreen(
                                            uiState = uiState,
                                            healthConnectState = healthConnectState,
                                            onChangeDate = { viewModel.selectDateOffset(it) },
                                            onSelectEpochDay = { viewModel.selectEpochDay(it) },
                                            onAddWaterDelta = { delta ->
                                                viewModel.addWaterDelta(delta, epochDay = uiState.selectedDateEpochDay)
                                            },
                                            onUpdateSleep = { viewModel.updateSleep(it) },
                                            onUpdateSteps = { viewModel.updateSteps(it) },
                                            onUpdateActivity = { res, cardio -> viewModel.updateActivity(res, cardio) },
                                            onUpdateMoodHungerStress = { m, h, st -> viewModel.updateMoodHungerStress(m, h, st) },
                                            onAddWeight = { w, waist, note -> viewModel.addWeight(w, waist, note) },
                                            onUpdateWeight = { id, w, note -> viewModel.updateWeight(id, w, note) },
                                            onDeleteWeight = { viewModel.deleteWeight(it) },
                                            onAddWaist = { waist -> viewModel.addWaist(waist) },
                                            onUpdateWaist = { id, waist -> viewModel.updateWaist(id, waist) },
                                            onDeleteWaist = { viewModel.deleteWaist(it) },
                                            onSyncSamsungHealthNow = { viewModel.syncSamsungHealthNow(silent = false) },
                                            onOpenSettings = { overlayScreen = OverlayScreen.TECHNICAL_SETTINGS }
                                        )
                                        3 -> CoachScreen(
                                            uiState = uiState,
                                            coachState = coachState,
                                            onSendCoachMessage = { viewModel.sendCoachMessage(it) },
                                            onAddDraftToMeals = { draft ->
                                                viewModel.queueMealDraftFromCoach(draft)
                                                selectedTab = 1
                                            },
                                            pendingCoachPrompt = pendingCoachPrompt,
                                            onConsumePendingCoachPrompt = { viewModel.consumePendingCoachPrompt() },
                                            byokConfig = byokConfig,
                                            onOpenByokSettings = { overlayScreen = OverlayScreen.TECHNICAL_SETTINGS }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthConnectRationaleDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = s.hcRationaleTitle,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = s.hcRationaleBody1,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = s.hcRationaleBody2,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenSettings) {
                Text(s.hcRationaleSettingsBtn)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(s.understood)
            }
        }
    )
}
