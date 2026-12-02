package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.NavigationDisplayMode

enum class TelegramFolderTab(
    val route: String,
    val labelFa: String,
    val icon: ImageVector
) {
    ALL(route = "hub", labelFa = "همه", icon = Icons.Rounded.Home),
    COMMANDS(route = "menu", labelFa = "دستورات", icon = Icons.Rounded.Terminal),
    NOTES(route = "notes", labelFa = "یادداشت‌ها", icon = Icons.AutoMirrored.Rounded.StickyNote2),
    CONTRACTS(route = "contracts", labelFa = "قراردادها", icon = Icons.AutoMirrored.Rounded.EventNote),
    CHECKLISTS(route = "checklists", labelFa = "چک‌لیست‌ها", icon = Icons.Rounded.FactCheck),
    CONTACTS(route = "contacts", labelFa = "مخاطبین", icon = Icons.Rounded.ContactPhone),
    VAULT(route = "vault", labelFa = "Password Manager", icon = Icons.Rounded.Lock),
    NETWORK(route = "network", labelFa = "ابزارهای شبکه", icon = Icons.Rounded.Lan);

    companion object {
        fun fromRoute(route: String?): TelegramFolderTab? {
            if (route.isNullOrBlank()) return ALL
            return when {
                route == "hub" -> ALL
                route == "menu" || route.startsWith("category_detail") -> COMMANDS
                route == "notes" -> NOTES
                route == "contracts" -> CONTRACTS
                route == "checklists" -> CHECKLISTS
                route == "contacts" -> CONTACTS
                route == "vault" -> VAULT
                route == "network" ||
                    route == "ip_tools" ||
                    route == "ssh_rdp" ||
                    route == "topology" ||
                    route == "utilities" -> NETWORK
                else -> null
            }
        }
    }
}

enum class TelegramNetworkSubTab(
    val labelFa: String,
    val icon: ImageVector
) {
    IP_TOOLS(labelFa = "IP Tools", icon = Icons.Rounded.Lan),
    SSH_RDP(labelFa = "SSH / RDP", icon = Icons.Rounded.SettingsRemote),
    TOPOLOGY(labelFa = "توپولوژی", icon = Icons.Rounded.Hub),
    UTILITIES(labelFa = "ابزارها", icon = Icons.Rounded.Build)
}

data class TelegramFolderCounts(
    val commands: Int = 0,
    val notes: Int = 0,
    val contracts: Int = 0,
    val urgentContracts: Int = 0,
    val checklists: Int = 0,
    val contacts: Int = 0,
    val vault: Int = 0,
    val networkItems: Int = 0,
    val hasPendingSync: Boolean = false
) {
    val totalItems: Int
        get() = commands + notes + contracts + checklists + contacts + vault + networkItems

    fun countFor(folder: TelegramFolderTab): Int? = when (folder) {
        TelegramFolderTab.ALL -> totalItems.takeIf { it > 0 }
        TelegramFolderTab.COMMANDS -> commands.takeIf { it > 0 }
        TelegramFolderTab.NOTES -> notes.takeIf { it > 0 }
        TelegramFolderTab.CONTRACTS -> contracts.takeIf { it > 0 }
        TelegramFolderTab.CHECKLISTS -> checklists.takeIf { it > 0 }
        TelegramFolderTab.CONTACTS -> contacts.takeIf { it > 0 }
        TelegramFolderTab.VAULT -> vault.takeIf { it > 0 }
        TelegramFolderTab.NETWORK -> networkItems.takeIf { it > 0 }
    }
}

@Composable
fun NavigationDisplayModeDialog(
    currentMode: NavigationDisplayMode,
    onSelectMode: (NavigationDisplayMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "نحوه نمایش منوها و ناوبری",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("hub_nav_mode_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NavigationDisplayMode.entries.forEach { mode ->
                    val isSelected = currentMode == mode
                    Surface(
                        onClick = {
                            onSelectMode(mode)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.2.dp else 0.7.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("hub_nav_mode_option_${mode.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    onSelectMode(mode)
                                    onDismiss()
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.labelFa,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mode.descriptionFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                modifier = Modifier.testTag("hub_nav_mode_dialog_close")
            ) {
                Text("بستن")
            }
        }
    )
}
