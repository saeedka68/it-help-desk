package com.example.data

import android.util.Base64
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.CommandDao
import com.example.data.local.DEFAULT_VAULT_GITHUB_FILE_PATH
import com.example.data.local.ImportConflictResolution
import com.example.data.local.JsonVaultParseResult
import com.example.data.local.MappedCsvVaultRow
import com.example.data.local.TokenCrypto
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultImportPreparedRow
import com.example.data.local.VaultJsonImportSummary
import com.example.data.local.VaultPhotoAttachmentCodec
import com.example.data.local.VaultSnapshotStorage
import com.example.data.local.WorkspaceImportApplySummary
import com.example.data.remote.GitHubPutContentRequestDto
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.UpdateApi
import com.example.data.remote.VaultEncryptedEnvelopeDto
import com.example.data.remote.VaultSyncCredentialPairDto
import com.example.data.remote.VaultSyncEntryDto
import com.example.data.remote.VaultSyncPlainPayloadDto
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

sealed class VaultSyncResult {
    data class AlreadySynced(
        val sha: String,
        val messageFa: String
    ) : VaultSyncResult()

    data class Synced(
        val directionFa: String,
        val sha: String,
        val entriesCount: Int,
        val messageFa: String
    ) : VaultSyncResult()

    data class Conflict(
        val remoteSha: String,
        val messageFa: String
    ) : VaultSyncResult()

    data class Error(
        val messageFa: String,
        val rolledBack: Boolean = false
    ) : VaultSyncResult()
}

class VaultRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences,
    private val moshi: Moshi = UpdateApi.createMoshi(),
    private val gitHubSyncApi: GitHubSyncApi = GitHubSyncApi.create(moshi),
    private val snapshotStorage: VaultSnapshotStorage? = null,
    private val tokenDecryptor: (String) -> String = { TokenCrypto.decrypt(it) }
) {
    private val vaultSyncMutex = Mutex()

    val vaultEntriesFlow: Flow<List<VaultEntryEntity>> = dao.observeAllVaultEntries()

    fun hasVaultSnapshot(): Boolean = snapshotStorage?.hasSnapshot() == true

    suspend fun saveVaultEntry(
        existingId: String?,
        title: String,
        category: String,
        host: String,
        username: String,
        plainPassword: String,
        notes: String
    ): Result<String> {
        val ips = listOfNotNull(host.trim().takeIf { it.isNotEmpty() })
        val pairs = if (username.trim().isNotEmpty() || plainPassword.isNotEmpty()) {
            listOf(VaultCredentialPair(username = username.trim(), password = plainPassword))
        } else {
            emptyList()
        }
        return saveVaultEntry(
            existingId = existingId,
            title = title,
            category = category,
            ips = ips,
            credentialPairs = pairs,
            notes = notes
        )
    }

    suspend fun saveVaultEntry(
        existingId: String?,
        title: String,
        category: String,
        ips: List<String>,
        credentialPairs: List<VaultCredentialPair>,
        notes: String,
        attachmentsJson: String? = null
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            val cleanIps = VaultEntryCodec.normalizeIps(ips)
            val cleanPairs = VaultEntryCodec.normalizeCredentialPairs(credentialPairs)
            val (primaryEncrypted, multiEncrypted) = VaultEntryCodec.encryptCredentialPairs(cleanPairs).getOrElse {
                return@withContext Result.failure(
                    IllegalStateException("خطا در رمزنگاری رمز عبور با Android Keystore؛ ذخیره انجام نشد.")
                )
            }
            val now = System.currentTimeMillis()
            val cleanExistingId = existingId?.takeIf { it.isNotBlank() }
            val existing = cleanExistingId?.let { dao.getVaultEntryById(it) }
            val resolvedAttachmentsJson = attachmentsJson ?: existing?.attachmentsJson ?: "[]"
            val entity = VaultEntryEntity(
                id = existing?.id?.takeIf { it.isNotBlank() } ?: "vault_${UUID.randomUUID()}",
                title = title.trim(),
                category = category.trim(),
                host = cleanIps.firstOrNull().orEmpty(),
                username = cleanPairs.firstOrNull()?.username.orEmpty(),
                encryptedPassword = primaryEncrypted,
                notes = notes.trim(),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                ipsJson = VaultEntryCodec.encodeIps(cleanIps),
                credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(cleanPairs),
                encryptedCredentialsJson = multiEncrypted,
                attachmentsJson = resolvedAttachmentsJson
            )
            dao.upsertVaultEntry(entity)
            preferences.markVaultChangesPending(true)
            Result.success(entity.id)
        }
    }

    suspend fun updateEntryAttachments(
        entryId: String,
        attachmentsJson: String
    ): Result<Unit> {
        if (entryId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه حساب نامعتبر است."))
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val existing = dao.getVaultEntryById(entryId)
                    ?: error("حساب مورد نظر در خزانه یافت نشد.")
                dao.upsertVaultEntry(
                    existing.copy(
                        attachmentsJson = attachmentsJson,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                preferences.markVaultChangesPending(true)
            }
        }
    }

    suspend fun importCsvRows(rows: List<MappedCsvVaultRow>): Result<Int> {
        if (rows.isEmpty()) {
            return Result.failure(IllegalArgumentException("هیچ ردیف معتبری برای ورود یافت نشد."))
        }
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val entities = mutableListOf<VaultEntryEntity>()
            for ((idx, row) in rows.withIndex()) {
                val ips = row.effectiveIps
                val pairs = row.effectiveCredentialPairs
                val primaryHost = ips.firstOrNull().orEmpty()
                val primaryUser = pairs.firstOrNull()?.username.orEmpty()
                val (primaryEnc, multiEnc) = VaultEntryCodec.encryptCredentialPairs(pairs).getOrElse {
                    return@withContext Result.failure(
                        IllegalStateException("خطا در رمزنگاری رمز عبور ردیف ${idx + 1} با Keystore.")
                    )
                }
                entities += VaultEntryEntity(
                    id = "vault_${UUID.randomUUID()}",
                    title = row.title.trim(),
                    category = row.category.trim(),
                    host = primaryHost,
                    username = primaryUser,
                    encryptedPassword = primaryEnc,
                    notes = row.notes.trim(),
                    createdAt = now + idx,
                    updatedAt = now + idx,
                    ipsJson = VaultEntryCodec.encodeIps(ips),
                    credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(pairs),
                    encryptedCredentialsJson = multiEnc
                )
            }
            dao.upsertVaultEntries(entities)
            preferences.markVaultChangesPending(true)
            Result.success(entities.size)
        }
    }

    suspend fun importJsonItems(parseResult: JsonVaultParseResult): Result<VaultJsonImportSummary> {
        if (parseResult.items.isEmpty()) {
            return Result.failure(IllegalArgumentException("هیچ حساب معتبری برای ورود در فایل JSON یافت نشد."))
        }
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val entities = mutableListOf<VaultEntryEntity>()
            for ((idx, item) in parseResult.items.withIndex()) {
                val ips = listOfNotNull(item.url.takeIf { it.isNotBlank() })
                val pairs = if (item.username.isNotBlank() || item.password.isNotEmpty()) {
                    listOf(VaultCredentialPair(username = item.username, password = item.password))
                } else {
                    emptyList()
                }
                val (primaryEnc, multiEnc) = VaultEntryCodec.encryptCredentialPairs(pairs).getOrElse {
                    return@withContext Result.failure(
                        IllegalStateException("خطا در رمزنگاری رمز عبور ردیف ${idx + 1} با Keystore.")
                    )
                }
                entities += VaultEntryEntity(
                    id = "vault_${UUID.randomUUID()}",
                    title = item.title,
                    category = item.category,
                    host = item.url,
                    username = item.username,
                    encryptedPassword = primaryEnc,
                    notes = item.notes,
                    createdAt = now + idx,
                    updatedAt = now + idx,
                    ipsJson = VaultEntryCodec.encodeIps(ips),
                    credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(pairs),
                    encryptedCredentialsJson = multiEnc
                )
            }
            dao.upsertVaultEntries(entities)
            preferences.markVaultChangesPending(true)
            Result.success(
                VaultJsonImportSummary(
                    importedCount = entities.size,
                    skippedCount = parseResult.skippedCount,
                    nonSensitiveDetails = parseResult.nonSensitiveErrors,
                    emptyPasswordCount = parseResult.emptyPasswordCount
                )
            )
        }
    }

    suspend fun applyPreparedVaultImport(rows: List<VaultImportPreparedRow>): Result<WorkspaceImportApplySummary> {
        if (rows.isEmpty()) {
            return Result.failure(IllegalArgumentException("هیچ حساب معتبری برای ورود یافت نشد."))
        }
        return withContext(Dispatchers.IO) {
            val workingExisting = dao.getAllVaultEntriesOnce().associateBy { it.id }.toMutableMap()
            val toWriteById = LinkedHashMap<String, VaultEntryEntity>()
            val now = System.currentTimeMillis()
            var inserted = 0
            var replaced = 0
            var merged = 0
            var skipped = 0
            var mergedCredentialsCount = 0
            var totalCredentialsCount = 0
            var totalUsersCount = 0
            var totalPasswordsCount = 0
            val skippedReasons = mutableListOf<String>()

            fun countDistinctUsers(pairs: List<VaultCredentialPair>): Int {
                if (pairs.isEmpty()) return 0
                return pairs.map { it.username.trim().lowercase(java.util.Locale.ROOT) }.distinct().size
            }

            for ((idx, row) in rows.withIndex()) {
                val incomingIps = row.effectiveIps
                val incomingPairs = row.effectiveCredentialPairs
                val preserveDuplicates = row.preserveDuplicatePasswords
                val primaryUser = incomingPairs.firstOrNull()?.username.orEmpty()
                val existing = row.matchedExistingId?.let { workingExisting[it] }

                if (existing == null) {
                    val (primaryEnc, multiEnc) = VaultEntryCodec.encryptCredentialPairs(
                        incomingPairs,
                        preserveDuplicates = preserveDuplicates
                    ).getOrElse {
                        return@withContext Result.failure(
                            IllegalStateException("خطا در رمزنگاری رمز عبور ردیف ${idx + 1} با Keystore.")
                        )
                    }
                    val entity = VaultEntryEntity(
                        id = "vault_${UUID.randomUUID()}",
                        title = row.title.trim().ifBlank { incomingIps.firstOrNull() ?: primaryUser.ifBlank { "حساب بدون عنوان" } },
                        category = row.category.trim(),
                        host = incomingIps.firstOrNull().orEmpty(),
                        username = incomingPairs.firstOrNull()?.username.orEmpty(),
                        encryptedPassword = primaryEnc,
                        notes = row.notes.trim(),
                        createdAt = now + idx,
                        updatedAt = now + idx,
                        ipsJson = VaultEntryCodec.encodeIps(incomingIps),
                        credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(
                            incomingPairs,
                            preserveDuplicates = preserveDuplicates
                        ),
                        encryptedCredentialsJson = multiEnc
                    )
                    toWriteById[entity.id] = entity
                    workingExisting[entity.id] = entity
                    inserted++
                    totalCredentialsCount += incomingPairs.size
                    mergedCredentialsCount += (incomingPairs.size - 1).coerceAtLeast(0)
                    totalUsersCount += row.deviceEntry?.users?.size ?: countDistinctUsers(incomingPairs)
                    totalPasswordsCount += row.deviceEntry?.users?.sumOf { it.passwords.size }
                        ?: incomingPairs.count { it.password.isNotEmpty() }
                } else {
                    when (row.resolution) {
                        ImportConflictResolution.SKIP -> {
                            skipped++
                            val label = row.title.ifBlank { primaryUser.ifBlank { "ردیف ${idx + 1}" } }
                            skippedReasons.add("«$label»: تکراری با «${existing.title}» (حالت: رد کردن)")
                        }
                        ImportConflictResolution.REPLACE -> {
                            val (primaryEnc, multiEnc) = VaultEntryCodec.encryptCredentialPairs(
                                incomingPairs,
                                preserveDuplicates = preserveDuplicates
                            ).getOrElse {
                                return@withContext Result.failure(
                                    IllegalStateException("خطا در رمزنگاری رمز عبور جایگزین ردیف ${idx + 1} با Keystore.")
                                )
                            }
                            val entity = VaultEntryEntity(
                                id = existing.id,
                                title = row.title.trim().ifBlank { existing.title },
                                category = row.category.trim(),
                                host = incomingIps.firstOrNull().orEmpty(),
                                username = incomingPairs.firstOrNull()?.username.orEmpty(),
                                encryptedPassword = primaryEnc,
                                notes = row.notes.trim(),
                                createdAt = existing.createdAt,
                                updatedAt = now + idx,
                                ipsJson = VaultEntryCodec.encodeIps(incomingIps),
                                credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(
                                    incomingPairs,
                                    preserveDuplicates = preserveDuplicates
                                ),
                                encryptedCredentialsJson = multiEnc,
                                attachmentsJson = existing.attachmentsJson
                            )
                            toWriteById[entity.id] = entity
                            workingExisting[entity.id] = entity
                            replaced++
                            totalCredentialsCount += incomingPairs.size
                            mergedCredentialsCount += (incomingPairs.size - 1).coerceAtLeast(0)
                            totalUsersCount += row.deviceEntry?.users?.size ?: countDistinctUsers(incomingPairs)
                            totalPasswordsCount += row.deviceEntry?.users?.sumOf { it.passwords.size }
                                ?: incomingPairs.count { it.password.isNotEmpty() }
                        }
                        ImportConflictResolution.MERGE -> {
                            val existingPairs = VaultEntryCodec.decryptCredentialPairs(existing).getOrElse {
                                return@withContext Result.failure(
                                    IllegalStateException("خطا در رمزگشایی حساب «${existing.title}» هنگام ادغام.")
                                )
                            }
                            val mergedIps = VaultEntryCodec.normalizeIps(
                                VaultEntryCodec.extractIps(existing) + incomingIps
                            )
                            val mergedPairs = if (preserveDuplicates) {
                                VaultEntryCodec.cleanCredentialPairsPreservingDuplicates(
                                    existingPairs + incomingPairs
                                )
                            } else {
                                VaultEntryCodec.normalizeCredentialPairs(
                                    existingPairs + incomingPairs
                                )
                            }
                            val mergedNotes = VaultEntryCodec.mergeNotes(listOf(existing.notes, row.notes))
                            val (primaryEnc, multiEnc) = VaultEntryCodec.encryptCredentialPairs(
                                mergedPairs,
                                preserveDuplicates = preserveDuplicates
                            ).getOrElse {
                                return@withContext Result.failure(
                                    IllegalStateException("خطا در رمزنگاری حساب ادغام‌شده «${existing.title}» با Keystore.")
                                )
                            }
                            val entity = VaultEntryEntity(
                                id = existing.id,
                                title = existing.title.ifBlank { row.title.trim() },
                                category = existing.category.ifBlank { row.category.trim() },
                                host = mergedIps.firstOrNull().orEmpty(),
                                username = mergedPairs.firstOrNull()?.username.orEmpty(),
                                encryptedPassword = primaryEnc,
                                notes = mergedNotes,
                                createdAt = existing.createdAt,
                                updatedAt = now + idx,
                                ipsJson = VaultEntryCodec.encodeIps(mergedIps),
                                credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(
                                    mergedPairs,
                                    preserveDuplicates = preserveDuplicates
                                ),
                                encryptedCredentialsJson = multiEnc,
                                attachmentsJson = existing.attachmentsJson
                            )
                            toWriteById[entity.id] = entity
                            workingExisting[entity.id] = entity
                            merged++
                            totalCredentialsCount += mergedPairs.size
                            mergedCredentialsCount += (mergedPairs.size - existingPairs.size).coerceAtLeast(0)
                            totalUsersCount += countDistinctUsers(mergedPairs)
                            totalPasswordsCount += mergedPairs.count { it.password.isNotEmpty() }
                        }
                    }
                }
            }

            if (toWriteById.isNotEmpty()) {
                dao.upsertVaultEntries(toWriteById.values.toList())
                preferences.markVaultChangesPending(true)
            }
            Result.success(
                WorkspaceImportApplySummary(
                    insertedCount = inserted,
                    replacedCount = replaced,
                    mergedCount = merged,
                    skippedCount = skipped,
                    mergedCredentialsCount = mergedCredentialsCount,
                    totalCredentialsCount = totalCredentialsCount,
                    skippedReasons = skippedReasons,
                    totalUsersCount = totalUsersCount,
                    totalPasswordsCount = totalPasswordsCount
                )
            )
        }
    }

    suspend fun deleteVaultEntry(entryId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteVaultEntryById(entryId)
            preferences.markVaultChangesPending(true)
        }
    }

    suspend fun deleteVaultEntries(ids: List<String>): Result<Int> {
        val cleanIds = ids.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return Result.success(0)
        return withContext(Dispatchers.IO) {
            runCatching {
                dao.deleteVaultEntriesByIdsChunked(cleanIds)
                preferences.markVaultChangesPending(true)
                cleanIds.size
            }
        }
    }

    suspend fun deleteAllVaultEntries(): Result<Int> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val count = dao.getAllVaultEntriesOnce().size
                dao.deleteAllVaultEntries()
                preferences.markVaultChangesPending(true)
                count
            }
        }
    }

    suspend fun repairBlankVaultIdsIfNeeded() {
        withContext(Dispatchers.IO) {
            val entries = dao.getAllVaultEntriesOnce()
            if (entries.none { it.id.isBlank() }) return@withContext
            val seenIds = mutableSetOf<String>()
            val normalized = entries.map { entry ->
                val resolvedId = if (entry.id.isBlank() || !seenIds.add(entry.id)) {
                    var candidate: String
                    do {
                        candidate = "vault_${UUID.randomUUID()}"
                    } while (!seenIds.add(candidate))
                    candidate
                } else {
                    entry.id
                }
                if (resolvedId == entry.id) entry else entry.copy(id = resolvedId)
            }
            dao.replaceAllVaultEntries(normalized)
        }
    }

    suspend fun mergeVaultEntries(
        sourceIds: List<String>,
        primaryEntryId: String,
        mergedTitle: String,
        mergedCategory: String? = null
    ): Result<String> {
        val cleanIds = sourceIds.filter { it.isNotBlank() }.distinct()
        if (cleanIds.size < 2) {
            return Result.failure(IllegalArgumentException("برای ادغام حداقل ۲ حساب باید انتخاب شده باشد."))
        }
        val cleanTitle = mergedTitle.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("عنوان حساب ادغام‌شده نمی‌تواند خالی باشد."))
        }

        return withContext(Dispatchers.IO) {
            val loadedMap = dao.getAllVaultEntriesOnce()
                .filter { it.id in cleanIds }
                .associateBy { it.id }

            val primaryEntry = loadedMap[primaryEntryId] ?: loadedMap.values.firstOrNull()
            if (primaryEntry == null || loadedMap.size < 2) {
                return@withContext Result.failure(IllegalStateException("موارد انتخاب‌شده برای ادغام در خزانه یافت نشدند."))
            }

            val orderedEntries = buildList {
                add(primaryEntry)
                cleanIds.forEach { id ->
                    if (id != primaryEntry.id) {
                        loadedMap[id]?.let { add(it) }
                    }
                }
            }

            val mergedIps = VaultEntryCodec.normalizeIps(
                orderedEntries.flatMap { VaultEntryCodec.extractIps(it) }
            )

            val collectedPairs = mutableListOf<VaultCredentialPair>()
            for (entry in orderedEntries) {
                val decryptedPairs = VaultEntryCodec.decryptCredentialPairs(entry).getOrElse {
                    return@withContext Result.failure(
                        IllegalStateException("خطا در رمزگشایی اطلاعات یکی از حساب‌ها هنگام ادغام.")
                    )
                }
                collectedPairs += decryptedPairs
            }
            val mergedPairs = VaultEntryCodec.normalizeCredentialPairs(collectedPairs)
            val mergedNotes = VaultEntryCodec.mergeNotes(orderedEntries.map { it.notes })
            val mergedAttachments = orderedEntries
                .flatMap { VaultPhotoAttachmentCodec.extractAttachments(it) }
                .distinctBy { it.id }
            val resolvedCategory = mergedCategory?.trim()
                ?: primaryEntry.category.ifBlank {
                    orderedEntries.firstOrNull { it.category.isNotBlank() }?.category.orEmpty()
                }

            val (primaryEnc, multiEnc) = VaultEntryCodec.encryptCredentialPairs(mergedPairs).getOrElse {
                return@withContext Result.failure(
                    IllegalStateException("خطا در رمزنگاری اطلاعات حساب ادغام‌شده با Keystore.")
                )
            }

            val now = System.currentTimeMillis()
            val mergedEntity = VaultEntryEntity(
                id = primaryEntry.id,
                title = cleanTitle,
                category = resolvedCategory,
                host = mergedIps.firstOrNull().orEmpty(),
                username = mergedPairs.firstOrNull()?.username.orEmpty(),
                encryptedPassword = primaryEnc,
                notes = mergedNotes,
                createdAt = orderedEntries.minOf { it.createdAt },
                updatedAt = now,
                ipsJson = VaultEntryCodec.encodeIps(mergedIps),
                credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(mergedPairs),
                encryptedCredentialsJson = multiEnc,
                attachmentsJson = VaultPhotoAttachmentCodec.encode(mergedAttachments)
            )

            dao.mergeVaultEntriesTransaction(
                mergedEntry = mergedEntity,
                sourceIdsToDelete = orderedEntries.map { it.id }
            )
            preferences.markVaultChangesPending(true)
            Result.success(mergedEntity.id)
        }
    }

    fun decryptEntryPassword(entry: VaultEntryEntity): Result<String> {
        return decryptEntryCredentialPairs(entry).map { pairs ->
            pairs.firstOrNull()?.password.orEmpty()
        }
    }

    fun decryptEntryCredentialPairs(entry: VaultEntryEntity): Result<List<VaultCredentialPair>> {
        return VaultEntryCodec.decryptCredentialPairs(entry)
    }

    suspend fun createVaultPreSyncSnapshot(reasonFa: String): Long? {
        val storage = snapshotStorage ?: return null
        return withContext(Dispatchers.IO) {
            val entries = dao.getAllVaultEntriesOnce()
            val settings = preferences.settingsFlow.first()
            val ts = storage.saveSnapshot(
                entries = entries,
                lastVaultGitHubFileSha = settings.lastVaultGitHubFileSha,
                hasPendingVaultChanges = settings.hasPendingVaultChanges,
                reasonFa = reasonFa
            )
            preferences.recordVaultSnapshot(ts)
            ts
        }
    }

    suspend fun restoreLastVaultSnapshot(): Result<String> {
        val storage = snapshotStorage
            ?: return Result.failure(IllegalStateException("ذخیره‌ساز بکاپ خزانه در دسترس نیست."))
        return withContext(Dispatchers.IO) {
            try {
                val restored = storage.loadSnapshot()
                    ?: return@withContext Result.failure(IllegalStateException("هیچ بکاپ خودکاری برای خزانه یافت نشد."))
                dao.replaceAllVaultEntries(restored.entries)
                val msg = "آخرین بکاپ سالم خزانه بازیابی شد (${restored.entries.size} حساب)."
                preferences.restoreVaultSnapshotState(
                    lastVaultGitHubFileSha = restored.lastVaultGitHubFileSha,
                    hasPendingVaultChanges = restored.hasPendingVaultChanges,
                    message = msg
                )
                Result.success(msg)
            } catch (e: Exception) {
                Result.failure(Exception("خطا در بازیابی بکاپ خزانه: ${sanitizeMessage(e, null)}"))
            }
        }
    }

    suspend fun twoWaySyncWithGitHub(masterPassword: String, customPath: String? = null): VaultSyncResult {
        return vaultSyncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    if (masterPassword.isBlank()) {
                        return@withContext VaultSyncResult.Error("لطفاً رمز اصلی (Master Password) را وارد کنید.")
                    }
                    customPath?.let { preferences.setVaultGitHubFilePath(it) }

                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext VaultSyncResult.Error("نام مخزن GitHub نامعتبر است (فرمت صحیح: owner/repo).")
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.vaultGitHubFilePath.trimStart('/').ifBlank { DEFAULT_VAULT_GITHUB_FILE_PATH }

                    val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                    val token = tokenDecryptor(encryptedToken).trim()
                    tokenForSanitize = token
                    if (token.isEmpty()) {
                        val msg = "توکن دسترسی GitHub (PAT) در تب تنظیمات وارد نشده است."
                        preferences.recordVaultSync(message = msg)
                        return@withContext VaultSyncResult.Error(msg)
                    }
                    val authHeader = "Bearer $token"

                    val remoteResp = gitHubSyncApi.getFileContent(
                        authHeader = authHeader,
                        owner = owner,
                        repo = repo,
                        path = filePath,
                        branch = branch
                    )

                    if (remoteResp.code() == 404) {
                        return@withContext pushVaultInternal(
                            masterPassword = masterPassword,
                            settings = settings,
                            owner = owner,
                            repo = repo,
                            branch = branch,
                            filePath = filePath,
                            authHeader = authHeader,
                            tokenForSanitize = token,
                            knownRemoteSha = null
                        )
                    }

                    if (!remoteResp.isSuccessful) {
                        val errMsg = mapHttpError(remoteResp.code(), owner, repo, branch, filePath, forWrite = false)
                        preferences.recordVaultSync(message = errMsg)
                        return@withContext VaultSyncResult.Error(errMsg)
                    }

                    val remoteBody = remoteResp.body()
                        ?: return@withContext VaultSyncResult.Error("پاسخ مخزن GitHub خالی است.")
                    val remoteSha = remoteBody.sha.trim()

                    // Case 1: Remote SHA unchanged AND no local edits -> Already synced
                    if (remoteSha.isNotBlank() && remoteSha == settings.lastVaultGitHubFileSha && !settings.hasPendingVaultChanges) {
                        val msg = "خزانه محلی و فایل رمزنگاری‌شده گیت‌هاب کاملاً همگام هستند."
                        preferences.recordVaultSync(
                            newFileSha = remoteSha,
                            clearPendingVaultChanges = true,
                            message = msg
                        )
                        return@withContext VaultSyncResult.AlreadySynced(remoteSha, msg)
                    }

                    // Case 2: Remote SHA matches last known SHA AND local edits exist -> Push encrypted payload
                    if (remoteSha.isNotBlank() && remoteSha == settings.lastVaultGitHubFileSha && settings.hasPendingVaultChanges) {
                        return@withContext pushVaultInternal(
                            masterPassword = masterPassword,
                            settings = settings,
                            owner = owner,
                            repo = repo,
                            branch = branch,
                            filePath = filePath,
                            authHeader = authHeader,
                            tokenForSanitize = token,
                            knownRemoteSha = remoteSha
                        )
                    }

                    // Case 3: Remote SHA changed -> Pull & Decrypt safely with Snapshot + Rollback protection
                    val pullResult = applyRemoteVaultContent(
                        encodedContent = remoteBody.content.orEmpty(),
                        remoteSha = remoteSha,
                        masterPassword = masterPassword,
                        mergePendingLocalEdits = settings.hasPendingVaultChanges
                    )

                    when (pullResult) {
                        is VaultSyncResult.Error -> pullResult
                        is VaultSyncResult.Conflict -> pullResult
                        is VaultSyncResult.AlreadySynced -> pullResult
                        is VaultSyncResult.Synced -> {
                            if (settings.hasPendingVaultChanges) {
                                val updatedSettings = preferences.settingsFlow.first()
                                pushVaultInternal(
                                    masterPassword = masterPassword,
                                    settings = updatedSettings,
                                    owner = owner,
                                    repo = repo,
                                    branch = branch,
                                    filePath = filePath,
                                    authHeader = authHeader,
                                    tokenForSanitize = token,
                                    knownRemoteSha = remoteSha,
                                    overrideDirection = "همگام‌سازی دوطرفه (دریافت + ارسال رمزنگاری‌شده)"
                                )
                            } else {
                                pullResult
                            }
                        }
                    }
                } catch (e: Exception) {
                    val errMsg = mapNetworkError(e, tokenForSanitize, masterPassword)
                    preferences.recordVaultSync(message = errMsg)
                    VaultSyncResult.Error(errMsg)
                }
            }
        }
    }

    suspend fun pullVaultFromGitHub(masterPassword: String, customPath: String? = null): VaultSyncResult {
        return vaultSyncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    if (masterPassword.isBlank()) {
                        return@withContext VaultSyncResult.Error("لطفاً رمز اصلی (Master Password) را وارد کنید.")
                    }
                    customPath?.let { preferences.setVaultGitHubFilePath(it) }

                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext VaultSyncResult.Error("نام مخزن GitHub نامعتبر است.")
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.vaultGitHubFilePath.trimStart('/').ifBlank { DEFAULT_VAULT_GITHUB_FILE_PATH }

                    val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                    val token = tokenDecryptor(encryptedToken).trim()
                    tokenForSanitize = token
                    if (token.isEmpty()) {
                        val msg = "توکن دسترسی GitHub (PAT) تنظیم نشده است."
                        preferences.recordVaultSync(message = msg)
                        return@withContext VaultSyncResult.Error(msg)
                    }

                    val resp = gitHubSyncApi.getFileContent(
                        authHeader = "Bearer $token",
                        owner = owner,
                        repo = repo,
                        path = filePath,
                        branch = branch
                    )
                    if (!resp.isSuccessful) {
                        val errMsg = mapHttpError(resp.code(), owner, repo, branch, filePath, forWrite = false)
                        preferences.recordVaultSync(message = errMsg)
                        return@withContext VaultSyncResult.Error(errMsg)
                    }

                    val body = resp.body()
                        ?: return@withContext VaultSyncResult.Error("فایل پاسخ مخزن خالی است.")
                    applyRemoteVaultContent(
                        encodedContent = body.content.orEmpty(),
                        remoteSha = body.sha.trim(),
                        masterPassword = masterPassword,
                        mergePendingLocalEdits = true
                    )
                } catch (e: Exception) {
                    val errMsg = mapNetworkError(e, tokenForSanitize, masterPassword)
                    preferences.recordVaultSync(message = errMsg)
                    VaultSyncResult.Error(errMsg)
                }
            }
        }
    }

    suspend fun pushVaultToGitHub(masterPassword: String, customPath: String? = null): VaultSyncResult {
        return vaultSyncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    if (masterPassword.isBlank()) {
                        return@withContext VaultSyncResult.Error("لطفاً رمز اصلی (Master Password) را وارد کنید.")
                    }
                    customPath?.let { preferences.setVaultGitHubFilePath(it) }

                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext VaultSyncResult.Error("نام مخزن GitHub نامعتبر است.")
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.vaultGitHubFilePath.trimStart('/').ifBlank { DEFAULT_VAULT_GITHUB_FILE_PATH }

                    val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                    val token = tokenDecryptor(encryptedToken).trim()
                    tokenForSanitize = token
                    if (token.isEmpty()) {
                        val msg = "توکن دسترسی GitHub (PAT) تنظیم نشده است."
                        preferences.recordVaultSync(message = msg)
                        return@withContext VaultSyncResult.Error(msg)
                    }
                    val authHeader = "Bearer $token"

                    val existingResp = gitHubSyncApi.getFileContent(
                        authHeader = authHeader,
                        owner = owner,
                        repo = repo,
                        path = filePath,
                        branch = branch
                    )
                    var remoteSha: String? = null
                    if (existingResp.isSuccessful) {
                        remoteSha = existingResp.body()?.sha?.takeIf { it.isNotBlank() }
                        if (
                            remoteSha != null &&
                            settings.lastVaultGitHubFileSha.isNotBlank() &&
                            remoteSha != settings.lastVaultGitHubFileSha
                        ) {
                            val conflictMsg = "تغییر جدیدی در فایل خزانه در GitHub ثبت شده است (تداخل SHA). ابتدا «همگام‌سازی دوطرفه» یا «دریافت» را بزنید."
                            preferences.recordVaultSync(message = conflictMsg)
                            return@withContext VaultSyncResult.Conflict(remoteSha, conflictMsg)
                        }
                    } else if (existingResp.code() != 404) {
                        val errMsg = mapHttpError(existingResp.code(), owner, repo, branch, filePath, forWrite = true)
                        preferences.recordVaultSync(message = errMsg)
                        return@withContext VaultSyncResult.Error(errMsg)
                    }

                    pushVaultInternal(
                        masterPassword = masterPassword,
                        settings = settings,
                        owner = owner,
                        repo = repo,
                        branch = branch,
                        filePath = filePath,
                        authHeader = authHeader,
                        tokenForSanitize = token,
                        knownRemoteSha = remoteSha
                    )
                } catch (e: Exception) {
                    val errMsg = mapNetworkError(e, tokenForSanitize, masterPassword)
                    preferences.recordVaultSync(message = errMsg)
                    VaultSyncResult.Error(errMsg)
                }
            }
        }
    }

    private suspend fun applyRemoteVaultContent(
        encodedContent: String,
        remoteSha: String,
        masterPassword: String,
        mergePendingLocalEdits: Boolean
    ): VaultSyncResult {
        // Save local Keystore-encrypted Snapshot before modifying Room DB
        createVaultPreSyncSnapshot("بکاپ خودکار پیش از دریافت خزانه از GitHub")

        val cleanBase64 = encodedContent.replace("\n", "").replace("\r", "").trim()
        if (cleanBase64.isEmpty()) {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error("محتوای فایل رمزنگاری‌شده خزانه در GitHub خالی است.", rolledBack)
        }

        val envelope = runCatching {
            val envelopeJson = String(Base64.decode(cleanBase64, Base64.DEFAULT), Charsets.UTF_8)
            moshi.adapter(VaultEncryptedEnvelopeDto::class.java).fromJson(envelopeJson)
        }.getOrElse {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error("ساختار JSON رمزنگاری‌شده خزانه نامعتبر است؛ وضعیت قبلی حفظ شد.", rolledBack)
        } ?: run {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error("قالب فایل خزانه در GitHub معتبر نیست.", rolledBack)
        }

        val plainPayloadJson = VaultCrypto.decryptPayloadWithMasterPassword(envelope, masterPassword).getOrElse { err ->
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error(
                messageFa = err.localizedMessage ?: "رمزگشایی فایل خزانه ناموفق بود.",
                rolledBack = rolledBack
            )
        }

        val plainPayload = runCatching {
            moshi.adapter(VaultSyncPlainPayloadDto::class.java).fromJson(plainPayloadJson)
        }.getOrElse {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error("محتوای JSON پس از رمزگشایی معتبر نیست؛ بازیابی خودکار انجام شد.", rolledBack)
        } ?: run {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error("ساختار داده‌های خزانه معتبر نیست.", rolledBack)
        }

        if (plainPayload.entries.any { it.id.isBlank() || it.title.isBlank() }) {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            return VaultSyncResult.Error("برخی ردیف‌های خزانه فاقد شناسه یا عنوان معتبر هستند.", rolledBack)
        }

        return try {
            val existingById = dao.getAllVaultEntriesOnce().associateBy { it.id }
            val merged = LinkedHashMap<String, VaultEntryEntity>()

            if (mergePendingLocalEdits) {
                existingById.values.forEach { local -> merged[local.id] = local }
            }

            for (dto in plainPayload.entries) {
                val existingLocal = existingById[dto.id]
                if (mergePendingLocalEdits && existingLocal != null && existingLocal.updatedAt > dto.updatedAt) {
                    merged[dto.id] = existingLocal
                } else {
                    val resolvedIps = VaultEntryCodec.normalizeIps(
                        dto.ips.ifEmpty { listOfNotNull(dto.host.trim().takeIf { it.isNotEmpty() }) }
                    )
                    val resolvedPairs = VaultEntryCodec.normalizeCredentialPairs(
                        if (dto.credentialPairs.isNotEmpty()) {
                            dto.credentialPairs.map { VaultCredentialPair(it.username, it.password) }
                        } else if (dto.username.trim().isNotEmpty() || dto.password.isNotEmpty()) {
                            listOf(VaultCredentialPair(dto.username.trim(), dto.password))
                        } else {
                            emptyList()
                        }
                    )
                    val (localEncrypted, localMultiEncrypted) = VaultEntryCodec.encryptCredentialPairs(resolvedPairs).getOrElse {
                        throw IllegalStateException("خطا در رمزنگاری محلی با Keystore")
                    }
                    val now = System.currentTimeMillis()
                    merged[dto.id] = VaultEntryEntity(
                        id = dto.id,
                        title = dto.title.trim(),
                        category = dto.category.trim(),
                        host = resolvedIps.firstOrNull().orEmpty(),
                        username = resolvedPairs.firstOrNull()?.username.orEmpty(),
                        encryptedPassword = localEncrypted,
                        notes = dto.notes.trim(),
                        createdAt = dto.createdAt.takeIf { it > 0L } ?: now,
                        updatedAt = dto.updatedAt.takeIf { it > 0L } ?: now,
                        ipsJson = VaultEntryCodec.encodeIps(resolvedIps),
                        credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(resolvedPairs),
                        encryptedCredentialsJson = localMultiEncrypted
                    )
                }
            }

            val finalEntries = merged.values.toList()
            dao.replaceAllVaultEntries(finalEntries)

            val msg = "خزانه با موفقیت از GitHub رمزگشایی و همگام‌سازی شد (${finalEntries.size} حساب)."
            preferences.recordVaultSync(
                newFileSha = remoteSha,
                clearPendingVaultChanges = !mergePendingLocalEdits,
                message = msg
            )
            VaultSyncResult.Synced(
                directionFa = "دریافت و رمزگشایی از GitHub",
                sha = remoteSha,
                entriesCount = finalEntries.size,
                messageFa = msg
            )
        } catch (e: Exception) {
            val rolledBack = restoreLastVaultSnapshot().isSuccess
            VaultSyncResult.Error(
                messageFa = "خطا در ذخیره حساب‌های دریافتی و بازگشت خودکار به بکاپ: ${sanitizeMessage(e, masterPassword)}",
                rolledBack = rolledBack
            )
        }
    }

    private suspend fun pushVaultInternal(
        masterPassword: String,
        settings: AppSettings,
        owner: String,
        repo: String,
        branch: String,
        filePath: String,
        authHeader: String,
        tokenForSanitize: String,
        knownRemoteSha: String?,
        overrideDirection: String? = null
    ): VaultSyncResult {
        createVaultPreSyncSnapshot("بکاپ خودکار پیش از ارسال خزانه به GitHub")
        val entries = dao.getAllVaultEntriesOnce()

        val dtoEntries = entries.map { entry ->
            val pairs = VaultEntryCodec.decryptCredentialPairs(entry).getOrElse {
                return VaultSyncResult.Error("خطا در رمزگشایی محلی حساب «${entry.title}» پیش از ارسال.")
            }
            val ips = VaultEntryCodec.extractIps(entry)
            VaultSyncEntryDto(
                id = entry.id,
                title = entry.title,
                category = entry.category,
                host = ips.firstOrNull() ?: entry.host,
                username = pairs.firstOrNull()?.username ?: entry.username,
                password = pairs.firstOrNull()?.password.orEmpty(),
                notes = entry.notes,
                createdAt = entry.createdAt,
                updatedAt = entry.updatedAt,
                ips = ips,
                credentialPairs = pairs.map {
                    VaultSyncCredentialPairDto(username = it.username, password = it.password)
                }
            )
        }

        val plainPayload = VaultSyncPlainPayloadDto(
            schemaVersion = 1,
            updatedAt = System.currentTimeMillis(),
            entries = dtoEntries
        )
        val plainJson = moshi.adapter(VaultSyncPlainPayloadDto::class.java).toJson(plainPayload)
        val envelope = VaultCrypto.encryptPayloadWithMasterPassword(plainJson, masterPassword).getOrElse { err ->
            return VaultSyncResult.Error(err.localizedMessage ?: "خطا در رمزنگاری فایل خزانه با رمز اصلی.")
        }

        val envelopeJson = moshi.adapter(VaultEncryptedEnvelopeDto::class.java).indent("  ").toJson(envelope)
        val base64Content = Base64.encodeToString(envelopeJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        val putResp = gitHubSyncApi.putFileContent(
            authHeader = authHeader,
            owner = owner,
            repo = repo,
            path = filePath,
            body = GitHubPutContentRequestDto(
                message = "Sync encrypted credential vault ($filePath)",
                content = base64Content,
                branch = branch,
                sha = knownRemoteSha
            )
        )

        return if (putResp.isSuccessful) {
            val newSha = putResp.body()?.content?.sha?.takeIf { it.isNotBlank() } ?: knownRemoteSha.orEmpty()
            val msg = "خزانه با رمزنگاری کامل به GitHub ارسال شد (${entries.size} حساب)."
            preferences.recordVaultSync(
                newFileSha = newSha,
                clearPendingVaultChanges = true,
                message = msg
            )
            VaultSyncResult.Synced(
                directionFa = overrideDirection ?: "ارسال رمزنگاری‌شده به GitHub",
                sha = newSha,
                entriesCount = entries.size,
                messageFa = msg
            )
        } else if (putResp.code() == 409) {
            val conflictMsg = "تداخل نسخه (HTTP 409) در فایل خزانه رخ داد. ابتدا دریافت و ادغام کنید."
            preferences.recordVaultSync(message = conflictMsg)
            VaultSyncResult.Conflict(knownRemoteSha.orEmpty(), conflictMsg)
        } else {
            val errMsg = mapHttpError(putResp.code(), owner, repo, branch, filePath, forWrite = true)
            preferences.recordVaultSync(message = errMsg)
            VaultSyncResult.Error(sanitizeMessageText(errMsg, tokenForSanitize, masterPassword))
        }
    }

    private fun parseRepoParts(githubRepo: String): Pair<String, String>? {
        val parts = githubRepo.trim('/').split('/')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        return parts[0] to parts[1]
    }

    private fun mapHttpError(
        code: Int,
        owner: String,
        repo: String,
        branch: String,
        filePath: String,
        forWrite: Boolean
    ): String {
        return when (code) {
            401 -> "احراز هویت GitHub ناموفق بود (401). توکن PAT نامعتبر یا منقضی است."
            403 -> if (forWrite) {
                "دسترسی نوشتن در مخزن «$owner/$repo» رد شد (403). مجوز Contents: Read & Write را بررسی کنید."
            } else {
                "دسترسی خواندن از مخزن «$owner/$repo» رد شد (403)."
            }
            404 -> "مسیر «$filePath» در مخزن «$owner/$repo» (شاخه $branch) یافت نشد (404)."
            409 -> "تداخل SHA (کد 409) در مخزن رخ داد؛ لطفاً ابتدا دریافت و همگام‌سازی انجام دهید."
            422 -> "پارامترهای مخزن یا مسیر فایل نامعتبر است (422)."
            else -> "خطای سرور GitHub (کد $code). اطلاعات محلی خزانه بدون تغییر باقی ماند."
        }
    }

    private fun mapNetworkError(e: Exception, token: String?, masterPassword: String?): String {
        return when (e) {
            is JsonDataException, is JsonEncodingException ->
                "ساختار فایل JSON خزانه معتبر نیست."
            is UnknownHostException, is ConnectException ->
                "اتصال به اینترنت یا سرور GitHub برقرار نیست. دسترسی آفلاین به خزانه برقرار است."
            is SocketTimeoutException ->
                "پاسخ سرور GitHub با تاخیر مواجه شد (Timeout)."
            is SSLException ->
                "خطا در برقراری ارتباط امن SSL با GitHub."
            is IOException ->
                "خطای شبکه هنگام ارتباط با GitHub."
            else ->
                "خطا در همگام‌سازی خزانه: ${sanitizeMessage(e, token, masterPassword)}"
        }
    }

    private fun sanitizeMessage(t: Throwable, token: String?, masterPassword: String? = null): String {
        val raw = t.localizedMessage ?: t.message ?: "خطای نامشخص"
        return sanitizeMessageText(raw, token, masterPassword)
    }

    private fun sanitizeMessageText(raw: String, token: String?, masterPassword: String?): String {
        var msg = raw
        if (!token.isNullOrBlank()) msg = msg.replace(token, "***")
        if (!masterPassword.isNullOrBlank()) msg = msg.replace(masterPassword, "***")
        msg = msg.replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer ***")
        msg = msg.replace(Regex("github_pat_[A-Za-z0-9_]+"), "github_pat_***")
        msg = msg.replace(Regex("gh[pousr]_[A-Za-z0-9_]+"), "gh_***")
        return msg.take(180)
    }
}
