package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.OnlineUpdateResult
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.NoteEntity
import com.example.ui.GitHubPushUiState
import com.example.ui.MainViewModel
import com.example.ui.components.AddAttachmentChoiceDialog
import com.example.ui.components.CloudBottomNavigationBar
import com.example.ui.components.CloudNavDestination
import com.example.ui.components.CloudNavigationRail
import com.example.ui.components.ImageViewerDialog
import com.example.ui.components.SkyCloudBackdrop
import com.example.ui.components.TextFileViewerDialog
import com.example.ui.screens.CategoryDetailScreen
import com.example.ui.screens.CategoryEditorSheet
import com.example.ui.screens.CommandEditorSheet
import com.example.ui.screens.FavoritesAndRecentScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IpToolsScreen
import com.example.ui.screens.NoteEditorSheet
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.ParameterBuilderSheet
import com.example.ui.screens.UpdateAndManageScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.launch

const val ROUTE_MENU = "menu"
const val ROUTE_FAVORITES = "favorites"
const val ROUTE_NOTES = "notes"
const val ROUTE_IP_TOOLS = "ip_tools"
const val ROUTE_MANAGE = "manage"
const val ROUTE_CATEGORY_DETAIL = "category_detail/{categoryId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val ipToolsState by viewModel.ipToolsState.collectAsStateWithLifecycle()
            val updateState by viewModel.updateUiState.collectAsStateWithLifecycle()
            val gitHubPushState by viewModel.gitHubPushUiState.collectAsStateWithLifecycle()
            val launchUpdatePrompt by viewModel.launchUpdatePrompt.collectAsStateWithLifecycle()

            ITCommandsTheme(themeMode = uiState.settings.themeMode) {
                ITCommandsApp(
                    viewModel = viewModel,
                    uiState = uiState,
                    ipToolsState = ipToolsState,
                    updateState = updateState,
                    gitHubPushState = gitHubPushState,
                    launchUpdatePrompt = launchUpdatePrompt
                )
            }
        }
    }
}

@Composable
fun ITCommandsApp(
    viewModel: MainViewModel,
    uiState: com.example.ui.MainUiState,
    ipToolsState: com.example.ui.IpToolsUiState,
    updateState: com.example.ui.UpdateUiState,
    gitHubPushState: GitHubPushUiState,
    launchUpdatePrompt: OnlineUpdateResult.UpdateAvailable?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Modal sheet states
    var showCommandEditor by remember { mutableStateOf(false) }
    var editingCommand by remember { mutableStateOf<CommandItemEntity?>(null) }
    var editorInitialCategoryId by remember { mutableStateOf("") }

    val showCategoryEditorState = remember { mutableStateOf(false) }
    var showCategoryEditor by showCategoryEditorState
    var editingCategory by remember { mutableStateOf<CommandCategoryEntity?>(null) }

    var showNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var noteInitialCategoryId by remember { mutableStateOf<String?>(null) }
    var noteInitialCommandId by remember { mutableStateOf<String?>(null) }

    var parameterTarget by remember { mutableStateOf<Pair<CommandItemEntity, List<String>>?>(null) }
    var deleteCommandTarget by remember { mutableStateOf<CommandItemEntity?>(null) }
    var attachChoiceTarget by remember { mutableStateOf<CommandItemEntity?>(null) }
    var pendingAttachCommandId by remember { mutableStateOf(AttachmentEntity.GENERAL_LIBRARY_ID) }
    var viewingAttachment by remember { mutableStateOf<AttachmentEntity?>(null) }

    fun openNewNote(categoryId: String? = null, commandId: String? = null) {
        editingNote = null
        noteInitialCategoryId = categoryId
        noteInitialCommandId = commandId
        showNoteEditor = true
    }

    fun showToastMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(gitHubPushState) {
        when (gitHubPushState) {
            is GitHubPushUiState.Success -> {
                showToastMessage(gitHubPushState.messageFa)
            }
            is GitHubPushUiState.Conflict -> {
                showToastMessage(gitHubPushState.messageFa)
            }
            is GitHubPushUiState.Error -> {
                showToastMessage(gitHubPushState.messageFa)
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

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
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

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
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

    val cloudTokens = LocalCloudTokens.current
    val navItems = remember(cloudTokens, uiState.allNotes.size) {
        listOf(
            CloudNavDestination(
                route = ROUTE_MENU,
                labelFa = "دستورات",
                selectedIcon = Icons.Rounded.Cloud,
                unselectedIcon = Icons.Outlined.Cloud,
                accentColor = cloudTokens.navMenuAccent,
                testTag = "nav_menu"
            ),
            CloudNavDestination(
                route = ROUTE_FAVORITES,
                labelFa = "علاقه‌مندی",
                selectedIcon = Icons.Rounded.Star,
                unselectedIcon = Icons.Outlined.StarOutline,
                accentColor = cloudTokens.navFavoritesAccent,
                testTag = "nav_favorites"
            ),
            CloudNavDestination(
                route = ROUTE_NOTES,
                labelFa = "یادداشت‌ها",
                selectedIcon = Icons.Rounded.StickyNote2,
                unselectedIcon = Icons.Outlined.StickyNote2,
                accentColor = cloudTokens.navNotesAccent,
                testTag = "nav_notes",
                badgeCount = uiState.allNotes.size
            ),
            CloudNavDestination(
                route = ROUTE_IP_TOOLS,
                labelFa = "IP Tools",
                selectedIcon = Icons.Rounded.Lan,
                unselectedIcon = Icons.Outlined.Lan,
                accentColor = cloudTokens.navIpToolsAccent,
                testTag = "nav_ip_tools"
            ),
            CloudNavDestination(
                route = ROUTE_MANAGE,
                labelFa = "تنظیمات",
                selectedIcon = Icons.Rounded.CloudSync,
                unselectedIcon = Icons.Outlined.CloudSync,
                accentColor = cloudTokens.navManageAccent,
                testTag = "nav_manage"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showAddCommandFab = currentRoute == ROUTE_MENU || currentRoute?.startsWith("category_detail") == true
    val showAddNoteFab = currentRoute == ROUTE_NOTES

    fun navigateTopLevel(route: String) {
        viewModel.setHighlightedCommand(null)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    SkyCloudBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (showAddCommandFab) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                val currentCatId = navBackStackEntry?.arguments?.getString("categoryId").orEmpty()
                                editingCommand = null
                                editorInitialCategoryId = currentCatId
                                showCommandEditor = true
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
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        CloudBottomNavigationBar(
                            items = navItems,
                            isSelected = { item ->
                                currentRoute == item.route ||
                                    (item.route == ROUTE_MENU && currentRoute?.startsWith("category_detail") == true)
                            },
                            onSelect = { item -> navigateTopLevel(item.route) }
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        CloudNavigationRail(
                            items = navItems,
                            isSelected = { item ->
                                currentRoute == item.route ||
                                    (item.route == ROUTE_MENU && currentRoute?.startsWith("category_detail") == true)
                            },
                            onSelect = { item -> navigateTopLevel(item.route) }
                        )
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else {
                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_MENU,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                composable(ROUTE_MENU) {
                                    HomeScreen(
                                        uiState = uiState,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onSelectFilter = viewModel::selectFilter,
                                        onCategoryClick = { catId ->
                                            viewModel.setHighlightedCommand(null)
                                            navController.navigate("category_detail/$catId")
                                        },
                                        onOpenOnlineUpdate = { navigateTopLevel(ROUTE_MANAGE) },
                                        onOpenAddCommand = {
                                            editingCommand = null
                                            editorInitialCategoryId = ""
                                            showCommandEditor = true
                                        },
                                        onOpenAddCategory = {
                                            editingCategory = null
                                            showCategoryEditor = true
                                        },
                                        onCopyCommand = { cmd ->
                                            viewModel.markCopied(cmd.id)
                                            copyToClipboard(cmd.command, "دستور «${cmd.titleFa}» کپی شد")
                                        },
                                        onShareCommand = { cmd ->
                                            shareCommandText("${cmd.titleFa}\n${cmd.command}")
                                        },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onEditCommand = { cmd ->
                                            editingCommand = cmd
                                            editorInitialCategoryId = cmd.categoryId
                                            showCommandEditor = true
                                        },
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
                                            viewModel.setHighlightedCommand(null)
                                            navController.popBackStack()
                                        },
                                        onAddCommandInCategory = { catId ->
                                            editingCommand = null
                                            editorInitialCategoryId = catId
                                            showCommandEditor = true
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
                                        onEditCommand = { cmd ->
                                            editingCommand = cmd
                                            editorInitialCategoryId = cmd.categoryId
                                            showCommandEditor = true
                                        },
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
                                        onEditCommand = { cmd ->
                                            editingCommand = cmd
                                            editorInitialCategoryId = cmd.categoryId
                                            showCommandEditor = true
                                        },
                                        onDeleteCommand = { cmd -> deleteCommandTarget = cmd },
                                        onCustomizeParams = { cmd, params ->
                                            parameterTarget = cmd to params
                                        },
                                        onAttachMedia = { cmd -> attachChoiceTarget = cmd },
                                        onUploadGeneralPhoto = {
                                            pendingAttachCommandId = AttachmentEntity.GENERAL_LIBRARY_ID
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onUploadGeneralFile = {
                                            pendingAttachCommandId = AttachmentEntity.GENERAL_LIBRARY_ID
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
                                        onSearchQueryChange = viewModel::updateNoteSearchQuery,
                                        onSelectTagFilter = viewModel::selectNoteTagFilter,
                                        onTogglePinnedFilter = viewModel::toggleNotePinnedFilter,
                                        onToggleLinkedFilter = viewModel::toggleNoteLinkedFilter,
                                        onClearFilters = viewModel::clearNoteFilters,
                                        onAddNote = { openNewNote() },
                                        onEditNote = { note ->
                                            editingNote = note
                                            noteInitialCategoryId = note.linkedCategoryId
                                            noteInitialCommandId = note.linkedCommandId
                                            showNoteEditor = true
                                        },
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
                                            navController.navigate("category_detail/$catId")
                                        },
                                        onOpenLinkedCommand = { cmd ->
                                            viewModel.setHighlightedCommand(cmd.id)
                                            navController.navigate("category_detail/${cmd.categoryId}")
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
                                        onCalcIpOrCidrChange = viewModel::updateCalcIpOrCidr,
                                        onCalcMaskChange = viewModel::updateCalcMaskInput,
                                        onCalculateSubnet = viewModel::calculateSubnet,
                                        onClearCalc = viewModel::clearCalcResult,
                                        onCopyText = ::copyToClipboard
                                    )
                                }

                                composable(ROUTE_MANAGE) {
                                    UpdateAndManageScreen(
                                        uiState = uiState,
                                        updateState = updateState,
                                        gitHubPushState = gitHubPushState,
                                        sampleManifestJson = remember { viewModel.getSampleManifestTemplate() },
                                        onCheckOnlineUpdate = viewModel::checkOnlineUpdates,
                                        onApplyUpdate = viewModel::applyManifestUpdate,
                                        onClearUpdateState = viewModel::clearUpdateState,
                                        onSaveGitHubSyncConfig = { repo, branch, filePath, token, autoPush, pushNow ->
                                            viewModel.saveGitHubSyncConfig(
                                                repo = repo,
                                                branch = branch,
                                                filePath = filePath,
                                                plainToken = token,
                                                autoPushEnabled = autoPush,
                                                pushImmediately = pushNow
                                            )
                                        },
                                        onToggleGitHubAutoPush = viewModel::toggleGitHubAutoPush,
                                        onPushToGitHubNow = viewModel::pushToGitHubNow,
                                        onClearGitHubToken = viewModel::clearGitHubToken,
                                        onClearGitHubPushState = viewModel::clearGitHubPushState,
                                        onOpenAddCommand = {
                                            editingCommand = null
                                            editorInitialCategoryId = ""
                                            showCommandEditor = true
                                        },
                                        onOpenAddCategory = {
                                            editingCategory = null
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
                                        onTwoWaySyncNow = viewModel::twoWaySyncWithGitHub,
                                        onPullFromGitHubNow = { viewModel.pullFromGitHubNow(forceApply = false) },
                                        onRestoreLastSnapshot = {
                                            viewModel.restoreLastSnapshot { res ->
                                                res.onSuccess { showToastMessage(it) }
                                                    .onFailure { showToastMessage(it.localizedMessage ?: "خطا در بازیابی بکاپ") }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheets & Dialogs
    if (showCommandEditor) {
        val currentEditing = editingCommand
        CommandEditorSheet(
            categories = uiState.allCategoriesRaw,
            initialCategoryId = editorInitialCategoryId,
            editingCommand = currentEditing,
            existingAttachments = currentEditing?.let { uiState.attachmentsByCommandId[it.id].orEmpty() }.orEmpty(),
            onViewAttachment = ::handleViewAttachment,
            onDeleteExistingAttachment = ::handleDeleteAttachment,
            onDismiss = { showCommandEditor = false },
            onSave = { existingId, catId, titleFa, cmd, descFa, notesFa, reqAdmin, shellType, pendingFiles ->
                viewModel.saveCommand(
                    existingId = existingId,
                    categoryId = catId,
                    titleFa = titleFa,
                    command = cmd,
                    descriptionFa = descFa,
                    notesFa = notesFa,
                    requiresAdmin = reqAdmin,
                    shellType = shellType,
                    pendingAttachments = pendingFiles
                ) {
                    showCommandEditor = false
                    showToastMessage(if (existingId == null) "دستور جدید اضافه شد" else "تغییرات دستور ذخیره شد")
                }
            }
        )
    }

    attachChoiceTarget?.let { targetCmd ->
        AddAttachmentChoiceDialog(
            targetTitle = targetCmd.titleFa,
            onDismiss = { attachChoiceTarget = null },
            onPickPhoto = {
                pendingAttachCommandId = targetCmd.id
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickFile = {
                pendingAttachCommandId = targetCmd.id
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
        CategoryEditorSheet(
            editingCategory = editingCategory,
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
                        navController.navigate("category_detail/$newId")
                    }
                }
            }
        )
    }

    if (showNoteEditor) {
        NoteEditorSheet(
            categories = uiState.allCategoriesRaw,
            commands = uiState.allCommands,
            editingNote = editingNote,
            initialLinkedCategoryId = noteInitialCategoryId,
            initialLinkedCommandId = noteInitialCommandId,
            onDismiss = { showNoteEditor = false },
            onSave = { existingId, title, content, tag, linkedCatId, linkedCatSnap, linkedCmdId, linkedCmdSnap, isPinned ->
                viewModel.saveNote(
                    existingId = existingId,
                    title = title,
                    content = content,
                    tag = tag,
                    linkedCategoryId = linkedCatId,
                    linkedCategoryTitleSnapshot = linkedCatSnap,
                    linkedCommandId = linkedCmdId,
                    linkedCommandTitleSnapshot = linkedCmdSnap,
                    isPinned = isPinned
                ) {
                    showNoteEditor = false
                    showToastMessage(if (existingId == null) "یادداشت جدید ذخیره شد" else "تغییرات یادداشت ذخیره شد")
                }
            }
        )
    }

    parameterTarget?.let { (cmd, placeholders) ->
        ParameterBuilderSheet(
            item = cmd,
            placeholders = placeholders,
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
            title = { Text("حذف دستور سفارشی") },
            text = { Text("آیا می‌خواهید دستور «${cmd.titleFa}» را حذف کنید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCommand(cmd.id)
                        deleteCommandTarget = null
                        showToastMessage("دستور حذف شد")
                    }
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCommandTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (currentRoute == ROUTE_MENU) {
        launchUpdatePrompt?.let { update ->
            val manifest = update.manifest
            val apkUrl = manifest.apkDownloadUrl?.trim().orEmpty()
            val canDownloadApp = update.hasNewAppBinary && apkUrl.isNotBlank()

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
                                    if (apkUrl.startsWith("https://") || apkUrl.startsWith("http://")) {
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl))
                                            context.startActivity(intent)
                                        }.onFailure {
                                            showToastMessage("مرورگری برای باز کردن لینک دانلود یافت نشد.")
                                        }
                                    } else {
                                        showToastMessage("آدرس دانلود نسخه جدید معتبر نیست.")
                                    }
                                },
                                modifier = Modifier.testTag("launch_download_app_btn")
                            ) {
                                Text("دانلود برنامه")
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
}
