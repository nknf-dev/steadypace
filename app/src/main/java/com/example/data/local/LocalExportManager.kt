package com.example.data.local

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.ActivityDataSource
import com.example.domain.ActivityLevel
import com.example.domain.AppLanguage
import com.example.domain.BiologicalSex
import com.example.domain.DailyLog
import com.example.domain.DietaryPreference
import com.example.domain.GoalType
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.OFFICIAL_APP_TITLE
import com.example.domain.ThemeMode
import com.example.domain.UserProfile
import com.example.domain.WaistEntry
import com.example.domain.WeightEntry
import com.example.domain.label
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportedFileResult(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val previewContent: String
)

data class ImportedBackupPayload(
    val profile: UserProfile?,
    val meals: List<MealEntry>,
    val weights: List<WeightEntry>,
    val waists: List<WaistEntry>,
    val dailyLogs: List<DailyLog>
) {
    val totalRecordsCount: Int
        get() = meals.size + weights.size + waists.size + dailyLogs.size + (if (profile != null) 1 else 0)
}

object LocalExportManager {

    internal const val MAX_IMPORT_BYTES = 10 * 1024 * 1024 // 10 MB safety cap

    fun buildJsonContent(snapshot: ExportSnapshot): String {
        val lang = snapshot.profile?.appLanguage ?: AppLanguage.EN
        val root = JSONObject()
        root.put("schemaVersion", 2)
        root.put("app", OFFICIAL_APP_TITLE)
        root.put("exportedAtIso", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
        root.put(
            "disclaimer",
            when (lang) {
                AppLanguage.EN -> "Personal data exported locally. Not a medical device."
                AppLanguage.FR -> "Données personnelles exportées localement. Non-dispositif médical."
                AppLanguage.ES -> "Datos personales exportados localmente. No es un dispositivo médico."
            }
        )

        snapshot.profile?.let { p ->
            root.put("profile", JSONObject().apply {
                put("displayName", p.displayName)
                put("age", p.age)
                put("biologicalSex", p.biologicalSex.name)
                put("heightCm", p.heightCm)
                put("startWeightKg", p.startWeightKg)
                put("currentWeightKg", p.currentWeightKg)
                put("targetWeightKg", p.targetWeightKg ?: JSONObject.NULL)
                put("waistCm", p.waistCm ?: JSONObject.NULL)
                put("activityLevel", p.activityLevel.name)
                put("goalType", p.goalType.name)
                put("dietaryPreference", p.dietaryPreference.name)
                put("hasEatingDisorderHistory", p.hasEatingDisorderHistory)
                put("neutralWellnessMode", p.neutralWellnessMode)
                put("ifThenPlan", p.ifThenPlan)
                put("themeMode", p.themeMode.name)
                put("appLanguage", p.appLanguage.code)
                put("customDeficitKcal", p.customDeficitKcal)
                put("weeklyWorkoutSessions", p.weeklyWorkoutSessions)
                put("showMenstrualCycleContext", p.showMenstrualCycleContext)
            })
        }

        val weightsArray = JSONArray()
        snapshot.weights.forEach { w ->
            weightsArray.put(JSONObject().apply {
                put("dateEpochDay", w.dateEpochDay)
                put("weightKg", w.weightKg)
                put("waistCm", w.waistCm ?: JSONObject.NULL)
                put("retentionNote", w.retentionNote)
                put("timestampMs", w.timestampMs)
            })
        }
        root.put("weightEntries", weightsArray)

        val waistsArray = JSONArray()
        snapshot.waists.forEach { w ->
            waistsArray.put(JSONObject().apply {
                put("dateEpochDay", w.dateEpochDay)
                put("waistCm", w.waistCm)
                put("timestampMs", w.timestampMs)
            })
        }
        root.put("waistEntries", waistsArray)

        val mealsArray = JSONArray()
        snapshot.meals.forEach { m ->
            mealsArray.put(JSONObject().apply {
                put("dateEpochDay", m.dateEpochDay)
                put("mealType", m.mealType.name)
                put("name", m.name)
                put("portionGrams", m.portionGrams)
                put("householdMeasure", m.householdMeasure)
                put("caloriesKcal", m.caloriesKcal)
                put("proteinG", m.proteinG)
                put("carbsG", m.carbsG)
                put("fatG", m.fatG)
                put("fiberG", m.fiberG)
                put("isUltraProcessed", m.isUltraProcessed)
                put("aiEstimated", m.aiEstimated)
                put("confidenceScore", m.confidenceScore ?: JSONObject.NULL)
                put("userVerified", m.userVerified)
                put("timestampMs", m.timestampMs)
            })
        }
        root.put("mealEntries", mealsArray)

        val logsArray = JSONArray()
        snapshot.dailyLogs.forEach { l ->
            logsArray.put(JSONObject().apply {
                put("dateEpochDay", l.dateEpochDay)
                put("waterMl", l.waterMl)
                put("sleepHours", l.sleepHours ?: JSONObject.NULL)
                put("steps", l.steps)
                put("activeCaloriesBurned", l.activeCaloriesBurned)
                put("activitySource", l.activitySource.name)
                put("resistanceTrainingDone", l.resistanceTrainingDone)
                put("cardioMinutes", l.cardioMinutes)
                put("moodScore", l.moodScore ?: JSONObject.NULL)
                put("hungerScore", l.hungerScore ?: JSONObject.NULL)
                put("stressScore", l.stressScore ?: JSONObject.NULL)
                put("notes", l.notes)
            })
        }
        root.put("dailyLogs", logsArray)

        return root.toString(2)
    }

    /**
     * Parses a SteadyPace JSON backup generated by `buildJsonContent`, validating bounds
     * so corrupted or tampered files cannot crash or poison Room storage.
     */
    fun parseJsonBackup(rawJson: String): ImportedBackupPayload {
        if (rawJson.isBlank()) throw IllegalArgumentException("Empty backup file.")
        val root = JSONObject(rawJson)
        val hasRecognizedKey = root.has("profile") ||
            root.has("mealEntries") ||
            root.has("weightEntries") ||
            root.has("waistEntries") ||
            root.has("dailyLogs")
        if (!hasRecognizedKey) {
            throw IllegalArgumentException("Unrecognized SteadyPace JSON backup structure.")
        }

        val profileObj = root.optJSONObject("profile")
        val profile = profileObj?.let { p ->
            val name = p.optString("displayName").trim().ifBlank { "SteadyPace" }.take(60)
            val age = p.optInt("age", 30).coerceIn(18, 99)
            val sex = runCatching { BiologicalSex.valueOf(p.optString("biologicalSex")) }
                .getOrDefault(BiologicalSex.NEUTRAL)
            val heightCm = p.optDouble("heightCm", 170.0).coerceIn(130.0, 225.0)
            val startWeight = p.optDouble("startWeightKg", 70.0).coerceIn(35.0, 260.0)
            val currentWeight = p.optDouble("currentWeightKg", startWeight).coerceIn(35.0, 260.0)
            val targetWeight = if (p.has("targetWeightKg") && !p.isNull("targetWeightKg")) {
                p.optDouble("targetWeightKg").takeIf { !it.isNaN() }?.coerceIn(35.0, 260.0)
            } else null
            val waistCm = if (p.has("waistCm") && !p.isNull("waistCm")) {
                p.optDouble("waistCm").takeIf { !it.isNaN() }?.coerceIn(40.0, 220.0)
            } else null
            val activity = runCatching { ActivityLevel.valueOf(p.optString("activityLevel")) }
                .getOrDefault(ActivityLevel.LIGHT)
            val goal = runCatching { GoalType.valueOf(p.optString("goalType")) }
                .getOrDefault(GoalType.GENTLE_LOSS)
            val diet = runCatching { DietaryPreference.valueOf(p.optString("dietaryPreference")) }
                .getOrDefault(DietaryPreference.OMNIVORE)
            val theme = runCatching { ThemeMode.valueOf(p.optString("themeMode")) }
                .getOrDefault(ThemeMode.DARK)
            val lang = AppLanguage.fromCode(p.optString("appLanguage", "en"))
            val edHistory = p.optBoolean("hasEatingDisorderHistory", false)
            val neutralMode = p.optBoolean("neutralWellnessMode", edHistory)

            UserProfile(
                displayName = name,
                age = age,
                biologicalSex = sex,
                heightCm = heightCm,
                startWeightKg = startWeight,
                currentWeightKg = currentWeight,
                targetWeightKg = targetWeight,
                waistCm = waistCm,
                activityLevel = activity,
                goalType = goal,
                dietaryPreference = diet,
                hasEatingDisorderHistory = edHistory,
                neutralWellnessMode = neutralMode,
                ifThenPlan = p.optString("ifThenPlan").take(220),
                clinicalDisclaimerAccepted = true,
                themeMode = theme,
                appLanguage = lang,
                customDeficitKcal = p.optInt("customDeficitKcal", 400).coerceIn(0, 650),
                weeklyWorkoutSessions = p.optInt("weeklyWorkoutSessions", 2).coerceIn(0, 14),
                showMenstrualCycleContext = p.optBoolean("showMenstrualCycleContext", false),
                onboardingCompleted = true
            )
        }

        val meals = buildList {
            val arr = root.optJSONArray("mealEntries") ?: return@buildList
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val dateDay = m.optLong("dateEpochDay", -1L)
                val name = m.optString("name").trim().take(120)
                if (dateDay <= 0L || name.isBlank()) continue
                val mealType = runCatching { MealType.valueOf(m.optString("mealType")) }
                    .getOrDefault(MealType.LUNCH)
                add(
                    MealEntry(
                        dateEpochDay = dateDay,
                        mealType = mealType,
                        name = name,
                        portionGrams = m.optDouble("portionGrams", 100.0).coerceIn(1.0, 5000.0),
                        householdMeasure = m.optString("householdMeasure").take(80),
                        caloriesKcal = m.optInt("caloriesKcal", 0).coerceIn(0, 10_000),
                        proteinG = m.optDouble("proteinG", 0.0).coerceIn(0.0, 500.0),
                        carbsG = m.optDouble("carbsG", 0.0).coerceIn(0.0, 1000.0),
                        fatG = m.optDouble("fatG", 0.0).coerceIn(0.0, 500.0),
                        fiberG = m.optDouble("fiberG", 0.0).coerceIn(0.0, 200.0),
                        isUltraProcessed = m.optBoolean("isUltraProcessed", false),
                        aiEstimated = m.optBoolean("aiEstimated", false),
                        confidenceScore = if (m.has("confidenceScore") && !m.isNull("confidenceScore")) {
                            m.optDouble("confidenceScore").takeIf { !it.isNaN() }?.coerceIn(0.0, 1.0)
                        } else null,
                        userVerified = m.optBoolean("userVerified", true),
                        timestampMs = m.optLong("timestampMs", System.currentTimeMillis() + i)
                    )
                )
            }
        }

        val weights = buildList {
            val arr = root.optJSONArray("weightEntries") ?: return@buildList
            for (i in 0 until arr.length()) {
                val w = arr.optJSONObject(i) ?: continue
                val dateDay = w.optLong("dateEpochDay", -1L)
                val kg = w.optDouble("weightKg", Double.NaN)
                if (dateDay <= 0L || kg.isNaN() || kg !in 30.0..300.0) continue
                val waist = if (w.has("waistCm") && !w.isNull("waistCm")) {
                    w.optDouble("waistCm").takeIf { !it.isNaN() && it in 40.0..220.0 }
                } else null
                add(
                    WeightEntry(
                        dateEpochDay = dateDay,
                        weightKg = kg,
                        waistCm = waist,
                        retentionNote = w.optString("retentionNote").take(80),
                        timestampMs = w.optLong("timestampMs", System.currentTimeMillis() + i)
                    )
                )
            }
        }

        val waists = buildList {
            val arr = root.optJSONArray("waistEntries") ?: return@buildList
            for (i in 0 until arr.length()) {
                val w = arr.optJSONObject(i) ?: continue
                val dateDay = w.optLong("dateEpochDay", -1L)
                val cm = w.optDouble("waistCm", Double.NaN)
                if (dateDay <= 0L || cm.isNaN() || cm !in 40.0..220.0) continue
                add(
                    WaistEntry(
                        dateEpochDay = dateDay,
                        waistCm = cm,
                        timestampMs = w.optLong("timestampMs", System.currentTimeMillis() + i)
                    )
                )
            }
        }

        val logs = buildList {
            val arr = root.optJSONArray("dailyLogs") ?: return@buildList
            for (i in 0 until arr.length()) {
                val l = arr.optJSONObject(i) ?: continue
                val dateDay = l.optLong("dateEpochDay", -1L)
                if (dateDay <= 0L) continue
                val sleep = if (l.has("sleepHours") && !l.isNull("sleepHours")) {
                    l.optDouble("sleepHours").takeIf { !it.isNaN() }?.coerceIn(0.0, 24.0)
                } else null
                val source = runCatching { ActivityDataSource.valueOf(l.optString("activitySource")) }
                    .getOrDefault(ActivityDataSource.MANUAL)
                add(
                    DailyLog(
                        dateEpochDay = dateDay,
                        waterMl = l.optInt("waterMl", 0).coerceIn(0, 8000),
                        sleepHours = sleep,
                        steps = l.optInt("steps", 0).coerceIn(0, 100_000),
                        activeCaloriesBurned = l.optInt("activeCaloriesBurned", 0).coerceIn(0, 8000),
                        activitySource = source,
                        resistanceTrainingDone = l.optBoolean("resistanceTrainingDone", false),
                        cardioMinutes = l.optInt("cardioMinutes", 0).coerceIn(0, 360),
                        moodScore = if (l.has("moodScore") && !l.isNull("moodScore")) l.optInt("moodScore").coerceIn(1, 5) else null,
                        hungerScore = if (l.has("hungerScore") && !l.isNull("hungerScore")) l.optInt("hungerScore").coerceIn(1, 5) else null,
                        stressScore = if (l.has("stressScore") && !l.isNull("stressScore")) l.optInt("stressScore").coerceIn(1, 5) else null,
                        notes = l.optString("notes").take(400)
                    )
                )
            }
        }

        return ImportedBackupPayload(
            profile = profile,
            meals = meals,
            weights = weights,
            waists = waists,
            dailyLogs = logs
        )
    }

    /**
     * Storage Access Framework (SAF) direct export to a user-selected `CreateDocument` URI.
     * Requires zero broad storage permissions.
     */
    fun writeExportToUri(
        context: Context,
        uri: Uri,
        snapshot: ExportSnapshot,
        asCsv: Boolean
    ): Int {
        val content = if (asCsv) buildCsvContent(snapshot) else buildJsonContent(snapshot)
        val bytes = content.toByteArray(Charsets.UTF_8)
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open destination file.")
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
        return bytes.size
    }

    /**
     * Storage Access Framework (SAF) direct import from a user-selected `OpenDocument` JSON URI.
     */
    fun readBackupFromUri(context: Context, uri: Uri): ImportedBackupPayload {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected backup file.")
        val raw = input.use { stream ->
            readUtf8Bounded(stream, MAX_IMPORT_BYTES)
        }
        return parseJsonBackup(raw)
    }

    internal fun readUtf8Bounded(stream: InputStream, maxBytes: Int = MAX_IMPORT_BYTES): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Backup file exceeds 10 MB limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun buildDefaultExportFileName(asCsv: Boolean): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val ext = if (asCsv) "csv" else "json"
        return "steadypace_backup_$stamp.$ext"
    }

    fun buildCsvContent(snapshot: ExportSnapshot): String {
        val lang = snapshot.profile?.appLanguage ?: AppLanguage.EN
        val weightLabel = when (lang) {
            AppLanguage.EN -> "Weigh-in"
            AppLanguage.FR -> "Pesée"
            AppLanguage.ES -> "Pesaje"
        }
        val waistLabel = when (lang) {
            AppLanguage.EN -> "Waist (cm)"
            AppLanguage.FR -> "Tour de taille (cm)"
            AppLanguage.ES -> "Cintura (cm)"
        }
        val dailyLogLabel = when (lang) {
            AppLanguage.EN -> "Daily habits log"
            AppLanguage.FR -> "Journal habitudes"
            AppLanguage.ES -> "Registro de hábitos"
        }
        val sb = StringBuilder()
        sb.appendLine("type,date_epoch_day,label,value_primary,protein_g,carbs_g,fat_g,fiber_g,extra")
        snapshot.weights.forEach { w ->
            sb.appendLine(
                listOf(
                    "WEIGHT",
                    w.dateEpochDay.toString(),
                    csvEscape(weightLabel),
                    w.weightKg.toString(),
                    "",
                    "",
                    "",
                    "",
                    csvEscape(w.retentionNote)
                ).joinToString(",")
            )
        }
        snapshot.waists.forEach { w ->
            sb.appendLine(
                listOf(
                    "WAIST",
                    w.dateEpochDay.toString(),
                    csvEscape(waistLabel),
                    w.waistCm.toString(),
                    "",
                    "",
                    "",
                    "",
                    ""
                ).joinToString(",")
            )
        }
        snapshot.meals.forEach { m ->
            sb.appendLine(
                listOf(
                    "MEAL",
                    m.dateEpochDay.toString(),
                    csvEscape("${m.mealType.label(lang)}: ${m.name}"),
                    m.caloriesKcal.toString(),
                    m.proteinG.toString(),
                    m.carbsG.toString(),
                    m.fatG.toString(),
                    m.fiberG.toString(),
                    csvEscape("${m.portionGrams}g | AI=${m.aiEstimated}")
                ).joinToString(",")
            )
        }
        snapshot.dailyLogs.forEach { l ->
            val waterVal = when (lang) {
                AppLanguage.EN -> "water=${l.waterMl}ml"
                AppLanguage.FR -> "eau=${l.waterMl}ml"
                AppLanguage.ES -> "agua=${l.waterMl}ml"
            }
            val extraVal = when (lang) {
                AppLanguage.EN -> "sleep=${l.sleepHours ?: "-"}h; steps=${l.steps}; strength=${l.resistanceTrainingDone}; mood=${l.moodScore ?: "-"}; hunger=${l.hungerScore ?: "-"}"
                AppLanguage.FR -> "sommeil=${l.sleepHours ?: "-"}h; pas=${l.steps}; muscu=${l.resistanceTrainingDone}; humeur=${l.moodScore ?: "-"}; faim=${l.hungerScore ?: "-"}"
                AppLanguage.ES -> "sueño=${l.sleepHours ?: "-"}h; pasos=${l.steps}; fuerza=${l.resistanceTrainingDone}; ánimo=${l.moodScore ?: "-"}; hambre=${l.hungerScore ?: "-"}"
            }
            sb.appendLine(
                listOf(
                    "DAILY_LOG",
                    l.dateEpochDay.toString(),
                    csvEscape(dailyLogLabel),
                    waterVal,
                    "",
                    "",
                    "",
                    "",
                    csvEscape(extraVal)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    internal fun resolveSafeExportFile(dir: File, fileName: String): File {
        require(!fileName.contains("..") && !fileName.contains('/') && !fileName.contains('\\')) {
            "Invalid export filename"
        }
        val file = File(dir, fileName)
        val canonicalDir = dir.canonicalFile.path
        val canonicalFile = file.canonicalFile.path
        require(canonicalFile.startsWith(canonicalDir + File.separator)) {
            "Export file path escapes cache directory"
        }
        return file
    }

    fun writeExportFile(
        context: Context,
        snapshot: ExportSnapshot,
        asCsv: Boolean
    ): ExportedFileResult {
        purgeExportCache(context)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = buildDefaultExportFileName(asCsv)
        val file = resolveSafeExportFile(dir, fileName)
        val content = if (asCsv) buildCsvContent(snapshot) else buildJsonContent(snapshot)
        file.writeText(content, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return ExportedFileResult(
            uri = uri,
            fileName = fileName,
            mimeType = if (asCsv) "text/csv" else "application/json",
            previewContent = content.take(2500)
        )
    }

    fun purgeExportCache(context: Context) {
        val dir = File(context.cacheDir, "exports")
        if (dir.exists()) {
            dir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.delete()
                }
            }
        }
    }

    internal fun csvEscape(value: String): String {
        val normalized = value.replace("\r", " ").replace("\n", " ")
        val trimmedLeading = normalized.trimStart()
        val formulaSafe = if (
            trimmedLeading.isNotEmpty() &&
            (trimmedLeading[0] in listOf('=', '+', '-', '@') || normalized.startsWith('\t'))
        ) {
            "'$normalized"
        } else {
            normalized
        }
        val escaped = formulaSafe.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
