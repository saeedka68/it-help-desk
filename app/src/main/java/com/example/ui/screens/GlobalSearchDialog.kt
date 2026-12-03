package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.GlobalSearchEngine
import com.example.data.GlobalSearchGroupType
import com.example.data.GlobalSearchResults
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun GlobalSearchDialog(
    categories: List<CommandCategoryEntity>,
    commands: List<CommandItemEntity>,
    notes: List<NoteEntity>,
    contacts: List<DirectoryContactEntity>,
    vaultEntries: List<VaultEntryEntity>,
    isVaultUnlocked: Boolean,
    onDismiss: () -> Unit,
    onSelectCommand: (CommandItemEntity) -> Unit,
    onSelectNote: (NoteEntity) -> Unit,
    onSelectContact: (DirectoryContactEntity) -> Unit,
    onSelectVaultEntry: (VaultEntryEntity) -> Unit,
    onRequestOpenVault: () -> Unit,
    debounceMillis: Long = 200L
) {
    val cloudTokens = LocalCloudTokens.current
    var query by rememberSaveable { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(GlobalSearchResults()) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query, categories, commands, notes, contacts, vaultEntries, isVaultUnlocked) {
        if (query.isBlank()) {
            isSearching = false
            results = GlobalSearchResults(
                vaultLockedExcluded = !isVaultUnlocked && vaultEntries.isNotEmpty()
            )
            return@LaunchedEffect
        }
        isSearching = true
        if (debounceMillis > 0L) {
            delay(debounceMillis)
        }
        val computed = withContext(Dispatchers.IO) {
            GlobalSearchEngine.search(
                rawQuery = query,
                categories = categories,
                commands = commands,
                notes = notes,
                contacts = contacts,
                vaultEntries = vaultEntries,
                isVaultUnlocked = isVaultUnlocked
            )
        }
        results = computed
        isSearching = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("global_search_dialog"),
            cornerRadius = 28.dp,
            elevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "جستجوی سراسری",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("global_search_close_btn")
                    ) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن جستجو")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("جستجو در دستورات، یادداشت‌ها، ارتباط با پشتیبان‌ها و Password Manager...") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("global_search_clear_btn")
                            ) {
                                Icon(imageVector = Icons.Rounded.Clear, contentDescription = "پاک کردن")
                            }
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("global_search_input")
                )

                if (isSearching) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }

                if (!isVaultUnlocked) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cloudTokens.navVaultAccent.copy(alpha = if (cloudTokens.isDark) 0.16f else 0.09f),
                        border = BorderStroke(0.8.dp, cloudTokens.navVaultAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("global_search_vault_locked_notice")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = cloudTokens.navVaultAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Password Manager قفل است؛ برای جستجو در حساب‌ها ابتدا قفل آن را باز کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onRequestOpenVault()
                                },
                                modifier = Modifier.testTag("global_search_unlock_vault_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("باز کردن قفل")
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .height(420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (query.isBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "عبارتی را به فارسی یا انگلیسی بنویسید تا هم‌زمان در دستورات، یادداشت‌ها (و پیگیری‌ها)، ارتباط با پشتیبان‌ها و Password Manager (در صورت باز بودن قفل) جستجو شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else if (!isSearching && results.isEmpty) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_search_empty")
                            ) {
                                Text(
                                    text = "نتیجه‌ای برای عبارت «$query» یافت نشد.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        if (results.commands.isNotEmpty()) {
                            item(key = "hdr_commands") {
                                GlobalSearchGroupHeader(
                                    type = GlobalSearchGroupType.COMMAND,
                                    count = results.commands.size,
                                    icon = Icons.Rounded.Terminal,
                                    accent = cloudTokens.menuStyle.accent,
                                    testTag = "global_search_group_commands"
                                )
                            }
                            items(results.commands, key = { "cmd_${it.command.id}" }) { hit ->
                                GlobalSearchResultCard(
                                    title = hit.command.titleFa,
                                    badgeText = hit.categoryTitle.ifBlank { hit.command.shellType },
                                    subtitle = hit.matchSnippet,
                                    isLtrSubtitle = true,
                                    accent = cloudTokens.menuStyle.accent,
                                    onClick = { onSelectCommand(hit.command) },
                                    testTag = "global_search_cmd_${hit.command.id}"
                                )
                            }
                        }

                        if (results.notes.isNotEmpty()) {
                            item(key = "hdr_notes") {
                                GlobalSearchGroupHeader(
                                    type = GlobalSearchGroupType.NOTE,
                                    count = results.notes.size,
                                    icon = Icons.Rounded.StickyNote2,
                                    accent = cloudTokens.navNotesAccent,
                                    testTag = "global_search_group_notes"
                                )
                            }
                            items(results.notes, key = { "note_${it.note.id}" }) { hit ->
                                GlobalSearchResultCard(
                                    title = hit.note.title,
                                    badgeText = hit.note.tag.ifBlank { "یادداشت" },
                                    subtitle = hit.matchSnippet,
                                    isLtrSubtitle = false,
                                    accent = cloudTokens.navNotesAccent,
                                    onClick = { onSelectNote(hit.note) },
                                    testTag = "global_search_note_${hit.note.id}"
                                )
                            }
                        }

                        if (results.contacts.isNotEmpty()) {
                            item(key = "hdr_contacts") {
                                GlobalSearchGroupHeader(
                                    type = GlobalSearchGroupType.CONTACT,
                                    count = results.contacts.size,
                                    icon = Icons.Rounded.ContactPhone,
                                    accent = cloudTokens.navContactsAccent,
                                    testTag = "global_search_group_contacts"
                                )
                            }
                            items(results.contacts, key = { "cnt_${it.contact.id}" }) { hit ->
                                GlobalSearchResultCard(
                                    title = hit.contact.name,
                                    badgeText = hit.contact.tag.ifBlank { "پشتیبان" },
                                    subtitle = hit.matchSnippet,
                                    isLtrSubtitle = false,
                                    accent = cloudTokens.navContactsAccent,
                                    onClick = { onSelectContact(hit.contact) },
                                    testTag = "global_search_contact_${hit.contact.id}"
                                )
                            }
                        }

                        if (isVaultUnlocked && results.vaultEntries.isNotEmpty()) {
                            item(key = "hdr_vault") {
                                GlobalSearchGroupHeader(
                                    type = GlobalSearchGroupType.VAULT,
                                    count = results.vaultEntries.size,
                                    icon = Icons.Rounded.Lock,
                                    accent = cloudTokens.navVaultAccent,
                                    testTag = "global_search_group_vault"
                                )
                            }
                            items(results.vaultEntries, key = { "vault_${it.entry.id}" }) { hit ->
                                val metaLine = listOf(hit.ipsLabel, hit.usernamesLabel)
                                    .filter { it.isNotBlank() }
                                    .joinToString("  •  ")
                                GlobalSearchResultCard(
                                    title = hit.entry.title,
                                    badgeText = hit.entry.category.ifBlank { "Password Manager" },
                                    subtitle = metaLine,
                                    isLtrSubtitle = true,
                                    accent = cloudTokens.navVaultAccent,
                                    onClick = { onSelectVaultEntry(hit.entry) },
                                    testTag = "global_search_vault_${hit.entry.id}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchGroupHeader(
    type: GlobalSearchGroupType,
    count: Int,
    icon: ImageVector,
    accent: Color,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "${type.labelFa} (${VaultEntryCodec.toPersianDigits(count)})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun GlobalSearchResultCard(
    title: String,
    badgeText: String,
    subtitle: String,
    isLtrSubtitle: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = if (isLtrSubtitle) {
                        MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        )
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
