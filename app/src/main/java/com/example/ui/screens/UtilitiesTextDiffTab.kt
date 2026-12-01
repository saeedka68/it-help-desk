package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.DiffLineType
import com.example.data.TextDiffEngine
import com.example.ui.TextDiffUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextDiffToolSection(
    state: TextDiffUiState,
    accentColor: Color,
    onBeforeTextChange: (String) -> Unit,
    onAfterTextChange: (String) -> Unit,
    onRemoveDuplicatesBefore: () -> Unit,
    onRemoveBlankLinesBefore: () -> Unit,
    onRemoveDuplicatesAfter: () -> Unit,
    onRemoveBlankLinesAfter: () -> Unit,
    onSwapTexts: () -> Unit,
    onClearTexts: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val addedBg = if (cloudTokens.isDark) Color(0xFF0A3622) else Color(0xFFDCFCE7)
    val addedFg = if (cloudTokens.isDark) Color(0xFF86EFAC) else Color(0xFF14532D)
    val removedBg = if (cloudTokens.isDark) Color(0xFF450F14) else Color(0xFFFEE2E2)
    val removedFg = if (cloudTokens.isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)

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
                        text = "مقایسه‌گر متن و پاک‌سازی خطوط",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onSwapTexts,
                            modifier = Modifier.testTag("diff_swap_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("جابجایی")
                        }
                        TextButton(
                            onClick = onClearTexts,
                            modifier = Modifier.testTag("diff_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("پاک")
                        }
                    }
                }

                // Input 1: متن اول (قبل)
                Text(
                    text = "متن اول (قبل)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = state.beforeText,
                        onValueChange = onBeforeTextChange,
                        placeholder = { Text("Paste original config / text...") },
                        minLines = 3,
                        maxLines = 7,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diff_before_input")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onRemoveDuplicatesBefore,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diff_before_dedup_btn")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حذف خطوط تکراری", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onRemoveBlankLinesBefore,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diff_before_trim_blank_btn")
                    ) {
                        Text("حذف خطوط خالی اضافه", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Input 2: متن دوم (بعد)
                Text(
                    text = "متن دوم (بعد)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = state.afterText,
                        onValueChange = onAfterTextChange,
                        placeholder = { Text("Paste updated config / text...") },
                        minLines = 3,
                        maxLines = 7,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diff_after_input")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onRemoveDuplicatesAfter,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diff_after_dedup_btn")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حذف خطوط تکراری", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onRemoveBlankLinesAfter,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diff_after_trim_blank_btn")
                    ) {
                        Text("حذف خطوط خالی اضافه", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onCopyText(state.afterText, "متن پاک‌سازی‌شده کپی شد") },
                        enabled = state.afterText.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diff_copy_after_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("کپی متن دوم", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Diff Output Card
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "نتیجه مقایسه خط‌به‌خط",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    CloudPillButton(
                        text = "کپی نتیجه",
                        icon = Icons.Rounded.ContentCopy,
                        isCompact = true,
                        enabled = state.diffResult.lines.isNotEmpty(),
                        containerColor = accentColor,
                        onClick = {
                            onCopyText(
                                TextDiffEngine.formatDiffForCopy(state.diffResult),
                                "نتیجه مقایسه کپی شد"
                            )
                        },
                        modifier = Modifier.testTag("diff_copy_result_btn")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = RoundedCornerShape(50), color = addedBg) {
                        Text(
                            text = "+ افزوده: ${state.diffResult.addedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = addedFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(50), color = removedBg) {
                        Text(
                            text = "- حذف‌شده: ${state.diffResult.removedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = removedFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = cloudTokens.cloudSurfaceElevated
                    ) {
                        Text(
                            text = "بدون تغییر: ${state.diffResult.unchangedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (state.diffResult.lines.isEmpty()) {
                    Text(
                        text = "برای مشاهده تفاوت‌ها، متن اول و دوم را در کادرهای بالا وارد یا جای‌گذاری کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cloudTokens.cloudSurfaceElevated,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diff_result_container")
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.diffResult.lines.forEachIndexed { idx, line ->
                                    val rowBg = when (line.type) {
                                        DiffLineType.ADDED -> addedBg
                                        DiffLineType.REMOVED -> removedBg
                                        DiffLineType.UNCHANGED -> Color.Transparent
                                    }
                                    val rowFg = when (line.type) {
                                        DiffLineType.ADDED -> addedFg
                                        DiffLineType.REMOVED -> removedFg
                                        DiffLineType.UNCHANGED -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val marker = when (line.type) {
                                        DiffLineType.ADDED -> "+"
                                        DiffLineType.REMOVED -> "-"
                                        DiffLineType.UNCHANGED -> " "
                                    }
                                    Text(
                                        text = "$marker ${line.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = rowFg,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(rowBg)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                            .testTag("diff_line_$idx")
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
