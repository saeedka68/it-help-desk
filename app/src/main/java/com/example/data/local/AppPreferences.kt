package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "it_commands_prefs")

data class AppSettings(
    val catalogVersion: String = SeedCatalog.BUNDLED_VERSION,
    val remoteManifestUrl: String = "",
    val lastUpdateCheckAt: Long = 0L,
    val lastUpdateMessage: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val CATALOG_VERSION = stringPreferencesKey("catalog_version")
        val REMOTE_MANIFEST_URL = stringPreferencesKey("remote_manifest_url")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val LAST_UPDATE_MESSAGE = stringPreferencesKey("last_update_message")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        AppSettings(
            catalogVersion = prefs[Keys.CATALOG_VERSION] ?: SeedCatalog.BUNDLED_VERSION,
            remoteManifestUrl = prefs[Keys.REMOTE_MANIFEST_URL] ?: "",
            lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK_AT] ?: 0L,
            lastUpdateMessage = prefs[Keys.LAST_UPDATE_MESSAGE] ?: "",
            themeMode = themeMode
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRemoteManifestUrl(url: String) {
        context.dataStore.edit { it[Keys.REMOTE_MANIFEST_URL] = url.trim() }
    }

    suspend fun recordUpdateCheck(
        newCatalogVersion: String? = null,
        message: String,
        checkedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            if (!newCatalogVersion.isNullOrBlank()) {
                prefs[Keys.CATALOG_VERSION] = newCatalogVersion
            }
            prefs[Keys.LAST_UPDATE_CHECK_AT] = checkedAt
            prefs[Keys.LAST_UPDATE_MESSAGE] = message
        }
    }

    suspend fun resetCatalogVersion() {
        context.dataStore.edit { prefs ->
            prefs[Keys.CATALOG_VERSION] = SeedCatalog.BUNDLED_VERSION
            prefs[Keys.LAST_UPDATE_MESSAGE] = "بازنشانی به نسخه پایه"
        }
    }
}
