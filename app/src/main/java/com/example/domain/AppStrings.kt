package com.example.domain

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

const val OFFICIAL_APP_TITLE = "SteadyPace: Gentle Weight & Meal Coach"

enum class AppLanguage(val code: String, val nativeLabel: String) {
    FR("fr", "Français"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage = when (code?.lowercase(Locale.ROOT)) {
            "en" -> EN
            else -> FR
        }

        fun detectDeviceDefault(): AppLanguage {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            return if (lang.startsWith("en")) EN else FR
        }
    }
}

fun BiologicalSex.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        BiologicalSex.FEMALE -> "Female"
        BiologicalSex.MALE -> "Male"
        BiologicalSex.NEUTRAL -> "Neutral / Custom"
    }
}

fun ActivityLevel.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        ActivityLevel.SEDENTARY -> "Sedentary"
        ActivityLevel.LIGHT -> "Lightly active"
        ActivityLevel.MODERATE -> "Moderately active"
        ActivityLevel.ACTIVE -> "Very active"
        ActivityLevel.VERY_ACTIVE -> "Athlete"
    }
}

fun ActivityLevel.description(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> descriptionFr
    AppLanguage.EN -> when (this) {
        ActivityLevel.SEDENTARY -> "Desk job, < 5,000 steps/day"
        ActivityLevel.LIGHT -> "5,000–7,500 steps/day, light movement"
        ActivityLevel.MODERATE -> "7,500–10,000 steps/day, active routine"
        ActivityLevel.ACTIVE -> "10,000–12,500 steps/day or physical job"
        ActivityLevel.VERY_ACTIVE -> "> 12,500 steps/day + high training volume"
    }
}

fun ActivityDataSource.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        ActivityDataSource.MANUAL -> "Manual"
        ActivityDataSource.HEALTH_CONNECT -> "Health Connect"
    }
}

fun DeficitDifficulty.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        DeficitDifficulty.MAINTENANCE -> "Maintenance"
        DeficitDifficulty.EASY_SUSTAINABLE -> "Gentle / Sustainable"
        DeficitDifficulty.MODERATE -> "Moderate"
        DeficitDifficulty.DIFFICULT -> "Challenging"
        DeficitDifficulty.VERY_STRICT -> "Very strict"
    }
}

fun DeficitDifficulty.shortHint(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> shortHintFr
    AppLanguage.EN -> when (this) {
        DeficitDifficulty.MAINTENANCE -> "Calorie balance without a deficit"
        DeficitDifficulty.EASY_SUSTAINABLE -> "Comfortable pace, easy to sustain"
        DeficitDifficulty.MODERATE -> "Solid balance between progress and satiety"
        DeficitDifficulty.DIFFICULT -> "Requires high consistency and ample protein"
        DeficitDifficulty.VERY_STRICT -> "Higher fatigue risk — monitor hunger and recovery"
    }
}

fun ChecklistHabit.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        ChecklistHabit.WATER -> "Hit hydration target"
        ChecklistHabit.CALORIE_BUDGET -> "Stay within calorie budget"
        ChecklistHabit.STEPS_ACTIVITY -> "Daily steps / movement"
        ChecklistHabit.MORNING_WEIGH_IN -> "Morning weigh-in"
    }
}

fun DietaryPreference.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        DietaryPreference.OMNIVORE -> "Omnivore"
        DietaryPreference.MEDITERRANEAN -> "Mediterranean"
        DietaryPreference.PESCATARIAN -> "Pescatarian"
        DietaryPreference.VEGETARIAN -> "Vegetarian"
        DietaryPreference.VEGAN -> "Vegan"
        DietaryPreference.HIGH_PROTEIN -> "High-protein"
    }
}

fun ThemeMode.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
    }
}

fun MealType.label(lang: AppLanguage): String = when (lang) {
    AppLanguage.FR -> labelFr
    AppLanguage.EN -> when (this) {
        MealType.BREAKFAST -> "Breakfast"
        MealType.LUNCH -> "Lunch"
        MealType.DINNER -> "Dinner"
        MealType.SNACK -> "Snack"
    }
}

class AppStrings(
    val lang: AppLanguage,
    // Navigation tabs
    val tabHome: String,
    val tabMeals: String,
    val tabTracking: String,
    val tabCoach: String,
    // Common actions & labels
    val today: String,
    val save: String,
    val cancel: String,
    val add: String,
    val delete: String,
    val retry: String,
    val back: String,
    val close: String,
    val share: String,
    val understood: String,
    val settingsCd: String,
    val prevDayCd: String,
    val nextDayCd: String,
    val pickDateCd: String,
    val clearCd: String,
    val protShort: String,
    val carbsShort: String,
    val fatShort: String,
    val fiberShort: String,
    // Dashboard / Home
    val greetingPrefix: String,
    val neutralWellnessBadge: String,
    val wellnessTodayTitle: String,
    val mealsLoggedCount: (Int) -> String,
    val dailyKcalGoal: String,
    val kcalRemaining: String,
    val kcalOverToday: String,
    val proteinLabel: String,
    val fiberLabel: String,
    val hydrationLabel: String,
    val stepsLabel: String,
    val activeLabel: String,
    val checklistTitle: String,
    val checklistAuto: String,
    val checklistManual: String,
    val checklistCompletedCd: String,
    val checklistPendingCd: String,
    val pinnedRuleTitle: String,
    val trendsTitle: String,
    val deltaEmaLabel: String,
    val day1Label: String,
    val energyLabel: String,
    val adherenceLabel: String,
    val plateauBanner: String,
    // Health Connect
    val hcChecking: String,
    val hcUnavailable: String,
    val hcSyncing: String,
    val hcPaused: String,
    val hcConnectCta: String,
    val hcRefreshCd: String,
    val hcInstallPlayStore: String,
    val hcConnectDescription: String,
    val hcAlreadyGrantedPaused: String,
    val hcReactivateBtn: String,
    val hcConnectedPrefix: String,
    val hcSyncedAt: (String) -> String,
    val hcNoDataToday: String,
    val hcHistoricalNotice: String,
    val hcRefreshingBtn: String,
    val hcRefreshBtn: String,
    val hcOpenSettingsCd: String,
    val hcPauseCd: String,
    val hcImport7d: String,
    val hcImport30d: String,
    // Repas / Meals
    val geminiTitle: String,
    val geminiInputLabel: String,
    val geminiPhotoBtn: String,
    val geminiChangePhotoBtn: String,
    val geminiCameraBtn: String,
    val geminiGalleryBtn: String,
    val geminiRemovePhotoCd: String,
    val geminiCameraUnavailable: String,
    val geminiEstimateBtn: String,
    val geminiAnalyzingBtn: String,
    val geminiSaveDraftBtn: String,
    val offlineDraftsTitle: String,
    val offlineDraftRetryBtn: String,
    val pendingLabel: String,
    val loggedMealsTitle: (Int) -> String,
    val duplicateMealCd: String,
    val deleteMealCd: String,
    val searchFoodTitle: String,
    val searchPlaceholder: String,
    val searchBtn: String,
    val offSearching: String,
    val offIdleHint: String,
    val offNoResults: (String) -> String,
    val offResultsHint: (Int) -> String,
    val offFallbackGeminiBtn: String,
    val offSaveOfflineDraftBtn: String,
    val manualEntryBtn: String,
    val manualEntryTitle: (String) -> String,
    val mealNameLabel: String,
    val mealReviewTitle: String,
    val confidencePrefix: String,
    val portionMode100g: String,
    val portionModeServing: String,
    val portionModeExact: String,
    val portionGramsLabel: String,
    val portionReferencePrefix: String,
    // Suivi / Tracking
    val trackingTitle: String,
    val weighInCardTitle: String,
    val weightKgLabel: String,
    val waistCmOptionalLabel: String,
    val hydrationContextPrompt: String,
    val tagNone: String,
    val tagSaltyMeal: String,
    val tagIntenseWorkout: String,
    val tagShortSleep: String,
    val tagMenstrualCycle: String,
    val saveWeighInBtn: String,
    val recentWeighInsTitle: String,
    val deleteWeighInCd: String,
    val neutralTrackingNotice: String,
    val sleepTitle: String,
    val addWaterCd: String,
    val removeWaterCd: String,
    val activityJournalTitle: String,
    val dailyStepsLabel: String,
    val cardioMinLabel: String,
    val activeKcalDetectedNote: (Int) -> String,
    val activityMergeRuleNote: String,
    val strengthTrainingTitle: String,
    val strengthTrainingSubtitle: String,
    val wellbeingTitle: String,
    val wellbeingEmptyHint: String,
    val moodLabel: String,
    val hungerLabel: String,
    val stressLabel: String,
    val collapseWellbeingCd: String,
    val expandWellbeingCd: String,
    val formulaLine: (Int, Int, Int) -> String,
    val workoutsPerWeek: (Int) -> String,
    val tdeeIntegratedNote: (Int) -> String,
    val ifThenInputLabel: String,
    val ifThenSaveBtn: String,
    // Energy & Activity sliders
    val energyGoalTitle: String,
    val budgetPerDayLabel: String,
    val deficitLabel: String,
    val estimatedPaceLabel: String,
    val paceZeroLabel: String,
    val paceApproxLabel: (String) -> String,
    val maintenanceMark: String,
    val safetyFloorAppliedShort: String,
    val activityLevelCardTitle: String,
    val dailyActivityLabel: String,
    val weeklyWorkoutsLabel: String,
    val workoutUnit: (Int) -> String,
    val tdeeEstCompact: (Int) -> String,
    val activityBudgetFooter: (Int) -> String,
    // Charts
    val weightChartEmpty: String,
    val weightChartLegendRaw: String,
    val weightChartLegendEma: String,
    val weightChartSmoothingNote: String,
    // Coach IA
    val coachTitle: String,
    val coachNeutralWelcome: String,
    val coachStandardWelcome: (Int, Int) -> String,
    val coachNeutralPrompts: List<String>,
    val coachStandardPrompts: (Int, Int) -> List<String>,
    val coachThinking: String,
    val coachPlaceholder: String,
    val coachSendCd: String,
    val coachAddToDraftBtn: String,
    // Settings / Profile & Goals
    val settingsProfileSubNeutral: (String, Int) -> String,
    val settingsProfileSubStandard: (String, Int, Int, String) -> String,
    val languageCardTitle: String,
    val languageCardSubtitle: String,
    val wellnessPersonalizationTitle: String,
    val tcaSwitchTitle: String,
    val tcaSwitchSubtitle: String,
    val menstrualSwitchTitle: String,
    val menstrualSwitchSubtitle: String,
    val appearanceCardTitle: String,
    val dataExportCardTitle: String,
    val dataSummaryLine: (Int, Int, Int) -> String,
    val deleteAllDataBtn: String,
    val medicalNoticeTitle: String,
    val medicalNoticeBody: String,
    val exportReadyTitle: (String) -> String,
    val exportCacheNote: String,
    val exportShareSubject: (String) -> String,
    val exportShareChooser: String,
    val deleteStep1Title: String,
    val deleteStep1Body: String,
    val deleteStep1ExportFirstBtn: String,
    val deleteStep1ContinueBtn: String,
    val deleteStep2Title: String,
    val deleteStep2Body: String,
    val deleteConfirmKeyword: String,
    val deleteStep2InputLabel: String,
    val deleteStep2ConfirmBtn: String,
    // Onboarding
    val onboardingStepLabel: (Int) -> String,
    val onboardingHeadline: String,
    val onboardingSubtitle: String,
    val onboardingMedicalTitle: String,
    val onboardingMedicalBody: String,
    val onboardingNameLabel: String,
    val onboardingDisclaimerCheck: String,
    val onboardingBioSexPrompt: String,
    val onboardingAgeLabel: String,
    val onboardingHeightLabel: String,
    val onboardingWeightLabel: String,
    val onboardingWaistLabel: String,
    val onboardingErrAgeMissing: String,
    val onboardingErrAdultOnly: String,
    val onboardingErrAgeRange: String,
    val onboardingErrHeightRange: String,
    val onboardingErrWeightRange: String,
    val onboardingDietTitle: String,
    val onboardingIfThenTitle: String,
    val onboardingIfThenCustomLabel: String,
    val onboardingContinueBtn: String,
    val onboardingStartBtn: String
) {
    val goalsSummaryTitle: String
        get() = if (lang == AppLanguage.EN) "Personal goals" else "Objectifs personnels"
    val goalsSummaryEditLabel: String
        get() = if (lang == AppLanguage.EN) "Edit" else "Modifier"
    val goalsSummaryOpenCd: String
        get() = if (lang == AppLanguage.EN) "Open Goals & Profile" else "Ouvrir Objectifs et Profil"
    val ifThenDropdownEmpty: String
        get() = if (lang == AppLanguage.EN) "Choose or customize an IF-THEN rule" else "Choisir ou personnaliser une règle SI-ALORS"
    val ifThenCustomOption: String
        get() = if (lang == AppLanguage.EN) "Customize my rule..." else "Personnaliser ma règle..."
    val ifThenCustomDialogTitle: String
        get() = if (lang == AppLanguage.EN) "Custom IF-THEN rule" else "Règle SI-ALORS personnalisée"
    val ifThenSelectRuleCd: String
        get() = if (lang == AppLanguage.EN) "Select active IF-THEN rule" else "Choisir la règle SI-ALORS active"
    val technicalSettingsTitle: String
        get() = if (lang == AppLanguage.EN) "Technical Settings" else "Paramètres techniques"
    val technicalSettingsSubtitle: String
        get() = if (lang == AppLanguage.EN) "Language, appearance, Health Connect & local data" else "Langue, apparence, Health Connect & données locales"
    val goalsProfileTitle: String
        get() = if (lang == AppLanguage.EN) "Goals & Profile" else "Objectifs & Profil"
    val goalsMacrosCardTitle: String
        get() = if (lang == AppLanguage.EN) "Macros & hydration targets" else "Repères macros & hydratation"
    val goalsMacrosCardSubtitle: String
        get() = if (lang == AppLanguage.EN) {
            "Calculated automatically from your profile and synced with your energy target."
        } else {
            "Calculés automatiquement à partir de votre profil et ajustés à votre budget."
        }
    val goalsStepsTargetLabel: String
        get() = if (lang == AppLanguage.EN) "Steps / day" else "Pas / jour"
    val geminiPlaceholder: String
        get() = if (lang == AppLanguage.EN) {
            "e.g., 150 g grilled salmon, basmati rice, and steamed broccoli"
        } else {
            "Ex : 150 g de saumon grillé, riz basmati et brocoli vapeur"
        }
    val noMealsEmptyTitle: String
        get() = if (lang == AppLanguage.EN) "No meals logged yet" else "Aucun repas noté"
    val noMealsEmptyHint: String
        get() = if (lang == AppLanguage.EN) {
            "Use Open Food Facts / CIQUAL search, Manual entry, or optional BYOK AI estimate above to add your first meal."
        } else {
            "Utilisez la recherche CIQUAL / Open Food Facts, la saisie manuelle ou l'estimation IA (BYOK) ci-dessus."
        }
    val zeroStepsEmptyHint: String
        get() = if (lang == AppLanguage.EN) {
            "0 steps logged for this day — enter your count below or sync Samsung Health."
        } else {
            "0 pas enregistrés pour ce jour — saisissez vos pas ci-dessous ou synchronisez Samsung Health."
        }
    val activityNeutralFooter: String
        get() = if (lang == AppLanguage.EN) {
            "Used to calibrate your daily movement and step benchmarks without calorie tracking."
        } else {
            "Sert à ajuster vos repères de mouvement quotidien et de pas, sans comptage calorique."
        }
    val onboardingNeutralPlanSummary: String
        get() = if (lang == AppLanguage.EN) {
            "Calm, weight-neutral guidance centered on regular meals, hydration, sleep, and gentle movement."
        } else {
            "Accompagnement serein et neutre centré sur la régularité des repas, l'hydratation, le sommeil et le mouvement doux."
        }
    val onboardingSkipBtn: String
        get() = if (lang == AppLanguage.EN) "Skip" else "Passer"
    val onboardingStep2ShortTitle: String
        get() = if (lang == AppLanguage.EN) "Basic profile" else "Profil de base"
    val onboardingStep2Subtitle: String
        get() = if (lang == AppLanguage.EN) {
            "Used only to estimate your baseline energy needs. Everything stays stored locally on your device."
        } else {
            "Sert uniquement à estimer vos besoins de base. Tout reste stocké localement sur votre appareil."
        }
    val onboardingStep3ShortTitle: String
        get() = if (lang == AppLanguage.EN) "Pace & activity" else "Rythme & activité"
    val onboardingStep3Subtitle: String
        get() = if (lang == AppLanguage.EN) {
            "Set your everyday movement and preferred energy pace. You can adjust this anytime."
        } else {
            "Définissez votre mouvement quotidien et votre rythme énergétique. Modifiable à tout moment."
        }
    val onboardingStep4ShortTitle: String
        get() = if (lang == AppLanguage.EN) "Wellness & habits" else "Bien-être & habitudes"
    val onboardingStep4Subtitle: String
        get() = if (lang == AppLanguage.EN) {
            "Optional settings to protect your peace of mind and anchor one concrete habit."
        } else {
            "Réglages optionnels pour préserver votre sérénité et ancrer une habitude concrète."
        }
    val onboardingStep5ShortTitle: String
        get() = if (lang == AppLanguage.EN) "Connection (optional)" else "Connexion (optionnelle)"
    val onboardingStep5Subtitle: String
        get() = if (lang == AppLanguage.EN) {
            "Link Samsung Health via Health Connect to sync steps and workouts automatically, or set it up later in Settings."
        } else {
            "Reliez Samsung Health via Health Connect pour synchroniser automatiquement vos pas et séances, ou reportez à plus tard dans les Paramètres."
        }
    val onboardingHcConnectedTitle: String
        get() = if (lang == AppLanguage.EN) "Samsung Health connected" else "Samsung Health connecté"
    val onboardingHcConnectedBody: String
        get() = if (lang == AppLanguage.EN) {
            "Read permissions are active. Your steps and workouts will sync automatically."
        } else {
            "Les autorisations de lecture sont actives. Vos pas et séances se synchroniseront automatiquement."
        }
    val onboardingHcLaterHint: String
        get() = if (lang == AppLanguage.EN) {
            "You can connect or pause Health Connect anytime from Technical Settings."
        } else {
            "Vous pourrez connecter ou mettre en pause Health Connect à tout moment depuis les Paramètres techniques."
        }
    val onboardingReadyTitle: String
        get() = if (lang == AppLanguage.EN) "Your starting benchmarks" else "Vos repères de départ"
    val onboardingLaterBtn: String
        get() = if (lang == AppLanguage.EN) "Later" else "Plus tard"
    val onboardingPillar1: String
        get() = if (lang == AppLanguage.EN) "Clear daily energy & protein benchmarks" else "Repères quotidiens clairs en énergie et protéines"
    val onboardingPillar2: String
        get() = if (lang == AppLanguage.EN) "Smoothed EMA trend that ignores water spikes" else "Courbe EMA lissée contre les variations d'eau"
    val onboardingPillar3: String
        get() = if (lang == AppLanguage.EN) "Calm, guilt-free AI Coach & optional neutral mode" else "Coach IA calme, sans culpabilité et mode neutre optionnel"
    val onboardingStep3NeutralShortcutTitle: String
        get() = if (lang == AppLanguage.EN) "Prefer to skip calorie targets?" else "Préférez-vous avancer sans chiffres caloriques ?"
    val onboardingStep3NeutralShortcutSubtitle: String
        get() = if (lang == AppLanguage.EN) {
            "Enable Neutral Wellness Mode (ED-safe) now to hide deficit sliders and calorie numbers."
        } else {
            "Activez le Mode bien-être neutre (TCA) dès maintenant pour masquer le déficit et les calories."
        }
    val hcErrorUnavailable: String
        get() = if (lang == AppLanguage.EN) {
            "Health Connect is not available on this device."
        } else {
            "Health Connect n'est pas disponible sur cet appareil."
        }
    val hcErrorPermissionsMissing: String
        get() = if (lang == AppLanguage.EN) {
            "Health Connect permissions are required to read Samsung Health."
        } else {
            "Autorisations Health Connect requises pour lire Samsung Health."
        }
    fun hcErrorReadFailed(detail: String?): String = if (lang == AppLanguage.EN) {
        "Health Connect read failed: ${detail ?: "internal error"}."
    } else {
        "Échec de lecture Health Connect : ${detail ?: "erreur interne"}."
    }
    fun hcRefreshedBanner(steps: Int, activeKcal: Int, neutralMode: Boolean): String = when {
        neutralMode && lang == AppLanguage.EN -> "Health Connect refreshed ($steps steps)."
        neutralMode -> "Health Connect actualisé ($steps pas)."
        lang == AppLanguage.EN -> "Health Connect refreshed ($steps steps • $activeKcal active kcal)."
        else -> "Health Connect actualisé ($steps pas • $activeKcal kcal actives)."
    }
    val emptyWeightsPlaceholder: String
        get() = if (lang == AppLanguage.EN) "No weigh-ins or waist entries logged yet." else "Aucune pesée ni mesure de tour de taille enregistrée."
    val editWeighInCd: String
        get() = if (lang == AppLanguage.EN) "Edit measurement" else "Modifier cette mesure"
    val editWeighInTitle: String
        get() = if (lang == AppLanguage.EN) "Edit weigh-in" else "Modifier la pesée"
    val editWaistTitle: String
        get() = if (lang == AppLanguage.EN) "Edit waist measurement" else "Modifier le tour de taille"
    val editBodyMetricsTitle: String
        get() = if (lang == AppLanguage.EN) "Edit weight & waist" else "Modifier poids & tour de taille"
    val ebmUncertaintyCardTitle: String
        get() = if (lang == AppLanguage.EN) "Estimated ranges (uncertainty)" else "Marges d'incertitude estimées"
    val bmrShortLabel: String
        get() = if (lang == AppLanguage.EN) "Baseline BMR" else "Métabolisme basal (MB)"
    val tdeeEstimateLabel: String
        get() = if (lang == AppLanguage.EN) "Estimated TDEE" else "TDEE estimé"
    fun uncertaintyRangeLine(lowKcal: Int, highKcal: Int, marginPct: Int): String = if (lang == AppLanguage.EN) {
        "$lowKcal–$highKcal\u00A0kcal (±$marginPct%)"
    } else {
        "$lowKcal–$highKcal\u00A0kcal (±$marginPct\u00A0%)"
    }
    fun dashboardUncertaintySummary(
        tdeeLow: Int,
        tdeeHigh: Int,
        tdeeMarginPct: Int,
        bmrLow: Int,
        bmrHigh: Int
    ): String = if (lang == AppLanguage.EN) {
        "TDEE range: $tdeeLow–$tdeeHigh\u00A0kcal/d (±$tdeeMarginPct%) • BMR: $bmrLow–$bmrHigh\u00A0kcal"
    } else {
        "Fourchette TDEE : $tdeeLow–$tdeeHigh\u00A0kcal/j (±$tdeeMarginPct\u00A0%) • MB : $bmrLow–$bmrHigh\u00A0kcal"
    }
    val sourcesLimitsTitle: String
        get() = if (lang == AppLanguage.EN) "Sources & limitations" else "Sources & limites"
    val sourcesReferencesHeading: String
        get() = if (lang == AppLanguage.EN) "General benchmarks used" else "Repères généraux utilisés"
    val sourcesReferencesBody: String
        get() = if (lang == AppLanguage.EN) {
            "• Baseline BMR uses the Mifflin-St Jeor equation and weight trends use an exponential moving average (EMA) to dampen water-weight noise.\n" +
                "• Nutrition, protein, fiber, and activity ranges reflect general public guidance from ANSES, WHO, NICE, and ISSN/ACSM.\n" +
                "• $OFFICIAL_APP_TITLE has not undergone formal clinical validation and is not a certified medical device."
        } else {
            "• L'estimation initiale du métabolisme basal (MB) utilise l'équation de Mifflin-St Jeor et la courbe de poids un lissage exponentiel (EMA) pour atténuer les variations hydriques.\n" +
                "• Les repères en nutrition, protéines, fibres et activité physique s'appuient sur les orientations publiques générales (ANSES, OMS, NICE, ISSN/ACSM).\n" +
                "• $OFFICIAL_APP_TITLE n'a pas fait l'objet d'une validation clinique formelle et n'est pas un dispositif médical certifié."
        }
    val sourcesLimitationsHeading: String
        get() = if (lang == AppLanguage.EN) "Model limitations" else "Limites du modèle"
    val sourcesLimitationsBody: String
        get() = if (lang == AppLanguage.EN) {
            "• Linear approximation (7,700 kcal/kg): converting weight change to energy balance is a simplified estimate and does not capture individual metabolic adaptation or glycogen/water shifts.\n" +
                "• Logging & photo estimation bias: manual portions and AI/photo estimates commonly carry a ±15–30% margin of error (oils, sauces, cooking methods).\n" +
                "• Excluded situations: these calculations do not apply during pregnancy, breastfeeding, under age 18, or with chronic conditions (e.g., type 1 diabetes, kidney or heart disease, endocrine disorders, or active eating disorders). Consult a qualified clinician."
        } else {
            "• Approximation linéaire (7 700 kcal/kg) : la conversion entre variation de poids et bilan énergétique reste simplifiée et ne modélise pas l'adaptation métabolique individuelle ni les variations d'eau/glycogène.\n" +
                "• Biais de déclaration et d'estimation photo : les portions saisies ou estimées par photo/IA comportent fréquemment une marge d'erreur de ±15 à 30 % (huiles, sauces, cuisson).\n" +
                "• Situations non couvertes : ces calculs ne s'appliquent pas en cas de grossesse, d'allaitement, avant 18 ans ou de pathologies chroniques (ex. diabète de type 1, insuffisance rénale ou cardiaque, troubles endocriniens, TCA actifs). Un avis médical ou diététique reste indispensable."
        }
    val tcaDisableDialogTitle: String
        get() = if (lang == AppLanguage.EN) "Turn off neutral wellness mode?" else "Désactiver le mode bien-être neutre ?"
    val tcaDisableDialogBody: String
        get() = if (lang == AppLanguage.EN) {
            "You recorded an eating disorder history. Turning off neutral mode will display calorie targets, energy deficits, and weight trends again.\n\nYour history flag will stay preserved for your safety, a gentle reminder will remain visible, and you can re-enable neutral mode anytime."
        } else {
            "Vous avez signalé un antécédent de TCA. Désactiver le mode bien-être neutre réaffichera les objectifs caloriques, le déficit énergétique et la courbe de poids.\n\nVotre antécédent restera conservé par sécurité, un rappel bienveillant restera affiché, et vous pourrez réactiver le mode neutre à tout moment."
        }
    val tcaDisableKeepNeutralBtn: String
        get() = if (lang == AppLanguage.EN) "Stay in neutral mode" else "Rester en mode neutre"
    val tcaDisableConfirmBtn: String
        get() = if (lang == AppLanguage.EN) "Turn off anyway" else "Désactiver quand même"
    val tcaHistoryPreservedReminder: String
        get() = if (lang == AppLanguage.EN) {
            "ED history preserved: neutral wellness mode is currently off. Re-enable it anytime if calorie or scale numbers feel stressful."
        } else {
            "Antécédent TCA conservé : le mode bien-être neutre est actuellement désactivé. Réactivez-le à tout moment si les chiffres deviennent pesants."
        }
    val carbsLabel: String
        get() = if (lang == AppLanguage.EN) "Carbs" else "Glucides"
    val fatLabel: String
        get() = if (lang == AppLanguage.EN) "Fat" else "Lipides"
    val atwaterWarningTitle: String
        get() = if (lang == AppLanguage.EN) "Calorie / macro mismatch (Atwater)" else "Écart calories / macros (Atwater)"
    fun atwaterWarningBody(atwaterKcal: Int, enteredKcal: Int, deviationPct: Int): String = if (lang == AppLanguage.EN) {
        "4×P + 4×C + 9×F gives $atwaterKcal kcal vs $enteredKcal kcal ($deviationPct% difference)."
    } else {
        "4×P + 4×G + 9×L donne $atwaterKcal kcal contre $enteredKcal kcal ($deviationPct % d'écart)."
    }
    fun atwaterRecalculateBtn(atwaterKcal: Int): String = if (lang == AppLanguage.EN) {
        "Recalculate ($atwaterKcal kcal)"
    } else {
        "Recalculer ($atwaterKcal kcal)"
    }
    val zeroKcalRequiredHint: String
        get() = if (lang == AppLanguage.EN) {
            "Enter a positive energy value (> 0 kcal) before saving."
        } else {
            "Saisissez une valeur énergétique positive (> 0 kcal) avant d'enregistrer."
        }
    fun rapidLossAlertTitle(weeklyLossPct: Double): String = if (lang == AppLanguage.EN) {
        "Rapid weight loss detected (${LocaleFormatters.format1(weeklyLossPct, lang)}% / wk)"
    } else {
        "Perte rapide détectée (${LocaleFormatters.formatFr1(weeklyLossPct)} % / sem.)"
    }
    fun rapidLossAlertMessage(thresholdPct: Double): String = if (lang == AppLanguage.EN) {
        "A pace above ${LocaleFormatters.format1(thresholdPct, lang)}%/week increases fatigue and lean-mass loss risk."
    } else {
        "Un rythme > ${LocaleFormatters.formatFr1(thresholdPct)} %/sem augmente le risque de fatigue et fonte musculaire."
    }
    val rapidLossAlertRecommendation: String
        get() = if (lang == AppLanguage.EN) {
            "Ease the deficit slightly (+150–250 kcal/day) and keep protein steady."
        } else {
            "Réduisez légèrement le déficit (+150–250 kcal/j) et gardez vos protéines."
        }
    val barcodeScanCd: String
        get() = if (lang == AppLanguage.EN) "Scan or enter a barcode" else "Scanner ou saisir un code-barres"
    val barcodeDialogTitle: String
        get() = if (lang == AppLanguage.EN) "Barcode lookup" else "Recherche par code-barres"
    val barcodeDialogHint: String
        get() = if (lang == AppLanguage.EN) {
            "Instant lookup in local Room cache, then Open Food Facts."
        } else {
            "Recherche instantanée dans le cache local Room puis sur Open Food Facts."
        }
    val barcodeInputLabel: String
        get() = if (lang == AppLanguage.EN) "EAN-8 / EAN-13 barcode" else "Code-barres EAN-8 / EAN-13"
    val barcodeInvalidHint: String
        get() = if (lang == AppLanguage.EN) {
            "Enter a valid EAN-8 (8 digits) or EAN-13 (13 digits) barcode."
        } else {
            "Saisissez un code EAN-8 (8 chiffres) ou EAN-13 (13 chiffres) valide."
        }
    val barcodeChecksumError: String
        get() = if (lang == AppLanguage.EN) {
            "Invalid EAN check digit — please check for a typo."
        } else {
            "Clé de contrôle EAN invalide — vérifiez une éventuelle faute de frappe."
        }
    val barcodeNoCameraFallbackHint: String
        get() = if (lang == AppLanguage.EN) {
            "Type the EAN-8 or EAN-13 code below, or pick a product already cached in Room."
        } else {
            "Saisissez directement le code EAN-8 / EAN-13 ci-dessous ou choisissez un produit déjà en cache Room."
        }
    val barcodeRecentCacheHeading: String
        get() = if (lang == AppLanguage.EN) "Recent local cache (offline)" else "Cache local récent (hors-ligne)"
    val barcodeFoundInRoomBadge: String
        get() = if (lang == AppLanguage.EN) "Found in Room (offline OK)" else "Trouvé dans Room (hors-ligne OK)"
    val barcodeOfflineTitle: String
        get() = if (lang == AppLanguage.EN) "Not in local cache & offline" else "Absent du cache local et hors-ligne"
    fun barcodeOfflineBody(code: String): String = if (lang == AppLanguage.EN) {
        "Barcode $code is not cached locally yet and the network is unreachable. Estimate with AI (or save an offline draft) or use manual entry."
    } else {
        "Le code $code n'est pas encore en cache local et le réseau est indisponible. Vous pouvez estimer avec l'IA ou utiliser la saisie manuelle."
    }
    val barcodeUnknownTitle: String
        get() = if (lang == AppLanguage.EN) "Unknown on Open Food Facts" else "Inconnu sur Open Food Facts"
    fun barcodeUnknownBody(code: String): String = if (lang == AppLanguage.EN) {
        "Barcode $code is valid but not listed on Open Food Facts. Create a local entry to save it in Room for instant offline reuse."
    } else {
        "Le code $code est valide mais absent d'Open Food Facts. Créez une fiche locale pour l'enregistrer dans Room et le retrouver hors-ligne."
    }
    val createLocalFoodBtn: String
        get() = if (lang == AppLanguage.EN) "Create local entry" else "Créer une fiche locale"
    val createLocalFoodDialogTitle: String
        get() = if (lang == AppLanguage.EN) "Create local food entry" else "Nouvelle fiche locale"
    val localFoodSavedBadge: String
        get() = if (lang == AppLanguage.EN) "Local entry" else "Fiche locale"
    val brandOptionalLabel: String
        get() = if (lang == AppLanguage.EN) "Brand (optional)" else "Marque (optionnel)"
    val kcalPer100gLabel: String
        get() = "kcal / 100 g"
    val servingGramsOptionalLabel: String
        get() = if (lang == AppLanguage.EN) "Typical serving (g)" else "Portion habituelle (g)"
    val barcodeCameraScanBtn: String
        get() = if (lang == AppLanguage.EN) "Scan with camera app" else "Scanner avec la caméra"
    val barcodeLookupBtn: String
        get() = if (lang == AppLanguage.EN) "Look up" else "Rechercher"
    val localCiqualBadge: String
        get() = "Ciqual · ANSES"
    val localCacheBadge: String
        get() = if (lang == AppLanguage.EN) "Local cache" else "Cache local"
    val offlineLocalFallbackNotice: String
        get() = if (lang == AppLanguage.EN) {
            "Offline mode: showing local Ciqual & cached Room results."
        } else {
            "Mode hors-ligne : affichage des résultats locaux (Ciqual + cache Room)."
        }
    val notFoundAiFallbackTitle: String
        get() = if (lang == AppLanguage.EN) {
            "Homemade meal or product not found?"
        } else {
            "Plat maison ou produit introuvable ?"
        }
    val notFoundAiFallbackBody: String
        get() = if (lang == AppLanguage.EN) {
            "Estimate macros in natural language with the AI coach, then review before saving."
        } else {
            "Estimez les macros en langage naturel avec l'IA, puis vérifiez avant d'enregistrer."
        }
    val estimateWithAiBtn: String
        get() = if (lang == AppLanguage.EN) "Estimate with AI" else "Estimer avec l'IA"
}

val FrenchStrings = AppStrings(
    lang = AppLanguage.FR,
    tabHome = "Accueil",
    tabMeals = "Repas",
    tabTracking = "Suivi",
    tabCoach = "Coach IA",
    today = "Aujourd'hui",
    save = "Enregistrer",
    cancel = "Annuler",
    add = "Ajouter",
    delete = "Supprimer",
    retry = "Réessayer",
    back = "Retour",
    close = "Fermer",
    share = "Partager",
    understood = "Compris",
    settingsCd = "Paramètres",
    prevDayCd = "Jour précédent",
    nextDayCd = "Jour suivant",
    pickDateCd = "Choisir une date",
    clearCd = "Effacer",
    protShort = "prot.",
    carbsShort = "gluc.",
    fatShort = "lip.",
    fiberShort = "fib.",
    greetingPrefix = "Bonjour",
    neutralWellnessBadge = "Mode neutre",
    wellnessTodayTitle = "Repères du jour",
    mealsLoggedCount = { n -> "$n repas noté(s) aujourd'hui" },
    dailyKcalGoal = "Budget énergétique du jour",
    kcalRemaining = "kcal restantes",
    kcalOverToday = "kcal au-delà du repère",
    proteinLabel = "Protéines",
    fiberLabel = "Fibres",
    hydrationLabel = "Hydratation",
    stepsLabel = "Pas",
    activeLabel = "Actives",
    checklistTitle = "Checklist du jour",
    checklistAuto = "Auto",
    checklistManual = "Manuel",
    checklistCompletedCd = "Fait",
    checklistPendingCd = "À faire",
    pinnedRuleTitle = "Règle SI-ALORS active",
    trendsTitle = "Tendances",
    deltaEmaLabel = "Évolution EMA",
    day1Label = "Jour 1",
    energyLabel = "Énergie moy.",
    adherenceLabel = "Régularité",
    plateauBanner = "Stabilité EMA observée : priorisez les pas quotidiens (NEAT), le sommeil et les portions denses avant d'ajuster le budget.",
    hcChecking = "Vérification Health Connect...",
    hcUnavailable = "Health Connect indisponible",
    hcSyncing = "Synchronisation Samsung Health...",
    hcPaused = "Samsung Health en pause",
    hcConnectCta = "Connecter Samsung Health",
    hcRefreshCd = "Synchroniser Samsung Health",
    hcInstallPlayStore = "Installer Health Connect",
    hcConnectDescription = "Synchronisez automatiquement vos pas, calories actives, séances et pesées depuis Samsung Health.",
    hcAlreadyGrantedPaused = "Autorisations accordées. Réactivez la synchronisation quand vous le souhaitez.",
    hcReactivateBtn = "Réactiver la synchro",
    hcConnectedPrefix = "Connecté",
    hcSyncedAt = { t -> "synchro $t" },
    hcNoDataToday = "Aucune donnée reçue pour aujourd'hui pour le moment.",
    hcHistoricalNotice = "Aucun historique antérieur partagé par Samsung Health pour le moment. Vous pouvez lancer un import manuel sur 7 ou 30 j ci-dessous.",
    hcRefreshingBtn = "Synchro...",
    hcRefreshBtn = "Actualiser",
    hcOpenSettingsCd = "Ouvrir Health Connect",
    hcPauseCd = "Mettre en pause Health Connect",
    hcImport7d = "Importer 7 j",
    hcImport30d = "Importer 30 j",
    geminiTitle = "Estimation rapide IA (BYOK)",
    geminiInputLabel = "Décrivez votre repas ou ajoutez une photo",
    geminiPhotoBtn = "Photo",
    geminiChangePhotoBtn = "Changer",
    geminiCameraBtn = "Caméra",
    geminiGalleryBtn = "Galerie",
    geminiRemovePhotoCd = "Retirer la photo",
    geminiCameraUnavailable = "Aucun appareil photo n'est disponible sur cet appareil.",
    geminiEstimateBtn = "Estimer",
    geminiAnalyzingBtn = "Analyse en cours...",
    geminiSaveDraftBtn = "Brouillon",
    offlineDraftsTitle = "Brouillons hors-ligne en attente",
    offlineDraftRetryBtn = "Analyser",
    pendingLabel = "En attente",
    loggedMealsTitle = { n -> "Repas du jour ($n)" },
    duplicateMealCd = "Dupliquer ce repas",
    deleteMealCd = "Supprimer ce repas",
    searchFoodTitle = "Recherche Open Food Facts",
    searchPlaceholder = "Ex : skyr, avoine, yaourt nature...",
    searchBtn = "Chercher",
    offSearching = "Recherche en ligne...",
    offIdleHint = "Tapez 2 caractères pour l'autocomplétion ou lancez une recherche.",
    offNoResults = { q -> "Aucun produit trouvé pour « $q »." },
    offResultsHint = { n -> "$n produit(s) — valeurs pour 100 g." },
    offFallbackGeminiBtn = "Estimer via IA (BYOK)",
    offSaveOfflineDraftBtn = "Sauver en brouillon",
    manualEntryBtn = "Saisie manuelle",
    manualEntryTitle = { mt -> "Saisie manuelle ($mt)" },
    mealNameLabel = "Nom du repas ou aliment",
    mealReviewTitle = "Vérifier l'estimation IA",
    confidencePrefix = "Confiance",
    portionMode100g = "100 g",
    portionModeServing = "Portion",
    portionModeExact = "Grammes exacts",
    portionGramsLabel = "Quantité (g)",
    portionReferencePrefix = "Base 100 g",
    trackingTitle = "Suivi",
    weighInCardTitle = "Pesée & tour de taille",
    weightKgLabel = "Poids (kg)",
    waistCmOptionalLabel = "Tour de taille (cm)",
    hydrationContextPrompt = "Contexte hydrique (optionnel) :",
    tagNone = "Aucun",
    tagSaltyMeal = "Repas salé",
    tagIntenseWorkout = "Sport intense",
    tagShortSleep = "Nuit courte",
    tagMenstrualCycle = "Cycle menstruel",
    saveWeighInBtn = "Enregistrer la pesée",
    recentWeighInsTitle = "Dernières pesées",
    deleteWeighInCd = "Supprimer cette pesée",
    neutralTrackingNotice = "Mode bien-être neutre actif : la balance et le tour de taille sont masqués. Suivez votre sommeil, votre mouvement et votre ressenti.",
    sleepTitle = "Sommeil de la nuit",
    addWaterCd = "Ajouter 250 ml",
    removeWaterCd = "Retirer 250 ml",
    activityJournalTitle = "Journal d'activité du jour",
    dailyStepsLabel = "Pas du jour",
    cardioMinLabel = "Cardio (min)",
    activeKcalDetectedNote = { kcal -> "Health Connect : $kcal kcal actives détectées aujourd'hui." },
    activityMergeRuleNote = "Priorité anti-doublon : si Health Connect fournit vos pas/kcal actives du jour, ils priment ; toute saisie manuelle bascule le jour en source Manuel.",
    strengthTrainingTitle = "Renforcement musculaire",
    strengthTrainingSubtitle = "Séance effectuée aujourd'hui",
    wellbeingTitle = "Ressenti (humeur, faim, stress)",
    wellbeingEmptyHint = "Optionnel — touchez pour noter de 1 à 5",
    moodLabel = "Humeur",
    hungerLabel = "Faim",
    stressLabel = "Stress",
    collapseWellbeingCd = "Replier le ressenti",
    expandWellbeingCd = "Déplier le ressenti",
    formulaLine = { tdee, def, target -> "TDEE $tdee − $def = $target" },
    workoutsPerWeek = { n -> "$n séance(s)/sem" },
    tdeeIntegratedNote = { tdee -> "TDEE estimé : $tdee kcal/j (intégrant votre activité hebdomadaire)." },
    ifThenInputLabel = "SI [déclencheur], ALORS [action simple]",
    ifThenSaveBtn = "Enregistrer la règle",
    energyGoalTitle = "Objectif énergétique",
    budgetPerDayLabel = "Budget / j",
    deficitLabel = "Déficit",
    estimatedPaceLabel = "Rythme est.",
    paceZeroLabel = "0\u00A0kg/sem",
    paceApproxLabel = { v -> "~ -$v\u00A0kg/sem" },
    maintenanceMark = "Maintien (0)",
    safetyFloorAppliedShort = "Plancher de sécurité actif",
    activityLevelCardTitle = "Niveau d'activité physique",
    dailyActivityLabel = "Activité quotidienne (NEAT)",
    weeklyWorkoutsLabel = "Séances de sport / semaine",
    workoutUnit = { n -> "$n / sem" },
    tdeeEstCompact = { tdee -> "$tdee\u00A0kcal/j" },
    activityBudgetFooter = { target -> "Budget calculé avec votre déficit : $target\u00A0kcal/j." },
    weightChartEmpty = "Enregistrez votre première pesée dans Suivi pour afficher la courbe EMA.",
    weightChartLegendRaw = "Pesées",
    weightChartLegendEma = "Tendance EMA",
    weightChartSmoothingNote = "La courbe EMA lisse les pics hydriques ponctuels (±0,5 à 1,5 kg : sel, sport, sommeil, cycle) sans réagir à une pesée isolée.",
    coachTitle = "Coach IA",
    coachNeutralWelcome = "Bonjour ! Je suis votre **Coach IA** $OFFICIAL_APP_TITLE (mode bien-être neutre).\n" +
        "• Mes repères portent sur votre **satiété**, vos **protéines/fibres**, votre **sommeil** et votre **mouvement**.\n" +
        "• Aucun objectif calorique ni poids ne sera mentionné.",
    coachStandardWelcome = { remKcal, remProt ->
        "Bonjour ! Je suis votre **Coach IA** $OFFICIAL_APP_TITLE, relié à votre journée.\n" +
            "• Il vous reste environ **$remKcal kcal** et **$remProt g de protéines** aujourd'hui.\n" +
            "• Demandez une idée de repas (ajoutable en 1 tap dans Repas), une règle SI-ALORS ou une lecture sereine de votre tendance."
    },
    coachNeutralPrompts = listOf(
        "Proposer un dîner rassasiant riche en protéines",
        "Gérer une envie du soir sans culpabilité",
        "Améliorer mon sommeil et mon niveau de stress",
        "Idée de mouvement doux aujourd'hui"
    ),
    coachStandardPrompts = { remProt, remKcal ->
        listOf(
            "Proposer un dîner $remProt g prot. / $remKcal kcal",
            "Ajuster demain sans compensation",
            "+0,8 kg en 24 h : eau ou graisse ?",
            "Comment relancer un plateau ?"
        )
    },
    coachThinking = "Réponse en cours...",
    coachPlaceholder = "Posez une question au Coach IA...",
    coachSendCd = "Envoyer au Coach IA",
    coachAddToDraftBtn = "Ajouter au brouillon Repas",
    settingsProfileSubNeutral = { name, age -> "$name • $age ans • Mode bien-être neutre" },
    settingsProfileSubStandard = { name, age, cm, bmi -> "$name • $age ans • $cm cm • IMC $bmi" },
    languageCardTitle = "Langue / Language",
    languageCardSubtitle = "Adapte l'interface, les unités et le Coach IA. Le titre officiel « $OFFICIAL_APP_TITLE » reste en anglais.",
    wellnessPersonalizationTitle = "Bien-être & personnalisation",
    tcaSwitchTitle = "Mode bien-être neutre (TCA)",
    tcaSwitchSubtitle = "Masque calories, déficit et courbe de poids sur tous les onglets et adapte le Coach IA.",
    menstrualSwitchTitle = "Contexte « Cycle menstruel »",
    menstrualSwitchSubtitle = "Afficher l'étiquette Cycle menstruel lors de l'enregistrement d'une pesée.",
    appearanceCardTitle = "Apparence",
    dataExportCardTitle = "Données locales & Export",
    dataSummaryLine = { m, w, d -> "$m repas • $w pesées • $d journaux enregistrés sur cet appareil." },
    deleteAllDataBtn = "Supprimer toutes mes données",
    medicalNoticeTitle = "Cadre médical — $OFFICIAL_APP_TITLE",
    medicalNoticeBody = "• $OFFICIAL_APP_TITLE est un outil personnel d'auto-suivi et d'information (non-dispositif médical).\n" +
        "• Les repères s'appuient sur les consensus généraux (Mifflin-St Jeor, lissage EMA, balance énergétique) et doivent être validés par un professionnel de santé pour toute situation clinique.\n" +
        "• Tout traitement médicamenteux (ex. agonistes GLP-1) relève exclusivement d'un médecin.",
    exportReadyTitle = { f -> "Export prêt : $f" },
    exportCacheNote = "Fichier généré localement dans le cache sécurisé de l'appareil.",
    exportShareSubject = { f -> "Export $OFFICIAL_APP_TITLE ($f)" },
    exportShareChooser = "Partager votre export",
    deleteStep1Title = "Étape 1/2 — Sauvegarder avant suppression ?",
    deleteStep1Body = "Cette action effacera définitivement votre profil, vos repas, vos pesées, vos journaux et vos brouillons hors-ligne de cet appareil. Nous vous recommandons d'exporter une copie JSON d'abord.",
    deleteStep1ExportFirstBtn = "Exporter JSON d'abord",
    deleteStep1ContinueBtn = "Continuer vers la suppression",
    deleteStep2Title = "Étape 2/2 — Confirmation définitive",
    deleteStep2Body = "Pour confirmer la suppression irréversible de toutes vos données locales, tapez « SUPPRIMER » ci-dessous.",
    deleteConfirmKeyword = "SUPPRIMER",
    deleteStep2InputLabel = "Tapez SUPPRIMER",
    deleteStep2ConfirmBtn = "Tout effacer définitivement",
    onboardingStepLabel = { step -> "Étape $step / 5" },
    onboardingHeadline = "Avancez à un rythme durable, sans culpabilité",
    onboardingSubtitle = "Repères caloriques mesurables, courbe lissée contre les variations d'eau, synchronisation Samsung Health et Coach IA calme et factuel.",
    onboardingMedicalTitle = "Non-dispositif médical",
    onboardingMedicalBody = "Outil personnel d'auto-suivi ne remplaçant ni un médecin ni un diététicien. Les traitements médicamenteux (ex. GLP-1) relèvent d'un médecin.",
    onboardingNameLabel = "Prénom ou pseudo",
    onboardingDisclaimerCheck = "Je comprends que cette application n'est pas un dispositif médical.",
    onboardingBioSexPrompt = "Sexe / contexte métabolique :",
    onboardingAgeLabel = "Âge (ans)",
    onboardingHeightLabel = "Taille (cm)",
    onboardingWeightLabel = "Poids initial (kg)",
    onboardingWaistLabel = "Tour de taille (cm)",
    onboardingErrAgeMissing = "Renseignez votre âge (en années).",
    onboardingErrAdultOnly = "Application réservée aux adultes (18 ans et +).",
    onboardingErrAgeRange = "Vérifiez l'âge saisi (18 à 99 ans).",
    onboardingErrHeightRange = "Taille attendue entre 130 et 225 cm.",
    onboardingErrWeightRange = "Poids attendu entre 35 et 260 kg.",
    onboardingDietTitle = "Préférence alimentaire",
    onboardingIfThenTitle = "Règle comportementale SI-ALORS",
    onboardingIfThenCustomLabel = "Votre règle SI-ALORS personnalisée",
    onboardingContinueBtn = "Continuer",
    onboardingStartBtn = "Démarrer"
)

val EnglishStrings = AppStrings(
    lang = AppLanguage.EN,
    tabHome = "Home",
    tabMeals = "Meals",
    tabTracking = "Track",
    tabCoach = "AI Coach",
    today = "Today",
    save = "Save",
    cancel = "Cancel",
    add = "Add",
    delete = "Delete",
    retry = "Retry",
    back = "Back",
    close = "Close",
    share = "Share",
    understood = "Got it",
    settingsCd = "Settings",
    prevDayCd = "Previous day",
    nextDayCd = "Next day",
    pickDateCd = "Pick a date",
    clearCd = "Clear",
    protShort = "prot.",
    carbsShort = "carbs",
    fatShort = "fat",
    fiberShort = "fiber",
    greetingPrefix = "Hello",
    neutralWellnessBadge = "Neutral mode",
    wellnessTodayTitle = "Today's anchors",
    mealsLoggedCount = { n -> "$n meal(s) logged today" },
    dailyKcalGoal = "Daily energy budget",
    kcalRemaining = "kcal left",
    kcalOverToday = "kcal above target",
    proteinLabel = "Protein",
    fiberLabel = "Fiber",
    hydrationLabel = "Hydration",
    stepsLabel = "Steps",
    activeLabel = "Active",
    checklistTitle = "Daily checklist",
    checklistAuto = "Auto",
    checklistManual = "Manual",
    checklistCompletedCd = "Completed",
    checklistPendingCd = "Pending",
    pinnedRuleTitle = "Active IF-THEN rule",
    trendsTitle = "Trends",
    deltaEmaLabel = "EMA change",
    day1Label = "Day 1",
    energyLabel = "Avg. energy",
    adherenceLabel = "Consistency",
    plateauBanner = "Stable EMA trend observed: prioritize daily steps (NEAT), sleep, and dense portions before lowering your target.",
    hcChecking = "Checking Health Connect...",
    hcUnavailable = "Health Connect unavailable",
    hcSyncing = "Syncing Samsung Health...",
    hcPaused = "Samsung Health paused",
    hcConnectCta = "Connect Samsung Health",
    hcRefreshCd = "Sync Samsung Health",
    hcInstallPlayStore = "Install Health Connect",
    hcConnectDescription = "Automatically sync steps, active calories, workouts, and weigh-ins from Samsung Health.",
    hcAlreadyGrantedPaused = "Permissions already granted. Resume sync whenever you want.",
    hcReactivateBtn = "Resume sync",
    hcConnectedPrefix = "Connected",
    hcSyncedAt = { t -> "synced $t" },
    hcNoDataToday = "No data received for today yet.",
    hcHistoricalNotice = "No earlier history is currently shared by Samsung Health. You can run a manual 7d or 30d import below.",
    hcRefreshingBtn = "Syncing...",
    hcRefreshBtn = "Refresh",
    hcOpenSettingsCd = "Open Health Connect",
    hcPauseCd = "Pause Health Connect",
    hcImport7d = "Import 7d",
    hcImport30d = "Import 30d",
    geminiTitle = "Quick AI estimate (BYOK)",
    geminiInputLabel = "Describe your meal or add a photo",
    geminiPhotoBtn = "Photo",
    geminiChangePhotoBtn = "Change",
    geminiCameraBtn = "Camera",
    geminiGalleryBtn = "Gallery",
    geminiRemovePhotoCd = "Remove photo",
    geminiCameraUnavailable = "No camera app is available on this device.",
    geminiEstimateBtn = "Estimate",
    geminiAnalyzingBtn = "Analyzing...",
    geminiSaveDraftBtn = "Save draft",
    offlineDraftsTitle = "Pending offline drafts",
    offlineDraftRetryBtn = "Analyze",
    pendingLabel = "Pending",
    loggedMealsTitle = { n -> "Meals logged ($n)" },
    duplicateMealCd = "Duplicate this meal",
    deleteMealCd = "Delete this meal",
    searchFoodTitle = "Open Food Facts search",
    searchPlaceholder = "e.g., Greek yogurt, oats, chicken breast...",
    searchBtn = "Search",
    offSearching = "Searching online...",
    offIdleHint = "Type 2+ characters for suggestions or tap Search.",
    offNoResults = { q -> "No products found for \"$q\"." },
    offResultsHint = { n -> "$n product(s) — values per 100 g." },
    offFallbackGeminiBtn = "Estimate with AI (BYOK)",
    offSaveOfflineDraftBtn = "Save offline draft",
    manualEntryBtn = "Manual entry",
    manualEntryTitle = { mt -> "Manual entry ($mt)" },
    mealNameLabel = "Meal or food name",
    mealReviewTitle = "Review AI estimate",
    confidencePrefix = "Confidence",
    portionMode100g = "100 g",
    portionModeServing = "Serving",
    portionModeExact = "Exact grams",
    portionGramsLabel = "Amount (g)",
    portionReferencePrefix = "Per 100 g",
    trackingTitle = "Track",
    weighInCardTitle = "Weigh-in & waist",
    weightKgLabel = "Weight (kg)",
    waistCmOptionalLabel = "Waist (cm)",
    hydrationContextPrompt = "Water retention context (optional):",
    tagNone = "None",
    tagSaltyMeal = "Salty meal",
    tagIntenseWorkout = "Hard workout",
    tagShortSleep = "Short sleep",
    tagMenstrualCycle = "Menstrual cycle",
    saveWeighInBtn = "Save weigh-in",
    recentWeighInsTitle = "Recent weigh-ins",
    deleteWeighInCd = "Delete weigh-in",
    neutralTrackingNotice = "Neutral wellness mode is active: weight and waist logs are hidden. Track sleep, movement, and how you feel.",
    sleepTitle = "Last night's sleep",
    addWaterCd = "Add 250 ml",
    removeWaterCd = "Remove 250 ml",
    activityJournalTitle = "Today's activity log",
    dailyStepsLabel = "Daily steps",
    cardioMinLabel = "Cardio (min)",
    activeKcalDetectedNote = { kcal -> "Health Connect: $kcal active kcal detected today." },
    activityMergeRuleNote = "No double-counting: when Health Connect provides today's steps/active kcal, they take priority; manual edits switch the day to Manual.",
    strengthTrainingTitle = "Strength training",
    strengthTrainingSubtitle = "Session completed today",
    wellbeingTitle = "Check-in (mood, hunger, stress)",
    wellbeingEmptyHint = "Optional — tap to rate from 1 to 5",
    moodLabel = "Mood",
    hungerLabel = "Hunger",
    stressLabel = "Stress",
    collapseWellbeingCd = "Collapse check-in",
    expandWellbeingCd = "Expand check-in",
    formulaLine = { tdee, def, target -> "TDEE $tdee − $def = $target" },
    workoutsPerWeek = { n -> "$n workout(s)/wk" },
    tdeeIntegratedNote = { tdee -> "Estimated TDEE: $tdee kcal/day (already includes your weekly workouts)." },
    ifThenInputLabel = "IF [trigger], THEN [simple action]",
    ifThenSaveBtn = "Save rule",
    energyGoalTitle = "Energy goal",
    budgetPerDayLabel = "Budget / day",
    deficitLabel = "Deficit",
    estimatedPaceLabel = "Est. pace",
    paceZeroLabel = "0\u00A0kg/wk",
    paceApproxLabel = { v -> "~ -$v\u00A0kg/wk" },
    maintenanceMark = "Maintenance (0)",
    safetyFloorAppliedShort = "Safety floor active",
    activityLevelCardTitle = "Physical activity level",
    dailyActivityLabel = "Daily movement (NEAT)",
    weeklyWorkoutsLabel = "Workouts / week",
    workoutUnit = { n -> "$n / wk" },
    tdeeEstCompact = { tdee -> "$tdee\u00A0kcal/d" },
    activityBudgetFooter = { target -> "Calculated budget with your deficit: $target\u00A0kcal/day." },
    weightChartEmpty = "Log your first weigh-in in Track to display your smoothed EMA trend.",
    weightChartLegendRaw = "Weigh-ins",
    weightChartLegendEma = "EMA trend",
    weightChartSmoothingNote = "The EMA curve smooths normal water fluctuations (±0.5–1.5 kg from sodium, training, sleep, or cycle) so single spikes never skew your trend.",
    coachTitle = "AI Coach",
    coachNeutralWelcome = "Hello! I'm your **$OFFICIAL_APP_TITLE** AI Coach (neutral wellness mode).\n" +
        "• Guidance focuses on **satiety**, **protein & fiber**, **sleep**, and **gentle movement**.\n" +
        "• Calorie targets and scale weight are never brought up.",
    coachStandardWelcome = { remKcal, remProt ->
        "Hello! I'm your **$OFFICIAL_APP_TITLE** AI Coach, synced with your day.\n" +
            "• You have about **$remKcal kcal** and **$remProt g of protein** remaining today.\n" +
            "• Ask for a meal idea (1-tap send to Meals draft), an IF-THEN habit, or a calm read on your trend."
    },
    coachNeutralPrompts = listOf(
        "Suggest a filling high-protein dinner",
        "Handle evening cravings without guilt",
        "Improve my sleep and stress recovery",
        "Gentle movement idea for today"
    ),
    coachStandardPrompts = { remProt, remKcal ->
        listOf(
            "Suggest a dinner: $remProt g prot / $remKcal kcal",
            "Reset tomorrow without over-restricting",
            "+0.8 kg in 24h: water or fat?",
            "How to navigate a weight plateau?"
        )
    },
    coachThinking = "Thinking...",
    coachPlaceholder = "Ask your AI Coach...",
    coachSendCd = "Send to AI Coach",
    coachAddToDraftBtn = "Add to Meal draft",
    settingsProfileSubNeutral = { name, age -> "$name • $age yrs • Neutral wellness mode" },
    settingsProfileSubStandard = { name, age, cm, bmi -> "$name • $age yrs • $cm cm • BMI $bmi" },
    languageCardTitle = "Language / Langue",
    languageCardSubtitle = "Updates the interface, formatting, and AI Coach language. The official title \"$OFFICIAL_APP_TITLE\" always remains in English.",
    wellnessPersonalizationTitle = "Wellness & personalization",
    tcaSwitchTitle = "Neutral wellness mode (ED-safe)",
    tcaSwitchSubtitle = "Hides calories, deficit, and weight trend across all tabs and adapts the AI Coach.",
    menstrualSwitchTitle = "\"Menstrual cycle\" context",
    menstrualSwitchSubtitle = "Show the Menstrual cycle tag when logging a weigh-in.",
    appearanceCardTitle = "Appearance",
    dataExportCardTitle = "Local data & Export",
    dataSummaryLine = { m, w, d -> "$m meals • $w weigh-ins • $d daily logs stored locally on this device." },
    deleteAllDataBtn = "Delete all my data",
    medicalNoticeTitle = "Medical notice — $OFFICIAL_APP_TITLE",
    medicalNoticeBody = "• $OFFICIAL_APP_TITLE is a personal self-tracking and educational tool (not a medical device).\n" +
        "• Formulas rely on general evidence-based guidelines (Mifflin-St Jeor, EMA smoothing, energy balance) and should be reviewed with a qualified healthcare clinician for clinical use.\n" +
        "• Any prescription medication (e.g., GLP-1 agonists) is strictly managed by a physician.",
    exportReadyTitle = { f -> "Export ready: $f" },
    exportCacheNote = "File generated locally in the app's private cache.",
    exportShareSubject = { f -> "$OFFICIAL_APP_TITLE Export ($f)" },
    exportShareChooser = "Share your export",
    deleteStep1Title = "Step 1/2 — Back up before deleting?",
    deleteStep1Body = "This will permanently erase your profile, meals, weigh-ins, daily logs, and offline drafts from this device. We recommend exporting a JSON backup first.",
    deleteStep1ExportFirstBtn = "Export JSON first",
    deleteStep1ContinueBtn = "Continue to deletion",
    deleteStep2Title = "Step 2/2 — Final confirmation",
    deleteStep2Body = "To permanently erase all local data, type \"DELETE\" below.",
    deleteConfirmKeyword = "DELETE",
    deleteStep2InputLabel = "Type DELETE",
    deleteStep2ConfirmBtn = "Erase everything permanently",
    onboardingStepLabel = { step -> "Step $step / 5" },
    onboardingHeadline = "Sustainable weight care, without guilt",
    onboardingSubtitle = "Measurable energy targets, water-smoothed EMA trends, Samsung Health sync, and a calm, factual AI Coach.",
    onboardingMedicalTitle = "Not a medical device",
    onboardingMedicalBody = "Personal tracking tool that does not replace a physician or registered dietitian. Medications (e.g., GLP-1) are managed strictly by a doctor.",
    onboardingNameLabel = "First name or nickname",
    onboardingDisclaimerCheck = "I understand this application is not a medical device.",
    onboardingBioSexPrompt = "Sex / metabolic baseline:",
    onboardingAgeLabel = "Age (years)",
    onboardingHeightLabel = "Height (cm)",
    onboardingWeightLabel = "Starting weight (kg)",
    onboardingWaistLabel = "Waist (cm)",
    onboardingErrAgeMissing = "Please enter your age in years.",
    onboardingErrAdultOnly = "This app is designed for adults (18+).",
    onboardingErrAgeRange = "Please check age (18 to 99 years).",
    onboardingErrHeightRange = "Expected height between 130 and 225 cm.",
    onboardingErrWeightRange = "Expected weight between 35 and 260 kg.",
    onboardingDietTitle = "Dietary preference",
    onboardingIfThenTitle = "IF-THEN behavioral rule",
    onboardingIfThenCustomLabel = "Your custom IF-THEN rule",
    onboardingContinueBtn = "Continue",
    onboardingStartBtn = "Get started"
)

fun stringsFor(lang: AppLanguage): AppStrings = when (lang) {
    AppLanguage.FR -> FrenchStrings
    AppLanguage.EN -> EnglishStrings
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { FrenchStrings }
