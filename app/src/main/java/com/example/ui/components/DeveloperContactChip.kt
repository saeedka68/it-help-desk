package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalCloudTokens

const val DEVELOPER_TELEGRAM_HANDLE = "@Saeed_ka68"
const val DEVELOPER_TELEGRAM_URL = "https://t.me/Saeed_ka68"

fun openDeveloperTelegram(
    context: Context,
    onFallbackMessage: ((String) -> Unit)? = null
) {
    val opened = try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(DEVELOPER_TELEGRAM_URL)).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
        true
    } catch (_: Throwable) {
        false
    }

    if (!opened) {
        copyDeveloperTelegramHandle(
            context = context,
            toastText = "برنامه تلگرام یا مرورگر یافت نشد؛ آیدی $DEVELOPER_TELEGRAM_HANDLE کپی شد.",
            onCopied = onFallbackMessage
        )
    }
}

fun copyDeveloperTelegramHandle(
    context: Context,
    toastText: String = "آیدی تلگرام $DEVELOPER_TELEGRAM_HANDLE کپی شد",
    onCopied: ((String) -> Unit)? = null
) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Telegram Handle", DEVELOPER_TELEGRAM_HANDLE))
    }
    runCatching {
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
    }
    onCopied?.invoke(toastText)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DeveloperTelegramChip(
    modifier: Modifier = Modifier,
    testTag: String = "developer_telegram_chip",
    onFallbackOrCopied: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val cloudTokens = LocalCloudTokens.current
    val telegramAccent = if (cloudTokens.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val telegramBg = if (cloudTokens.isDark) Color(0xFF0C2D48) else Color(0xFFE0F2FE)
    val telegramText = if (cloudTokens.isDark) Color(0xFFE0F2FE) else Color(0xFF075985)

    val shape = RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = telegramBg,
        border = BorderStroke(1.dp, telegramAccent.copy(alpha = if (cloudTokens.isDark) 0.55f else 0.4f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .shadow(
                elevation = 5.dp,
                shape = shape,
                ambientColor = telegramAccent.copy(alpha = 0.25f),
                spotColor = telegramAccent.copy(alpha = 0.35f)
            )
            .clip(shape)
            .combinedClickable(
                onClickLabel = "باز کردن تلگرام سازنده",
                onClick = { openDeveloperTelegram(context, onFallbackOrCopied) },
                onLongClickLabel = "کپی آیدی تلگرام سازنده",
                onLongClick = { copyDeveloperTelegramHandle(context, onCopied = onFallbackOrCopied) }
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "تلگرام سازنده",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }

            Text(
                text = "تلگرام",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = telegramText
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = DEVELOPER_TELEGRAM_HANDLE,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = telegramAccent
                )
            }
        }
    }
}
