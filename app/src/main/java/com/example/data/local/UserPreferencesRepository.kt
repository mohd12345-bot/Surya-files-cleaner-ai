package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cleanerDataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_ai_cleaner_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val languageCode: String = "en",
    val notificationsEnabled: Boolean = false,
    val isPremium: Boolean = false,
    val subscriptionPlan: String = "Free",
    val trialActive: Boolean = false,
    val authorizedFolderUris: Set<String> = emptySet(),
    val favoriteFileUris: Set<String> = emptySet(),
    val gmailAccessToken: String = "",
    val gmailEmail: String = "",
    val lastScanTimestamp: Long = 0L
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val IS_PREMIUM = booleanPreferencesKey("is_premium")
        val SUBSCRIPTION_PLAN = stringPreferencesKey("subscription_plan")
        val TRIAL_ACTIVE = booleanPreferencesKey("trial_active")
        val AUTHORIZED_FOLDERS = stringSetPreferencesKey("authorized_folders")
        val FAVORITE_FILES = stringSetPreferencesKey("favorite_files")
        val GMAIL_TOKEN = stringPreferencesKey("gmail_access_token")
        val GMAIL_EMAIL = stringPreferencesKey("gmail_email")
        val LAST_SCAN_TS = longPreferencesKey("last_scan_ts")
    }

    val preferencesFlow: Flow<UserPreferences> = context.cleanerDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        UserPreferences(
            themeMode = themeMode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: false,
            isPremium = prefs[Keys.IS_PREMIUM] ?: false,
            subscriptionPlan = prefs[Keys.SUBSCRIPTION_PLAN] ?: "Free",
            trialActive = prefs[Keys.TRIAL_ACTIVE] ?: false,
            authorizedFolderUris = prefs[Keys.AUTHORIZED_FOLDERS] ?: emptySet(),
            favoriteFileUris = prefs[Keys.FAVORITE_FILES] ?: emptySet(),
            gmailAccessToken = prefs[Keys.GMAIL_TOKEN] ?: "",
            gmailEmail = prefs[Keys.GMAIL_EMAIL] ?: "",
            lastScanTimestamp = prefs[Keys.LAST_SCAN_TS] ?: 0L
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.cleanerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.cleanerDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLanguageCode(code: String) {
        context.cleanerDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.cleanerDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setSubscription(isPremium: Boolean, plan: String, trialActive: Boolean) {
        context.cleanerDataStore.edit {
            it[Keys.IS_PREMIUM] = isPremium
            it[Keys.SUBSCRIPTION_PLAN] = plan
            it[Keys.TRIAL_ACTIVE] = trialActive
        }
    }

    suspend fun addAuthorizedFolder(uriString: String) {
        context.cleanerDataStore.edit { prefs ->
            val current = prefs[Keys.AUTHORIZED_FOLDERS] ?: emptySet()
            prefs[Keys.AUTHORIZED_FOLDERS] = current + uriString
        }
    }

    suspend fun removeAuthorizedFolder(uriString: String) {
        context.cleanerDataStore.edit { prefs ->
            val current = prefs[Keys.AUTHORIZED_FOLDERS] ?: emptySet()
            prefs[Keys.AUTHORIZED_FOLDERS] = current - uriString
        }
    }

    suspend fun toggleFavoriteFile(uriString: String) {
        context.cleanerDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_FILES] ?: emptySet()
            prefs[Keys.FAVORITE_FILES] = if (uriString in current) current - uriString else current + uriString
        }
    }

    suspend fun saveGmailSession(accessToken: String, email: String) {
        context.cleanerDataStore.edit {
            it[Keys.GMAIL_TOKEN] = accessToken
            it[Keys.GMAIL_EMAIL] = email
        }
    }

    suspend fun clearGmailSession() {
        context.cleanerDataStore.edit {
            it.remove(Keys.GMAIL_TOKEN)
            it.remove(Keys.GMAIL_EMAIL)
        }
    }

    suspend fun updateLastScanTimestamp(ts: Long) {
        context.cleanerDataStore.edit { it[Keys.LAST_SCAN_TS] = ts }
    }
}
