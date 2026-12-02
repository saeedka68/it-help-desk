package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "it_commands_prefs")

const val RELEASES_MANIFEST_URL =
    "https://raw.githubusercontent.com/saeedka68/it-help-desk-releases/main/update.json"

const val DEFAULT_MANIFEST_URL = RELEASES_MANIFEST_URL

const val DEFAULT_GITHUB_REPO = "saeedka68/it-help-desk"
const val DEFAULT_GITHUB_BRANCH = "main"
const val DEFAULT_GITHUB_FILE_PATH = "update.json"
const val DEFAULT_VAULT_GITHUB_FILE_PATH = "data/vault_sync.enc.json"
const val DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH = "data/workspace_sync.enc.json"

enum class NavigationDisplayMode(
    val labelFa: String,
    val descriptionFa: String
) {
    HOME_GRID(
        labelFa = "کارت‌های صفحه اصلی",
        descriptionFa = "نمایش تمام بخش‌ها به شکل کارت‌های منظم در صفحه اصلی"
    ),
    TELEGRAM_TABS(
        labelFa = "تب‌های کنار هم (شبیه تلگرام)",
        descriptionFa = "تب‌های افقی قابل جابه‌جایی در بالا برای دسترسی فوری بین بخش‌ها"
    ),
    COMPACT_BOTTOM_BAR(
        labelFa = "نوار پایینی متمرکز",
        descriptionFa = "نوار ناوبری پایین برای بخش‌های کلیدی به همراه منوی «همه منوها»"
    ),
    TOP_FILTER_CHIPS(
        labelFa = "چیپ‌های دسترسی سریع بالا",
        descriptionFa = "نوار چیپ‌های افقی بالای صفحه برای پرش سریع به بخش‌های پرکاربرد"
    ),
    QUICK_DRAWER_SHEET(
        labelFa = "منوی کشویی / دسترسی سریع",
        descriptionFa = "صفحه جمع‌وجور به همراه دکمه باز کردن منوی کامل بخش‌ها"
    );

    companion object {
        fun fromStoredName(raw: String?): NavigationDisplayMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: HOME_GRID
    }
}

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
    val lastGitHubPushMessage: String = "",
    val lastGitHubFileSha: String = "",
    val hasPendingLocalChanges: Boolean = false,
    val lastSnapshotAt: Long = 0L,
    val lastSnapshotReason: String = "",
    // Independent Encrypted Credential Vault Sync
    val vaultGitHubFilePath: String = DEFAULT_VAULT_GITHUB_FILE_PATH,
    val lastVaultGitHubFileSha: String = "",
    val hasPendingVaultChanges: Boolean = false,
    val lastVaultSyncAt: Long = 0L,
    val lastVaultSyncMessage: String = "",
    val lastVaultSnapshotAt: Long = 0L,
    val lastSeenAppVersionCode: Int = 0,
    val lastSeenChangelogVersion: String = "",
    val lastDismissedUpdateVersion: String = "",
    val lastDismissedAppVersionCode: Int = 0,
    val checklistsStarterSeeded: Boolean = false,
    // Selective Encrypted Workspace GitHub Sync (excludes passwords & topologies)
    val selectiveSyncGitHubFilePath: String = DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH,
    val lastSelectiveSyncGitHubFileSha: String = "",
    val hasPendingSelectiveSyncChanges: Boolean = false,
    val lastSelectiveSyncAt: Long = 0L,
    val lastSelectiveSyncMessage: String = "",
    val lastSelectiveSyncSnapshotAt: Long = 0L,
    // Weekly Backup Reminder & App Biometric Lock
    val weeklyBackupReminderEnabled: Boolean = false,
    val lastLocalBackupAt: Long = 0L,
    val appBiometricLockEnabled: Boolean = false,
    // Navigation appearance & card density
    val navigationDisplayMode: NavigationDisplayMode = NavigationDisplayMode.HOME_GRID,
    val compactCardDensity: Boolean = false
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
        val LAST_GITHUB_FILE_SHA = stringPreferencesKey("last_github_file_sha")
        val HAS_PENDING_LOCAL_CHANGES = booleanPreferencesKey("has_pending_local_changes")
        val LAST_SNAPSHOT_AT = longPreferencesKey("last_snapshot_at")
        val LAST_SNAPSHOT_REASON = stringPreferencesKey("last_snapshot_reason")
        // Vault sync keys
        val VAULT_GITHUB_FILE_PATH = stringPreferencesKey("vault_github_file_path")
        val LAST_VAULT_GITHUB_FILE_SHA = stringPreferencesKey("last_vault_github_file_sha")
        val HAS_PENDING_VAULT_CHANGES = booleanPreferencesKey("has_pending_vault_changes")
        val LAST_VAULT_SYNC_AT = longPreferencesKey("last_vault_sync_at")
        val LAST_VAULT_SYNC_MESSAGE = stringPreferencesKey("last_vault_sync_message")
        val LAST_VAULT_SNAPSHOT_AT = longPreferencesKey("last_vault_snapshot_at")
        val LAST_SEEN_APP_VERSION_CODE = intPreferencesKey("last_seen_app_version_code")
        val LAST_SEEN_CHANGELOG_VERSION = stringPreferencesKey("last_seen_changelog_version")
        val LAST_DISMISSED_UPDATE_VERSION = stringPreferencesKey("last_dismissed_update_version")
        val LAST_DISMISSED_APP_VERSION_CODE = intPreferencesKey("last_dismissed_app_version_code")
        val CHECKLISTS_STARTER_SEEDED = booleanPreferencesKey("checklists_starter_seeded")
        // Selective Sync keys
        val SELECTIVE_SYNC_FILE_PATH = stringPreferencesKey("selective_sync_github_file_path")
        val LAST_SELECTIVE_SYNC_SHA = stringPreferencesKey("last_selective_sync_github_file_sha")
        val HAS_PENDING_SELECTIVE_CHANGES = booleanPreferencesKey("has_pending_selective_changes")
        val LAST_SELECTIVE_SYNC_AT = longPreferencesKey("last_selective_sync_at")
        val LAST_SELECTIVE_SYNC_MESSAGE = stringPreferencesKey("last_selective_sync_message")
        val LAST_SELECTIVE_SNAPSHOT_AT = longPreferencesKey("last_selective_snapshot_at")
        // Weekly backup reminder & App Biometric lock
        val WEEKLY_BACKUP_REMINDER_ENABLED = booleanPreferencesKey("weekly_backup_reminder_enabled")
        val LAST_LOCAL_BACKUP_AT = longPreferencesKey("last_local_backup_at")
        val APP_BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("app_biometric_lock_enabled")
        val NAVIGATION_DISPLAY_MODE = stringPreferencesKey("navigation_display_mode")
        val COMPACT_CARD_DENSITY = booleanPreferencesKey("compact_card_density")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        val encryptedToken = prefs[Keys.GITHUB_TOKEN_ENC].orEmpty()
        AppSettings(
            catalogVersion = prefs[Keys.CATALOG_VERSION] ?: SeedCatalog.BUNDLED_VERSION,
            remoteManifestUrl = prefs[Keys.REMOTE_MANIFEST_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_MANIFEST_URL,
            lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK_AT] ?: 0L,
            lastUpdateMessage = prefs[Keys.LAST_UPDATE_MESSAGE] ?: "",
            themeMode = themeMode,
            githubAutoPushEnabled = prefs[Keys.GITHUB_AUTO_PUSH] ?: false,
            githubRepo = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_REPO,
            githubBranch = prefs[Keys.GITHUB_BRANCH]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_BRANCH,
            githubFilePath = prefs[Keys.GITHUB_FILE_PATH]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_FILE_PATH,
            hasGitHubToken = encryptedToken.isNotBlank(),
            lastGitHubPushAt = prefs[Keys.LAST_GITHUB_PUSH_AT] ?: 0L,
            lastGitHubPushMessage = prefs[Keys.LAST_GITHUB_PUSH_MESSAGE] ?: "",
            lastGitHubFileSha = prefs[Keys.LAST_GITHUB_FILE_SHA] ?: "",
            hasPendingLocalChanges = prefs[Keys.HAS_PENDING_LOCAL_CHANGES] ?: false,
            lastSnapshotAt = prefs[Keys.LAST_SNAPSHOT_AT] ?: 0L,
            lastSnapshotReason = prefs[Keys.LAST_SNAPSHOT_REASON] ?: "",
            vaultGitHubFilePath = prefs[Keys.VAULT_GITHUB_FILE_PATH]?.takeIf { it.isNotBlank() }
                ?: DEFAULT_VAULT_GITHUB_FILE_PATH,
            lastVaultGitHubFileSha = prefs[Keys.LAST_VAULT_GITHUB_FILE_SHA] ?: "",
            hasPendingVaultChanges = prefs[Keys.HAS_PENDING_VAULT_CHANGES] ?: false,
            lastVaultSyncAt = prefs[Keys.LAST_VAULT_SYNC_AT] ?: 0L,
            lastVaultSyncMessage = prefs[Keys.LAST_VAULT_SYNC_MESSAGE] ?: "",
            lastVaultSnapshotAt = prefs[Keys.LAST_VAULT_SNAPSHOT_AT] ?: 0L,
            lastSeenAppVersionCode = prefs[Keys.LAST_SEEN_APP_VERSION_CODE] ?: 0,
            lastSeenChangelogVersion = prefs[Keys.LAST_SEEN_CHANGELOG_VERSION] ?: "",
            lastDismissedUpdateVersion = prefs[Keys.LAST_DISMISSED_UPDATE_VERSION] ?: "",
            lastDismissedAppVersionCode = prefs[Keys.LAST_DISMISSED_APP_VERSION_CODE] ?: 0,
            checklistsStarterSeeded = prefs[Keys.CHECKLISTS_STARTER_SEEDED] ?: false,
            selectiveSyncGitHubFilePath = prefs[Keys.SELECTIVE_SYNC_FILE_PATH]?.takeIf { it.isNotBlank() }
                ?: DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH,
            lastSelectiveSyncGitHubFileSha = prefs[Keys.LAST_SELECTIVE_SYNC_SHA] ?: "",
            hasPendingSelectiveSyncChanges = prefs[Keys.HAS_PENDING_SELECTIVE_CHANGES] ?: false,
            lastSelectiveSyncAt = prefs[Keys.LAST_SELECTIVE_SYNC_AT] ?: 0L,
            lastSelectiveSyncMessage = prefs[Keys.LAST_SELECTIVE_SYNC_MESSAGE] ?: "",
            lastSelectiveSyncSnapshotAt = prefs[Keys.LAST_SELECTIVE_SNAPSHOT_AT] ?: 0L,
            weeklyBackupReminderEnabled = prefs[Keys.WEEKLY_BACKUP_REMINDER_ENABLED] ?: false,
            lastLocalBackupAt = prefs[Keys.LAST_LOCAL_BACKUP_AT] ?: 0L,
            appBiometricLockEnabled = prefs[Keys.APP_BIOMETRIC_LOCK_ENABLED] ?: false,
            navigationDisplayMode = NavigationDisplayMode.fromStoredName(prefs[Keys.NAVIGATION_DISPLAY_MODE]),
            compactCardDensity = prefs[Keys.COMPACT_CARD_DENSITY] ?: false
        )
    }

    val encryptedGitHubTokenFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.GITHUB_TOKEN_ENC].orEmpty()
    }

    suspend fun markAppVersionChangelogSeen(
        versionCode: Int,
        versionName: String = ""
    ) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LAST_SEEN_APP_VERSION_CODE] ?: 0
            if (versionCode > current) {
                prefs[Keys.LAST_SEEN_APP_VERSION_CODE] = versionCode
            }
            if (versionCode > 0) {
                val cleanName = versionName.trim()
                prefs[Keys.LAST_SEEN_CHANGELOG_VERSION] = if (cleanName.isNotEmpty()) {
                    "$versionCode:$cleanName"
                } else {
                    versionCode.toString()
                }
            }
        }
    }

    suspend fun markUpdatePromptDismissed(
        updateVersionKey: String,
        appVersionCode: Int = 0
    ) {
        val cleanKey = updateVersionKey.trim()
        if (cleanKey.isNotEmpty() || appVersionCode > 0) {
            context.dataStore.edit { prefs ->
                if (cleanKey.isNotEmpty()) {
                    prefs[Keys.LAST_DISMISSED_UPDATE_VERSION] = cleanKey
                }
                if (appVersionCode > 0) {
                    val current = prefs[Keys.LAST_DISMISSED_APP_VERSION_CODE] ?: 0
                    if (appVersionCode > current) {
                        prefs[Keys.LAST_DISMISSED_APP_VERSION_CODE] = appVersionCode
                    }
                }
            }
        }
    }

    suspend fun markAppUpdateVersionNotified(appVersionCode: Int) {
        if (appVersionCode <= 0) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LAST_DISMISSED_APP_VERSION_CODE] ?: 0
            if (appVersionCode > current) {
                prefs[Keys.LAST_DISMISSED_APP_VERSION_CODE] = appVersionCode
            }
        }
    }

    suspend fun markChecklistsStarterSeeded() {
        context.dataStore.edit { prefs ->
            prefs[Keys.CHECKLISTS_STARTER_SEEDED] = true
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRemoteManifestUrl(url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isNotBlank()) {
            context.dataStore.edit { it[Keys.REMOTE_MANIFEST_URL] = cleanUrl }
        }
    }

    suspend fun setGitHubAutoPushEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GITHUB_AUTO_PUSH] = enabled }
    }

    suspend fun markLocalChangesPending(pending: Boolean = true) {
        context.dataStore.edit { it[Keys.HAS_PENDING_LOCAL_CHANGES] = pending }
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
            val oldRepo = prefs[Keys.GITHUB_REPO] ?: DEFAULT_GITHUB_REPO
            val oldBranch = prefs[Keys.GITHUB_BRANCH] ?: DEFAULT_GITHUB_BRANCH
            val oldPath = prefs[Keys.GITHUB_FILE_PATH] ?: DEFAULT_GITHUB_FILE_PATH
            if (oldRepo != cleanRepo || oldBranch != cleanBranch || oldPath != cleanPath) {
                prefs[Keys.LAST_GITHUB_FILE_SHA] = ""
            }
            if (oldRepo != cleanRepo || oldBranch != cleanBranch) {
                prefs[Keys.LAST_VAULT_GITHUB_FILE_SHA] = ""
                prefs[Keys.LAST_SELECTIVE_SYNC_SHA] = ""
            }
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
        newFileSha: String? = null,
        clearPendingLocalChanges: Boolean = false,
        message: String,
        pushedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            if (!newCatalogVersion.isNullOrBlank()) {
                prefs[Keys.CATALOG_VERSION] = newCatalogVersion
            }
            if (!newFileSha.isNullOrBlank()) {
                prefs[Keys.LAST_GITHUB_FILE_SHA] = newFileSha
            }
            if (clearPendingLocalChanges) {
                prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = false
            }
            prefs[Keys.LAST_GITHUB_PUSH_AT] = pushedAt
            prefs[Keys.LAST_GITHUB_PUSH_MESSAGE] = message
        }
    }

    suspend fun recordGitHubPull(
        newCatalogVersion: String? = null,
        newFileSha: String? = null,
        keepPendingLocalChanges: Boolean? = null,
        message: String,
        checkedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            if (!newCatalogVersion.isNullOrBlank()) {
                prefs[Keys.CATALOG_VERSION] = newCatalogVersion
            }
            if (!newFileSha.isNullOrBlank()) {
                prefs[Keys.LAST_GITHUB_FILE_SHA] = newFileSha
            }
            if (keepPendingLocalChanges != null) {
                prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = keepPendingLocalChanges
            }
            prefs[Keys.LAST_UPDATE_CHECK_AT] = checkedAt
            prefs[Keys.LAST_UPDATE_MESSAGE] = message
            prefs[Keys.LAST_GITHUB_PUSH_AT] = checkedAt
            prefs[Keys.LAST_GITHUB_PUSH_MESSAGE] = message
        }
    }

    suspend fun recordSnapshot(
        snapshotAt: Long,
        reasonFa: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SNAPSHOT_AT] = snapshotAt
            prefs[Keys.LAST_SNAPSHOT_REASON] = reasonFa
        }
    }

    suspend fun restoreSnapshotSyncState(
        catalogVersion: String,
        lastGitHubFileSha: String,
        hasPendingLocalChanges: Boolean,
        message: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CATALOG_VERSION] = catalogVersion
            prefs[Keys.LAST_GITHUB_FILE_SHA] = lastGitHubFileSha
            prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = hasPendingLocalChanges
            prefs[Keys.LAST_UPDATE_MESSAGE] = message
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
            prefs[Keys.LAST_GITHUB_FILE_SHA] = ""
            prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = false
            prefs[Keys.LAST_UPDATE_MESSAGE] = "بازنشانی به نسخه پایه"
        }
    }

    // Vault Sync Preference Helpers
    suspend fun markVaultChangesPending(pending: Boolean = true) {
        context.dataStore.edit { it[Keys.HAS_PENDING_VAULT_CHANGES] = pending }
    }

    suspend fun setVaultGitHubFilePath(filePath: String) {
        val cleanPath = filePath.trim().trimStart('/').ifBlank { DEFAULT_VAULT_GITHUB_FILE_PATH }
        context.dataStore.edit { prefs ->
            val oldPath = prefs[Keys.VAULT_GITHUB_FILE_PATH] ?: DEFAULT_VAULT_GITHUB_FILE_PATH
            if (oldPath != cleanPath) {
                prefs[Keys.LAST_VAULT_GITHUB_FILE_SHA] = ""
            }
            prefs[Keys.VAULT_GITHUB_FILE_PATH] = cleanPath
        }
    }

    suspend fun recordVaultSync(
        newFileSha: String? = null,
        clearPendingVaultChanges: Boolean? = null,
        message: String,
        syncedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            if (!newFileSha.isNullOrBlank()) {
                prefs[Keys.LAST_VAULT_GITHUB_FILE_SHA] = newFileSha
            }
            if (clearPendingVaultChanges != null) {
                prefs[Keys.HAS_PENDING_VAULT_CHANGES] = !clearPendingVaultChanges
            }
            prefs[Keys.LAST_VAULT_SYNC_AT] = syncedAt
            prefs[Keys.LAST_VAULT_SYNC_MESSAGE] = message
        }
    }

    suspend fun recordVaultSnapshot(snapshotAt: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_VAULT_SNAPSHOT_AT] = snapshotAt
        }
    }

    suspend fun restoreVaultSnapshotState(
        lastVaultGitHubFileSha: String,
        hasPendingVaultChanges: Boolean,
        message: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_VAULT_GITHUB_FILE_SHA] = lastVaultGitHubFileSha
            prefs[Keys.HAS_PENDING_VAULT_CHANGES] = hasPendingVaultChanges
            prefs[Keys.LAST_VAULT_SYNC_MESSAGE] = message
        }
    }

    // Selective Workspace GitHub Sync Helpers
    suspend fun markSelectiveSyncChangesPending(pending: Boolean = true) {
        context.dataStore.edit { it[Keys.HAS_PENDING_SELECTIVE_CHANGES] = pending }
    }

    suspend fun setSelectiveSyncGitHubFilePath(filePath: String) {
        val cleanPath = filePath.trim().trimStart('/').ifBlank { DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH }
        context.dataStore.edit { prefs ->
            val oldPath = prefs[Keys.SELECTIVE_SYNC_FILE_PATH] ?: DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH
            if (oldPath != cleanPath) {
                prefs[Keys.LAST_SELECTIVE_SYNC_SHA] = ""
            }
            prefs[Keys.SELECTIVE_SYNC_FILE_PATH] = cleanPath
        }
    }

    suspend fun recordSelectiveSync(
        newFileSha: String? = null,
        clearPendingChanges: Boolean? = null,
        message: String,
        syncedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            if (!newFileSha.isNullOrBlank()) {
                prefs[Keys.LAST_SELECTIVE_SYNC_SHA] = newFileSha
            }
            if (clearPendingChanges != null) {
                prefs[Keys.HAS_PENDING_SELECTIVE_CHANGES] = !clearPendingChanges
            }
            prefs[Keys.LAST_SELECTIVE_SYNC_AT] = syncedAt
            prefs[Keys.LAST_SELECTIVE_SYNC_MESSAGE] = message
        }
    }

    suspend fun recordSelectiveSyncSnapshot(snapshotAt: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SELECTIVE_SNAPSHOT_AT] = snapshotAt
        }
    }

    suspend fun restoreSelectiveSyncSnapshotState(
        lastFileSha: String,
        hasPendingChanges: Boolean,
        message: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SELECTIVE_SYNC_SHA] = lastFileSha
            prefs[Keys.HAS_PENDING_SELECTIVE_CHANGES] = hasPendingChanges
            prefs[Keys.LAST_SELECTIVE_SYNC_MESSAGE] = message
        }
    }

    // Weekly Backup Reminder & App Biometric Lock
    suspend fun setWeeklyBackupReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEEKLY_BACKUP_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun recordLocalBackupExport(exportedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_LOCAL_BACKUP_AT] = exportedAt
        }
    }

    suspend fun setAppBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.APP_BIOMETRIC_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setNavigationDisplayMode(mode: NavigationDisplayMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NAVIGATION_DISPLAY_MODE] = mode.name
        }
    }

    suspend fun setCompactCardDensity(compact: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COMPACT_CARD_DENSITY] = compact
        }
    }

    suspend fun applyRestoredSafeSettings(
        themeMode: ThemeMode,
        catalogVersion: String,
        remoteManifestUrl: String,
        githubRepo: String,
        githubBranch: String,
        githubFilePath: String,
        selectiveSyncFilePath: String,
        vaultGitHubFilePath: String,
        weeklyBackupReminderEnabled: Boolean,
        appBiometricLockEnabled: Boolean,
        navigationDisplayMode: NavigationDisplayMode = NavigationDisplayMode.HOME_GRID,
        compactCardDensity: Boolean = false
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
            if (catalogVersion.isNotBlank()) prefs[Keys.CATALOG_VERSION] = catalogVersion
            if (remoteManifestUrl.isNotBlank()) prefs[Keys.REMOTE_MANIFEST_URL] = remoteManifestUrl
            if (githubRepo.isNotBlank()) prefs[Keys.GITHUB_REPO] = githubRepo
            if (githubBranch.isNotBlank()) prefs[Keys.GITHUB_BRANCH] = githubBranch
            if (githubFilePath.isNotBlank()) prefs[Keys.GITHUB_FILE_PATH] = githubFilePath
            if (selectiveSyncFilePath.isNotBlank()) prefs[Keys.SELECTIVE_SYNC_FILE_PATH] = selectiveSyncFilePath
            if (vaultGitHubFilePath.isNotBlank()) prefs[Keys.VAULT_GITHUB_FILE_PATH] = vaultGitHubFilePath
            prefs[Keys.WEEKLY_BACKUP_REMINDER_ENABLED] = weeklyBackupReminderEnabled
            prefs[Keys.APP_BIOMETRIC_LOCK_ENABLED] = appBiometricLockEnabled
            prefs[Keys.NAVIGATION_DISPLAY_MODE] = navigationDisplayMode.name
            prefs[Keys.COMPACT_CARD_DENSITY] = compactCardDensity
        }
    }
}

