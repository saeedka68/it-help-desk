package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.AttachmentEntity
import com.example.data.local.ChecklistAttachmentItem
import com.example.data.local.CommandItemEntity
import com.example.data.local.NoteEntity
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.TodayDateBadgeInfo
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import com.example.ui.ChecklistViewModel
import com.example.ui.ChecklistsUiState
import com.example.ui.ContactsDirectoryUiState
import com.example.ui.ContactsDirectoryViewModel
import com.example.ui.ContractViewModel
import com.example.ui.ContractsUiState
import com.example.ui.IpToolsUiState
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.RemoteUiState
import com.example.ui.RemoteViewModel
import com.example.ui.TopologyUiState
import com.example.ui.TopologyViewModel
import com.example.ui.UtilitiesUiState
import com.example.ui.UtilitiesViewModel
import com.example.ui.VaultBiometricHelper
import com.example.ui.VaultUiState
import com.example.ui.VaultViewModel
import com.example.ui.components.TelegramFolderTab
import com.example.ui.components.TelegramNetworkSubTab

@Composable
fun TelegramWorkspaceHost(
    selectedFolder: TelegramFolderTab,
    onFolderSelected: (TelegramFolderTab) -> Unit,
    selectedNetworkSubTab: TelegramNetworkSubTab,
    onSelectNetworkSubTab: (TelegramNetworkSubTab) -> Unit,
    todayDateInfo: TodayDateBadgeInfo,
    viewModel: MainViewModel,
    vaultViewModel: VaultViewModel,
    remoteViewModel: RemoteViewModel,
    contractViewModel: ContractViewModel,
    topologyViewModel: TopologyViewModel,
    checklistViewModel: ChecklistViewModel,
    contactsViewModel: ContactsDirectoryViewModel,
    utilitiesViewModel: UtilitiesViewModel,
    uiState: MainUiState,
    vaultUiState: VaultUiState,
    remoteUiState: RemoteUiState,
    contractUiState: ContractsUiState,
    topologyUiState: TopologyUiState,
    checklistUiState: ChecklistsUiState,
    contactsUiState: ContactsDirectoryUiState,
    utilitiesUiState: UtilitiesUiState,
    ipToolsState: IpToolsUiState,
    onNavigateToSection: (String) -> Unit,
    onOpenCategoryDetail: (categoryId: String, highlightedCommandId: String?) -> Unit,
    onOpenNewCommand: (categoryId: String, prefilledCommand: String) -> Unit,
    onOpenEditCommand: (CommandItemEntity) -> Unit,
    onOpenNewNote: (categoryId: String?, commandId: String?) -> Unit,
    onOpenEditNote: (NoteEntity) -> Unit,
    onDeleteCommandTarget: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit,
    onViewAttachment: (AttachmentEntity) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    onOpenChecklistAttachment: (ChecklistAttachmentItem) -> Unit,
    onRequestVaultUnlock: () -> Unit,
    onOpenVaultImportSheet: () -> Unit,
    onOpenVaultSyncSheet: () -> Unit,
    onOpenVaultExportDialog: () -> Unit,
    onVaultSearchFocusChanged: (Boolean) -> Unit,
    onPickSshPrivateKey: () -> Unit,
    onOpenTopologyViewer: (TopologyMapEntity) -> Unit,
    onClearViewingTopologyIdIfMatches: (String) -> Unit,
    onCopyToClipboard: (String, String) -> Unit,
    onShareCommandText: (String) -> Unit,
    onShowToastMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    TelegramWorkspaceScreen(
        selectedFolder = selectedFolder,
        onFolderSelected = onFolderSelected,
        modifier = modifier,
        pageContent = { folder ->
            when (folder) {
                TelegramFolderTab.ALL -> TelegramAllOverviewFeed(
                    uiState = uiState,
                    contractUiState = contractUiState,
                    checklistCount = checklistUiState.items.size,
                    checklists = checklistUiState.items,
                    contactsUiState = contactsUiState,
                    vaultUiState = vaultUiState,
                    todayDateInfo = todayDateInfo,
                    onSelectFolder = onFolderSelected,
                    onOpenFavoritesRoute = { onNavigateToSection("favorites") },
                    onOpenUtilitiesRoute = { onNavigateToSection("utilities") },
                    onOpenManageRoute = { onNavigateToSection("manage") },
                    onCopyCommand = { cmd ->
                        viewModel.markCopied(cmd.id)
                        onCopyToClipboard(cmd.command, "دستور «${cmd.titleFa}» کپی شد")
                    },
                    onOpenNote = onOpenEditNote,
                    onOpenContact = contactsViewModel::openEditContactEditor,
                    onCopyText = onCopyToClipboard,
                    onRequestUnlockVault = onRequestVaultUnlock
                )

                TelegramFolderTab.COMMANDS -> TelegramCommandsPane(
                    viewModel = viewModel,
                    uiState = uiState,
                    onOpenNewCommand = onOpenNewCommand,
                    onOpenEditCommand = onOpenEditCommand,
                    onOpenNewNote = onOpenNewNote,
                    onDeleteCommandTarget = onDeleteCommandTarget,
                    onCustomizeParams = onCustomizeParams,
                    onAttachMedia = onAttachMedia,
                    onViewAttachment = onViewAttachment,
                    onDeleteAttachment = onDeleteAttachment,
                    onCopyToClipboard = onCopyToClipboard,
                    onShareCommandText = onShareCommandText
                )

                TelegramFolderTab.NOTES -> TelegramNotesPane(
                    viewModel = viewModel,
                    uiState = uiState,
                    onOpenNewCommand = onOpenNewCommand,
                    onOpenNewNote = onOpenNewNote,
                    onOpenEditNote = onOpenEditNote,
                    onOpenCategoryDetail = onOpenCategoryDetail,
                    onCopyToClipboard = onCopyToClipboard,
                    onShowToastMessage = onShowToastMessage
                )

                TelegramFolderTab.CONTRACTS -> TelegramContractsPane(
                    contractViewModel = contractViewModel,
                    contractUiState = contractUiState,
                    onShowToastMessage = onShowToastMessage
                )

                TelegramFolderTab.CHECKLISTS -> TelegramChecklistsPane(
                    checklistViewModel = checklistViewModel,
                    checklistUiState = checklistUiState,
                    onOpenChecklistAttachment = onOpenChecklistAttachment,
                    onShowToastMessage = onShowToastMessage
                )

                TelegramFolderTab.CONTACTS -> TelegramContactsPane(
                    contactsViewModel = contactsViewModel,
                    contactsUiState = contactsUiState,
                    onCopyToClipboard = onCopyToClipboard,
                    onShowToastMessage = onShowToastMessage
                )

                TelegramFolderTab.VAULT -> TelegramVaultPane(
                    vaultViewModel = vaultViewModel,
                    vaultUiState = vaultUiState,
                    onRequestVaultUnlock = onRequestVaultUnlock,
                    onOpenVaultImportSheet = onOpenVaultImportSheet,
                    onOpenVaultSyncSheet = onOpenVaultSyncSheet,
                    onOpenVaultExportDialog = onOpenVaultExportDialog,
                    onVaultSearchFocusChanged = onVaultSearchFocusChanged,
                    onShowToastMessage = onShowToastMessage
                )

                TelegramFolderTab.NETWORK -> TelegramNetworkToolsBarAndHost(
                    selectedSubTab = selectedNetworkSubTab,
                    onSelectSubTab = onSelectNetworkSubTab
                ) { subTab ->
                    when (subTab) {
                        TelegramNetworkSubTab.IP_TOOLS -> TelegramIpToolsPane(
                            viewModel = viewModel,
                            ipToolsState = ipToolsState,
                            onCopyToClipboard = onCopyToClipboard
                        )

                        TelegramNetworkSubTab.SSH_RDP -> TelegramSshRdpPane(
                            uiState = uiState,
                            remoteViewModel = remoteViewModel,
                            remoteUiState = remoteUiState,
                            onPickSshPrivateKey = onPickSshPrivateKey,
                            onCopyToClipboard = onCopyToClipboard,
                            onShowToastMessage = onShowToastMessage
                        )

                        TelegramNetworkSubTab.TOPOLOGY -> TelegramTopologyPane(
                            topologyViewModel = topologyViewModel,
                            topologyUiState = topologyUiState,
                            onOpenTopologyViewer = onOpenTopologyViewer,
                            onClearViewingTopologyIdIfMatches = onClearViewingTopologyIdIfMatches,
                            onShowToastMessage = onShowToastMessage
                        )

                        TelegramNetworkSubTab.UTILITIES -> TelegramUtilitiesPane(
                            utilitiesViewModel = utilitiesViewModel,
                            utilitiesUiState = utilitiesUiState,
                            onCopyToClipboard = onCopyToClipboard,
                            onShowToastMessage = onShowToastMessage
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun TelegramCommandsPane(
    viewModel: MainViewModel,
    uiState: MainUiState,
    onOpenNewCommand: (String, String) -> Unit,
    onOpenEditCommand: (CommandItemEntity) -> Unit,
    onOpenNewNote: (String?, String?) -> Unit,
    onDeleteCommandTarget: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit,
    onViewAttachment: (AttachmentEntity) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    onCopyToClipboard: (String, String) -> Unit,
    onShareCommandText: (String) -> Unit
) {
    TelegramCommandsDirectList(
        uiState = uiState,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onCopyCommand = { cmd ->
            viewModel.markCopied(cmd.id)
            onCopyToClipboard(cmd.command, "دستور «${cmd.titleFa}» کپی شد")
        },
        onShareCommand = { cmd ->
            onShareCommandText("${cmd.titleFa}\n${cmd.command}")
        },
        onToggleFavorite = viewModel::toggleFavorite,
        onEditCommand = onOpenEditCommand,
        onDeleteCommand = onDeleteCommandTarget,
        onCustomizeParams = onCustomizeParams,
        onAttachMedia = onAttachMedia,
        onViewAttachment = onViewAttachment,
        onDeleteAttachment = onDeleteAttachment,
        onAddNoteForCommand = { cmd ->
            onOpenNewNote(cmd.categoryId, cmd.id)
        },
        onAddCommand = { onOpenNewCommand("", "") }
    )
}

@Composable
private fun TelegramNotesPane(
    viewModel: MainViewModel,
    uiState: MainUiState,
    onOpenNewCommand: (String, String) -> Unit,
    onOpenNewNote: (String?, String?) -> Unit,
    onOpenEditNote: (NoteEntity) -> Unit,
    onOpenCategoryDetail: (String, String?) -> Unit,
    onCopyToClipboard: (String, String) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    NotesScreen(
        uiState = uiState,
        onSearchQueryChange = viewModel::updateNoteSearchQuery,
        onSelectTagFilter = viewModel::selectNoteTagFilter,
        onTogglePinnedFilter = viewModel::toggleNotePinnedFilter,
        onToggleLinkedFilter = viewModel::toggleNoteLinkedFilter,
        onClearFilters = viewModel::clearNoteFilters,
        onAddNote = { onOpenNewNote(null, null) },
        onEditNote = onOpenEditNote,
        onTogglePin = viewModel::toggleNotePinned,
        onCopyNote = { note ->
            onCopyToClipboard("${note.title}\n${note.content}", "متن یادداشت کپی شد")
        },
        onDeleteNote = { note ->
            viewModel.deleteNote(note.id)
            onShowToastMessage("یادداشت «${note.title}» حذف شد")
        },
        onOpenLinkedCategory = { catId -> onOpenCategoryDetail(catId, null) },
        onOpenLinkedCommand = { cmd -> onOpenCategoryDetail(cmd.categoryId, cmd.id) },
        onSaveSelectionToCommands = { selectedText, linkedCategoryId ->
            onOpenNewCommand(linkedCategoryId.orEmpty(), selectedText)
        },
        onToggleNoteReminder = { note, enabled ->
            viewModel.toggleNoteReminderActive(note, enabled) { pastNote ->
                onOpenEditNote(pastNote)
                onShowToastMessage("زمان این یادآور گذشته است؛ لطفاً تاریخ و ساعت جدید را انتخاب کنید.")
            }
        },
        onToggleCompleted = viewModel::toggleNoteCompleted
    )
}

@Composable
private fun TelegramContractsPane(
    contractViewModel: ContractViewModel,
    contractUiState: ContractsUiState,
    onShowToastMessage: (String) -> Unit
) {
    ContractsScreen(
        uiState = contractUiState,
        onRefreshNow = contractViewModel::refreshNow,
        onSearchQueryChange = contractViewModel::updateSearchQuery,
        onSelectFilterChip = contractViewModel::selectFilterChip,
        onSelectCategoryFilter = contractViewModel::selectCategoryFilter,
        onAddContract = contractViewModel::openNewContractEditor,
        onEditContract = contractViewModel::openEditContractEditor,
        onRenewOneYear = { item ->
            contractViewModel.renewContractOneYear(item.contract.id) { updated ->
                if (updated != null) {
                    val nextDate = PersianCalendarUtils.formatJalaliNumeric(updated.endDateMillis)
                    onShowToastMessage("قرارداد «${updated.title}» تا $nextDate تمدید ۱ ساله شد")
                }
            }
        },
        onDeleteContract = { contract ->
            contractViewModel.deleteContract(contract.id) {
                onShowToastMessage("قرارداد «${contract.title}» حذف شد")
            }
        }
    )
}

@Composable
private fun TelegramChecklistsPane(
    checklistViewModel: ChecklistViewModel,
    checklistUiState: ChecklistsUiState,
    onOpenChecklistAttachment: (ChecklistAttachmentItem) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    ChecklistsScreen(
        uiState = checklistUiState,
        onSearchQueryChange = checklistViewModel::updateSearchQuery,
        onSelectCategory = checklistViewModel::selectCategory,
        onAddChecklist = checklistViewModel::openNewChecklistEditor,
        onEditChecklist = checklistViewModel::openEditChecklistEditor,
        onToggleStep = checklistViewModel::toggleStep,
        onResetSteps = { checklistId ->
            checklistViewModel.resetChecklistSteps(checklistId) {
                onShowToastMessage("تمامی مراحل چک‌لیست بازنشانی شدند")
            }
        },
        onDeleteChecklist = { item ->
            checklistViewModel.deleteChecklist(item.checklist.id) {
                onShowToastMessage("چک‌لیست «${item.checklist.title}» حذف شد")
            }
        },
        onOpenAttachment = onOpenChecklistAttachment
    )
}

@Composable
private fun TelegramContactsPane(
    contactsViewModel: ContactsDirectoryViewModel,
    contactsUiState: ContactsDirectoryUiState,
    onCopyToClipboard: (String, String) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    ContactsDirectoryScreen(
        uiState = contactsUiState,
        onSearchQueryChange = contactsViewModel::updateSearchQuery,
        onSelectTag = contactsViewModel::selectTag,
        onAddContact = contactsViewModel::openNewContactEditor,
        onEditContact = contactsViewModel::openEditContactEditor,
        onTogglePin = contactsViewModel::togglePin,
        onDeleteContact = { contact ->
            contactsViewModel.deleteContact(contact.id) {
                onShowToastMessage("مخاطب «${contact.name}» حذف شد")
            }
        },
        onCopyText = onCopyToClipboard
    )
}

@Composable
private fun TelegramVaultPane(
    vaultViewModel: VaultViewModel,
    vaultUiState: VaultUiState,
    onRequestVaultUnlock: () -> Unit,
    onOpenVaultImportSheet: () -> Unit,
    onOpenVaultSyncSheet: () -> Unit,
    onOpenVaultExportDialog: () -> Unit,
    onVaultSearchFocusChanged: (Boolean) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    val context = LocalContext.current
    VaultScreen(
        uiState = vaultUiState,
        onRequestUnlock = onRequestVaultUnlock,
        onOpenDeviceSecuritySettings = {
            VaultBiometricHelper.openDeviceSecuritySettings(context)
        },
        onLockNow = {
            vaultViewModel.lockVault()
            onShowToastMessage("خزانه حساب‌ها قفل شد.")
        },
        onSearchQueryChange = vaultViewModel::updateSearchQuery,
        onSelectCategory = vaultViewModel::selectCategory,
        onAddEntry = { vaultViewModel.openNewVaultEditor() },
        onEditEntry = { entry ->
            vaultViewModel.decryptForEditWithCredentials(entry) { res ->
                res.onSuccess { (ips, pairs) ->
                    vaultViewModel.openEditVaultEditor(entry, ips, pairs)
                }.onFailure { err ->
                    onShowToastMessage(
                        err.localizedMessage ?: "خطا در رمزگشایی رمز حساب."
                    )
                }
            }
        },
        onDeleteEntry = { entry ->
            vaultViewModel.deleteVaultEntry(entry.id)
            onShowToastMessage("حساب «${entry.title}» حذف شد.")
        },
        onToggleRevealPassword = { entry ->
            vaultViewModel.togglePasswordReveal(entry) { err ->
                onShowToastMessage(err)
            }
        },
        onCopyUsername = { entry ->
            vaultViewModel.copyUsername(entry, onShowToastMessage)
        },
        onCopyPassword = { entry ->
            vaultViewModel.copyPasswordWithAutoClear(entry, onShowToastMessage)
        },
        onClearClipboardNow = {
            vaultViewModel.clearSensitiveClipboardNow()
            onShowToastMessage("کلیپ‌بورد پاک‌سازی شد.")
        },
        onOpenImportSheet = onOpenVaultImportSheet,
        onOpenVaultSync = onOpenVaultSyncSheet,
        onToggleMultiSelect = vaultViewModel::toggleMultiSelectMode,
        onStartMultiSelectWithEntry = vaultViewModel::startMultiSelectWithEntry,
        onToggleSelectEntry = vaultViewModel::toggleSelectEntry,
        onSelectAllEntries = vaultViewModel::selectAllVisibleEntries,
        onCancelSelection = vaultViewModel::cancelMultiSelectMode,
        onDeleteSelected = {
            vaultViewModel.deleteSelectedEntries { res ->
                res.onSuccess { count ->
                    onShowToastMessage(
                        if (count > 0) "$count مورد انتخاب‌شده حذف شدند."
                        else "موردی برای حذف انتخاب نشده است."
                    )
                }.onFailure { err ->
                    onShowToastMessage(
                        err.localizedMessage ?: "خطا در حذف حساب‌های انتخاب‌شده."
                    )
                }
            }
        },
        onDeleteAll = {
            vaultViewModel.deleteAllEntries { res ->
                res.onSuccess { count ->
                    onShowToastMessage(
                        if (count > 0) "همه پسوردها حذف شدند ($count مورد)."
                        else "همه پسوردها حذف شدند."
                    )
                }.onFailure { err ->
                    onShowToastMessage(
                        err.localizedMessage ?: "خطا در حذف همه پسوردها."
                    )
                }
            }
        },
        onToggleRevealPairPassword = { entry, pairIndex ->
            vaultViewModel.togglePairPasswordReveal(entry, pairIndex) { err ->
                onShowToastMessage(err)
            }
        },
        onCopyIp = { entry, ip ->
            vaultViewModel.copyIp(entry.title, ip, onShowToastMessage)
        },
        onCopyPairUsername = { entry, username ->
            vaultViewModel.copyPairUsername(entry.title, username, onShowToastMessage)
        },
        onCopyPairPassword = { entry, pairIndex ->
            vaultViewModel.copyPairPasswordWithAutoClear(entry, pairIndex, onShowToastMessage)
        },
        onMergeSelected = { primaryEntryId, mergedTitle, mergedCategory, onDone ->
            vaultViewModel.mergeSelectedEntries(
                primaryEntryId = primaryEntryId,
                mergedTitle = mergedTitle,
                mergedCategory = mergedCategory
            ) { res ->
                res.onSuccess {
                    onShowToastMessage("موارد انتخاب‌شده با موفقیت ادغام شدند")
                }.onFailure { err ->
                    onShowToastMessage(
                        err.localizedMessage ?: "خطا در ادغام موارد انتخاب‌شده."
                    )
                }
                onDone(res)
            }
        },
        onSelectDuplicateGroupForMerge = vaultViewModel::selectDuplicateGroupForMerge,
        onOpenExportDialog = onOpenVaultExportDialog,
        onSearchFocusChanged = onVaultSearchFocusChanged
    )
}

@Composable
private fun TelegramIpToolsPane(
    viewModel: MainViewModel,
    ipToolsState: IpToolsUiState,
    onCopyToClipboard: (String, String) -> Unit
) {
    IpToolsScreen(
        uiState = ipToolsState,
        onAppear = viewModel::loadDeviceIpIfNeeded,
        onRefreshDeviceIp = viewModel::refreshDeviceIpInfo,
        onSelectTool = viewModel::selectIpToolTab,
        onPingHostChange = viewModel::updatePingHost,
        onPingCountChange = viewModel::updatePingCount,
        onPingTimeoutChange = viewModel::updatePingTimeoutSec,
        onStartPing = viewModel::startPing,
        onStopPing = viewModel::stopPing,
        onClearPing = viewModel::clearPingResult,
        onDnsQueryChange = viewModel::updateDnsQuery,
        onSelectDnsRecordType = viewModel::selectDnsRecordType,
        onStartDns = viewModel::startDnsLookup,
        onStopDns = viewModel::stopDnsLookup,
        onClearDns = viewModel::clearDnsResult,
        onTracerouteTargetChange = viewModel::updateTracerouteTarget,
        onTracerouteMaxHopsChange = viewModel::updateTracerouteMaxHops,
        onStartTraceroute = viewModel::startTraceroute,
        onStopTraceroute = viewModel::stopTraceroute,
        onClearTraceroute = viewModel::clearTracerouteResult,
        onPortScanHostChange = viewModel::updatePortScanHost,
        onPortScanPortsChange = viewModel::updatePortScanPorts,
        onPortScanTimeoutChange = viewModel::updatePortScanTimeoutMs,
        onApplyCommonPorts = viewModel::applyCommonPortsPreset,
        onStartPortScan = viewModel::startPortScan,
        onStopPortScan = viewModel::stopPortScan,
        onClearPortScan = viewModel::clearPortScanResult,
        onCalcIpOrCidrChange = viewModel::updateCalcIpOrCidr,
        onCalcMaskChange = viewModel::updateCalcMaskInput,
        onCalculateSubnet = viewModel::calculateSubnet,
        onClearCalc = viewModel::clearCalcResult,
        onWhoisQueryChange = viewModel::updateWhoisQuery,
        onStartWhois = viewModel::startWhoisLookup,
        onStopWhois = viewModel::stopWhoisLookup,
        onClearWhois = viewModel::clearWhoisResult,
        onBlacklistIpChange = viewModel::updateBlacklistIp,
        onStartBlacklist = viewModel::startBlacklistCheck,
        onStopBlacklist = viewModel::stopBlacklistCheck,
        onClearBlacklist = viewModel::clearBlacklistResult,
        onCopyText = onCopyToClipboard
    )
}

@Composable
private fun TelegramSshRdpPane(
    uiState: MainUiState,
    remoteViewModel: RemoteViewModel,
    remoteUiState: RemoteUiState,
    onPickSshPrivateKey: () -> Unit,
    onCopyToClipboard: (String, String) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    SshRdpScreen(
        uiState = remoteUiState,
        catalogCategories = uiState.allCategoriesRaw,
        catalogCommands = uiState.allCommands,
        onSelectTab = remoteViewModel::selectTab,
        onNewSshProfile = remoteViewModel::newSshProfileForm,
        onLoadSshProfile = remoteViewModel::loadSshProfile,
        onSshTitleChange = remoteViewModel::updateSshTitle,
        onSshHostChange = remoteViewModel::updateSshHost,
        onSshPortChange = remoteViewModel::updateSshPort,
        onSshUsernameChange = remoteViewModel::updateSshUsername,
        onSelectSshAuthType = remoteViewModel::selectSshAuthType,
        onSshPasswordChange = remoteViewModel::updateSshPassword,
        onSshPrivateKeyChange = remoteViewModel::updateSshPrivateKey,
        onSshKeyPassphraseChange = remoteViewModel::updateSshKeyPassphrase,
        onToggleSshSaveSecret = remoteViewModel::toggleSshSaveSecret,
        onSshNotesChange = remoteViewModel::updateSshNotes,
        onPickPrivateKeyFile = onPickSshPrivateKey,
        onSaveSshProfile = {
            remoteViewModel.saveCurrentSshProfile { msg ->
                if (msg.isNotBlank()) onShowToastMessage(msg)
            }
        },
        onConnectSsh = remoteViewModel::connectSsh,
        onDisconnectSsh = { remoteViewModel.disconnectSsh(silent = false) },
        onRespondHostKey = remoteViewModel::respondToHostKeyChallenge,
        onSshCommandInputChange = remoteViewModel::updateSshCommandInput,
        onExecuteSshCommand = remoteViewModel::executeSshCommand,
        onCancelSshCommand = remoteViewModel::cancelRunningSshCommand,
        onClearSshOutput = remoteViewModel::clearSshOutput,
        onInjectCatalogCommand = remoteViewModel::injectCatalogCommand,
        onRevokeKnownHost = remoteViewModel::revokeKnownHost,
        onClearAllKnownHosts = remoteViewModel::clearAllKnownHosts,
        onNewRdpProfile = remoteViewModel::newRdpProfileForm,
        onLoadRdpProfile = remoteViewModel::loadRdpProfile,
        onRdpTitleChange = remoteViewModel::updateRdpTitle,
        onRdpHostChange = remoteViewModel::updateRdpHost,
        onRdpPortChange = remoteViewModel::updateRdpPort,
        onRdpUsernameChange = remoteViewModel::updateRdpUsername,
        onRdpDomainChange = remoteViewModel::updateRdpDomain,
        onRdpPasswordChange = remoteViewModel::updateRdpPassword,
        onToggleRdpSaveSecret = remoteViewModel::toggleRdpSaveSecret,
        onToggleRdpFullscreen = remoteViewModel::toggleRdpFullscreen,
        onSelectRdpResolution = remoteViewModel::selectRdpResolution,
        onRdpNotesChange = remoteViewModel::updateRdpNotes,
        onSaveRdpProfile = {
            remoteViewModel.saveCurrentRdpProfile { msg ->
                if (msg.isNotBlank()) onShowToastMessage(msg)
            }
        },
        onCheckRdpPort = remoteViewModel::checkRdpPortReachability,
        onCancelRdpPortCheck = remoteViewModel::cancelRdpPortCheck,
        onLaunchRdp = { remoteViewModel.launchRdpSession(onShowToastMessage) },
        onShareRdpFile = { remoteViewModel.exportAndShareRdpFile(onShowToastMessage) },
        onDismissRdpNoClient = remoteViewModel::dismissRdpNoClientDialog,
        onDeleteProfile = { id ->
            remoteViewModel.deleteProfile(id)
            onShowToastMessage("پروفایل اتصال حذف شد.")
        },
        onCopyText = onCopyToClipboard,
        onShowMessage = onShowToastMessage
    )
}

@Composable
private fun TelegramTopologyPane(
    topologyViewModel: TopologyViewModel,
    topologyUiState: TopologyUiState,
    onOpenTopologyViewer: (TopologyMapEntity) -> Unit,
    onClearViewingTopologyIdIfMatches: (String) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    val context = LocalContext.current
    TopologyScreen(
        uiState = topologyUiState,
        onSearchQueryChange = topologyViewModel::updateSearchQuery,
        onSelectTypeFilter = topologyViewModel::selectTypeFilter,
        onSelectCategoryFilter = topologyViewModel::selectCategoryFilter,
        onAddTopology = topologyViewModel::openNewTopologyEditor,
        onOpenViewer = onOpenTopologyViewer,
        onEditTopology = topologyViewModel::openEditTopologyEditor,
        onShareTopology = { map ->
            TopologyStorage.shareTopologyFile(context, map).onFailure {
                onShowToastMessage(it.localizedMessage ?: "خطا در اشتراک‌گذاری نقشه")
            }
        },
        onDeleteTopology = { map ->
            topologyViewModel.deleteTopology(map.id) {
                onClearViewingTopologyIdIfMatches(map.id)
                onShowToastMessage("نقشه «${map.title}» و فایل آن حذف شدند")
            }
        }
    )
}

@Composable
private fun TelegramUtilitiesPane(
    utilitiesViewModel: UtilitiesViewModel,
    utilitiesUiState: UtilitiesUiState,
    onCopyToClipboard: (String, String) -> Unit,
    onShowToastMessage: (String) -> Unit
) {
    UtilitiesScreen(
        uiState = utilitiesUiState,
        onSelectTab = utilitiesViewModel::selectTab,
        onCalcAppendToken = utilitiesViewModel::appendCalcToken,
        onCalcBackspace = utilitiesViewModel::backspaceCalc,
        onCalcClear = utilitiesViewModel::clearCalc,
        onCalcEvaluate = utilitiesViewModel::evaluateCalc,
        onCalcApplyHistory = utilitiesViewModel::applyCalcHistoryItem,
        onCalcClearHistory = utilitiesViewModel::clearCalcHistory,
        onPasswordOptionsChange = utilitiesViewModel::updatePasswordOptions,
        onRegeneratePassword = utilitiesViewModel::regeneratePassword,
        onBaseInputChange = utilitiesViewModel::updateBaseInput,
        onStorageInputChange = utilitiesViewModel::updateStorageConversion,
        onBandwidthInputChange = utilitiesViewModel::updateBandwidthConversion,
        onJalaliInputChange = utilitiesViewModel::updateJalaliInput,
        onGregorianInputChange = utilitiesViewModel::updateGregorianInput,
        onSetDateConverterToday = utilitiesViewModel::setConverterToToday,
        onDiffDatesChange = utilitiesViewModel::updateDiffDates,
        formatDaysDifferenceFa = utilitiesViewModel::formatDaysDifferenceFa,
        onBeforeTextChange = utilitiesViewModel::updateBeforeText,
        onAfterTextChange = utilitiesViewModel::updateAfterText,
        onRemoveDuplicatesBefore = utilitiesViewModel::removeDuplicateLinesInBeforeText,
        onRemoveBlankLinesBefore = utilitiesViewModel::removeExtraBlankLinesInBeforeText,
        onRemoveDuplicatesAfter = utilitiesViewModel::removeDuplicateLinesInAfterText,
        onRemoveBlankLinesAfter = utilitiesViewModel::removeExtraBlankLinesInAfterText,
        onSwapDiffTexts = utilitiesViewModel::swapDiffTexts,
        onClearDiffTexts = utilitiesViewModel::clearDiffTexts,
        onReferenceSearchChange = utilitiesViewModel::updateReferenceSearch,
        onReferenceFilterSelect = utilitiesViewModel::selectReferenceFilter,
        onOpenAddCustomReference = { utilitiesViewModel.openNewCustomReference() },
        onOpenEditCustomReference = utilitiesViewModel::openEditCustomReference,
        onRequestDeleteCustomReference = utilitiesViewModel::requestDeleteCustomReference,
        onDismissDeleteCustomReference = utilitiesViewModel::dismissDeleteCustomReference,
        onConfirmDeleteCustomReference = {
            utilitiesViewModel.confirmDeleteCustomReference { deleted ->
                onShowToastMessage("مورد سفارشی «${deleted.codeOrPort}» حذف شد")
            }
        },
        onUpdateReferenceEditorForm = utilitiesViewModel::updateReferenceEditorForm,
        onCloseReferenceEditor = utilitiesViewModel::closeReferenceEditor,
        onSaveReferenceEditor = {
            utilitiesViewModel.saveReferenceEntry { res ->
                res.onSuccess { isNew ->
                    onShowToastMessage(
                        if (isNew) "مورد سفارشی جدید ذخیره شد" else "تغییرات مورد سفارشی ذخیره شد"
                    )
                }
            }
        },
        onCopyText = onCopyToClipboard
    )
}
