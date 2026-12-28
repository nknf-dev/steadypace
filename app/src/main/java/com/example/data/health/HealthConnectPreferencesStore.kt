package com.example.data.health

import android.content.Context

/**
 * Lightweight local preferences store for Health Connect incremental sync tokens
 * and optional user-controlled features (bidirectional NutritionRecord write,
 * background sync scheduling, and initial historical import tracking).
 */
class HealthConnectPreferencesStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getChangesToken(): String? = prefs.getString(KEY_CHANGES_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun getChangesTokenPermissionsSignature(): String? =
        prefs.getString(KEY_CHANGES_TOKEN_PERMS_SIGNATURE, null)?.takeIf { it.isNotBlank() }

    fun saveChangesToken(token: String?, permissionsSignature: String? = null) {
        prefs.edit().apply {
            if (token.isNullOrBlank()) {
                remove(KEY_CHANGES_TOKEN)
                remove(KEY_CHANGES_TOKEN_PERMS_SIGNATURE)
            } else {
                putString(KEY_CHANGES_TOKEN, token)
                if (permissionsSignature != null) {
                    putString(KEY_CHANGES_TOKEN_PERMS_SIGNATURE, permissionsSignature)
                }
            }
        }.apply()
    }

    fun isWriteMealsEnabled(): Boolean = prefs.getBoolean(KEY_WRITE_MEALS_ENABLED, false)

    fun setWriteMealsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WRITE_MEALS_ENABLED, enabled).apply()
    }

    fun isBackgroundSyncEnabled(): Boolean = prefs.getBoolean(KEY_BACKGROUND_SYNC_ENABLED, false)

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BACKGROUND_SYNC_ENABLED, enabled).apply()
    }

    fun isInitialHistoryImported(): Boolean = prefs.getBoolean(KEY_INITIAL_HISTORY_IMPORTED, false)

    fun setInitialHistoryImported(imported: Boolean) {
        prefs.edit().putBoolean(KEY_INITIAL_HISTORY_IMPORTED, imported).apply()
    }

    fun getLastBackgroundSyncMs(): Long = prefs.getLong(KEY_LAST_BG_SYNC_MS, 0L)

    fun setLastBackgroundSyncMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_BG_SYNC_MS, timestampMs).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "steadypace_health_connect_prefs"
        private const val KEY_CHANGES_TOKEN = "hc_changes_token"
        private const val KEY_CHANGES_TOKEN_PERMS_SIGNATURE = "hc_changes_token_perms_sig"
        private const val KEY_WRITE_MEALS_ENABLED = "hc_write_meals_enabled"
        private const val KEY_BACKGROUND_SYNC_ENABLED = "hc_background_sync_enabled"
        private const val KEY_INITIAL_HISTORY_IMPORTED = "hc_initial_history_imported"
        private const val KEY_LAST_BG_SYNC_MS = "hc_last_bg_sync_ms"
    }
}
