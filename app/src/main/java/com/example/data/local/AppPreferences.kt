package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "it_commands_prefs")

const val DEFAULT_MANIFEST_URL =
    "https://raw.githubusercontent.com/saeedka68/it-help-desk/main/update.json"

const val DEFAULT_GITHUB_REPO = "saeedka68/it-help-desk"
const val DEFAULT_GITHUB_BRANCH = "main"
const val DEFAULT_GITHUB_FILE_PATH = "update.json"

data class AppSettings(
    val catalogVersion: String = SeedCatalog.BUNDLED_VERSION,
    val remoteManifestUrl: String = DEFAULT_MANIFEST_URL,
    val lastUpdateCheckAt: Long = 0L,
    val lastUpdateMessage: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val githubAutoPushEnabled: Boolean = false,
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val githubBranch: String = DEFAULT_GITHUB_BRANCH,
    val githubFilePath: String = DEFAULT_GITHUB_FILE_PATH,
    val hasGitHubToken: Boolean = false,
    val lastGitHubPushAt: Long = 0L,
    val lastGitHubPushMessage: String = ""
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val CATALOG_VERSION = stringPreferencesKey("catalog_version")
        val REMOTE_MANIFEST_URL = stringPreferencesKey("remote_manifest_url")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val LAST_UPDATE_MESSAGE = stringPreferencesKey("last_update_message")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GITHUB_AUTO_PUSH = booleanPreferencesKey("github_auto_push")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val GITHUB_BRANCH = stringPreferencesKey("github_branch")
        val GITHUB_FILE_PATH = stringPreferencesKey("github_file_path")
        val GITHUB_TOKEN_ENC = stringPreferencesKey("github_token_enc")
        val LAST_GITHUB_PUSH_AT = longPreferencesKey("last_github_push_at")
        val LAST_GITHUB_PUSH_MESSAGE = stringPreferencesKey("last_github_push_message")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        val encryptedToken = prefs[Keys.GITHUB_TOKEN_ENC].orEmpty()
        AppSettings(
            catalogVersion = prefs[Keys.CATALOG_VERSION] ?: SeedCatalog.BUNDLED_VERSION,
            remoteManifestUrl = prefs[Keys.REMOTE_MANIFEST_URL] ?: DEFAULT_MANIFEST_URL,
            lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK_AT] ?: 0L,
            lastUpdateMessage = prefs[Keys.LAST_UPDATE_MESSAGE] ?: "",
            themeMode = themeMode,
            githubAutoPushEnabled = prefs[Keys.GITHUB_AUTO_PUSH] ?: false,
            githubRepo = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_REPO,
            githubBranch = prefs[Keys.GITHUB_BRANCH]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_BRANCH,
            githubFilePath = prefs[Keys.GITHUB_FILE_PATH]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_FILE_PATH,
            hasGitHubToken = encryptedToken.isNotBlank(),
            lastGitHubPushAt = prefs[Keys.LAST_GITHUB_PUSH_AT] ?: 0L,
            lastGitHubPushMessage = prefs[Keys.LAST_GITHUB_PUSH_MESSAGE] ?: ""
        )
    }

    val encryptedGitHubTokenFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.GITHUB_TOKEN_ENC].orEmpty()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRemoteManifestUrl(url: String) {
        context.dataStore.edit { it[Keys.REMOTE_MANIFEST_URL] = url.trim() }
    }

    suspend fun setGitHubAutoPushEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GITHUB_AUTO_PUSH] = enabled }
    }

    suspend fun saveGitHubSyncConfig(
        repo: String,
        branch: String,
        filePath: String,
        plainToken: String?,
        autoPushEnabled: Boolean
    ) {
        val cleanRepo = repo.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
            .ifBlank { DEFAULT_GITHUB_REPO }
        val cleanBranch = branch.trim().ifBlank { DEFAULT_GITHUB_BRANCH }
        val cleanPath = filePath.trim().trimStart('/').ifBlank { DEFAULT_GITHUB_FILE_PATH }

        context.dataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO] = cleanRepo
            prefs[Keys.GITHUB_BRANCH] = cleanBranch
            prefs[Keys.GITHUB_FILE_PATH] = cleanPath
            prefs[Keys.GITHUB_AUTO_PUSH] = autoPushEnabled
            if (plainToken != null) {
                val trimmedToken = plainToken.trim()
                if (trimmedToken.isEmpty()) {
                    prefs.remove(Keys.GITHUB_TOKEN_ENC)
                } else {
                    val encrypted = TokenCrypto.encrypt(trimmedToken)
                    if (encrypted.isNotBlank()) {
                        prefs[Keys.GITHUB_TOKEN_ENC] = encrypted
                    }
                }
            }
        }
    }

    suspend fun clearGitHubToken() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.GITHUB_TOKEN_ENC)
            prefs[Keys.GITHUB_AUTO_PUSH] = false
        }
    }

    suspend fun recordGitHubPush(
        newCatalogVersion: String? = null,
        message: String,
        pushedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            if (!newCatalogVersion.isNullOrBlank()) {
                prefs[Keys.CATALOG_VERSION] = newCatalogVersion
            }
            prefs[Keys.LAST_GITHUB_PUSH_AT] = pushedAt
            prefs[Keys.LAST_GITHUB_PUSH_MESSAGE] = message
        }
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
