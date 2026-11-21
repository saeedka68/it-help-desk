package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AttachmentStorage
import com.example.data.local.TopologyMapEntity
import com.example.ui.TopologyEditorFormState
import com.example.ui.TopologyValidator
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopologyEditorDialog(
    form: TopologyEditorFormState,
    isPickingFile: Boolean,
    isSaving: Boolean,
    onUpdateForm: ((TopologyEditorFormState) -> TopologyEditorFormState) -> Unit,
    onPickDocument: () -> Unit,
    onDismissAndCleanup: () -> Unit,
    onSave: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val scope = rememberCoroutineScope()
    val formScrollState = rememberScrollState()
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var hasAttemptedSubmit by rememberSaveable(form.editingId) { mutableStateOf(false) }

    val validation = remember(form.title, form.filePath, form.fileType) {
        TopologyValidator.validateForm(form)
    }
    val visibleValidationError = if (hasAttemptedSubmit) validation.firstError else null

    fun requestClose() {
        if (isSaving || isPickingFile) return
        if (form.hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismissAndCleanup()
        }
    }

    fun attemptSave() {
        hasAttemptedSubmit = true
        if (validation.isValid && !isSaving && !isPickingFile) {
            onSave()
        } else if (validation.titleError != null) {
            scope.launch { formScrollState.animateScrollTo(0) }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("تغییرات ذخیره نشده است") },
            text = {
                Text("تغییرات واردشده برای نقشه توپولوژی هنوز ذخیره نشده‌اند. آیا می‌خواهید بدون ذخیره خارج شوید؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismissAndCleanup()
                    },
                    modifier = Modifier.testTag("topology_discard_confirm_btn")
                ) {
                    Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.testTag("topology_discard_stay_btn")
                ) {
                    Text("ماندن و ادامه")
                }
            }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = cloudTokens.cloudSurface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 1. Pinned Top Header with Green Checkmark Save beside Close (X)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (form.isEditing) "ویرایش نقشه توپولوژی" else "افزودن نقشه توپولوژی",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val greenTone = cloudTokens.contractSpectrum.safe
                            Surface(
                                shape = CircleShape,
                                color = greenTone.containerColor,
                                border = BorderStroke(1.2.dp, greenTone.borderColor)
                            ) {
                                IconButton(
                                    onClick = { attemptSave() },
                                    enabled = !isSaving && !isPickingFile,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topology_header_save_btn")
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = greenTone.contentColor
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = if (form.isEditing) "ذخیره تغییرات نقشه" else "ذخیره نقشه توپولوژی",
                                            tint = greenTone.contentColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { requestClose() },
                                enabled = !isSaving && !isPickingFile,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topology_editor_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "بستن فرم نقشه"
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    // 2. Scrollable Form Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(formScrollState)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val showTitleError = hasAttemptedSubmit && validation.titleError != null
                        OutlinedTextField(
                            value = form.title,
                            onValueChange = { v -> onUpdateForm { it.copy(title = v) } },
                            label = { Text("عنوان نقشه *") },
                            placeholder = { Text("مثال: توپولوژی رک مرکزی و VLAN شعب") },
                            isError = showTitleError,
                            supportingText = if (showTitleError) {
                                { Text(validation.titleError.orEmpty()) }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topology_input_title")
                        )

                        OutlinedTextField(
                            value = form.category,
                            onValueChange = { v -> onUpdateForm { it.copy(category = v) } },
                            label = { Text("دسته‌بندی") },
                            placeholder = { Text("توپولوژی فیزیکی، VLAN، شعب یا دیتاسنتر...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topology_input_category")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TopologyValidator.presetCategories.forEach { preset ->
                                FilterChip(
                                    selected = form.category.equals(preset, ignoreCase = true),
                                    onClick = {
                                        onUpdateForm {
                                            it.copy(category = if (it.category == preset) "" else preset)
                                        }
                                    },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        // File Picker Card
                        val showFileError = hasAttemptedSubmit && validation.fileError != null
                        val hasFile = form.filePath.isNotBlank() && form.fileType.isNotBlank()
                        val isPdf = form.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true)

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = when {
                                showFileError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                                hasFile -> cloudTokens.navTopologyAccent.copy(alpha = if (cloudTokens.isDark) 0.16f else 0.08f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = 1.2.dp,
                                color = when {
                                    showFileError -> MaterialTheme.colorScheme.error
                                    hasFile -> cloudTokens.navTopologyAccent
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            !hasFile -> Icons.Rounded.UploadFile
                                            isPdf -> Icons.Rounded.PictureAsPdf
                                            else -> Icons.Rounded.Image
                                        },
                                        contentDescription = null,
                                        tint = if (showFileError) MaterialTheme.colorScheme.error else cloudTokens.navTopologyAccent,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hasFile) "فایل نقشه آماده است *" else "انتخاب فایل نقشه (تصویر یا PDF) *",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (hasFile) {
                                                val typeLabel = if (isPdf) "PDF" else "تصویر"
                                                val sizeLabel = if (form.pickedFileSizeBytes > 0L) {
                                                    " • ${AttachmentStorage.formatFileSize(form.pickedFileSizeBytes)}"
                                                } else {
                                                    ""
                                                }
                                                "${form.pickedFileName.ifBlank { "فایل انتخاب‌شده" }} ($typeLabel$sizeLabel)"
                                            } else {
                                                "فرمت‌های مجاز: PNG، JPG، WEBP یا PDF (کپی خودکار در حافظه امن اپ)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (hasFile) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = cloudTokens.contractSpectrum.safe.indicatorColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = onPickDocument,
                                    enabled = !isPickingFile && !isSaving,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("topology_pick_file_btn")
                                ) {
                                    if (isPickingFile) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("در حال کپی به حافظه داخلی...")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.UploadFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (hasFile) "تغییر فایل نقشه" else "انتخاب تصویر یا PDF")
                                    }
                                }

                                if (showFileError) {
                                    Text(
                                        text = validation.fileError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = form.description,
                            onValueChange = { v -> onUpdateForm { it.copy(description = v) } },
                            label = { Text("توضیحات فنی نقشه") },
                            placeholder = { Text("مثال: رنج IPها، شماره‌های VLAN، لینک‌های فیبر و گیت‌وی‌ها...") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topology_input_description")
                        )
                    }

                    // 3. Sticky Bottom Action Bar + Error Banner
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Surface(
                        color = cloudTokens.cloudSurfaceElevated,
                        tonalElevation = 4.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            visibleValidationError?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("topology_validation_error_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { requestClose() },
                                    enabled = !isSaving && !isPickingFile,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Text("انصراف")
                                }
                                Button(
                                    onClick = { attemptSave() },
                                    enabled = !isSaving && !isPickingFile,
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("topology_save_btn")
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("در حال ذخیره...")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Save,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (form.isEditing) "ذخیره تغییرات" else "ذخیره نقشه",
                                            fontWeight = FontWeight.Bold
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
