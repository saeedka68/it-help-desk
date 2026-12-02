package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AppDatabase
import com.example.data.local.ExchangeDomain
import com.example.data.local.ExchangeFileFormat
import com.example.data.local.ImportConflictResolution
import com.example.data.local.ImportDuplicatePreviewItem
import com.example.data.local.StagedChecklistsImport
import com.example.data.local.StagedCommandsImport
import com.example.data.local.StagedContactsImport
import com.example.data.local.StagedNotesImport
import com.example.data.local.VaultEntryCodec
import com.example.data.local.WorkspaceCsvJsonExchange
import com.example.data.local.WorkspaceImportApplySummary
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface StagedExchangePayload {
    val domain: ExchangeDomain
    val itemCount: Int
    val duplicates: List<ImportDuplicatePreviewItem>

    data class Commands(val data: StagedCommandsImport) : StagedExchangePayload {
        override val domain = ExchangeDomain.COMMANDS
        override val itemCount: Int get() = data.commands.size
        override val duplicates: List<ImportDuplicatePreviewItem> get() = data.duplicates
    }

    data class Notes(val data: StagedNotesImport) : StagedExchangePayload {
        override val domain = ExchangeDomain.NOTES
        override val itemCount: Int get() = data.notes.size
        override val duplicates: List<ImportDuplicatePreviewItem> get() = data.duplicates
    }

    data class Contacts(val data: StagedContactsImport) : StagedExchangePayload {
        override val domain = ExchangeDomain.CONTACTS
        override val itemCount: Int get() = data.contacts.size
        override val duplicates: List<ImportDuplicatePreviewItem> get() = data.duplicates
    }

    data class Checklists(val data: StagedChecklistsImport) : StagedExchangePayload {
        override val domain = ExchangeDomain.CHECKLISTS
        override val itemCount: Int get() = data.items.size
        override val duplicates: List<ImportDuplicatePreviewItem> get() = data.duplicates
    }
}

@Composable
fun WorkspaceCsvJsonDialog(
    onDismiss: () -> Unit,
    onSetAwaitingExternalPicker: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloudTokens = LocalCloudTokens.current

    var selectedDomain by rememberSaveable { mutableStateOf(ExchangeDomain.COMMANDS) }
    var selectedFormat by rememberSaveable { mutableStateOf(ExchangeFileFormat.CSV) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var stagedPayload by remember { mutableStateOf<StagedExchangePayload?>(null) }
    var resolutionByKey by remember { mutableStateOf<Map<String, ImportConflictResolution>>(emptyMap()) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        onSetAwaitingExternalPicker(false)
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            errorMessage = null
            statusMessage = null
            val res = exportDomainToUri(context, uri, selectedDomain, selectedFormat)
            isBusy = false
            res.onSuccess { msg ->
                statusMessage = msg
                onShowMessage(msg)
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: "خطا در ذخیره فایل خروجی."
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        onSetAwaitingExternalPicker(false)
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            errorMessage = null
            statusMessage = null
            val res = stageDomainFromUri(context, uri, selectedDomain, selectedFormat)
            isBusy = false
            res.onSuccess { payload ->
                stagedPayload = payload
                resolutionByKey = payload.duplicates.associate { it.key to it.resolution }
                if (payload.duplicates.isEmpty()) {
                    statusMessage = "${VaultEntryCodec.toPersianDigits(payload.itemCount)} مورد بدون تداخل برای درون‌ریزی آماده است."
                }
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: "خطا در خواندن یا پردازش فایل انتخابی."
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 22.dp)
                .testTag("workspace_csv_json_dialog"),
            cornerRadius = 28.dp,
            elevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TableView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "ورود و خروجی CSV / JSON",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        enabled = !isBusy,
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("workspace_csv_json_close_btn")
                    ) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                    }
                }

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "۱. انتخاب بخش داده‌ها:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExchangeDomain.entries.forEach { domain ->
                            FilterChip(
                                selected = selectedDomain == domain,
                                onClick = {
                                    selectedDomain = domain
                                    stagedPayload = null
                                    errorMessage = null
                                    statusMessage = null
                                },
                                label = { Text(domain.labelFa, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("exchange_domain_${domain.name}")
                            )
                        }
                    }

                    Text(
                        text = "۲. انتخاب فرمت فایل:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExchangeFileFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = {
                                    selectedFormat = fmt
                                    stagedPayload = null
                                    errorMessage = null
                                },
                                label = { Text(fmt.labelFa, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("exchange_format_${fmt.name}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudPillButton(
                            text = "خروجی (ذخیره فایل)",
                            icon = Icons.Rounded.Download,
                            enabled = !isBusy,
                            isCompact = true,
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                val prefix = selectedDomain.name.lowercase(Locale.US)
                                onSetAwaitingExternalPicker(true)
                                createDocumentLauncher.launch("it_toolkit_${prefix}_$stamp.${selectedFormat.extension}")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exchange_export_btn")
                        )

                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                onSetAwaitingExternalPicker(true)
                                openDocumentLauncher.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/json",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("exchange_import_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ورود (انتخاب فایل)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    val activePayload = stagedPayload
                    if (activePayload != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exchange_staged_summary")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "آماده درون‌ریزی به «${activePayload.domain.labelFa}»: ${VaultEntryCodec.toPersianDigits(activePayload.itemCount)} مورد",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (activePayload.duplicates.isNotEmpty()) {
                                    val warningTone = cloudTokens.contractSpectrum.warning
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = warningTone.containerColor,
                                        border = BorderStroke(0.8.dp, warningTone.borderColor),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("exchange_duplicates_panel")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Warning,
                                                    contentDescription = null,
                                                    tint = warningTone.indicatorColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "${VaultEntryCodec.toPersianDigits(activePayload.duplicates.size)} مورد تکراری شناسایی شد",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = warningTone.contentColor
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        resolutionByKey = activePayload.duplicates.associate {
                                                            it.key to ImportConflictResolution.SKIP
                                                        }
                                                    }
                                                ) { Text("رد کردن همه", style = MaterialTheme.typography.labelSmall) }
                                                OutlinedButton(
                                                    onClick = {
                                                        resolutionByKey = activePayload.duplicates.associate {
                                                            it.key to ImportConflictResolution.REPLACE
                                                        }
                                                    }
                                                ) { Text("جایگزینی همه", style = MaterialTheme.typography.labelSmall) }
                                                OutlinedButton(
                                                    onClick = {
                                                        resolutionByKey = activePayload.duplicates.associate {
                                                            it.key to ImportConflictResolution.MERGE
                                                        }
                                                    }
                                                ) { Text("ادغام همه", style = MaterialTheme.typography.labelSmall) }
                                            }
                                        }
                                    }

                                    activePayload.duplicates.forEach { dup ->
                                        val selectedRes = resolutionByKey[dup.key] ?: dup.resolution
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "ورودی: ${dup.incomingTitle}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "مورد موجود: ${dup.existingTitle} (${dup.reasonFa})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    ImportConflictResolution.entries.forEach { opt ->
                                                        FilterChip(
                                                            selected = selectedRes == opt,
                                                            onClick = {
                                                                resolutionByKey = resolutionByKey + (dup.key to opt)
                                                            },
                                                            label = {
                                                                Text(opt.labelFa, style = MaterialTheme.typography.labelSmall)
                                                            },
                                                            leadingIcon = if (selectedRes == opt) {
                                                                {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.CheckCircle,
                                                                        contentDescription = null,
                                                                        modifier = Modifier.size(14.dp)
                                                                    )
                                                                }
                                                            } else null,
                                                            modifier = Modifier.testTag("exchange_dup_${dup.key}_${opt.name}")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                CloudPillButton(
                                    text = "تایید و اعمال نهایی در برنامه",
                                    icon = Icons.Rounded.CheckCircle,
                                    enabled = !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            errorMessage = null
                                            val applyRes = applyStagedPayload(context, activePayload, resolutionByKey)
                                            isBusy = false
                                            applyRes.onSuccess { summary ->
                                                stagedPayload = null
                                                statusMessage = summary.summaryFa
                                                onShowMessage(summary.summaryFa)
                                            }.onFailure { err ->
                                                errorMessage = err.localizedMessage ?: "خطا در ذخیره داده‌های واردشده."
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("exchange_apply_import_btn")
                                )
                            }
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(enabled = !isBusy, onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }
        }
    }
}

private suspend fun exportDomainToUri(
    context: Context,
    uri: Uri,
    domain: ExchangeDomain,
    format: ExchangeFileFormat
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val dao = AppDatabase.getInstance(context).commandDao()
        val payloadText = when (domain) {
            ExchangeDomain.COMMANDS -> {
                val cats = dao.getAllCategoriesOnce()
                val cmds = dao.getAllCommandsOnce()
                if (format == ExchangeFileFormat.CSV) {
                    WorkspaceCsvJsonExchange.exportCommandsCsv(cats, cmds)
                } else {
                    WorkspaceCsvJsonExchange.exportCommandsJson(cats, cmds)
                }
            }
            ExchangeDomain.NOTES -> {
                val notes = dao.getAllNotesOnce()
                if (format == ExchangeFileFormat.CSV) {
                    WorkspaceCsvJsonExchange.exportNotesCsv(notes)
                } else {
                    WorkspaceCsvJsonExchange.exportNotesJson(notes)
                }
            }
            ExchangeDomain.CONTACTS -> {
                val contacts = dao.getAllDirectoryContactsOnce()
                if (format == ExchangeFileFormat.CSV) {
                    WorkspaceCsvJsonExchange.exportContactsCsv(contacts)
                } else {
                    WorkspaceCsvJsonExchange.exportContactsJson(contacts)
                }
            }
            ExchangeDomain.CHECKLISTS -> {
                val checklists = dao.getAllChecklistsOnce()
                val steps = dao.getAllChecklistStepsOnce()
                if (format == ExchangeFileFormat.CSV) {
                    WorkspaceCsvJsonExchange.exportChecklistsCsv(checklists, steps)
                } else {
                    WorkspaceCsvJsonExchange.exportChecklistsJson(checklists, steps)
                }
            }
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(payloadText.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("امکان ذخیره فایل در مسیر انتخاب‌شده وجود ندارد.")
        "خروجی ${format.labelFa} برای «${domain.labelFa}» با موفقیت ذخیره شد."
    }
}

private suspend fun stageDomainFromUri(
    context: Context,
    uri: Uri,
    domain: ExchangeDomain,
    format: ExchangeFileFormat
): Result<StagedExchangePayload> = withContext(Dispatchers.IO) {
    runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().toString(Charsets.UTF_8)
        } ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
        val dao = AppDatabase.getInstance(context).commandDao()
        when (domain) {
            ExchangeDomain.COMMANDS -> {
                val staged = WorkspaceCsvJsonExchange.stageCommandsImport(
                    rawText = raw,
                    format = format,
                    existingCategories = dao.getAllCategoriesOnce(),
                    existingCommands = dao.getAllCommandsOnce()
                ).getOrThrow()
                StagedExchangePayload.Commands(staged)
            }
            ExchangeDomain.NOTES -> {
                val staged = WorkspaceCsvJsonExchange.stageNotesImport(
                    rawText = raw,
                    format = format,
                    existingNotes = dao.getAllNotesOnce()
                ).getOrThrow()
                StagedExchangePayload.Notes(staged)
            }
            ExchangeDomain.CONTACTS -> {
                val staged = WorkspaceCsvJsonExchange.stageContactsImport(
                    rawText = raw,
                    format = format,
                    existingContacts = dao.getAllDirectoryContactsOnce()
                ).getOrThrow()
                StagedExchangePayload.Contacts(staged)
            }
            ExchangeDomain.CHECKLISTS -> {
                val staged = WorkspaceCsvJsonExchange.stageChecklistsImport(
                    rawText = raw,
                    format = format,
                    existingChecklists = dao.getAllChecklistsOnce()
                ).getOrThrow()
                StagedExchangePayload.Checklists(staged)
            }
        }
    }
}

private suspend fun applyStagedPayload(
    context: Context,
    payload: StagedExchangePayload,
    resolutionsByKey: Map<String, ImportConflictResolution>
): Result<WorkspaceImportApplySummary> = withContext(Dispatchers.IO) {
    runCatching {
        val dao = AppDatabase.getInstance(context).commandDao()
        when (payload) {
            is StagedExchangePayload.Commands ->
                WorkspaceCsvJsonExchange.applyCommandsImport(dao, payload.data, resolutionsByKey)
            is StagedExchangePayload.Notes ->
                WorkspaceCsvJsonExchange.applyNotesImport(dao, payload.data, resolutionsByKey)
            is StagedExchangePayload.Contacts ->
                WorkspaceCsvJsonExchange.applyContactsImport(dao, payload.data, resolutionsByKey)
            is StagedExchangePayload.Checklists ->
                WorkspaceCsvJsonExchange.applyChecklistsImport(dao, payload.data, resolutionsByKey)
        }
    }
}
