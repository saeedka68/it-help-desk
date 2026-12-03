package com.example.data.worker

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.SelectiveGitHubSyncRepository
import com.example.data.SelectiveGitHubSyncResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.BackupCrypto
import com.example.data.local.FullBackupManager
import com.example.data.local.SelectiveSyncSnapshotStorage
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class PeriodicLocalBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val result = runBackupNow(applicationContext, forceWhenDisabled = false)
        return if (result.isSuccess) {
            Result.success()
        } else if (runAttemptCount < 2) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        private const val INTERNAL_AUTO_BACKUPS_DIR = "auto_backups"
        private const val MAX_INTERNAL_AUTO_BACKUPS = 5

        suspend fun runBackupNow(
            context: Context,
            forceWhenDisabled: Boolean = true
        ): kotlin.Result<String> {
            val appContext = context.applicationContext
            val preferences = AppPreferences(appContext)
            val settings = preferences.settingsFlow.first()

            if (!forceWhenDisabled && !settings.autoLocalBackupEnabled) {
                return kotlin.Result.success("بکاپ خودکار محلی غیرفعال است.")
            }

            val passphrase = preferences.readAutoLocalBackupPassphrase().trim()
            if (passphrase.isBlank() || BackupCrypto.validateCreationPassphrase(passphrase).isFailure) {
                val msg = "بکاپ خودکار محلی انجام نشد: رمز عبور پس‌زمینه تنظیم نشده یا معتبر نیست."
                preferences.recordAutoLocalBackupResult(statusFa = msg, succeededAt = null)
                return kotlin.Result.failure(IllegalStateException(msg))
            }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "it-toolkit-auto-$stamp.itbak"
            val dao = AppDatabase.getInstance(appContext).commandDao()

            val customTargetRaw = settings.autoLocalBackupTargetUri.trim()
            val targetLabel: String
            var internalOutFile: File? = null
            val targetUri: Uri = if (customTargetRaw.isNotBlank()) {
                val treeUri = runCatching { Uri.parse(customTargetRaw) }.getOrNull()
                val createdUri = if (treeUri != null) {
                    runCatching {
                        val docId = DocumentsContract.getTreeDocumentId(treeUri)
                        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        DocumentsContract.createDocument(
                            appContext.contentResolver,
                            parentDocUri,
                            "application/octet-stream",
                            fileName
                        )
                    }.getOrNull()
                } else {
                    null
                }
                if (createdUri == null) {
                    val msg = "دسترسی به پوشه مقصد بکاپ خودکار برقرار نیست؛ لطفاً پوشه را دوباره انتخاب کنید."
                    preferences.recordAutoLocalBackupResult(statusFa = msg, succeededAt = null)
                    return kotlin.Result.failure(IllegalStateException(msg))
                }
                targetLabel = settings.autoLocalBackupTargetLabel.ifBlank { "پوشه انتخاب‌شده" }
                createdUri
            } else {
                val autoDir = File(appContext.filesDir, INTERNAL_AUTO_BACKUPS_DIR).apply { mkdirs() }
                val file = File(autoDir, fileName)
                internalOutFile = file
                targetLabel = "حافظه امن داخلی برنامه"
                Uri.fromFile(file)
            }

            val exportResult = FullBackupManager.exportEncryptedBackupToUri(
                context = appContext,
                dao = dao,
                preferences = preferences,
                outputUri = targetUri,
                passphrase = passphrase
            )

            return exportResult.fold(
                onSuccess = { summary ->
                    internalOutFile?.parentFile
                        ?.listFiles()
                        ?.filter { it.isFile && it.name.endsWith(".itbak") }
                        ?.sortedByDescending { it.lastModified() }
                        ?.drop(MAX_INTERNAL_AUTO_BACKUPS)
                        ?.forEach { runCatching { it.delete() } }

                    val sizeKb = (summary.archiveBytesCount / 1024L).coerceAtLeast(1L)
                    val msg = "بکاپ خودکار محلی در «$targetLabel» ذخیره شد (${summary.totalRecords} رکورد، $sizeKb کیلوبایت)."
                    preferences.recordAutoLocalBackupResult(
                        statusFa = msg,
                        succeededAt = summary.exportedAt
                    )
                    kotlin.Result.success(msg)
                },
                onFailure = { err ->
                    runCatching { internalOutFile?.delete() }
                    if (customTargetRaw.isNotBlank()) {
                        runCatching {
                            DocumentsContract.deleteDocument(appContext.contentResolver, targetUri)
                        }
                    }
                    val msg = "خطا در بکاپ خودکار محلی: ${err.localizedMessage ?: "خطای نامشخص"}"
                    preferences.recordAutoLocalBackupResult(statusFa = msg, succeededAt = null)
                    kotlin.Result.failure(err)
                }
            )
        }
    }
}

class PeriodicGitHubSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val result = runSyncNow(applicationContext, forceWhenDisabled = false)
        return if (result.isSuccess) {
            Result.success()
        } else if (runAttemptCount < 3) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        suspend fun runSyncNow(
            context: Context,
            forceWhenDisabled: Boolean = true
        ): kotlin.Result<String> {
            val appContext = context.applicationContext
            val preferences = AppPreferences(appContext)
            val settings = preferences.settingsFlow.first()

            if (!forceWhenDisabled && !settings.autoGitHubSyncEnabled) {
                return kotlin.Result.success("همگام‌سازی خودکار GitHub غیرفعال است.")
            }

            if (!settings.hasGitHubToken) {
                val msg = "همگام‌سازی خودکار GitHub انجام نشد: توکن PAT تنظیم نشده است."
                preferences.recordAutoGitHubSyncResult(statusFa = msg, succeededAt = null)
                return kotlin.Result.failure(IllegalStateException(msg))
            }

            val passphrase = preferences.readAutoGitHubSyncPassphrase().trim()
            if (passphrase.isBlank()) {
                val msg = "همگام‌سازی خودکار GitHub انجام نشد: رمز عبور پس‌زمینه تنظیم نشده است."
                preferences.recordAutoGitHubSyncResult(statusFa = msg, succeededAt = null)
                return kotlin.Result.failure(IllegalStateException(msg))
            }

            val dao = AppDatabase.getInstance(appContext).commandDao()
            val repo = SelectiveGitHubSyncRepository(
                dao = dao,
                preferences = preferences,
                snapshotStorage = SelectiveSyncSnapshotStorage(appContext)
            )

            return when (val res = repo.twoWaySync(passphrase = passphrase)) {
                is SelectiveGitHubSyncResult.AlreadySynced -> {
                    preferences.recordAutoGitHubSyncResult(
                        statusFa = res.messageFa,
                        succeededAt = System.currentTimeMillis()
                    )
                    kotlin.Result.success(res.messageFa)
                }
                is SelectiveGitHubSyncResult.Synced -> {
                    preferences.recordAutoGitHubSyncResult(
                        statusFa = res.messageFa,
                        succeededAt = System.currentTimeMillis()
                    )
                    kotlin.Result.success(res.messageFa)
                }
                is SelectiveGitHubSyncResult.Conflict -> {
                    preferences.recordAutoGitHubSyncResult(
                        statusFa = res.messageFa,
                        succeededAt = null
                    )
                    kotlin.Result.failure(IllegalStateException(res.messageFa))
                }
                is SelectiveGitHubSyncResult.Error -> {
                    preferences.recordAutoGitHubSyncResult(
                        statusFa = res.messageFa,
                        succeededAt = null
                    )
                    kotlin.Result.failure(IllegalStateException(res.messageFa))
                }
            }
        }
    }
}

object AutoBackupAndSyncScheduler {
    const val WORK_AUTO_LOCAL_BACKUP = "it_toolkit_auto_local_backup_work"
    const val WORK_AUTO_GITHUB_SYNC = "it_toolkit_auto_github_sync_work"

    fun scheduleLocalBackup(context: Context, intervalHours: Long) {
        val hours = AppPreferences.normalizeAutoIntervalHours(intervalHours)
        val request = PeriodicWorkRequestBuilder<PeriodicLocalBackupWorker>(hours, TimeUnit.HOURS)
            .setInitialDelay(hours, TimeUnit.HOURS)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_AUTO_LOCAL_BACKUP,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    fun cancelLocalBackup(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_AUTO_LOCAL_BACKUP)
        }
    }

    fun scheduleGitHubSync(context: Context, intervalHours: Long) {
        val hours = AppPreferences.normalizeAutoIntervalHours(intervalHours)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<PeriodicGitHubSyncWorker>(hours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInitialDelay(hours, TimeUnit.HOURS)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_AUTO_GITHUB_SYNC,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    fun cancelGitHubSync(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_AUTO_GITHUB_SYNC)
        }
    }

    suspend fun rescheduleFromPreferences(context: Context) {
        val appContext = context.applicationContext
        val settings = runCatching { AppPreferences(appContext).settingsFlow.first() }.getOrNull() ?: return
        if (settings.autoLocalBackupEnabled && settings.hasAutoLocalBackupPassphrase) {
            scheduleLocalBackup(appContext, settings.autoLocalBackupIntervalHours)
        } else {
            cancelLocalBackup(appContext)
        }
        if (settings.autoGitHubSyncEnabled && settings.hasAutoGitHubSyncPassphrase && settings.hasGitHubToken) {
            scheduleGitHubSync(appContext, settings.autoGitHubSyncIntervalHours)
        } else {
            cancelGitHubSync(appContext)
        }
    }
}
