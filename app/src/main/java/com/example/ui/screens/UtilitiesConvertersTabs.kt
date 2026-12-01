package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.BandwidthUnit
import com.example.data.DataSizeUnit
import com.example.data.NumberBase
import com.example.data.local.JalaliDate
import com.example.data.local.PersianCalendarUtils
import com.example.ui.ConverterUiState
import com.example.ui.DateConverterUiState
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens

// ---------------------------------------------------------------------------
// Mini-Tool 3: Base & Data/Bandwidth Unit Converter
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BaseAndUnitConverterSection(
    state: ConverterUiState,
    accentColor: Color,
    onBaseInputChange: (String, NumberBase) -> Unit,
    onStorageInputChange: (String, DataSizeUnit, Boolean) -> Unit,
    onBandwidthInputChange: (String, BandwidthUnit) -> Unit,
    onCopyValue: (String, String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Card 1: Decimal / Binary / Hex
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "مبدل آنی مبنای اعداد (Dec / Bin / Hex)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NumberBase.entries.forEach { base ->
                        FilterChip(
                            selected = state.activeBase == base,
                            onClick = {
                                val nextSeed = when (base) {
                                    NumberBase.DECIMAL -> state.baseResult.decimal
                                    NumberBase.BINARY -> state.baseResult.binary
                                    NumberBase.HEXADECIMAL -> state.baseResult.hexadecimal
                                }
                                onBaseInputChange(nextSeed.ifEmpty { state.baseInput }, base)
                            },
                            label = { Text(base.labelFa) },
                            modifier = Modifier.testTag("base_chip_${base.name.lowercase()}")
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = state.baseInput,
                        onValueChange = { onBaseInputChange(it, state.activeBase) },
                        label = { Text("Input (${state.activeBase.name})") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (state.activeBase == NumberBase.HEXADECIMAL) {
                                KeyboardType.Ascii
                            } else {
                                KeyboardType.Number
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("base_converter_input")
                    )
                }

                if (state.baseResult.errorFa != null) {
                    Text(
                        text = state.baseResult.errorFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    BaseOutputRow(
                        label = "ده‌دهی (Decimal)",
                        value = state.baseResult.decimal,
                        accentColor = accentColor,
                        testTag = "base_output_decimal",
                        onCopy = { onCopyValue("عدد ده‌دهی", state.baseResult.decimal) }
                    )
                    BaseOutputRow(
                        label = "دودویی (Binary)",
                        value = state.baseResult.binary,
                        accentColor = accentColor,
                        testTag = "base_output_binary",
                        onCopy = { onCopyValue("عدد باینری", state.baseResult.binary) }
                    )
                    BaseOutputRow(
                        label = "شانزده‌شانزدهی (Hex)",
                        value = state.baseResult.hexadecimal,
                        accentColor = accentColor,
                        testTag = "base_output_hex",
                        onCopy = { onCopyValue("عدد هگز", state.baseResult.hexadecimal) }
                    )
                }
            }
        }

        // Card 2: Data Size Converter (KB, MB, GB, TB)
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مبدل حجم داده (KB / MB / GB / TB)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.useBinary1024) "مبنای باینری (۱۰۲۴)" else "مبنای دهی SI (۱۰۰۰)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.useBinary1024,
                        onCheckedChange = { binary ->
                            onStorageInputChange(state.storageInput, state.storageUnit, binary)
                        },
                        modifier = Modifier.testTag("storage_binary_mode_switch")
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = state.storageInput,
                        onValueChange = { onStorageInputChange(it, state.storageUnit, state.useBinary1024) },
                        label = { Text("Size Value (${state.storageUnit.code})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storage_size_input")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DataSizeUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = state.storageUnit == unit,
                            onClick = { onStorageInputChange(state.storageInput, unit, state.useBinary1024) },
                            label = { Text("${unit.code} (${unit.labelFa})") },
                            modifier = Modifier.testTag("storage_unit_chip_${unit.code.lowercase()}")
                        )
                    }
                }

                if (state.storageErrorFa != null) {
                    Text(
                        text = state.storageErrorFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DataSizeUnit.entries.forEach { unit ->
                            val value = state.storageResults[unit].orEmpty()
                            BaseOutputRow(
                                label = "${unit.code} • ${unit.labelFa}",
                                value = value,
                                accentColor = accentColor,
                                testTag = "storage_result_${unit.code.lowercase()}",
                                onCopy = { onCopyValue(unit.code, "$value ${unit.code}") }
                            )
                        }
                    }
                }
            }
        }

        // Card 3: Bandwidth Converter (Mbps <-> MB/s, Kbps, Gbps)
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "مبدل پهنای باند و سرعت انتقال (Mbps / MB/s)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "نسبت استاندارد شبکه: هر ۱ مگابایت بر ثانیه (MB/s) برابر ۸ مگابیت بر ثانیه (Mbps) است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = state.bandwidthInput,
                        onValueChange = { onBandwidthInputChange(it, state.bandwidthUnit) },
                        label = { Text("Speed Value (${state.bandwidthUnit.code})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bandwidth_input")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BandwidthUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = state.bandwidthUnit == unit,
                            onClick = { onBandwidthInputChange(state.bandwidthInput, unit) },
                            label = { Text(unit.code) },
                            modifier = Modifier.testTag("bandwidth_chip_${unit.name.lowercase()}")
                        )
                    }
                }

                if (state.bandwidthErrorFa != null) {
                    Text(
                        text = state.bandwidthErrorFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    BandwidthUnit.entries.forEach { unit ->
                        val value = state.bandwidthResults[unit].orEmpty()
                        BaseOutputRow(
                            label = "${unit.code} • ${unit.labelFa}",
                            value = value,
                            accentColor = accentColor,
                            testTag = "bandwidth_result_${unit.name.lowercase()}",
                            onCopy = { onCopyValue(unit.code, "$value ${unit.code}") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BaseOutputRow(
    label: String,
    value: String,
    accentColor: Color,
    testTag: String,
    onCopy: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cloudTokens.cloudSurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = value.ifEmpty { "---" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag(testTag)
                    )
                }
            }
            IconButton(
                onClick = onCopy,
                enabled = value.isNotEmpty(),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "کپی $label",
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Mini-Tool 4: Jalali / Gregorian Date Converter & Days Difference
// ---------------------------------------------------------------------------

@Composable
fun DateConverterToolSection(
    state: DateConverterUiState,
    accentColor: Color,
    onJalaliInputChange: (String?, String?, String?) -> Unit,
    onGregorianInputChange: (String?, String?, String?) -> Unit,
    onSetToday: () -> Unit,
    onDiffDatesChange: (JalaliDate?, JalaliDate?) -> Unit,
    formatDaysDifferenceFa: (Long) -> String,
    onCopyDate: (String, String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    if (pickingStart) {
        PersianDatePickerDialog(
            titleFa = "انتخاب تاریخ اول (شمسی)",
            initialMillis = PersianCalendarUtils.jalaliToStartOfDayMillis(state.diffStartDate),
            onDismiss = { pickingStart = false },
            onConfirmMillis = { millis ->
                pickingStart = false
                onDiffDatesChange(PersianCalendarUtils.epochMillisToJalali(millis), null)
            }
        )
    }

    if (pickingEnd) {
        PersianDatePickerDialog(
            titleFa = "انتخاب تاریخ دوم (شمسی)",
            initialMillis = PersianCalendarUtils.jalaliToStartOfDayMillis(state.diffEndDate),
            onDismiss = { pickingEnd = false },
            onConfirmMillis = { millis ->
                pickingEnd = false
                onDiffDatesChange(null, PersianCalendarUtils.epochMillisToJalali(millis))
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Jalali -> Gregorian
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تبدیل شمسی به میلادی",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = onSetToday,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("date_conv_today_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Today,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تاریخ امروز")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.jYearInput,
                        onValueChange = { onJalaliInputChange(it, null, null) },
                        label = { Text("سال شمسی") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("date_conv_jalali_year")
                    )
                    OutlinedTextField(
                        value = state.jMonthInput,
                        onValueChange = { onJalaliInputChange(null, it, null) },
                        label = { Text("ماه") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("date_conv_jalali_month")
                    )
                    OutlinedTextField(
                        value = state.jDayInput,
                        onValueChange = { onJalaliInputChange(null, null, it) },
                        label = { Text("روز") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("date_conv_jalali_day")
                    )
                }

                if (state.jalaliErrorFa != null) {
                    Text(
                        text = state.jalaliErrorFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = accentColor.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.10f),
                        border = BorderStroke(0.9.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "${state.jalaliToGregorianWeekdayFa} • ${state.jalaliToReadableFa}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = state.jalaliToGregorianIso,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor,
                                        modifier = Modifier.testTag("date_conv_jalali_to_greg_result")
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onCopyDate("تاریخ میلادی", state.jalaliToGregorianIso)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "کپی تاریخ میلادی",
                                    tint = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Gregorian -> Jalali
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "تبدیل میلادی به شمسی",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.gYearInput,
                            onValueChange = { onGregorianInputChange(it, null, null) },
                            label = { Text("Year") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("date_conv_greg_year")
                        )
                        OutlinedTextField(
                            value = state.gMonthInput,
                            onValueChange = { onGregorianInputChange(null, it, null) },
                            label = { Text("Month") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("date_conv_greg_month")
                        )
                        OutlinedTextField(
                            value = state.gDayInput,
                            onValueChange = { onGregorianInputChange(null, null, it) },
                            label = { Text("Day") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("date_conv_greg_day")
                        )
                    }
                }

                if (state.gregorianErrorFa != null) {
                    Text(
                        text = state.gregorianErrorFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = accentColor.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.10f),
                        border = BorderStroke(0.9.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "${state.gregorianWeekdayFa} • ${state.gregorianToJalaliReadableFa}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = state.gregorianToJalaliFa,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    modifier = Modifier.testTag("date_conv_greg_to_jalali_result")
                                )
                            }
                            IconButton(
                                onClick = {
                                    onCopyDate("تاریخ شمسی", state.gregorianToJalaliFa)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "کپی تاریخ شمسی",
                                    tint = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Days Between Two Dates
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "محاسبه فاصله دو تاریخ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DatePickSummaryButton(
                        label = "تاریخ اول",
                        date = state.diffStartDate,
                        onClick = { pickingStart = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("date_diff_pick_start_btn")
                    )
                    DatePickSummaryButton(
                        label = "تاریخ دوم",
                        date = state.diffEndDate,
                        onClick = { pickingEnd = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("date_diff_pick_end_btn")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cloudTokens.cloudSurfaceElevated,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatDaysDifferenceFa(state.daysDifference),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("date_diff_result_text")
                    )
                }
            }
        }
    }
}

@Composable
private fun DatePickSummaryButton(
    label: String,
    date: JalaliDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cloudTokens.cloudSurfaceElevated,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = PersianCalendarUtils.toPersianDigits(
                        PersianCalendarUtils.formatJalaliNumeric(date)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
