package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.health.HealthConnectAvailability
import com.example.data.health.HealthConnectManager
import com.example.data.health.HealthConnectSyncState
import com.example.domain.ActivityLevel
import com.example.domain.AppLanguage
import com.example.domain.BiologicalSex
import com.example.domain.GoalType
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.OFFICIAL_APP_TITLE
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import com.example.domain.label
import com.example.domain.stringsFor
import com.example.ui.components.ActivitySlidersCard
import com.example.ui.components.EnergyDeficitSliderCard
import com.example.ui.components.FixedMetricInputCell
import com.example.ui.components.IfThenTemplates
import com.example.ui.components.InfoTooltipIcon
import com.example.ui.components.StatusDotText

private const val TOTAL_ONBOARDING_STEPS = 5

/**
 * 5-step guided first-run onboarding for SteadyPace: Gentle Weight & Meal Coach:
 * 1. Welcome & language (FR / EN) + non-medical acknowledgement
 * 2. Basic profile (sex/context + optional Menstrual cycle toggle, age, height, initial weight, waist)
 * 3. Pace & activity (NEAT, weekly workouts, 0..-900 kcal slider with live TDEE/budget preview)
 * 4. Wellness & habits (optional TCA neutral wellness mode + initial IF-THEN rule)
 * 5. Connection (optional Samsung Health / Health Connect setup + compact starting benchmarks)
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    healthConnectState: HealthConnectSyncState = HealthConnectSyncState(),
    onRequestSamsungHealthConnect: () -> Unit = {},
    onComplete: (UserProfile) -> Unit
) {
    val context = LocalContext.current

    var selectedLang by remember { mutableStateOf(AppLanguage.EN) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var ageText by rememberSaveable { mutableStateOf("34") }
    var sex by remember { mutableStateOf(BiologicalSex.NEUTRAL) }
    var showMenstrualCycle by rememberSaveable { mutableStateOf(false) }
    var menstrualManuallySet by rememberSaveable { mutableStateOf(false) }
    var heightText by rememberSaveable { mutableStateOf("170") }
    var weightText by rememberSaveable { mutableStateOf("78") }
    var waistText by rememberSaveable { mutableStateOf("") }
    var activity by remember { mutableStateOf(ActivityLevel.LIGHT) }
    var weeklyWorkouts by rememberSaveable { mutableIntStateOf(2) }
    var customDeficitKcal by rememberSaveable { mutableIntStateOf(400) }
    var hasTcaHistory by rememberSaveable { mutableStateOf(false) }
    var ifThenPlan by rememberSaveable {
        mutableStateOf(IfThenTemplates.presetsFor(selectedLang).first().fullRule)
    }
    var disclaimerAccepted by rememberSaveable { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    LaunchedEffect(step) {
        scrollState.scrollTo(0)
    }

    BackHandler(enabled = step > 0) {
        step--
    }

    val activeStrings = remember(context, selectedLang) { stringsFor(selectedLang, context) }
    CompositionLocalProvider(LocalAppStrings provides activeStrings) {
        val s = LocalAppStrings.current

        val parsedAge = ageText.toIntOrNull()
        val parsedHeight = heightText.replace(',', '.').toDoubleOrNull()
        val parsedWeight = weightText.replace(',', '.').toDoubleOrNull()
        val step2ValidationError = when {
            parsedAge == null -> s.onboardingErrAgeMissing
            parsedAge < 18 -> s.onboardingErrAdultOnly
            parsedAge > 99 -> s.onboardingErrAgeRange
            parsedHeight == null || parsedHeight !in 130.0..225.0 -> s.onboardingErrHeightRange
            parsedWeight == null || parsedWeight !in 35.0..260.0 -> s.onboardingErrWeightRange
            else -> null
        }

        val derivedGoal = when {
            hasTcaHistory -> GoalType.WELLNESS_NEUTRAL
            customDeficitKcal == 0 -> GoalType.MAINTENANCE
            customDeficitKcal <= 350 -> GoalType.GENTLE_LOSS
            else -> GoalType.MODERATE_LOSS
        }

        val draftProfile = remember(
            selectedLang, displayName, ageText, sex, showMenstrualCycle, heightText, weightText, waistText,
            activity, weeklyWorkouts, customDeficitKcal, derivedGoal, hasTcaHistory, ifThenPlan, disclaimerAccepted
        ) {
            val age = parsedAge?.coerceIn(18, 99) ?: 34
            val height = parsedHeight?.coerceIn(130.0, 225.0) ?: 170.0
            val weight = parsedWeight?.coerceIn(35.0, 260.0) ?: 78.0
            val waist = waistText.replace(',', '.').toDoubleOrNull()?.coerceIn(45.0, 200.0)
            UserProfile(
                displayName = displayName.trim().ifEmpty { s.defaultUserName },
                age = age,
                biologicalSex = sex,
                showMenstrualCycleContext = showMenstrualCycle,
                heightCm = height,
                startWeightKg = weight,
                currentWeightKg = weight,
                targetWeightKg = null,
                waistCm = waist,
                activityLevel = activity,
                weeklyWorkoutSessions = weeklyWorkouts,
                goalType = derivedGoal,
                customDeficitKcal = if (hasTcaHistory) 0 else customDeficitKcal,
                hasEatingDisorderHistory = hasTcaHistory,
                neutralWellnessMode = hasTcaHistory,
                ifThenPlan = ifThenPlan.trim(),
                clinicalDisclaimerAccepted = disclaimerAccepted,
                appLanguage = selectedLang
            )
        }

        val previewTdee = remember(draftProfile) {
            ScientificEngine.calculateAdaptiveTdee(draftProfile, emptyList(), emptyList())
        }

        val canSkipCurrentStep = step in 2..4

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 620.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (step > 0) {
                                OutlinedButton(
                                    onClick = { step-- },
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.weight(1f).height(52.dp).testTag("onboarding_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.back, maxLines = 1, softWrap = false)
                                }
                            }
                            Button(
                                onClick = {
                                    if (step < TOTAL_ONBOARDING_STEPS - 1) step++ else onComplete(draftProfile)
                                },
                                enabled = when (step) {
                                    0 -> disclaimerAccepted
                                    1 -> step2ValidationError == null
                                    else -> true
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(if (step > 0) 1.35f else 1f)
                                    .height(52.dp)
                                    .testTag(if (step < TOTAL_ONBOARDING_STEPS - 1) "onboarding_next_button" else "onboarding_finish_button")
                            ) {
                                Text(
                                    text = if (step < TOTAL_ONBOARDING_STEPS - 1) s.onboardingContinueBtn else s.onboardingStartBtn,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = if (step < TOTAL_ONBOARDING_STEPS - 1) {
                                        Icons.AutoMirrored.Rounded.ArrowForward
                                    } else {
                                        Icons.Rounded.CheckCircle
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 620.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Persistent top header: official English title + step counter + Skip on optional steps
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = OFFICIAL_APP_TITLE,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            StatusDotText(
                                text = s.onboardingStepLabel(step + 1),
                                dotColor = MaterialTheme.colorScheme.primary,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canSkipCurrentStep) {
                            TextButton(
                                onClick = {
                                    if (step < TOTAL_ONBOARDING_STEPS - 1) {
                                        step++
                                    } else {
                                        onComplete(draftProfile)
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_skip_button")
                            ) {
                                Text(
                                    text = if (step == TOTAL_ONBOARDING_STEPS - 1) s.onboardingLaterBtn else s.onboardingSkipBtn,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (step + 1) / TOTAL_ONBOARDING_STEPS.toFloat() },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(MaterialTheme.shapes.small)
                            .testTag("onboarding_progress_bar")
                    )

                    AnimatedContent(
                        targetState = step,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "onboarding_step_content"
                    ) { currentStep ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            when (currentStep) {
                                // STEP 1 — Welcome & Language
                                0 -> {
                                    Text(
                                        text = s.onboardingHeadline,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = s.onboardingSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    // Language selector (FR / EN)
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = s.languageCardTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                                AppLanguage.entries.forEachIndexed { idx, langOption ->
                                                    SegmentedButton(
                                                        selected = selectedLang == langOption,
                                                        onClick = {
                                                            selectedLang = langOption
                                                            ifThenPlan = IfThenTemplates.translateIfPreset(ifThenPlan, langOption)
                                                        },
                                                        shape = SegmentedButtonDefaults.itemShape(
                                                            index = idx,
                                                            count = AppLanguage.entries.size
                                                        ),
                                                        modifier = Modifier
                                                            .height(48.dp)
                                                            .testTag("onboarding_lang_${langOption.code}")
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
                                        }
                                    }

                                    // Quiet editorial pillars
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OnboardingPillarLine(s.onboardingPillar1)
                                            OnboardingPillarLine(s.onboardingPillar2)
                                            OnboardingPillarLine(s.onboardingPillar3)
                                        }
                                    }

                                    // Concise medical framing + mandatory checkbox
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.HealthAndSafety,
                                                contentDescription = s.onboardingMedicalTitle,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = s.onboardingMedicalTitle,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                                Text(
                                                    text = s.onboardingMedicalBody,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .toggleable(
                                                value = disclaimerAccepted,
                                                role = Role.Checkbox,
                                                onValueChange = { disclaimerAccepted = it }
                                            )
                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                            .testTag("onboarding_disclaimer_checkbox")
                                    ) {
                                        Checkbox(
                                            checked = disclaimerAccepted,
                                            onCheckedChange = null
                                        )
                                        Text(
                                            text = s.onboardingDisclaimerCheck,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // STEP 2 — Basic Profile
                                1 -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = s.onboardingStep2ShortTitle,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = s.onboardingStep2Subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = displayName,
                                                onValueChange = { displayName = it },
                                                label = { Text(s.onboardingNameLabel) },
                                                singleLine = true,
                                                shape = MaterialTheme.shapes.medium,
                                                modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input")
                                            )

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.Top,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                FixedMetricInputCell(
                                                    label = s.onboardingAgeLabel,
                                                    unitLabel = "",
                                                    value = ageText,
                                                    onValueChange = { ageText = it },
                                                    testTag = "onboarding_age_input",
                                                    maxLength = 3,
                                                    keyboardType = KeyboardType.Number,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FixedMetricInputCell(
                                                    label = s.onboardingHeightLabel,
                                                    unitLabel = "cm",
                                                    value = heightText,
                                                    onValueChange = { heightText = it },
                                                    testTag = "onboarding_height_input",
                                                    maxLength = 5,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.Top,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                FixedMetricInputCell(
                                                    label = s.onboardingWeightLabel,
                                                    unitLabel = "kg",
                                                    value = weightText,
                                                    onValueChange = { weightText = it },
                                                    testTag = "onboarding_weight_input",
                                                    maxLength = 5,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FixedMetricInputCell(
                                                    label = s.onboardingWaistLabel,
                                                    unitLabel = "cm",
                                                    value = waistText,
                                                    onValueChange = { waistText = it },
                                                    testTag = "onboarding_waist_input",
                                                    maxLength = 5,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }

                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                                            Text(
                                                text = s.onboardingBioSexPrompt,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                BiologicalSex.entries.forEach { option ->
                                                    FilterChip(
                                                        selected = sex == option,
                                                        onClick = {
                                                            sex = option
                                                            if (!menstrualManuallySet) {
                                                                showMenstrualCycle = (option == BiologicalSex.FEMALE)
                                                            }
                                                        },
                                                        label = { Text(option.label(selectedLang)) },
                                                        modifier = Modifier.testTag("onboarding_sex_${option.name.lowercase()}")
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = s.menstrualSwitchTitle,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = s.menstrualSwitchSubtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Switch(
                                                    checked = showMenstrualCycle,
                                                    onCheckedChange = {
                                                        menstrualManuallySet = true
                                                        showMenstrualCycle = it
                                                    },
                                                    modifier = Modifier.testTag("onboarding_menstrual_switch")
                                                )
                                            }

                                            if (step2ValidationError != null) {
                                                Text(
                                                    text = step2ValidationError,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }

                                // STEP 3 — Pace & Activity
                                2 -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = s.onboardingStep3ShortTitle,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = s.onboardingStep3Subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Direct pre-deficit shortcut to enable TCA Neutral Wellness Mode before calorie exposure
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = if (hasTcaHistory) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = s.onboardingStep3NeutralShortcutTitle,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (hasTcaHistory) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                Text(
                                                    text = s.onboardingStep3NeutralShortcutSubtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (hasTcaHistory) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            Switch(
                                                checked = hasTcaHistory,
                                                onCheckedChange = { hasTcaHistory = it },
                                                modifier = Modifier.testTag("onboarding_step3_tca_switch")
                                            )
                                        }
                                    }

                                    ActivitySlidersCard(
                                        currentActivityLevel = activity,
                                        currentWeeklyWorkouts = weeklyWorkouts,
                                        estimatedTdeeKcal = previewTdee.estimatedTdeeKcal,
                                        recommendedTargetKcal = previewTdee.recommendedTargetKcal,
                                        neutralMode = hasTcaHistory,
                                        onActivityUpdated = { lvl, sessions ->
                                            activity = lvl
                                            weeklyWorkouts = sessions
                                        }
                                    )

                                    if (!hasTcaHistory) {
                                        EnergyDeficitSliderCard(
                                            currentDeficitKcal = customDeficitKcal,
                                            adaptive = previewTdee,
                                            onDeficitChanged = { customDeficitKcal = it }
                                        )
                                    }
                                }

                                // STEP 4 — Wellness & Habits
                                3 -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = s.onboardingStep4ShortTitle,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = s.onboardingStep4Subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Optional TCA Neutral Wellness Mode
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (hasTcaHistory) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        ),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = s.tcaSwitchTitle,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = if (hasTcaHistory) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        }
                                                    )
                                                    InfoTooltipIcon(
                                                        termKey = "TCA",
                                                        tint = if (hasTcaHistory) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                }
                                                Text(
                                                    text = s.tcaSwitchSubtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (hasTcaHistory) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            Switch(
                                                checked = hasTcaHistory,
                                                onCheckedChange = { hasTcaHistory = it },
                                                modifier = Modifier.testTag("onboarding_tca_switch")
                                            )
                                        }
                                    }

                                    // Initial IF-THEN behavioral anchor
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = s.onboardingIfThenTitle,
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                InfoTooltipIcon(termKey = "SI_ALORS")
                                            }
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                IfThenTemplates.presetsFor(selectedLang).forEach { preset ->
                                                    FilterChip(
                                                        selected = ifThenPlan.trim() == preset.fullRule,
                                                        onClick = { ifThenPlan = preset.fullRule },
                                                        label = { Text(preset.shortTitle) }
                                                    )
                                                }
                                            }
                                            OutlinedTextField(
                                                value = ifThenPlan,
                                                onValueChange = { ifThenPlan = it },
                                                label = { Text(s.onboardingIfThenCustomLabel) },
                                                minLines = 2,
                                                shape = MaterialTheme.shapes.medium,
                                                modifier = Modifier.fillMaxWidth().testTag("onboarding_ifthen_input")
                                            )
                                        }
                                    }
                                }

                                // STEP 5 — Optional Samsung Health / Health Connect Connection
                                else -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = s.onboardingStep5ShortTitle,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = s.onboardingStep5Subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Favorite,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = s.hcCardTitle,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                InfoTooltipIcon(termKey = "HEALTH_CONNECT")
                                            }

                                            when (healthConnectState.availability) {
                                                HealthConnectAvailability.CHECKING -> {
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                                        Text(
                                                            text = s.hcChecking,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                HealthConnectAvailability.AVAILABLE -> {
                                                    if (healthConnectState.permissionGranted) {
                                                        Surface(
                                                            shape = MaterialTheme.shapes.medium,
                                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Text(
                                                                    text = s.onboardingHcConnectedTitle,
                                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                                )
                                                                Text(
                                                                    text = s.onboardingHcConnectedBody,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        Text(
                                                            text = s.hcConnectDescription,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Button(
                                                            onClick = onRequestSamsungHealthConnect,
                                                            shape = MaterialTheme.shapes.medium,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(48.dp)
                                                                .testTag("onboarding_connect_hc_button")
                                                        ) {
                                                            Text(s.hcConnectCta, maxLines = 1, softWrap = false)
                                                        }
                                                    }
                                                }
                                                HealthConnectAvailability.UNAVAILABLE,
                                                HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED -> {
                                                    Text(
                                                        text = healthConnectState.unavailableReason ?: s.hcUnavailable,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (healthConnectState.canInstallFromPlayStore) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                runCatching {
                                                                    context.startActivity(
                                                                        HealthConnectManager.buildInstallPlayStoreIntent(context)
                                                                    )
                                                                }
                                                            },
                                                            shape = MaterialTheme.shapes.medium,
                                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                                            modifier = Modifier.height(48.dp)
                                                        ) {
                                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(s.hcInstallPlayStore, maxLines = 1, softWrap = false)
                                                        }
                                                    }
                                                }
                                            }

                                            Text(
                                                text = s.onboardingHcLaterHint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    // Compact starting benchmarks recap (TCA-safe)
                                    val kcalUnit = s.kcalPerDayShort
                                    val dayUnit = s.perDaySpaced
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = s.onboardingReadyTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (draftProfile.neutralWellnessMode) {
                                                Text(
                                                    text = s.onboardingNeutralPlanSummary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else {
                                                SummaryRow(
                                                    label = s.budgetPerDayLabel,
                                                    value = "${previewTdee.recommendedTargetKcal}\u00A0$kcalUnit"
                                                )
                                                SummaryRow(
                                                    label = s.deficitLabel,
                                                    value = if (previewTdee.plannedDeficitKcal == 0) {
                                                        "0\u00A0kcal"
                                                    } else {
                                                        "-${previewTdee.plannedDeficitKcal}\u00A0kcal (${s.paceApproxLabel(LocaleFormatters.format1(previewTdee.estimatedWeeklyLossKg, selectedLang))})"
                                                    }
                                                )
                                                if (previewTdee.safetyFloorApplied && previewTdee.safetyFloorReason != null) {
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Shield,
                                                            contentDescription = s.safetyFloorAppliedShort,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = previewTdee.safetyFloorReason,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                            SummaryRow(s.proteinLabel, "${previewTdee.proteinTargetG}\u00A0g $dayUnit")
                                            SummaryRow(s.fiberLabel, "≥ ${previewTdee.fiberTargetG}\u00A0g $dayUnit")
                                            SummaryRow(s.hydrationLabel, "${previewTdee.waterTargetMl}\u00A0ml $dayUnit")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun OnboardingPillarLine(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}
