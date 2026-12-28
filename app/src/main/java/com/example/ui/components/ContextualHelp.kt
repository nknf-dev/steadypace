package com.example.ui.components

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
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings

data class GlossaryEntry(
    val title: String,
    val shortDefinition: String,
    val whyItMatters: String
)

object FrenchGlossary {
    val entries: Map<String, GlossaryEntry> = mapOf(
        "HEALTH_CONNECT" to GlossaryEntry(
            title = "Samsung Health via Health Connect",
            shortDefinition = "Passerelle officielle d'Android permettant à Samsung Health de partager vos pas, calories actives, séances et pesées en toute confidentialité.",
            whyItMatters = "Vos données restent sur votre appareil et se synchronisent automatiquement sans double saisie."
        ),
        "TDEE" to GlossaryEntry(
            title = "TDEE — Dépense énergétique totale",
            shortDefinition = "Nombre total de calories brûlées en 24 h (métabolisme de repos + digestion + mouvements quotidiens + sport).",
            whyItMatters = "Sert de repère pour ajuster un déficit modéré sans fatigue excessive. Il s'affine automatiquement avec vos données réelles."
        ),
        "EMA" to GlossaryEntry(
            title = "EMA — Courbe de poids lissée",
            shortDefinition = "Moyenne mobile exponentielle : elle lisse les variations quotidiennes de la balance en donnant plus de poids aux jours récents.",
            whyItMatters = "Filtre le bruit normal de l'eau, du sel, du glycogène ou du cycle hormonal pour révéler votre vraie tendance."
        ),
        "NEAT" to GlossaryEntry(
            title = "NEAT — Mouvement quotidien hors sport",
            shortDefinition = "Toute l'énergie dépensée en dehors des séances de sport : marche, escaliers, tâches ménagères, déplacements.",
            whyItMatters = "Souvent le levier le plus simple et durable pour soutenir la dépense énergétique sans augmenter la faim."
        ),
        "IMC" to GlossaryEntry(
            title = "IMC — Indice de masse corporelle",
            shortDefinition = "Rapport poids (kg) divisé par la taille au carré (m²). Repère statistique de population, non suffisant à lui seul.",
            whyItMatters = "Ne distingue pas le muscle de la masse grasse, mais aide à déclencher des garde-fous de sécurité si l'IMC est bas (< 18,5)."
        ),
        "TCA" to GlossaryEntry(
            title = "TCA — Mode bien-être neutre",
            shortDefinition = "Mode protecteur pensé pour les personnes ayant des antécédents de troubles des conduites alimentaires ou souhaitant éviter le comptage strict.",
            whyItMatters = "Masque calories, déficit et courbe de poids sur tous les onglets pour privilégier satiété, sommeil et sérénité."
        ),
        "SI_ALORS" to GlossaryEntry(
            title = "Règle SI-ALORS (intention d'implémentation)",
            shortDefinition = "Stratégie comportementale validée : associer à l'avance un déclencheur concret (« SI... ») à une action simple (« ALORS... »).",
            whyItMatters = "Réduit la fatigue décisionnelle lors d'une envie soudaine ou d'une journée chargée."
        ),
        "NOVA4" to GlossaryEntry(
            title = "NOVA 4 — Aliments ultra-transformés",
            shortDefinition = "Produits industriels formulés avec additifs, arômes ou sucres/graisses raffinés, souvent peu rassasiants à calories égales.",
            whyItMatters = "Les limiter en douceur au profit d'aliments bruts soutient naturellement la satiété."
        ),
        "PLATEAU" to GlossaryEntry(
            title = "Plateau pondéral",
            shortDefinition = "Stabilité de la tendance EMA (variation ≤ 0,25 kg) sur au moins 14 jours malgré un déficit prévu et un suivi régulier.",
            whyItMatters = "Un vrai plateau se distingue des fluctuations d'eau : il invite à vérifier calmement les portions denses, les pas quotidiens (NEAT) et le sommeil avant tout ajustement."
        )
    )

    private val entriesEn: Map<String, GlossaryEntry> = mapOf(
        "HEALTH_CONNECT" to GlossaryEntry(
            title = "Samsung Health via Health Connect",
            shortDefinition = "Android's official privacy-first bridge letting Samsung Health share steps, active calories, workouts, and weigh-ins locally.",
            whyItMatters = "Data stays on your device and syncs automatically without double counting."
        ),
        "TDEE" to GlossaryEntry(
            title = "TDEE — Total Daily Energy Expenditure",
            shortDefinition = "Total energy burned in 24 hours (resting metabolic rate + digestion + everyday movement + exercise).",
            whyItMatters = "Provides a calm baseline for a moderate deficit without excessive fatigue, refining over time from your real trends."
        ),
        "EMA" to GlossaryEntry(
            title = "EMA — Smoothed Weight Trend",
            shortDefinition = "Exponential Moving Average: smooths daily scale noise while giving more weight to recent days.",
            whyItMatters = "Filters normal water, sodium, glycogen, or hormonal shifts so you can see your true direction."
        ),
        "NEAT" to GlossaryEntry(
            title = "NEAT — Everyday Movement",
            shortDefinition = "All movement outside formal workouts: walking, stairs, errands, standing, and light daily tasks.",
            whyItMatters = "Often the gentlest, most sustainable lever to support energy balance without spiking hunger."
        ),
        "IMC" to GlossaryEntry(
            title = "BMI — Body Mass Index",
            shortDefinition = "Weight (kg) divided by height squared (m²). A broad population screening metric, never the full picture.",
            whyItMatters = "Does not distinguish muscle from fat, but triggers safety guardrails when BMI is low (< 18.5)."
        ),
        "TCA" to GlossaryEntry(
            title = "Neutral Wellness Mode (ED-Safe)",
            shortDefinition = "Protective mode designed for anyone with a history of disordered eating or who prefers zero calorie/scale tracking.",
            whyItMatters = "Hides calories, deficits, and weight curves across every tab to focus on satiety, sleep, and calm habits."
        ),
        "SI_ALORS" to GlossaryEntry(
            title = "IF-THEN Rule (Implementation Intention)",
            shortDefinition = "Evidence-based behavioral cue: pair a predictable trigger ('IF...') with a small, concrete action ('THEN...').",
            whyItMatters = "Reduces decision fatigue during busy evenings or cravings."
        ),
        "NOVA4" to GlossaryEntry(
            title = "NOVA 4 — Ultra-Processed Foods",
            shortDefinition = "Industrial formulations with additives or refined fats/sugars that tend to be less filling per calorie.",
            whyItMatters = "Gently favoring minimally processed staples supports natural satiety."
        ),
        "PLATEAU" to GlossaryEntry(
            title = "Weight Plateau",
            shortDefinition = "A flat EMA weight trend (change ≤ 0.25 kg) over at least 14 days despite a planned deficit and consistent meal logging.",
            whyItMatters = "A true plateau differs from normal water shifts — it is a calm cue to check energy-dense portions, daily steps (NEAT), and sleep before adjusting calories."
        )
    )

    fun entryFor(termKey: String, lang: AppLanguage): GlossaryEntry? = when (lang) {
        AppLanguage.EN -> entriesEn[termKey] ?: entries[termKey]
        AppLanguage.FR -> entries[termKey]
    }
}

data class IfThenPreset(
    val shortTitle: String,
    val fullRule: String
)

object IfThenTemplates {
    val presets: List<IfThenPreset> = listOf(
        IfThenPreset(
            shortTitle = "Faim à 16 h",
            fullRule = "SI j'ai faim vers 16 h, ALORS je prends un yaourt riche en protéines et un fruit entier."
        ),
        IfThenPreset(
            shortTitle = "Envie sucrée le soir",
            fullRule = "SI j'ai une envie sucrée après le dîner, ALORS je bois une tisane et j'attends 10 minutes avant de décider."
        ),
        IfThenPreset(
            shortTitle = "Dîner au restaurant",
            fullRule = "SI je mange au restaurant, ALORS je commence par des légumes ou une source de protéines et je mange lentement."
        ),
        IfThenPreset(
            shortTitle = "Journée stressante",
            fullRule = "SI je me sens stressé(e) en rentrant, ALORS je marche 10 minutes dehors avant d'ouvrir le placard."
        ),
        IfThenPreset(
            shortTitle = "Manque de temps",
            fullRule = "SI je n'ai que 10 minutes pour cuisiner, ALORS je prépare une assiette œufs/thon, crudités et féculent simple."
        )
    )

    private val presetsEn: List<IfThenPreset> = listOf(
        IfThenPreset(
            shortTitle = "4 PM hunger",
            fullRule = "IF I feel hungry around 4 PM, THEN I eat a high-protein yogurt and a whole piece of fruit."
        ),
        IfThenPreset(
            shortTitle = "Evening craving",
            fullRule = "IF I crave sweets after dinner, THEN I make herbal tea and wait 10 minutes before deciding."
        ),
        IfThenPreset(
            shortTitle = "Eating out",
            fullRule = "IF I dine out, THEN I start with vegetables or lean protein and eat unhurriedly."
        ),
        IfThenPreset(
            shortTitle = "Stressful day",
            fullRule = "IF I feel stressed when I get home, THEN I take a 10-minute walk before opening the pantry."
        ),
        IfThenPreset(
            shortTitle = "Short on time",
            fullRule = "IF I only have 10 minutes to cook, THEN I make a quick plate of eggs or tuna, veggies, and a simple carb."
        )
    )

    fun presetsFor(lang: AppLanguage): List<IfThenPreset> = when (lang) {
        AppLanguage.EN -> presetsEn
        AppLanguage.FR -> presets
    }

    /**
     * If the stored rule matches a built-in preset in either FR or EN, returns the
     * corresponding preset in [targetLang]; otherwise returns the user's custom rule unchanged.
     */
    fun translateIfPreset(rule: String, targetLang: AppLanguage): String {
        val trimmed = rule.trim()
        if (trimmed.isEmpty()) return trimmed
        val frIdx = presets.indexOfFirst { it.fullRule == trimmed }
        if (frIdx >= 0) return presetsFor(targetLang).getOrNull(frIdx)?.fullRule ?: trimmed
        val enIdx = presetsEn.indexOfFirst { it.fullRule == trimmed }
        if (enIdx >= 0) return presetsFor(targetLang).getOrNull(enIdx)?.fullRule ?: trimmed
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
            contentDescription = if (s.lang == AppLanguage.EN) "More info: ${entry.title}" else "En savoir plus : ${entry.title}",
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
