package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MiscellaneousServices
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val labelFa: String,
    val icon: ImageVector
)

val categoryIconOptions = listOf(
    CategoryIconOption("hardware", "سخت‌افزار", Icons.Rounded.Memory),
    CategoryIconOption("network", "شبکه و IP", Icons.Rounded.Dns),
    CategoryIconOption("share", "اشتراک‌گذاری", Icons.Rounded.FolderShared),
    CategoryIconOption("update", "آپدیت", Icons.Rounded.SystemUpdateAlt),
    CategoryIconOption("ad", "اکتیو دایرکتوری", Icons.Rounded.AccountTree),
    CategoryIconOption("events", "مانیتورینگ", Icons.Rounded.Timeline),
    CategoryIconOption("services", "سرویس‌ها", Icons.Rounded.MiscellaneousServices),
    CategoryIconOption("ports", "پورت و تست", Icons.Rounded.Lan),
    CategoryIconOption("firewall", "امنیت و فایروال", Icons.Rounded.Security),
    CategoryIconOption("ssh", "ترمینال و SSH", Icons.Rounded.Terminal),
    CategoryIconOption("disk", "دیسک و فایل", Icons.Rounded.Storage),
    CategoryIconOption("custom", "ابری / سفارشی", Icons.Rounded.Cloud)
)

val categoryAccentPalette: List<Long> = listOf(
    0xFF1565C0L,
    0xFF0288D1L,
    0xFF00897BL,
    0xFF2E7D32L,
    0xFF5E35B1L,
    0xFFD84315L,
    0xFF00838FL,
    0xFFC62828L,
    0xFF37474FL,
    0xFFF57C00L
)

fun iconForCategoryKey(key: String): ImageVector {
    return when (key) {
        "hardware" -> Icons.Rounded.Memory
        "network" -> Icons.Rounded.Dns
        "share" -> Icons.Rounded.FolderShared
        "update" -> Icons.Rounded.SystemUpdateAlt
        "ad" -> Icons.Rounded.AccountTree
        "events" -> Icons.Rounded.Timeline
        "services" -> Icons.Rounded.MiscellaneousServices
        "ports" -> Icons.Rounded.Lan
        "firewall" -> Icons.Rounded.Security
        "ssh" -> Icons.Rounded.Terminal
        "disk" -> Icons.Rounded.Storage
        "ethernet" -> Icons.Rounded.SettingsEthernet
        else -> Icons.Rounded.Cloud
    }
}
