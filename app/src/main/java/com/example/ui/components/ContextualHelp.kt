package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.AppResourceStrings
import com.example.domain.LocalAppStrings

data class GlossaryEntry(
    val title: String,
    val shortDefinition: String,
    val whyItMatters: String
)

private data class GlossaryResourceSpec(
    @StringRes val titleRes: Int,
    @StringRes val defRes: Int,
    @StringRes val whyRes: Int
)

object FrenchGlossary {
    private val specs: Map<String, GlossaryResourceSpec> = mapOf(
        "HEALTH_CONNECT" to GlossaryResourceSpec(
            R.string.glossary_hc_title,
            R.string.glossary_hc_def,
            R.string.glossary_hc_why
        ),
        "TDEE" to GlossaryResourceSpec(
            R.string.glossary_tdee_title,
            R.string.glossary_tdee_def,
            R.string.glossary_tdee_why
        ),
        "EMA" to GlossaryResourceSpec(
            R.string.glossary_ema_title,
            R.string.glossary_ema_def,
            R.string.glossary_ema_why
        ),
        "NEAT" to GlossaryResourceSpec(
            R.string.glossary_neat_title,
            R.string.glossary_neat_def,
            R.string.glossary_neat_why
        ),
        "IMC" to GlossaryResourceSpec(
            R.string.glossary_bmi_title,
            R.string.glossary_bmi_def,
            R.string.glossary_bmi_why
        ),
        "TCA" to GlossaryResourceSpec(
            R.string.glossary_tca_title,
            R.string.glossary_tca_def,
            R.string.glossary_tca_why
        ),
        "SI_ALORS" to GlossaryResourceSpec(
            R.string.glossary_ifthen_title,
            R.string.glossary_ifthen_def,
            R.string.glossary_ifthen_why
        ),
        "NOVA4" to GlossaryResourceSpec(
            R.string.glossary_nova4_title,
            R.string.glossary_nova4_def,
            R.string.glossary_nova4_why
        ),
        "PLATEAU" to GlossaryResourceSpec(
            R.string.glossary_plateau_title,
            R.string.glossary_plateau_def,
            R.string.glossary_plateau_why
        )
    )

    val entries: Map<String, GlossaryEntry>
        get() = entriesFor(AppLanguage.FR)

    fun entriesFor(lang: AppLanguage): Map<String, GlossaryEntry> =
        specs.mapValues { (_, spec) ->
            GlossaryEntry(
                title = AppResourceStrings.getString(lang, spec.titleRes),
                shortDefinition = AppResourceStrings.getString(lang, spec.defRes),
                whyItMatters = AppResourceStrings.getString(lang, spec.whyRes)
            )
        }

    fun entryFor(termKey: String, lang: AppLanguage): GlossaryEntry? {
        val spec = specs[termKey] ?: return null
        return GlossaryEntry(
            title = AppResourceStrings.getString(lang, spec.titleRes),
            shortDefinition = AppResourceStrings.getString(lang, spec.defRes),
            whyItMatters = AppResourceStrings.getString(lang, spec.whyRes)
        )
    }
}

data class IfThenPreset(
    val shortTitle: String,
    val fullRule: String
)

private data class IfThenResourceSpec(
    @StringRes val titleRes: Int,
    @StringRes val ruleRes: Int
)

object IfThenTemplates {
    private val specs: List<IfThenResourceSpec> = listOf(
        IfThenResourceSpec(R.string.ifthen_preset_1_title, R.string.ifthen_preset_1_rule),
        IfThenResourceSpec(R.string.ifthen_preset_2_title, R.string.ifthen_preset_2_rule),
        IfThenResourceSpec(R.string.ifthen_preset_3_title, R.string.ifthen_preset_3_rule),
        IfThenResourceSpec(R.string.ifthen_preset_4_title, R.string.ifthen_preset_4_rule),
        IfThenResourceSpec(R.string.ifthen_preset_5_title, R.string.ifthen_preset_5_rule)
    )

    val presets: List<IfThenPreset>
        get() = presetsFor(AppLanguage.FR)

    fun presetsFor(lang: AppLanguage): List<IfThenPreset> = specs.map { spec ->
        IfThenPreset(
            shortTitle = AppResourceStrings.getString(lang, spec.titleRes),
            fullRule = AppResourceStrings.getString(lang, spec.ruleRes)
        )
    }

    /**
     * If the stored rule matches a built-in preset in any supported language (EN, FR, or ES),
     * returns the corresponding preset in [targetLang]; otherwise returns the user's custom rule unchanged.
     */
    fun translateIfPreset(rule: String, targetLang: AppLanguage): String {
        val trimmed = rule.trim()
        if (trimmed.isEmpty()) return trimmed
        for (sourceLang in AppLanguage.entries) {
            val idx = presetsFor(sourceLang).indexOfFirst { it.fullRule == trimmed }
            if (idx >= 0) {
                return presetsFor(targetLang).getOrNull(idx)?.fullRule ?: trimmed
            }
        }
        return trimmed
    }
}

@Composable
fun InfoTooltipIcon(
    termKey: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val s = LocalAppStrings.current
    val entry = FrenchGlossary.entryFor(termKey, s.lang) ?: return
    var showDialog by remember { mutableStateOf(false) }

    IconButton(
        onClick = { showDialog = true },
        modifier = modifier.testTag("info_tooltip_${termKey.lowercase()}")
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = s.moreInfoCd(entry.title),
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(entry.title, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = entry.shortDefinition,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = entry.whyItMatters,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(s.understood)
                }
            }
        )
    }
}

@Composable
fun LabelWithInfo(
    text: String,
    termKey: String,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, style = style, color = color)
        InfoTooltipIcon(termKey = termKey)
    }
}
