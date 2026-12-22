package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.OnlineUpdateResult
import com.example.data.local.AppChangelogEntryDto
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.ChecklistAttachmentItem
import com.example.data.local.ChecklistAttachmentStorage
import com.example.data.local.CommandItemEntity
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.ContractAttachmentStorage
import com.example.data.local.NoteEntity
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.TopologyStorage
import com.example.data.local.VaultPhotoStorage
import com.example.data.reminder.NoteReminderScheduler
import com.example.data.reminder.NotificationNavigationRouter
import com.example.data.reminder.NotificationRouteParser
import com.example.data.worker.ContractReminderWorker
import com.example.ui.AppLockHelper
import com.example.widget.ITToolkitWidgetData
import com.example.ui.AppLockScreenOverlay
import com.example.ui.ChecklistViewModel
import com.example.ui.ChecklistsUiState
import com.example.ui.ContactsDirectoryUiState
import com.example.ui.ContactsDirectoryViewModel
import com.example.ui.ContractViewModel
import com.example.ui.ContractsUiState
import com.example.ui.FullBackupUiState
import com.example.ui.MainViewModel
import com.example.ui.ProjectsTasksUiState
import com.example.ui.ProjectsTasksViewModel
import com.example.ui.RemoteUiState
import com.example.ui.RemoteViewModel
import com.example.ui.SelectiveSyncUiState
import com.example.ui.TopologyUiState
import com.example.ui.TopologyViewModel
import com.example.ui.UtilitiesUiState
import com.example.ui.UtilitiesViewModel
import com.example.ui.VaultAuthAvailability
import com.example.ui.VaultBiometricHelper
import com.example.ui.VaultUiState
import com.example.ui.VaultViewModel
import com.example.ui.components.AddAttachmentChoiceDialog
import com.example.ui.components.ChangelogHistoryDialog
import com.example.ui.components.ConfigurableBottomNavigationBar
import com.example.ui.components.ConfigurableTopNavigationChrome
import com.example.ui.components.ImageViewerDialog
import com.example.ui.components.SkyCloudBackdrop
import com.example.ui.components.TextFileViewerDialog
import com.example.ui.components.TopologyViewerDialog
import com.example.ui.components.WhatsNewAfterUpdateDialog
import com.example.ui.screens.CategoryDetailScreen
import com.example.ui.screens.CategoryEditorSheet
import com.example.ui.screens.ChecklistAttachmentPreviewDialog
import com.example.ui.screens.ChecklistEditorDialog
import com.example.ui.screens.ChecklistsScreen
import com.example.ui.screens.CommandEditorScreen
import com.example.ui.screens.ContactEditorDialog
import com.example.ui.screens.ContactsDirectoryScreen
import com.example.ui.screens.ContractAttachmentPreviewDialog
import com.example.ui.screens.ContractDetailsDialog
import com.example.ui.screens.ContractEditorDialog
import com.example.ui.screens.ContractsScreen
import com.example.ui.screens.CsvImportMappingDialog
import com.example.ui.screens.CsvImportSummaryDialog
import com.example.ui.screens.EncryptedVaultUnlockDialog
import com.example.ui.screens.FavoritesAndRecentScreen
import com.example.ui.screens.GlobalSearchDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.screens.IpToolsScreen
import com.example.ui.screens.JsonImportPreviewDialog
import com.example.ui.screens.JsonImportSummaryDialog
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.ParameterBuilderSheet
import com.example.ui.screens.ProjectEditorSheet
import com.example.ui.screens.ProjectsTasksScreen
import com.example.ui.screens.SshRdpScreen
import com.example.ui.screens.TaskEditorSheet
import com.example.ui.screens.TopologyEditorDialog
import com.example.ui.screens.TopologyScreen
import com.example.ui.screens.UpdateAndManageScreen
import com.example.ui.screens.UtilitiesScreen
import com.example.ui.screens.VaultEntryEditorSheet
import com.example.ui.screens.VaultExportDialog
import com.example.ui.screens.VaultExportFormat
import com.example.ui.screens.VaultGitHubSyncSheet
import com.example.ui.screens.VaultImportSheet
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.WorkspaceCsvJsonDialog
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

const val ROUTE_HUB = "hub"
const val ROUTE_MENU = "menu"
const val ROUTE_FAVORITES = "favorites"
const val ROUTE_NOTES = "notes"
const val ROUTE_CONTRACTS = "contracts"
const val ROUTE_CHECKLISTS = "checklists"
const val ROUTE_PROJECTS = "projects"
const val ROUTE_CONTACTS = "contacts"
const val ROUTE_TOPOLOGY = "topology"
const val ROUTE_VAULT = "vault"
const val ROUTE_IP_TOOLS = "ip_tools"
const val ROUTE_SSH_RDP = "ssh_rdp"
const val ROUTE_UTILITIES = "utilities"
const val ROUTE_MANAGE = "manage"
const val ROUTE_CATEGORY_DETAIL = "category_detail/{categoryId}"
const val ROUTE_NOTE_EDITOR = "note_editor"
const val ROUTE_COMMAND_EDITOR = "command_editor"

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

class MainActivity : FragmentActivity() {
    private val latestIntentState = androidx.compose.runtime.mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        latestIntentState.value = intent
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val vaultViewModel: VaultViewModel = viewModel()
            val remoteViewModel: RemoteViewModel = viewModel()
            val contractViewModel: ContractViewModel = viewModel()
            val topologyViewModel: TopologyViewModel = viewModel()
            val checklistViewModel: ChecklistViewModel = viewModel()
            val contactsViewModel: ContactsDirectoryViewModel = viewModel()
            val utilitiesViewModel: UtilitiesViewModel = viewModel()
            val projectsTasksViewModel: ProjectsTasksViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val vaultUiState by vaultViewModel.uiState.collectAsStateWithLifecycle()
            val remoteUiState by remoteViewModel.uiState.collectAsStateWithLifecycle()
            val contractUiState by contractViewModel.uiState.collectAsStateWithLifecycle()
            val topologyUiState by topologyViewModel.uiState.collectAsStateWithLifecycle()
            val checklistUiState by checklistViewModel.uiState.collectAsStateWithLifecycle()
            val contactsUiState by contactsViewModel.uiState.collectAsStateWithLifecycle()
            val utilitiesUiState by utilitiesViewModel.uiState.collectAsStateWithLifecycle()
            val projectsUiState by projectsTasksViewModel.uiState.collectAsStateWithLifecycle()
            val ipToolsState by viewModel.ipToolsState.collectAsStateWithLifecycle()
            val updateState by viewModel.updateUiState.collectAsStateWithLifecycle()
            val selectiveSyncState by viewModel.selectiveSyncUiState.collectAsStateWithLifecycle()
            val fullBackupState by viewModel.fullBackupUiState.collectAsStateWithLifecycle()
            val launchUpdatePrompt by viewModel.launchUpdatePrompt.collectAsStateWithLifecycle()
            val allChangelogEntries by viewModel.allChangelogEntries.collectAsStateWithLifecycle()
            val whatsNewEntry by viewModel.whatsNewEntry.collectAsStateWithLifecycle()

            ITCommandsTheme(themeMode = uiState.settings.themeMode) {
                ITCommandsApp(
                    viewModel = viewModel,
                    vaultViewModel = vaultViewModel,
                    remoteViewModel = remoteViewModel,
                    contractViewModel = contractViewModel,
                    topologyViewModel = topologyViewModel,
                    checklistViewModel = checklistViewModel,
                    contactsViewModel = contactsViewModel,
                    utilitiesViewModel = utilitiesViewModel,
                    projectsTasksViewModel = projectsTasksViewModel,
                    uiState = uiState,
                    vaultUiState = vaultUiState,
                    remoteUiState = remoteUiState,
                    contractUiState = contractUiState,
                    topologyUiState = topologyUiState,
                    checklistUiState = checklistUiState,
                    contactsUiState = contactsUiState,
                    utilitiesUiState = utilitiesUiState,
                    projectsUiState = projectsUiState,
                    ipToolsState = ipToolsState,
                    updateState = updateState,
                    selectiveSyncState = selectiveSyncState,
                    fullBackupState = fullBackupState,
                    launchUpdatePrompt = launchUpdatePrompt,
                    allChangelogEntries = allChangelogEntries,
                    whatsNewEntry = whatsNewEntry,
                    latestIntentState = latestIntentState.value
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntentState.value = intent
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ITCommandsApp(
    viewModel: MainViewModel,
    vaultViewModel: VaultViewModel,
    remoteViewModel: RemoteViewModel,
    contractViewModel: ContractViewModel,
    topologyViewModel: TopologyViewModel,
    checklistViewModel: ChecklistViewModel,
    contactsViewModel: ContactsDirectoryViewModel,
    utilitiesViewModel: UtilitiesViewModel,
    projectsTasksViewModel: ProjectsTasksViewModel,
    uiState: com.example.ui.MainUiState,
    vaultUiState: VaultUiState,
    remoteUiState: RemoteUiState,
    contractUiState: ContractsUiState,
    topologyUiState: TopologyUiState,
    checklistUiState: ChecklistsUiState,
    contactsUiState: ContactsDirectoryUiState,
    utilitiesUiState: UtilitiesUiState,
    projectsUiState: ProjectsTasksUiState,
    ipToolsState: com.example.ui.IpToolsUiState,
    updateState: com.example.ui.UpdateUiState,
    selectiveSyncState: SelectiveSyncUiState,
    fullBackupState: FullBackupUiState,
    launchUpdatePrompt: OnlineUpdateResult.UpdateAvailable?,
    allChangelogEntries: List<AppChangelogEntryDto>,
    whatsNewEntry: AppChangelogEntryDto?,
    latestIntentState: Intent?
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val noteEditorState by viewModel.noteEditorState.collectAsStateWithLifecycle()
    val commandEditorState by viewModel.commandEditorState.collectAsStateWithLifecycle()
    val noteDrafts by viewModel.noteDrafts.collectAsStateWithLifecycle()
    val commandDrafts by viewModel.commandDrafts.collectAsStateWithLifecycle()
    val noteDraftSavedAt by viewModel.noteDraftSavedAt.collectAsStateWithLifecycle()
    val commandDraftSavedAt by viewModel.commandDraftSavedAt.collectAsStateWithLifecycle()

    val latestNoteDraft = remember(noteDrafts) { noteDrafts.values.maxByOrNull { it.updatedAt } }
    val latestCommandDraft = remember(commandDrafts) { commandDrafts.values.maxByOrNull { it.updatedAt } }

    // Today's date badge (auto-refreshed on app open and ON_RESUME)
    var todayDateRefreshMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val todayDateInfo = remember(todayDateRefreshMillis) {
        PersianCalendarUtils.getTodayDateBadgeInfo(todayDateRefreshMillis)
    }

    // App-level biometric lock state (persists across rotation while app stays in foreground)
    var appUnlockedInSession by rememberSaveable { mutableStateOf(false) }
    var appLockError by remember { mutableStateOf<String?>(null) }
    var appLockNeedsSetup by remember { mutableStateOf(false) }
    var appPromptAutoLaunched by remember { mutableStateOf(false) }
    val showAppLockOverlay = uiState.settings.appBiometricLockEnabled && !appUnlockedInSession

    // Modal sheet & dialog states (saveable across theme/config changes)
    var showCategoryEditor by rememberSaveable { mutableStateOf(false) }
    var editingCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var showVaultSyncSheet by rememberSaveable { mutableStateOf(false) }
    var showVaultImportSheet by rememberSaveable { mutableStateOf(false) }
    var showVaultExportDialog by rememberSaveable { mutableStateOf(false) }
    var showGlobalSearchDialog by rememberSaveable { mutableStateOf(false) }
    var showWorkspaceCsvJsonDialog by rememberSaveable { mutableStateOf(false) }
    var showChangelogDialog by rememberSaveable { mutableStateOf(false) }
    var pendingVaultExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedVaultUri by remember { mutableStateOf<Uri?>(null) }

    var parameterTarget by remember { mutableStateOf<Pair<CommandItemEntity, List<String>>?>(null) }
    var deleteCommandTarget by remember { mutableStateOf<CommandItemEntity?>(null) }
    var attachChoiceTarget by remember { mutableStateOf<CommandItemEntity?>(null) }
    var pendingAttachCommandId by rememberSaveable { mutableStateOf(AttachmentEntity.GENERAL_LIBRARY_ID) }
    var viewingAttachment by remember { mutableStateOf<AttachmentEntity?>(null) }
    var viewingChecklistAttachment by remember { mutableStateOf<ChecklistAttachmentItem?>(null) }
    var viewingTopologyId by rememberSaveable { mutableStateOf<String?>(null) }
    var viewingContractId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReminderOpenNoteId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingOpenContractId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingOpenProjectTaskTarget by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var pendingOpenVaultItemId by rememberSaveable { mutableStateOf<String?>(null) }

    fun safePopBackStack() {
        viewModel.setHighlightedCommand(null)
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        } else {
            val popped = navController.popBackStack(ROUTE_HUB, inclusive = false)
            if (!popped && navController.currentDestination?.route != ROUTE_HUB) {
                navController.navigate(ROUTE_HUB) {
                    popUpTo(ROUTE_HUB) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }

    fun exitEditorRoute(expectedRoute: String) {
        if (navController.currentDestination?.route != expectedRoute) return
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack(expectedRoute, inclusive = true)
        } else {
            navController.navigate(ROUTE_HUB) {
                popUpTo(expectedRoute) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    fun openNewCommand(categoryId: String = "", prefilledCommand: String = "") {
        viewModel.openNewCommandEditor(categoryId = categoryId, prefilledCommand = prefilledCommand)
        navController.navigate(ROUTE_COMMAND_EDITOR) {
            launchSingleTop = true
        }
    }

    fun openEditCommand(cmd: CommandItemEntity) {
        viewModel.openEditCommandEditor(cmd)
        navController.navigate(ROUTE_COMMAND_EDITOR) {
            launchSingleTop = true
        }
    }

    fun openNewNote(categoryId: String? = null, commandId: String? = null) {
        viewModel.openNewNoteEditor(categoryId = categoryId, commandId = commandId)
        navController.navigate(ROUTE_NOTE_EDITOR) {
            launchSingleTop = true
        }
    }

    fun openEditNote(note: NoteEntity) {
        viewModel.openEditNoteEditor(note)
        navController.navigate(ROUTE_NOTE_EDITOR) {
            launchSingleTop = true
        }
    }

    fun showToastMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(selectiveSyncState) {
        when (selectiveSyncState) {
            is SelectiveSyncUiState.Success -> {
                showToastMessage(selectiveSyncState.messageFa)
            }
            is SelectiveSyncUiState.Conflict -> {
                showToastMessage(selectiveSyncState.messageFa)
            }
            is SelectiveSyncUiState.Error -> {
                showToastMessage(selectiveSyncState.messageFa)
            }
            else -> Unit
        }
    }

    fun copyToClipboard(text: String, toastMessage: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("IT Command", text))
        showToastMessage(toastMessage)
    }

    fun shareCommandText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری دستور"))
    }

    var pendingVaultReplacePhotoId by remember { mutableStateOf<String?>(null) }
    var pendingVaultCameraFile by remember { mutableStateOf<java.io.File?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            viewModel.attachUriToCommand(
                commandId = pendingAttachCommandId,
                uri = uri,
                forceIsImage = true
            ) { res ->
                res.onSuccess { showToastMessage("تصویر «${it.fileName}» با موفقیت آپلود و ذخیره شد") }
                    .onFailure { showToastMessage("خطا در آپلود تصویر: ${it.localizedMessage}") }
            }
        }
    }

    val vaultDocumentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        val replaceId = pendingVaultReplacePhotoId
        pendingVaultReplacePhotoId = null
        if (uri != null) {
            vaultViewModel.importVaultPhotoFromUri(uri, replacePhotoId = replaceId) { res ->
                res.onSuccess { added ->
                    showToastMessage(
                        if (replaceId != null) "فایل «${added.displayName}» جایگزین شد"
                        else "فایل «${added.displayName}» پیوست شد"
                    )
                }.onFailure { err ->
                    showToastMessage(err.localizedMessage ?: "خطا در ذخیره فایل پیوست")
                }
            }
        }
    }

    val vaultPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        val replaceId = pendingVaultReplacePhotoId
        pendingVaultReplacePhotoId = null
        if (uri != null) {
            vaultViewModel.importVaultPhotoFromUri(uri, replacePhotoId = replaceId) { res ->
                res.onSuccess { added ->
                    showToastMessage(
                        if (replaceId != null) "تصویر «${added.displayName}» جایگزین شد"
                        else "تصویر «${added.displayName}» پیوست شد"
                    )
                }.onFailure { err ->
                    showToastMessage(err.localizedMessage ?: "خطا در ذخیره تصویر")
                }
            }
        }
    }

    val vaultCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        val tempFile = pendingVaultCameraFile
        pendingVaultCameraFile = null
        val replaceId = pendingVaultReplacePhotoId
        pendingVaultReplacePhotoId = null
        if (success && tempFile != null) {
            vaultViewModel.importVaultCameraFile(tempFile, replacePhotoId = replaceId) { res ->
                res.onSuccess { added ->
                    showToastMessage("تصویر دوربین «${added.displayName}» پیوست شد")
                }.onFailure { err ->
                    showToastMessage(err.localizedMessage ?: "خطا در ذخیره تصویر دوربین")
                }
            }
        } else if (tempFile != null) {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    fun launchVaultCameraCapture() {
        scope.launch {
            val tempRes = VaultPhotoStorage.createTempCameraCapture(context)
            tempRes.onSuccess { (file, uri) ->
                pendingVaultCameraFile = file
                vaultViewModel.awaitingExternalPicker = true
                viewModel.awaitingExternalPicker = true
                vaultCameraLauncher.launch(uri)
            }.onFailure { err ->
                vaultViewModel.awaitingExternalPicker = false
                viewModel.awaitingExternalPicker = false
                showToastMessage(err.localizedMessage ?: "خطا در آماده‌سازی دوربین")
            }
        }
    }

    val vaultCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (granted) {
            launchVaultCameraCapture()
        } else {
            showToastMessage("برای عکسبرداری از پیوست، دسترسی به دوربین مورد نیاز است.")
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            viewModel.attachUriToCommand(
                commandId = pendingAttachCommandId,
                uri = uri,
                forceIsImage = false
            ) { res ->
                res.onSuccess { showToastMessage("فایل «${it.fileName}» با موفقیت آپلود و ذخیره شد") }
                    .onFailure { showToastMessage("خطا در آپلود فایل: ${it.localizedMessage}") }
            }
        }
    }

    val csvVaultPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            showVaultImportSheet = false
            vaultViewModel.parseCsvFromUri(uri) { err ->
                showToastMessage(err)
            }
        }
    }

    val jsonVaultPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            showVaultImportSheet = false
            vaultViewModel.parseJsonFromUri(uri) { err ->
                showToastMessage(err)
            }
        }
    }

    val jsonTemplateExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            vaultViewModel.exportJsonTemplateToUri(uri) { res ->
                res.onSuccess { showToastMessage(it) }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در ذخیره فایل قالب.") }
            }
        }
    }

    val encryptedVaultPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            showVaultImportSheet = false
            pendingEncryptedVaultUri = uri
        }
    }

    val exportVaultPlainCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            vaultViewModel.exportVaultPlainCsvToUri(uri) { res ->
                res.onSuccess { showToastMessage(it) }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در خروجی CSV خزانه.") }
            }
        }
    }

    val exportVaultPlainJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            vaultViewModel.exportVaultPlainJsonToUri(uri) { res ->
                res.onSuccess { showToastMessage(it) }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در خروجی JSON خزانه.") }
            }
        }
    }

    val exportVaultEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        vaultViewModel.awaitingExternalPicker = false
        viewModel.awaitingExternalPicker = false
        val passphrase = pendingVaultExportPassphrase
        pendingVaultExportPassphrase = null
        if (uri != null && !passphrase.isNullOrBlank()) {
            vaultViewModel.exportVaultEncryptedToUri(uri, passphrase) { res ->
                res.onSuccess { showToastMessage(it) }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در خروجی رمزنگاری‌شده خزانه.") }
            }
        }
    }

    val sshPrivateKeyPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            remoteViewModel.importPrivateKeyFromUri(uri) { msg ->
                showToastMessage(msg)
            }
        }
    }

    val topologyFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            topologyViewModel.attachPickedDocumentUri(uri) { err ->
                showToastMessage(err)
            }
        }
    }

    val checklistAttachmentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.awaitingExternalPicker = false
        if (uris.isNotEmpty()) {
            checklistViewModel.importAttachmentsFromUris(uris) { err ->
                showToastMessage(err)
            }
        }
    }

    var isPickingContractAttachment by remember { mutableStateOf(false) }
    var viewingContractAttachment by remember { mutableStateOf<ContractAttachmentItem?>(null) }
    var pendingContractCameraFile by remember { mutableStateOf<java.io.File?>(null) }

    val contractDocPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        isPickingContractAttachment = false
        if (uri != null) {
            contractViewModel.addContractAttachmentUri(uri) { res ->
                res.onSuccess { showToastMessage("فایل «${it.displayName}» ضمیمه شد") }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در پیوست فایل") }
            }
        }
    }

    val contractGalleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        isPickingContractAttachment = false
        if (uri != null) {
            contractViewModel.addContractAttachmentUri(uri) { res ->
                res.onSuccess { showToastMessage("تصویر «${it.displayName}» ضمیمه شد") }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در پیوست تصویر") }
            }
        }
    }

    val contractCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        viewModel.awaitingExternalPicker = false
        isPickingContractAttachment = false
        val tempFile = pendingContractCameraFile
        pendingContractCameraFile = null
        if (success && tempFile != null) {
            contractViewModel.importCapturedCameraFile(tempFile) { res ->
                res.onSuccess { showToastMessage("تصویر دوربین «${it.displayName}» ضمیمه شد") }
                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در ذخیره تصویر دوربین") }
            }
        } else if (tempFile != null) {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    fun launchContractCameraCapture() {
        isPickingContractAttachment = true
        scope.launch {
            val tempRes = ContractAttachmentStorage.createTempCameraCapture(context)
            tempRes.onSuccess { (file, uri) ->
                pendingContractCameraFile = file
                viewModel.awaitingExternalPicker = true
                contractCameraLauncher.launch(uri)
            }.onFailure { err ->
                viewModel.awaitingExternalPicker = false
                isPickingContractAttachment = false
                showToastMessage(err.localizedMessage ?: "خطا در آماده‌سازی دوربین")
            }
        }
    }

    val contractCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.awaitingExternalPicker = false
        if (granted) {
            launchContractCameraCapture()
        } else {
            isPickingContractAttachment = false
            showToastMessage("برای عکسبرداری از قرارداد، دسترسی به دوربین مورد نیاز است.")
        }
    }

    fun handleOpenContractAttachment(item: ContractAttachmentItem) {
        viewingContractAttachment = item
    }

    val autoBackupFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        viewModel.awaitingExternalPicker = false
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val label = uri.lastPathSegment
                ?.substringAfterLast(':')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "پوشه انتخاب‌شده"
            viewModel.setAutoLocalBackupTargetFolder(uri, label)
            showToastMessage("مسیر ذخیره بکاپ خودکار روی «$label» تنظیم شد.")
        }
    }

    fun handleViewAttachment(attachment: AttachmentEntity) {
        if (attachment.isImage || AttachmentStorage.isTextPreviewable(attachment.fileName, attachment.mimeType)) {
            viewingAttachment = attachment
        } else {
            AttachmentStorage.openExternalFile(context, attachment).onFailure {
                showToastMessage("برنامه‌ای برای باز کردن این فایل یافت نشد. می‌توانید از گزینه اشتراک‌گذاری استفاده کنید.")
            }
        }
    }

    fun handleDeleteAttachment(attachment: AttachmentEntity) {
        viewModel.deleteAttachment(attachment.id)
        showToastMessage("فایل پیوست «${attachment.fileName}» حذف شد")
    }

    fun handleOpenChecklistAttachment(item: ChecklistAttachmentItem) {
        if (item.isImage || item.isPdf || item.isTextPreviewable) {
            viewingChecklistAttachment = item
        } else {
            ChecklistAttachmentStorage.openExternalFile(context, item).onFailure { err ->
                showToastMessage(
                    err.localizedMessage
                        ?: "برنامه‌ای برای باز کردن این فایل یافت نشد. می‌توانید از گزینه اشتراک‌گذاری استفاده کنید."
                )
            }
        }
    }

    val cloudTokens = LocalCloudTokens.current

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isImeVisible = WindowInsets.isImeVisible
    var isVaultSearchFocused by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(currentRoute) {
        if (currentRoute != ROUTE_VAULT && isVaultSearchFocused) {
            isVaultSearchFocused = false
        }
    }
    val showAddCommandFab = currentRoute == ROUTE_MENU || currentRoute?.startsWith("category_detail") == true
    val showAddNoteFab = currentRoute == ROUTE_NOTES
    val showAddVaultFab = currentRoute == ROUTE_VAULT &&
        vaultUiState.isUnlocked &&
        !vaultUiState.isMultiSelectMode &&
        !isImeVisible &&
        !isVaultSearchFocused
    val showAddContractFab = currentRoute == ROUTE_CONTRACTS
    val showAddTopologyFab = currentRoute == ROUTE_TOPOLOGY
    val showAddChecklistFab = currentRoute == ROUTE_CHECKLISTS
    val showAddProjectsTaskFab = currentRoute == ROUTE_PROJECTS && !isImeVisible
    val showAddContactFab = currentRoute == ROUTE_CONTACTS

    fun triggerAppUnlock() {
        val hostActivity = activity
        if (hostActivity == null) {
            appLockError = "امکان دسترسی به Activity برای احراز هویت وجود ندارد."
            appLockNeedsSetup = false
            return
        }
        when (val avail = AppLockHelper.checkAvailability(hostActivity)) {
            VaultAuthAvailability.Ready -> {
                appLockError = null
                appLockNeedsSetup = false
                AppLockHelper.authenticate(
                    activity = hostActivity,
                    onSuccess = {
                        appUnlockedInSession = true
                        appLockError = null
                        appLockNeedsSetup = false
                    },
                    onError = { msg, needsSetup ->
                        appLockError = msg
                        appLockNeedsSetup = needsSetup
                    }
                )
            }
            VaultAuthAvailability.NeedsDeviceSecuritySetup -> {
                appLockError = "روی این دستگاه قفل صفحه یا اثر انگشت تنظیم نشده است. ابتدا در تنظیمات دستگاه قفل صفحه بسازید."
                appLockNeedsSetup = true
            }
            is VaultAuthAvailability.Unavailable -> {
                appLockError = avail.reasonFa
                appLockNeedsSetup = false
            }
        }
    }

    var pendingNavTarget by remember { mutableStateOf<NotificationNavigationRouter.NavTarget?>(null) }
    var pendingVaultNavTarget by remember { mutableStateOf<NotificationNavigationRouter.NavTarget?>(null) }

    LaunchedEffect(latestIntentState) {
        val currentIntent = latestIntentState ?: return@LaunchedEffect
        val navTarget = NotificationNavigationRouter.parseIntent(currentIntent)
        val openNoteId = currentIntent.getStringExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID)?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (navTarget != null) {
            NotificationNavigationRouter.consumeNavigationExtras(currentIntent)
            pendingNavTarget = navTarget
        } else if (openNoteId != null) {
            currentIntent.removeExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID)
            pendingReminderOpenNoteId = openNoteId
            pendingNavTarget = NotificationNavigationRouter.NavTarget(route = ROUTE_NOTES, itemId = openNoteId)
        }
        val widgetRoute = ITToolkitWidgetData.sanitizeShortcutRoute(
            currentIntent.getStringExtra(ITToolkitWidgetData.EXTRA_WIDGET_ROUTE)
        )
        if (widgetRoute != null) {
            currentIntent.removeExtra(ITToolkitWidgetData.EXTRA_WIDGET_ROUTE)
            pendingNavTarget = NotificationNavigationRouter.NavTarget(route = widgetRoute)
        }
    }

    LaunchedEffect(pendingNavTarget, uiState.isLoading, vaultUiState.isUnlocked, showAppLockOverlay) {
        val target = pendingNavTarget ?: return@LaunchedEffect
        if (uiState.isLoading || showAppLockOverlay) return@LaunchedEffect

        if (target.route == ROUTE_VAULT && !vaultUiState.isUnlocked) {
            pendingVaultNavTarget = target
            pendingNavTarget = null
            navController.navigate(ROUTE_VAULT) {
                popUpTo(ROUTE_HUB) { inclusive = false }
                launchSingleTop = true
            }
            return@LaunchedEffect
        }

        pendingNavTarget = null
        when (target.route) {
            ROUTE_NOTES -> if (target.itemId != null) pendingReminderOpenNoteId = target.itemId
            ROUTE_CONTRACTS -> if (target.itemId != null) pendingOpenContractId = target.itemId
            ROUTE_PROJECTS -> if (target.itemId != null) pendingOpenProjectTaskTarget = target.itemId to target.subSection
            ROUTE_VAULT -> if (target.itemId != null) pendingOpenVaultItemId = target.itemId
            ROUTE_MANAGE -> {
                if (target.subSection == NotificationRouteParser.SUB_SECTION_ONLINE_UPDATE &&
                    updateState is com.example.ui.UpdateUiState.Idle &&
                    uiState.settings.remoteManifestUrl.isNotBlank()
                ) {
                    viewModel.checkOnlineUpdates(uiState.settings.remoteManifestUrl)
                }
            }
        }
        navController.navigate(target.route) {
            popUpTo(ROUTE_HUB) { inclusive = false }
            launchSingleTop = true
        }
    }

    LaunchedEffect(vaultUiState.isUnlocked, pendingVaultNavTarget, showAppLockOverlay) {
        if (!showAppLockOverlay && vaultUiState.isUnlocked && pendingVaultNavTarget != null) {
            val target = pendingVaultNavTarget
            pendingVaultNavTarget = null
            if (target != null) {
                if (target.itemId != null) {
                    pendingOpenVaultItemId = target.itemId
                }
                navController.navigate(target.route) {
                    popUpTo(ROUTE_HUB) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(pendingReminderOpenNoteId, currentRoute, uiState.allNotes, uiState.isLoading) {
        val targetId = pendingReminderOpenNoteId ?: return@LaunchedEffect
        if (uiState.isLoading || currentRoute != ROUTE_NOTES) return@LaunchedEffect
        val targetNote = uiState.allNotes.find { it.id == targetId }
        if (targetNote != null) {
            pendingReminderOpenNoteId = null
            openEditNote(targetNote)
        }
    }

    LaunchedEffect(pendingOpenContractId, currentRoute, contractUiState.allItemsSorted, contractUiState.isLoading) {
        val targetId = pendingOpenContractId ?: return@LaunchedEffect
        if (contractUiState.isLoading || currentRoute != ROUTE_CONTRACTS) return@LaunchedEffect
        val targetContract = contractUiState.allItemsSorted.find { it.contract.id == targetId }
        if (targetContract != null) {
            pendingOpenContractId = null
            viewingContractId = targetContract.contract.id
        }
    }

    LaunchedEffect(pendingOpenProjectTaskTarget, currentRoute, projectsUiState.projects, projectsUiState.allTasks) {
        val (targetId, subSection) = pendingOpenProjectTaskTarget ?: return@LaunchedEffect
        if (currentRoute != ROUTE_PROJECTS) return@LaunchedEffect
        if (subSection == NotificationRouteParser.SUB_SECTION_PROJECT) {
            val proj = projectsUiState.projects.find { it.project.id == targetId }?.project
            if (proj != null) {
                pendingOpenProjectTaskTarget = null
                projectsTasksViewModel.selectProjectFilter(proj.id)
            }
        } else {
            val task = projectsUiState.allTasks.find { it.id == targetId }
            if (task != null) {
                pendingOpenProjectTaskTarget = null
                projectsTasksViewModel.openEditTaskEditor(task)
            }
        }
    }

    LaunchedEffect(pendingOpenVaultItemId, currentRoute, vaultUiState.isUnlocked, vaultUiState.entries) {
        val targetId = pendingOpenVaultItemId ?: return@LaunchedEffect
        if (!vaultUiState.isUnlocked || currentRoute != ROUTE_VAULT) return@LaunchedEffect
        val entry = vaultUiState.entries.find { it.id == targetId }
        if (entry != null) {
            pendingOpenVaultItemId = null
            vaultViewModel.updateSearchQuery(entry.title)
        }
    }

    LaunchedEffect(showAppLockOverlay) {
        if (showAppLockOverlay) {
            if (!appPromptAutoLaunched) {
                appPromptAutoLaunched = true
                triggerAppUnlock()
            }
        } else {
            appPromptAutoLaunched = false
        }
    }

    // Enable FLAG_SECURE only while App Biometric Lock overlay is active; Passwords/Vault allows screenshots.
    val shouldSecureWindow = showAppLockOverlay
    DisposableEffect(shouldSecureWindow, currentRoute, activity) {
        val window = activity?.window
        if (shouldSecureWindow) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Re-lock App & Credential Vault, flush Auto-Drafts, and refresh today's date badge on resume.
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                todayDateRefreshMillis = System.currentTimeMillis()
            }
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushPendingDraftsNow()
            }
            if (event == Lifecycle.Event.ON_STOP &&
                activity?.isChangingConfigurations != true &&
                !vaultViewModel.awaitingExternalPicker &&
                !viewModel.awaitingExternalPicker
            ) {
                vaultViewModel.lockVault()
                appUnlockedInSession = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun triggerVaultUnlock() {
        val hostActivity = activity
        if (hostActivity == null) {
            vaultViewModel.onAuthError("امکان دسترسی به Activity برای احراز هویت وجود ندارد.", false)
            return
        }
        when (val avail = VaultBiometricHelper.checkAvailability(hostActivity)) {
            VaultAuthAvailability.Ready -> {
                VaultBiometricHelper.authenticate(
                    activity = hostActivity,
                    onSuccess = { vaultViewModel.onUnlockSucceeded() },
                    onError = { msg, needsSetup -> vaultViewModel.onAuthError(msg, needsSetup) }
                )
            }
            VaultAuthAvailability.NeedsDeviceSecuritySetup -> {
                vaultViewModel.onAuthError(
                    "روی این دستگاه قفل صفحه یا اثر انگشت تنظیم نشده است. ابتدا در تنظیمات دستگاه قفل صفحه بسازید.",
                    true
                )
            }
            is VaultAuthAvailability.Unavailable -> {
                vaultViewModel.onAuthError(avail.reasonFa, false)
            }
        }
    }

    fun navigateToSection(route: String) {
        viewModel.setHighlightedCommand(null)
        if (navController.currentDestination?.route == route) return
        navController.navigate(route) {
            popUpTo(ROUTE_HUB) { inclusive = false }
            launchSingleTop = true
        }
    }

    fun navigateBackToHub() {
        viewModel.setHighlightedCommand(null)
        if (navController.currentDestination?.route == ROUTE_HUB) return
        val popped = navController.popBackStack(ROUTE_HUB, inclusive = false)
        if (!popped) {
            navController.navigate(ROUTE_HUB) {
                popUpTo(ROUTE_HUB) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    SkyCloudBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isImeVisible) {
                    ConfigurableBottomNavigationBar(
                        navigationMode = uiState.settings.navigationDisplayMode,
                        currentRoute = currentRoute,
                        onSelectRoute = ::navigateToSection,
                        onBackToHub = ::navigateBackToHub,
                        onOpenGlobalSearch = { showGlobalSearchDialog = true }
                    )
                }
            },
            floatingActionButton = {
                if (showAddCommandFab) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            val currentCatId = navBackStackEntry?.arguments?.getString("categoryId").orEmpty()
                            openNewCommand(currentCatId)
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_add_command)
                            )
                        },
                        text = { Text("افزودن دستور") },
                        shape = RoundedCornerShape(50),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_command")
                    )
                } else if (showAddNoteFab) {
                    ExtendedFloatingActionButton(
                        onClick = { openNewNote() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن یادداشت جدید"
                            )
                        },
                        text = { Text("یادداشت جدید") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navNotesAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_note")
                    )
                } else if (showAddVaultFab) {
                    ExtendedFloatingActionButton(
                        onClick = { vaultViewModel.openNewVaultEditor() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن حساب به خزانه"
                            )
                        },
                        text = { Text("حساب جدید") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navVaultAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_vault")
                    )
                } else if (showAddContractFab) {
                    ExtendedFloatingActionButton(
                        onClick = { contractViewModel.openNewContractEditor() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "ثبت قرارداد جدید"
                            )
                        },
                        text = { Text("ثبت قرارداد") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navContractsAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_contract")
                    )
                } else if (showAddTopologyFab) {
                    ExtendedFloatingActionButton(
                        onClick = { topologyViewModel.openNewTopologyEditor() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن نقشه توپولوژی"
                            )
                        },
                        text = { Text("افزودن نقشه") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navTopologyAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_topology")
                    )
                } else if (showAddChecklistFab) {
                    ExtendedFloatingActionButton(
                        onClick = { checklistViewModel.openNewChecklistEditor() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن چک‌لیست جدید"
                            )
                        },
                        text = { Text("چک‌لیست جدید") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navChecklistsAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_checklist")
                    )
                } else if (showAddProjectsTaskFab) {
                    ExtendedFloatingActionButton(
                        onClick = { projectsTasksViewModel.openNewTaskEditor(projectsUiState.selectedProjectIdFilter) },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن وظیفه جدید"
                            )
                        },
                        text = { Text("وظیفه جدید") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navProjectsAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_project_task")
                    )
                } else if (showAddContactFab) {
                    ExtendedFloatingActionButton(
                        onClick = { contactsViewModel.openNewContactEditor() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن پشتیبان جدید"
                            )
                        },
                        text = { Text("پشتیبان جدید") },
                        shape = RoundedCornerShape(50),
                        containerColor = cloudTokens.navContactsAccent,
                        contentColor = Color.White,
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .testTag("fab_add_contact")
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                ConfigurableTopNavigationChrome(
                    navigationMode = uiState.settings.navigationDisplayMode,
                    currentRoute = currentRoute,
                    onSelectRoute = ::navigateToSection,
                    onBackToHub = ::navigateBackToHub,
                    onOpenGlobalSearch = { showGlobalSearchDialog = true }
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_HUB,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ROUTE_HUB) {
                                val dashboardRecentCommands = remember(uiState.recentCommands, uiState.favoriteCommands) {
                                    uiState.recentCommands.ifEmpty { uiState.favoriteCommands }.take(3)
                                }
                                val dashboardPinnedNotes = remember(uiState.allNotes) {
                                    uiState.allNotes.filter { it.isPinned }.take(3)
                                }
                                HubDashboardScreen(
                                    catalogVersion = uiState.settings.catalogVersion,
                                    themeMode = uiState.settings.themeMode,
                                    todayDateInfo = todayDateInfo,
                                    onNavigateToSection = ::navigateToSection,
                                    onCycleThemeMode = {
                                        val next = when (uiState.settings.themeMode) {
                                            ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                            ThemeMode.LIGHT -> ThemeMode.DARK
                                            ThemeMode.DARK -> ThemeMode.SYSTEM
                                        }
                                        viewModel.setThemeMode(next)
                                    },
                                    onOpenChangelog = { showChangelogDialog = true },
                                    compactCardDensity = uiState.settings.compactCardDensity,
                                    onOpenGlobalSearch = { showGlobalSearchDialog = true },
                                    navigationDisplayMode = uiState.settings.navigationDisplayMode,
                                    onChangeNavigationDisplayMode = viewModel::setNavigationDisplayMode,
                                    recentCommands = dashboardRecentCommands,
                                    pinnedNotes = dashboardPinnedNotes,
                                    activeTasks = projectsUiState.dashboardActiveTasks,
                                    projectNamesById = projectsUiState.projectNamesById,
                                    onOpenRecentCommand = { cmd ->
                                        viewModel.setHighlightedCommand(cmd.id)
                                        navController.navigate("category_detail/${cmd.categoryId}") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenPinnedNote = { note ->
                                        openEditNote(note)
                                    },
                                    onOpenProjectTask = { _ ->
                                        navigateToSection(ROUTE_PROJECTS)
                                    }
                                )
                            }

                            composable(ROUTE_MENU) {
                                HomeScreen(
                                    uiState = uiState,
                                    latestCommandDraft = latestCommandDraft,
                                    onRestoreCommandDraft = { draft ->
                                        viewModel.openCommandEditorFromDraft(
                                            draft = draft,
                                            existingCommands = uiState.allCommands,
                                            categories = uiState.allCategoriesRaw
                                        )
                                        navController.navigate(ROUTE_COMMAND_EDITOR) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onDismissCommandDraft = viewModel::dismissSavedCommandDraft,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSelectFilter = viewModel::selectFilter,
                                    onCategoryClick = { catId ->
                                        viewModel.setHighlightedCommand(null)
                                        navController.navigate("category_detail/$catId") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenOnlineUpdate = { navigateToSection(ROUTE_MANAGE) },
                                    onOpenAddCommand = { openNewCommand("") },
                                    onOpenAddCategory = {
                                        editingCategoryId = null
                                        showCategoryEditor = true
                                    },
                                    onDeleteCategory = { cat ->
                                        viewModel.deleteCategory(cat.id)
                                        showToastMessage("دسته‌بندی «${cat.titleFa}» حذف شد")
                                    },
                                    onCopyCommand = { cmd ->
                                        viewModel.markCopied(cmd.id)
                                        copyToClipboard(cmd.command, "دستور «${cmd.titleFa}» کپی شد")
                                    },
                                    onShareCommand = { cmd ->
                                        shareCommandText("${cmd.titleFa}\n${cmd.command}")
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onEditCommand = { cmd -> openEditCommand(cmd) },
                                    onDeleteCommand = { cmd -> deleteCommandTarget = cmd },
                                    onCustomizeParams = { cmd, params ->
                                        parameterTarget = cmd to params
                                    },
                                    onAttachMedia = { cmd -> attachChoiceTarget = cmd },
                                    onViewAttachment = ::handleViewAttachment,
                                    onDeleteAttachment = ::handleDeleteAttachment,
                                    onAddNoteForCommand = { cmd ->
                                        openNewNote(categoryId = cmd.categoryId, commandId = cmd.id)
                                    }
                                )
                            }

                            composable(
                                route = ROUTE_CATEGORY_DETAIL,
                                arguments = listOf(navArgument("categoryId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val categoryId = backStackEntry.arguments?.getString("categoryId").orEmpty()
                                val category = uiState.allCategoriesRaw.find { it.id == categoryId }
                                val commands = uiState.allCommands.filter { it.categoryId == categoryId }

                                CategoryDetailScreen(
                                    category = category,
                                    commands = commands,
                                    attachmentsByCommandId = uiState.attachmentsByCommandId,
                                    onBack = {
                                        if (navController.currentDestination?.route?.startsWith("category_detail") == true) {
                                            safePopBackStack()
                                        }
                                    },
                                    onAddCommandInCategory = { catId -> openNewCommand(catId) },
                                    onDeleteCategory = { cat ->
                                        viewModel.deleteCategory(cat.id)
                                        showToastMessage("دسته‌بندی «${cat.titleFa}» حذف شد")
                                    },
                                    onCopyCommand = { cmd ->
                                        viewModel.markCopied(cmd.id)
                                        copyToClipboard(cmd.command, "دستور «${cmd.titleFa}» کپی شد")
                                    },
                                    onShareCommand = { cmd ->
                                        shareCommandText("${cmd.titleFa}\n${cmd.command}")
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onEditCommand = { cmd -> openEditCommand(cmd) },
                                    onDeleteCommand = { cmd -> deleteCommandTarget = cmd },
                                    onCustomizeParams = { cmd, params ->
                                        parameterTarget = cmd to params
                                    },
                                    onAttachMedia = { cmd -> attachChoiceTarget = cmd },
                                    onViewAttachment = ::handleViewAttachment,
                                    onDeleteAttachment = ::handleDeleteAttachment,
                                    highlightedCommandId = uiState.highlightedCommandId,
                                    onAddNoteForCommand = { cmd ->
                                        openNewNote(categoryId = cmd.categoryId, commandId = cmd.id)
                                    },
                                    onAddNoteForCategory = { cat ->
                                        openNewNote(categoryId = cat.id, commandId = null)
                                    }
                                )
                            }

                            composable(ROUTE_FAVORITES) {
                                FavoritesAndRecentScreen(
                                    uiState = uiState,
                                    onCopyCommand = { cmd ->
                                        viewModel.markCopied(cmd.id)
                                        copyToClipboard(cmd.command, "دستور «${cmd.titleFa}» کپی شد")
                                    },
                                    onShareCommand = { cmd ->
                                        shareCommandText("${cmd.titleFa}\n${cmd.command}")
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onEditCommand = { cmd -> openEditCommand(cmd) },
                                    onDeleteCommand = { cmd -> deleteCommandTarget = cmd },
                                    onCustomizeParams = { cmd, params ->
                                        parameterTarget = cmd to params
                                    },
                                    onAttachMedia = { cmd -> attachChoiceTarget = cmd },
                                    onUploadGeneralPhoto = {
                                        pendingAttachCommandId = AttachmentEntity.GENERAL_LIBRARY_ID
                                        viewModel.awaitingExternalPicker = true
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onUploadGeneralFile = {
                                        pendingAttachCommandId = AttachmentEntity.GENERAL_LIBRARY_ID
                                        viewModel.awaitingExternalPicker = true
                                        filePickerLauncher.launch(arrayOf("*/*"))
                                    },
                                    onViewAttachment = ::handleViewAttachment,
                                    onDeleteAttachment = ::handleDeleteAttachment,
                                    onAddNoteForCommand = { cmd ->
                                        openNewNote(categoryId = cmd.categoryId, commandId = cmd.id)
                                    }
                                )
                            }

                            composable(ROUTE_NOTES) {
                                NotesScreen(
                                    uiState = uiState,
                                    latestNoteDraft = latestNoteDraft,
                                    onRestoreNoteDraft = { draft ->
                                        viewModel.openNoteEditorFromDraft(draft, uiState.allNotes)
                                        navController.navigate(ROUTE_NOTE_EDITOR) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onDismissNoteDraft = viewModel::dismissSavedNoteDraft,
                                    onSearchQueryChange = viewModel::updateNoteSearchQuery,
                                    onSelectTagFilter = viewModel::selectNoteTagFilter,
                                    onTogglePinnedFilter = viewModel::toggleNotePinnedFilter,
                                    onToggleLinkedFilter = viewModel::toggleNoteLinkedFilter,
                                    onClearFilters = viewModel::clearNoteFilters,
                                    onAddNote = { openNewNote() },
                                    onEditNote = { note -> openEditNote(note) },
                                    onTogglePin = viewModel::toggleNotePinned,
                                    onCopyNote = { note ->
                                        copyToClipboard("${note.title}\n${note.content}", "متن یادداشت کپی شد")
                                    },
                                    onDeleteNote = { note ->
                                        viewModel.deleteNote(note.id)
                                        showToastMessage("یادداشت «${note.title}» حذف شد")
                                    },
                                    onOpenLinkedCategory = { catId ->
                                        viewModel.setHighlightedCommand(null)
                                        navController.navigate("category_detail/$catId") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenLinkedCommand = { cmd ->
                                        viewModel.setHighlightedCommand(cmd.id)
                                        navController.navigate("category_detail/${cmd.categoryId}") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onSaveSelectionToCommands = { selectedText, linkedCategoryId ->
                                        openNewCommand(
                                            categoryId = linkedCategoryId.orEmpty(),
                                            prefilledCommand = selectedText
                                        )
                                    },
                                    onToggleNoteReminder = { note, enabled ->
                                        viewModel.toggleNoteReminderActive(note, enabled) { pastNote ->
                                            openEditNote(pastNote)
                                            showToastMessage("زمان این یادآور گذشته است؛ لطفاً تاریخ و ساعت جدید را انتخاب کنید.")
                                        }
                                    },
                                    onToggleCompleted = viewModel::toggleNoteCompleted
                                )
                            }

                            composable(ROUTE_NOTE_EDITOR) { backStackEntry ->
                                val activeForm = noteEditorState
                                if (activeForm == null) {
                                    LaunchedEffect(backStackEntry.id) {
                                        val isCurrentTop = navController.currentBackStackEntry?.id == backStackEntry.id
                                        if (isCurrentTop && !viewModel.restoreLatestNoteDraftIfEditorMissing()) {
                                            exitEditorRoute(ROUTE_NOTE_EDITOR)
                                        }
                                    }
                                    Box(modifier = Modifier.fillMaxSize())
                                } else {
                                    NoteEditorScreen(
                                        form = activeForm,
                                        draftSavedAt = noteDraftSavedAt,
                                        categories = uiState.allCategoriesRaw,
                                        commands = uiState.allCommands,
                                        onUpdateForm = viewModel::updateNoteEditorForm,
                                        onRestoreDraft = viewModel::restoreNoteRecoveryDraft,
                                        onDismissDraft = viewModel::dismissNoteRecoveryDraft,
                                        onNavigateBackClean = {
                                            exitEditorRoute(ROUTE_NOTE_EDITOR)
                                            viewModel.closeNoteEditorWithoutChanges()
                                        },
                                        onDiscardAndExit = {
                                            exitEditorRoute(ROUTE_NOTE_EDITOR)
                                            viewModel.discardAndCloseNoteEditor()
                                        },
                                        onSave = { catSnap, cmdSnap ->
                                            viewModel.saveActiveNote(
                                                linkedCategoryTitleSnapshot = catSnap,
                                                linkedCommandTitleSnapshot = cmdSnap
                                            ) { isNew ->
                                                exitEditorRoute(ROUTE_NOTE_EDITOR)
                                                showToastMessage(if (isNew) "یادداشت جدید ذخیره شد" else "تغییرات یادداشت ذخیره شد")
                                            }
                                        },
                                        onSaveSelectionToCommands = { selectedText, linkedCategoryId ->
                                            openNewCommand(
                                                categoryId = linkedCategoryId.orEmpty(),
                                                prefilledCommand = selectedText
                                            )
                                        }
                                    )
                                }
                            }

                            composable(ROUTE_COMMAND_EDITOR) { backStackEntry ->
                                val activeForm = commandEditorState
                                if (activeForm == null) {
                                    LaunchedEffect(backStackEntry.id) {
                                        val isCurrentTop = navController.currentBackStackEntry?.id == backStackEntry.id
                                        if (isCurrentTop && !viewModel.restoreLatestCommandDraftIfEditorMissing()) {
                                            exitEditorRoute(ROUTE_COMMAND_EDITOR)
                                        }
                                    }
                                    Box(modifier = Modifier.fillMaxSize())
                                } else {
                                    CommandEditorScreen(
                                        form = activeForm,
                                        draftSavedAt = commandDraftSavedAt,
                                        categories = uiState.allCategoriesRaw,
                                        existingAttachments = activeForm.editingCommandId?.let {
                                            uiState.attachmentsByCommandId[it].orEmpty()
                                        }.orEmpty(),
                                        onUpdateForm = viewModel::updateCommandEditorForm,
                                        onAddPendingAttachment = viewModel::addPendingCommandAttachment,
                                        onRemoveAttachment = viewModel::removeCommandAttachmentInEditor,
                                        onViewAttachment = ::handleViewAttachment,
                                        onRestoreDraft = viewModel::restoreCommandRecoveryDraft,
                                        onDismissDraft = viewModel::dismissCommandRecoveryDraft,
                                        onNavigateBackClean = {
                                            exitEditorRoute(ROUTE_COMMAND_EDITOR)
                                            viewModel.closeCommandEditorWithoutChanges()
                                        },
                                        onDiscardAndExit = {
                                            exitEditorRoute(ROUTE_COMMAND_EDITOR)
                                            viewModel.discardAndCloseCommandEditor()
                                        },
                                        onSave = { catId, finalShell ->
                                            viewModel.saveActiveCommand(
                                                categoryId = catId,
                                                finalShell = finalShell
                                            ) { isNew ->
                                                exitEditorRoute(ROUTE_COMMAND_EDITOR)
                                                showToastMessage(if (isNew) "دستور جدید اضافه شد" else "تغییرات دستور ذخیره شد")
                                            }
                                        }
                                    )
                                }
                            }

                            composable(ROUTE_CONTRACTS) {
                                ContractsScreen(
                                    uiState = contractUiState,
                                    onRefreshNow = contractViewModel::refreshNow,
                                    onSearchQueryChange = contractViewModel::updateSearchQuery,
                                    onSelectFilterChip = contractViewModel::selectFilterChip,
                                    onSelectCategoryFilter = contractViewModel::selectCategoryFilter,
                                    onAddContract = contractViewModel::openNewContractEditor,
                                    onOpenDetails = { item -> viewingContractId = item.contract.id },
                                    onOpenAttachment = ::handleOpenContractAttachment,
                                    onEditContract = contractViewModel::openEditContractEditor,
                                    onRenewOneYear = { item ->
                                        contractViewModel.renewContractOneYear(item.contract.id) { updated ->
                                            if (updated != null) {
                                                val nextDate = PersianCalendarUtils.formatJalaliNumeric(updated.endDateMillis)
                                                showToastMessage("قرارداد «${updated.title}» تا $nextDate تمدید ۱ ساله شد")
                                            }
                                        }
                                    },
                                    onDeleteContract = { contract ->
                                        if (viewingContractId == contract.id) {
                                            viewingContractId = null
                                        }
                                        contractViewModel.deleteContract(contract.id) {
                                            showToastMessage("قرارداد «${contract.title}» حذف شد")
                                        }
                                    }
                                )
                            }

                            composable(ROUTE_CHECKLISTS) {
                                ChecklistsScreen(
                                    uiState = checklistUiState,
                                    onSearchQueryChange = checklistViewModel::updateSearchQuery,
                                    onSelectCategory = checklistViewModel::selectCategory,
                                    onAddChecklist = checklistViewModel::openNewChecklistEditor,
                                    onEditChecklist = checklistViewModel::openEditChecklistEditor,
                                    onToggleStep = checklistViewModel::toggleStep,
                                    onResetSteps = { checklistId ->
                                        checklistViewModel.resetChecklistSteps(checklistId) {
                                            showToastMessage("تمامی مراحل چک‌لیست بازنشانی شدند")
                                        }
                                    },
                                    onDeleteChecklist = { item ->
                                        checklistViewModel.deleteChecklist(item.checklist.id) {
                                            showToastMessage("چک‌لیست «${item.checklist.title}» حذف شد")
                                        }
                                    },
                                    onOpenAttachment = ::handleOpenChecklistAttachment
                                )
                            }

                            composable(ROUTE_PROJECTS) {
                                ProjectsTasksScreen(
                                    uiState = projectsUiState,
                                    onSearchQueryChange = projectsTasksViewModel::updateSearchQuery,
                                    onSelectStatusFilter = projectsTasksViewModel::selectStatusFilter,
                                    onSelectPriorityFilter = projectsTasksViewModel::selectPriorityFilter,
                                    onSelectProjectFilter = projectsTasksViewModel::selectProjectFilter,
                                    onAddProject = projectsTasksViewModel::openNewProjectEditor,
                                    onEditProject = projectsTasksViewModel::openEditProjectEditor,
                                    onDeleteProject = { project ->
                                        projectsTasksViewModel.deleteProject(project.id) {
                                            showToastMessage("پروژه «${project.title}» حذف شد")
                                        }
                                    },
                                    onAddTask = projectsTasksViewModel::openNewTaskEditor,
                                    onEditTask = projectsTasksViewModel::openEditTaskEditor,
                                    onCycleTaskStatus = projectsTasksViewModel::cycleTaskStatus,
                                    onToggleSubtask = projectsTasksViewModel::toggleSubtask,
                                    onDeleteTask = { task ->
                                        projectsTasksViewModel.deleteTask(task.id) {
                                            showToastMessage("وظیفه «${task.title}» حذف شد")
                                        }
                                    }
                                )
                            }

                            composable(ROUTE_CONTACTS) {
                                ContactsDirectoryScreen(
                                    uiState = contactsUiState,
                                    onSearchQueryChange = contactsViewModel::updateSearchQuery,
                                    onSelectTag = contactsViewModel::selectTag,
                                    onAddContact = contactsViewModel::openNewContactEditor,
                                    onEditContact = contactsViewModel::openEditContactEditor,
                                    onTogglePin = contactsViewModel::togglePin,
                                    onDeleteContact = { contact ->
                                        contactsViewModel.deleteContact(contact.id) {
                                            showToastMessage("اطلاعات «${contact.name}» حذف شد")
                                        }
                                    },
                                    onCopyText = ::copyToClipboard
                                )
                            }

                            composable(ROUTE_TOPOLOGY) {
                                TopologyScreen(
                                    uiState = topologyUiState,
                                    onSearchQueryChange = topologyViewModel::updateSearchQuery,
                                    onSelectTypeFilter = topologyViewModel::selectTypeFilter,
                                    onSelectCategoryFilter = topologyViewModel::selectCategoryFilter,
                                    onAddTopology = topologyViewModel::openNewTopologyEditor,
                                    onOpenViewer = { map -> viewingTopologyId = map.id },
                                    onEditTopology = topologyViewModel::openEditTopologyEditor,
                                    onShareTopology = { map ->
                                        TopologyStorage.shareTopologyFile(context, map).onFailure {
                                            showToastMessage(it.localizedMessage ?: "خطا در اشتراک‌گذاری نقشه")
                                        }
                                    },
                                    onDeleteTopology = { map ->
                                        topologyViewModel.deleteTopology(map.id) {
                                            if (viewingTopologyId == map.id) {
                                                viewingTopologyId = null
                                            }
                                            showToastMessage("نقشه «${map.title}» و فایل آن حذف شدند")
                                        }
                                    }
                                )
                            }

                            composable(ROUTE_VAULT) {
                                VaultScreen(
                                    uiState = vaultUiState,
                                    onRequestUnlock = { triggerVaultUnlock() },
                                    onOpenDeviceSecuritySettings = {
                                        VaultBiometricHelper.openDeviceSecuritySettings(context)
                                    },
                                    onLockNow = {
                                        vaultViewModel.lockVault()
                                        showToastMessage("خزانه حساب‌ها قفل شد.")
                                    },
                                    onSearchQueryChange = vaultViewModel::updateSearchQuery,
                                    onSelectCategory = vaultViewModel::selectCategory,
                                    onAddEntry = { vaultViewModel.openNewVaultEditor() },
                                    onEditEntry = { entry ->
                                        vaultViewModel.decryptForEditWithCredentials(entry) { res ->
                                            res.onSuccess { (ips, pairs) ->
                                                vaultViewModel.openEditVaultEditor(entry, ips, pairs)
                                            }.onFailure { err ->
                                                showToastMessage(
                                                    err.localizedMessage ?: "خطا در رمزگشایی رمز حساب."
                                                )
                                            }
                                        }
                                    },
                                        onDeleteEntry = { entry ->
                                            vaultViewModel.deleteVaultEntry(entry.id)
                                            showToastMessage("حساب «${entry.title}» حذف شد.")
                                        },
                                        onToggleRevealPassword = { entry ->
                                            vaultViewModel.togglePasswordReveal(entry) { err ->
                                                showToastMessage(err)
                                            }
                                        },
                                        onToggleRevealPairPassword = { entry, pairIndex ->
                                            vaultViewModel.togglePairPasswordReveal(entry, pairIndex) { err ->
                                                showToastMessage(err)
                                            }
                                        },
                                        onCopyIp = { entry, ip ->
                                            vaultViewModel.copyIp(entry.title, ip) { msg -> showToastMessage(msg) }
                                        },
                                        onCopyUsername = { entry ->
                                            vaultViewModel.copyUsername(entry) { msg -> showToastMessage(msg) }
                                        },
                                        onCopyPairUsername = { entry, username ->
                                            vaultViewModel.copyPairUsername(entry.title, username) { msg -> showToastMessage(msg) }
                                        },
                                        onCopyPassword = { entry ->
                                            vaultViewModel.copyPasswordWithAutoClear(entry) { err ->
                                                showToastMessage(err)
                                            }
                                        },
                                        onCopyPairPassword = { entry, pairIndex ->
                                            vaultViewModel.copyPairPasswordWithAutoClear(entry, pairIndex) { err ->
                                                showToastMessage(err)
                                            }
                                        },
                                        onClearClipboardNow = {
                                            vaultViewModel.clearSensitiveClipboardNow()
                                            showToastMessage("کلیپ‌بورد پاک‌سازی شد.")
                                        },
                                        onOpenImportSheet = { showVaultImportSheet = true },
                                        onOpenVaultSync = { showVaultSyncSheet = true },
                                        onToggleMultiSelect = vaultViewModel::toggleMultiSelectMode,
                                        onStartMultiSelectWithEntry = vaultViewModel::startMultiSelectWithEntry,
                                        onToggleSelectEntry = vaultViewModel::toggleSelectEntry,
                                        onSelectAllEntries = vaultViewModel::selectAllVisibleEntries,
                                        onCancelSelection = vaultViewModel::cancelMultiSelectMode,
                                        onDeleteSelected = {
                                            vaultViewModel.deleteSelectedEntries { res ->
                                                res.onSuccess { count ->
                                                    showToastMessage(
                                                        if (count > 0) "$count مورد انتخاب‌شده حذف شدند."
                                                        else "موردی برای حذف انتخاب نشده است."
                                                    )
                                                }.onFailure { err ->
                                                    showToastMessage(
                                                        err.localizedMessage ?: "خطا در حذف حساب‌های انتخاب‌شده."
                                                    )
                                                }
                                            }
                                        },
                                        onDeleteAll = {
                                            vaultViewModel.deleteAllEntries { res ->
                                                res.onSuccess { count ->
                                                    showToastMessage(
                                                        if (count > 0) "همه پسوردها حذف شدند ($count مورد)."
                                                        else "همه پسوردها حذف شدند."
                                                    )
                                                }.onFailure { err ->
                                                    showToastMessage(
                                                        err.localizedMessage ?: "خطا در حذف همه پسوردها."
                                                    )
                                                }
                                            }
                                        },
                                        onMergeSelected = { primaryEntryId, mergedTitle, mergedCategory, onDone ->
                                            vaultViewModel.mergeSelectedEntries(
                                                primaryEntryId = primaryEntryId,
                                                mergedTitle = mergedTitle,
                                                mergedCategory = mergedCategory
                                            ) { res ->
                                                res.onSuccess {
                                                    showToastMessage("موارد انتخاب‌شده با موفقیت ادغام شدند")
                                                }.onFailure { err ->
                                                    showToastMessage(
                                                        err.localizedMessage ?: "خطا در ادغام موارد انتخاب‌شده."
                                                    )
                                                }
                                                onDone(res)
                                            }
                                        },
                                        onSelectDuplicateGroupForMerge = vaultViewModel::selectDuplicateGroupForMerge,
                                        onOpenExportDialog = { showVaultExportDialog = true },
                                        onSearchFocusChanged = { focused -> isVaultSearchFocused = focused },
                                        onDeleteEntryPhoto = { entry, photo ->
                                            vaultViewModel.deletePhotoFromSavedEntry(entry, photo.id) { res ->
                                                res.onSuccess {
                                                    showToastMessage("تصویر «${photo.displayName}» حذف شد")
                                                }.onFailure { err ->
                                                    showToastMessage(err.localizedMessage ?: "خطا در حذف تصویر")
                                                }
                                            }
                                        }
                                    )
                                }

                                composable(ROUTE_IP_TOOLS) {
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
                                        onSelectSavedDevice = viewModel::selectSavedTargetDevice,
                                        onSaveSavedDevice = { existingId, name, hostOrIp, note, linkedVaultId, linkedVaultTitle, onDone ->
                                            viewModel.saveTargetDevice(
                                                existingId = existingId,
                                                name = name,
                                                hostOrIp = hostOrIp,
                                                note = note,
                                                linkedVaultEntryId = linkedVaultId,
                                                linkedVaultTitleSnapshot = linkedVaultTitle,
                                                selectAfterSave = true,
                                                onDone = { res ->
                                                    res.onSuccess {
                                                        showToastMessage("دستگاه «${it.name}» ذخیره و انتخاب شد.")
                                                    }
                                                    onDone(res)
                                                }
                                            )
                                        },
                                        onDeleteSavedDevice = { id ->
                                            viewModel.deleteTargetDevice(id) {
                                                showToastMessage("دستگاه از فهرست حذف شد.")
                                            }
                                        },
                                        onSyncSavedDeviceFromVault = { deviceId, preferredIp ->
                                            viewModel.syncSavedTargetDeviceFromVault(deviceId, preferredIp) { res ->
                                                res.onSuccess { updated ->
                                                    showToastMessage("آدرس «${updated.name}» از Password Manager بروزرسانی شد (${updated.hostOrIp}).")
                                                }.onFailure { err ->
                                                    showToastMessage(err.localizedMessage ?: "خطا در همگام‌سازی آدرس")
                                                }
                                            }
                                        },
                                        onBulkImportSavedDevicesFromVault = { selectedOptions ->
                                            viewModel.bulkImportSavedDevicesFromVault(selectedOptions) { res ->
                                                res.onSuccess { summary ->
                                                    showToastMessage(summary.summaryFa)
                                                }.onFailure { err ->
                                                    showToastMessage(err.localizedMessage ?: "خطا در افزودن گروهی از Password Manager")
                                                }
                                            }
                                        },
                                        onStartBulkPing = viewModel::startBulkPing,
                                        onStopBulkPing = viewModel::stopBulkPing,
                                        onPingSingleSavedDevice = viewModel::pingSingleSavedDevice,
                                        onToggleBulkPingSelection = viewModel::toggleSavedDevicePingSelection,
                                        onSelectAllBulkPing = viewModel::selectAllSavedDevicesForPing,
                                        onClearBulkPingSelection = viewModel::clearSavedDevicePingSelection,
                                        onCopyText = ::copyToClipboard
                                    )
                                }

                                composable(ROUTE_SSH_RDP) {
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
                                        onPickPrivateKeyFile = {
                                            viewModel.awaitingExternalPicker = true
                                            sshPrivateKeyPickerLauncher.launch(arrayOf("*/*"))
                                        },
                                        onSaveSshProfile = {
                                            remoteViewModel.saveCurrentSshProfile { msg ->
                                                if (msg.isNotBlank()) showToastMessage(msg)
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
                                        onSendSshQuickInput = remoteViewModel::sendSshQuickInput,
                                        onSendSshControlC = remoteViewModel::sendSshControlC,
                                        onRestartSshShell = remoteViewModel::restartSshShell,
                                        onToggleSshSecretInput = remoteViewModel::toggleSshSecretInputMode,
                                        onToggleSshAutoScroll = remoteViewModel::toggleSshAutoScroll,
                                        onFillSshRecentCommand = remoteViewModel::fillCommandFromRecent,
                                        onSetSshConsoleWindowMode = remoteViewModel::setSshConsoleWindowMode,
                                        onAdjustSshConsoleHeight = remoteViewModel::adjustSshConsoleHeightByDelta,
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
                                                if (msg.isNotBlank()) showToastMessage(msg)
                                            }
                                        },
                                        onCheckRdpPort = remoteViewModel::checkRdpPortReachability,
                                        onCancelRdpPortCheck = remoteViewModel::cancelRdpPortCheck,
                                        onLaunchRdp = { remoteViewModel.launchRdpSession(::showToastMessage) },
                                        onShareRdpFile = { remoteViewModel.exportAndShareRdpFile(::showToastMessage) },
                                        onDismissRdpNoClient = remoteViewModel::dismissRdpNoClientDialog,
                                        onDeleteProfile = { id ->
                                            remoteViewModel.deleteProfile(id)
                                            showToastMessage("پروفایل اتصال حذف شد.")
                                        },
                                        onCopyText = ::copyToClipboard,
                                        onShowMessage = ::showToastMessage
                                    )
                                }

                                composable(ROUTE_UTILITIES) {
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
                                                showToastMessage("مورد سفارشی «${deleted.codeOrPort}» حذف شد")
                                            }
                                        },
                                        onUpdateReferenceEditorForm = utilitiesViewModel::updateReferenceEditorForm,
                                        onCloseReferenceEditor = utilitiesViewModel::closeReferenceEditor,
                                        onSaveReferenceEditor = {
                                            utilitiesViewModel.saveReferenceEntry { res ->
                                                res.onSuccess { isNew ->
                                                    showToastMessage(
                                                        if (isNew) "مورد سفارشی جدید ذخیره شد" else "تغییرات مورد سفارشی ذخیره شد"
                                                    )
                                                }
                                            }
                                        },
                                        onCopyText = ::copyToClipboard
                                    )
                                }

                                composable(ROUTE_MANAGE) {
                                    UpdateAndManageScreen(
                                        uiState = uiState,
                                        updateState = updateState,
                                        sampleManifestJson = remember { viewModel.getSampleManifestTemplate() },
                                        onCheckOnlineUpdate = viewModel::checkOnlineUpdates,
                                        onSaveManifestUrl = viewModel::saveManifestUrl,
                                        onApplyUpdate = viewModel::applyManifestUpdate,
                                        onClearUpdateState = viewModel::clearUpdateState,
                                        onOpenAddCommand = { openNewCommand("") },
                                        onOpenAddCategory = {
                                            editingCategoryId = null
                                            showCategoryEditor = true
                                        },
                                        onExportJson = viewModel::exportCatalogJson,
                                        onImportJson = viewModel::importCatalogJson,
                                        onChangeTheme = viewModel::setThemeMode,
                                        onResetDefaults = {
                                            viewModel.resetToDefaults {
                                                showToastMessage("دستورات به مجموعه پیش‌فرض بازنشانی شدند")
                                            }
                                        },
                                        onCopyText = ::copyToClipboard,
                                        onShowMessage = ::showToastMessage,
                                        onRestoreLastSnapshot = {
                                            viewModel.restoreLastSnapshot { res ->
                                                res.onSuccess { showToastMessage(it) }
                                                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در بازیابی بکاپ") }
                                            }
                                        },
                                        onOpenChangelog = { showChangelogDialog = true },
                                        onOpenCatalog = { navigateToSection(ROUTE_MENU) },
                                        selectiveSyncState = selectiveSyncState,
                                        onTwoWaySelectiveSync = viewModel::twoWaySelectiveSync,
                                        onPullSelectiveSync = viewModel::pullSelectiveSync,
                                        onRestoreLastSelectiveSnapshot = {
                                            viewModel.restoreLastSelectiveSnapshot { res ->
                                                res.onSuccess { showToastMessage(it) }
                                                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در بازیابی اسنپ‌شات") }
                                            }
                                        },
                                        onClearSelectiveSyncState = viewModel::clearSelectiveSyncState,
                                        fullBackupState = fullBackupState,
                                        onExportFullBackup = viewModel::exportFullBackupToUri,
                                        onExportEncryptedFullBackup = viewModel::exportEncryptedFullBackupToUri,
                                        onInspectFullBackup = viewModel::inspectBackupArchive,
                                        onUnlockAndInspectEncryptedBackup = viewModel::unlockAndInspectEncryptedBackup,
                                        onConfirmRestoreFullBackup = viewModel::confirmRestoreFullBackup,
                                        onDismissBackupPreview = viewModel::dismissBackupPreview,
                                        onClearFullBackupState = viewModel::clearFullBackupState,
                                        onToggleWeeklyBackupReminder = viewModel::setWeeklyBackupReminderEnabled,
                                        onSetAppBiometricLockEnabled = { enabled ->
                                            if (enabled) appUnlockedInSession = true
                                            viewModel.setAppBiometricLockEnabled(enabled)
                                        },
                                        onSetAwaitingExternalPicker = { awaiting ->
                                            viewModel.awaitingExternalPicker = awaiting
                                        },
                                        onChangeNavigationDisplayMode = viewModel::setNavigationDisplayMode,
                                        onChangeCompactCardDensity = viewModel::setCompactCardDensity,
                                        onOpenWorkspaceCsvJson = { showWorkspaceCsvJsonDialog = true },
                                        onSaveAutoGitHubSyncConfig = { enabled, interval, pwd ->
                                            viewModel.saveAutoGitHubSyncConfig(enabled, interval, pwd, ::showToastMessage)
                                        },
                                        onClearAutoGitHubSyncPassphrase = {
                                            viewModel.clearAutoGitHubSyncPassphrase(::showToastMessage)
                                        },
                                        onRunAutoGitHubSyncNow = viewModel::runAutoGitHubSyncNow,
                                        onSaveAutoLocalBackupConfig = { enabled, interval, pwd ->
                                            viewModel.saveAutoLocalBackupConfig(enabled, interval, pwd, ::showToastMessage)
                                        },
                                        onPickAutoLocalBackupFolder = {
                                            viewModel.awaitingExternalPicker = true
                                            autoBackupFolderPickerLauncher.launch(null)
                                        },
                                        onClearAutoLocalBackupTargetFolder = {
                                            viewModel.clearAutoLocalBackupTargetFolder()
                                            showToastMessage("مسیر بکاپ خودکار به پوشه امن داخلی برنامه بازگشت.")
                                        },
                                        onClearAutoLocalBackupPassphrase = {
                                            viewModel.clearAutoLocalBackupPassphrase(::showToastMessage)
                                        },
                                        onRunAutoLocalBackupNow = viewModel::runAutoLocalBackupNow,
                                        onNotifyPendingUpdateIfAvailable = viewModel::notifyPendingUpdateIfAvailable
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

    // Bottom Sheets & Dialogs
    attachChoiceTarget?.let { targetCmd ->
        AddAttachmentChoiceDialog(
            targetTitle = targetCmd.titleFa,
            onDismiss = { attachChoiceTarget = null },
            onPickPhoto = {
                pendingAttachCommandId = targetCmd.id
                viewModel.awaitingExternalPicker = true
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickFile = {
                pendingAttachCommandId = targetCmd.id
                viewModel.awaitingExternalPicker = true
                filePickerLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    viewingAttachment?.let { att ->
        if (att.isImage) {
            ImageViewerDialog(
                attachment = att,
                onDismiss = { viewingAttachment = null },
                onShare = { item ->
                    AttachmentStorage.shareAttachmentFile(context, item).onFailure {
                        showToastMessage("خطا در اشتراک‌گذاری فایل")
                    }
                },
                onDelete = ::handleDeleteAttachment
            )
        } else {
            TextFileViewerDialog(
                attachment = att,
                onDismiss = { viewingAttachment = null },
                onCopyContent = { text -> copyToClipboard(text, "محتوای فایل کپی شد") },
                onOpenExternal = { item ->
                    AttachmentStorage.openExternalFile(context, item).onFailure {
                        showToastMessage("برنامه‌ای برای باز کردن این فایل یافت نشد")
                    }
                },
                onShare = { item ->
                    AttachmentStorage.shareAttachmentFile(context, item).onFailure {
                        showToastMessage("خطا در اشتراک‌گذاری فایل")
                    }
                },
                onDelete = ::handleDeleteAttachment
            )
        }
    }

    if (showCategoryEditor) {
        val resolvedEditingCategory = editingCategoryId?.let { id ->
            uiState.allCategoriesRaw.find { it.id == id }
        }
        CategoryEditorSheet(
            editingCategory = resolvedEditingCategory,
            onDismiss = { showCategoryEditor = false },
            onSave = { existingId, titleFa, subtitleFa, iconKey, accentHex ->
                viewModel.saveCategory(
                    existingId = existingId,
                    titleFa = titleFa,
                    subtitleFa = subtitleFa,
                    iconKey = iconKey,
                    accentHex = accentHex
                ) { newId ->
                    showCategoryEditor = false
                    showToastMessage("دسته‌بندی «$titleFa» ایجاد شد")
                    if (existingId == null) {
                        navController.navigate("category_detail/$newId") {
                            launchSingleTop = true
                        }
                    }
                }
            }
        )
    }

    viewingContractId?.let { targetId ->
        val detailsItem = contractUiState.allItemsSorted.find { it.contract.id == targetId }
        if (detailsItem != null) {
            ContractDetailsDialog(
                item = detailsItem,
                onDismiss = { viewingContractId = null },
                onEdit = {
                    viewingContractId = null
                    contractViewModel.openEditContractEditor(detailsItem.contract)
                },
                onRenewOneYear = {
                    contractViewModel.renewContractOneYear(detailsItem.contract.id) { updated ->
                        if (updated != null) {
                            val nextDate = PersianCalendarUtils.formatJalaliNumeric(updated.endDateMillis)
                            showToastMessage("قرارداد «${updated.title}» تا $nextDate تمدید ۱ ساله شد")
                        }
                    }
                },
                onOpenAttachment = ::handleOpenContractAttachment,
                onRemoveAttachment = { att ->
                    contractViewModel.removeAttachmentFromSavedContract(detailsItem.contract.id, att.id) { ok ->
                        if (ok) {
                            showToastMessage("فایل پیوست «${att.displayName}» حذف شد")
                        }
                    }
                }
            )
        }
    }

    contractUiState.editorForm?.let { form ->
        ContractEditorDialog(
            form = form,
            isSaving = contractUiState.isSaving,
            isPickingAttachment = isPickingContractAttachment,
            onUpdateForm = contractViewModel::updateEditorForm,
            onPickDocuments = {
                isPickingContractAttachment = true
                viewModel.awaitingExternalPicker = true
                contractDocPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "text/*",
                        "*/*"
                    )
                )
            },
            onPickGalleryImages = {
                isPickingContractAttachment = true
                viewModel.awaitingExternalPicker = true
                contractGalleryPickerLauncher.launch(arrayOf("image/*"))
            },
            onCaptureCamera = {
                val hasCameraPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasCameraPerm) {
                    launchContractCameraCapture()
                } else {
                    isPickingContractAttachment = true
                    viewModel.awaitingExternalPicker = true
                    contractCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onOpenAttachment = ::handleOpenContractAttachment,
            onRemoveAttachment = contractViewModel::removeEditorAttachment,
            onDismiss = contractViewModel::closeEditor,
            onSave = {
                contractViewModel.saveActiveContract { res ->
                    res.onSuccess { isNew ->
                        showToastMessage(if (isNew) "قرارداد جدید با موفقیت ذخیره شد" else "تغییرات قرارداد ذخیره شد")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ثبت قرارداد")
                    }
                }
            }
        )
    }

    viewingContractAttachment?.let { att ->
        ContractAttachmentPreviewDialog(
            attachment = att,
            onDismiss = { viewingContractAttachment = null },
            onOpenExternal = { item ->
                ContractAttachmentStorage.openExternalFile(context, item).onFailure { err ->
                    showToastMessage(err.localizedMessage ?: "امکان باز کردن فایل نیست")
                }
            },
            onShare = { item ->
                ContractAttachmentStorage.shareAttachmentFile(context, item).onFailure { err ->
                    showToastMessage(err.localizedMessage ?: "امکان اشتراک‌گذاری فایل نیست")
                }
            },
            onCopyText = { txt ->
                copyToClipboard(txt, "متن در کلیپ‌بورد کپی شد")
            }
        )
    }

    checklistUiState.editorForm?.let { form ->
        ChecklistEditorDialog(
            form = form,
            isSaving = checklistUiState.isSaving,
            isPickingAttachment = checklistUiState.isPickingAttachment,
            onUpdateForm = checklistViewModel::updateEditorForm,
            onPickAttachments = {
                viewModel.awaitingExternalPicker = true
                checklistAttachmentPickerLauncher.launch(
                    arrayOf("image/*", "application/pdf", "*/*")
                )
            },
            onRemoveAttachment = checklistViewModel::removeEditorAttachment,
            onOpenAttachment = ::handleOpenChecklistAttachment,
            onDismiss = checklistViewModel::discardAndCloseEditor,
            onSave = {
                checklistViewModel.saveActiveChecklist { res ->
                    res.onSuccess { isNew ->
                        showToastMessage(if (isNew) "چک‌لیست جدید با موفقیت ذخیره شد" else "تغییرات چک‌لیست ذخیره شد")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره چک‌لیست")
                    }
                }
            }
        )
    }

    projectsUiState.projectEditorForm?.let { form ->
        ProjectEditorSheet(
            form = form,
            isSaving = projectsUiState.isSaving,
            onUpdateForm = projectsTasksViewModel::updateProjectEditorForm,
            onDismiss = projectsTasksViewModel::closeProjectEditor,
            onSave = {
                projectsTasksViewModel.saveProject { res ->
                    res.onSuccess { isNew ->
                        showToastMessage(if (isNew) "پروژه جدید ایجاد شد" else "تغییرات پروژه ذخیره شد")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره پروژه")
                    }
                }
            }
        )
    }

    projectsUiState.taskEditorForm?.let { form ->
        TaskEditorSheet(
            form = form,
            projects = projectsUiState.projects.map { it.project },
            isSaving = projectsUiState.isSaving,
            onUpdateForm = projectsTasksViewModel::updateTaskEditorForm,
            onAddSubtask = projectsTasksViewModel::addSubtaskDraft,
            onToggleSubtask = projectsTasksViewModel::toggleDraftSubtask,
            onRemoveSubtask = projectsTasksViewModel::removeDraftSubtask,
            onDismiss = projectsTasksViewModel::closeTaskEditor,
            onSave = {
                projectsTasksViewModel.saveTask { res ->
                    res.onSuccess { isNew ->
                        showToastMessage(if (isNew) "وظیفه جدید ذخیره شد" else "تغییرات وظیفه ذخیره شد")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره وظیفه")
                    }
                }
            }
        )
    }

    viewingChecklistAttachment?.let { previewItem ->
        ChecklistAttachmentPreviewDialog(
            attachment = previewItem,
            onDismiss = { viewingChecklistAttachment = null },
            onOpenExternal = { item ->
                ChecklistAttachmentStorage.openExternalFile(context, item).onFailure { err ->
                    showToastMessage(
                        err.localizedMessage ?: "برنامه‌ای برای باز کردن این فایل روی دستگاه نصب نیست."
                    )
                }
            },
            onShare = { item ->
                ChecklistAttachmentStorage.shareAttachmentFile(context, item).onFailure { err ->
                    showToastMessage(
                        err.localizedMessage ?: "خطا در اشتراک‌گذاری فایل ضمیمه."
                    )
                }
            },
            onCopyText = { text ->
                copyToClipboard(text, "متن فایل کپی شد")
            }
        )
    }


    contactsUiState.editorForm?.let { form ->
        ContactEditorDialog(
            form = form,
            isSaving = contactsUiState.isSaving,
            onUpdateForm = contactsViewModel::updateEditorForm,
            onDismiss = contactsViewModel::closeEditor,
            onSave = {
                contactsViewModel.saveActiveContact { res ->
                    res.onSuccess { isNew ->
                        showToastMessage(if (isNew) "پشتیبان جدید با موفقیت ذخیره شد" else "تغییرات پشتیبان ذخیره شد")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره اطلاعات پشتیبان")
                    }
                }
            }
        )
    }

    val activeViewingTopology = viewingTopologyId?.let { id ->
        topologyUiState.allMaps.find { it.id == id }
    }
    if (activeViewingTopology != null) {
        TopologyViewerDialog(
            topologyMap = activeViewingTopology,
            onDismiss = { viewingTopologyId = null },
            onEdit = { map ->
                topologyViewModel.openEditTopologyEditor(map)
            },
            onShare = { map ->
                TopologyStorage.shareTopologyFile(context, map).onFailure {
                    showToastMessage(it.localizedMessage ?: "خطا در اشتراک‌گذاری نقشه")
                }
            },
            onDelete = { map ->
                topologyViewModel.deleteTopology(map.id) {
                    viewingTopologyId = null
                    showToastMessage("نقشه «${map.title}» و فایل آن حذف شدند")
                }
            }
        )
    }

    topologyUiState.editorForm?.let { form ->
        TopologyEditorDialog(
            form = form,
            isPickingFile = topologyUiState.isPickingFile,
            isSaving = topologyUiState.isSaving,
            onUpdateForm = topologyViewModel::updateEditorForm,
            onPickDocument = {
                viewModel.awaitingExternalPicker = true
                topologyFilePickerLauncher.launch(
                    arrayOf("image/png", "image/jpeg", "image/webp", "application/pdf")
                )
            },
            onDismissAndCleanup = topologyViewModel::closeEditorAndDiscardUnsavedTempFiles,
            onSave = {
                topologyViewModel.saveActiveTopology { res ->
                    res.onSuccess { saved ->
                        showToastMessage(
                            if (form.isEditing) {
                                "تغییرات نقشه «${saved.title}» ذخیره شد"
                            } else {
                                "نقشه «${saved.title}» با موفقیت ذخیره شد"
                            }
                        )
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره نقشه")
                    }
                }
            }
        )
    }

    vaultUiState.editorSession?.let { session ->
        VaultEntryEditorSheet(
            editingEntry = session.editingEntry,
            initialPlainPassword = session.initialPlainPassword,
            initialIps = session.initialIps,
            initialCredentialPairs = session.initialCredentialPairs,
            initialAttachments = session.initialAttachments,
            attachments = session.currentAttachments,
            isPickingPhoto = session.isPickingPhoto,
            onPickDocumentClick = {
                pendingVaultReplacePhotoId = null
                vaultViewModel.awaitingExternalPicker = true
                viewModel.awaitingExternalPicker = true
                vaultDocumentPickerLauncher.launch(
                    arrayOf("application/pdf", "image/*", "text/*", "application/json", "application/xml", "*/*")
                )
            },
            onAddPhotoClick = {
                pendingVaultReplacePhotoId = null
                vaultViewModel.awaitingExternalPicker = true
                viewModel.awaitingExternalPicker = true
                vaultPhotoPickerLauncher.launch(arrayOf("image/*"))
            },
            onCaptureCameraClick = {
                pendingVaultReplacePhotoId = null
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    launchVaultCameraCapture()
                } else {
                    vaultViewModel.awaitingExternalPicker = true
                    viewModel.awaitingExternalPicker = true
                    vaultCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onReplacePhotoClick = { attachment ->
                pendingVaultReplacePhotoId = attachment.id
                vaultViewModel.awaitingExternalPicker = true
                viewModel.awaitingExternalPicker = true
                if (attachment.isImage) {
                    vaultPhotoPickerLauncher.launch(arrayOf("image/*"))
                } else {
                    vaultDocumentPickerLauncher.launch(
                        arrayOf("application/pdf", "image/*", "text/*", "application/json", "application/xml", "*/*")
                    )
                }
            },
            onRemovePhotoClick = { photo ->
                vaultViewModel.removeEditorPhoto(photo.id)
            },
            onDismiss = { vaultViewModel.closeVaultEditor() },
            onSaveStructuredWithAttachments = { existingId, title, category, ips, credentialPairs, notes, attachments ->
                vaultViewModel.saveVaultEntry(
                    existingId = existingId,
                    title = title,
                    category = category,
                    ips = ips,
                    credentialPairs = credentialPairs,
                    notes = notes,
                    attachments = attachments
                ) { res ->
                    res.onSuccess {
                        vaultViewModel.closeVaultEditor()
                        showToastMessage(
                            if (existingId == null) "حساب با رمزنگاری Keystore ذخیره شد" else "تغییرات حساب ذخیره شد"
                        )
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره حساب خزانه")
                    }
                }
            }
        )
    }

    vaultUiState.pendingCsvTable?.let { parsedCsv ->
        CsvImportMappingDialog(
            table = parsedCsv,
            onDismiss = vaultViewModel::dismissCsvImport,
            onConfirmImport = { mappedRows ->
                vaultViewModel.importMappedCsvRows(mappedRows) { res ->
                    res.onSuccess { count ->
                        showToastMessage("$count حساب با موفقیت رمزنگاری و وارد خزانه شد.")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ورود ردیف‌های CSV.")
                    }
                }
            },
            existingEntries = vaultUiState.entries,
            onConfirmPreparedImportWithSummary = { preparedRows, metaSummary ->
                vaultViewModel.importPreparedCsvRows(
                    rows = preparedRows,
                    parserSkippedReasons = metaSummary.reasons,
                    parserMeta = metaSummary
                ) { res ->
                    res.onSuccess { summary ->
                        showToastMessage(summary.summaryFa)
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ورود ردیف‌های CSV.")
                    }
                }
            }
        )
    }

    if (showVaultImportSheet && vaultUiState.isUnlocked) {
        VaultImportSheet(
            onDismiss = { showVaultImportSheet = false },
            onPickJsonFile = {
                vaultViewModel.awaitingExternalPicker = true
                jsonVaultPickerLauncher.launch(
                    arrayOf("application/json", "text/json", "text/plain", "*/*")
                )
            },
            onPickCsvFile = {
                vaultViewModel.awaitingExternalPicker = true
                csvVaultPickerLauncher.launch(
                    arrayOf(
                        "text/csv",
                        "text/comma-separated-values",
                        "application/csv",
                        "text/plain",
                        "*/*"
                    )
                )
            },
            onCopyJsonTemplate = {
                vaultViewModel.copyJsonTemplate { msg -> showToastMessage(msg) }
            },
            onExportJsonTemplate = {
                vaultViewModel.awaitingExternalPicker = true
                jsonTemplateExportLauncher.launch("vault_passwords_template.json")
            },
            onImportJsonText = { rawJson, onDone ->
                vaultViewModel.importJsonFromText(rawJson) { res ->
                    onDone(res)
                    res.onSuccess { summary ->
                        showVaultImportSheet = false
                        val toastText = if (summary.skippedCount > 0) {
                            "${summary.importedCount} حساب وارد شد (${summary.skippedCount} مورد نادیده گرفته شد)."
                        } else {
                            "${summary.importedCount} حساب با موفقیت رمزنگاری و وارد خزانه شد."
                        }
                        showToastMessage(toastText)
                    }
                }
            },
            onPickEncryptedFile = {
                vaultViewModel.awaitingExternalPicker = true
                encryptedVaultPickerLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    vaultUiState.pendingJsonImport?.let { parsedJson ->
        if (vaultUiState.isUnlocked) {
            JsonImportPreviewDialog(
                parseResult = parsedJson,
                onDismiss = vaultViewModel::dismissJsonImport,
                onConfirmImport = {
                    vaultViewModel.confirmJsonImport { res ->
                        res.onSuccess { summary ->
                            val toastText = if (summary.skippedCount > 0) {
                                "${summary.importedCount} حساب وارد شد (${summary.skippedCount} مورد نادیده گرفته شد)."
                            } else {
                                "${summary.importedCount} حساب با موفقیت رمزنگاری و وارد خزانه شد."
                            }
                            showToastMessage(toastText)
                        }.onFailure { err ->
                            showToastMessage(err.localizedMessage ?: "خطا در ورود فایل JSON.")
                        }
                    }
                },
                existingEntries = vaultUiState.entries,
                onConfirmPreparedImport = { preparedRows ->
                    vaultViewModel.importPreparedJsonItems(preparedRows) { res ->
                        res.onSuccess { summary ->
                            showToastMessage(summary.summaryFa)
                        }.onFailure { err ->
                            showToastMessage(err.localizedMessage ?: "خطا در ورود فایل JSON.")
                        }
                    }
                }
            )
        }
    }

    pendingEncryptedVaultUri?.let { encryptedUri ->
        if (vaultUiState.isUnlocked) {
            EncryptedVaultUnlockDialog(
                onDismiss = { pendingEncryptedVaultUri = null },
                onConfirmPassphrase = { passphrase ->
                    vaultViewModel.parseEncryptedVaultFromUri(encryptedUri, passphrase) { res ->
                        res.onSuccess {
                            pendingEncryptedVaultUri = null
                        }.onFailure { err ->
                            showToastMessage(err.localizedMessage ?: "رمز عبور فایل نادرست است یا ساختار فایل معتبر نیست.")
                        }
                    }
                }
            )
        }
    }

    if (showVaultExportDialog && vaultUiState.isUnlocked) {
        VaultExportDialog(
            entriesCount = vaultUiState.entries.size,
            onDismiss = { showVaultExportDialog = false },
            onExportEncrypted = { passphrase ->
                showVaultExportDialog = false
                pendingVaultExportPassphrase = passphrase
                vaultViewModel.awaitingExternalPicker = true
                exportVaultEncryptedLauncher.launch("it-toolkit-vault.itvault")
            },
            onConfirmPlaintextExport = { format ->
                val hostActivity = activity
                if (hostActivity == null) {
                    showToastMessage("امکان احراز هویت در این صفحه وجود ندارد.")
                    return@VaultExportDialog
                }
                when (val avail = VaultBiometricHelper.checkAvailability(hostActivity)) {
                    VaultAuthAvailability.Ready -> {
                        VaultBiometricHelper.authenticate(
                            activity = hostActivity,
                            promptTitle = "تایید هویت برای خروجی متن باز",
                            promptSubtitle = "برای ذخیره رمزهای خزانه به صورت بدون رمزنگاری، اثر انگشت یا قفل دستگاه را تایید کنید",
                            onSuccess = {
                                showVaultExportDialog = false
                                vaultViewModel.awaitingExternalPicker = true
                                if (format == VaultExportFormat.PLAIN_CSV) {
                                    exportVaultPlainCsvLauncher.launch("it-toolkit-vault.csv")
                                } else {
                                    exportVaultPlainJsonLauncher.launch("it-toolkit-vault.json")
                                }
                            },
                            onError = { msg, _ ->
                                showToastMessage(msg)
                            }
                        )
                    }
                    VaultAuthAvailability.NeedsDeviceSecuritySetup -> {
                        showToastMessage("برای خروجی متن باز، ابتدا قفل صفحه یا اثر انگشت دستگاه را فعال کنید.")
                    }
                    is VaultAuthAvailability.Unavailable -> {
                        showToastMessage(avail.reasonFa)
                    }
                }
            }
        )
    }

    vaultUiState.lastJsonImportSummary?.let { summary ->
        if (vaultUiState.isUnlocked) {
            JsonImportSummaryDialog(
                summary = summary,
                onDismiss = vaultViewModel::dismissJsonImportSummary
            )
        }
    }

    vaultUiState.lastCsvImportSummary?.let { summary ->
        if (vaultUiState.isUnlocked) {
            CsvImportSummaryDialog(
                summary = summary,
                onDismiss = vaultViewModel::dismissCsvImportSummary
            )
        }
    }

    if (showVaultSyncSheet) {
        VaultGitHubSyncSheet(
            settings = vaultUiState.settings,
            hasVaultSnapshot = vaultUiState.hasVaultSnapshot,
            syncState = vaultUiState.syncState,
            onDismiss = { showVaultSyncSheet = false },
            onTwoWaySync = vaultViewModel::twoWaySyncWithGitHub,
            onPull = vaultViewModel::pullFromGitHub,
            onPush = vaultViewModel::pushToGitHub,
            onRestoreSnapshot = {
                vaultViewModel.restoreLastVaultSnapshot { res ->
                    res.onSuccess { showToastMessage(it) }
                        .onFailure { showToastMessage(it.localizedMessage ?: "خطا در بازیابی بکاپ") }
                }
            },
            onClearSyncState = vaultViewModel::clearSyncState
        )
    }

    parameterTarget?.let { (cmd, placeholders) ->
        ParameterBuilderSheet(
            item = cmd,
            placeholders = placeholders,
            savedProfiles = uiState.allParameterProfiles,
            onSaveProfile = { profileName, valuesJson ->
                viewModel.saveParameterProfile(
                    existingId = null,
                    name = profileName,
                    commandId = cmd.id,
                    valuesJson = valuesJson
                ) { res ->
                    res.onSuccess { saved ->
                        showToastMessage("پروفایل «${saved.name}» ذخیره شد")
                    }.onFailure { err ->
                        showToastMessage(err.localizedMessage ?: "خطا در ذخیره پروفایل")
                    }
                }
            },
            onDeleteProfile = { profileId ->
                viewModel.deleteParameterProfile(profileId)
                showToastMessage("پروفایل پارامتر حذف شد")
            },
            onDismiss = { parameterTarget = null },
            onCopyReady = { id, readyCmd ->
                viewModel.markCopied(id)
                copyToClipboard(readyCmd, "دستور آماده کپی شد")
            },
            onShareReady = { readyCmd ->
                shareCommandText("${cmd.titleFa}\n$readyCmd")
            }
        )
    }

    deleteCommandTarget?.let { cmd ->
        AlertDialog(
            onDismissRequest = { deleteCommandTarget = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(if (cmd.isCustom) "حذف دستور سفارشی" else "حذف دستور از کاتالوگ")
            },
            text = {
                Text(
                    if (cmd.isCustom) {
                        "آیا مطمئن هستید که می‌خواهید دستور «${cmd.titleFa}» را حذف کنید؟"
                    } else {
                        "آیا مطمئن هستید که می‌خواهید دستور پیش‌فرض «${cmd.titleFa}» را از فهرست حذف کنید؟"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCommand(cmd.id)
                        deleteCommandTarget = null
                        showToastMessage("دستور «${cmd.titleFa}» حذف شد")
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_delete_command_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteCommandTarget = null },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("cancel_delete_command_btn")
                ) {
                    Text("انصراف")
                }
            }
        )
    }

    if (currentRoute == ROUTE_HUB || currentRoute == ROUTE_MENU) {
        launchUpdatePrompt?.let { update ->
            val manifest = update.manifest
            val apkUrl = manifest.apkDownloadUrl?.trim().orEmpty()
            val resolvedBinaryUrl = when {
                apkUrl.startsWith("https://") || apkUrl.startsWith("http://") -> apkUrl
                uiState.settings.remoteManifestUrl.contains("saeedka68/it-help-desk-releases", ignoreCase = true) ->
                    "https://github.com/saeedka68/it-help-desk-releases/releases"
                else -> ""
            }
            val canDownloadApp = update.hasNewAppBinary && resolvedBinaryUrl.isNotBlank()

            AlertDialog(
                onDismissRequest = { viewModel.dismissLaunchUpdateDialog() },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.CloudSync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = "به‌روزرسانی جدید موجود است",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (update.hasNewCatalog) {
                            Text(
                                text = "نسخه جدید دستورات: ${manifest.catalogVersion} (فعلی: ${uiState.settings.catalogVersion})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (update.hasNewAppBinary) {
                            Text(
                                text = "نسخه جدید برنامه: ${manifest.latestAppVersionName} (کد ${manifest.latestAppVersionCode})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (manifest.changelogFa.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = manifest.changelogFa,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (update.hasNewCatalog) {
                            TextButton(
                                onClick = {
                                    viewModel.applyLaunchCatalogUpdate(
                                        manifest = manifest,
                                        onSuccess = { msg -> showToastMessage(msg) },
                                        onError = { err -> showToastMessage(err) }
                                    )
                                },
                                modifier = Modifier.testTag("launch_update_catalog_btn")
                            ) {
                                Text("بهروزرسانی دستورات")
                            }
                        }
                        if (canDownloadApp) {
                            TextButton(
                                onClick = {
                                    viewModel.dismissLaunchUpdateDialog()
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(resolvedBinaryUrl))
                                        context.startActivity(intent)
                                    }.onFailure {
                                        showToastMessage("مرورگری برای باز کردن لینک دانلود یافت نشد.")
                                    }
                                },
                                modifier = Modifier.testTag("launch_download_app_btn")
                            ) {
                                Text(if (apkUrl.isNotBlank()) "دانلود برنامه" else "صفحه انتشارها")
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.dismissLaunchUpdateDialog() },
                        modifier = Modifier.testTag("launch_update_later_btn")
                    ) {
                        Text("بعداً")
                    }
                }
            )
        }
    }

    if (showChangelogDialog) {
        ChangelogHistoryDialog(
            entries = allChangelogEntries,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            onDismiss = { showChangelogDialog = false }
        )
    } else if (whatsNewEntry != null && launchUpdatePrompt == null && !uiState.isLoading) {
        WhatsNewAfterUpdateDialog(
            entry = whatsNewEntry,
            onConfirm = { viewModel.dismissWhatsNewDialog() },
            onViewFullHistory = {
                viewModel.dismissWhatsNewDialog()
                showChangelogDialog = true
            }
        )
    }

    if (showGlobalSearchDialog) {
        GlobalSearchDialog(
            categories = uiState.allCategoriesRaw,
            commands = uiState.allCommands,
            notes = uiState.allNotes,
            contacts = contactsUiState.allContacts,
            vaultEntries = vaultUiState.entries,
            isVaultUnlocked = vaultUiState.isUnlocked,
            onDismiss = { showGlobalSearchDialog = false },
            onSelectCommand = { cmd ->
                showGlobalSearchDialog = false
                viewModel.setHighlightedCommand(cmd.id)
                navController.navigate("category_detail/${cmd.categoryId}") {
                    launchSingleTop = true
                }
            },
            onSelectNote = { note ->
                showGlobalSearchDialog = false
                openEditNote(note)
            },
            onSelectContact = { contact ->
                showGlobalSearchDialog = false
                contactsViewModel.openEditContactEditor(contact)
                navigateToSection(ROUTE_CONTACTS)
            },
            onSelectVaultEntry = { entry ->
                showGlobalSearchDialog = false
                vaultViewModel.updateSearchQuery(entry.title)
                navigateToSection(ROUTE_VAULT)
            },
            onRequestOpenVault = {
                navigateToSection(ROUTE_VAULT)
            }
        )
    }

    if (showWorkspaceCsvJsonDialog) {
        WorkspaceCsvJsonDialog(
            onDismiss = { showWorkspaceCsvJsonDialog = false },
            onSetAwaitingExternalPicker = { awaiting -> viewModel.awaitingExternalPicker = awaiting },
            onShowMessage = ::showToastMessage
        )
    }

    if (showAppLockOverlay) {
        AppLockScreenOverlay(
            authErrorMessage = appLockError,
            needsDeviceSetup = appLockNeedsSetup,
            onRequestUnlock = { triggerAppUnlock() },
            onOpenDeviceSecuritySettings = {
                VaultBiometricHelper.openDeviceSecuritySettings(context)
            }
        )
    }
}
