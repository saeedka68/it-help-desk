package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.JalaliDate
import com.example.data.local.NoteEntity
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.PersianCalendarUtils
import com.example.ui.theme.LocalCloudTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersianDateTimePickerDialog(
    titleFa: String = "انتخاب زمان یادآور (شمسی)",
    initialMillis: Long?,
    onDismiss: () -> Unit,
    onConfirmMillis: (Long) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val defaultMillis = remember(initialMillis) {
        val now = System.currentTimeMillis()
        if (initialMillis != null && initialMillis > now) {
            initialMillis
        } else {
            now + 60L * 60L * 1000L
        }
    }
    val initialDateTime = remember(defaultMillis) {
        PersianCalendarUtils.epochMillisToJalaliDateTime(defaultMillis)
    }

    var selectedYear by rememberSaveable(defaultMillis) { mutableIntStateOf(initialDateTime.date.year) }
    var selectedMonth by rememberSaveable(defaultMillis) { mutableIntStateOf(initialDateTime.date.month) }
    var selectedDay by rememberSaveable(defaultMillis) { mutableIntStateOf(initialDateTime.date.day) }
    var selectedHour by rememberSaveable(defaultMillis) { mutableIntStateOf(initialDateTime.hour) }
    var selectedMinute by rememberSaveable(defaultMillis) { mutableIntStateOf(initialDateTime.minute) }
    var pastTimeError by remember { mutableStateOf<String?>(null) }

    val maxDaysInMonth = remember(selectedYear, selectedMonth) {
        PersianCalendarUtils.daysInJalaliMonth(selectedYear, selectedMonth)
    }
    val clampedDay = selectedDay.coerceIn(1, maxDaysInMonth)
    val previewDate = JalaliDate(selectedYear, selectedMonth, clampedDay)
    val previewEpoch = remember(previewDate, selectedHour, selectedMinute) {
        PersianCalendarUtils.jalaliDateTimeToEpochMillis(previewDate, selectedHour, selectedMinute)
    }

    fun applyEpochMillis(targetMillis: Long) {
        val dt = PersianCalendarUtils.epochMillisToJalaliDateTime(targetMillis)
        selectedYear = dt.date.year
        selectedMonth = dt.date.month
        selectedDay = dt.date.day
        selectedHour = dt.hour
        selectedMinute = dt.minute
        pastTimeError = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = titleFa,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = PersianCalendarUtils.formatJalaliDateTimeReadable(previewEpoch),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cloudTokens.navNotesAccent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("note_datetime_preview_readable")
                )
                Text(
                    text = PersianCalendarUtils.formatJalaliDateTimeNumeric(previewEpoch),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val now = System.currentTimeMillis()
                    OutlinedButton(
                        onClick = { applyEpochMillis(now + 15L * 60L * 1000L) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("note_preset_15m")
                    ) {
                        Text("۱۵ دقیقه دیگر", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { applyEpochMillis(now + 60L * 60L * 1000L) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("note_preset_1h")
                    ) {
                        Text("۱ ساعت دیگر", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val tomorrow = PersianCalendarUtils.epochMillisToJalali(
                                PersianCalendarUtils.addDaysToMillis(now, 1)
                            )
                            applyEpochMillis(PersianCalendarUtils.jalaliDateTimeToEpochMillis(tomorrow, 9, 0))
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("note_preset_tomorrow")
                    ) {
                        Text("فردا ۰۹:۰۰", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val nextWeek = PersianCalendarUtils.epochMillisToJalali(
                                PersianCalendarUtils.addDaysToMillis(now, 7)
                            )
                            applyEpochMillis(PersianCalendarUtils.jalaliDateTimeToEpochMillis(nextWeek, 9, 0))
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("note_preset_next_week")
                    ) {
                        Text("هفته آینده", style = MaterialTheme.typography.labelSmall)
                    }
                }

                ReminderStepperRow(
                    label = "سال شمسی",
                    valueText = selectedYear.toString(),
                    decrementTag = "note_picker_year_dec",
                    incrementTag = "note_picker_year_inc",
                    onDecrement = {
                        selectedYear = (selectedYear - 1).coerceAtLeast(1350)
                        pastTimeError = null
                    },
                    onIncrement = {
                        selectedYear = (selectedYear + 1).coerceAtMost(1500)
                        pastTimeError = null
                    }
                )

                ReminderStepperRow(
                    label = "ماه",
                    valueText = "${PersianCalendarUtils.monthNamesFa[selectedMonth - 1]} ($selectedMonth)",
                    decrementTag = "note_picker_month_dec",
                    incrementTag = "note_picker_month_inc",
                    onDecrement = {
                        if (selectedMonth > 1) {
                            selectedMonth -= 1
                        } else {
                            selectedMonth = 12
                            selectedYear = (selectedYear - 1).coerceAtLeast(1350)
                        }
                        pastTimeError = null
                    },
                    onIncrement = {
                        if (selectedMonth < 12) {
                            selectedMonth += 1
                        } else {
                            selectedMonth = 1
                            selectedYear = (selectedYear + 1).coerceAtMost(1500)
                        }
                        pastTimeError = null
                    }
                )

                ReminderStepperRow(
                    label = "روز",
                    valueText = "$clampedDay از $maxDaysInMonth",
                    decrementTag = "note_picker_day_dec",
                    incrementTag = "note_picker_day_inc",
                    onDecrement = {
                        selectedDay = if (clampedDay > 1) clampedDay - 1 else maxDaysInMonth
                        pastTimeError = null
                    },
                    onIncrement = {
                        selectedDay = if (clampedDay < maxDaysInMonth) clampedDay + 1 else 1
                        pastTimeError = null
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = cloudTokens.navNotesAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "ساعت و دقیقه (۲۴ ساعته)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                ReminderStepperRow(
                    label = "ساعت",
                    valueText = "%02d".format(selectedHour),
                    decrementTag = "note_picker_hour_dec",
                    incrementTag = "note_picker_hour_inc",
                    onDecrement = {
                        selectedHour = if (selectedHour > 0) selectedHour - 1 else 23
                        pastTimeError = null
                    },
                    onIncrement = {
                        selectedHour = if (selectedHour < 23) selectedHour + 1 else 0
                        pastTimeError = null
                    }
                )

                ReminderStepperRow(
                    label = "دقیقه",
                    valueText = "%02d".format(selectedMinute),
                    decrementTag = "note_picker_minute_dec",
                    incrementTag = "note_picker_minute_inc",
                    onDecrement = {
                        selectedMinute = if (selectedMinute > 0) selectedMinute - 1 else 59
                        pastTimeError = null
                    },
                    onIncrement = {
                        selectedMinute = if (selectedMinute < 59) selectedMinute + 1 else 0
                        pastTimeError = null
                    }
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(0, 15, 30, 45).forEach { minutePreset ->
                        FilterChip(
                            selected = selectedMinute == minutePreset,
                            onClick = {
                                selectedMinute = minutePreset
                                pastTimeError = null
                            },
                            label = { Text(":%02d".format(minutePreset), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                pastTimeError?.let { errorMsg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_datetime_past_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    if (previewEpoch <= now) {
                        pastTimeError = "زمان انتخاب‌شده در گذشته است. لطفاً تاریخ و ساعت آینده را انتخاب کنید."
                    } else {
                        onConfirmMillis(previewEpoch)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = cloudTokens.navNotesAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("note_datetime_confirm_btn")
            ) {
                Text("تایید زمان یادآور")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("note_datetime_cancel_btn")
            ) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun ReminderStepperRow(
    label: String,
    valueText: String,
    decrementTag: String,
    incrementTag: String,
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
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(68.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(decrementTag)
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
                    modifier = Modifier.widthIn(min = 84.dp)
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(incrementTag)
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

@Composable
fun ActiveNoteRemindersDialog(
    notesWithReminders: List<NoteEntity>,
    onToggleReminder: (NoteEntity, Boolean) -> Unit,
    onOpenNote: (NoteEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val sortedReminders = remember(notesWithReminders) {
        notesWithReminders
            .filter { it.reminderAtMillis != null }
            .sortedWith(
                compareByDescending<NoteEntity> { it.isReminderActive }
                    .thenBy { it.reminderAtMillis ?: Long.MAX_VALUE }
            )
    }
    val activeCount = remember(sortedReminders) {
        sortedReminders.count { it.isReminderActive }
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
                    .heightIn(max = 620.dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = cloudTokens.cloudSurface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = cloudTokens.navNotesAccent.copy(alpha = 0.16f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = cloudTokens.navNotesAccent,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "یادآورهای یادداشت‌ها",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$activeCount یادآور فعال از ${sortedReminders.size} مورد زمان‌بندی‌شده",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_active_reminders_sheet")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "بستن پنجره یادآورها"
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    if (sortedReminders.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "هنوز یادآوری برای یادداشت‌ها تنظیم نشده است",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "هنگام ایجاد یا ویرایش هر یادداشت می‌توانید تاریخ شمسی، ساعت و تکرار آن را تنظیم کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 16.dp,
                                vertical = 12.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = sortedReminders,
                                key = { it.id }
                            ) { note ->
                                ActiveReminderItemRow(
                                    note = note,
                                    onToggle = { checked -> onToggleReminder(note, checked) },
                                    onClick = { onOpenNote(note) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun ActiveReminderItemRow(
    note: NoteEntity,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val triggerAt = note.reminderAtMillis ?: return
    val repeat = NoteRepeatInterval.normalize(note.repeatInterval)
    val accent = if (note.isReminderActive) cloudTokens.navNotesAccent else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(
            alpha = if (note.isReminderActive) 0.72f else 0.42f
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (note.isReminderActive) {
                cloudTokens.navNotesAccent.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        shadowElevation = if (note.isReminderActive) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("active_reminder_item_${note.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = note.title.ifBlank { "یادداشت بدون عنوان" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val preview = note.content.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                if (preview.isNotEmpty()) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.12f),
                        border = BorderStroke(0.7.dp, accent.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (note.isReminderActive) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = PersianCalendarUtils.formatJalaliDateTimeReadable(triggerAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (repeat != NoteRepeatInterval.NONE) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Repeat,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = NoteRepeatInterval.labelFa(repeat),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            Switch(
                checked = note.isReminderActive,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("active_reminder_switch_${note.id}")
            )
        }
    }
}
