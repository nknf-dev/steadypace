package com.example.domain

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Explicit-locale formatters preventing implicit DefaultLocale bugs across devices
 * and supporting EN/FR/ES decimal, integer, and local-date conventions without UTC drift.
 */
object LocaleFormatters {
    private val spanishLocale: Locale = Locale.forLanguageTag("es")

    private fun formattingLocale(lang: AppLanguage): Locale = when (lang) {
        AppLanguage.EN -> Locale.US
        AppLanguage.FR -> Locale.FRENCH
        AppLanguage.ES -> spanishLocale
    }

    fun formatFr1(value: Double): String = String.format(Locale.FRENCH, "%.1f", value)

    fun format1(value: Double, lang: AppLanguage): String =
        String.format(formattingLocale(lang), "%.1f", value)

    fun formatSigned1(value: Double, lang: AppLanguage): String {
        val sign = if (value > 0.0) "+" else if (value < 0.0) "-" else ""
        return "$sign${format1(abs(value), lang)}"
    }

    fun formatInt(value: Int, lang: AppLanguage): String =
        NumberFormat.getIntegerInstance(formattingLocale(lang)).format(value)

    fun formatInput1(value: Double): String = String.format(Locale.US, "%.1f", value)

    fun formatEpochDayShort(epochDay: Long, lang: AppLanguage): String {
        val date = LocalDate.ofEpochDay(epochDay)
        val locale = formattingLocale(lang)
        val pattern = if (lang == AppLanguage.EN) "MMM d" else "d MMM"
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
}
