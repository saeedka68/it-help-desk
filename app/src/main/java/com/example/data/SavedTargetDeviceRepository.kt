package com.example.data

import com.example.data.local.CommandDao
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.SavedTargetDeviceEntity
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Safe non-secret projection of a Password Manager entry for device linking in IP Tools.
 * Strictly excludes usernames, encrypted passwords, and credential payloads.
 */
data class VaultDeviceLinkOption(
    val id: String,
    val title: String,
    val category: String,
    val ips: List<String>
)

enum class VaultLinkStatus {
    NONE,
    ACTIVE,
    HOST_DIFFERS,
    MISSING_ENTRY
}

data class SavedTargetDeviceDisplay(
    val device: SavedTargetDeviceEntity,
    val effectiveHostOrIp: String,
    val linkedVaultTitle: String,
    val linkedVaultCategory: String,
    val linkedVaultIps: List<String>,
    val linkStatus: VaultLinkStatus
)

class SavedTargetDeviceRepository(private val dao: CommandDao) {

    val savedDevicesFlow: Flow<List<SavedTargetDeviceEntity>> =
        dao.observeAllSavedTargetDevices()

    val vaultEntriesFlow: Flow<List<VaultEntryEntity>> =
        dao.observeAllVaultEntries()

    suspend fun saveDevice(
        existingId: String?,
        name: String,
        hostOrIp: String,
        note: String,
        linkedVaultEntryId: String?,
        linkedVaultTitleSnapshot: String,
        nowMillis: Long = System.currentTimeMillis()
    ): SavedTargetDeviceEntity {
        val cleanId = existingId?.trim()?.takeIf { it.isNotEmpty() }
            ?: "ip_dev_${UUID.randomUUID()}"
        val existing = existingId?.let { dao.getSavedTargetDeviceById(it) }
        val cleanVaultId = linkedVaultEntryId?.trim()?.takeIf { it.isNotEmpty() }
        val liveVaultTitle = if (cleanVaultId != null) {
            dao.getVaultEntryById(cleanVaultId)?.title?.trim()?.takeIf { it.isNotEmpty() }
                ?: linkedVaultTitleSnapshot.trim()
        } else {
            ""
        }

        val entity = SavedTargetDeviceEntity(
            id = cleanId,
            name = name.trim(),
            hostOrIp = extractCleanHostCandidate(hostOrIp),
            note = note.trim(),
            linkedVaultEntryId = cleanVaultId,
            linkedVaultTitleSnapshot = liveVaultTitle,
            createdAt = existing?.createdAt ?: nowMillis,
            updatedAt = nowMillis
        )
        dao.upsertSavedTargetDevice(entity)
        return entity
    }

    suspend fun syncHostFromLinkedVault(
        deviceId: String,
        preferredIp: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SavedTargetDeviceEntity? {
        val device = dao.getSavedTargetDeviceById(deviceId) ?: return null
        val vaultId = device.linkedVaultEntryId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val vaultEntry = dao.getVaultEntryById(vaultId) ?: return null
        val availableIps = VaultEntryCodec.extractIps(vaultEntry)
            .map(::extractCleanHostCandidate)
            .filter { it.isNotEmpty() }
        val chosen = preferredIp?.let(::extractCleanHostCandidate)?.takeIf { it.isNotEmpty() }
            ?: availableIps.firstOrNull()
            ?: return null

        val updated = device.copy(
            hostOrIp = chosen,
            linkedVaultTitleSnapshot = vaultEntry.title.trim(),
            updatedAt = nowMillis
        )
        dao.upsertSavedTargetDevice(updated)
        return updated
    }

    suspend fun deleteDevice(deviceId: String) {
        dao.deleteSavedTargetDeviceById(deviceId)
    }

    suspend fun bulkImportFromVaultOptions(
        selectedOptions: List<VaultDeviceLinkOption>,
        nowMillis: Long = System.currentTimeMillis()
    ): BulkImportVaultDevicesResult {
        if (selectedOptions.isEmpty()) {
            return BulkImportVaultDevicesResult()
        }
        val existingDevices = dao.getAllSavedTargetDevicesOnce()
        val result = planBulkImportFromVault(
            selectedOptions = selectedOptions,
            existingDevices = existingDevices,
            nowMillis = nowMillis
        )
        if (result.entitiesToUpsert.isNotEmpty()) {
            dao.upsertSavedTargetDevices(result.entitiesToUpsert)
        }
        return result
    }

    companion object {
        fun planBulkImportFromVault(
            selectedOptions: List<VaultDeviceLinkOption>,
            existingDevices: List<SavedTargetDeviceEntity>,
            nowMillis: Long = System.currentTimeMillis()
        ): BulkImportVaultDevicesResult {
            if (selectedOptions.isEmpty()) {
                return BulkImportVaultDevicesResult()
            }

            val existingByVaultId = mutableMapOf<String, SavedTargetDeviceEntity>()
            val existingByNormalizedHost = mutableMapOf<String, SavedTargetDeviceEntity>()

            existingDevices.forEach { dev ->
                dev.linkedVaultEntryId?.trim()?.takeIf { it.isNotEmpty() }?.let { vaultId ->
                    existingByVaultId.putIfAbsent(vaultId, dev)
                }
                val hostKey = VaultEntryCodec.normalizeHostOrIpForMatch(dev.hostOrIp)
                if (hostKey.isNotEmpty()) {
                    existingByNormalizedHost.putIfAbsent(hostKey, dev)
                }
            }

            val toUpsert = mutableListOf<SavedTargetDeviceEntity>()
            val addedDevices = mutableListOf<SavedTargetDeviceEntity>()
            var addedCount = 0
            var mergedCount = 0
            var skippedDuplicateCount = 0
            var skippedNoHostCount = 0

            selectedOptions.forEachIndexed { index, option ->
                val cleanId = option.id.trim()
                val cleanTitle = option.title.trim()
                if (cleanId.isEmpty() || cleanTitle.isEmpty()) {
                    skippedNoHostCount++
                    return@forEachIndexed
                }

                // Skip if this Password Manager entry is already linked to a saved device.
                if (existingByVaultId.containsKey(cleanId)) {
                    skippedDuplicateCount++
                    return@forEachIndexed
                }

                val cleanHost = option.ips
                    .asSequence()
                    .map(::extractCleanHostCandidate)
                    .firstOrNull { candidate ->
                        candidate.isNotEmpty() && com.example.data.network.IpToolsEngine.isValidHostOrIp(candidate)
                    }
                    .orEmpty()

                if (cleanHost.isEmpty()) {
                    skippedNoHostCount++
                    return@forEachIndexed
                }

                val hostKey = VaultEntryCodec.normalizeHostOrIpForMatch(cleanHost)
                val existingHostMatch = if (hostKey.isNotEmpty()) existingByNormalizedHost[hostKey] else null

                if (existingHostMatch != null) {
                    val existingLinkedVault = existingHostMatch.linkedVaultEntryId?.trim().orEmpty()
                    if (existingLinkedVault.isEmpty()) {
                        // Safe merge: attach the Password Manager link to an existing unlinked device with the same host/IP.
                        val merged = existingHostMatch.copy(
                            linkedVaultEntryId = cleanId,
                            linkedVaultTitleSnapshot = cleanTitle,
                            note = existingHostMatch.note.ifBlank { option.category.trim() },
                            updatedAt = nowMillis + index
                        )
                        toUpsert.add(merged)
                        existingByVaultId[cleanId] = merged
                        if (hostKey.isNotEmpty()) {
                            existingByNormalizedHost[hostKey] = merged
                        }
                        mergedCount++
                    } else {
                        skippedDuplicateCount++
                    }
                    return@forEachIndexed
                }

                val created = SavedTargetDeviceEntity(
                    id = "ip_dev_${UUID.randomUUID()}",
                    name = cleanTitle,
                    hostOrIp = cleanHost,
                    note = option.category.trim(),
                    linkedVaultEntryId = cleanId,
                    linkedVaultTitleSnapshot = cleanTitle,
                    createdAt = nowMillis + index,
                    updatedAt = nowMillis + index
                )
                toUpsert.add(created)
                addedDevices.add(created)
                existingByVaultId[cleanId] = created
                if (hostKey.isNotEmpty()) {
                    existingByNormalizedHost[hostKey] = created
                }
                addedCount++
            }

            return BulkImportVaultDevicesResult(
                addedCount = addedCount,
                mergedCount = mergedCount,
                skippedDuplicateCount = skippedDuplicateCount,
                skippedNoHostCount = skippedNoHostCount,
                addedDevices = addedDevices,
                entitiesToUpsert = toUpsert
            )
        }

        fun extractCleanHostCandidate(raw: String): String {
            var value = PersianCalendarUtils.toAsciiDigits(raw)
                .replace("\u200C", "")
                .replace("\u200D", "")
                .replace("\u200E", "")
                .replace("\u200F", "")
                .replace("\uFEFF", "")
                .trim()
            if (value.isEmpty()) return ""

            val schemePrefixes = listOf(
                "https://", "http://", "ssh://", "rdp://",
                "sftp://", "ftp://", "tcp://", "udp://"
            )
            for (prefix in schemePrefixes) {
                if (value.startsWith(prefix, ignoreCase = true)) {
                    value = value.substring(prefix.length)
                    break
                }
            }
            val slashIdx = value.indexOf('/')
            if (slashIdx >= 0) {
                value = value.substring(0, slashIdx)
            }
            val atIdx = value.lastIndexOf('@')
            if (atIdx >= 0 && atIdx < value.lastIndex) {
                value = value.substring(atIdx + 1)
            }
            if (value.startsWith("[") && value.contains("]")) {
                val closeIdx = value.indexOf(']')
                if (closeIdx > 1) {
                    value = value.substring(1, closeIdx)
                }
            } else {
                // Strip single :port suffix on IPv4/hostnames while keeping IPv6 intact
                val colonCount = value.count { it == ':' }
                if (colonCount == 1) {
                    val colonIdx = value.indexOf(':')
                    val portPart = value.substring(colonIdx + 1)
                    if (portPart.all { it.isDigit() }) {
                        value = value.substring(0, colonIdx)
                    }
                }
            }
            return value.trim()
        }

        fun toSafeVaultOptions(entries: List<VaultEntryEntity>): List<VaultDeviceLinkOption> {
            return entries
                .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                .map { entry ->
                    VaultDeviceLinkOption(
                        id = entry.id,
                        title = entry.title.trim(),
                        category = entry.category.trim(),
                        ips = VaultEntryCodec.extractIps(entry)
                            .map(::extractCleanHostCandidate)
                            .filter { it.isNotEmpty() }
                            .distinct()
                    )
                }
        }

        fun resolveDisplays(
            devices: List<SavedTargetDeviceEntity>,
            vaultOptions: List<VaultDeviceLinkOption>
        ): List<SavedTargetDeviceDisplay> {
            val vaultById = vaultOptions.associateBy { it.id }
            return devices.map { device ->
                val linkedId = device.linkedVaultEntryId?.trim()?.takeIf { it.isNotEmpty() }
                if (linkedId == null) {
                    SavedTargetDeviceDisplay(
                        device = device,
                        effectiveHostOrIp = device.hostOrIp.trim(),
                        linkedVaultTitle = "",
                        linkedVaultCategory = "",
                        linkedVaultIps = emptyList(),
                        linkStatus = VaultLinkStatus.NONE
                    )
                } else {
                    val linkedOption = vaultById[linkedId]
                    if (linkedOption == null) {
                        SavedTargetDeviceDisplay(
                            device = device,
                            effectiveHostOrIp = device.hostOrIp.trim(),
                            linkedVaultTitle = device.linkedVaultTitleSnapshot.trim(),
                            linkedVaultCategory = "",
                            linkedVaultIps = emptyList(),
                            linkStatus = VaultLinkStatus.MISSING_ENTRY
                        )
                    } else {
                        val storedHostNorm = VaultEntryCodec.normalizeHostOrIpForMatch(device.hostOrIp)
                        val vaultIpNorms = linkedOption.ips.map(VaultEntryCodec::normalizeHostOrIpForMatch)
                        val effectiveHost = device.hostOrIp.trim()
                            .ifBlank { linkedOption.ips.firstOrNull().orEmpty() }
                        val status = if (
                            linkedOption.ips.isNotEmpty() &&
                            storedHostNorm.isNotEmpty() &&
                            storedHostNorm !in vaultIpNorms
                        ) {
                            VaultLinkStatus.HOST_DIFFERS
                        } else {
                            VaultLinkStatus.ACTIVE
                        }
                        SavedTargetDeviceDisplay(
                            device = device,
                            effectiveHostOrIp = effectiveHost,
                            linkedVaultTitle = linkedOption.title,
                            linkedVaultCategory = linkedOption.category,
                            linkedVaultIps = linkedOption.ips,
                            linkStatus = status
                        )
                    }
                }
            }
        }
    }
}

data class BulkImportVaultDevicesResult(
    val addedCount: Int = 0,
    val mergedCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val skippedNoHostCount: Int = 0,
    val addedDevices: List<SavedTargetDeviceEntity> = emptyList(),
    val entitiesToUpsert: List<SavedTargetDeviceEntity> = emptyList()
) {
    val summaryFa: String
        get() = buildString {
            val parts = mutableListOf<String>()
            if (addedCount > 0) parts.add("${PersianCalendarUtils.toPersianDigits(addedCount.toString())} دستگاه افزوده شد")
            if (mergedCount > 0) parts.add("${PersianCalendarUtils.toPersianDigits(mergedCount.toString())} مورد ادغام (اتصال لینک) شد")
            if (skippedDuplicateCount > 0) parts.add("${PersianCalendarUtils.toPersianDigits(skippedDuplicateCount.toString())} تکراری رد شد")
            if (skippedNoHostCount > 0) parts.add("${PersianCalendarUtils.toPersianDigits(skippedNoHostCount.toString())} مورد بدون IP/Host معتبر رد شد")
            if (parts.isEmpty()) {
                append("هیچ دستگاه جدیدی برای افزودن انتخاب نشده بود.")
            } else {
                append(parts.joinToString(" • "))
                append(".")
            }
        }
}
