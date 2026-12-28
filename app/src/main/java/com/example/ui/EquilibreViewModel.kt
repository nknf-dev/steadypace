package com.example.ui

import android.app.Application
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiQuotaExceededException
import com.example.data.ai.AiRemoteHttpException
import com.example.data.ai.ByokAiConfig
import com.example.data.ai.ByokHttpAiClient
import com.example.data.ai.ByokNotConfiguredException
import com.example.data.ai.ByokPreferencesStore
import com.example.data.ai.ByokProvider
import com.example.data.ai.CoachChatMessage
import com.example.data.ai.CoachDailyContext
import com.example.data.ai.LocalCoachFallbackEngine
import com.example.data.ai.LocalCoachFallbackReason
import com.example.data.ai.NutritionAiEngine
import com.example.data.health.HealthConnectAvailability
import com.example.data.health.HealthConnectErrorCode
import com.example.data.health.HealthConnectException
import com.example.data.health.HealthConnectManager
import com.example.data.health.HealthConnectPreferencesStore
import com.example.data.health.HealthConnectSyncScheduler
import com.example.data.health.HealthConnectSyncState
import com.example.data.local.AppDatabase
import com.example.data.local.ExportedFileResult
import com.example.data.local.HealthRepository
import com.example.data.local.ImportedBackupPayload
import com.example.data.local.LocalExportManager
import com.example.data.remote.BarcodeValidationResult
import com.example.data.remote.BarcodeValidator
import com.example.data.remote.OpenFoodFactsNetworkException
import com.example.data.remote.OpenFoodFactsProduct
import com.example.data.remote.OpenFoodFactsService
import com.example.widget.SteadyPaceSummaryWidgetProvider
import java.io.IOException
import com.example.domain.ActivityDataSource
import com.example.domain.ActivityLevel
import com.example.domain.AdaptiveTDEEState
import com.example.domain.AppLanguage
import com.example.domain.BiologicalSex
import com.example.domain.ChecklistHabit
import com.example.domain.DailyLog
import com.example.domain.GoalType
import com.example.domain.LocaleFormatters
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.NextBestAction
import com.example.domain.OfflineMealDraft
import com.example.domain.ParsedMealEstimate
import com.example.domain.PlateauAnalysis
import com.example.domain.ResolvedChecklistItem
import com.example.domain.SafetyAlert
import com.example.domain.ScientificEngine
import com.example.domain.SmoothedWeightPoint
import com.example.domain.ThemeMode
import com.example.domain.UserProfile
import com.example.domain.WaistEntry
import com.example.domain.WeightEntry
import com.example.domain.stringsFor
import com.example.notifications.InAppNotificationState
import com.example.notifications.NotificationPreferences
import com.example.notifications.NotificationPreferencesStore
import com.example.notifications.NotificationType
import com.example.notifications.SteadyPaceNotificationManager
import com.example.notifications.SteadyPaceNotificationScheduler
import com.example.ui.components.BodyMetricHistoryItem
import com.example.ui.components.IfThenTemplates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "EquilibreViewModel"

sealed interface MealParseUiState {
    data object Idle : MealParseUiState
    data object Loading : MealParseUiState
    data class Review(
        val estimate: ParsedMealEstimate,
        val mealType: MealType,
        val sourceDraftId: Long? = null
    ) : MealParseUiState
    data class Error(val message: String) : MealParseUiState
}

/**
 * Non-destructive Open Food Facts search state: keeps previously displayed results
 * visible even when a transient 503/timeout error happens, with retry + Gemini shortcut.
 */
data class OnlineFoodSearchState(
    val query: String = "",
    val isLoading: Boolean = false,
    val items: List<OpenFoodFactsProduct> = emptyList(),
    val hasSearched: Boolean = false,
    val errorMessage: String? = null,
    val isOfflineFallback: Boolean = false
)

sealed interface BarcodeLookupUiState {
    data object Idle : BarcodeLookupUiState
    data class Loading(val code: String) : BarcodeLookupUiState
    data class FoundInRoom(val product: OpenFoodFactsProduct) : BarcodeLookupUiState
    data class FoundOnline(val product: OpenFoodFactsProduct) : BarcodeLookupUiState
    data class OfflineNotInRoom(val code: String, val reason: String) : BarcodeLookupUiState
    data class UnknownOnOpenFoodFacts(val code: String) : BarcodeLookupUiState
}

data class CoachUiState(
    val messages: List<CoachChatMessage> = emptyList(),
    val streamingText: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

sealed interface ByokTestUiState {
    data object Idle : ByokTestUiState
    data object Testing : ByokTestUiState
    data class Success(val message: String) : ByokTestUiState
    data class Error(val message: String) : ByokTestUiState
}

enum class MealShortcutAction {
    OPEN_SCAN,
    OPEN_QUICK_MANUAL
}

data class EquilibreUiState(
    val isReady: Boolean = false,
    val profile: UserProfile? = null,
    val selectedDateEpochDay: Long = currentEpochDay(),
    val selectedTrendWindowDays: Int = 7,
    val allMeals: List<MealEntry> = emptyList(),
    val selectedDayMeals: List<MealEntry> = emptyList(),
    val todayMeals: List<MealEntry> = emptyList(),
    val offlineMealDrafts: List<OfflineMealDraft> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val waists: List<WaistEntry> = emptyList(),
    val bodyMetricHistory: List<BodyMetricHistoryItem> = emptyList(),
    val smoothedWeights: List<SmoothedWeightPoint> = emptyList(),
    val dailyLogs: List<DailyLog> = emptyList(),
    val hydrationByDate: Map<String, Int> = emptyMap(),
    val hydrationGoalMl: Int = 2500,
    val selectedDayLog: DailyLog = DailyLog(dateEpochDay = currentEpochDay()),
    val todayLog: DailyLog = DailyLog(dateEpochDay = currentEpochDay()),
    val resolvedChecklist: List<ResolvedChecklistItem> = emptyList(),
    val adaptiveTdee: AdaptiveTDEEState? = null,
    val safetyAlerts: List<SafetyAlert> = emptyList(),
    val plateauAnalysis: PlateauAnalysis? = null,
    val nextBestAction: NextBestAction? = null
) {
    fun hydrationMlFor(epochDay: Long): Int = hydrationByDate[localDateKey(epochDay)] ?: 0
}

fun currentEpochDay(): Long = LocalDate.now().toEpochDay()

fun localDateKey(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()

/**
 * Merges weight entries and standalone waist entries by local date (dateEpochDay) so waist-only
 * measurements always appear in the unified tracking history and preserve edit/delete IDs.
 */
fun mergeBodyMetricsByDate(
    weights: List<WeightEntry>,
    waists: List<WaistEntry>
): List<BodyMetricHistoryItem> {
    val weightsByDay = weights.groupBy { it.dateEpochDay }
    val waistsByDay = waists.groupBy { it.dateEpochDay }
    val allDays = (weightsByDay.keys + waistsByDay.keys).sorted()

    return buildList {
        for (day in allDays) {
            val dayWeights = weightsByDay[day].orEmpty().sortedBy { it.timestampMs }
            val dayWaists = waistsByDay[day].orEmpty().sortedBy { it.timestampMs }

            if (dayWeights.isEmpty()) {
                dayWaists.forEach { waist ->
                    add(
                        BodyMetricHistoryItem(
                            key = "waist_${waist.id}",
                            weightId = null,
                            waistId = waist.id,
                            dateEpochDay = waist.dateEpochDay,
                            weightKg = null,
                            waistCm = waist.waistCm,
                            note = ""
                        )
                    )
                }
            } else if (dayWaists.isEmpty()) {
                dayWeights.forEach { weight ->
                    add(
                        BodyMetricHistoryItem(
                            key = "w_${weight.id}",
                            weightId = weight.id,
                            waistId = null,
                            dateEpochDay = weight.dateEpochDay,
                            weightKg = weight.weightKg,
                            waistCm = weight.waistCm,
                            note = weight.retentionNote
                        )
                    )
                }
            } else {
                // Pair the latest waist entry with the latest weight entry on the same date,
                // keeping any extra entries visible as standalone items so nothing is dropped.
                val pairCount = minOf(dayWeights.size, dayWaists.size)
                val unpairedWeights = dayWeights.dropLast(pairCount)
                val unpairedWaists = dayWaists.dropLast(pairCount)
                val pairedWeights = dayWeights.takeLast(pairCount)
                val pairedWaists = dayWaists.takeLast(pairCount)

                unpairedWeights.forEach { weight ->
                    add(
                        BodyMetricHistoryItem(
                            key = "w_${weight.id}",
                            weightId = weight.id,
                            waistId = null,
                            dateEpochDay = weight.dateEpochDay,
                            weightKg = weight.weightKg,
                            waistCm = null,
                            note = weight.retentionNote
                        )
                    )
                }
                unpairedWaists.forEach { waist ->
                    add(
                        BodyMetricHistoryItem(
                            key = "waist_${waist.id}",
                            weightId = null,
                            waistId = waist.id,
                            dateEpochDay = waist.dateEpochDay,
                            weightKg = null,
                            waistCm = waist.waistCm,
                            note = ""
                        )
                    )
                }
                for (i in 0 until pairCount) {
                    val weight = pairedWeights[i]
                    val waist = pairedWaists[i]
                    add(
                        BodyMetricHistoryItem(
                            key = "w_${weight.id}_waist_${waist.id}",
                            weightId = weight.id,
                            waistId = waist.id,
                            dateEpochDay = day,
                            weightKg = weight.weightKg,
                            waistCm = waist.waistCm,
                            note = weight.retentionNote
                        )
                    )
                }
            }
        }
    }
}

internal fun isAllowedPhotoUri(uri: Uri): Boolean =
    uri.scheme.equals(ContentResolver.SCHEME_CONTENT, ignoreCase = true)

/**
 * Merges local Room results (Ciqual / ANSES + cached Open Food Facts) with fresh remote
 * Open Food Facts results, deduplicating by code and normalized (name|brand) while ranking
 * exact and prefix matches first.
 */
internal fun mergeAndRankFoodCatalogResults(
    local: List<OpenFoodFactsProduct>,
    remote: List<OpenFoodFactsProduct>,
    query: String,
    limit: Int = 25,
    frequentNormalizedNames: Map<String, Int> = emptyMap()
): List<OpenFoodFactsProduct> {
    val merged = LinkedHashMap<String, OpenFoodFactsProduct>()
    val seenNameBrand = HashSet<String>()

    fun addProduct(product: OpenFoodFactsProduct) {
        val codeKey = product.code.trim()
        val nameBrandKey = "${OpenFoodFactsService.normalizeForSearch(product.name)}|${OpenFoodFactsService.normalizeForSearch(product.brand)}"
        if (codeKey.isNotEmpty() && merged.containsKey(codeKey)) return
        if (!seenNameBrand.add(nameBrandKey)) return
        merged[codeKey.ifEmpty { nameBrandKey }] = product
    }

    // Prioritize user-created local entries and bundled Ciqual / ANSES whole foods, then fresh remote OFF, then older cached OFF
    local.filter { it.isUserLocal }.forEach(::addProduct)
    local.filter { it.isLocalCiqual }.forEach(::addProduct)
    remote.forEach(::addProduct)
    local.filterNot { it.isLocalCiqual || it.isUserLocal }.forEach(::addProduct)

    return OpenFoodFactsService.rankAndFilterProducts(
        products = merged.values.toList(),
        query = query,
        frequentNormalizedNames = frequentNormalizedNames
    ).take(limit)
}

class EquilibreViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = HealthRepository(database)
    private val byokStore = ByokPreferencesStore(application)
    private val aiEngine: NutritionAiEngine = ByokHttpAiClient(configProvider = { byokStore.current() })

    val byokConfig: StateFlow<ByokAiConfig> = byokStore.config
    private val _byokTestState = MutableStateFlow<ByokTestUiState>(ByokTestUiState.Idle)
    val byokTestState: StateFlow<ByokTestUiState> = _byokTestState.asStateFlow()

    private val _selectedDate = MutableStateFlow(currentEpochDay())
    private val _trendWindowDays = MutableStateFlow(7)

    private val _mealParseState = MutableStateFlow<MealParseUiState>(MealParseUiState.Idle)
    val mealParseState: StateFlow<MealParseUiState> = _mealParseState.asStateFlow()

    private val _pendingMealDraftText = MutableStateFlow<String?>(null)
    val pendingMealDraftText: StateFlow<String?> = _pendingMealDraftText.asStateFlow()

    private val _onlineFoodState = MutableStateFlow(OnlineFoodSearchState())
    val onlineFoodState: StateFlow<OnlineFoodSearchState> = _onlineFoodState.asStateFlow()

    private val _autocompleteSuggestions = MutableStateFlow<List<OpenFoodFactsProduct>>(emptyList())
    val autocompleteSuggestions: StateFlow<List<OpenFoodFactsProduct>> = _autocompleteSuggestions.asStateFlow()

    private val _isAutocompleteLoading = MutableStateFlow(false)
    val isAutocompleteLoading: StateFlow<Boolean> = _isAutocompleteLoading.asStateFlow()

    private val _pendingBarcodeProduct = MutableStateFlow<OpenFoodFactsProduct?>(null)
    val pendingBarcodeProduct: StateFlow<OpenFoodFactsProduct?> = _pendingBarcodeProduct.asStateFlow()

    private val _barcodeLookupState = MutableStateFlow<BarcodeLookupUiState>(BarcodeLookupUiState.Idle)
    val barcodeLookupState: StateFlow<BarcodeLookupUiState> = _barcodeLookupState.asStateFlow()

    val recentCachedBarcodeProducts: StateFlow<List<OpenFoodFactsProduct>> =
        repository.recentCachedBarcodeProductsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _pendingCoachPrompt = MutableStateFlow<String?>(null)
    val pendingCoachPrompt: StateFlow<String?> = _pendingCoachPrompt.asStateFlow()

    private val _pendingMealShortcutAction = MutableStateFlow<MealShortcutAction?>(null)
    val pendingMealShortcutAction: StateFlow<MealShortcutAction?> = _pendingMealShortcutAction.asStateFlow()

    private val _pendingImportPreview = MutableStateFlow<ImportedBackupPayload?>(null)
    val pendingImportPreview: StateFlow<ImportedBackupPayload?> = _pendingImportPreview.asStateFlow()

    private val _healthConnectState = MutableStateFlow(HealthConnectSyncState())
    val healthConnectState: StateFlow<HealthConnectSyncState> = _healthConnectState.asStateFlow()

    private val _coachState = MutableStateFlow(CoachUiState())
    val coachState: StateFlow<CoachUiState> = _coachState.asStateFlow()

    private val _lastExportResult = MutableStateFlow<ExportedFileResult?>(null)
    val lastExportResult: StateFlow<ExportedFileResult?> = _lastExportResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val notificationStore = NotificationPreferencesStore(application)
    private val hcPrefs = HealthConnectPreferencesStore(application)
    val notificationPrefs: StateFlow<NotificationPreferences> = notificationStore.preferences
    private val _inAppSnoozeTick = MutableStateFlow(0L)

    private var onlineSearchJob: Job? = null
    private var autocompleteJob: Job? = null

    private val coreDataFlow = combine(
        repository.profileFlow,
        repository.mealsFlow,
        repository.weightsFlow,
        repository.waistsFlow,
        repository.dailyLogsFlow
    ) { profile, meals, weights, waists, logs ->
        CoreHealthSnapshot(profile, meals, weights, waists, logs)
    }

    val uiState: StateFlow<EquilibreUiState> = combine(
        coreDataFlow,
        repository.offlineDraftsFlow,
        _selectedDate,
        _trendWindowDays
    ) { snap, drafts, selectedDay, windowDays ->
        val today = currentEpochDay()
        val smoothed = ScientificEngine.calculateSmoothedWeights(snap.weights)
        val profile = snap.profile
        val adaptive = profile?.let {
            ScientificEngine.calculateAdaptiveTdee(it, snap.weights, snap.meals)
        }
        val alerts = if (profile != null && adaptive != null) {
            ScientificEngine.evaluateSafetyGuardrails(profile, smoothed, adaptive)
        } else emptyList()

        val plateau = if (profile != null && adaptive != null) {
            ScientificEngine.analyzeTrendsAndPlateau(
                profile = profile,
                weights = snap.weights,
                meals = snap.meals,
                dailyLogs = snap.logs,
                adaptiveState = adaptive,
                windowDays = windowDays,
                todayEpochDay = today,
                plateauWindowDays = ScientificEngine.PLATEAU_WINDOW_DAYS
            )
        } else null

        val todayMeals = snap.meals.filter { it.dateEpochDay == today }
        val selectedDayMeals = snap.meals.filter { it.dateEpochDay == selectedDay }
        val todayLog = snap.logs.firstOrNull { it.dateEpochDay == today } ?: DailyLog(today)
        val selectedDayLog = snap.logs.firstOrNull { it.dateEpochDay == selectedDay } ?: DailyLog(selectedDay)
        val weighedToday = snap.weights.any { it.dateEpochDay == today }

        val checklist = if (profile != null && adaptive != null) {
            ScientificEngine.resolveDailyChecklist(profile, todayLog, todayMeals, weighedToday, adaptive)
        } else emptyList()

        val nba = if (profile != null && adaptive != null) {
            ScientificEngine.computeNextBestAction(profile, todayLog, todayMeals, adaptive)
        } else null

        val mergedBodyMetrics = mergeBodyMetricsByDate(snap.weights, snap.waists)

        EquilibreUiState(
            isReady = true,
            profile = profile,
            selectedDateEpochDay = selectedDay,
            selectedTrendWindowDays = windowDays,
            allMeals = snap.meals,
            selectedDayMeals = selectedDayMeals,
            todayMeals = todayMeals,
            offlineMealDrafts = drafts,
            weights = snap.weights,
            waists = snap.waists,
            bodyMetricHistory = mergedBodyMetrics,
            smoothedWeights = smoothed,
            dailyLogs = snap.logs,
            hydrationByDate = snap.logs.associate { localDateKey(it.dateEpochDay) to it.waterMl },
            hydrationGoalMl = adaptive?.waterTargetMl ?: 2500,
            selectedDayLog = selectedDayLog,
            todayLog = todayLog,
            resolvedChecklist = checklist,
            adaptiveTdee = adaptive,
            safetyAlerts = alerts,
            plateauAnalysis = plateau,
            nextBestAction = nba
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EquilibreUiState(isReady = false)
    )

    val inAppNotificationState: StateFlow<InAppNotificationState> = combine(
        uiState,
        _healthConnectState,
        _inAppSnoozeTick
    ) { state, hc, _ ->
        val profile = state.profile
        if (profile == null || !profile.onboardingCompleted) {
            InAppNotificationState()
        } else {
            val today = currentEpochDay()
            val neutralMode = profile.neutralWellnessMode
            val showHcPaused = profile.healthConnectEnabled && !hc.permissionGranted && hc.lastSyncError != null
            val adaptive = state.adaptiveTdee
            val deltaKcal = if (adaptive != null && !neutralMode && adaptive.dataDaysUsed >= 14) {
                val delta = adaptive.estimatedTdeeKcal - adaptive.baselineTdeeKcal
                if (abs(delta) >= 100 && today >= notificationStore.adaptiveBannerSnoozeUntilDay()) delta else null
            } else null

            val distinctDays = buildSet {
                state.allMeals.forEach { add(it.dateEpochDay) }
                state.weights.forEach { add(it.dateEpochDay) }
                state.dailyLogs.forEach { log ->
                    if (log.waterMl > 0 || log.steps > 0 || log.sleepHours != null || log.moodScore != null) {
                        add(log.dateEpochDay)
                    }
                }
            }.size
            val lastExportDay = notificationStore.lastExportEpochDay()
            val exportOverdue = lastExportDay == 0L || (today - lastExportDay) >= 60L
            val showBackup = distinctDays >= 30 && exportOverdue && today >= notificationStore.backupReminderSnoozeUntilDay()

            InAppNotificationState(
                showHealthConnectPausedBanner = showHcPaused,
                healthConnectSourceLabel = hc.primaryStepSourceLabel ?: "Samsung Health",
                adaptiveRecalibrationDeltaKcal = deltaKcal,
                adaptiveWindowDays = adaptive?.dataDaysUsed?.coerceAtMost(30) ?: 14,
                showLocalBackupReminder = showBackup,
                localHistoryDaysCount = distinctDays
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InAppNotificationState()
    )

    init {
        OpenFoodFactsService.initSessionCache(application)
        SteadyPaceNotificationManager.ensureChannels(application, AppLanguage.detectDeviceDefault())
        SteadyPaceNotificationScheduler.syncPeriodicReminders(application, notificationStore.current())
        viewModelScope.launch {
            repository.offlineDraftsFlow.collect { drafts ->
                SteadyPaceNotificationScheduler.syncOfflineDraftsWatcher(
                    context = getApplication(),
                    hasPendingDrafts = drafts.isNotEmpty(),
                    enabled = notificationStore.current().syncAndDraftsEnabled
                )
                if (drafts.isEmpty()) {
                    SteadyPaceNotificationManager.cancel(getApplication(), NotificationType.OFFLINE_DRAFTS_READY)
                }
            }
        }
        viewModelScope.launch {
            repository.ensureCiqualSeeded(getApplication())
        }
        refreshHealthConnectStatus(autoSyncIfEnabled = true)
    }

    fun updateNotificationPreferences(transform: (NotificationPreferences) -> NotificationPreferences) {
        val updated = notificationStore.update(transform)
        val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
        val app = getApplication<Application>()
        SteadyPaceNotificationManager.ensureChannels(app, lang)
        SteadyPaceNotificationScheduler.syncPeriodicReminders(app, updated)
        SteadyPaceNotificationScheduler.syncOfflineDraftsWatcher(
            context = app,
            hasPendingDrafts = uiState.value.offlineMealDrafts.isNotEmpty(),
            enabled = updated.syncAndDraftsEnabled
        )
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
        if (granted) {
            SteadyPaceNotificationManager.ensureChannels(getApplication(), lang)
            SteadyPaceNotificationScheduler.syncPeriodicReminders(getApplication(), notificationStore.current())
        } else {
            _statusBanner.value = if (lang == AppLanguage.EN) {
                "Notifications are off in Android settings. You can enable them anytime."
            } else {
                "Notifications désactivées dans Android. Vous pouvez les activer à tout moment."
            }
        }
    }

    fun recordNotificationOpened(type: NotificationType?) {
        notificationStore.recordNotificationOpened(type)
        notificationStore.recordUserActivity(System.currentTimeMillis())
    }

    fun snoozeLocalBackupReminder() {
        notificationStore.snoozeBackupReminder(currentEpochDay(), days = 30L)
        _inAppSnoozeTick.value = System.currentTimeMillis()
    }

    fun snoozeAdaptiveRecalibrationBanner() {
        notificationStore.snoozeAdaptiveBanner(currentEpochDay(), days = 14L)
        _inAppSnoozeTick.value = System.currentTimeMillis()
    }

    private fun isEnglish(): Boolean = (uiState.value.profile?.appLanguage ?: AppLanguage.FR) == AppLanguage.EN

    fun completeOnboarding(profile: UserProfile) {
        viewModelScope.launch {
            val today = currentEpochDay()
            val finalProfile = profile.copy(
                id = 1,
                startWeightKg = profile.currentWeightKg,
                neutralWellnessMode = profile.neutralWellnessMode || profile.hasEatingDisorderHistory,
                showMenstrualCycleContext = profile.showMenstrualCycleContext,
                onboardingCompleted = true,
                createdAtEpochDay = today
            )
            repository.saveProfile(finalProfile)
            repository.addWeight(
                WeightEntry(
                    dateEpochDay = today,
                    weightKg = finalProfile.currentWeightKg,
                    waistCm = finalProfile.waistCm,
                    retentionNote = if (finalProfile.appLanguage == AppLanguage.EN) "Initial weigh-in" else "Pesée initiale"
                )
            )
            finalProfile.waistCm?.let { initialWaist ->
                repository.addWaist(
                    WaistEntry(
                        dateEpochDay = today,
                        waistCm = initialWaist
                    )
                )
            }
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun updateProfile(profile: UserProfile, showBanner: Boolean = true) {
        viewModelScope.launch {
            repository.saveProfile(profile)
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
            if (showBanner) {
                _statusBanner.value = if (profile.appLanguage == AppLanguage.EN) {
                    "Preferences saved."
                } else {
                    "Préférences enregistrées."
                }
            }
        }
    }

    fun updateDeficitSlider(deficitKcal: Int) {
        val current = uiState.value.profile ?: return
        val clamped = ((deficitKcal / 50.0).roundToInt() * 50).coerceIn(0, 900)
        val derivedGoal = when {
            current.neutralWellnessMode -> GoalType.WELLNESS_NEUTRAL
            clamped == 0 -> GoalType.MAINTENANCE
            clamped <= 350 -> GoalType.GENTLE_LOSS
            else -> GoalType.MODERATE_LOSS
        }
        viewModelScope.launch {
            repository.saveProfile(
                current.copy(
                    customDeficitKcal = clamped,
                    goalType = derivedGoal
                )
            )
        }
    }

    fun updateActivitySliders(activityLevel: ActivityLevel, weeklyWorkoutSessions: Int) {
        val current = uiState.value.profile ?: return
        val safeSessions = weeklyWorkoutSessions.coerceIn(0, 7)
        viewModelScope.launch {
            repository.saveProfile(
                current.copy(
                    activityLevel = activityLevel,
                    weeklyWorkoutSessions = safeSessions
                )
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        val current = uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(current.copy(themeMode = mode))
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        val current = uiState.value.profile ?: return
        val translatedRule = IfThenTemplates.translateIfPreset(current.ifThenPlan, language)
        viewModelScope.launch {
            repository.saveProfile(
                current.copy(
                    appLanguage = language,
                    ifThenPlan = translatedRule
                )
            )
            SteadyPaceNotificationManager.ensureChannels(getApplication(), language)
            refreshHealthConnectStatus(autoSyncIfEnabled = false, langOverride = language)
        }
    }

    fun updateIfThenRule(rule: String) {
        val current = uiState.value.profile ?: return
        val cleaned = rule.trim().take(240)
        viewModelScope.launch {
            repository.saveProfile(current.copy(ifThenPlan = cleaned))
        }
    }

    fun setShowMenstrualCycleContext(enabled: Boolean) {
        val current = uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(current.copy(showMenstrualCycleContext = enabled))
        }
    }

    fun selectDateOffset(deltaDays: Long) {
        val next = _selectedDate.value + deltaDays
        val today = currentEpochDay()
        if (next <= today) {
            _selectedDate.value = next
        }
    }

    fun selectEpochDay(epochDay: Long) {
        val today = currentEpochDay()
        _selectedDate.value = epochDay.coerceAtMost(today)
    }

    fun resetDateToToday() {
        _selectedDate.value = currentEpochDay()
    }

    fun setTrendWindow(days: Int) {
        _trendWindowDays.value = days
    }

    fun addMeal(meal: MealEntry, sourceDraftId: Long? = null) {
        viewModelScope.launch {
            val insertedId = repository.addMeal(meal)
            if (sourceDraftId != null) {
                repository.deleteOfflineDraft(sourceDraftId)
            }
            repository.updateDailyLog(meal.dateEpochDay) { log ->
                log.clearHabitDismissed(ChecklistHabit.CALORIE_BUDGET)
            }
            notificationStore.recordUserActivity(System.currentTimeMillis())
            val neutralMode = uiState.value.profile?.neutralWellnessMode
                ?: repository.getProfileOnce()?.neutralWellnessMode
                ?: false
            if (hcPrefs.isWriteMealsEnabled() && !neutralMode) {
                launch {
                    HealthConnectManager.writeNutritionMeal(
                        context = getApplication(),
                        meal = meal.copy(id = insertedId)
                    )
                }
            }
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
            _statusBanner.value = if (isEnglish()) {
                "Meal saved (${meal.name})."
            } else {
                "Repas enregistré (${meal.name})."
            }
        }
    }

    fun queueSharedTextForCoach(sharedText: String) {
        val cleaned = sharedText.trim().take(900)
        if (cleaned.isEmpty()) return
        val prompt = if (isEnglish()) {
            "Analyze this shared recipe or meal and suggest balanced portions:\n$cleaned"
        } else {
            "Analyse cette recette ou ce repas partagé et propose des repères équilibrés :\n$cleaned"
        }
        _pendingCoachPrompt.value = prompt
    }

    fun consumePendingCoachPrompt() {
        _pendingCoachPrompt.value = null
    }

    fun queueMealShortcutAction(action: MealShortcutAction) {
        _pendingMealShortcutAction.value = action
    }

    fun consumePendingMealShortcutAction() {
        _pendingMealShortcutAction.value = null
    }

    fun duplicateMeal(meal: MealEntry) {
        val targetDay = _selectedDate.value
        val copy = meal.copy(
            id = 0L,
            dateEpochDay = targetDay,
            timestampMs = System.currentTimeMillis()
        )
        addMeal(copy, sourceDraftId = null)
    }

    fun deleteMeal(id: Long) {
        viewModelScope.launch {
            repository.deleteMeal(id)
        }
    }

    fun saveOfflineMealDraft(
        promptText: String,
        photoUri: Uri?,
        mealType: MealType,
        failureReason: String = ""
    ) {
        val cleaned = promptText.trim()
        if (cleaned.isEmpty() && photoUri == null) return
        viewModelScope.launch {
            repository.addOfflineDraft(
                OfflineMealDraft(
                    dateEpochDay = _selectedDate.value,
                    mealType = mealType,
                    promptText = cleaned.ifBlank { if (isEnglish()) "Meal photo" else "Photo de repas" },
                    photoUriString = photoUri?.toString(),
                    failureReason = failureReason.take(180)
                )
            )
            _statusBanner.value = if (isEnglish()) {
                "Saved as offline draft — retry anytime."
            } else {
                "Enregistré en brouillon hors-ligne."
            }
        }
    }

    fun retryOfflineMealDraft(draft: OfflineMealDraft) {
        val uri = draft.photoUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
        estimateMealWithGemini(
            description = draft.promptText,
            photoUri = uri,
            mealType = draft.mealType,
            sourceDraftId = draft.id
        )
    }

    fun deleteOfflineMealDraft(id: Long) {
        viewModelScope.launch {
            repository.deleteOfflineDraft(id)
        }
    }

    fun queueMealDraftFromCoach(draftText: String) {
        val cleaned = draftText.trim()
        if (cleaned.isNotEmpty()) {
            _pendingMealDraftText.value = cleaned
            _statusBanner.value = if (isEnglish()) {
                "Meal idea copied to Meals draft."
            } else {
                "Idée de repas copiée dans le brouillon Repas."
            }
        }
    }

    fun consumePendingMealDraft() {
        _pendingMealDraftText.value = null
    }

    fun addWeight(weightKg: Double, waistCm: Double?, retentionNote: String, epochDay: Long = _selectedDate.value) {
        val safeWeight = weightKg.coerceIn(30.0, 300.0)
        val safeWaist = waistCm?.coerceIn(40.0, 220.0)
        viewModelScope.launch {
            repository.addWeight(
                WeightEntry(
                    dateEpochDay = epochDay,
                    weightKg = safeWeight,
                    waistCm = safeWaist,
                    retentionNote = retentionNote.trim().take(120)
                )
            )
            repository.updateDailyLog(epochDay) { log ->
                log.clearHabitDismissed(ChecklistHabit.MORNING_WEIGH_IN)
            }
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
            val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
            _statusBanner.value = if (lang == AppLanguage.EN) {
                "Weigh-in saved (${LocaleFormatters.format1(safeWeight, lang)} kg)."
            } else {
                "Pesée enregistrée (${LocaleFormatters.format1(safeWeight, lang)} kg)."
            }
        }
    }

    fun updateWeight(id: Long, weightKg: Double, retentionNote: String) {
        val safeWeight = weightKg.coerceIn(30.0, 300.0)
        viewModelScope.launch {
            repository.updateWeight(id, safeWeight, retentionNote.trim().take(120))
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
            val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
            _statusBanner.value = if (lang == AppLanguage.EN) {
                "Weigh-in updated (${LocaleFormatters.format1(safeWeight, lang)} kg)."
            } else {
                "Pesée mise à jour (${LocaleFormatters.format1(safeWeight, lang)} kg)."
            }
        }
    }

    fun deleteWeight(id: Long) {
        viewModelScope.launch {
            repository.deleteWeight(id)
            val today = currentEpochDay()
            val remainingToday = repository.weightsFlow.first().any { it.dateEpochDay == today }
            if (!remainingToday) {
                repository.updateDailyLog(today) { log ->
                    log.clearHabitManualChecked(ChecklistHabit.MORNING_WEIGH_IN)
                }
            }
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
            _statusBanner.value = if (isEnglish()) "Weigh-in deleted." else "Pesée supprimée."
        }
    }

    fun addWaist(waistCm: Double, epochDay: Long = _selectedDate.value) {
        val safeWaist = waistCm.coerceIn(40.0, 220.0)
        viewModelScope.launch {
            repository.addWaist(
                WaistEntry(
                    dateEpochDay = epochDay,
                    waistCm = safeWaist
                )
            )
            val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
            _statusBanner.value = if (lang == AppLanguage.EN) {
                "Waist saved (${LocaleFormatters.format1(safeWaist, lang)} cm)."
            } else {
                "Tour de taille enregistré (${LocaleFormatters.format1(safeWaist, lang)} cm)."
            }
        }
    }

    fun updateWaist(id: Long, waistCm: Double) {
        val safeWaist = waistCm.coerceIn(40.0, 220.0)
        viewModelScope.launch {
            repository.updateWaist(id, safeWaist)
            val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
            _statusBanner.value = if (lang == AppLanguage.EN) {
                "Waist updated (${LocaleFormatters.format1(safeWaist, lang)} cm)."
            } else {
                "Tour de taille mis à jour (${LocaleFormatters.format1(safeWaist, lang)} cm)."
            }
        }
    }

    fun deleteWaist(id: Long) {
        viewModelScope.launch {
            repository.deleteWaist(id)
            _statusBanner.value = if (isEnglish()) "Waist measurement deleted." else "Mesure supprimée."
        }
    }

    fun addWaterDelta(deltaMl: Int, epochDay: Long = _selectedDate.value) {
        val goalMl = uiState.value.hydrationGoalMl
        viewModelScope.launch {
            repository.updateDailyLog(epochDay) { log ->
                val nextWater = (log.waterMl + deltaMl).coerceIn(0, 8000)
                val updated = log.copy(waterMl = nextWater)
                when {
                    deltaMl > 0 -> updated.clearHabitDismissed(ChecklistHabit.WATER)
                    nextWater < goalMl -> updated.clearHabitManualChecked(ChecklistHabit.WATER)
                    else -> updated
                }
            }
            if (deltaMl > 0) {
                notificationStore.recordUserActivity(System.currentTimeMillis())
                SteadyPaceNotificationManager.cancel(getApplication(), NotificationType.HYDRATION_PAUSE)
            }
        }
    }

    fun toggleChecklistHabit(item: ResolvedChecklistItem) {
        val today = currentEpochDay()
        val nextChecked = !item.checked
        viewModelScope.launch {
            repository.updateDailyLog(today) { log ->
                log.withHabitToggled(item.habit, targetChecked = nextChecked, autoSatisfied = item.autoSatisfied)
            }
        }
    }

    fun updateSleep(hours: Double, epochDay: Long = _selectedDate.value) {
        viewModelScope.launch {
            repository.updateDailyLog(epochDay) { log ->
                log.copy(sleepHours = (hours * 2.0).roundToInt() / 2.0)
            }
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun updateSteps(steps: Int, epochDay: Long = _selectedDate.value) {
        viewModelScope.launch {
            repository.updateDailyLog(epochDay) { log ->
                log.copy(
                    steps = steps.coerceIn(0, 100_000),
                    activitySource = ActivityDataSource.MANUAL
                ).clearHabitDismissed(ChecklistHabit.STEPS_ACTIVITY)
            }
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun updateActivity(resistanceDone: Boolean, cardioMin: Int, epochDay: Long = _selectedDate.value) {
        viewModelScope.launch {
            repository.updateDailyLog(epochDay) { log ->
                log.copy(
                    resistanceTrainingDone = resistanceDone,
                    cardioMinutes = cardioMin.coerceIn(0, 360),
                    activitySource = ActivityDataSource.MANUAL
                ).clearHabitDismissed(ChecklistHabit.STEPS_ACTIVITY)
            }
        }
    }

    fun updateMoodHungerStress(mood: Int?, hunger: Int?, stress: Int?, epochDay: Long = _selectedDate.value) {
        viewModelScope.launch {
            repository.updateDailyLog(epochDay) { log ->
                log.copy(
                    moodScore = mood ?: log.moodScore,
                    hungerScore = hunger ?: log.hungerScore,
                    stressScore = stress ?: log.stressScore
                )
            }
            notificationStore.recordUserActivity(System.currentTimeMillis())
        }
    }

    // -------------------------------------------------------------------------
    // Samsung Health via Android Health Connect
    // -------------------------------------------------------------------------

    fun refreshHealthConnectStatus(
        autoSyncIfEnabled: Boolean = false,
        langOverride: AppLanguage? = null
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val effectiveEn = (langOverride ?: uiState.value.profile?.appLanguage ?: AppLanguage.FR) == AppLanguage.EN
            when (val availability = HealthConnectManager.checkAvailability(ctx)) {
                HealthConnectAvailability.UNAVAILABLE -> {
                    _healthConnectState.value = HealthConnectSyncState(
                        availability = availability,
                        unavailableReason = if (effectiveEn) {
                            "Health Connect is not available on this device (built into Android 14+ AOSP). Manual tracking remains 100% available."
                        } else {
                            "Health Connect n'est pas disponible sur cet appareil (intégré nativement dès Android 14+). Le suivi manuel reste 100 % fonctionnel."
                        },
                        canInstallFromPlayStore = false
                    )
                }
                HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED -> {
                    _healthConnectState.value = HealthConnectSyncState(
                        availability = availability,
                        unavailableReason = if (effectiveEn) {
                            "Health Connect requires Android 14+ (built-in) or the optional Health Connect provider on Android 9–13. Manual tracking remains 100% available."
                        } else {
                            "Health Connect nécessite Android 14+ (intégré au système) ou le module Health Connect sur Android 9–13. Le suivi manuel reste 100 % fonctionnel."
                        },
                        canInstallFromPlayStore = false
                    )
                }
                HealthConnectAvailability.AVAILABLE -> {
                    val grantedPermissions = HealthConnectManager.getGrantedPermissions(ctx)
                    val hasRead = grantedPermissions.any { it in HealthConnectManager.READ_PERMISSIONS }
                    val writeGranted = HealthConnectManager.PERM_WRITE_NUTRITION in grantedPermissions
                    val bgGranted = HealthConnectManager.PERM_READ_BACKGROUND in grantedPermissions
                    val historyGranted = HealthConnectManager.PERM_READ_HISTORY in grantedPermissions
                    val profile = repository.profileFlow.first()
                    val userEnabled = profile?.healthConnectEnabled != false
                    val writeEnabled = writeGranted && hcPrefs.isWriteMealsEnabled()
                    val bgEnabled = bgGranted && hcPrefs.isBackgroundSyncEnabled() && userEnabled

                    HealthConnectSyncScheduler.syncPeriodicBackgroundWork(ctx, bgEnabled)

                    _healthConnectState.value = _healthConnectState.value.copy(
                        availability = availability,
                        unavailableReason = null,
                        canInstallFromPlayStore = false,
                        permissionGranted = hasRead,
                        enabledByUser = userEnabled,
                        writeNutritionGranted = writeGranted,
                        writeNutritionEnabled = writeEnabled,
                        backgroundSyncGranted = bgGranted,
                        backgroundSyncEnabled = bgEnabled,
                        historyReadGranted = historyGranted,
                        lastSyncError = null
                    )
                    if (hasRead && userEnabled && autoSyncIfEnabled) {
                        val initialBackfill = if (!hcPrefs.isInitialHistoryImported() && historyGranted) 30 else 0
                        syncSamsungHealthNow(silent = true, backfillDays = initialBackfill)
                    }
                }
                HealthConnectAvailability.CHECKING -> Unit
            }
        }
    }

    /**
     * Checks live Health Connect permissions before ever launching the consent dialog:
     * if permissions are already granted, syncs immediately without re-prompting.
     */
    fun requestOrSyncSamsungHealth(onLaunchPermissions: () -> Unit) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (HealthConnectManager.checkAvailability(ctx) != HealthConnectAvailability.AVAILABLE) {
                refreshHealthConnectStatus(autoSyncIfEnabled = false)
                return@launch
            }
            val alreadyGranted = HealthConnectManager.hasAnyReadPermission(ctx)
            if (alreadyGranted) {
                _healthConnectState.value = _healthConnectState.value.copy(
                    availability = HealthConnectAvailability.AVAILABLE,
                    permissionGranted = true,
                    enabledByUser = true,
                    lastSyncError = null
                )
                syncSamsungHealthNow(silent = false)
            } else {
                onLaunchPermissions()
            }
        }
    }

    fun onHealthConnectPermissionsResult(granted: Set<String>) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val allGranted = granted + HealthConnectManager.getGrantedPermissions(ctx)
            val hasRead = allGranted.any { it in HealthConnectManager.READ_PERMISSIONS }
            val writeGranted = HealthConnectManager.PERM_WRITE_NUTRITION in allGranted
            val bgGranted = HealthConnectManager.PERM_READ_BACKGROUND in allGranted
            val historyGranted = HealthConnectManager.PERM_READ_HISTORY in allGranted

            if (writeGranted && HealthConnectManager.PERM_WRITE_NUTRITION in granted) {
                hcPrefs.setWriteMealsEnabled(true)
            }
            if (bgGranted && HealthConnectManager.PERM_READ_BACKGROUND in granted) {
                hcPrefs.setBackgroundSyncEnabled(true)
                HealthConnectSyncScheduler.syncPeriodicBackgroundWork(ctx, true)
            }

            if (hasRead) {
                val current = repository.profileFlow.first()
                if (current != null) {
                    repository.saveProfile(current.copy(healthConnectEnabled = true))
                }
                _healthConnectState.value = _healthConnectState.value.copy(
                    availability = HealthConnectAvailability.AVAILABLE,
                    permissionGranted = true,
                    enabledByUser = true,
                    writeNutritionGranted = writeGranted,
                    writeNutritionEnabled = writeGranted && hcPrefs.isWriteMealsEnabled(),
                    backgroundSyncGranted = bgGranted,
                    backgroundSyncEnabled = bgGranted && hcPrefs.isBackgroundSyncEnabled(),
                    historyReadGranted = historyGranted,
                    lastSyncError = null
                )
                val backfill = if (HealthConnectManager.PERM_READ_HISTORY in granted) 90 else 0
                syncSamsungHealthNow(silent = false, backfillDays = backfill)
            } else {
                _healthConnectState.value = _healthConnectState.value.copy(
                    permissionGranted = false,
                    lastSyncError = if (isEnglish()) {
                        "No read permission granted. Allow at least one data type (e.g., steps, sleep, weight) in Health Connect."
                    } else {
                        "Aucune permission de lecture accordée. Autorisez au moins un type de donnée (pas, sommeil, poids…) dans Health Connect."
                    }
                )
                _statusBanner.value = if (isEnglish()) {
                    "Health Connect permissions not granted."
                } else {
                    "Autorisations Health Connect non accordées."
                }
            }
        }
    }

    fun toggleHealthConnectWriteMeals(
        enabled: Boolean,
        onRequestPermission: (Set<String>) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (!enabled) {
                hcPrefs.setWriteMealsEnabled(false)
                _healthConnectState.value = _healthConnectState.value.copy(writeNutritionEnabled = false)
                return@launch
            }
            val granted = HealthConnectManager.getGrantedPermissions(ctx)
            if (HealthConnectManager.PERM_WRITE_NUTRITION in granted) {
                hcPrefs.setWriteMealsEnabled(true)
                _healthConnectState.value = _healthConnectState.value.copy(
                    writeNutritionGranted = true,
                    writeNutritionEnabled = true
                )
            } else {
                onRequestPermission(setOf(HealthConnectManager.PERM_WRITE_NUTRITION))
            }
        }
    }

    fun toggleHealthConnectBackgroundSync(
        enabled: Boolean,
        onRequestPermission: (Set<String>) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (!enabled) {
                hcPrefs.setBackgroundSyncEnabled(false)
                HealthConnectSyncScheduler.syncPeriodicBackgroundWork(ctx, false)
                _healthConnectState.value = _healthConnectState.value.copy(backgroundSyncEnabled = false)
                return@launch
            }
            val granted = HealthConnectManager.getGrantedPermissions(ctx)
            if (HealthConnectManager.PERM_READ_BACKGROUND in granted) {
                hcPrefs.setBackgroundSyncEnabled(true)
                HealthConnectSyncScheduler.syncPeriodicBackgroundWork(ctx, true)
                _healthConnectState.value = _healthConnectState.value.copy(
                    backgroundSyncGranted = true,
                    backgroundSyncEnabled = true
                )
            } else {
                onRequestPermission(setOf(HealthConnectManager.PERM_READ_BACKGROUND))
            }
        }
    }

    fun requestExtendedHealthConnectHistory(onRequestPermission: (Set<String>) -> Unit) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val granted = HealthConnectManager.getGrantedPermissions(ctx)
            if (HealthConnectManager.PERM_READ_HISTORY in granted) {
                syncSamsungHealthNow(silent = false, backfillDays = 90)
            } else {
                onRequestPermission(setOf(HealthConnectManager.PERM_READ_HISTORY))
            }
        }
    }

    fun disconnectHealthConnect() {
        viewModelScope.launch {
            val current = repository.profileFlow.first()
            if (current != null) {
                repository.saveProfile(current.copy(healthConnectEnabled = false))
            }
            HealthConnectSyncScheduler.cancel(getApplication())
            _healthConnectState.value = _healthConnectState.value.copy(
                enabledByUser = false,
                backgroundSyncEnabled = false,
                isSyncing = false,
                isBackfilling = false,
                lastSyncError = null
            )
            _statusBanner.value = if (isEnglish()) {
                "Samsung Health sync paused."
            } else {
                "Synchronisation Samsung Health mise en pause."
            }
        }
    }

    fun syncSamsungHealthNow(silent: Boolean = false, backfillDays: Int = 0) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (HealthConnectManager.checkAvailability(ctx) != HealthConnectAvailability.AVAILABLE) {
                refreshHealthConnectStatus(autoSyncIfEnabled = false)
                return@launch
            }
            val grantedPermissions = HealthConnectManager.getGrantedPermissions(ctx)
            val maxWindow = if (HealthConnectManager.PERM_READ_HISTORY in grantedPermissions) 90 else 30
            val safeBackfill = backfillDays.coerceIn(0, maxWindow)
            val isBackfillRun = safeBackfill > 0
            _healthConnectState.value = _healthConnectState.value.copy(
                isSyncing = !isBackfillRun,
                isBackfilling = isBackfillRun,
                enabledByUser = true,
                lastSyncError = null
            )
            try {
                val payload = HealthConnectManager.readTodayAndRecentMetrics(ctx, backfillDays = safeBackfill)
                val importedWeights = HealthConnectManager.applyPayloadToRepository(payload, repository)
                val backfilledDaysCount = payload.backfillDaysMetrics.size
                if (isBackfillRun) {
                    hcPrefs.setInitialHistoryImported(true)
                }

                val currentProfile = repository.profileFlow.first()
                if (currentProfile != null && !currentProfile.healthConnectEnabled) {
                    repository.saveProfile(currentProfile.copy(healthConnectEnabled = true))
                }

                val isEn = isEnglish()
                val timeStr = SimpleDateFormat("HH:mm", if (isEn) Locale.US else Locale.FRANCE).format(Date(payload.syncedAtMs))
                val backfillMsg = if (isBackfillRun) {
                    if (backfilledDaysCount > 0 || importedWeights > 0) {
                        if (isEn) {
                            "History imported (${safeBackfill}d): $backfilledDaysCount active day(s), $importedWeights weigh-in(s)."
                        } else {
                            "Historique importé ($safeBackfill j) : $backfilledDaysCount j synchronisés, $importedWeights pesée(s)."
                        }
                    } else {
                        if (isEn) {
                            "No earlier data available in the last $safeBackfill days."
                        } else {
                            "Aucune donnée antérieure disponible sur les $safeBackfill derniers jours."
                        }
                    }
                } else _healthConnectState.value.backfillSummary

                _healthConnectState.value = _healthConnectState.value.copy(
                    availability = HealthConnectAvailability.AVAILABLE,
                    permissionGranted = true,
                    enabledByUser = true,
                    writeNutritionGranted = HealthConnectManager.PERM_WRITE_NUTRITION in grantedPermissions,
                    writeNutritionEnabled = (HealthConnectManager.PERM_WRITE_NUTRITION in grantedPermissions) && hcPrefs.isWriteMealsEnabled(),
                    backgroundSyncGranted = HealthConnectManager.PERM_READ_BACKGROUND in grantedPermissions,
                    backgroundSyncEnabled = (HealthConnectManager.PERM_READ_BACKGROUND in grantedPermissions) && hcPrefs.isBackgroundSyncEnabled(),
                    historyReadGranted = HealthConnectManager.PERM_READ_HISTORY in grantedPermissions,
                    isSyncing = false,
                    isBackfilling = false,
                    hasDataInWindow = payload.hasDataInWindow,
                    hasHistoricalData = payload.hasHistoricalData,
                    lastSyncedAtMs = payload.syncedAtMs,
                    lastSyncedTimeShort = timeStr,
                    lastSyncError = null,
                    todaySteps = payload.todaySteps,
                    todayActiveKcal = payload.todayActiveCaloriesKcal,
                    todayWorkoutMinutes = payload.todayCardioMinutes,
                    todaySleepHours = payload.todaySleepHours,
                    todayHydrationMl = payload.todayHydrationMl,
                    importedWeightCount = importedWeights,
                    primaryStepSourceLabel = HealthConnectManager.formatOriginLabel(payload.primaryStepOriginPackage),
                    rawStepsRecordCount = payload.rawStepsRecordCount,
                    backfillSummary = backfillMsg
                )
                SteadyPaceSummaryWidgetProvider.requestUpdate(ctx)
                notificationStore.clearHealthConnectFailure()
                SteadyPaceNotificationManager.cancel(getApplication(), NotificationType.HEALTH_CONNECT_PAUSED)
                val activeStrings = stringsFor(currentProfile?.appLanguage ?: uiState.value.profile?.appLanguage ?: AppLanguage.FR)
                val neutralMode = currentProfile?.neutralWellnessMode == true
                if (!silent) {
                    _statusBanner.value = if (isBackfillRun) {
                        backfillMsg ?: if (isEn) "History import complete." else "Synchronisation historique terminée."
                    } else {
                        activeStrings.hcRefreshedBanner(
                            steps = payload.todaySteps,
                            activeKcal = payload.todayActiveCaloriesKcal,
                            neutralMode = neutralMode
                        )
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Health Connect permission missing during sync", e)
                notificationStore.recordHealthConnectFailure(System.currentTimeMillis())
                val errStrings = stringsFor(uiState.value.profile?.appLanguage ?: AppLanguage.FR)
                _healthConnectState.value = _healthConnectState.value.copy(
                    permissionGranted = false,
                    isSyncing = false,
                    isBackfilling = false,
                    lastSyncError = errStrings.hcErrorPermissionsMissing
                )
            } catch (e: HealthConnectException) {
                Log.w(TAG, "Health Connect sync error: ${e.code}", e)
                if (e.code == HealthConnectErrorCode.PERMISSIONS_MISSING) {
                    notificationStore.recordHealthConnectFailure(System.currentTimeMillis())
                }
                val errStrings = stringsFor(uiState.value.profile?.appLanguage ?: AppLanguage.FR)
                _healthConnectState.value = _healthConnectState.value.copy(
                    permissionGranted = e.code != HealthConnectErrorCode.PERMISSIONS_MISSING && _healthConnectState.value.permissionGranted,
                    isSyncing = false,
                    isBackfilling = false,
                    lastSyncError = when (e.code) {
                        HealthConnectErrorCode.UNAVAILABLE -> errStrings.hcErrorUnavailable
                        HealthConnectErrorCode.PERMISSIONS_MISSING -> errStrings.hcErrorPermissionsMissing
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Health Connect sync failed", e)
                val errStrings = stringsFor(uiState.value.profile?.appLanguage ?: AppLanguage.FR)
                _healthConnectState.value = _healthConnectState.value.copy(
                    isSyncing = false,
                    isBackfilling = false,
                    lastSyncError = errStrings.hcErrorReadFailed(e.localizedMessage)
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Optional FOSS BYOK AI Settings & Meal Parsing
    // -------------------------------------------------------------------------

    fun updateByokConfig(transform: (ByokAiConfig) -> ByokAiConfig) {
        byokStore.update(transform)
        _byokTestState.value = ByokTestUiState.Idle
    }

    fun selectByokProvider(provider: ByokProvider) {
        byokStore.selectProvider(provider)
        _byokTestState.value = ByokTestUiState.Idle
    }

    fun clearByokApiKey() {
        byokStore.clearApiKey()
        _byokTestState.value = ByokTestUiState.Idle
        _statusBanner.value = if (isEnglish()) "Local API key cleared." else "Clé API locale effacée."
    }

    fun testByokConnection() {
        val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
        val cfg = byokStore.current()
        viewModelScope.launch {
            _byokTestState.value = ByokTestUiState.Testing
            val result = aiEngine.testConnection(cfg, lang)
            _byokTestState.value = if (result.success) {
                ByokTestUiState.Success(result.message)
            } else {
                ByokTestUiState.Error(result.message)
            }
        }
    }

    fun estimateMealWithGemini(
        description: String,
        photoUri: Uri?,
        mealType: MealType,
        sourceDraftId: Long? = null
    ) {
        val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
        val isEn = lang == AppLanguage.EN
        if (description.isBlank() && photoUri == null) {
            _mealParseState.value = MealParseUiState.Error(
                if (isEn) "Describe your meal or select a photo."
                else "Décrivez votre repas ou sélectionnez une photo."
            )
            return
        }
        if (!byokStore.current().isReadyForNetworkCalls) {
            _mealParseState.value = MealParseUiState.Error(
                if (isEn) {
                    "External AI (BYOK) is disabled by default in FOSS mode. Enable it in Settings → Optional AI (BYOK) with your own key, or use the local CIQUAL / Open Food Facts search."
                } else {
                    "L'IA externe (BYOK) est désactivée par défaut en version FOSS. Activez-la dans Paramètres → Assistant IA optionnel (BYOK) avec votre propre clé, ou utilisez CIQUAL / Open Food Facts."
                }
            )
            return
        }
        viewModelScope.launch {
            _mealParseState.value = MealParseUiState.Loading
            try {
                val bitmap = photoUri?.let { decodeScaledBitmap(it) }
                val neutralMode = uiState.value.profile?.neutralWellnessMode == true
                val estimate = aiEngine.parseMeal(
                    description = description.trim().take(500),
                    photo = bitmap,
                    lang = lang,
                    neutralMode = neutralMode
                )
                _mealParseState.value = MealParseUiState.Review(
                    estimate = estimate,
                    mealType = mealType,
                    sourceDraftId = sourceDraftId
                )
            } catch (e: ByokNotConfiguredException) {
                _mealParseState.value = MealParseUiState.Error(
                    e.message ?: if (isEn) "BYOK AI is not configured." else "L'IA BYOK n'est pas configurée."
                )
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "BYOK meal parse timed out", e)
                _mealParseState.value = MealParseUiState.Error(
                    if (isEn) "AI analysis timed out. You can save this meal as an offline draft and retry later."
                    else "L'analyse IA a expiré. Sauvegardez ce repas en brouillon pour réessayer plus tard."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "BYOK meal parse failed", e)
                _mealParseState.value = MealParseUiState.Error(
                    e.localizedMessage ?: if (isEn) "AI meal analysis failed." else "Échec de l'analyse IA du repas."
                )
            }
        }
    }

    fun dismissMealParse() {
        _mealParseState.value = MealParseUiState.Idle
    }

    fun fetchFoodAutocomplete(query: String) {
        val cleaned = query.trim()
        autocompleteJob?.cancel()
        if (cleaned.length < 2) {
            _autocompleteSuggestions.value = emptyList()
            _isAutocompleteLoading.value = false
            return
        }
        autocompleteJob = viewModelScope.launch {
            _isAutocompleteLoading.value = true
            var localMatches: List<OpenFoodFactsProduct> = emptyList()
            try {
                repository.ensureCiqualSeeded(getApplication())
                localMatches = repository.searchLocalFoodCatalog(cleaned, limit = 8)
                if (localMatches.isNotEmpty()) {
                    _autocompleteSuggestions.value = localMatches
                }
                val isBarcodeInput = cleaned.length in 8..14 && cleaned.all { it.isDigit() }
                if (isBarcodeInput && (localMatches.isNotEmpty() || !BarcodeValidator.isValid(cleaned))) {
                    return@launch
                }
                val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
                val remoteSuggestions = OpenFoodFactsService.searchProducts(cleaned, pageSize = 8, lang = lang)
                if (remoteSuggestions.isNotEmpty()) {
                    repository.cacheOpenFoodFactsProducts(remoteSuggestions)
                }
                val frequentMeals = repository.getTopLoggedMealFrequencies(limit = 50)
                _autocompleteSuggestions.value = mergeAndRankFoodCatalogResults(
                    local = localMatches,
                    remote = remoteSuggestions,
                    query = cleaned,
                    limit = 8,
                    frequentNormalizedNames = frequentMeals
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Autocomplete network fallback to local Room catalog: ${e.message}")
                _autocompleteSuggestions.value = localMatches
            } finally {
                _isAutocompleteLoading.value = false
            }
        }
    }

    fun dismissAutocomplete() {
        autocompleteJob?.cancel()
        _autocompleteSuggestions.value = emptyList()
        _isAutocompleteLoading.value = false
    }

    fun consumePendingBarcodeProduct() {
        _pendingBarcodeProduct.value = null
    }

    fun dismissBarcodeLookupState() {
        _barcodeLookupState.value = BarcodeLookupUiState.Idle
    }

    fun saveLocalBarcodeProduct(product: OpenFoodFactsProduct) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                repository.saveLocalBarcodeProduct(product)
            }
            _barcodeLookupState.value = BarcodeLookupUiState.FoundInRoom(saved)
            _onlineFoodState.value = OnlineFoodSearchState(
                query = saved.code,
                isLoading = false,
                items = listOf(saved),
                hasSearched = true,
                errorMessage = null,
                isOfflineFallback = false
            )
            _pendingBarcodeProduct.value = saved
            _statusBanner.value = if (isEnglish()) {
                "Local entry saved in Room (${saved.name})."
            } else {
                "Fiche locale enregistrée dans Room (${saved.name})."
            }
        }
    }

    fun lookupBarcode(barcode: String) {
        val validation = BarcodeValidator.validate(barcode)
        val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
        val strings = stringsFor(lang)
        if (validation !is BarcodeValidationResult.Valid) {
            _barcodeLookupState.value = BarcodeLookupUiState.Idle
            val msg = when (validation) {
                is BarcodeValidationResult.InvalidChecksum -> strings.barcodeChecksumError
                is BarcodeValidationResult.InvalidLength -> strings.barcodeInvalidHint
                is BarcodeValidationResult.Valid -> ""
            }
            _onlineFoodState.value = _onlineFoodState.value.copy(
                query = validation.normalizedDigits,
                isLoading = false,
                errorMessage = msg,
                isOfflineFallback = false
            )
            return
        }
        val cleanCode = validation.normalizedDigits
        dismissAutocomplete()
        onlineSearchJob?.cancel()
        onlineSearchJob = viewModelScope.launch {
            _barcodeLookupState.value = BarcodeLookupUiState.Loading(cleanCode)
            _onlineFoodState.value = _onlineFoodState.value.copy(
                query = cleanCode,
                isLoading = true,
                errorMessage = null,
                isOfflineFallback = false
            )
            try {
                repository.ensureCiqualSeeded(getApplication())
                val cached = repository.findCachedProductByBarcode(cleanCode)
                if (cached != null) {
                    _barcodeLookupState.value = BarcodeLookupUiState.FoundInRoom(cached)
                    _onlineFoodState.value = OnlineFoodSearchState(
                        query = cleanCode,
                        isLoading = false,
                        items = listOf(cached),
                        hasSearched = true,
                        errorMessage = null,
                        isOfflineFallback = false
                    )
                    _pendingBarcodeProduct.value = cached
                    return@launch
                }

                val remote = OpenFoodFactsService.fetchByBarcode(cleanCode, lang = lang)
                if (remote.isNotEmpty()) {
                    val found = remote.first()
                    repository.cacheOpenFoodFactsProducts(remote)
                    _barcodeLookupState.value = BarcodeLookupUiState.FoundOnline(found)
                    _pendingBarcodeProduct.value = found
                    _onlineFoodState.value = OnlineFoodSearchState(
                        query = cleanCode,
                        isLoading = false,
                        items = remote,
                        hasSearched = true,
                        errorMessage = null,
                        isOfflineFallback = false
                    )
                } else {
                    _barcodeLookupState.value = BarcodeLookupUiState.UnknownOnOpenFoodFacts(cleanCode)
                    _onlineFoodState.value = OnlineFoodSearchState(
                        query = cleanCode,
                        isLoading = false,
                        items = emptyList(),
                        hasSearched = true,
                        errorMessage = null,
                        isOfflineFallback = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Barcode lookup network failure for $cleanCode: ${e.message}")
                val reason = e.localizedMessage ?: if (lang == AppLanguage.EN) {
                    "Network unreachable."
                } else {
                    "Réseau indisponible."
                }
                val isNetworkIssue = e is OpenFoodFactsNetworkException || e is IOException || e is TimeoutCancellationException
                if (isNetworkIssue) {
                    _barcodeLookupState.value = BarcodeLookupUiState.OfflineNotInRoom(
                        code = cleanCode,
                        reason = reason
                    )
                    _onlineFoodState.value = OnlineFoodSearchState(
                        query = cleanCode,
                        isLoading = false,
                        items = emptyList(),
                        hasSearched = true,
                        errorMessage = null,
                        isOfflineFallback = true
                    )
                } else {
                    _barcodeLookupState.value = BarcodeLookupUiState.Idle
                    _onlineFoodState.value = _onlineFoodState.value.copy(
                        query = cleanCode,
                        isLoading = false,
                        errorMessage = reason,
                        isOfflineFallback = false
                    )
                }
            }
        }
    }

    fun searchOpenFoodFacts(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) {
            _onlineFoodState.value = _onlineFoodState.value.copy(
                errorMessage = if (isEnglish()) {
                    "Enter at least 2 characters or a barcode."
                } else {
                    "Saisissez au moins 2 caractères ou un code-barres."
                }
            )
            return
        }
        if (cleaned.length in 8..14 && cleaned.all { it.isDigit() }) {
            lookupBarcode(cleaned)
            return
        }
        _barcodeLookupState.value = BarcodeLookupUiState.Idle
        dismissAutocomplete()
        onlineSearchJob?.cancel()
        onlineSearchJob = viewModelScope.launch {
            _onlineFoodState.value = _onlineFoodState.value.copy(
                query = cleaned,
                isLoading = true,
                errorMessage = null,
                isOfflineFallback = false
            )
            var localMatches: List<OpenFoodFactsProduct> = emptyList()
            try {
                repository.ensureCiqualSeeded(getApplication())
                localMatches = repository.searchLocalFoodCatalog(cleaned, limit = 20)
                if (localMatches.isNotEmpty()) {
                    // Instant local display while remote Open Food Facts loads
                    _onlineFoodState.value = OnlineFoodSearchState(
                        query = cleaned,
                        isLoading = true,
                        items = localMatches,
                        hasSearched = true,
                        errorMessage = null,
                        isOfflineFallback = false
                    )
                }

                val lang = uiState.value.profile?.appLanguage ?: AppLanguage.FR
                val remoteResults = OpenFoodFactsService.searchProducts(cleaned, pageSize = 20, lang = lang)
                if (remoteResults.isNotEmpty()) {
                    repository.cacheOpenFoodFactsProducts(remoteResults)
                }
                val frequentMeals = repository.getTopLoggedMealFrequencies(limit = 50)
                val merged = mergeAndRankFoodCatalogResults(
                    local = localMatches,
                    remote = remoteResults,
                    query = cleaned,
                    limit = 25,
                    frequentNormalizedNames = frequentMeals
                )
                _onlineFoodState.value = OnlineFoodSearchState(
                    query = cleaned,
                    isLoading = false,
                    items = merged,
                    hasSearched = true,
                    errorMessage = null,
                    isOfflineFallback = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Open Food Facts search failed", e)
                if (localMatches.isNotEmpty()) {
                    _onlineFoodState.value = OnlineFoodSearchState(
                        query = cleaned,
                        isLoading = false,
                        items = localMatches,
                        hasSearched = true,
                        errorMessage = null,
                        isOfflineFallback = true
                    )
                } else {
                    _onlineFoodState.value = _onlineFoodState.value.copy(
                        query = cleaned,
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: if (isEnglish()) "Online search unavailable." else "Recherche en ligne indisponible.",
                        isOfflineFallback = false
                    )
                }
            }
        }
    }

    fun clearOnlineFoodSearch() {
        onlineSearchJob?.cancel()
        dismissAutocomplete()
        _barcodeLookupState.value = BarcodeLookupUiState.Idle
        _onlineFoodState.value = OnlineFoodSearchState()
    }

    fun sendCoachMessage(userText: String) {
        val trimmed = userText.trim().take(1000)
        if (trimmed.isEmpty() || _coachState.value.isLoading) return

        val previousHistory = _coachState.value.messages
        val userMsg = CoachChatMessage(id = UUID.randomUUID().toString(), isUser = true, text = trimmed)

        _coachState.value = _coachState.value.copy(
            messages = previousHistory + userMsg,
            streamingText = null,
            isLoading = true,
            errorMessage = null
        )

        viewModelScope.launch {
            val snap = uiState.value
            val rolling7d = withContext(Dispatchers.IO) {
                runCatching { repository.getSevenDayRollingSummary(currentEpochDay()) }.getOrNull()
            }
            val dailyContext = if (snap.profile != null && snap.adaptiveTdee != null) {
                CoachDailyContext.fromState(
                    profile = snap.profile,
                    adaptive = snap.adaptiveTdee,
                    todayLog = snap.todayLog,
                    todayMeals = snap.todayMeals,
                    smoothedWeights = snap.smoothedWeights,
                    plateauAnalysis = snap.plateauAnalysis,
                    rolling7d = rolling7d
                )
            } else null

            // Default 100% local-first FOSS mode: serve deterministic EBM Coach with zero network calls
            if (!byokStore.current().isReadyForNetworkCalls) {
                val localReply = LocalCoachFallbackEngine.buildOfflineOrQuotaReply(
                    dailyContext = dailyContext,
                    safetyAlerts = snap.safetyAlerts,
                    userMessage = trimmed,
                    reason = LocalCoachFallbackReason.LOCAL_DEFAULT
                )
                val botMsg = CoachChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = localReply.cleanText,
                    quickActions = localReply.quickActions,
                    suggestedMealDraft = localReply.suggestedMealDraft
                )
                _coachState.value = _coachState.value.copy(
                    messages = _coachState.value.messages + botMsg,
                    streamingText = null,
                    isLoading = false,
                    errorMessage = null
                )
                return@launch
            }

            try {
                val parsedReply = aiEngine.streamCoachReply(
                    history = previousHistory,
                    userMessage = trimmed,
                    dailyContext = dailyContext,
                    onChunk = { partial ->
                        _coachState.value = _coachState.value.copy(streamingText = partial)
                    }
                )
                val botMsg = CoachChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = parsedReply.cleanText,
                    quickActions = parsedReply.quickActions,
                    suggestedMealDraft = parsedReply.suggestedMealDraft
                )
                _coachState.value = _coachState.value.copy(
                    messages = _coachState.value.messages + botMsg,
                    streamingText = null,
                    isLoading = false,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "BYOK coach unavailable; serving 100% local deterministic fallback", e)
                val reason = when {
                    e is AiQuotaExceededException -> LocalCoachFallbackReason.QUOTA_EXCEEDED
                    e is AiRemoteHttpException && e.statusCode == 429 -> LocalCoachFallbackReason.QUOTA_EXCEEDED
                    e is TimeoutCancellationException -> LocalCoachFallbackReason.TIMEOUT_OR_TRANSIENT
                    e is IOException || e.cause is IOException -> LocalCoachFallbackReason.OFFLINE
                    else -> LocalCoachFallbackReason.OFFLINE
                }
                val fallbackReply = LocalCoachFallbackEngine.buildOfflineOrQuotaReply(
                    dailyContext = dailyContext,
                    safetyAlerts = snap.safetyAlerts,
                    userMessage = trimmed,
                    reason = reason
                )
                val botMsg = CoachChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = fallbackReply.cleanText,
                    quickActions = fallbackReply.quickActions,
                    suggestedMealDraft = fallbackReply.suggestedMealDraft
                )
                _coachState.value = _coachState.value.copy(
                    messages = _coachState.value.messages + botMsg,
                    streamingText = null,
                    isLoading = false,
                    errorMessage = null
                )
            }
        }
    }

    fun exportData(asCsv: Boolean) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val snapshot = repository.snapshotAllForExport()
                    LocalExportManager.writeExportFile(getApplication(), snapshot, asCsv)
                }
                _lastExportResult.value = result
                notificationStore.recordExportCompleted(currentEpochDay())
                _inAppSnoozeTick.value = System.currentTimeMillis()
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                _statusBanner.value = if (isEnglish()) {
                    "Export failed: ${e.localizedMessage ?: "local error"}"
                } else {
                    "Échec de l'export : ${e.localizedMessage ?: "erreur locale"}"
                }
            }
        }
    }

    /**
     * Storage Access Framework (CreateDocument) direct local export to user-selected URI.
     */
    fun exportDataToUri(uri: Uri, asCsv: Boolean) {
        viewModelScope.launch {
            try {
                val bytesWritten = withContext(Dispatchers.IO) {
                    val snapshot = repository.snapshotAllForExport()
                    LocalExportManager.writeExportToUri(getApplication(), uri, snapshot, asCsv)
                }
                notificationStore.recordExportCompleted(currentEpochDay())
                _inAppSnoozeTick.value = System.currentTimeMillis()
                val fmt = if (asCsv) "CSV" else "JSON"
                val kb = ((bytesWritten / 1024.0) * 10.0).roundToInt() / 10.0
                _statusBanner.value = if (isEnglish()) {
                    "Saved $fmt backup locally ($kb KB)."
                } else {
                    "Sauvegarde $fmt enregistrée localement ($kb Ko)."
                }
            } catch (e: Exception) {
                Log.e(TAG, "SAF export failed", e)
                _statusBanner.value = if (isEnglish()) {
                    "Could not save file: ${e.localizedMessage ?: "local error"}"
                } else {
                    "Impossible d'enregistrer le fichier : ${e.localizedMessage ?: "erreur locale"}"
                }
            }
        }
    }

    /**
     * Storage Access Framework (OpenDocument) JSON backup preview before importing into Room.
     */
    fun previewBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    LocalExportManager.readBackupFromUri(getApplication(), uri)
                }
                _pendingImportPreview.value = payload
            } catch (e: Exception) {
                Log.w(TAG, "SAF backup read failed", e)
                _statusBanner.value = if (isEnglish()) {
                    "Invalid JSON backup file: ${e.localizedMessage ?: "unrecognized format"}"
                } else {
                    "Fichier de sauvegarde JSON invalide : ${e.localizedMessage ?: "format non reconnu"}"
                }
            }
        }
    }

    fun confirmImportBackup(replaceExisting: Boolean) {
        val payload = _pendingImportPreview.value ?: return
        _pendingImportPreview.value = null
        viewModelScope.launch {
            try {
                val importedCount = withContext(Dispatchers.IO) {
                    repository.importBackup(payload, replaceExisting)
                }
                SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
                _statusBanner.value = if (isEnglish()) {
                    "Imported $importedCount record(s) into local storage."
                } else {
                    "$importedCount élément(s) importé(s) dans votre base locale."
                }
            } catch (e: Exception) {
                Log.e(TAG, "Room backup import failed", e)
                _statusBanner.value = if (isEnglish()) {
                    "Import failed: ${e.localizedMessage ?: "local error"}"
                } else {
                    "Échec de l'import : ${e.localizedMessage ?: "erreur locale"}"
                }
            }
        }
    }

    fun dismissImportPreview() {
        _pendingImportPreview.value = null
    }

    fun clearExportResult() {
        _lastExportResult.value = null
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun deleteAllLocalData() {
        viewModelScope.launch {
            val isEn = isEnglish()
            withContext(Dispatchers.IO) {
                LocalExportManager.purgeExportCache(getApplication())
            }
            repository.deleteAllLocalData()
            OpenFoodFactsService.clearCache()
            byokStore.clearAll()
            _byokTestState.value = ByokTestUiState.Idle
            hcPrefs.clearAll()
            HealthConnectSyncScheduler.cancel(getApplication())
            notificationStore.clearAll()
            SteadyPaceNotificationManager.cancelAll(getApplication())
            SteadyPaceNotificationScheduler.cancelAll(getApplication())
            SteadyPaceSummaryWidgetProvider.requestUpdate(getApplication())
            _inAppSnoozeTick.value = System.currentTimeMillis()
            _coachState.value = CoachUiState()
            _mealParseState.value = MealParseUiState.Idle
            _onlineFoodState.value = OnlineFoodSearchState()
            _barcodeLookupState.value = BarcodeLookupUiState.Idle
            _pendingMealDraftText.value = null
            _pendingImportPreview.value = null
            _lastExportResult.value = null
            _statusBanner.value = if (isEn) {
                "All local data has been permanently deleted."
            } else {
                "Toutes les données locales ont été supprimées."
            }
        }
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        if (!isAllowedPhotoUri(uri)) {
            Log.w(TAG, "Blocked non-content URI scheme for meal photo decode: ${uri.scheme}")
            return@withContext null
        }
        val resolver = getApplication<Application>().contentResolver
        val maxSide = 1024
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val srcW = info.size.width.coerceAtLeast(1)
                val srcH = info.size.height.coerceAtLeast(1)
                val scale = min(1f, maxSide.toFloat() / maxOf(srcW, srcH).toFloat())
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (srcW * scale).roundToInt().coerceAtLeast(1),
                        (srcH * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext null
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null

            var sampleSize = 1
            while ((srcW / sampleSize) > maxSide * 2 || (srcH / sampleSize) > maxSide * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val scale = min(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
            if (scale < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        }
    }

    private data class CoreHealthSnapshot(
        val profile: UserProfile?,
        val meals: List<MealEntry>,
        val weights: List<WeightEntry>,
        val waists: List<WaistEntry>,
        val logs: List<DailyLog>
    )
}
