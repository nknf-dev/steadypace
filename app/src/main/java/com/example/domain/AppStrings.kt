package com.example.domain

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.R
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

const val OFFICIAL_APP_TITLE = "SteadyPace: Gentle Weight & Meal Coach"

/**
 * Supported interface languages in strict left-to-right display order:
 * 1. English (default / first choice)
 * 2. Français (second choice)
 * 3. Español (third choice)
 */
enum class AppLanguage(val code: String, val nativeLabel: String) {
    EN("en", "English"),
    FR("fr", "Français"),
    ES("es", "Español");

    fun toLocale(): Locale = when (this) {
        EN -> Locale.ENGLISH
        FR -> Locale.FRENCH
        ES -> Locale.forLanguageTag("es")
    }

    companion object {
        fun fromCode(code: String?): AppLanguage = when (code?.lowercase(Locale.ROOT)?.trim()) {
            "fr" -> FR
            "es" -> ES
            else -> EN
        }

        fun detectDeviceDefault(): AppLanguage {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            return when {
                lang.startsWith("fr") -> FR
                lang.startsWith("es") -> ES
                else -> EN
            }
        }
    }
}

/**
 * Resolves localized strings strictly from isolated Android resource buckets:
 * - `res/values/strings.xml` (English default)
 * - `res/values-fr/strings.xml` (French)
 * - `res/values-es/strings.xml` (Spanish)
 */
object AppResourceStrings {
    @Volatile
    private var appContext: Context? = null
    private val cachedContexts = ConcurrentHashMap<AppLanguage, Context>()

    fun bind(context: Context) {
        val applicationContext = context.applicationContext ?: context
        if (appContext !== applicationContext) {
            appContext = applicationContext
            cachedContexts.clear()
        }
    }

    fun localizedContext(lang: AppLanguage, baseContext: Context? = null): Context {
        if (baseContext != null && appContext == null) {
            bind(baseContext)
        }
        val base = appContext ?: baseContext
            ?: error("AppResourceStrings is not bound to an Android Context.")
        return cachedContexts.getOrPut(lang) {
            val config = Configuration(base.resources.configuration)
            config.setLocale(lang.toLocale())
            base.createConfigurationContext(config)
        }
    }

    fun getString(
        lang: AppLanguage,
        @StringRes resId: Int,
        vararg formatArgs: Any,
        context: Context? = null
    ): String {
        val localized = localizedContext(lang, context)
        return if (formatArgs.isEmpty()) {
            localized.getString(resId)
        } else {
            localized.getString(resId, *formatArgs)
        }
    }
}

fun BiologicalSex.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        BiologicalSex.FEMALE -> R.string.sex_female
        BiologicalSex.MALE -> R.string.sex_male
        BiologicalSex.NEUTRAL -> R.string.sex_neutral
    }
)

fun ActivityLevel.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        ActivityLevel.SEDENTARY -> R.string.activity_sedentary
        ActivityLevel.LIGHT -> R.string.activity_light
        ActivityLevel.MODERATE -> R.string.activity_moderate
        ActivityLevel.ACTIVE -> R.string.activity_active
        ActivityLevel.VERY_ACTIVE -> R.string.activity_very_active
    }
)

fun ActivityLevel.description(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        ActivityLevel.SEDENTARY -> R.string.activity_sedentary_desc
        ActivityLevel.LIGHT -> R.string.activity_light_desc
        ActivityLevel.MODERATE -> R.string.activity_moderate_desc
        ActivityLevel.ACTIVE -> R.string.activity_active_desc
        ActivityLevel.VERY_ACTIVE -> R.string.activity_very_active_desc
    }
)

fun ActivityDataSource.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        ActivityDataSource.MANUAL -> R.string.source_manual
        ActivityDataSource.HEALTH_CONNECT -> R.string.source_health_connect
    }
)

fun DeficitDifficulty.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        DeficitDifficulty.MAINTENANCE -> R.string.difficulty_maintenance
        DeficitDifficulty.EASY_SUSTAINABLE -> R.string.difficulty_easy
        DeficitDifficulty.MODERATE -> R.string.difficulty_moderate
        DeficitDifficulty.DIFFICULT -> R.string.difficulty_difficult
        DeficitDifficulty.VERY_STRICT -> R.string.difficulty_very_strict
    }
)

fun DeficitDifficulty.shortHint(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        DeficitDifficulty.MAINTENANCE -> R.string.difficulty_maintenance_hint
        DeficitDifficulty.EASY_SUSTAINABLE -> R.string.difficulty_easy_hint
        DeficitDifficulty.MODERATE -> R.string.difficulty_moderate_hint
        DeficitDifficulty.DIFFICULT -> R.string.difficulty_difficult_hint
        DeficitDifficulty.VERY_STRICT -> R.string.difficulty_very_strict_hint
    }
)

fun ChecklistHabit.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        ChecklistHabit.WATER -> R.string.habit_water
        ChecklistHabit.CALORIE_BUDGET -> R.string.habit_calorie_budget
        ChecklistHabit.STEPS_ACTIVITY -> R.string.habit_steps_activity
        ChecklistHabit.MORNING_WEIGH_IN -> R.string.habit_morning_weigh_in
    }
)

fun DietaryPreference.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        DietaryPreference.OMNIVORE -> R.string.diet_omnivore
        DietaryPreference.MEDITERRANEAN -> R.string.diet_mediterranean
        DietaryPreference.PESCATARIAN -> R.string.diet_pescatarian
        DietaryPreference.VEGETARIAN -> R.string.diet_vegetarian
        DietaryPreference.VEGAN -> R.string.diet_vegan
        DietaryPreference.HIGH_PROTEIN -> R.string.diet_high_protein
    }
)

fun ThemeMode.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
)

fun MealType.label(lang: AppLanguage): String = AppResourceStrings.getString(
    lang,
    when (this) {
        MealType.BREAKFAST -> R.string.meal_breakfast
        MealType.LUNCH -> R.string.meal_lunch
        MealType.DINNER -> R.string.meal_dinner
        MealType.SNACK -> R.string.meal_snack
    }
)

/**
 * Resource-backed string facade for the active [AppLanguage].
 * Every string is loaded strictly from `res/values/`, `res/values-fr/`, or `res/values-es/`.
 */
class AppStrings(
    val lang: AppLanguage,
    private val ctx: Context
) {
    private fun str(@StringRes id: Int): String = ctx.getString(id)
    private fun str(@StringRes id: Int, vararg args: Any): String = ctx.getString(id, *args)

    // Navigation tabs
    val tabHome: String get() = str(R.string.tab_home)
    val tabMeals: String get() = str(R.string.tab_meals)
    val tabTracking: String get() = str(R.string.tab_tracking)
    val tabCoach: String get() = str(R.string.tab_coach)

    // Common actions & units
    val today: String get() = str(R.string.today)
    val save: String get() = str(R.string.save)
    val cancel: String get() = str(R.string.cancel)
    val add: String get() = str(R.string.add)
    val delete: String get() = str(R.string.delete)
    val retry: String get() = str(R.string.retry)
    val back: String get() = str(R.string.back)
    val close: String get() = str(R.string.close)
    val share: String get() = str(R.string.share)
    val understood: String get() = str(R.string.understood)
    val settingsCd: String get() = str(R.string.settings_cd)
    val prevDayCd: String get() = str(R.string.prev_day_cd)
    val nextDayCd: String get() = str(R.string.next_day_cd)
    val pickDateCd: String get() = str(R.string.pick_date_cd)
    val clearCd: String get() = str(R.string.clear_cd)
    val protShort: String get() = str(R.string.prot_short)
    val carbsShort: String get() = str(R.string.carbs_short)
    val fatShort: String get() = str(R.string.fat_short)
    val fiberShort: String get() = str(R.string.fiber_short)
    val daySuffixShort: String get() = str(R.string.day_suffix_short)
    val kcalPerDayShort: String get() = str(R.string.kcal_per_day_short)
    val kcalPerDayLong: String get() = str(R.string.kcal_per_day_long)
    val perDaySpaced: String get() = str(R.string.per_day_spaced)
    val stepsUnit: String get() = str(R.string.steps_unit)
    val activeKcalUnit: String get() = str(R.string.active_kcal_unit)
    val mealsUnit: String get() = str(R.string.meals_unit)
    val colonSeparator: String get() = str(R.string.colon_separator)
    val aiBadgeSuffix: String get() = str(R.string.ai_badge_suffix)
    val defaultUserName: String get() = str(R.string.default_user_name)
    val manualMealDefaultName: String get() = str(R.string.manual_meal_default_name)
    fun barcodeProductPrompt(code: String): String = str(R.string.barcode_product_prompt, code)
    fun moreInfoCd(title: String): String = str(R.string.more_info_cd, title)

    // Dashboard / Home
    val greetingPrefix: String get() = str(R.string.greeting_prefix)
    val neutralWellnessBadge: String get() = str(R.string.neutral_wellness_badge)
    val wellnessTodayTitle: String get() = str(R.string.wellness_today_title)
    fun mealsLoggedCount(n: Int): String = str(R.string.meals_logged_count, n)
    val dailyKcalGoal: String get() = str(R.string.daily_kcal_goal)
    val kcalRemaining: String get() = str(R.string.kcal_remaining)
    val kcalOverToday: String get() = str(R.string.kcal_over_today)
    val proteinLabel: String get() = str(R.string.protein_label)
    val fiberLabel: String get() = str(R.string.fiber_label)
    val hydrationLabel: String get() = str(R.string.hydration_label)
    val stepsLabel: String get() = str(R.string.steps_label)
    val activeLabel: String get() = str(R.string.active_label)
    val checklistTitle: String get() = str(R.string.checklist_title)
    val checklistAuto: String get() = str(R.string.checklist_auto)
    val checklistManual: String get() = str(R.string.checklist_manual)
    val checklistCompletedCd: String get() = str(R.string.checklist_completed_cd)
    val checklistPendingCd: String get() = str(R.string.checklist_pending_cd)
    val pinnedRuleTitle: String get() = str(R.string.pinned_rule_title)
    val trendsTitle: String get() = str(R.string.trends_title)
    val deltaEmaLabel: String get() = str(R.string.delta_ema_label)
    val day1Label: String get() = str(R.string.day1_label)
    val energyLabel: String get() = str(R.string.energy_label)
    val adherenceLabel: String get() = str(R.string.adherence_label)
    val plateauBanner: String get() = str(R.string.plateau_banner)

    // Health Connect
    val hcCardTitle: String get() = str(R.string.hc_card_title)
    val hcChecking: String get() = str(R.string.hc_checking)
    val hcUnavailable: String get() = str(R.string.hc_unavailable)
    val hcSyncing: String get() = str(R.string.hc_syncing)
    val hcPaused: String get() = str(R.string.hc_paused)
    val hcConnectCta: String get() = str(R.string.hc_connect_cta)
    val hcRefreshCd: String get() = str(R.string.hc_refresh_cd)
    val hcConnectDescription: String get() = str(R.string.hc_connect_description)
    val hcAlreadyGrantedPaused: String get() = str(R.string.hc_already_granted_paused)
    val hcReactivateBtn: String get() = str(R.string.hc_reactivate_btn)
    val hcConnectedPrefix: String get() = str(R.string.hc_connected_prefix)
    fun hcSyncedAt(t: String): String = str(R.string.hc_synced_at, t)
    val hcNoDataToday: String get() = str(R.string.hc_no_data_today)
    val hcHistoricalNotice: String get() = str(R.string.hc_historical_notice)
    val hcRefreshingBtn: String get() = str(R.string.hc_refreshing_btn)
    val hcRefreshBtn: String get() = str(R.string.hc_refresh_btn)
    val hcOpenSettingsCd: String get() = str(R.string.hc_open_settings_cd)
    val hcPauseCd: String get() = str(R.string.hc_pause_cd)
    val hcImport7d: String get() = str(R.string.hc_import_7d)
    val hcImport30d: String get() = str(R.string.hc_import_30d)
    val hcImport90d: String get() = str(R.string.hc_import_90d)
    val hcExportMealsTitle: String get() = str(R.string.hc_export_meals_title)
    val hcExportMealsSubtitle: String get() = str(R.string.hc_export_meals_subtitle)
    val hcBgSyncTitle: String get() = str(R.string.hc_bg_sync_title)
    val hcBgSyncSubtitle: String get() = str(R.string.hc_bg_sync_subtitle)
    val hcErrorUnavailable: String get() = str(R.string.hc_error_unavailable)
    val hcErrorPermissionsMissing: String get() = str(R.string.hc_error_permissions_missing)
    fun hcErrorReadFailed(detail: String?): String =
        str(R.string.hc_error_read_failed, detail ?: str(R.string.hc_error_internal))
    fun hcRefreshedBanner(steps: Int, activeKcal: Int, neutralMode: Boolean): String = if (neutralMode) {
        str(R.string.hc_refreshed_neutral, steps)
    } else {
        str(R.string.hc_refreshed_standard, steps, activeKcal)
    }
    val hcRationaleTitle: String get() = str(R.string.hc_rationale_title)
    val hcRationaleBody1: String get() = str(R.string.hc_rationale_body_1, OFFICIAL_APP_TITLE)
    val hcRationaleBody2: String get() = str(R.string.hc_rationale_body_2)
    val hcRationaleSettingsBtn: String get() = str(R.string.hc_rationale_settings_btn)

    // Repas / Meals
    val geminiTitle: String get() = str(R.string.gemini_title)
    val geminiInputLabel: String get() = str(R.string.gemini_input_label)
    val geminiPlaceholder: String get() = str(R.string.gemini_placeholder)
    val geminiPhotoBtn: String get() = str(R.string.gemini_photo_btn)
    val geminiChangePhotoBtn: String get() = str(R.string.gemini_change_photo_btn)
    val geminiCameraBtn: String get() = str(R.string.gemini_camera_btn)
    val geminiGalleryBtn: String get() = str(R.string.gemini_gallery_btn)
    val geminiRemovePhotoCd: String get() = str(R.string.gemini_remove_photo_cd)
    val geminiCameraUnavailable: String get() = str(R.string.gemini_camera_unavailable)
    val geminiEstimateBtn: String get() = str(R.string.gemini_estimate_btn)
    val geminiAnalyzingBtn: String get() = str(R.string.gemini_analyzing_btn)
    val geminiSaveDraftBtn: String get() = str(R.string.gemini_save_draft_btn)
    val byokChipLabel: String get() = str(R.string.byok_chip_label)
    val byokMealsDisabledNotice: String get() = str(R.string.byok_meals_disabled_notice)
    val offlineDraftsTitle: String get() = str(R.string.offline_drafts_title)
    val offlineDraftRetryBtn: String get() = str(R.string.offline_draft_retry_btn)
    val pendingLabel: String get() = str(R.string.pending_label)
    fun loggedMealsTitle(n: Int): String = str(R.string.logged_meals_title, n)
    val duplicateMealCd: String get() = str(R.string.duplicate_meal_cd)
    val deleteMealCd: String get() = str(R.string.delete_meal_cd)
    val searchFoodTitle: String get() = str(R.string.search_food_title)
    val searchPlaceholder: String get() = str(R.string.search_placeholder)
    val searchBtn: String get() = str(R.string.search_btn)
    val offSearching: String get() = str(R.string.off_searching)
    val offIdleHint: String get() = str(R.string.off_idle_hint)
    fun offNoResults(q: String): String = str(R.string.off_no_results, q)
    fun offResultsHint(n: Int): String = str(R.string.off_results_hint, n)
    val offFallbackGeminiBtn: String get() = str(R.string.off_fallback_gemini_btn)
    val offSaveOfflineDraftBtn: String get() = str(R.string.off_save_offline_draft_btn)
    val manualEntryBtn: String get() = str(R.string.manual_entry_btn)
    fun manualEntryTitle(mt: String): String = str(R.string.manual_entry_title, mt)
    val mealNameLabel: String get() = str(R.string.meal_name_label)
    val mealReviewTitle: String get() = str(R.string.meal_review_title)
    val confidencePrefix: String get() = str(R.string.confidence_prefix)
    val portionMode100g: String get() = str(R.string.portion_mode_100g)
    val portionModeServing: String get() = str(R.string.portion_mode_serving)
    val portionModeExact: String get() = str(R.string.portion_mode_exact)
    val portionGramsLabel: String get() = str(R.string.portion_grams_label)
    val portionReferencePrefix: String get() = str(R.string.portion_reference_prefix)
    val noMealsEmptyTitle: String get() = str(R.string.no_meals_empty_title)
    val noMealsEmptyHint: String get() = str(R.string.no_meals_empty_hint)

    // Barcode & local catalog
    val barcodeScanCd: String get() = str(R.string.barcode_scan_cd)
    val barcodeDialogTitle: String get() = str(R.string.barcode_dialog_title)
    val barcodeDialogHint: String get() = str(R.string.barcode_dialog_hint)
    val barcodeInputLabel: String get() = str(R.string.barcode_input_label)
    val barcodeInvalidHint: String get() = str(R.string.barcode_invalid_hint)
    val barcodeChecksumError: String get() = str(R.string.barcode_checksum_error)
    val barcodeNoCameraFallbackHint: String get() = str(R.string.barcode_no_camera_fallback_hint)
    val barcodeRecentCacheHeading: String get() = str(R.string.barcode_recent_cache_heading)
    val barcodeFoundInRoomBadge: String get() = str(R.string.barcode_found_in_room_badge)
    val barcodeOfflineTitle: String get() = str(R.string.barcode_offline_title)
    fun barcodeOfflineBody(code: String): String = str(R.string.barcode_offline_body, code)
    val barcodeUnknownTitle: String get() = str(R.string.barcode_unknown_title)
    fun barcodeUnknownBody(code: String): String = str(R.string.barcode_unknown_body, code)
    val createLocalFoodBtn: String get() = str(R.string.create_local_food_btn)
    val createLocalFoodDialogTitle: String get() = str(R.string.create_local_food_dialog_title)
    val localFoodSavedBadge: String get() = str(R.string.local_food_saved_badge)
    val brandOptionalLabel: String get() = str(R.string.brand_optional_label)
    val kcalPer100gLabel: String get() = str(R.string.kcal_per_100g_label)
    val servingGramsOptionalLabel: String get() = str(R.string.serving_grams_optional_label)
    val barcodeCameraScanBtn: String get() = str(R.string.barcode_camera_scan_btn)
    val barcodeLookupBtn: String get() = str(R.string.barcode_lookup_btn)
    val localCiqualBadge: String get() = str(R.string.local_ciqual_badge)
    val localCacheBadge: String get() = str(R.string.local_cache_badge)
    val offlineLocalFallbackNotice: String get() = str(R.string.offline_local_fallback_notice)
    val notFoundAiFallbackTitle: String get() = str(R.string.not_found_ai_fallback_title)
    val notFoundAiFallbackBody: String get() = str(R.string.not_found_ai_fallback_body)
    val estimateWithAiBtn: String get() = str(R.string.estimate_with_ai_btn)

    // Tracking / Suivi
    val trackingTitle: String get() = str(R.string.tracking_title)
    val weighInCardTitle: String get() = str(R.string.weigh_in_card_title)
    val weightKgLabel: String get() = str(R.string.weight_kg_label)
    val waistCmOptionalLabel: String get() = str(R.string.waist_cm_optional_label)
    val hydrationContextPrompt: String get() = str(R.string.hydration_context_prompt)
    val tagNone: String get() = str(R.string.tag_none)
    val tagSaltyMeal: String get() = str(R.string.tag_salty_meal)
    val tagIntenseWorkout: String get() = str(R.string.tag_intense_workout)
    val tagShortSleep: String get() = str(R.string.tag_short_sleep)
    val tagMenstrualCycle: String get() = str(R.string.tag_menstrual_cycle)
    val saveWeighInBtn: String get() = str(R.string.save_weigh_in_btn)
    val recentWeighInsTitle: String get() = str(R.string.recent_weigh_ins_title)
    val deleteWeighInCd: String get() = str(R.string.delete_weigh_in_cd)
    val neutralTrackingNotice: String get() = str(R.string.neutral_tracking_notice)
    val sleepTitle: String get() = str(R.string.sleep_title)
    val addWaterCd: String get() = str(R.string.add_water_cd)
    val removeWaterCd: String get() = str(R.string.remove_water_cd)
    val activityJournalTitle: String get() = str(R.string.activity_journal_title)
    val dailyStepsLabel: String get() = str(R.string.daily_steps_label)
    val cardioMinLabel: String get() = str(R.string.cardio_min_label)
    fun activeKcalDetectedNote(kcal: Int): String = str(R.string.active_kcal_detected_note, kcal)
    val activityMergeRuleNote: String get() = str(R.string.activity_merge_rule_note)
    val strengthTrainingTitle: String get() = str(R.string.strength_training_title)
    val strengthTrainingSubtitle: String get() = str(R.string.strength_training_subtitle)
    val wellbeingTitle: String get() = str(R.string.wellbeing_title)
    val wellbeingEmptyHint: String get() = str(R.string.wellbeing_empty_hint)
    val moodLabel: String get() = str(R.string.mood_label)
    val hungerLabel: String get() = str(R.string.hunger_label)
    val stressLabel: String get() = str(R.string.stress_label)
    val collapseWellbeingCd: String get() = str(R.string.collapse_wellbeing_cd)
    val expandWellbeingCd: String get() = str(R.string.expand_wellbeing_cd)
    val zeroStepsEmptyHint: String get() = str(R.string.zero_steps_empty_hint)
    val emptyWeightsPlaceholder: String get() = str(R.string.empty_weights_placeholder)
    val editWeighInCd: String get() = str(R.string.edit_weigh_in_cd)
    val editWeighInTitle: String get() = str(R.string.edit_weigh_in_title)
    val editWaistTitle: String get() = str(R.string.edit_waist_title)
    val editBodyMetricsTitle: String get() = str(R.string.edit_body_metrics_title)

    // Energy, activity sliders & uncertainty
    fun formulaLine(tdee: Int, def: Int, target: Int): String = str(R.string.formula_line, tdee, def, target)
    fun workoutsPerWeek(n: Int): String = str(R.string.workouts_per_week, n)
    fun tdeeIntegratedNote(tdee: Int): String = str(R.string.tdee_integrated_note, tdee)
    val ifThenInputLabel: String get() = str(R.string.if_then_input_label)
    val ifThenSaveBtn: String get() = str(R.string.if_then_save_btn)
    val energyGoalTitle: String get() = str(R.string.energy_goal_title)
    val budgetPerDayLabel: String get() = str(R.string.budget_per_day_label)
    val deficitLabel: String get() = str(R.string.deficit_label)
    val estimatedPaceLabel: String get() = str(R.string.estimated_pace_label)
    val paceZeroLabel: String get() = str(R.string.pace_zero_label)
    fun paceApproxLabel(v: String): String = str(R.string.pace_approx_label, v)
    val maintenanceMark: String get() = str(R.string.maintenance_mark)
    val safetyFloorAppliedShort: String get() = str(R.string.safety_floor_applied_short)
    val activityLevelCardTitle: String get() = str(R.string.activity_level_card_title)
    val dailyActivityLabel: String get() = str(R.string.daily_activity_label)
    val weeklyWorkoutsLabel: String get() = str(R.string.weekly_workouts_label)
    fun workoutUnit(n: Int): String = str(R.string.workout_unit, n)
    fun tdeeEstCompact(tdee: Int): String = str(R.string.tdee_est_compact, tdee)
    fun activityBudgetFooter(target: Int): String = str(R.string.activity_budget_footer, target)
    val activityNeutralFooter: String get() = str(R.string.activity_neutral_footer)
    val goalsSummaryTitle: String get() = str(R.string.goals_summary_title)
    val goalsSummaryEditLabel: String get() = str(R.string.goals_summary_edit_label)
    val goalsSummaryOpenCd: String get() = str(R.string.goals_summary_open_cd)
    val ifThenDropdownEmpty: String get() = str(R.string.if_then_dropdown_empty)
    val ifThenCustomOption: String get() = str(R.string.if_then_custom_option)
    val ifThenCustomDialogTitle: String get() = str(R.string.if_then_custom_dialog_title)
    val ifThenSelectRuleCd: String get() = str(R.string.if_then_select_rule_cd)
    val technicalSettingsTitle: String get() = str(R.string.technical_settings_title)
    val technicalSettingsSubtitle: String get() = str(R.string.technical_settings_subtitle)
    val goalsProfileTitle: String get() = str(R.string.goals_profile_title)
    val goalsMacrosCardTitle: String get() = str(R.string.goals_macros_card_title)
    val goalsMacrosCardSubtitle: String get() = str(R.string.goals_macros_card_subtitle)
    val goalsStepsTargetLabel: String get() = str(R.string.goals_steps_target_label)
    val ebmUncertaintyCardTitle: String get() = str(R.string.ebm_uncertainty_card_title)
    val bmrShortLabel: String get() = str(R.string.bmr_short_label)
    val tdeeEstimateLabel: String get() = str(R.string.tdee_estimate_label)
    fun uncertaintyRangeLine(lowKcal: Int, highKcal: Int, marginPct: Int): String =
        str(R.string.uncertainty_range_line, lowKcal, highKcal, marginPct)
    fun dashboardUncertaintySummary(
        tdeeLow: Int,
        tdeeHigh: Int,
        tdeeMarginPct: Int,
        bmrLow: Int,
        bmrHigh: Int
    ): String = str(R.string.dashboard_uncertainty_summary, tdeeLow, tdeeHigh, tdeeMarginPct, bmrLow, bmrHigh)
    val carbsLabel: String get() = str(R.string.carbs_label)
    val fatLabel: String get() = str(R.string.fat_label)
    val atwaterWarningTitle: String get() = str(R.string.atwater_warning_title)
    fun atwaterWarningBody(atwaterKcal: Int, enteredKcal: Int, deviationPct: Int): String =
        str(R.string.atwater_warning_body, atwaterKcal, enteredKcal, deviationPct)
    fun atwaterRecalculateBtn(atwaterKcal: Int): String =
        str(R.string.atwater_recalculate_btn, atwaterKcal)
    val zeroKcalRequiredHint: String get() = str(R.string.zero_kcal_required_hint)
    fun rapidLossAlertTitle(weeklyLossPct: Double): String =
        str(R.string.rapid_loss_alert_title, LocaleFormatters.format1(weeklyLossPct, lang))
    fun rapidLossAlertMessage(thresholdPct: Double): String =
        str(R.string.rapid_loss_alert_message, LocaleFormatters.format1(thresholdPct, lang))
    val rapidLossAlertRecommendation: String get() = str(R.string.rapid_loss_alert_recommendation)

    // Charts
    val weightChartEmpty: String get() = str(R.string.weight_chart_empty)
    val weightChartLegendRaw: String get() = str(R.string.weight_chart_legend_raw)
    val weightChartLegendEma: String get() = str(R.string.weight_chart_legend_ema)
    val weightChartLegend7dAvg: String get() = str(R.string.weight_chart_legend_7d_avg)
    val weightChartSmoothingNote: String get() = str(R.string.weight_chart_smoothing_note)
    val chartEmaPending: String get() = str(R.string.chart_ema_pending)
    fun chartEmaBaseline(kgFormatted: String): String = str(R.string.chart_ema_baseline, kgFormatted)
    val chartWeighinsZero: String get() = str(R.string.chart_weighins_zero)
    val chartWeighinsOne: String get() = str(R.string.chart_weighins_one)
    fun chartPreviewOneCd(kgFormatted: String): String = str(R.string.chart_preview_one_cd, kgFormatted)
    val chartPreviewZeroCd: String get() = str(R.string.chart_preview_zero_cd)
    fun chartAwaitingSecond(kgFormatted: String): String = str(R.string.chart_awaiting_second, kgFormatted)
    fun chartWeightCd(emaKg: String, rawKg: String, count: Int): String =
        str(R.string.chart_weight_cd, emaKg, rawKg, count)
    val chartCalorieEmpty: String get() = str(R.string.chart_calorie_empty)
    val chartCalorieOnTarget: String get() = str(R.string.chart_calorie_on_target)
    fun chartCalorieTarget(kcal: Int): String = str(R.string.chart_calorie_target, kcal)
    fun chartCalorieCd(days: Int, avgKcal: Int, targetKcal: Int): String =
        str(R.string.chart_calorie_cd, days, avgKcal, targetKcal)

    // AI Coach
    val coachTitle: String get() = str(R.string.coach_title)
    val coachNeutralWelcome: String get() = str(R.string.coach_neutral_welcome, OFFICIAL_APP_TITLE)
    fun coachStandardWelcome(remKcal: Int, remProt: Int): String =
        str(R.string.coach_standard_welcome, OFFICIAL_APP_TITLE, remKcal, remProt)
    val coachNeutralPrompts: List<String>
        get() = listOf(
            str(R.string.coach_neutral_prompt_1),
            str(R.string.coach_neutral_prompt_2),
            str(R.string.coach_neutral_prompt_3),
            str(R.string.coach_neutral_prompt_4)
        )
    fun coachStandardPrompts(remProt: Int, remKcal: Int): List<String> = listOf(
        str(R.string.coach_standard_prompt_1, remProt, remKcal),
        str(R.string.coach_standard_prompt_2),
        str(R.string.coach_standard_prompt_3),
        str(R.string.coach_standard_prompt_4)
    )
    val coachThinking: String get() = str(R.string.coach_thinking)
    val coachPlaceholder: String get() = str(R.string.coach_placeholder)
    val coachSendCd: String get() = str(R.string.coach_send_cd)
    val coachAddToDraftBtn: String get() = str(R.string.coach_add_to_draft_btn)
    fun coachModeByokActive(provider: String, model: String): String =
        str(R.string.coach_mode_byok_active, provider, model)
    val coachModeLocalDefault: String get() = str(R.string.coach_mode_local_default)
    val coachConfigureByokCd: String get() = str(R.string.coach_configure_byok_cd)

    // Settings / Profile & Data
    fun settingsProfileSubNeutral(name: String, age: Int): String =
        str(R.string.settings_profile_sub_neutral, name, age)
    fun settingsProfileSubStandard(name: String, age: Int, cm: Int, bmi: String): String =
        str(R.string.settings_profile_sub_standard, name, age, cm, bmi)
    val languageCardTitle: String get() = str(R.string.language_card_title)
    val languageCardSubtitle: String get() = str(R.string.language_card_subtitle, OFFICIAL_APP_TITLE)
    val wellnessPersonalizationTitle: String get() = str(R.string.wellness_personalization_title)
    val tcaSwitchTitle: String get() = str(R.string.tca_switch_title)
    val tcaSwitchSubtitle: String get() = str(R.string.tca_switch_subtitle)
    val menstrualSwitchTitle: String get() = str(R.string.menstrual_switch_title)
    val menstrualSwitchSubtitle: String get() = str(R.string.menstrual_switch_subtitle)
    val appearanceCardTitle: String get() = str(R.string.appearance_card_title)
    val dataExportCardTitle: String get() = str(R.string.data_export_card_title)
    fun dataSummaryLine(m: Int, w: Int, d: Int): String = str(R.string.data_summary_line, m, w, d)
    val importJsonSafBtn: String get() = str(R.string.import_json_saf_btn)
    val restoreBackupTitle: String get() = str(R.string.restore_backup_title)
    fun restoreBackupSummary(meals: Int, weights: Int, logs: Int): String =
        str(R.string.restore_backup_summary, meals, weights, logs)
    val restoreBackupHint: String get() = str(R.string.restore_backup_hint)
    val restoreMergeBtn: String get() = str(R.string.restore_merge_btn)
    val restoreReplaceBtn: String get() = str(R.string.restore_replace_btn)
    val deleteAllDataBtn: String get() = str(R.string.delete_all_data_btn)
    val medicalNoticeTitle: String get() = str(R.string.medical_notice_title, OFFICIAL_APP_TITLE)
    val medicalNoticeBody: String get() = str(R.string.medical_notice_body, OFFICIAL_APP_TITLE)
    val sourcesLimitsTitle: String get() = str(R.string.sources_limits_title)
    val sourcesReferencesHeading: String get() = str(R.string.sources_references_heading)
    val sourcesReferencesBody: String get() = str(R.string.sources_references_body, OFFICIAL_APP_TITLE)
    val sourcesLimitationsHeading: String get() = str(R.string.sources_limitations_heading)
    val sourcesLimitationsBody: String get() = str(R.string.sources_limitations_body)
    val tcaDisableDialogTitle: String get() = str(R.string.tca_disable_dialog_title)
    val tcaDisableDialogBody: String get() = str(R.string.tca_disable_dialog_body)
    val tcaDisableKeepNeutralBtn: String get() = str(R.string.tca_disable_keep_neutral_btn)
    val tcaDisableConfirmBtn: String get() = str(R.string.tca_disable_confirm_btn)
    val tcaHistoryPreservedReminder: String get() = str(R.string.tca_history_preserved_reminder)
    fun exportReadyTitle(f: String): String = str(R.string.export_ready_title, f)
    val exportCacheNote: String get() = str(R.string.export_cache_note)
    fun exportShareSubject(f: String): String = str(R.string.export_share_subject, OFFICIAL_APP_TITLE, f)
    val exportShareChooser: String get() = str(R.string.export_share_chooser)
    val deleteStep1Title: String get() = str(R.string.delete_step1_title)
    val deleteStep1Body: String get() = str(R.string.delete_step1_body)
    val deleteStep1ExportFirstBtn: String get() = str(R.string.delete_step1_export_first_btn)
    val deleteStep1ContinueBtn: String get() = str(R.string.delete_step1_continue_btn)
    val deleteStep2Title: String get() = str(R.string.delete_step2_title)
    val deleteStep2Body: String get() = str(R.string.delete_step2_body)
    val deleteConfirmKeyword: String get() = str(R.string.delete_confirm_keyword)
    val deleteStep2InputLabel: String get() = str(R.string.delete_step2_input_label)
    val deleteStep2ConfirmBtn: String get() = str(R.string.delete_step2_confirm_btn)

    // BYOK Settings Card
    val byokCardTitle: String get() = str(R.string.byok_card_title)
    val byokCardSubtitle: String get() = str(R.string.byok_card_subtitle)
    val byokDescDisabled: String get() = str(R.string.byok_desc_disabled)
    val byokDescEnabled: String get() = str(R.string.byok_desc_enabled)
    val byokProviderLabel: String get() = str(R.string.byok_provider_label)
    val byokEndpointLabel: String get() = str(R.string.byok_endpoint_label)
    val byokEndpointLoopbackHint: String get() = str(R.string.byok_endpoint_loopback_hint)
    val byokEndpointCloudHint: String get() = str(R.string.byok_endpoint_cloud_hint)
    val byokModelLabel: String get() = str(R.string.byok_model_label)
    val byokApiKeyRequiredLabel: String get() = str(R.string.byok_apikey_required_label)
    val byokApiKeyOptionalLabel: String get() = str(R.string.byok_apikey_optional_label)
    val byokToggleVisibilityCd: String get() = str(R.string.byok_toggle_visibility_cd)
    val byokTestingBtn: String get() = str(R.string.byok_testing_btn)
    val byokTestConnectionBtn: String get() = str(R.string.byok_test_connection_btn)
    val byokClearKeyCd: String get() = str(R.string.byok_clear_key_cd)

    // Notifications Settings & In-App Banners
    val notifCardTitle: String get() = str(R.string.notif_card_title)
    fun notifCardSubtitle(start: String, end: String): String = str(R.string.notif_card_subtitle, start, end)
    val notifPermissionOff: String get() = str(R.string.notif_permission_off)
    val notifAllowBtn: String get() = str(R.string.notif_allow_btn)
    val notifAndroidSettingsBtn: String get() = str(R.string.notif_android_settings_btn)
    val notifSyncDraftsTitle: String get() = str(R.string.notif_sync_drafts_title)
    val notifSyncDraftsSubtitle: String get() = str(R.string.notif_sync_drafts_subtitle)
    val notifIfThenTitle: String get() = str(R.string.notif_ifthen_title)
    val notifIfThenSubtitle: String get() = str(R.string.notif_ifthen_subtitle)
    val notifCheckinTitle: String get() = str(R.string.notif_checkin_title)
    val notifCheckinSubtitle: String get() = str(R.string.notif_checkin_subtitle)
    val notifAdaptiveTitle: String get() = str(R.string.notif_adaptive_title)
    val notifAdaptiveNeutralSubtitle: String get() = str(R.string.notif_adaptive_neutral_subtitle)
    val notifAdaptiveSubtitle: String get() = str(R.string.notif_adaptive_subtitle)
    val notifHydrationTitle: String get() = str(R.string.notif_hydration_title)
    val notifHydrationSubtitle: String get() = str(R.string.notif_hydration_subtitle)
    val notifWeeklyTitle: String get() = str(R.string.notif_weekly_title)
    val notifWeeklySubtitle: String get() = str(R.string.notif_weekly_subtitle)
    val notifBannerOpenHc: String get() = str(R.string.notif_banner_open_hc)
    val notifBannerReviewBudget: String get() = str(R.string.notif_banner_review_budget)
    val notifBannerLater: String get() = str(R.string.notif_banner_later)
    val notifBannerExportCopy: String get() = str(R.string.notif_banner_export_copy)

    // Onboarding
    fun onboardingStepLabel(step: Int): String = str(R.string.onboarding_step_label, step)
    val onboardingHeadline: String get() = str(R.string.onboarding_headline)
    val onboardingSubtitle: String get() = str(R.string.onboarding_subtitle)
    val onboardingMedicalTitle: String get() = str(R.string.onboarding_medical_title)
    val onboardingMedicalBody: String get() = str(R.string.onboarding_medical_body)
    val onboardingNameLabel: String get() = str(R.string.onboarding_name_label)
    val onboardingDisclaimerCheck: String get() = str(R.string.onboarding_disclaimer_check)
    val onboardingBioSexPrompt: String get() = str(R.string.onboarding_bio_sex_prompt)
    val onboardingAgeLabel: String get() = str(R.string.onboarding_age_label)
    val onboardingHeightLabel: String get() = str(R.string.onboarding_height_label)
    val onboardingWeightLabel: String get() = str(R.string.onboarding_weight_label)
    val onboardingWaistLabel: String get() = str(R.string.onboarding_waist_label)
    val onboardingErrAgeMissing: String get() = str(R.string.onboarding_err_age_missing)
    val onboardingErrAdultOnly: String get() = str(R.string.onboarding_err_adult_only)
    val onboardingErrAgeRange: String get() = str(R.string.onboarding_err_age_range)
    val onboardingErrHeightRange: String get() = str(R.string.onboarding_err_height_range)
    val onboardingErrWeightRange: String get() = str(R.string.onboarding_err_weight_range)
    val onboardingDietTitle: String get() = str(R.string.onboarding_diet_title)
    val onboardingIfThenTitle: String get() = str(R.string.onboarding_if_then_title)
    val onboardingIfThenCustomLabel: String get() = str(R.string.onboarding_if_then_custom_label)
    val onboardingContinueBtn: String get() = str(R.string.onboarding_continue_btn)
    val onboardingStartBtn: String get() = str(R.string.onboarding_start_btn)
    val onboardingNeutralPlanSummary: String get() = str(R.string.onboarding_neutral_plan_summary)
    val onboardingSkipBtn: String get() = str(R.string.onboarding_skip_btn)
    val onboardingStep2ShortTitle: String get() = str(R.string.onboarding_step2_short_title)
    val onboardingStep2Subtitle: String get() = str(R.string.onboarding_step2_subtitle)
    val onboardingStep3ShortTitle: String get() = str(R.string.onboarding_step3_short_title)
    val onboardingStep3Subtitle: String get() = str(R.string.onboarding_step3_subtitle)
    val onboardingStep4ShortTitle: String get() = str(R.string.onboarding_step4_short_title)
    val onboardingStep4Subtitle: String get() = str(R.string.onboarding_step4_subtitle)
    val onboardingStep5ShortTitle: String get() = str(R.string.onboarding_step5_short_title)
    val onboardingStep5Subtitle: String get() = str(R.string.onboarding_step5_subtitle)
    val onboardingHcConnectedTitle: String get() = str(R.string.onboarding_hc_connected_title)
    val onboardingHcConnectedBody: String get() = str(R.string.onboarding_hc_connected_body)
    val onboardingHcLaterHint: String get() = str(R.string.onboarding_hc_later_hint)
    val onboardingReadyTitle: String get() = str(R.string.onboarding_ready_title)
    val onboardingLaterBtn: String get() = str(R.string.onboarding_later_btn)
    val onboardingPillar1: String get() = str(R.string.onboarding_pillar_1)
    val onboardingPillar2: String get() = str(R.string.onboarding_pillar_2)
    val onboardingPillar3: String get() = str(R.string.onboarding_pillar_3)
    val onboardingStep3NeutralShortcutTitle: String get() = str(R.string.onboarding_step3_neutral_title)
    val onboardingStep3NeutralShortcutSubtitle: String get() = str(R.string.onboarding_step3_neutral_subtitle)

    // ViewModel status & error feedback
    val vmInitialWeighIn: String get() = str(R.string.vm_initial_weigh_in)
    val vmOnboardingDone: String get() = str(R.string.vm_onboarding_done)
    fun vmMealSaved(name: String): String = str(R.string.vm_meal_saved, name)
    fun vmSharedRecipePrompt(text: String): String = str(R.string.vm_shared_recipe_prompt, text)
    val vmMealPhotoFallback: String get() = str(R.string.vm_meal_photo_fallback)
    val vmOfflineDraftSaved: String get() = str(R.string.vm_offline_draft_saved)
    val vmCoachDraftCopied: String get() = str(R.string.vm_coach_draft_copied)
    fun vmWeighInSaved(kgFormatted: String): String = str(R.string.vm_weigh_in_saved, kgFormatted)
    fun vmWeighInUpdated(kgFormatted: String): String = str(R.string.vm_weigh_in_updated, kgFormatted)
    val vmWeighInDeleted: String get() = str(R.string.vm_weigh_in_deleted)
    fun vmWaistSaved(cmFormatted: String): String = str(R.string.vm_waist_saved, cmFormatted)
    fun vmWaistUpdated(cmFormatted: String): String = str(R.string.vm_waist_updated, cmFormatted)
    val vmWaistDeleted: String get() = str(R.string.vm_waist_deleted)
    val vmHcUnavailableAosp: String get() = str(R.string.vm_hc_unavailable_aosp)
    val vmHcUpdateRequired: String get() = str(R.string.vm_hc_update_required)
    val vmHcNoPermissionDetail: String get() = str(R.string.vm_hc_no_permission_detail)
    val vmHcNoPermissionBanner: String get() = str(R.string.vm_hc_no_permission_banner)
    val vmHcPausedBanner: String get() = str(R.string.vm_hc_paused_banner)
    fun vmHcBackfillSuccess(days: Int, activeDays: Int, weights: Int): String =
        str(R.string.vm_hc_backfill_success, days, activeDays, weights)
    fun vmHcBackfillEmpty(days: Int): String = str(R.string.vm_hc_backfill_empty, days)
    val vmByokKeyCleared: String get() = str(R.string.vm_byok_key_cleared)
    val vmMealDescribeOrPhoto: String get() = str(R.string.vm_meal_describe_or_photo)
    val vmByokDisabledError: String get() = str(R.string.vm_byok_disabled_error)
    val vmByokNotConfigured: String get() = str(R.string.vm_byok_not_configured)
    val vmAiTimeout: String get() = str(R.string.vm_ai_timeout)
    val vmAiMealFailed: String get() = str(R.string.vm_ai_meal_failed)
    fun vmLocalFoodSaved(name: String): String = str(R.string.vm_local_food_saved, name)
    val vmNetworkUnreachable: String get() = str(R.string.vm_network_unreachable)
    val vmSearchMinChars: String get() = str(R.string.vm_search_min_chars)
    val vmOnlineSearchUnavailable: String get() = str(R.string.vm_online_search_unavailable)
    fun vmExportFailed(detail: String?): String =
        str(R.string.vm_export_failed, detail ?: str(R.string.vm_local_error))
    fun vmSafExportSaved(label: String, kb: String): String = str(R.string.vm_saf_export_saved, label, kb)
    fun vmSafSaveFailed(detail: String?): String =
        str(R.string.vm_saf_save_failed, detail ?: str(R.string.vm_local_error))
    fun vmSafInvalidJson(detail: String?): String =
        str(R.string.vm_saf_invalid_json, detail ?: str(R.string.vm_unrecognized_format))
    fun vmImportSuccess(count: Int): String = str(R.string.vm_import_success, count)
    fun vmImportFailed(detail: String?): String =
        str(R.string.vm_import_failed, detail ?: str(R.string.vm_local_error))
    val vmDataErased: String get() = str(R.string.vm_data_erased)
    val vmTcaEnabledBanner: String get() = str(R.string.vm_tca_enabled_banner)
    val vmTcaDisabledBanner: String get() = str(R.string.vm_tca_disabled_banner)
    val vmPrefsSaved: String get() = str(R.string.vm_prefs_saved)
    val vmHcBackfillDone: String get() = str(R.string.vm_hc_backfill_done)
    val vmNotifOffBanner: String get() = str(R.string.vm_notif_off_banner)
    val offOfflineOnlyChip: String get() = str(R.string.off_offline_only_chip)
    val offOfflineOnlyHint: String get() = str(R.string.off_offline_only_hint)
    val offOnlineTapHint: String get() = str(R.string.off_online_tap_hint)
    val byokCloudConsentTitle: String get() = str(R.string.byok_cloud_consent_title)
    fun byokCloudConsentBody(providerLabel: String): String = str(R.string.byok_cloud_consent_body, providerLabel)
    val byokCloudConsentAccept: String get() = str(R.string.byok_cloud_consent_accept)
    val vmSharedTextLoaded: String get() = str(R.string.vm_shared_text_loaded)
    val vmOfflineFoodModeEnabled: String get() = str(R.string.vm_offline_food_mode_enabled)
    val vmOfflineFoodModeDisabled: String get() = str(R.string.vm_offline_food_mode_disabled)
}

fun stringsFor(lang: AppLanguage, context: Context? = null): AppStrings =
    AppStrings(lang, AppResourceStrings.localizedContext(lang, context))

val EnglishStrings: AppStrings get() = stringsFor(AppLanguage.EN)
val FrenchStrings: AppStrings get() = stringsFor(AppLanguage.FR)
val SpanishStrings: AppStrings get() = stringsFor(AppLanguage.ES)

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { stringsFor(AppLanguage.EN) }
