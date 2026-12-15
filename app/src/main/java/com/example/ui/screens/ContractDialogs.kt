package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.JalaliDate
import com.example.data.local.PersianCalendarUtils
import com.example.ui.ContractDisplayItem
import com.example.ui.ContractEditorFormState
import com.example.ui.ContractPriorityEngine
import com.example.ui.ContractUrgencyLevel
import com.example.ui.components.CloudFormHeaderBar
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContractEditorDialog(
    form: ContractEditorFormState,
    isSaving: Boolean = false,
    isPickingAttachment: Boolean = false,
    onUpdateForm: ((ContractEditorFormState) -> ContractEditorFormState) -> Unit,
    onPickDocuments: () -> Unit = {},
    onPickGalleryImages: () -> Unit = {},
    onCaptureCamera: () -> Unit = {},
    onOpenAttachment: (ContractAttachmentItem) -> Unit = {},
    onRemoveAttachment: (ContractAttachmentItem) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val scope = rememberCoroutineScope()
    val formScrollState = rememberScrollState()
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var pickingStartDate by rememberSaveable { mutableStateOf(false) }
    var pickingEndDate by rememberSaveable { mutableStateOf(false) }
    var hasAttemptedSubmit by rememberSaveable(form.editingContractId) { mutableStateOf(false) }
    val validation = remember(
        form.title,
        form.startDateMillis,
        form.endDateMillis,
        form.autoNotify,
        form.reminderDaysText
    ) {
        ContractPriorityEngine.validateForm(form)
    }
    val visibleValidationError = if (hasAttemptedSubmit) validation.firstError else null

    fun requestClose() {
        if (form.hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    fun attemptSave() {
        hasAttemptedSubmit = true
        if (validation.isValid && !isSaving) {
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
                Text("تغییرات واردشده در فرم قرارداد هنوز ذخیره نشده‌اند. آیا می‌خواهید بدون ذخیره خارج شوید؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier.testTag("contract_discard_confirm_btn")
                ) {
                    Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.testTag("contract_discard_stay_btn")
                ) {
                    Text("ماندن و ادامه")
                }
            }
        )
    }

    if (pickingStartDate) {
        PersianDatePickerDialog(
            titleFa = "انتخاب تاریخ شروع (شمسی)",
            initialMillis = form.startDateMillis,
            onDismiss = { pickingStartDate = false },
            onConfirmMillis = { millis ->
                pickingStartDate = false
                onUpdateForm { state ->
                    val adjustedEnd = if (state.endDateMillis < millis) {
                        PersianCalendarUtils.addOneJalaliYearToMillis(millis)
                    } else {
                        state.endDateMillis
                    }
                    state.copy(startDateMillis = millis, endDateMillis = adjustedEnd)
                }
            }
        )
    }

    if (pickingEndDate) {
        PersianDatePickerDialog(
            titleFa = "انتخاب تاریخ اتمام (شمسی)",
            initialMillis = form.endDateMillis,
            onDismiss = { pickingEndDate = false },
            onConfirmMillis = { millis ->
                pickingEndDate = false
                onUpdateForm { it.copy(endDateMillis = millis) }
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
                    // 1. Pinned Top Header with Reusable Green Checkmark + Close (X)
                    CloudFormHeaderBar(
                        title = if (form.isEditing) "ویرایش قرارداد" else "ثبت قرارداد جدید",
                        onSave = { attemptSave() },
                        onClose = { if (!isSaving) requestClose() },
                        saveContentDescription = if (form.isEditing) "ذخیره تغییرات" else "ذخیره قرارداد",
                        closeContentDescription = "بستن فرم قرارداد",
                        isSaving = isSaving,
                        saveEnabled = !isSaving,
                        closeEnabled = !isSaving,
                        saveTestTag = "contract_header_save_btn",
                        closeTestTag = "contract_editor_close_btn",
                        modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    // 2. Scrollable Form Body (never pushes Save bar off-screen or under keyboard)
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
                            label = { Text("عنوان قرارداد *") },
                            placeholder = { Text("مثال: پشتیبانی فایروال و شبکه مرکزی") },
                            isError = showTitleError,
                            supportingText = if (showTitleError) {
                                { Text(validation.titleError.orEmpty()) }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contract_input_title")
                        )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = form.partyOrVendor,
                            onValueChange = { v -> onUpdateForm { it.copy(partyOrVendor = v) } },
                            label = { Text("طرف قرارداد / شرکت") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contract_input_vendor")
                        )
                        OutlinedTextField(
                            value = form.contractCode,
                            onValueChange = { v -> onUpdateForm { it.copy(contractCode = v) } },
                            label = { Text("شماره قرارداد") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("contract_input_code")
                        )
                    }

                    OutlinedTextField(
                        value = form.category,
                        onValueChange = { v -> onUpdateForm { it.copy(category = v) } },
                        label = { Text("دسته‌بندی") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contract_input_category")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ContractPriorityEngine.presetCategories.forEach { preset ->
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

                    // Start & End Shamsi Date Pickers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { pickingStartDate = true }
                                .testTag("contract_pick_start_date"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "تاریخ شروع (شمسی)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = PersianCalendarUtils.formatJalaliNumeric(form.startDateMillis),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        val showDateError = hasAttemptedSubmit && validation.dateError != null
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { pickingEndDate = true }
                                .testTag("contract_pick_end_date"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (showDateError) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.2.dp,
                                if (showDateError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EventAvailable,
                                        contentDescription = null,
                                        tint = if (showDateError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "تاریخ اتمام (شمسی) *",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (showDateError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = PersianCalendarUtils.formatJalaliNumeric(form.endDateMillis),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (hasAttemptedSubmit && validation.dateError != null) {
                        Text(
                            text = validation.dateError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // Quick End Date Presets from Start Date
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val baseStart = remember(form.startDateMillis) {
                            PersianCalendarUtils.epochMillisToJalali(form.startDateMillis)
                        }
                        listOf(
                            "۳ ماهه" to 3,
                            "۶ ماهه" to 6,
                            "۱ ساله" to 12,
                            "۲ ساله" to 24
                        ).forEach { (label, months) ->
                            OutlinedButton(
                                onClick = {
                                    val target = PersianCalendarUtils.addJalaliMonths(baseStart, months)
                                    val targetMillis = PersianCalendarUtils.jalaliToStartOfDayMillis(target)
                                    onUpdateForm { it.copy(endDateMillis = targetMillis) }
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("مدت $label", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // Reminder Window + WorkManager Toggle
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            0.8.dp,
                            if (hasAttemptedSubmit && validation.reminderError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = "یادآوری خودکار سررسید",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (form.autoNotify) {
                                                "اعلان پس‌زمینه از ${form.reminderDaysBefore} روز مانده به اتمام"
                                            } else {
                                                "یادآوری پس‌زمینه برای این قرارداد خاموش است"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = form.autoNotify,
                                    onCheckedChange = { checked ->
                                        onUpdateForm { it.copy(autoNotify = checked) }
                                    }
                                )
                            }

                            if (form.autoNotify) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(7, 15, 30, 60, 90).forEach { days ->
                                        FilterChip(
                                            selected = form.reminderDaysText.trim() == days.toString(),
                                            onClick = {
                                                onUpdateForm {
                                                    it.copy(
                                                        reminderDaysBefore = days,
                                                        reminderDaysText = days.toString()
                                                    )
                                                }
                                            },
                                            label = { Text("$days روز قبل", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                val showReminderError = hasAttemptedSubmit && validation.reminderError != null
                                OutlinedTextField(
                                    value = form.reminderDaysText,
                                    onValueChange = { raw ->
                                        val digitsOnly = raw.filter { it.isDigit() }.take(4)
                                        onUpdateForm {
                                            it.copy(
                                                reminderDaysText = digitsOnly,
                                                reminderDaysBefore = digitsOnly.toIntOrNull() ?: it.reminderDaysBefore
                                            )
                                        }
                                    },
                                    label = { Text("تعداد روز یادآوری قبل از اتمام (۰ تا ۳۶۵)") },
                                    singleLine = true,
                                    isError = showReminderError,
                                    supportingText = if (showReminderError) {
                                        { Text(validation.reminderError.orEmpty()) }
                                    } else {
                                        null
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("contract_input_reminder_days")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = form.notes,
                        onValueChange = { v -> onUpdateForm { it.copy(notes = v) } },
                        label = { Text("توضیحات و شرایط تمدید") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contract_input_notes")
                    )

                    ContractAttachmentsSection(
                        attachments = form.attachments,
                        allowAddControls = true,
                        isPickingAttachment = isPickingAttachment,
                        onPickDocuments = onPickDocuments,
                        onPickGalleryImages = onPickGalleryImages,
                        onCaptureCamera = onCaptureCamera,
                        onOpenAttachment = onOpenAttachment,
                        onRemoveAttachment = onRemoveAttachment
                    )
                    }

                    // 3. Pinned Sticky Bottom Bar (always accessible above keyboard & scroll)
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
                                        .testTag("contract_validation_error_banner")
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
                                    onClick = { if (!isSaving) requestClose() },
                                    enabled = !isSaving,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Text("انصراف")
                                }
                                Button(
                                    onClick = { attemptSave() },
                                    enabled = !isSaving,
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("contract_save_btn")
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
                                            text = if (form.isEditing) "ذخیره تغییرات" else "ذخیره قرارداد",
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

@Composable
fun ContractDetailDialog(
    item: ContractDisplayItem,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onRenewOneYear: () -> Unit,
    onOpenAttachment: (ContractAttachmentItem) -> Unit,
    onRemoveAttachment: (ContractAttachmentItem) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val spectrum = cloudTokens.contractSpectrum
    val contract = item.contract
    val tone = when (item.urgency) {
        ContractUrgencyLevel.EXPIRED -> spectrum.expired
        ContractUrgencyLevel.CRITICAL_RED -> spectrum.critical
        ContractUrgencyLevel.WARNING_ORANGE -> spectrum.warning
        ContractUrgencyLevel.CAUTION_YELLOW -> spectrum.caution
        ContractUrgencyLevel.SAFE_GREEN -> spectrum.safe
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .testTag("contract_detail_dialog"),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = cloudTokens.cloudSurface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = contract.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (contract.partyOrVendor.isNotBlank() || contract.contractCode.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (contract.partyOrVendor.isNotBlank()) {
                                        Icon(
                                            imageVector = Icons.Rounded.Business,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = contract.partyOrVendor,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (contract.contractCode.isNotBlank()) {
                                        Text(
                                            text = "• کد: ${contract.contractCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("contract_detail_edit_icon_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "ویرایش قرارداد",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("contract_detail_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "بستن جزئیات قرارداد"
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (contract.category.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "دسته‌بندی: ${contract.category}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tone.containerColor,
                            border = BorderStroke(1.dp, tone.borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = tone.contentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = item.remainingLabelFa,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tone.contentColor
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = null,
                                            tint = tone.contentColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "اتمام: ${item.endJalaliNumeric}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tone.contentColor
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(tone.contentColor.copy(alpha = 0.18f))
                                ) {
                                    val barFraction = item.progressSafetyFraction.coerceIn(0.06f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(barFraction)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(tone.indicatorColor, tone.borderColor)
                                                )
                                            )
                                    )
                                }

                                Text(
                                    text = "شروع: ${PersianCalendarUtils.formatJalaliReadable(contract.startDateMillis)} (${item.startJalaliNumeric})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tone.contentColor
                                )
                                Text(
                                    text = "پایان: ${item.endJalaliReadable} (${item.endJalaliNumeric})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tone.contentColor
                                )
                                Text(
                                    text = if (contract.autoNotify) {
                                        "یادآوری خودکار فعال: از ${contract.reminderDaysBefore} روز قبل"
                                    } else {
                                        "یادآوری خودکار غیرفعال"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tone.contentColor.copy(alpha = 0.9f)
                                )
                            }
                        }

                        if (contract.notes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cloudTokens.cloudSurfaceElevated,
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "توضیحات و شرایط تمدید",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = contract.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        ContractAttachmentsSection(
                            attachments = item.attachments,
                            allowAddControls = false,
                            onOpenAttachment = onOpenAttachment,
                            onRemoveAttachment = onRemoveAttachment
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Surface(
                        color = cloudTokens.cloudSurfaceElevated,
                        tonalElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onRenewOneYear,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("contract_detail_renew_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Autorenew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تمدید ۱ ساله")
                            }

                            Button(
                                onClick = onEdit,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("contract_detail_edit_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ویرایش و افزودن ضمیمه")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersianDatePickerDialog(
    titleFa: String,
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirmMillis: (Long) -> Unit
) {
    val initialDate = remember(initialMillis) {
        PersianCalendarUtils.epochMillisToJalali(initialMillis)
    }
    var selectedYear by rememberSaveable(initialMillis) { mutableIntStateOf(initialDate.year) }
    var selectedMonth by rememberSaveable(initialMillis) { mutableIntStateOf(initialDate.month) }
    var selectedDay by rememberSaveable(initialMillis) { mutableIntStateOf(initialDate.day) }

    val maxDaysInMonth = remember(selectedYear, selectedMonth) {
        PersianCalendarUtils.daysInJalaliMonth(selectedYear, selectedMonth)
    }
    val clampedDay = selectedDay.coerceIn(1, maxDaysInMonth)
    val previewDate = JalaliDate(selectedYear, selectedMonth, clampedDay)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = titleFa, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "${PersianCalendarUtils.formatJalaliReadable(previewDate)}  •  ${PersianCalendarUtils.formatJalaliNumeric(previewDate)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick jump presets relative to today
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val today = remember {
                        PersianCalendarUtils.epochMillisToJalali(System.currentTimeMillis())
                    }
                    listOf(
                        "امروز" to today,
                        "+۱ ماه" to PersianCalendarUtils.addJalaliMonths(today, 1),
                        "+۶ ماه" to PersianCalendarUtils.addJalaliMonths(today, 6),
                        "+۱ سال" to PersianCalendarUtils.addJalaliYears(today, 1)
                    ).forEach { (label, date) ->
                        OutlinedButton(
                            onClick = {
                                selectedYear = date.year
                                selectedMonth = date.month
                                selectedDay = date.day
                            },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Year selector
                JalaliStepperRow(
                    label = "سال شمسی",
                    valueText = selectedYear.toString(),
                    onDecrement = { selectedYear = (selectedYear - 1).coerceAtLeast(1350) },
                    onIncrement = { selectedYear = (selectedYear + 1).coerceAtMost(1500) }
                )

                // Month selector
                JalaliStepperRow(
                    label = "ماه",
                    valueText = "${PersianCalendarUtils.monthNamesFa[selectedMonth - 1]} ($selectedMonth)",
                    onDecrement = {
                        if (selectedMonth > 1) {
                            selectedMonth -= 1
                        } else {
                            selectedMonth = 12
                            selectedYear = (selectedYear - 1).coerceAtLeast(1350)
                        }
                    },
                    onIncrement = {
                        if (selectedMonth < 12) {
                            selectedMonth += 1
                        } else {
                            selectedMonth = 1
                            selectedYear = (selectedYear + 1).coerceAtMost(1500)
                        }
                    }
                )

                // Day selector
                JalaliStepperRow(
                    label = "روز",
                    valueText = "$clampedDay از $maxDaysInMonth",
                    onDecrement = {
                        selectedDay = if (clampedDay > 1) clampedDay - 1 else maxDaysInMonth
                    },
                    onIncrement = {
                        selectedDay = if (clampedDay < maxDaysInMonth) clampedDay + 1 else 1
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalMillis = PersianCalendarUtils.jalaliToStartOfDayMillis(previewDate)
                    onConfirmMillis(finalMillis)
                },
                modifier = Modifier.testTag("persian_date_confirm_btn")
            ) {
                Text("تایید تاریخ")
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
private fun JalaliStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(72.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "کاهش $label"
                    )
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(min = 90.dp)
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "افزایش $label"
                    )
                }
            }
        }
    }
}
