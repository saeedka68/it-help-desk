package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.AppSettings
import com.example.data.local.CsvImportMetaSummary
import com.example.data.local.CsvVaultParser
import com.example.data.local.DuplicateGroup
import com.example.data.local.ImportConflictResolution
import com.example.data.local.JsonVaultParseResult
import com.example.data.local.JsonVaultParser
import com.example.data.local.MappedCsvVaultRow
import com.example.data.local.ParsedCsvTable
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultImportPreparedRow
import com.example.data.local.VaultJsonImportSummary
import com.example.data.local.VaultPhotoAttachment
import com.example.data.local.VaultPhotoStorage
import com.example.data.local.WorkspaceCsvJsonExchange
import com.example.data.local.WorkspaceImportApplySummary
import com.example.ui.VaultSyncUiState
import com.example.ui.components.CloudFormHeaderBar
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val presetVaultCategories = listOf(
    "سرورها",
    "تجهیزات شبکه",
    "دیتابیس",
    "اکتیو دایرکتوری",
    "فایروال / VPN",
    "پنل وب / ایمیل"
)

private data class EditableIpRow(
    val rowKey: String,
    val value: String = ""
)

private data class EditableCredentialPairRow(
    val rowKey: String,
    val username: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultEntryEditorSheet(
    editingEntry: VaultEntryEntity?,
    initialPlainPassword: String = "",
    initialIps: List<String>? = null,
    initialCredentialPairs: List<VaultCredentialPair>? = null,
    initialAttachments: List<VaultPhotoAttachment> = emptyList(),
    attachments: List<VaultPhotoAttachment> = initialAttachments,
    isPickingPhoto: Boolean = false,
    onAddPhotoClick: (() -> Unit)? = null,
    onPickDocumentClick: (() -> Unit)? = null,
    onCaptureCameraClick: (() -> Unit)? = null,
    onReplacePhotoClick: ((VaultPhotoAttachment) -> Unit)? = null,
    onRemovePhotoClick: ((VaultPhotoAttachment) -> Unit)? = null,
    onPreviewPhotoClick: ((VaultPhotoAttachment) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: ((
        existingId: String?,
        title: String,
        category: String,
        host: String,
        username: String,
        plainPassword: String,
        notes: String
    ) -> Unit)? = null,
    onSaveStructured: ((
        existingId: String?,
        title: String,
        category: String,
        ips: List<String>,
        credentialPairs: List<VaultCredentialPair>,
        notes: String
    ) -> Unit)? = null,
    onSaveStructuredWithAttachments: ((
        existingId: String?,
        title: String,
        category: String,
        ips: List<String>,
        credentialPairs: List<VaultCredentialPair>,
        notes: String,
        attachments: List<VaultPhotoAttachment>
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val entityKey = editingEntry?.id ?: "new"

    val resolvedInitIps = remember(entityKey, initialIps) {
        val raw = initialIps ?: editingEntry?.let { VaultEntryCodec.extractIps(it) }.orEmpty()
        val nonBlank = raw.map { it.trim() }.filter { it.isNotEmpty() }
        if (nonBlank.isEmpty()) listOf("") else nonBlank
    }
    val resolvedInitPairs = remember(entityKey, initialCredentialPairs, initialPlainPassword) {
        val raw = initialCredentialPairs ?: run {
            val user = editingEntry?.username.orEmpty()
            if (user.isNotBlank() || initialPlainPassword.isNotEmpty()) {
                listOf(VaultCredentialPair(username = user, password = initialPlainPassword))
            } else {
                emptyList()
            }
        }
        if (raw.isEmpty()) listOf(VaultCredentialPair()) else raw
    }

    val initTitle = remember(entityKey) { editingEntry?.title.orEmpty() }
    val initCat = remember(entityKey) { editingEntry?.category.orEmpty() }
    val initNotes = remember(entityKey) { editingEntry?.notes.orEmpty() }

    var title by rememberSaveable(entityKey) { mutableStateOf(initTitle) }
    var category by rememberSaveable(entityKey) { mutableStateOf(initCat) }
    var notes by rememberSaveable(entityKey) { mutableStateOf(initNotes) }

    val ipRows = remember(entityKey, resolvedInitIps) {
        mutableStateListOf<EditableIpRow>().apply {
            resolvedInitIps.forEachIndexed { index, ip ->
                add(EditableIpRow(rowKey = "ip_${entityKey}_$index", value = ip))
            }
        }
    }
    val pairRows = remember(entityKey, resolvedInitPairs) {
        mutableStateListOf<EditableCredentialPairRow>().apply {
            resolvedInitPairs.forEachIndexed { index, pair ->
                add(
                    EditableCredentialPairRow(
                        rowKey = "pair_${entityKey}_$index",
                        username = pair.username,
                        password = pair.password,
                        passwordVisible = false
                    )
                )
            }
        }
    }
    var nextRowCounter by remember(entityKey) {
        mutableStateOf(resolvedInitIps.size + resolvedInitPairs.size + 1)
    }

    var validationError by rememberSaveable(entityKey) { mutableStateOf<String?>(null) }
    var showDiscardDialog by rememberSaveable(entityKey) { mutableStateOf(false) }
    var internalPreviewPhoto by remember(entityKey) { mutableStateOf<VaultPhotoAttachment?>(null) }
    var pendingRemoveAttachment by remember(entityKey) { mutableStateOf<VaultPhotoAttachment?>(null) }

    val hasUnsavedChanges by remember(
        entityKey,
        initTitle,
        initCat,
        resolvedInitIps,
        resolvedInitPairs,
        initNotes,
        initialAttachments,
        attachments
    ) {
        derivedStateOf {
            val currentIps = ipRows.map { it.value }
            val currentPairs = pairRows.map { VaultCredentialPair(it.username, it.password) }
            title != initTitle ||
                category != initCat ||
                currentIps != resolvedInitIps ||
                currentPairs != resolvedInitPairs ||
                notes != initNotes ||
                attachments != initialAttachments
        }
    }

    fun requestClose() {
        if (hasUnsavedChanges) showDiscardDialog = true else onDismiss()
    }

    fun submitSave() {
        if (title.trim().isEmpty()) {
            validationError = "عنوان حساب نمی‌تواند خالی باشد."
            return
        }
        val finalIps = VaultEntryCodec.normalizeIps(ipRows.map { it.value })
        val finalPairs = VaultEntryCodec.normalizeCredentialPairs(
            pairRows.map { VaultCredentialPair(it.username, it.password) }
        )
        when {
            onSaveStructuredWithAttachments != null -> {
                onSaveStructuredWithAttachments(
                    editingEntry?.id,
                    title,
                    category,
                    finalIps,
                    finalPairs,
                    notes,
                    attachments
                )
            }
            onSaveStructured != null -> {
                onSaveStructured(editingEntry?.id, title, category, finalIps, finalPairs, notes)
            }
            else -> {
                onSave?.invoke(
                    editingEntry?.id,
                    title,
                    category,
                    finalIps.firstOrNull().orEmpty(),
                    finalPairs.firstOrNull()?.username.orEmpty(),
                    finalPairs.firstOrNull()?.password.orEmpty(),
                    notes
                )
            }
        }
    }

    internalPreviewPhoto?.let { previewTarget ->
        VaultPhotoPreviewDialog(
            photo = previewTarget,
            onDismiss = { internalPreviewPhoto = null },
            onDelete = if (onRemovePhotoClick != null) {
                {
                    onRemovePhotoClick(previewTarget)
                    internalPreviewPhoto = null
                }
            } else {
                null
            }
        )
    }

    pendingRemoveAttachment?.let { target ->
        VaultAttachmentDeleteConfirmDialog(
            attachment = target,
            onConfirm = {
                pendingRemoveAttachment = null
                onRemovePhotoClick?.invoke(target)
            },
            onDismiss = { pendingRemoveAttachment = null }
        )
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        if (showDiscardDialog) {
            AlertDialog(
                onDismissRequest = { showDiscardDialog = false },
                title = { Text("خروج بدون ذخیره؟") },
                text = { Text("تغییرات حساب کاربری هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onDismiss()
                        },
                        modifier = Modifier.testTag("vault_discard_exit_btn")
                    ) {
                        Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.testTag("vault_stay_continue_btn")
                    ) {
                        Text("ماندن و ادامه")
                    }
                }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .imePadding()
                .navigationBarsPadding()
                .padding(top = 20.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { requestClose() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .heightIn(max = 760.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Consume inner clicks */ }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Pinned Header with Reusable Green Checkmark + Close (X)
                    CloudFormHeaderBar(
                        title = if (editingEntry == null) "افزودن حساب جدید" else "ویرایش حساب خزانه",
                        onSave = { submitSave() },
                        onClose = { requestClose() },
                        saveContentDescription = if (editingEntry == null) "ذخیره در خزانه" else "ثبت تغییرات",
                        closeContentDescription = "بستن",
                        saveTestTag = "vault_editor_header_save_btn",
                        closeTestTag = "vault_editor_close_btn",
                        modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
                    )

                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )

                    // Scrollable Form Body (always leaves header and bottom Save bar accessible)
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            validationError = null
                        },
                        label = { Text("عنوان حساب / سرویس *") },
                        placeholder = { Text("مثلاً: میکروتیک دفتر مرکزی یا سرور دیتابیس") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_editor_title")
                    )

                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("دسته‌بندی (اختیاری)") },
                        placeholder = { Text("مثلاً: سرورها، تجهیزات شبکه...") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presetVaultCategories.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (category == preset) accent else MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { category = if (category == preset) "" else preset }
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (category == preset) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Dynamic Multi-IP Section
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Dns,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "آدرس‌ها / IP",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        val key = "ip_${entityKey}_${nextRowCounter++}"
                                        ipRows.add(EditableIpRow(rowKey = key, value = ""))
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vault_editor_add_ip_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ افزودن IP")
                                }
                            }

                            ipRows.forEachIndexed { index, ipRow ->
                                key(ipRow.rowKey) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = ipRow.value,
                                            onValueChange = { newValue ->
                                                ipRows[index] = ipRow.copy(value = newValue)
                                            },
                                            label = { Text("IP / آدرس ${index + 1}") },
                                            placeholder = { Text("192.168.10.1 یا https://panel.local") },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = FontFamily.Monospace,
                                                textDirection = TextDirection.Ltr
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("vault_editor_ip_$index")
                                        )

                                        if (ipRows.size > 1 || ipRow.value.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    if (ipRows.size > 1) {
                                                        ipRows.removeAt(index)
                                                    } else {
                                                        ipRows[index] = ipRow.copy(value = "")
                                                    }
                                                },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("vault_editor_remove_ip_$index")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "حذف IP",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dynamic Side-by-Side (User + Pass) Pairs Section
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "اطلاعات ورود (User و Pass)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        val key = "pair_${entityKey}_${nextRowCounter++}"
                                        pairRows.add(EditableCredentialPairRow(rowKey = key))
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vault_editor_add_pair_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ افزودن یوزر و پسورد")
                                }
                            }

                            pairRows.forEachIndexed { index, pairRow ->
                                key(pairRow.rowKey) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "ردیف دسترسی ${index + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            pairRows[index] = pairRow.copy(
                                                                password = VaultCrypto.generateStrongPassword(16),
                                                                passwordVisible = true
                                                            )
                                                        },
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .testTag("vault_editor_gen_pass_$index")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.AutoFixHigh,
                                                            contentDescription = "تولید رمز قوی",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    if (pairRows.size > 1 || pairRow.username.isNotEmpty() || pairRow.password.isNotEmpty()) {
                                                        IconButton(
                                                            onClick = {
                                                                if (pairRows.size > 1) {
                                                                    pairRows.removeAt(index)
                                                                } else {
                                                                    pairRows[index] = pairRow.copy(
                                                                        username = "",
                                                                        password = "",
                                                                        passwordVisible = false
                                                                    )
                                                                }
                                                            },
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("vault_editor_remove_pair_$index")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DeleteOutline,
                                                                contentDescription = "حذف ردیف یوزر و پسورد",
                                                                tint = MaterialTheme.colorScheme.error,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            // Side-by-side User (Right in RTL) + Pass (Left in RTL)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = pairRow.username,
                                                    onValueChange = { newUser ->
                                                        pairRows[index] = pairRow.copy(username = newUser)
                                                    },
                                                    label = { Text("User", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    placeholder = { Text("نام کاربری") },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        textDirection = TextDirection.Ltr
                                                    ),
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("vault_editor_user_$index")
                                                )

                                                OutlinedTextField(
                                                    value = pairRow.password,
                                                    onValueChange = { newPass ->
                                                        pairRows[index] = pairRow.copy(password = newPass)
                                                    },
                                                    label = { Text("Pass", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    placeholder = { Text("رمز عبور") },
                                                    singleLine = true,
                                                    visualTransformation = if (pairRow.passwordVisible) {
                                                        VisualTransformation.None
                                                    } else {
                                                        PasswordVisualTransformation()
                                                    },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        textDirection = TextDirection.Ltr
                                                    ),
                                                    trailingIcon = {
                                                        IconButton(
                                                            onClick = {
                                                                pairRows[index] = pairRow.copy(
                                                                    passwordVisible = !pairRow.passwordVisible
                                                                )
                                                            },
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("vault_editor_toggle_pass_$index")
                                                        ) {
                                                            Icon(
                                                                imageVector = if (pairRow.passwordVisible) {
                                                                    Icons.Rounded.VisibilityOff
                                                                } else {
                                                                    Icons.Rounded.Visibility
                                                                },
                                                                contentDescription = if (pairRow.passwordVisible) "مخفی کردن رمز" else "نمایش رمز",
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("vault_editor_pass_$index")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("توضیحات (اختیاری)") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_editor_notes")
                    )

                    // Photo Attachments Section (e.g., Bank Card / Credential Photos)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_editor_photos_section")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AttachFile,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (attachments.isEmpty()) {
                                            "ضمیمه فایل / تصویر"
                                        } else {
                                            "ضمیمه فایل / تصویر (${VaultEntryCodec.toPersianDigits(attachments.size)})"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (isPickingPhoto) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "در حال ذخیره...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (onPickDocumentClick != null || onAddPhotoClick != null || onCaptureCameraClick != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (onPickDocumentClick != null) {
                                        OutlinedButton(
                                            onClick = onPickDocumentClick,
                                            enabled = !isPickingPhoto,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("vault_editor_add_doc_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FolderOpen,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("انتخاب فایل / PDF", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (onAddPhotoClick != null) {
                                        OutlinedButton(
                                            onClick = onAddPhotoClick,
                                            enabled = !isPickingPhoto,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("vault_editor_add_photo_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoLibrary,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("انتخاب از گالری", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (onCaptureCameraClick != null) {
                                        OutlinedButton(
                                            onClick = onCaptureCameraClick,
                                            enabled = !isPickingPhoto,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("vault_editor_add_camera_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CameraAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("تصویر دوربین", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            if (attachments.isEmpty()) {
                                Text(
                                    text = "می‌توانید تصویر، PDF، فایل‌های متنی/کانفیگ یا اسناد مرتبط با این حساب را به‌صورت کاملاً محلی و خارج از همگام‌سازی گیت‌هاب پیوست کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    attachments.forEach { attachment ->
                                        key(attachment.id) {
                                            val resolvedFile = remember(attachment.id, attachment.fileName) {
                                                VaultPhotoStorage.resolvePhotoFile(context, attachment)
                                            }
                                            val exists = remember(resolvedFile) {
                                                resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                                shadowElevation = 3.dp,
                                                modifier = Modifier
                                                    .width(152.dp)
                                                    .testTag("vault_editor_photo_card_${attachment.id}")
                                            ) {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(94.dp)
                                                            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                                            .background(
                                                                if (attachment.isImage) Color.Transparent
                                                                else accent.copy(alpha = 0.08f)
                                                            )
                                                            .clickable {
                                                                if (onPreviewPhotoClick != null) {
                                                                    onPreviewPhotoClick(attachment)
                                                                } else {
                                                                    internalPreviewPhoto = attachment
                                                                }
                                                            }
                                                            .testTag("vault_editor_photo_thumb_${attachment.id}"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (attachment.isImage) {
                                                            if (exists && resolvedFile != null) {
                                                                AsyncImage(
                                                                    model = ImageRequest.Builder(context)
                                                                        .data(resolvedFile)
                                                                        .size(320)
                                                                        .crossfade(true)
                                                                        .build(),
                                                                    contentDescription = attachment.displayName,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            } else {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.BrokenImage,
                                                                    contentDescription = "تصویر یافت نشد",
                                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.size(30.dp)
                                                                )
                                                            }
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = Color.Black.copy(alpha = 0.52f),
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(6.dp)
                                                                    .size(26.dp)
                                                            ) {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.ZoomIn,
                                                                        contentDescription = "بزرگنمایی تصویر",
                                                                        tint = Color.White,
                                                                        modifier = Modifier.size(15.dp)
                                                                    )
                                                                }
                                                            }
                                                        } else {
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                                verticalArrangement = Arrangement.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = when {
                                                                        attachment.isPdf -> Icons.Rounded.PictureAsPdf
                                                                        attachment.isTextPreviewable -> Icons.Rounded.Description
                                                                        else -> Icons.Rounded.AttachFile
                                                                    },
                                                                    contentDescription = attachment.typeBadgeFa,
                                                                    tint = if (exists) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.size(28.dp)
                                                                )
                                                                Spacer(modifier = Modifier.height(4.dp))
                                                                Text(
                                                                    text = attachment.displayName,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = "${attachment.typeBadgeFa} • ${VaultPhotoStorage.formatFileSize(attachment.sizeBytes)}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }

                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        if (onReplacePhotoClick != null) {
                                                            IconButton(
                                                                onClick = { onReplacePhotoClick(attachment) },
                                                                enabled = !isPickingPhoto,
                                                                modifier = Modifier
                                                                    .minimumInteractiveComponentSize()
                                                                    .testTag("vault_editor_replace_photo_${attachment.id}")
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Cached,
                                                                    contentDescription = "جایگزینی پیوست ${attachment.displayName}",
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        } else {
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                        }

                                                        if (onRemovePhotoClick != null) {
                                                            IconButton(
                                                                onClick = { pendingRemoveAttachment = attachment },
                                                                enabled = !isPickingPhoto,
                                                                modifier = Modifier
                                                                    .minimumInteractiveComponentSize()
                                                                    .testTag("vault_editor_remove_photo_${attachment.id}")
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                                    contentDescription = "حذف پیوست ${attachment.displayName}",
                                                                    tint = MaterialTheme.colorScheme.error,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }

                // Pinned Bottom Save Footer (always visible & above soft keyboard)
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!validationError.isNullOrBlank()) {
                            Text(
                                text = validationError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("vault_editor_validation_error")
                            )
                        }

                        CloudPillButton(
                            text = if (editingEntry == null) "ذخیره در خزانه" else "ثبت تغییرات",
                            icon = Icons.Rounded.Save,
                            containerColor = accent,
                            onClick = { submitSave() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_editor_save_btn")
                        )
                    }
                }
            }
            }
        }
    }
}



@Composable
fun CsvImportMappingDialog(
    table: ParsedCsvTable,
    onDismiss: () -> Unit,
    onConfirmImport: (List<MappedCsvVaultRow>) -> Unit,
    existingEntries: List<VaultEntryEntity> = emptyList(),
    onConfirmPreparedImport: ((List<VaultImportPreparedRow>) -> Unit)? = null,
    onConfirmPreparedImportWithMeta: ((List<VaultImportPreparedRow>, List<String>) -> Unit)? = null,
    onConfirmPreparedImportWithSummary: ((List<VaultImportPreparedRow>, CsvImportMetaSummary) -> Unit)? = null
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    var mapping by remember(table) { mutableStateOf(table.suggestedMapping) }
    val mappingResult = remember(table, mapping) {
        CsvVaultParser.applyMappingWithSummary(
            rows = table.rows,
            mapping = mapping,
            usedPositionalThreeColumnFallback = table.usedPositionalFallback
        )
    }
    val mappedPreview = mappingResult.rows
    val detectedPreset = remember(table.headers) {
        CsvVaultParser.detectSourcePresetFa(table.headers)
    }
    val basePreparedRows = remember(mappedPreview, existingEntries) {
        WorkspaceCsvJsonExchange.prepareVaultRowsWithDuplicates(mappedPreview, existingEntries)
    }
    var resolutionByKey by remember(table, mapping, existingEntries) {
        mutableStateOf<Map<String, ImportConflictResolution>>(emptyMap())
    }
    val preparedRows = remember(basePreparedRows, resolutionByKey) {
        basePreparedRows.map { row ->
            resolutionByKey[row.key]?.let { row.copy(resolution = it) } ?: row
        }
    }
    val parserMetaReasons = remember(mappingResult) {
        buildList {
            mappingResult.skippedRows.forEach { skipped ->
                add(skipped.reasonFa)
            }
            mappingResult.partialRows.forEach { partial ->
                if (partial.reasonFa !in mappingResult.warnings) {
                    add(partial.reasonFa)
                }
            }
            addAll(mappingResult.warnings)
        }.distinct()
    }
    val parserMetaSummary = remember(mappingResult, parserMetaReasons) {
        CsvImportMetaSummary(
            skippedRowsCount = mappingResult.skippedRows.size,
            partialRowsCount = mappingResult.partialRows.size,
            mergedDevicesCount = mappingResult.mergedDevicesCount,
            reasons = parserMetaReasons
        )
    }
    val hasPreparedHandler =
        onConfirmPreparedImportWithSummary != null ||
            onConfirmPreparedImportWithMeta != null ||
            onConfirmPreparedImport != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.UploadFile, contentDescription = null, tint = accent)
                Text("تطبیق ستون‌های فایل CSV")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = buildString {
                                append("${table.rows.size} ردیف خام و ${table.headers.size} ستون (جداکننده: «${if (table.detectedDelimiter == '\t') "Tab" else table.detectedDelimiter}»).")
                                append("\nنتیجه تجزیه: ${mappingResult.devices.size} دستگاه، ${mappingResult.totalUsersCount} کاربر، ${mappingResult.totalPasswordsCount} رمز عبور")
                                if (mappingResult.mergedDevicesCount > 0) {
                                    append(" (${mappingResult.mergedDevicesCount} ادغام دستگاه)")
                                }
                                if (mappingResult.skippedRows.isNotEmpty() || mappingResult.partialRows.isNotEmpty()) {
                                    append("، ${mappingResult.skippedRows.size} ردشده / ${mappingResult.partialRows.size} ناقص")
                                }
                                append(". همه رمزها با Keystore رمزنگاری می‌شوند.")
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (table.usedHeaderlessFallback || table.usedPositionalFallback) {
                            Text(
                                text = when {
                                    table.usedHeaderlessFallback -> "تشخیص خودکار: فایل ۳ ستونه بدون سرستون (RTL/LTR)"
                                    else -> "تشخیص خودکار: چیدمان ۳ ستونه بر اساس محتوا (RTL/LTR)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        if (!detectedPreset.isNullOrBlank()) {
                            Text(
                                text = "فرمت شناسایی‌شده: $detectedPreset",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                }

                CsvFieldMapperRow(
                    fieldLabel = "اطلاعات / نام دستگاه (device_info)",
                    headers = table.headers,
                    selectedCol = mapping.titleCol,
                    onSelect = { mapping = mapping.copy(titleCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "شناسه دستگاه (device_id - اختیاری)",
                    headers = table.headers,
                    selectedCol = mapping.deviceIdCol,
                    onSelect = { mapping = mapping.copy(deviceIdCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "دسته‌بندی",
                    headers = table.headers,
                    selectedCol = mapping.categoryCol,
                    onSelect = { mapping = mapping.copy(categoryCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "آدرس / Host / IP",
                    headers = table.headers,
                    selectedCol = mapping.hostCol,
                    onSelect = { mapping = mapping.copy(hostCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "نام کاربری",
                    headers = table.headers,
                    selectedCol = mapping.usernameCol,
                    onSelect = { mapping = mapping.copy(usernameCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "رمز عبور",
                    headers = table.headers,
                    selectedCol = mapping.passwordCol,
                    onSelect = { mapping = mapping.copy(passwordCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "رمز قبلی (old pass - اختیاری)",
                    headers = table.headers,
                    selectedCol = mapping.oldPasswordCol,
                    onSelect = { mapping = mapping.copy(oldPasswordCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "JSON حساب‌ها (credentials_json - اختیاری)",
                    headers = table.headers,
                    selectedCol = mapping.credentialsJsonCol,
                    onSelect = { mapping = mapping.copy(credentialsJsonCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "توضیحات / یادداشت",
                    headers = table.headers,
                    selectedCol = mapping.notesCol,
                    onSelect = { mapping = mapping.copy(notesCol = it) }
                )

                if (parserMetaReasons.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "هشدارها / ردیف‌های ردشده (${parserMetaReasons.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            parserMetaReasons.take(4).forEach { reason ->
                                Text(
                                    text = "• $reason",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (parserMetaReasons.size > 4) {
                                Text(
                                    text = "… و ${parserMetaReasons.size - 4} مورد دیگر (در خلاصه نهایی نمایش داده می‌شود).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                if (hasPreparedHandler) {
                    VaultPreSaveDuplicateResolverPanel(
                        rows = preparedRows,
                        onUpdateResolution = { key, res ->
                            resolutionByKey = resolutionByKey + (key to res)
                        },
                        onApplyAllResolution = { res ->
                            val updated = LinkedHashMap<String, ImportConflictResolution>()
                            basePreparedRows.filter { it.matchedExistingId != null }.forEach {
                                updated[it.key] = res
                            }
                            resolutionByKey = updated
                        }
                    )
                }

                if (mappedPreview.isNotEmpty()) {
                    Text(
                        text = "پیش‌نمایش اولین دستگاه:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val first = mappedPreview.first()
                    val previewIps = first.effectiveIps
                    val previewCreds = first.effectiveCredentialPairs
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("عنوان: ${first.title}", style = MaterialTheme.typography.bodySmall)
                            if (first.deviceId.isNotBlank()) {
                                Text("شناسه دستگاه: ${first.deviceId}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (previewIps.isNotEmpty()) {
                                Text(
                                    "آدرس‌ها (${previewIps.size}): ${previewIps.joinToString("، ")}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            val deviceModel = first.deviceEntry
                            if (deviceModel != null && deviceModel.users.isNotEmpty()) {
                                val userSummary = deviceModel.users.joinToString("، ") { u ->
                                    val label = u.username.ifBlank { "عمومی" }
                                    "$label (${u.passwords.size} رمز)"
                                }
                                val totalDevicePwds = deviceModel.users.sumOf { it.passwords.size }
                                Text(
                                    "کاربران (${deviceModel.users.size}): $userSummary",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "مجموع رمزهای این دستگاه: $totalDevicePwds",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else if (previewCreds.isNotEmpty()) {
                                val userSummary = previewCreds.joinToString("، ") { pair ->
                                    pair.username.ifBlank { "عمومی" }
                                }
                                Text(
                                    "کاربران (${previewCreds.size}): $userSummary",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                val setPasswords = previewCreds.count { it.password.isNotBlank() }
                                Text(
                                    "رمزها: ${if (setPasswords > 0) "$setPasswords از ${previewCreds.size} تنظیم‌شده" else "خالی"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Text("کاربران: خالی", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = mappedPreview.isNotEmpty(),
                onClick = {
                    when {
                        onConfirmPreparedImportWithSummary != null ->
                            onConfirmPreparedImportWithSummary(preparedRows, parserMetaSummary)
                        onConfirmPreparedImportWithMeta != null ->
                            onConfirmPreparedImportWithMeta(preparedRows, parserMetaReasons)
                        onConfirmPreparedImport != null ->
                            onConfirmPreparedImport(preparedRows)
                        else ->
                            onConfirmImport(mappedPreview)
                    }
                },
                modifier = Modifier.testTag("confirm_csv_import_btn")
            ) {
                val buttonLabel = if (mappingResult.totalPasswordsCount > 0) {
                    "ورود ${mappedPreview.size} دستگاه (${mappingResult.totalUsersCount} کاربر، ${mappingResult.totalPasswordsCount} رمز)"
                } else {
                    "ورود ${mappedPreview.size} دستگاه"
                }
                Text(buttonLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun CsvFieldMapperRow(
    fieldLabel: String,
    headers: List<String>,
    selectedCol: Int?,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = selectedCol?.let { headers.getOrNull(it) } ?: "— انتخاب نشده —"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = fieldLabel,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.width(168.dp)
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("— هیچ‌کدام —") },
                    onClick = {
                        expanded = false
                        onSelect(null)
                    }
                )
                headers.forEachIndexed { idx, header ->
                    DropdownMenuItem(
                        text = { Text("${idx + 1}. $header") },
                        onClick = {
                            expanded = false
                            onSelect(idx)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CsvImportSummaryDialog(
    summary: WorkspaceImportApplySummary,
    onDismiss: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, tint = accent)
                Text("خلاصه ورود فایل CSV")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "دستگاه‌های جدید: ${summary.insertedCount} مورد",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        if (summary.mergedCount > 0 || summary.mergedDevicesCount > 0) {
                            Text(
                                text = "دستگاه‌های ادغام‌شده: ${summary.mergedCount + summary.mergedDevicesCount} مورد",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (summary.replacedCount > 0) {
                            Text(
                                text = "دستگاه‌های جایگزین‌شده: ${summary.replacedCount} مورد",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "مجموع کاربران: ${summary.totalUsersCount} | مجموع رمزها: ${summary.totalPasswordsCount}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        if (summary.partialRowsCount > 0) {
                            Text(
                                text = "ردیف‌های ناقص (بازیابی‌شده): ${summary.partialRowsCount} مورد",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "ردیف‌های ردشده: ${summary.skippedCount} مورد",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "تمام رمزهای عبور با Android Keystore رمزنگاری و به صورت محلی ذخیره شدند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (summary.skippedReasons.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "جزئیات موارد ردشده و هشدارها:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            summary.skippedReasons.forEach { reason ->
                                Text(
                                    text = "• $reason",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_csv_summary_btn")
            ) {
                Text("تایید")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultGitHubSyncSheet(
    settings: AppSettings,
    hasVaultSnapshot: Boolean,
    syncState: VaultSyncUiState,
    onDismiss: () -> Unit,
    onTwoWaySync: (masterPassword: String, filePath: String) -> Unit,
    onPull: (masterPassword: String, filePath: String) -> Unit,
    onPush: (masterPassword: String, filePath: String) -> Unit,
    onRestoreSnapshot: () -> Unit,
    onClearSyncState: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    var filePath by remember(settings.vaultGitHubFilePath) { mutableStateOf(settings.vaultGitHubFilePath) }
    var masterPassword by remember { mutableStateOf("") }
    var masterPwdVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isSyncing = syncState is VaultSyncUiState.Syncing

    ModalBottomSheet(
        onDismissRequest = {
            if (!isSyncing) {
                onClearSyncState()
                onDismiss()
            }
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "همگام‌سازی رمزنگاری‌شده خزانه",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مخزن: ${settings.githubRepo} (${settings.githubBranch})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    enabled = !isSyncing,
                    onClick = {
                        onClearSyncState()
                        onDismiss()
                    }
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.1f),
                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "تمام حساب‌ها پیش از ارسال به GitHub با الگوریتم PBKDF2 + AES-256-GCM و «رمز اصلی» شما رمزنگاری می‌شوند و هیچ متن خامی در گیت‌هاب قابل خواندن نخواهد بود. رمز اصلی روی دستگاه ذخیره نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (!settings.hasGitHubToken) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "توکن دسترسی GitHub (PAT) هنوز در تب «تنظیمات» ثبت نشده است. برای همگام‌سازی ابتدا توکن را در بخش تنظیمات ذخیره کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = filePath,
                onValueChange = { filePath = it },
                label = { Text("مسیر فایل رمزنگاری‌شده در مخزن") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = masterPassword,
                onValueChange = {
                    masterPassword = it
                    localError = null
                },
                label = { Text("رمز اصلی رمزنگاری (Master Password) *") },
                placeholder = { Text("رمز قوی و یکتا وارد کنید") },
                singleLine = true,
                visualTransformation = if (masterPwdVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                trailingIcon = {
                    IconButton(onClick = { masterPwdVisible = !masterPwdVisible }) {
                        Icon(
                            imageVector = if (masterPwdVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "نمایش/مخفی کردن رمز اصلی"
                        )
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_sync_master_pwd_input")
            )

            // Status / Last sync info
            if (settings.lastVaultSyncAt > 0L || settings.lastVaultSyncMessage.isNotBlank()) {
                val formatted = if (settings.lastVaultSyncAt > 0L) {
                    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(settings.lastVaultSyncAt))
                } else ""
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (formatted.isNotBlank()) {
                            Text("آخرین وضعیت ($formatted):", style = MaterialTheme.typography.labelSmall)
                        }
                        if (settings.lastVaultSyncMessage.isNotBlank()) {
                            Text(settings.lastVaultSyncMessage, style = MaterialTheme.typography.bodySmall)
                        }
                        if (settings.lastVaultGitHubFileSha.isNotBlank()) {
                            Text(
                                text = "SHA: ${settings.lastVaultGitHubFileSha.take(12)}...",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!localError.isNullOrBlank()) {
                Text(
                    text = localError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            when (syncState) {
                is VaultSyncUiState.Syncing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("در حال رمزنگاری و ارتباط امن با GitHub...")
                    }
                }
                is VaultSyncUiState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncState.messageFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is VaultSyncUiState.Conflict -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncState.messageFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is VaultSyncUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildString {
                                append(syncState.messageFa)
                                if (syncState.rolledBack) {
                                    append("\nبکاپ خودکار پیش از همگام‌سازی بازیابی شد.")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                VaultSyncUiState.Idle -> Unit
            }

            CloudPillButton(
                text = "همگام‌سازی دوطرفه (رمزنگاری‌شده)",
                icon = Icons.Rounded.Sync,
                containerColor = accent,
                enabled = !isSyncing && settings.hasGitHubToken,
                onClick = {
                    if (masterPassword.length < 4) {
                        localError = "لطفاً یک رمز اصلی معتبر (حداقل ۴ کاراکتر) وارد کنید."
                        return@CloudPillButton
                    }
                    onTwoWaySync(masterPassword, filePath)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_two_way_sync_btn")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    enabled = !isSyncing && settings.hasGitHubToken,
                    onClick = {
                        if (masterPassword.isBlank()) {
                            localError = "رمز اصلی را وارد کنید."
                            return@OutlinedButton
                        }
                        onPull(masterPassword, filePath)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("دریافت (Pull)")
                }

                OutlinedButton(
                    enabled = !isSyncing && settings.hasGitHubToken,
                    onClick = {
                        if (masterPassword.length < 4) {
                            localError = "رمز اصلی (حداقل ۴ کاراکتر) را وارد کنید."
                            return@OutlinedButton
                        }
                        onPush(masterPassword, filePath)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ارسال (Push)")
                }
            }

            if (hasVaultSnapshot) {
                TextButton(
                    enabled = !isSyncing,
                    onClick = onRestoreSnapshot,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("بازیابی آخرین بکاپ خودکار خزانه")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultImportSheet(
    onDismiss: () -> Unit,
    onPickJsonFile: () -> Unit,
    onPickCsvFile: () -> Unit,
    onCopyJsonTemplate: () -> Unit,
    onExportJsonTemplate: () -> Unit,
    onImportJsonText: (rawJson: String, onResult: (Result<VaultJsonImportSummary>) -> Unit) -> Unit,
    onPickEncryptedFile: (() -> Unit)? = null
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current

    var rawJsonText by rememberSaveable { mutableStateOf("") }
    var jsonTextError by rememberSaveable { mutableStateOf<String?>(null) }
    var isImportingJsonText by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ورود گروهی حساب‌ها به خزانه",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "از طریق فایل JSON / CSV (Bitwarden، 1Password، Chrome، KeePass) یا فایل رمزنگاری‌شده",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_import_sheet_close_btn")
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            // Import Action Buttons (File Picker)
            CloudPillButton(
                text = "انتخاب فایل JSON",
                icon = Icons.Rounded.Code,
                containerColor = accent,
                onClick = onPickJsonFile,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_pick_json_btn")
            )

            OutlinedButton(
                onClick = onPickCsvFile,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("vault_pick_csv_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("انتخاب فایل CSV (Bitwarden / Chrome / اکسل)")
            }

            if (onPickEncryptedFile != null) {
                OutlinedButton(
                    onClick = onPickEncryptedFile,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("vault_pick_encrypted_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("انتخاب فایل خزانه رمزنگاری‌شده (.itvault)")
                }
            }

            // Direct Paste JSON Text Section
            CloudSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                elevation = 6.dp,
                accentBorderColor = accent.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "ورود با چسباندن متن JSON",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }

                        if (rawJsonText.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    rawJsonText = ""
                                    jsonTextError = null
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("vault_clear_json_text_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "پاک کردن متن",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = rawJsonText,
                        onValueChange = {
                            rawJsonText = it
                            jsonTextError = null
                        },
                        label = { Text("چسباندن متن JSON") },
                        placeholder = {
                            Text(
                                text = "[{\"title\": \"...\", \"username\": \"...\", \"password\": \"\", \"url\": \"...\", \"notes\": \"...\"}]",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    textDirection = TextDirection.Ltr
                                )
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        isError = jsonTextError != null,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_json_text_input")
                    )

                    if (!jsonTextError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_json_text_error")
                        ) {
                            Text(
                                text = jsonTextError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isImportingJsonText,
                            onClick = {
                                val pasted = clipboardManager.getText()?.text.orEmpty()
                                if (pasted.isBlank()) {
                                    jsonTextError = "کلیپ‌بورد خالی است یا متنی برای چسباندن ندارد."
                                } else {
                                    rawJsonText = pasted
                                    jsonTextError = null
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_paste_json_clipboard_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "چسباندن از کلیپبورد",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        CloudPillButton(
                            text = if (isImportingJsonText) "در حال ثبت..." else "ثبت و ایمپورت",
                            icon = Icons.Rounded.CheckCircle,
                            containerColor = accent,
                            enabled = !isImportingJsonText,
                            isCompact = true,
                            onClick = {
                                if (rawJsonText.isBlank()) {
                                    jsonTextError = "متن JSON خالی است؛ لطفاً آرایه حساب‌ها را وارد کنید یا از دکمه چسباندن استفاده کنید."
                                    return@CloudPillButton
                                }
                                isImportingJsonText = true
                                jsonTextError = null
                                onImportJsonText(rawJsonText) { res ->
                                    isImportingJsonText = false
                                    res.onSuccess {
                                        rawJsonText = ""
                                        jsonTextError = null
                                    }.onFailure { err ->
                                        jsonTextError = err.localizedMessage ?: "ساختار متن JSON معتبر نیست."
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_submit_json_text_btn")
                        )
                    }
                }
            }

            // Soft-3D JSON Template Helper Card
            CloudSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                elevation = 6.dp,
                accentBorderColor = accent.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "راهنمای قالب استاندارد JSON",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = "فایل با رمزگذاری UTF-8 باید شامل آرایه‌ای از آبجکت‌ها با کلیدهای title، username، password، url و notes باشد. تمام کاراکترها (اسلش، نقطه، فاصله، نمادها و متن فارسی) بدون تغییر حفظ شده و حساب‌های فعلی دست‌نخورده باقی می‌مانند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = JsonVaultParser.SAMPLE_TEMPLATE_JSON,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCopyJsonTemplate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_copy_json_template_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "کپی قالب خالی",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onExportJsonTemplate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_export_json_template_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ذخیره فایل قالب",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JsonImportPreviewDialog(
    parseResult: JsonVaultParseResult,
    onDismiss: () -> Unit,
    onConfirmImport: () -> Unit,
    existingEntries: List<VaultEntryEntity> = emptyList(),
    onConfirmPreparedImport: ((List<VaultImportPreparedRow>) -> Unit)? = null
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    val basePreparedRows = remember(parseResult, existingEntries) {
        WorkspaceCsvJsonExchange.prepareVaultJsonWithDuplicates(parseResult.items, existingEntries)
    }
    var resolutionByKey by remember(parseResult, existingEntries) {
        mutableStateOf<Map<String, ImportConflictResolution>>(emptyMap())
    }
    val preparedRows = remember(basePreparedRows, resolutionByKey) {
        basePreparedRows.map { row ->
            resolutionByKey[row.key]?.let { row.copy(resolution = it) } ?: row
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Code, contentDescription = null, tint = accent)
                Text("پیش‌نمایش ورود فایل JSON")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (parseResult.items.isNotEmpty()) {
                                "${parseResult.items.size} حساب معتبر آماده ورود و رمزنگاری با Keystore است."
                            } else {
                                "هیچ حساب معتبری برای ورود در فایل یافت نشد."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (parseResult.emptyPasswordCount > 0) {
                            Text(
                                text = "${parseResult.emptyPasswordCount} مورد بدون رمز عبور هستند و بعداً از طریق ویرایش قابل تکمیل خواهند بود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (parseResult.skippedCount > 0) {
                            Text(
                                text = "${parseResult.skippedCount} مورد خالی یا نامعتبر به صورت امن نادیده گرفته شد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (onConfirmPreparedImport != null) {
                    VaultPreSaveDuplicateResolverPanel(
                        rows = preparedRows,
                        onUpdateResolution = { key, res ->
                            resolutionByKey = resolutionByKey + (key to res)
                        },
                        onApplyAllResolution = { res ->
                            val updated = LinkedHashMap<String, ImportConflictResolution>()
                            basePreparedRows.filter { it.matchedExistingId != null }.forEach {
                                updated[it.key] = res
                            }
                            resolutionByKey = updated
                        }
                    )
                }

                if (parseResult.nonSensitiveErrors.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "موارد ردشده:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            parseResult.nonSensitiveErrors.forEach { detail ->
                                Text(
                                    text = "• $detail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                if (parseResult.items.isNotEmpty()) {
                    Text(
                        text = "پیش‌نمایش موارد (${minOf(parseResult.items.size, 3)} از ${parseResult.items.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    parseResult.items.take(3).forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "عنوان: ${item.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.url.isNotBlank()) {
                                    Text(
                                        text = "آدرس: ${item.url}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.username.isNotBlank()) {
                                    Text(
                                        text = "کاربر: ${item.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.notes.isNotBlank()) {
                                    Text(
                                        text = "یادداشت: ${item.notes}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "رمز عبور: ${if (item.password.isNotEmpty()) "•••••••• (تنظیم‌شده)" else "خالی (قابل تکمیل بعدی)"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parseResult.items.isNotEmpty(),
                onClick = {
                    if (onConfirmPreparedImport != null) {
                        onConfirmPreparedImport(preparedRows)
                    } else {
                        onConfirmImport()
                    }
                },
                modifier = Modifier.testTag("confirm_json_import_btn")
            ) {
                Text("ورود ${parseResult.items.size} حساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
fun JsonImportSummaryDialog(
    summary: VaultJsonImportSummary,
    onDismiss: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, tint = accent)
                Text("خلاصه ورود فایل JSON")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "حساب‌های واردشده: ${summary.importedCount} مورد",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = "موارد ردشده (خالی یا نامعتبر): ${summary.skippedCount} مورد",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (summary.emptyPasswordCount > 0) {
                            Text(
                                text = "موارد بدون رمز عبور: ${summary.emptyPasswordCount} مورد (قابل تکمیل در ویرایش حساب)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "تمام رمزهای عبور با Android Keystore رمزنگاری شدند و حساب‌های قبلی خزانه بدون تغییر باقی ماندند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (summary.nonSensitiveDetails.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "جزئیات موارد نادیده گرفته‌شده:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            summary.nonSensitiveDetails.forEach { line ->
                                Text(text = "• $line", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_json_summary_btn")
            ) {
                Text("تایید")
            }
        }
    )
}

@Composable
fun VaultMergeDialog(
    selectedEntries: List<VaultEntryEntity>,
    isMerging: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmMerge: (primaryEntryId: String, mergedTitle: String, mergedCategory: String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val firstEntry = selectedEntries.firstOrNull() ?: return

    val selectionSignature = remember(selectedEntries) {
        selectedEntries.joinToString("|") { it.id }
    }
    var primaryId by remember(selectionSignature) { mutableStateOf(firstEntry.id) }
    var mergedTitle by remember(selectionSignature) { mutableStateOf(firstEntry.title) }
    var mergedCategory by remember(selectionSignature) {
        mutableStateOf(
            firstEntry.category.ifBlank {
                selectedEntries.firstOrNull { it.category.isNotBlank() }?.category.orEmpty()
            }
        )
    }
    var titleError by remember(selectionSignature) { mutableStateOf<String?>(null) }

    val mergedIpsPreview = remember(selectedEntries) {
        VaultEntryCodec.normalizeIps(selectedEntries.flatMap { VaultEntryCodec.extractIps(it) })
    }
    val mergedPairsCount = remember(selectedEntries) {
        selectedEntries.sumOf { VaultEntryCodec.extractCredentialMetas(it).size }
    }
    val mergedNotesPreview = remember(selectedEntries) {
        VaultEntryCodec.mergeNotes(selectedEntries.map { it.notes })
    }

    Dialog(
        onDismissRequest = { if (!isMerging) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isMerging,
            dismissOnClickOutside = !isMerging
        )
    ) {
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            cornerRadius = 28.dp,
            elevation = 16.dp,
            accentBorderColor = accent.copy(alpha = 0.42f)
        ) {
            val submitMerge = {
                if (mergedTitle.trim().isEmpty()) {
                    titleError = "عنوان حساب ادغام‌شده نمی‌تواند خالی باشد."
                } else {
                    onConfirmMerge(primaryId, mergedTitle.trim(), mergedCategory.trim())
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CloudFormHeaderBar(
                    title = "ادغام ${selectedEntries.size} مورد انتخاب‌شده",
                    onSave = submitMerge,
                    onClose = { if (!isMerging) onDismiss() },
                    saveContentDescription = "تایید و ادغام",
                    closeContentDescription = "انصراف",
                    isSaving = isMerging,
                    saveEnabled = !isMerging,
                    closeEnabled = !isMerging,
                    saveTestTag = "vault_merge_header_save_btn",
                    closeTestTag = "vault_merge_header_close_btn",
                    leadingContent = {
                        Icon(imageVector = Icons.Rounded.CallMerge, contentDescription = null, tint = accent)
                    }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "تمام آدرس‌های IP، جفت‌های یوزر و پسورد و توضیحات بدون حذف یا بازنویسی اطلاعات در یک حساب واحد ادغام و موارد تکراری قبلی حذف می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "انتخاب عنوان اصلی از میان موارد:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )

                    selectedEntries.forEach { item ->
                        val selected = item.id == primaryId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 0.7.dp,
                                color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isMerging) {
                                    primaryId = item.id
                                    mergedTitle = item.title
                                    mergedCategory = item.category.ifBlank {
                                        selectedEntries.firstOrNull { it.category.isNotBlank() }?.category.orEmpty()
                                    }
                                    titleError = null
                                }
                                .testTag("vault_merge_choice_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = {
                                        if (!isMerging) {
                                            primaryId = item.id
                                            mergedTitle = item.title
                                            mergedCategory = item.category.ifBlank {
                                                selectedEntries.firstOrNull { it.category.isNotBlank() }?.category.orEmpty()
                                            }
                                            titleError = null
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val itemIps = VaultEntryCodec.extractIps(item)
                                    if (itemIps.isNotEmpty()) {
                                        Text(
                                            text = itemIps.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                textDirection = TextDirection.Ltr
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = mergedTitle,
                        onValueChange = {
                            mergedTitle = it
                            titleError = null
                        },
                        enabled = !isMerging,
                        label = { Text("عنوان نهایی حساب ادغام‌شده *") },
                        singleLine = true,
                        isError = titleError != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_merge_title_input")
                    )

                    if (!titleError.isNullOrBlank()) {
                        Text(
                            text = titleError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "خلاصه ادغام:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = "• تعداد IP یکتا: ${mergedIpsPreview.size} مورد",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "• مجموع ردیف‌های User/Pass: $mergedPairsCount ردیف",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (mergedNotesPreview.isNotBlank()) {
                                Text(
                                    text = "• توضیحات ادغام‌شده: ${mergedNotesPreview.replace('\n', ' ')}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = !isMerging,
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_vault_merge_btn")
                    ) {
                        Text("انصراف")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        enabled = !isMerging,
                        onClick = { submitMerge() },
                        modifier = Modifier.testTag("confirm_vault_merge_btn")
                    ) {
                        if (isMerging) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("تایید و ادغام", color = accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultDuplicateReviewSheet(
    duplicateGroups: List<DuplicateGroup>,
    allEntries: List<VaultEntryEntity>,
    onDismiss: () -> Unit,
    onSelectGroupForMerge: (List<String>) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val warningTone = cloudTokens.contractSpectrum.warning
    val entryMap = remember(allEntries) { allEntries.associateBy { it.id } }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = warningTone.containerColor,
                        border = BorderStroke(0.8.dp, warningTone.borderColor)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.CallMerge,
                            contentDescription = null,
                            tint = warningTone.indicatorColor,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "بررسی موارد احتمالی تکراری",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${VaultEntryCodec.toPersianDigits(duplicateGroups.size)} گروه احتمالی تکراری شناسایی شد • بدون تغییر خودکار",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_duplicate_review_btn")
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            if (duplicateGroups.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "هیچ مورد احتمالی تکراری در خزانه یافت نشد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                duplicateGroups.forEachIndexed { groupIdx, group ->
                    val groupEntries = remember(group.entryIds, entryMap) {
                        group.entryIds.mapNotNull { entryMap[it] }
                    }
                    if (groupEntries.size >= 2) {
                        CloudSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_duplicate_group_${group.id}"),
                            cornerRadius = 22.dp,
                            elevation = 8.dp,
                            accentBorderColor = warningTone.borderColor
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = warningTone.containerColor,
                                        border = BorderStroke(0.8.dp, warningTone.borderColor)
                                    ) {
                                        Text(
                                            text = group.reasonLabelFa,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = warningTone.contentColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }

                                    Text(
                                        text = "گروه ${VaultEntryCodec.toPersianDigits(groupIdx + 1)} • ${VaultEntryCodec.toPersianDigits(groupEntries.size)} حساب",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        groupEntries.forEachIndexed { itemIdx, item ->
                                            if (itemIdx > 0) {
                                                HorizontalDivider(
                                                    thickness = 0.6.dp,
                                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                                )
                                            }
                                            val itemIps = remember(item.id, item.host, item.ipsJson) {
                                                VaultEntryCodec.extractIps(item)
                                            }
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (item.category.isNotBlank()) {
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = accent.copy(alpha = 0.14f)
                                                        ) {
                                                            Text(
                                                                text = item.category,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = accent,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                if (itemIps.isNotEmpty()) {
                                                    Text(
                                                        text = itemIps.joinToString("  •  "),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            textDirection = TextDirection.Ltr
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                } else {
                                                    Text(
                                                        text = "بدون IP / آدرس ثبت‌شده",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                CloudPillButton(
                                    text = "انتخاب برای ادغام",
                                    icon = Icons.AutoMirrored.Rounded.CallMerge,
                                    containerColor = accent,
                                    isCompact = true,
                                    onClick = {
                                        onSelectGroupForMerge(group.entryIds)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vault_select_duplicate_group_${group.id}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
