package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import com.example.data.ai.ByokAiConfig
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings
import com.example.ui.CoachUiState
import com.example.ui.EquilibreUiState
import com.example.ui.components.StatusDotText
import kotlin.math.roundToInt

/**
 * Contextual "Coach IA / AI Coach" tab aligned with SteadyPace: Gentle Weight & Meal Coach:
 * - Calm, concrete, guilt-free FR/EN responses adapting instantly to TCA Neutral Wellness Mode
 * - Borderless tonal editorial bubbles
 * - Clickable [ACTION: ...] follow-up chips AND 1-tap [DRAFT: ...] handoff to Meals draft
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachScreen(
    uiState: EquilibreUiState,
    coachState: CoachUiState,
    onSendCoachMessage: (String) -> Unit,
    onAddDraftToMeals: (String) -> Unit,
    pendingCoachPrompt: String? = null,
    onConsumePendingCoachPrompt: () -> Unit = {},
    byokConfig: ByokAiConfig = ByokAiConfig(),
    onOpenByokSettings: () -> Unit = {}
) {
    val s = LocalAppStrings.current
    var promptText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val profile = uiState.profile
    val adaptive = uiState.adaptiveTdee
    val neutralMode = profile?.neutralWellnessMode == true

    LaunchedEffect(pendingCoachPrompt) {
        if (!pendingCoachPrompt.isNullOrBlank()) {
            promptText = pendingCoachPrompt
            onConsumePendingCoachPrompt()
        }
    }

    val todayKcal = uiState.todayMeals.sumOf { it.caloriesKcal }
    val todayProt = uiState.todayMeals.sumOf { it.proteinG }.roundToInt()
    val remKcal = ((adaptive?.recommendedTargetKcal ?: 1900) - todayKcal).coerceAtLeast(300)
    val remProt = ((adaptive?.proteinTargetG ?: 120) - todayProt).coerceAtLeast(25)

    val quickPrompts = remember(s.lang, neutralMode, remKcal, remProt) {
        if (neutralMode) {
            s.coachNeutralPrompts
        } else {
            s.coachStandardPrompts(remProt, remKcal)
        }
    }

    val welcomeText = if (neutralMode) {
        s.coachNeutralWelcome
    } else {
        s.coachStandardWelcome(remKcal, remProt)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = s.coachTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                if (neutralMode) {
                    StatusDotText(
                        text = s.neutralWellnessBadge,
                        dotColor = MaterialTheme.colorScheme.secondary,
                        textColor = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Engine mode badge (100% Local EBM by default, or user-configured BYOK)
            val isEn = s.lang == AppLanguage.EN
            val isByokActive = byokConfig.isReadyForNetworkCalls
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onOpenByokSettings)
                    .testTag("coach_engine_mode_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isByokActive) Icons.Rounded.AutoAwesome else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isByokActive) {
                                if (isEn) "BYOK active • ${byokConfig.provider.label(s.lang)} (${byokConfig.modelName})"
                                else "BYOK actif • ${byokConfig.provider.label(s.lang)} (${byokConfig.modelName})"
                            } else {
                                if (isEn) "100% local EBM Coach • Offline & private (BYOK optional)"
                                else "Coach EBM 100 % local • Hors-ligne & privé (BYOK optionnel)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = if (isEn) "Configure BYOK AI" else "Configurer l'IA BYOK",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (coachState.messages.size <= 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPrompts.forEach { suggestion ->
                        FilterChip(
                            selected = false,
                            onClick = { onSendCoachMessage(suggestion) },
                            label = {
                                Text(
                                    text = suggestion,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            LaunchedEffect(coachState.messages.size, coachState.isLoading, coachState.streamingText?.length) {
                val totalItems = 1 +
                    coachState.messages.size +
                    (if (coachState.isLoading) 1 else 0) +
                    (if (coachState.errorMessage != null) 1 else 0)
                if (totalItems > 1) {
                    listState.animateScrollToItem(totalItems - 1)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                item(key = "dynamic_welcome") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.widthIn(max = 540.dp)
                    ) {
                        Text(
                            text = formatCoachMarkdown(welcomeText),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                items(coachState.messages, key = { it.id }) { msg ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = if (msg.isUser) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = if (msg.isUser) 0.dp else 1.dp,
                            modifier = Modifier.widthIn(max = 540.dp)
                        ) {
                            Text(
                                text = if (msg.isUser) AnnotatedString(msg.text) else formatCoachMarkdown(msg.text),
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = if (msg.isUser) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(16.dp)
                            )
                        }

                        // Actionable 1-tap handoff to Repas / Meals draft
                        if (!msg.isUser && !msg.suggestedMealDraft.isNullOrBlank()) {
                            FilledTonalButton(
                                onClick = { onAddDraftToMeals(msg.suggestedMealDraft) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("coach_add_to_meal_draft_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Restaurant,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.coachAddToDraftBtn, maxLines = 1, softWrap = false)
                            }
                        }

                        if (!msg.isUser && msg.quickActions.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                msg.quickActions.forEach { actionLabel ->
                                    AssistChip(
                                        onClick = { onSendCoachMessage(actionLabel) },
                                        enabled = !coachState.isLoading,
                                        label = {
                                            Text(
                                                text = actionLabel,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (coachState.isLoading) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            modifier = Modifier.widthIn(max = 540.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (coachState.streamingText.isNullOrBlank()) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text(s.coachThinking, style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text(
                                        text = formatCoachMarkdown(coachState.streamingText),
                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp)
                                    )
                                }
                            }
                        }
                    }
                }

                coachState.errorMessage?.let { err ->
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text(s.coachPlaceholder) },
                    singleLine = false,
                    maxLines = 3,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f).testTag("coach_message_input")
                )
                IconButton(
                    onClick = {
                        if (promptText.isNotBlank()) {
                            onSendCoachMessage(promptText)
                            promptText = ""
                        }
                    },
                    enabled = !coachState.isLoading && promptText.isNotBlank(),
                    modifier = Modifier.testTag("coach_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = s.coachSendCd,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * Lightweight renderer for **bold** highlights and clean bullet points (•).
 */
internal fun formatCoachMarkdown(raw: String): AnnotatedString {
    val lines = raw.trim().lines()
    return buildAnnotatedString {
        lines.forEachIndexed { lineIdx, rawLine ->
            val trimmed = rawLine.trim()
            val normalizedLine = when {
                trimmed.startsWith("- ") -> "• " + trimmed.removePrefix("- ")
                trimmed.startsWith("* ") -> "• " + trimmed.removePrefix("* ")
                else -> trimmed
            }
            var cursor = 0
            while (cursor < normalizedLine.length) {
                val boldStart = normalizedLine.indexOf("**", startIndex = cursor)
                if (boldStart == -1) {
                    append(normalizedLine.substring(cursor))
                    break
                }
                if (boldStart > cursor) {
                    append(normalizedLine.substring(cursor, boldStart))
                }
                val boldEnd = normalizedLine.indexOf("**", startIndex = boldStart + 2)
                if (boldEnd == -1) {
                    append(normalizedLine.substring(boldStart + 2))
                    break
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(normalizedLine.substring(boldStart + 2, boldEnd))
                }
                cursor = boldEnd + 2
            }
            if (lineIdx < lines.lastIndex) {
                append("\n")
            }
        }
    }
}
