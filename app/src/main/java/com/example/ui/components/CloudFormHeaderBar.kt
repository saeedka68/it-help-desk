package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalCloudTokens

/**
 * Reusable green checkmark Save icon button for create/edit form headers and TopAppBars.
 * Uses semantic Light/Dark tokens from [LocalCloudTokens] and enforces a >= 48dp touch target.
 */
@Composable
fun CloudHeaderSaveCheckButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isSaving: Boolean = false,
    contentDescription: String = "ذخیره",
    testTag: String? = null
) {
    val greenTone = LocalCloudTokens.current.contractSpectrum.safe
    val effectiveTag = testTag?.takeIf { it.isNotBlank() }
    Surface(
        shape = CircleShape,
        color = if (enabled) greenTone.containerColor else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.2.dp,
            color = if (enabled) greenTone.borderColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = modifier
    ) {
        IconButton(
            onClick = { if (!isSaving) onClick() },
            enabled = enabled && !isSaving,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .then(if (effectiveTag != null) Modifier.testTag(effectiveTag) else Modifier)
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
                    contentDescription = contentDescription,
                    tint = if (enabled) greenTone.contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Reusable close (×) button paired with [CloudHeaderSaveCheckButton].
 */
@Composable
fun CloudHeaderCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = "بستن",
    testTag: String? = null
) {
    val effectiveTag = testTag?.takeIf { it.isNotBlank() }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (effectiveTag != null) Modifier.testTag(effectiveTag) else Modifier)
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = contentDescription
        )
    }
}

/**
 * Global reusable header bar for all create/edit forms, sheets, and dialogs that save user data.
 * Places a green checkmark Save button directly beside the Close (×) button on the trailing end.
 */
@Composable
fun CloudFormHeaderBar(
    title: String,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    saveContentDescription: String = "ذخیره",
    closeContentDescription: String = "بستن",
    isSaving: Boolean = false,
    saveEnabled: Boolean = true,
    closeEnabled: Boolean = true,
    saveTestTag: String? = null,
    closeTestTag: String? = null,
    showBottomDivider: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                leadingContent?.invoke()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CloudHeaderSaveCheckButton(
                    onClick = onSave,
                    enabled = saveEnabled,
                    isSaving = isSaving,
                    contentDescription = saveContentDescription,
                    testTag = saveTestTag
                )
                CloudHeaderCloseButton(
                    onClick = onClose,
                    enabled = closeEnabled,
                    contentDescription = closeContentDescription,
                    testTag = closeTestTag
                )
            }
        }

        if (showBottomDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}
