package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.BandwidthUnit
import com.example.data.CalculatorHistoryItem
import com.example.data.DataSizeUnit
import com.example.data.NumberBase
import com.example.data.PasswordGeneratorOptions
import com.example.data.PasswordStrengthLevel
import com.example.data.ReferenceFilter
import com.example.data.ReferenceItemUi
import com.example.data.local.JalaliDate
import com.example.ui.CalculatorUiState
import com.example.ui.PasswordGeneratorUiState
import com.example.ui.ReferenceEntryEditorState
import com.example.ui.UtilitiesUiState
import com.example.ui.UtilityTab
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import kotlin.math.roundToInt

@Composable
fun UtilitiesScreen(
    uiState: UtilitiesUiState,
    onSelectTab: (UtilityTab) -> Unit,
    // Calculator
    onCalcAppendToken: (String) -> Unit,
    onCalcBackspace: () -> Unit,
    onCalcClear: () -> Unit,
    onCalcEvaluate: () -> Unit,
    onCalcApplyHistory: (CalculatorHistoryItem) -> Unit,
    onCalcClearHistory: () -> Unit,
    // Password Generator
    onPasswordOptionsChange: ((PasswordGeneratorOptions) -> PasswordGeneratorOptions) -> Unit,
    onRegeneratePassword: () -> Unit,
    // Converter
    onBaseInputChange: (String, NumberBase) -> Unit,
    onStorageInputChange: (String, DataSizeUnit, Boolean) -> Unit,
    onBandwidthInputChange: (String, BandwidthUnit) -> Unit,
    // Date Converter
    onJalaliInputChange: (String?, String?, String?) -> Unit,
    onGregorianInputChange: (String?, String?, String?) -> Unit,
    onSetDateConverterToday: () -> Unit,
    onDiffDatesChange: (JalaliDate?, JalaliDate?) -> Unit,
    formatDaysDifferenceFa: (Long) -> String,
    // Text Diff
    onBeforeTextChange: (String) -> Unit,
    onAfterTextChange: (String) -> Unit,
    onRemoveDuplicatesBefore: () -> Unit,
    onRemoveBlankLinesBefore: () -> Unit,
    onRemoveDuplicatesAfter: () -> Unit,
    onRemoveBlankLinesAfter: () -> Unit,
    onSwapDiffTexts: () -> Unit,
    onClearDiffTexts: () -> Unit,
    // Ports & Errors Reference
    onReferenceSearchChange: (String) -> Unit,
    onReferenceFilterSelect: (ReferenceFilter) -> Unit,
    onOpenAddCustomReference: () -> Unit,
    onOpenEditCustomReference: (ReferenceItemUi) -> Unit,
    onRequestDeleteCustomReference: (ReferenceItemUi) -> Unit,
    onDismissDeleteCustomReference: () -> Unit,
    onConfirmDeleteCustomReference: () -> Unit,
    onUpdateReferenceEditorForm: ((ReferenceEntryEditorState) -> ReferenceEntryEditorState) -> Unit,
    onCloseReferenceEditor: () -> Unit,
    onSaveReferenceEditor: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navUtilitiesAccent

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("utilities_screen_list")
    ) {
        item(key = "utilities_tab_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UtilityTab.entries.forEach { tab ->
                    val selected = uiState.selectedTab == tab
                    val icon = when (tab) {
                        UtilityTab.CALCULATOR -> Icons.Rounded.Calculate
                        UtilityTab.PASSWORD -> Icons.Rounded.Key
                        UtilityTab.CONVERTER -> Icons.Rounded.SwapHoriz
                        UtilityTab.DATE_CONVERTER -> Icons.Rounded.DateRange
                        UtilityTab.TEXT_DIFF -> Icons.Rounded.Difference
                        UtilityTab.REFERENCE -> Icons.Rounded.Book
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) accent else cloudTokens.cloudSurface,
                        shadowElevation = if (selected) 8.dp else 2.dp,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) accent else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectTab(tab) }
                            .testTag("utility_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) Color.White else accent,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = tab.labelFa,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        item(key = "active_utility_${uiState.selectedTab.name}") {
            when (uiState.selectedTab) {
                UtilityTab.CALCULATOR -> CalculatorToolSection(
                    state = uiState.calculator,
                    accentColor = accent,
                    onAppendToken = onCalcAppendToken,
                    onBackspace = onCalcBackspace,
                    onClear = onCalcClear,
                    onEvaluate = onCalcEvaluate,
                    onApplyHistory = onCalcApplyHistory,
                    onClearHistory = onCalcClearHistory,
                    onCopyResult = { value ->
                        onCopyText(value, "نتیجه محاسبه کپی شد")
                    }
                )

                UtilityTab.PASSWORD -> PasswordGeneratorToolSection(
                    state = uiState.password,
                    accentColor = accent,
                    onOptionsChange = onPasswordOptionsChange,
                    onRegenerate = onRegeneratePassword,
                    onCopyPassword = { pwd ->
                        onCopyText(pwd, "رمز عبور تولیدشده کپی شد")
                    }
                )

                UtilityTab.CONVERTER -> BaseAndUnitConverterSection(
                    state = uiState.converter,
                    accentColor = accent,
                    onBaseInputChange = onBaseInputChange,
                    onStorageInputChange = onStorageInputChange,
                    onBandwidthInputChange = onBandwidthInputChange,
                    onCopyValue = { label, value ->
                        onCopyText(value, "$label کپی شد")
                    }
                )

                UtilityTab.DATE_CONVERTER -> DateConverterToolSection(
                    state = uiState.dateConverter,
                    accentColor = accent,
                    onJalaliInputChange = onJalaliInputChange,
                    onGregorianInputChange = onGregorianInputChange,
                    onSetToday = onSetDateConverterToday,
                    onDiffDatesChange = onDiffDatesChange,
                    formatDaysDifferenceFa = formatDaysDifferenceFa,
                    onCopyDate = { label, value ->
                        onCopyText(value, "$label کپی شد")
                    }
                )

                UtilityTab.TEXT_DIFF -> TextDiffToolSection(
                    state = uiState.textDiff,
                    accentColor = accent,
                    onBeforeTextChange = onBeforeTextChange,
                    onAfterTextChange = onAfterTextChange,
                    onRemoveDuplicatesBefore = onRemoveDuplicatesBefore,
                    onRemoveBlankLinesBefore = onRemoveBlankLinesBefore,
                    onRemoveDuplicatesAfter = onRemoveDuplicatesAfter,
                    onRemoveBlankLinesAfter = onRemoveBlankLinesAfter,
                    onSwapTexts = onSwapDiffTexts,
                    onClearTexts = onClearDiffTexts,
                    onCopyText = onCopyText
                )

                UtilityTab.REFERENCE -> PortErrorReferenceSection(
                    state = uiState.reference,
                    accentColor = accent,
                    onSearchChange = onReferenceSearchChange,
                    onFilterSelect = onReferenceFilterSelect,
                    onOpenAdd = onOpenAddCustomReference,
                    onOpenEdit = onOpenEditCustomReference,
                    onRequestDelete = onRequestDeleteCustomReference,
                    onCopyText = onCopyText
                )
            }
        }
    }

    uiState.reference.editorForm?.let { form ->
        ReferenceEntryEditorDialog(
            form = form,
            isSaving = uiState.reference.isSaving,
            onUpdateForm = onUpdateReferenceEditorForm,
            onDismiss = onCloseReferenceEditor,
            onSave = onSaveReferenceEditor
        )
    }

    uiState.reference.deleteConfirmTarget?.let { target ->
        DeleteCustomReferenceConfirmDialog(
            item = target,
            onDismiss = onDismissDeleteCustomReference,
            onConfirm = onConfirmDeleteCustomReference
        )
    }
}

// ---------------------------------------------------------------------------
// Mini-Tool 1: Calculator
// ---------------------------------------------------------------------------

@Composable
private fun CalculatorToolSection(
    state: CalculatorUiState,
    accentColor: Color,
    onAppendToken: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onApplyHistory: (CalculatorHistoryItem) -> Unit,
    onClearHistory: () -> Unit,
    onCopyResult: (String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val copyTarget = state.livePreview ?: state.expression.ifBlank { state.lastResult }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        text = "ماشین‌حساب مهندسی سریع",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    CloudPillButton(
                        text = "کپی نتیجه",
                        icon = Icons.Rounded.ContentCopy,
                        isCompact = true,
                        containerColor = accentColor,
                        onClick = { onCopyResult(copyTarget) },
                        modifier = Modifier.testTag("calc_copy_result_btn")
                    )
                }

                // LTR Display Area
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cloudTokens.cloudSurfaceElevated,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = state.expression.ifBlank { state.lastResult },
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("calc_display_expression")
                            )
                            if (state.livePreview != null) {
                                Text(
                                    text = "= ${state.livePreview}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = accentColor,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("calc_live_preview")
                                )
                            } else if (state.errorFa != null) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = state.errorFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                // Keypad always laid out LTR for standard calculator ergonomics
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val rows = listOf(
                        listOf("C", "(", ")", "÷"),
                        listOf("7", "8", "9", "×"),
                        listOf("4", "5", "6", "-"),
                        listOf("1", "2", "3", "+"),
                        listOf("%", "0", ".", "⌫")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { key ->
                                    val isOperator = key in setOf("+", "-", "×", "÷", "%", "(", ")")
                                    val isClear = key == "C"
                                    val isBackspace = key == "⌫"
                                    val bgColor = when {
                                        isClear -> MaterialTheme.colorScheme.errorContainer
                                        isOperator -> accentColor.copy(alpha = if (cloudTokens.isDark) 0.28f else 0.14f)
                                        isBackspace -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> cloudTokens.cloudSurfaceElevated
                                    }
                                    val contentColor = when {
                                        isClear -> MaterialTheme.colorScheme.onErrorContainer
                                        isOperator -> accentColor
                                        isBackspace -> MaterialTheme.colorScheme.onSecondaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = bgColor,
                                        shadowElevation = 2.dp,
                                        border = BorderStroke(
                                            0.8.dp,
                                            if (isOperator) accentColor.copy(alpha = 0.35f)
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                when (key) {
                                                    "C" -> onClear()
                                                    "⌫" -> onBackspace()
                                                    else -> onAppendToken(key)
                                                }
                                            }
                                            .testTag("calc_key_${calcKeyTag(key)}")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            if (isBackspace) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                                    contentDescription = "پاک کردن آخرین کاراکتر",
                                                    tint = contentColor,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = key,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = contentColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = onEvaluate,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("calc_key_equals")
                        ) {
                            Text(
                                text = "=",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (state.history.isNotEmpty()) {
            CloudSurfaceCard(cornerRadius = 24.dp, elevation = 6.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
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
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "تاریخچه محاسبات (۱۰ مورد اخیر)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = onClearHistory) {
                            Text("پاک کردن")
                        }
                    }

                    state.history.forEachIndexed { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cloudTokens.cloudSurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onApplyHistory(item) }
                                .testTag("calc_history_item_$idx")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "${item.expression} = ${item.result}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                IconButton(
                                    onClick = { onCopyResult(item.result) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "کپی نتیجه",
                                        tint = accentColor,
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

private fun calcKeyTag(key: String): String = when (key) {
    "+" -> "plus"
    "-" -> "minus"
    "×" -> "mul"
    "÷" -> "div"
    "%" -> "percent"
    "(" -> "lparen"
    ")" -> "rparen"
    "." -> "dot"
    "⌫" -> "backspace"
    else -> key.lowercase()
}

// ---------------------------------------------------------------------------
// Mini-Tool 2: Password Generator (SecureRandom)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PasswordGeneratorToolSection(
    state: PasswordGeneratorUiState,
    accentColor: Color,
    onOptionsChange: ((PasswordGeneratorOptions) -> PasswordGeneratorOptions) -> Unit,
    onRegenerate: () -> Unit,
    onCopyPassword: (String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val (strengthBg, strengthFg) = when (state.strength) {
        PasswordStrengthLevel.WEAK ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        PasswordStrengthLevel.MEDIUM ->
            cloudTokens.contractSpectrum.caution.containerColor to cloudTokens.contractSpectrum.caution.contentColor
        PasswordStrengthLevel.STRONG ->
            cloudTokens.contractSpectrum.safe.containerColor to cloudTokens.contractSpectrum.safe.contentColor
        PasswordStrengthLevel.VERY_STRONG ->
            accentColor.copy(alpha = if (cloudTokens.isDark) 0.28f else 0.16f) to accentColor
    }

    CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تولید رمز عبور امن (SecureRandom)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "تولید کاملاً آفلاین بدون ثبت در تاریخچه یا لاگ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = strengthBg,
                    modifier = Modifier.testTag("pwd_strength_badge")
                ) {
                    Text(
                        text = state.strength.labelFa,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = strengthFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cloudTokens.cloudSurfaceElevated,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = state.generatedPassword.ifEmpty { "---" },
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                            .testTag("pwd_generated_value")
                    )
                }
            }

            if (state.errorFa != null) {
                Text(
                    text = state.errorFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRegenerate,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("pwd_regenerate_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تولید مجدد")
                }

                CloudPillButton(
                    text = "کپی رمز",
                    icon = Icons.Rounded.ContentCopy,
                    isCompact = true,
                    enabled = state.generatedPassword.isNotEmpty(),
                    containerColor = accentColor,
                    onClick = { onCopyPassword(state.generatedPassword) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pwd_copy_btn")
                )
            }

            // Length slider (8..64)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "طول رمز عبور",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${state.options.length} کاراکتر (آنتروپی ~${state.entropyBits} بیت)",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = state.options.length.toFloat(),
                    onValueChange = { value ->
                        val nextLen = value.roundToInt().coerceIn(8, 64)
                        if (nextLen != state.options.length) {
                            onOptionsChange { it.copy(length = nextLen) }
                        }
                    },
                    valueRange = 8f..64f,
                    modifier = Modifier.testTag("pwd_length_slider")
                )
            }

            // Character set toggles
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.options.includeUpper,
                    onClick = { onOptionsChange { it.copy(includeUpper = !it.includeUpper) } },
                    label = { Text("حروف بزرگ (A-Z)") },
                    modifier = Modifier.testTag("pwd_toggle_upper")
                )
                FilterChip(
                    selected = state.options.includeLower,
                    onClick = { onOptionsChange { it.copy(includeLower = !it.includeLower) } },
                    label = { Text("حروف کوچک (a-z)") },
                    modifier = Modifier.testTag("pwd_toggle_lower")
                )
                FilterChip(
                    selected = state.options.includeDigits,
                    onClick = { onOptionsChange { it.copy(includeDigits = !it.includeDigits) } },
                    label = { Text("اعداد (0-9)") },
                    modifier = Modifier.testTag("pwd_toggle_digits")
                )
                FilterChip(
                    selected = state.options.includeSymbols,
                    onClick = { onOptionsChange { it.copy(includeSymbols = !it.includeSymbols) } },
                    label = { Text("نمادها (!@#\$)") },
                    modifier = Modifier.testTag("pwd_toggle_symbols")
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cloudTokens.cloudSurfaceElevated
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "حذف کاراکترهای مشابه و گمراه‌کننده",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "حذف 0 / O و 1 / l / I برای خوانایی و تایپ آسان‌تر",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.options.excludeAmbiguous,
                        onCheckedChange = { checked ->
                            onOptionsChange { it.copy(excludeAmbiguous = checked) }
                        },
                        modifier = Modifier.testTag("pwd_toggle_ambiguous")
                    )
                }
            }
        }
    }
}
