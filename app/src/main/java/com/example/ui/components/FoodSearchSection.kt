package com.example.ui.components

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.WarningAmber
import com.example.data.remote.BarcodeValidationResult
import com.example.data.remote.BarcodeValidator
import com.example.data.remote.OpenFoodFactsProduct
import com.example.domain.LocalAppStrings
import com.example.domain.ScientificEngine
import com.example.ui.BarcodeLookupUiState
import com.example.ui.OnlineFoodSearchState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Pluggable barcode scanner contract so an external scanner intent or a future
 * CameraX + ML Kit module can feed EAN-8/EAN-13 codes straight into Room + Open Food Facts.
 */
interface BarcodeScanBridge {
    fun buildScanIntent(): Intent
    fun extractBarcode(data: Intent?): String?
}

object StandardAndroidBarcodeBridge : BarcodeScanBridge {
    private const val ACTION_ZXING_SCAN = "com.google.zxing.client.android.SCAN"

    override fun buildScanIntent(): Intent = Intent(ACTION_ZXING_SCAN).apply {
        putExtra("SCAN_MODE", "PRODUCT_MODE")
    }

    override fun extractBarcode(data: Intent?): String? {
        val raw = data?.getStringExtra("SCAN_RESULT") ?: return null
        val validation = BarcodeValidator.validate(raw)
        return (validation as? BarcodeValidationResult.Valid)?.normalizedDigits
    }
}

/**
 * Hybrid local-first food search (bundled Ciqual/ANSES + Room Open Food Facts cache + live API),
 * barcode lookup trigger, explicit "kcal / 100g" unit labeling, and natural-language Gemini fallback
 * when a product is not found or offline.
 */
@Composable
fun OnlineFoodSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onlineFoodState: OnlineFoodSearchState,
    autocompleteSuggestions: List<OpenFoodFactsProduct>,
    isAutocompleteLoading: Boolean,
    neutralMode: Boolean,
    onRequestAutocomplete: (String) -> Unit,
    onSelectSuggestion: (OpenFoodFactsProduct) -> Unit,
    onSearchOnline: (String) -> Unit,
    onClearOnline: () -> Unit,
    onOpenManualMeal: () -> Unit,
    onFallbackToGemini: (String) -> Unit,
    onSaveOfflineDraft: (String) -> Unit,
    onOpenBarcodeLookup: () -> Unit = {},
    suppressGenericNotFoundCard: Boolean = false,
    offlineOnlyMode: Boolean = false,
    onToggleOfflineOnlyMode: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            delay(450L)
            onRequestAutocomplete(trimmed)
        } else {
            onRequestAutocomplete("")
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = s.searchFoodTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                InfoTooltipIcon(termKey = "NOVA4")
            }
            TextButton(
                onClick = onOpenManualMeal,
                modifier = Modifier.testTag("journal_custom_meal_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text(s.manualEntryBtn, maxLines = 1, softWrap = false)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    when {
                        isAutocompleteLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        query.isNotEmpty() -> {
                            IconButton(
                                onClick = {
                                    onQueryChange("")
                                    onClearOnline()
                                }
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = s.clearCd)
                            }
                        }
                        else -> {
                            IconButton(
                                onClick = onOpenBarcodeLookup,
                                modifier = Modifier.testTag("off_barcode_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = s.barcodeScanCd,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                },
                placeholder = { Text(s.searchPlaceholder) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (query.trim().length >= 2) {
                            onSearchOnline(query)
                        }
                    }
                ),
                modifier = Modifier.weight(1f).testTag("off_search_input")
            )
            Button(
                onClick = { onSearchOnline(query) },
                enabled = !onlineFoodState.isLoading && query.trim().length >= 2,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.height(52.dp).testTag("off_search_button"),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                if (onlineFoodState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(s.searchBtn, maxLines = 1, softWrap = false)
                }
            }
        }

        // Privacy control: toggle strict offline-only food search (CIQUAL + local Room cache only)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = offlineOnlyMode,
                onClick = { onToggleOfflineOnlyMode(!offlineOnlyMode) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = s.offOfflineOnlyChip,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("food_offline_only_chip")
            )
        }
        Text(
            text = if (offlineOnlyMode) s.offOfflineOnlyHint else s.offOnlineTapHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Smart Autocomplete Dropdown List (borderless tonal elevation)
        if (autocompleteSuggestions.isNotEmpty() && query.trim().length >= 2) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("food_autocomplete_dropdown"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    autocompleteSuggestions.take(5).forEachIndexed { idx, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { onSelectSuggestion(suggestion) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = suggestion.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (suggestion.isLocalCiqual) {
                                        SourceTagPill(
                                            label = s.localCiqualBadge,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    } else if (suggestion.brand.isNotBlank()) {
                                        Text(
                                            text = suggestion.brand,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    suggestion.nutriScore?.let { NutriScorePill(grade = it) }
                                }
                            }
                            if (!neutralMode) {
                                Text(
                                    text = "${suggestion.kcalPer100g.roundToInt()}\u00A0kcal / 100g",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (idx < autocompleteSuggestions.take(5).lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        // Non-destructive discreet error banner (keeps existing results visible below!)
        onlineFoodState.errorMessage?.let { errorMsg ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val activeQuery = query.ifBlank { onlineFoodState.query }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSearchOnline(activeQuery) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("off_retry_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.retry, maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = { onFallbackToGemini(activeQuery) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1.25f).height(48.dp).testTag("off_fallback_gemini_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.offFallbackGeminiBtn, maxLines = 1, softWrap = false)
                        }
                    }
                    if (activeQuery.isNotBlank()) {
                        TextButton(
                            onClick = { onSaveOfflineDraft(activeQuery) },
                            modifier = Modifier.align(Alignment.End).testTag("off_save_offline_draft_button")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.offSaveOfflineDraftBtn, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (onlineFoodState.isOfflineFallback && onlineFoodState.items.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth().testTag("off_offline_local_fallback_notice")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = s.offlineLocalFallbackNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        when {
            onlineFoodState.isLoading -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = s.offSearching,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            onlineFoodState.hasSearched -> {
                if (onlineFoodState.items.isEmpty() && onlineFoodState.errorMessage == null && !suppressGenericNotFoundCard) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().testTag("off_not_found_ai_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = s.offNoResults(onlineFoodState.query),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${s.notFoundAiFallbackTitle} ${s.notFoundAiFallbackBody}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onFallbackToGemini(query.ifBlank { onlineFoodState.query }) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .height(48.dp)
                                        .testTag("off_not_found_gemini_fallback_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.estimateWithAiBtn, maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = onOpenManualMeal,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("off_not_found_manual_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(s.manualEntryBtn, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = s.offResultsHint(onlineFoodState.items.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            autocompleteSuggestions.isEmpty() -> {
                Text(
                    text = s.offIdleHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun OnlineFoodProductCard(
    product: OpenFoodFactsProduct,
    neutralMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (product.isLocalCiqual) {
                        SourceTagPill(
                            label = s.localCiqualBadge,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else if (product.brand.isNotBlank()) {
                        Text(
                            text = product.brand,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (product.isUserLocal) {
                        SourceTagPill(
                            label = s.localFoodSavedBadge,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    } else if (!product.isLocalCiqual && product.isFromLocalCache) {
                        SourceTagPill(
                            label = s.localCacheBadge,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    product.nutriScore?.let { grade ->
                        NutriScorePill(grade = grade)
                    }
                    if (product.novaGroup == 4) {
                        StatusDotText(
                            text = "NOVA 4",
                            dotColor = MaterialTheme.colorScheme.secondary,
                            textColor = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (!neutralMode) {
                    Text(
                        text = "${product.kcalPer100g.roundToInt()}\u00A0kcal / 100g",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = "${product.proteinPer100g.roundToInt()}\u00A0g ${s.protShort} • ${product.fiberPer100g.roundToInt()}\u00A0g ${s.fiberShort}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun BarcodeLookupStatusCard(
    state: BarcodeLookupUiState,
    onFallbackToGemini: (String) -> Unit,
    onOpenManualMeal: () -> Unit,
    onCreateLocalFood: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    when (state) {
        is BarcodeLookupUiState.Idle,
        is BarcodeLookupUiState.Loading,
        is BarcodeLookupUiState.FoundOnline -> Unit

        is BarcodeLookupUiState.FoundInRoom -> {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                modifier = modifier.fillMaxWidth().testTag("barcode_state_found_in_room")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${s.barcodeFoundInRoomBadge} · ${state.product.name}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = s.close,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        is BarcodeLookupUiState.OfflineNotInRoom -> {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = modifier.fillMaxWidth().testTag("barcode_state_offline_not_in_room")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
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
                            text = s.barcodeOfflineTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = s.barcodeOfflineBody(state.code),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onFallbackToGemini(state.code) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("barcode_offline_ai_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.estimateWithAiBtn, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onOpenManualMeal,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("barcode_offline_manual_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.manualEntryBtn, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        is BarcodeLookupUiState.UnknownOnOpenFoodFacts -> {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = modifier.fillMaxWidth().testTag("barcode_state_unknown_off")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = s.barcodeUnknownTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = s.barcodeUnknownBody(state.code),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onCreateLocalFood(state.code) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("barcode_unknown_create_local_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.createLocalFoodBtn, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { onFallbackToGemini(state.code) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(0.95f)
                                .height(48.dp)
                                .testTag("barcode_unknown_ai_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(s.estimateWithAiBtn, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BarcodeLookupDialog(
    initialCode: String = "",
    recentCachedProducts: List<OpenFoodFactsProduct> = emptyList(),
    neutralMode: Boolean = false,
    scannerBridge: BarcodeScanBridge = StandardAndroidBarcodeBridge,
    onDismiss: () -> Unit,
    onConfirmBarcode: (String) -> Unit,
    onSelectCachedProduct: (OpenFoodFactsProduct) -> Unit = {}
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var codeText by remember { mutableStateOf(BarcodeValidator.sanitize(initialCode)) }
    val scanIntent = remember(scannerBridge) { scannerBridge.buildScanIntent() }
    val hasExternalScanner = remember(context, scanIntent) {
        runCatching { scanIntent.resolveActivity(context.packageManager) != null }.getOrDefault(false)
    }
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            scannerBridge.extractBarcode(result.data)?.let { scanned ->
                onConfirmBarcode(scanned)
            }
        }
    }

    val validation = remember(codeText) { BarcodeValidator.validate(codeText) }
    val isCodeValid = validation is BarcodeValidationResult.Valid
    val showChecksumError = validation is BarcodeValidationResult.InvalidChecksum
    val showLengthError = codeText.isNotEmpty() && codeText.length >= 8 && validation is BarcodeValidationResult.InvalidLength

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.barcodeDialogTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (hasExternalScanner) s.barcodeDialogHint else s.barcodeNoCameraFallbackHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasExternalScanner) {
                    FilledTonalButton(
                        onClick = { scannerLauncher.launch(scanIntent) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("barcode_launch_camera_button")
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.barcodeCameraScanBtn)
                    }
                }
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = BarcodeValidator.sanitize(it) },
                    label = { Text(s.barcodeInputLabel) },
                    isError = showChecksumError || showLengthError,
                    supportingText = {
                        Text(
                            text = when {
                                showChecksumError -> s.barcodeChecksumError
                                else -> s.barcodeInvalidHint
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (isCodeValid) onConfirmBarcode(codeText)
                        }
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("barcode_manual_input")
                )

                if (recentCachedProducts.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = s.barcodeRecentCacheHeading,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        recentCachedProducts.take(4).forEach { cached ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelectCachedProduct(cached) }
                                    .testTag("barcode_cached_quick_${cached.code}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = cached.name,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = cached.code,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    if (!neutralMode) {
                                        Text(
                                            text = "${cached.kcalPer100g.roundToInt()}\u00A0kcal",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmBarcode(codeText) },
                enabled = isCodeValid,
                modifier = Modifier.testTag("barcode_lookup_confirm_button")
            ) {
                Text(s.barcodeLookupBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@Composable
fun CreateLocalBarcodeProductDialog(
    barcode: String,
    neutralMode: Boolean,
    onDismiss: () -> Unit,
    onSaveLocalProduct: (OpenFoodFactsProduct) -> Unit
) {
    val s = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var kcalText by remember { mutableStateOf("") }
    var protText by remember { mutableStateOf("0") }
    var carbsText by remember { mutableStateOf("0") }
    var fatText by remember { mutableStateOf("0") }
    var fiberText by remember { mutableStateOf("0") }
    var servingGramsText by remember { mutableStateOf("100") }

    val parsedKcal = kcalText.toDoubleOrNull()?.coerceIn(0.0, 950.0) ?: 0.0
    val parsedProt = protText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val parsedCarbs = carbsText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val parsedFat = fatText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val parsedFiber = fiberText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val parsedServing = servingGramsText.toDoubleOrNull()?.coerceIn(5.0, 1000.0) ?: 100.0

    val atwaterCheck = ScientificEngine.checkAtwaterConsistency(
        caloriesKcal = parsedKcal.roundToInt(),
        proteinG = parsedProt,
        carbsG = parsedCarbs,
        fatG = parsedFat
    )
    val canSave = name.trim().length >= 2 && (neutralMode || parsedKcal > 0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.createLocalFoodDialogTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "EAN · $barcode",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(90) },
                    label = { Text(s.mealNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("local_food_name_input")
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it.take(40) },
                    label = { Text(s.brandOptionalLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!neutralMode) {
                        OutlinedTextField(
                            value = kcalText,
                            onValueChange = { kcalText = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text(s.kcalPer100gLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("local_food_kcal_input")
                        )
                    }
                    OutlinedTextField(
                        value = servingGramsText,
                        onValueChange = { servingGramsText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text(s.servingGramsOptionalLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = protText,
                        onValueChange = { protText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.protShort} / 100g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fiberText,
                        onValueChange = { fiberText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.fiberShort} / 100g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = carbsText,
                        onValueChange = { carbsText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.carbsShort} / 100g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fatText,
                        onValueChange = { fatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text("${s.fatShort} / 100g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!neutralMode && parsedKcal <= 0.0) {
                    Text(
                        text = s.zeroKcalRequiredHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (!neutralMode && atwaterCheck.isInconsistent) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = s.atwaterWarningTitle,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = s.atwaterWarningTitle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Text(
                                text = s.atwaterWarningBody(
                                    atwaterCheck.atwaterKcal,
                                    parsedKcal.roundToInt(),
                                    atwaterCheck.deviationPercent
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            TextButton(
                                onClick = { kcalText = atwaterCheck.atwaterKcal.toString() }
                            ) {
                                Text(s.atwaterRecalculateBtn(atwaterCheck.atwaterKcal))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectiveKcal = if (neutralMode && parsedKcal <= 0.0) {
                        (parsedProt * 4.0 + parsedCarbs * 4.0 + parsedFat * 9.0).coerceIn(0.0, 950.0)
                    } else {
                        parsedKcal
                    }
                    onSaveLocalProduct(
                        OpenFoodFactsProduct(
                            code = barcode,
                            name = name.trim(),
                            brand = brand.trim(),
                            kcalPer100g = effectiveKcal,
                            proteinPer100g = parsedProt,
                            carbsPer100g = parsedCarbs,
                            fatPer100g = parsedFat,
                            fiberPer100g = parsedFiber,
                            servingGrams = parsedServing,
                            servingLabel = "${parsedServing.roundToInt()} g",
                            novaGroup = null,
                            nutriScore = null,
                            imageSmallUrl = null,
                            isLocalCiqual = false,
                            isFromLocalCache = true,
                            isUserLocal = true
                        )
                    )
                },
                enabled = canSave,
                modifier = Modifier.testTag("local_food_save_button")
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
private fun SourceTagPill(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor
    ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun NutriScorePill(grade: String) {
    val (bg, fg) = when (grade.uppercase()) {
        "A" -> Color(0xFF1E7E34) to Color.White
        "B" -> Color(0xFF5FA832) to Color.White
        "C" -> Color(0xFFE0A800) to Color(0xFF1F1F1F)
        "D" -> Color(0xFFE66A17) to Color.White
        else -> Color(0xFFC62828) to Color.White
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = bg
    ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
            Text(
                text = "Nutri $grade",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
