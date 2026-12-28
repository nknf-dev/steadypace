package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.remote.OpenFoodFactsProduct
import com.example.domain.AppLanguage
import com.example.domain.FoodReference
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.OfflineMealDraft
import com.example.domain.ParsedMealEstimate
import com.example.domain.ScientificEngine
import com.example.domain.label
import com.example.ui.BarcodeLookupUiState
import com.example.ui.EquilibreUiState
import com.example.ui.MealParseUiState
import com.example.ui.MealShortcutAction
import com.example.ui.OnlineFoodSearchState
import com.example.ui.components.BarcodeLookupDialog
import com.example.ui.components.BarcodeLookupStatusCard
import com.example.ui.components.CreateLocalBarcodeProductDialog
import com.example.ui.components.OnlineFoodProductCard
import com.example.ui.components.OnlineFoodSearchHeader
import com.example.ui.components.StatusDotText
import com.example.ui.components.formatEpochDayShort
import com.example.ui.currentEpochDay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Dedicated "Repas / Meals" tab:
 * - Date switcher with interactive calendar DatePickerDialog
 * - Gemini photo/text estimation + offline-first draft queue & retry
 * - Coach IA draft handoff pre-fill
 * - 1-tap meal duplication & daily log
 * - Online Open Food Facts search with 450ms debounce & 3-mode portion selector (100g / Serving / Exact g)
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RepasScreen(
    uiState: EquilibreUiState,
    mealParseState: MealParseUiState,
    onlineFoodState: OnlineFoodSearchState,
    autocompleteSuggestions: List<OpenFoodFactsProduct>,
    isAutocompleteLoading: Boolean,
    pendingMealDraftText: String?,
    onConsumePendingMealDraft: () -> Unit,
    onChangeDate: (Long) -> Unit,
    onSelectEpochDay: (Long) -> Unit,
    onAddMeal: (MealEntry, Long?) -> Unit,
    onDuplicateMeal: (MealEntry) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    onEstimateMealWithGemini: (String, Uri?, MealType) -> Unit,
    onSaveOfflineMealDraft: (String, Uri?, MealType, String) -> Unit,
    onRetryOfflineDraft: (OfflineMealDraft) -> Unit,
    onDeleteOfflineDraft: (Long) -> Unit,
    onDismissMealParse: () -> Unit,
    onRequestAutocomplete: (String) -> Unit,
    onDismissAutocomplete: () -> Unit,
    onSearchOpenFoodFacts: (String) -> Unit,
    onClearOnlineFoodSearch: () -> Unit,
    pendingBarcodeProduct: OpenFoodFactsProduct? = null,
    onConsumePendingBarcodeProduct: () -> Unit = {},
    onLookupBarcode: (String) -> Unit = onSearchOpenFoodFacts,
    barcodeLookupState: BarcodeLookupUiState = BarcodeLookupUiState.Idle,
    recentCachedBarcodeProducts: List<OpenFoodFactsProduct> = emptyList(),
    onDismissBarcodeLookupState: () -> Unit = {},
    onSaveLocalBarcodeProduct: (OpenFoodFactsProduct) -> Unit = {},
    pendingMealShortcutAction: MealShortcutAction? = null,
    onConsumePendingMealShortcutAction: () -> Unit = {},
    byokEnabled: Boolean = false,
    onOpenByokSettings: () -> Unit = {}
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var selectedMealType by remember { mutableStateOf(MealType.LUNCH) }
    var onlineSearchQuery by remember { mutableStateOf("") }
    var aiMealPrompt by rememberSaveable { mutableStateOf("") }
    var selectedPhotoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraPhotoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraErrorMessage by remember { mutableStateOf<String?>(null) }
    var selectedFoodForPortion by remember { mutableStateOf<FoodReference?>(null) }
    var showCustomMealDialog by remember { mutableStateOf(false) }
    var showBarcodeDialog by remember { mutableStateOf(false) }
    var createLocalFoodForBarcode by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val selectedPhotoUri = remember(selectedPhotoUriString) {
        selectedPhotoUriString?.let { Uri.parse(it) }
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Consume Coach IA -> Meals draft handoff
    LaunchedEffect(pendingMealDraftText) {
        if (!pendingMealDraftText.isNullOrBlank()) {
            aiMealPrompt = pendingMealDraftText
            onConsumePendingMealDraft()
            listState.animateScrollToItem(2)
        }
    }

    // Open portion selector directly when a scanned/entered barcode resolves to a product
    LaunchedEffect(pendingBarcodeProduct) {
        if (pendingBarcodeProduct != null) {
            selectedFoodForPortion = pendingBarcodeProduct.toFoodReference()
            onConsumePendingBarcodeProduct()
        }
    }

    // Consume App Shortcut or Home Screen Widget quick action
    LaunchedEffect(pendingMealShortcutAction) {
        when (pendingMealShortcutAction) {
            MealShortcutAction.OPEN_SCAN -> {
                showBarcodeDialog = true
                onConsumePendingMealShortcutAction()
            }
            MealShortcutAction.OPEN_QUICK_MANUAL -> {
                showCustomMealDialog = true
                onConsumePendingMealShortcutAction()
            }
            null -> Unit
        }
    }

    val neutralMode = uiState.profile?.neutralWellnessMode == true
    val isToday = uiState.selectedDateEpochDay == currentEpochDay()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cameraErrorMessage = null
            selectedPhotoUriString = uri.toString()
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraPhotoUriString
        pendingCameraPhotoUriString = null
        if (success && !captured.isNullOrBlank()) {
            cameraErrorMessage = null
            selectedPhotoUriString = captured
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Date Navigation Header with clickable calendar DatePicker
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onChangeDate(-1) },
                    modifier = Modifier.testTag("journal_prev_day_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = s.prevDayCd)
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("meals_date_picker_trigger")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isToday) s.today else formatEpochDayShort(uiState.selectedDateEpochDay, s.lang),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = s.pickDateCd,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    val dayKcal = uiState.selectedDayMeals.sumOf { it.caloriesKcal }
                    val dayProt = uiState.selectedDayMeals.sumOf { it.proteinG }.roundToInt()
                    val dayFiber = uiState.selectedDayMeals.sumOf { it.fiberG }.roundToInt()
                    val mealUnit = if (s.lang == AppLanguage.EN) "meals" else "repas"
                    Text(
                        text = if (neutralMode) {
                            "${uiState.selectedDayMeals.size}\u00A0$mealUnit • $dayProt\u00A0g ${s.protShort} • $dayFiber\u00A0g ${s.fiberShort}"
                        } else {
                            "$dayKcal\u00A0kcal • $dayProt\u00A0g ${s.protShort} • $dayFiber\u00A0g ${s.fiberShort}"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                IconButton(
                    onClick = { onChangeDate(1) },
                    enabled = !isToday,
                    modifier = Modifier.testTag("journal_next_day_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = s.nextDayCd)
                }
            }
        }

        // Meal Type Selector
        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MealType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedMealType == type,
                        onClick = { selectedMealType = type },
                        label = { Text(type.label(s.lang)) }
                    )
                }
            }
        }

        // Gemini Meal Parser Card (borderless tonal surface + offline draft support)
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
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
                            Text(
                                text = s.geminiTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!byokEnabled) {
                            TextButton(
                                onClick = onOpenByokSettings,
                                modifier = Modifier.testTag("meals_configure_byok_button")
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (s.lang == AppLanguage.EN) "BYOK" else "BYOK",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (!byokEnabled) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (s.lang == AppLanguage.EN) {
                                        "Optional in FOSS mode (disabled by default): use local CIQUAL / Open Food Facts / barcode below, or enable your own AI key (Gemini, OpenAI, or local Ollama) in Settings."
                                    } else {
                                        "Optionnel en mode FOSS (désactivé par défaut) : utilisez CIQUAL / Open Food Facts / code-barres ci-dessous, ou configurez votre propre clé IA (Gemini, OpenAI ou Ollama local) dans Paramètres."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (selectedPhotoUri != null) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = selectedPhotoUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                            IconButton(
                                onClick = { selectedPhotoUriString = null },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .testTag("gemini_remove_photo_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = s.geminiRemovePhotoCd,
                                        tint = MaterialTheme.colorScheme.inverseOnSurface,
                                        modifier = Modifier.padding(6.dp).size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = aiMealPrompt,
                        onValueChange = { aiMealPrompt = it },
                        label = { Text(s.geminiInputLabel) },
                        placeholder = {
                            Text(
                                text = s.geminiPlaceholder,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        minLines = 2,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("gemini_meal_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                cameraErrorMessage = null
                                try {
                                    val photoUri = createMealCameraPhotoUri(context)
                                    pendingCameraPhotoUriString = photoUri.toString()
                                    cameraCaptureLauncher.launch(photoUri)
                                } catch (_: ActivityNotFoundException) {
                                    pendingCameraPhotoUriString = null
                                    cameraErrorMessage = s.geminiCameraUnavailable
                                } catch (_: Exception) {
                                    pendingCameraPhotoUriString = null
                                    cameraErrorMessage = s.geminiCameraUnavailable
                                }
                            },
                            enabled = mealParseState !is MealParseUiState.Loading,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("gemini_camera_capture_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.geminiCameraBtn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                cameraErrorMessage = null
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = mealParseState !is MealParseUiState.Loading,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("gemini_photo_picker_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.geminiGalleryBtn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (cameraErrorMessage != null) {
                        Text(
                            text = cameraErrorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = {
                            cameraErrorMessage = null
                            onEstimateMealWithGemini(aiMealPrompt, selectedPhotoUri, selectedMealType)
                        },
                        enabled = mealParseState !is MealParseUiState.Loading,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gemini_analyze_meal_button"),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        if (mealParseState is MealParseUiState.Loading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                                Text(s.geminiAnalyzingBtn, maxLines = 1, softWrap = false)
                            }
                        } else {
                            Text(s.geminiEstimateBtn, maxLines = 1, softWrap = false)
                        }
                    }

                    if (mealParseState is MealParseUiState.Error) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = mealParseState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (aiMealPrompt.isNotBlank() || selectedPhotoUri != null) {
                                    FilledTonalButton(
                                        onClick = {
                                            onSaveOfflineMealDraft(
                                                aiMealPrompt,
                                                selectedPhotoUri,
                                                selectedMealType,
                                                mealParseState.message
                                            )
                                            aiMealPrompt = ""
                                            selectedPhotoUriString = null
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gemini_save_offline_draft_button")
                                    ) {
                                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(s.geminiSaveDraftBtn, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Offline Drafts Retry Queue (visible only when drafts are queued)
        if (uiState.offlineMealDrafts.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).testTag("offline_drafts_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${s.offlineDraftsTitle} (${uiState.offlineMealDrafts.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        uiState.offlineMealDrafts.forEach { draft ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = draft.promptText,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${draft.mealType.label(s.lang)} • ${formatEpochDayShort(draft.dateEpochDay, s.lang)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onRetryOfflineDraft(draft) },
                                        enabled = mealParseState !is MealParseUiState.Loading,
                                        shape = MaterialTheme.shapes.small,
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(s.offlineDraftRetryBtn, maxLines = 1, softWrap = false)
                                    }
                                    IconButton(onClick = { onDeleteOfflineDraft(draft.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = s.delete,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Online-only Open Food Facts Search + Autocomplete + Gemini & Offline Draft Shortcuts
        item {
            OnlineFoodSearchHeader(
                query = onlineSearchQuery,
                onQueryChange = { onlineSearchQuery = it },
                onlineFoodState = onlineFoodState,
                autocompleteSuggestions = autocompleteSuggestions,
                isAutocompleteLoading = isAutocompleteLoading,
                neutralMode = neutralMode,
                onRequestAutocomplete = onRequestAutocomplete,
                onSelectSuggestion = { product ->
                    onDismissAutocomplete()
                    selectedFoodForPortion = product.toFoodReference()
                },
                onSearchOnline = onSearchOpenFoodFacts,
                onClearOnline = onClearOnlineFoodSearch,
                onOpenManualMeal = { showCustomMealDialog = true },
                onFallbackToGemini = { fallbackQuery ->
                    val cleanedFallback = fallbackQuery.trim()
                    if (cleanedFallback.isNotBlank()) {
                        aiMealPrompt = cleanedFallback
                        if (mealParseState !is MealParseUiState.Loading) {
                            onEstimateMealWithGemini(cleanedFallback, null, selectedMealType)
                        }
                    }
                    coroutineScope.launch { listState.animateScrollToItem(2) }
                },
                onSaveOfflineDraft = { draftText ->
                    onSaveOfflineMealDraft(draftText, null, selectedMealType, "Open Food Facts 503 / Offline")
                },
                onOpenBarcodeLookup = { showBarcodeDialog = true },
                suppressGenericNotFoundCard = barcodeLookupState is BarcodeLookupUiState.OfflineNotInRoom ||
                    barcodeLookupState is BarcodeLookupUiState.UnknownOnOpenFoodFacts,
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }

        if (barcodeLookupState is BarcodeLookupUiState.FoundInRoom ||
            barcodeLookupState is BarcodeLookupUiState.OfflineNotInRoom ||
            barcodeLookupState is BarcodeLookupUiState.UnknownOnOpenFoodFacts
        ) {
            item {
                BarcodeLookupStatusCard(
                    state = barcodeLookupState,
                    onFallbackToGemini = { code ->
                        aiMealPrompt = if (s.lang == AppLanguage.EN) "Product barcode $code" else "Produit code-barres $code"
                        onDismissBarcodeLookupState()
                        coroutineScope.launch { listState.animateScrollToItem(2) }
                    },
                    onOpenManualMeal = {
                        onDismissBarcodeLookupState()
                        showCustomMealDialog = true
                    },
                    onCreateLocalFood = { code ->
                        createLocalFoodForBarcode = code
                    },
                    onDismiss = onDismissBarcodeLookupState,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
        }

        if (onlineFoodState.items.isNotEmpty()) {
            items(onlineFoodState.items, key = { "${if (it.isLocalCiqual) "ciqual" else if (it.isUserLocal) "local" else "off"}_${it.code}" }) { product ->
                OnlineFoodProductCard(
                    product = product,
                    neutralMode = neutralMode,
                    onClick = { selectedFoodForPortion = product.toFoodReference() },
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
        }

        // Logged Meals for Selected Day (with 1-tap Duplicate + Delete)
        item {
            Text(
                text = s.loggedMealsTitle(uiState.selectedDayMeals.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
            )
        }

        if (uiState.selectedDayMeals.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("meals_empty_state_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Restaurant,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = s.noMealsEmptyTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = s.noMealsEmptyHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(uiState.selectedDayMeals, key = { it.id }) { meal ->
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${meal.mealType.label(s.lang)} • ${meal.name}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = buildString {
                                    if (!neutralMode) append("${meal.caloriesKcal}\u00A0kcal • ")
                                    append("P ${meal.proteinG.roundToInt()}\u00A0g • F ${meal.fiberG.roundToInt()}\u00A0g • ${meal.portionGrams.roundToInt()}\u00A0g")
                                    if (meal.aiEstimated) append(if (s.lang == AppLanguage.EN) " • AI" else " • IA")
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDuplicateMeal(meal) },
                            modifier = Modifier.testTag("duplicate_meal_${meal.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = s.duplicateMealCd,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteMeal(meal.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = s.deleteMealCd,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val todayDay = currentEpochDay()
        val initialMillis = uiState.selectedDateEpochDay * TimeUnit.DAYS.toMillis(1)
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis / TimeUnit.DAYS.toMillis(1) <= todayDay
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onSelectEpochDay(millis / TimeUnit.DAYS.toMillis(1))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(s.understood)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(s.cancel)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    selectedFoodForPortion?.let { food ->
        FoodPortionDialog(
            food = food,
            mealType = selectedMealType,
            neutralMode = neutralMode,
            onDismiss = { selectedFoodForPortion = null },
            onConfirm = { grams, measureLabel ->
                val factor = grams / 100.0
                onAddMeal(
                    MealEntry(
                        dateEpochDay = uiState.selectedDateEpochDay,
                        mealType = selectedMealType,
                        name = food.name,
                        portionGrams = grams,
                        householdMeasure = measureLabel,
                        caloriesKcal = (food.kcalPer100g * factor).roundToInt(),
                        proteinG = ((food.proteinPer100g * factor) * 10.0).roundToInt() / 10.0,
                        carbsG = ((food.carbsPer100g * factor) * 10.0).roundToInt() / 10.0,
                        fatG = ((food.fatPer100g * factor) * 10.0).roundToInt() / 10.0,
                        fiberG = ((food.fiberPer100g * factor) * 10.0).roundToInt() / 10.0,
                        isUltraProcessed = food.isUltraProcessed,
                        userVerified = true
                    ),
                    null
                )
                selectedFoodForPortion = null
            }
        )
    }

    if (showBarcodeDialog) {
        BarcodeLookupDialog(
            initialCode = onlineSearchQuery,
            recentCachedProducts = recentCachedBarcodeProducts,
            neutralMode = neutralMode,
            onDismiss = { showBarcodeDialog = false },
            onConfirmBarcode = { barcode ->
                onlineSearchQuery = barcode
                showBarcodeDialog = false
                onLookupBarcode(barcode)
            },
            onSelectCachedProduct = { cached ->
                showBarcodeDialog = false
                selectedFoodForPortion = cached.toFoodReference()
            }
        )
    }

    createLocalFoodForBarcode?.let { barcode ->
        CreateLocalBarcodeProductDialog(
            barcode = barcode,
            neutralMode = neutralMode,
            onDismiss = { createLocalFoodForBarcode = null },
            onSaveLocalProduct = { product ->
                createLocalFoodForBarcode = null
                onSaveLocalBarcodeProduct(product)
            }
        )
    }

    if (showCustomMealDialog) {
        CustomManualMealDialog(
            mealType = selectedMealType,
            neutralMode = neutralMode,
            onDismiss = { showCustomMealDialog = false },
            onConfirm = { entry ->
                onAddMeal(entry.copy(dateEpochDay = uiState.selectedDateEpochDay), null)
                showCustomMealDialog = false
            }
        )
    }

    if (mealParseState is MealParseUiState.Review) {
        GeminiEstimateReviewDialog(
            estimate = mealParseState.estimate,
            mealType = mealParseState.mealType,
            neutralMode = neutralMode,
            onDismiss = onDismissMealParse,
            onConfirm = { verifiedMeal ->
                onAddMeal(
                    verifiedMeal.copy(dateEpochDay = uiState.selectedDateEpochDay),
                    mealParseState.sourceDraftId
                )
                aiMealPrompt = ""
                selectedPhotoUriString = null
                onDismissMealParse()
            }
        )
    }
}

/**
 * Creates a temporary JPEG file under `cacheDir/meal_photos/` and returns a FileProvider
 * `content://` URI suitable for `ActivityResultContracts.TakePicture()`.
 * Keeps at most 10 cached captures to avoid unbounded temporary storage growth.
 */
internal fun createMealCameraPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "meal_photos").apply { mkdirs() }
    dir.listFiles()
        ?.sortedByDescending { it.lastModified() }
        ?.drop(10)
        ?.forEach { runCatching { it.delete() } }
    val photoFile = File.createTempFile("meal_", ".jpg", dir)
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}

@Composable
private fun MacroPreviewBar(
    kcal: Int,
    proteinG: Double,
    carbsG: Double,
    fatG: Double,
    fiberG: Double,
    neutralMode: Boolean
) {
    val s = LocalAppStrings.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            if (!neutralMode) {
                MacroPreviewCell(label = s.energyLabel, value = "$kcal\u00A0kcal", highlight = true)
            }
            MacroPreviewCell(label = s.protShort, value = "${proteinG.roundToInt()}\u00A0g", highlight = neutralMode)
            MacroPreviewCell(label = s.carbsShort, value = "${carbsG.roundToInt()}\u00A0g")
            MacroPreviewCell(label = s.fatShort, value = "${fatG.roundToInt()}\u00A0g")
            MacroPreviewCell(label = s.fiberShort, value = "${fiberG.roundToInt()}\u00A0g")
        }
    }
}

@Composable
private fun MacroPreviewCell(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * 3-mode portion selector: 100 g | Serving (multiplier) | Exact grams,
 * with live macro preview before adding.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FoodPortionDialog(
    food: FoodReference,
    mealType: MealType,
    neutralMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    val s = LocalAppStrings.current
    // 0 = 100g, 1 = Serving (default portion), 2 = Exact grams
    var modeIndex by remember { mutableIntStateOf(1) }
    var servingMultiplier by remember { mutableStateOf(1.0) }
    var exactGramsText by remember { mutableStateOf(food.defaultPortionGrams.roundToInt().toString()) }

    val baseServingGrams = food.defaultPortionGrams.coerceIn(15.0, 1000.0)
    val grams = when (modeIndex) {
        0 -> 100.0
        1 -> (baseServingGrams * servingMultiplier).coerceIn(5.0, 2500.0)
        else -> exactGramsText.toDoubleOrNull()?.coerceIn(5.0, 2500.0) ?: baseServingGrams
    }
    val formattedMultiplier = if (servingMultiplier % 1.0 == 0.0) {
        "${servingMultiplier.roundToInt()}×"
    } else {
        "${LocaleFormatters.format1(servingMultiplier, s.lang)}×"
    }
    val measureLabel = when (modeIndex) {
        0 -> "100 g"
        1 -> "$formattedMultiplier (${grams.roundToInt()} g)"
        else -> "${grams.roundToInt()} g"
    }
    val factor = grams / 100.0
    val modes = listOf(s.portionMode100g, s.portionModeServing, s.portionModeExact)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(food.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${mealType.label(s.lang)} • ${s.portionReferencePrefix}: ${food.defaultMeasureLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = modeIndex == idx,
                            onClick = { modeIndex = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                            modifier = Modifier.testTag("portion_mode_$idx")
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                when (modeIndex) {
                    0 -> {
                        Text(
                            text = "100\u00A0g",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    1 -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.5, 1.0, 1.5, 2.0).forEach { mult ->
                                val label = if (mult % 1.0 == 0.0) {
                                    "${mult.roundToInt()}×"
                                } else {
                                    "${LocaleFormatters.format1(mult, s.lang)}×"
                                }
                                FilterChip(
                                    selected = servingMultiplier == mult,
                                    onClick = { servingMultiplier = mult },
                                    label = {
                                        Text(
                                            text = "$label (${(baseServingGrams * mult).roundToInt()}\u00A0g)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = exactGramsText,
                            onValueChange = { exactGramsText = it.filter { c -> c.isDigit() }.take(4) },
                            label = { Text(s.portionGramsLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                MacroPreviewBar(
                    kcal = (food.kcalPer100g * factor).roundToInt(),
                    proteinG = food.proteinPer100g * factor,
                    carbsG = food.carbsPer100g * factor,
                    fatG = food.fatPer100g * factor,
                    fiberG = food.fiberPer100g * factor,
                    neutralMode = neutralMode
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(grams, measureLabel) }) {
                Icon(Icons.Rounded.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(s.add)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@Composable
private fun GeminiEstimateReviewDialog(
    estimate: ParsedMealEstimate,
    mealType: MealType,
    neutralMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (MealEntry) -> Unit
) {
    val s = LocalAppStrings.current
    var dishName by remember { mutableStateOf(estimate.dishName) }
    var gramsText by remember { mutableStateOf(estimate.portionGrams.roundToInt().toString()) }
    var kcalText by remember { mutableStateOf(estimate.caloriesKcal.toString()) }
    var protText by remember(s.lang) { mutableStateOf(LocaleFormatters.format1(estimate.proteinG, s.lang)) }
    var carbsText by remember(s.lang) { mutableStateOf(LocaleFormatters.format1(estimate.carbsG, s.lang)) }
    var fatText by remember(s.lang) { mutableStateOf(LocaleFormatters.format1(estimate.fatG, s.lang)) }
    var fiberText by remember(s.lang) { mutableStateOf(LocaleFormatters.format1(estimate.fiberG, s.lang)) }

    val previewKcal = kcalText.toIntOrNull()?.coerceIn(0, 5000) ?: 0
    val previewProt = protText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 400.0) ?: 0.0
    val previewCarbs = carbsText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 600.0) ?: 0.0
    val previewFat = fatText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 400.0) ?: 0.0
    val previewFiber = fiberText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 150.0) ?: 0.0
    val atwaterCheck = ScientificEngine.checkAtwaterConsistency(
        caloriesKcal = previewKcal,
        proteinG = previewProt,
        carbsG = previewCarbs,
        fatG = previewFat
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.mealReviewTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusDotText(
                        text = "${s.confidencePrefix} ${(estimate.confidenceScore * 100).roundToInt()}\u00A0%",
                        dotColor = MaterialTheme.colorScheme.primary,
                        textColor = MaterialTheme.colorScheme.primary
                    )
                    if (!neutralMode) {
                        StatusDotText(
                            text = "${estimate.caloriesMinKcal}–${estimate.caloriesMaxKcal}\u00A0kcal",
                            dotColor = MaterialTheme.colorScheme.tertiary,
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                MacroPreviewBar(
                    kcal = previewKcal,
                    proteinG = previewProt,
                    carbsG = previewCarbs,
                    fatG = previewFat,
                    fiberG = previewFiber,
                    neutralMode = neutralMode
                )
                OutlinedTextField(
                    value = dishName,
                    onValueChange = { dishName = it },
                    label = { Text(s.mealNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!neutralMode) {
                        OutlinedTextField(
                            value = kcalText,
                            onValueChange = { kcalText = it.filter { c -> c.isDigit() }.take(4) },
                            label = { Text("kcal") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = gramsText,
                        onValueChange = { gramsText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("${s.portionModeServing} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = protText,
                        onValueChange = { protText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.protShort} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fiberText,
                        onValueChange = { fiberText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.fiberShort} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = carbsText,
                        onValueChange = { carbsText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.carbsShort} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fatText,
                        onValueChange = { fatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.fatShort} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!neutralMode && previewKcal <= 0) {
                    Text(
                        text = s.zeroKcalRequiredHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("gemini_zero_kcal_hint")
                    )
                }
                if (!neutralMode && atwaterCheck.isInconsistent) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("atwater_warning_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = s.atwaterWarningTitle,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = s.atwaterWarningTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Text(
                                text = s.atwaterWarningBody(
                                    atwaterKcal = atwaterCheck.atwaterKcal,
                                    enteredKcal = atwaterCheck.enteredKcal,
                                    deviationPct = atwaterCheck.deviationPercent
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            if (atwaterCheck.atwaterKcal > 0) {
                                FilledTonalButton(
                                    onClick = { kcalText = atwaterCheck.atwaterKcal.toString() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("atwater_recalculate_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.atwaterRecalculateBtn(atwaterCheck.atwaterKcal))
                                }
                            }
                        }
                    }
                }
                if (estimate.clarificationTip.isNotBlank() || estimate.assumptions.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (estimate.clarificationTip.isNotBlank()) {
                                Text(
                                    text = estimate.clarificationTip,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            estimate.assumptions.take(3).forEach { assumption ->
                                Text(
                                    text = "• $assumption",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val savedKcal = if (neutralMode) {
                        (kcalText.toIntOrNull() ?: estimate.caloriesKcal).coerceIn(1, 5000)
                    } else {
                        previewKcal.coerceIn(1, 5000)
                    }
                    onConfirm(
                        MealEntry(
                            dateEpochDay = currentEpochDay(),
                            mealType = mealType,
                            name = dishName.trim().take(120).ifEmpty { estimate.dishName },
                            portionGrams = (gramsText.replace(',', '.').toDoubleOrNull() ?: estimate.portionGrams).coerceIn(1.0, 5000.0),
                            householdMeasure = estimate.householdMeasure.take(80),
                            caloriesKcal = savedKcal,
                            proteinG = previewProt,
                            carbsG = previewCarbs,
                            fatG = previewFat,
                            fiberG = previewFiber,
                            isUltraProcessed = estimate.isUltraProcessed,
                            aiEstimated = true,
                            confidenceScore = estimate.confidenceScore,
                            uncertaintyPercent = estimate.uncertaintyPercent,
                            userVerified = true
                        )
                    )
                },
                enabled = neutralMode || previewKcal > 0,
                modifier = Modifier.testTag("gemini_confirm_meal_button")
            ) {
                Text(s.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@Composable
private fun CustomManualMealDialog(
    mealType: MealType,
    neutralMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (MealEntry) -> Unit
) {
    val s = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var gramsText by remember { mutableStateOf("250") }
    var kcalText by remember { mutableStateOf("") }
    var protText by remember { mutableStateOf("") }
    var carbsText by remember { mutableStateOf("") }
    var fatText by remember { mutableStateOf("") }
    var fiberText by remember { mutableStateOf("") }

    val previewKcal = kcalText.toIntOrNull()?.coerceIn(0, 5000) ?: 0
    val previewProt = protText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 400.0) ?: 0.0
    val previewCarbs = carbsText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 600.0) ?: 0.0
    val previewFat = fatText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 400.0) ?: 0.0
    val previewFiber = fiberText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 150.0) ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.manualEntryTitle(mealType.label(s.lang))) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MacroPreviewBar(
                    kcal = previewKcal,
                    proteinG = previewProt,
                    carbsG = previewCarbs,
                    fatG = previewFat,
                    fiberG = previewFiber,
                    neutralMode = neutralMode
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(120) },
                    label = { Text(s.mealNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_meal_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!neutralMode) {
                        OutlinedTextField(
                            value = kcalText,
                            onValueChange = { kcalText = it.filter { c -> c.isDigit() }.take(4) },
                            label = { Text("kcal") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_meal_kcal_input")
                        )
                    }
                    OutlinedTextField(
                        value = gramsText,
                        onValueChange = { gramsText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("${s.portionModeServing} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = protText,
                        onValueChange = { protText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.proteinLabel} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_meal_protein_input")
                    )
                    OutlinedTextField(
                        value = fiberText,
                        onValueChange = { fiberText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.fiberLabel} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_meal_fiber_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = carbsText,
                        onValueChange = { carbsText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.carbsLabel} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_meal_carbs_input")
                    )
                    OutlinedTextField(
                        value = fatText,
                        onValueChange = { fatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.fatLabel} (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_meal_fat_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val grams = gramsText.toDoubleOrNull()?.coerceIn(1.0, 5000.0) ?: 250.0
                    onConfirm(
                        MealEntry(
                            dateEpochDay = currentEpochDay(),
                            mealType = mealType,
                            name = name.trim().ifEmpty { if (s.lang == AppLanguage.EN) "Manual meal" else "Repas manuel" },
                            portionGrams = grams,
                            householdMeasure = "${grams.roundToInt()} g",
                            caloriesKcal = previewKcal,
                            proteinG = previewProt,
                            carbsG = previewCarbs,
                            fatG = previewFat,
                            fiberG = previewFiber,
                            userVerified = true
                        )
                    )
                },
                enabled = name.isNotBlank() && (neutralMode || previewKcal > 0),
                modifier = Modifier.testTag("manual_meal_save_button")
            ) {
                Text(s.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}
