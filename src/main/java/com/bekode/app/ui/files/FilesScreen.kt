package com.bekode.app.ui.files

import com.bekode.app.ui.theme.motionBlur
import com.bekode.app.R
import com.bekode.app.ui.common.AppLinearProgressIndicator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.RadioButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import com.bekode.app.ui.common.ExpressiveDropdownMenu as DropdownMenu
import com.bekode.app.ui.common.ExpressiveDropdownMenuItem as DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.FolderOff
import com.bekode.app.ui.common.ExpressiveEmptyState
import com.bekode.app.ui.common.ExpressiveIconBadge
import com.bekode.app.ui.common.ExpressiveIconButton
import com.bekode.app.ui.common.ExpressiveListRow
import com.bekode.app.ui.common.ExpressiveRefreshButton
import com.bekode.app.ui.settings.ExpressiveSearchField
import com.bekode.app.ui.settings.SettingsExpressiveTheme
import com.bekode.app.ui.theme.expressiveEffectsSpec
import com.bekode.app.ui.theme.expressiveSpatialSpec
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bekode.app.AppContainer
import com.bekode.app.data.db.ProjectEntity
import com.bekode.app.data.db.SessionFileChangeEntity
import com.bekode.app.ui.common.AppHeader
import com.bekode.app.ui.theme.HarnessMono
import com.bekode.app.ui.theme.LocalStatusColors
import com.bekode.app.workspace.FsNode
import com.bekode.app.workspace.normalizeRelPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.bekode.app.ui.common.Checkbox
import com.bekode.app.ui.common.IconButton
import com.bekode.app.ui.common.TextButton

/**
 * Workspace file manager: browse any directory, open files in the editor, and
 * manage them, rename, copy, move, delete, share to other apps, open
 * externally, create files/folders, filter.
 *
 * When [sessionId] is set the list also shows per-file "+N −M" badges for what
 * this chat did to each file (live via Room invalidation), plus a summary
 * strip linking to the GitHub-style [ChangesScreen].
 */
@OptIn(
    ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)
@Composable
fun FilesScreen(
    container: AppContainer,
    sessionId: String? = null,
    onBack: () -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenChanges: (() -> Unit)? = null,
    projectId: String? = null,
    onOpenFileAtLine: ((String, Int?) -> Unit)? = null,
    onOpenTerminal: (() -> Unit)? = null,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    com.bekode.app.ui.common.ShizukuWorkspaceWarningEffect(container.shizuku)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val statusSuccess = LocalStatusColors.current.success
    val fs by remember(sessionId, projectId) { container.workspace.forTools(sessionId, projectId) }.collectAsStateWithLifecycle(initialValue = null)
    val currentWorkspace by remember(sessionId, projectId) { container.workspace.projectForTools(sessionId, projectId) }
        .collectAsStateWithLifecycle(initialValue = null)

    // Include the project location: picked folders can have identical display names.
    val workspaceKey = currentWorkspace?.let { project ->
        fs?.let { "${project.id}:${project.kind}:${project.uri}:${it.displayPath}" }
    }
    var lastWorkspaceKey by androidx.compose.runtime.saveable.rememberSaveable(sessionId, projectId) {
        mutableStateOf<String?>(null)
    }
    var currentPath by androidx.compose.runtime.saveable.rememberSaveable(sessionId, projectId) { mutableStateOf(".") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("") }
    var filterActive by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<FileRow>>(emptyList()) }

    val filesPrefs = remember(context) { context.getSharedPreferences("bekode_files_prefs", android.content.Context.MODE_PRIVATE) }
    var sortMode by remember {
        mutableStateOf(
            runCatching {
                FileSortMode.valueOf(filesPrefs.getString("sort_mode", FileSortMode.NAME_ASC.name).orEmpty())
            }.getOrDefault(FileSortMode.NAME_ASC),
        )
    }
    var showHidden by remember { mutableStateOf(filesPrefs.getBoolean("show_hidden", true)) }
    var showSortDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    var selecting by remember(sessionId, projectId, workspaceKey, currentPath) { mutableStateOf(false) }
    var selectedPaths by remember(sessionId, projectId, workspaceKey, currentPath) { mutableStateOf<Set<String>>(emptySet()) }
    var batchBusy by remember { mutableStateOf(false) }
    var batchAction by remember(sessionId, projectId, workspaceKey) { mutableStateOf<String?>(null) }
    var batchTargets by remember(sessionId, projectId, workspaceKey) { mutableStateOf<List<FsNode>>(emptyList()) }
    var batchErrors by remember { mutableStateOf<List<String>>(emptyList()) }
    val visibleEntries = if (filter.isBlank()) entries else entries.filter { it.name.contains(filter, ignoreCase = true) }
    val selectedNodes = entries.filter { it.relPath in selectedPaths }.map { it.node }
    fun toggleSelection(node: FsNode) {
        if (batchBusy) return
        selecting = true
        selectedPaths = if (node.relPath in selectedPaths) selectedPaths - node.relPath else selectedPaths + node.relPath
    }
    fun closeSelection() {
        if (!batchBusy) {
            selecting = false
            selectedPaths = emptySet()
        }
    }
    BackHandler(enabled = com.bekode.app.ui.LocalWorkspacePaneActive.current && (selecting || batchBusy)) { closeSelection() }

    // Session-change overlay; sentinel id keeps a live-but-empty flow flowing.
    val sessionForChanges = sessionId ?: "‹no-session›"
    val changes by container.sessions.fileChangesFor(sessionForChanges)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // Stacked per file: counts accumulate across every pass of this chat.
    val mergedChanges = remember(changes) { mergeSessionChanges(changes) }
    val activeChanges = mergedChanges.filter { !it.isDeleted }

    // ---- workspace switcher (same sheet the drawer and chat overflow use) ----
    var showWorkspaceSheet by remember { mutableStateOf(false) }
    fun selectWorkspace(id: String) {
        scope.launch {
            try {
                if (sessionId == null) container.workspace.setActiveProject(id)
                else container.runManager.assignWorkspace(sessionId, id)
            } catch (e: Exception) { loadError = e.message }
        }
    }
    var githubProject by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Session updates can recreate fs without changing its workspace. Keep navigation
    // through those refreshes and the initial null emission after activity recreation.
    LaunchedEffect(workspaceKey) {
        val key = workspaceKey ?: return@LaunchedEffect
        if (lastWorkspaceKey != null && lastWorkspaceKey != key) {
            currentPath = "."
            filter = ""
            filterActive = false
        }
        lastWorkspaceKey = key
    }

    LaunchedEffect(fs, currentPath, refreshTick, sortMode, showHidden) {
        val f = fs ?: return@LaunchedEffect
        loading = true
        loadError = null
        entries = withContext(Dispatchers.IO) {
            runCatching {
                val dir = f.resolve(currentPath)
                if (!dir.isDirectory) emptyList() else dir.list().map { it.toRow() }
            }.getOrElse { e ->
                loadError = e.message ?: uiContext.getString(R.string.ui_could_not_list, (currentPath).toString())
                emptyList()
            }.let { list ->
                if (showHidden) list else list.filterNot { it.name.startsWith(".") }
            }.sortedWith(sortMode.comparator())
        }
        selectedPaths = selectedPaths.intersect(entries.map { it.relPath }.toSet())
        loading = false
    }

    fun toast(msg: String) =
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()

    fun perform(description: String, block: suspend () -> Unit) {
        scope.launch {
            val failure = withContext(Dispatchers.IO) {
                runCatching { block() }.exceptionOrNull()?.let { e ->
                    e.message ?: "${e.javaClass.simpleName} during $description"
                }
            }
            toast(failure ?: "$description ✓".replace(" ✓", " done"))
            refreshTick++
        }
    }

    fun runBatch(action: String, nodes: List<FsNode>, operation: suspend (FsNode) -> Unit) {
        batchBusy = true
        scope.launch {
            try {
                val result = FileOps.batch(nodes, operation)
                selectedPaths = selectedPaths - result.completed
                batchErrors = result.failures.map { (path, reason) -> "$path: $reason" }
                if (result.failures.isEmpty()) {
                    selecting = false
                    selectedPaths = emptySet()
                }
                toast("$action ${result.completed.size} of ${nodes.size} items")
                refreshTick++
            } finally {
                batchBusy = false
            }
        }
    }

    var importing by remember { mutableStateOf(false) }
    fun importPicked(uris: List<android.net.Uri>, tree: Boolean) {
        val f = fs ?: return
        if (uris.isEmpty() || importing) return
        val target = currentPath
        importing = true
        scope.launch {
            try {
                val dir = withContext(Dispatchers.IO) { f.resolve(target) }
                val result = FileOps.importDocuments(context, uris, dir, tree)
                batchErrors = result.failures.map { (name, reason) -> "$name: $reason" }
                toast(uiContext.getString(R.string.files_import_done, result.completed.size.toString(), uris.size.toString()))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                batchErrors = listOf(error.message ?: uiContext.getString(R.string.files_import_failed))
            } finally {
                importing = false
                refreshTick++
            }
        }
    }
    val importFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        importPicked(uris, tree = false)
    }
    val importFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { importPicked(listOf(it), tree = true) }
    }

    // ---- action targets ----
    var menuNode by remember { mutableStateOf<FsNode?>(null) }
    var renamingNode by remember { mutableStateOf<FsNode?>(null) }
    var deletingNode by remember { mutableStateOf<FsNode?>(null) }
    var pickCopyDest by remember { mutableStateOf<FsNode?>(null) }
    var pickMoveDest by remember { mutableStateOf<FsNode?>(null) }
    var creatingFile by remember { mutableStateOf(false) }
    var creatingFolder by remember { mutableStateOf(false) }
    var headerMenuOpen by remember { mutableStateOf(false) }
    var compressTargets by remember { mutableStateOf<List<FsNode>?>(null) }
    var extractTarget by remember { mutableStateOf<FsNode?>(null) }
    var inspectZipTarget by remember { mutableStateOf<FsNode?>(null) }
    var propertiesTarget by remember { mutableStateOf<FsNode?>(null) }
    var zipProgress by remember { mutableStateOf<ZipProgress?>(null) }
    var zipBusy by remember { mutableStateOf(false) }
    var workspaceTools by remember(workspaceKey) { mutableStateOf<WorkspaceToolMode?>(null) }
    workspaceTools?.let { mode ->
        WorkspaceToolsSheet(container, sessionId, projectId, mode, onDismiss = { workspaceTools = null },
            onOpenFile = { path, line -> workspaceTools = null; onOpenFileAtLine?.invoke(path, line) ?: onOpenFile(path) },
            commands = listOf(
                WorkspaceCommand(uiContext.getString(R.string.ui_refresh_files), uiContext.getString(R.string.ui_reload_the_current_folder), Icons.Outlined.Refresh) { workspaceTools = null; refreshTick++ },
                WorkspaceCommand(uiContext.getString(R.string.ui_filter_current_folder), uiContext.getString(R.string.ui_filter_names_in_this_folder), Icons.Outlined.Search) { workspaceTools = null; filterActive = true },
            ) + listOfNotNull(
                currentWorkspace?.let { project -> WorkspaceCommand(uiContext.getString(R.string.ui_github_commit_push), uiContext.getString(R.string.ui_review_and_publish_workspace_changes), Icons.Outlined.Code) { workspaceTools = null; githubProject = project.id to project.name } },
                onOpenChanges?.let { action -> WorkspaceCommand(uiContext.getString(R.string.ui_show_changes), uiContext.getString(R.string.ui_review_changes_made_in_this_chat), Icons.Outlined.Difference) { workspaceTools = null; action() } },
                onOpenTerminal?.let { action -> WorkspaceCommand(uiContext.getString(R.string.ui_open_terminal), uiContext.getString(R.string.ui_terminal_for_this_workspace), Icons.Outlined.Code) { workspaceTools = null; action() } },
            ))
    }

    SettingsExpressiveTheme {
    Scaffold(
        modifier = Modifier.onPreviewKeyEvent { event ->
            if(event.isCtrlPressed && !event.isAltPressed) {
                val mode = when { event.key == Key.P && event.isShiftPressed -> WorkspaceToolMode.COMMANDS; event.key == Key.P -> WorkspaceToolMode.FILES; event.key == Key.F && event.isShiftPressed -> WorkspaceToolMode.SEARCH; else -> null }
                if(mode != null) { if(event.type == KeyEventType.KeyDown) workspaceTools = mode; true } else false
            } else false
        },
        containerColor = scheme.surface,
        topBar = {
            AppHeader(
                title = if (selecting) "${selectedNodes.size} selected"
                    else currentWorkspace?.name?.takeIf { projectId != null } ?: uiContext.getString(R.string.ui_files),
                subtitle = if (currentPath == ".") fs?.displayPath.orEmpty()
                else "${fs?.displayPath.orEmpty().substringAfterLast('/')}/$currentPath",
                onBack = { if (selecting) closeSelection() else onBack() },
                actions = {
                    if (selecting) {
                        TextButton(
                            enabled = !batchBusy && visibleEntries.isNotEmpty(),
                            onClick = {
                                val paths = visibleEntries.map { it.relPath }.toSet()
                                selectedPaths = if (selectedPaths.containsAll(paths)) selectedPaths - paths else selectedPaths + paths
                            },
                        ) {
                            Text(if (visibleEntries.isNotEmpty() && visibleEntries.all { it.relPath in selectedPaths }) uiContext.getString(R.string.ui_deselect_all) else uiContext.getString(R.string.ui_select_all))
                        }
                    } else {
                        if (projectId == null || sessionId != null) ExpressiveIconButton(onClick = { showWorkspaceSheet = true }) {
                            Icon(
                                Icons.Outlined.Folder,
                                contentDescription = uiContext.getString(R.string.ui_switch_workspace),
                                tint = if (currentWorkspace != null) scheme.onSurfaceVariant else scheme.primary,
                            )
                        }
                        ExpressiveIconButton(onClick = { workspaceTools = WorkspaceToolMode.SEARCH }) {
                            Icon(Icons.Outlined.Search, contentDescription = uiContext.getString(R.string.ui_search_project))
                        }
                        ExpressiveRefreshButton(uiContext.getString(R.string.ui_refresh), onClick = { refreshTick++ })
                        Box {
                            ExpressiveIconButton(onClick = { headerMenuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = uiContext.getString(R.string.ui_more))
                            }
                            DropdownMenu(expanded = headerMenuOpen, onDismissRequest = { headerMenuOpen = false }) {
                                DropdownMenuItem(text = { Text(uiContext.getString(R.string.ui_quick_open)) }, onClick = { headerMenuOpen = false; workspaceTools = WorkspaceToolMode.FILES })
                                DropdownMenuItem(text = { Text(uiContext.getString(R.string.ui_command_palette)) }, onClick = { headerMenuOpen = false; workspaceTools = WorkspaceToolMode.COMMANDS })
                                DropdownMenuItem(text = { Text(uiContext.getString(R.string.ui_filter_current_folder)) }, onClick = { headerMenuOpen = false; filterActive = !filterActive })
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(uiContext.getString(R.string.ui_github_commit_push)) },
                                    enabled = currentWorkspace != null,
                                    onClick = { headerMenuOpen = false; currentWorkspace?.let { githubProject = it.id to it.name } },
                                )
                                DropdownMenuItem(
                                    text = { Text(uiContext.getString(R.string.ui_select_items)) },
                                    onClick = { headerMenuOpen = false; selecting = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(uiContext.getString(R.string.ui_new_file)) },
                                    leadingIcon = { Icon(Icons.Outlined.NoteAdd, null) },
                                    onClick = { headerMenuOpen = false; creatingFile = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(uiContext.getString(R.string.ui_new_folder)) },
                                    leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                                    onClick = { headerMenuOpen = false; creatingFolder = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(uiContext.getString(R.string.files_import_files)) },
                                    leadingIcon = { Icon(Icons.Outlined.FileUpload, null) },
                                    enabled = fs != null && !importing,
                                    onClick = { headerMenuOpen = false; importFilesPicker.launch(arrayOf("*/*")) },
                                )
                                DropdownMenuItem(
                                    text = { Text(uiContext.getString(R.string.files_import_folder)) },
                                    leadingIcon = { Icon(Icons.Outlined.DriveFolderUpload, null) },
                                    enabled = fs != null && !importing,
                                    onClick = { headerMenuOpen = false; importFolderPicker.launch(null) },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Сортировка: ${sortMode.label}") },
                                    leadingIcon = { Icon(Icons.Outlined.Sort, null) },
                                    onClick = { headerMenuOpen = false; showSortDialog = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (showHidden) "Скрыть скрытые файлы" else "Показать скрытые файлы") },
                                    leadingIcon = {
                                        Icon(if (showHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                                    },
                                    onClick = {
                                        headerMenuOpen = false
                                        val next = !showHidden
                                        showHidden = next
                                        filesPrefs.edit().putBoolean("show_hidden", next).apply()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (selecting) {
                Surface(
                    color = scheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                ) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
                        if (batchBusy) AppLinearProgressIndicator(Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            TextButton(enabled = selectedNodes.isNotEmpty() && !batchBusy, onClick = {
                                val nodes = selectedNodes.toList()
                                batchBusy = true
                                scope.launch {
                                    try {
                                        FileOps.shareMany(context, nodes)
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        batchErrors = listOf(error.message ?: uiContext.getString(R.string.ui_share_failed))
                                    } finally {
                                        batchBusy = false
                                    }
                                }
                            }) { Text(uiContext.getString(R.string.ui_share)) }
                            TextButton(enabled = selectedNodes.isNotEmpty() && !batchBusy, onClick = {
                                batchTargets = selectedNodes.toList(); batchAction = "Copy"
                            }) { Text(uiContext.getString(R.string.ui_copy)) }
                            TextButton(enabled = selectedNodes.isNotEmpty() && !batchBusy, onClick = {
                                batchTargets = selectedNodes.toList(); batchAction = "Move"
                            }) { Text(uiContext.getString(R.string.ui_move)) }
                            TextButton(enabled = selectedNodes.isNotEmpty() && !batchBusy && !zipBusy, onClick = {
                                compressTargets = selectedNodes.toList()
                            }) { Text("ZIP") }
                            TextButton(enabled = selectedNodes.isNotEmpty() && !batchBusy, onClick = {
                                batchTargets = selectedNodes.toList(); batchAction = "Delete"
                            }) { Text(uiContext.getString(R.string.settings_action_delete), color = if (selectedNodes.isNotEmpty() && !batchBusy) scheme.error else scheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {

            if (!selecting && sessionId != null && onOpenChanges != null && activeChanges.isNotEmpty()) {
                Surface(
                    color = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    onClick = onOpenChanges!!,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Difference,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = scheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            uiContext.getString(R.string.ui_files_changed_758, (activeChanges.size).toString()),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        DiffStatText(
                            added = activeChanges.sumOf { it.added },
                            removed = activeChanges.sumOf { it.removed },
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                }
            }

            AnimatedVisibility(filterActive,
                enter = expandVertically(androidx.compose.animation.core.tween(160)) + fadeIn(androidx.compose.animation.core.tween(140)),
                exit = shrinkVertically(androidx.compose.animation.core.tween(140)) + fadeOut(androidx.compose.animation.core.tween(100))) {
                ExpressiveSearchField(filter, { filter = it }, uiContext.getString(R.string.wp_files_filter),
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }

            if (importing || zipBusy) AppLinearProgressIndicator(Modifier.fillMaxWidth())
            zipProgress?.let { progress ->
                Text(
                    "Обработано ${progress.current}: ${progress.currentName} (${formatFileSize(progress.bytes)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            loadError?.let { err ->
                Text(
                    err,
                    color = scheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            if (loading && entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = scheme.primary)
                }
            } else {
                val visible = visibleEntries
                LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 20.dp)) {
                    if (currentPath != ".") {
                        item(key = "\u0000parent") {
                            val parent = parentOf(currentPath)
                            ExpressiveListRow(0, 1,
                                uiContext.getString(R.string.wp_files_parent, if (parent == ".") uiContext.getString(R.string.wp_files_root) else parent.substringAfterLast('/')),
                                dense = true, enabled = !selecting && !batchBusy, color = scheme.surfaceContainer,
                                onClick = { currentPath = parent },
                                modifier = Modifier.padding(bottom = 4.dp),
                                leading = {
                                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null,
                                            modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                                    }
                                })
                        }
                    }

                    itemsIndexed(visible, key = { _, it -> it.relPath }) { index, row ->
                        val node = row.node
                        val nodeKey = normalizeRelPath(row.relPath)
                        val change = if (row.isFile) activeChanges.firstOrNull {
                            it.relPath == nodeKey ||
                                nodeKey.endsWith("/${it.relPath}") ||
                                it.relPath.endsWith("/$nodeKey")
                        } else null
                        val picked = row.relPath in selectedPaths
                        ExpressiveListRow(index, visible.size, row.name, subtitle = subtitleFor(row), dense = true,
                            selected = picked, enabled = !batchBusy,
                            titleColor = if (row.isFile && change != null) statusSuccess else Color.Unspecified,
                            onClick = {
                                if (selecting) {
                                    toggleSelection(node)
                                } else if (row.isDirectory) {
                                    filter = ""
                                    filterActive = false
                                    currentPath = row.relPath
                                } else {
                                    onOpenFile(row.relPath)
                                }
                            },
                            onLongClick = { toggleSelection(node) },
                            leading = {
                                if (selecting) Checkbox(checked = picked, enabled = !batchBusy, onCheckedChange = { toggleSelection(node) })
                                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        iconFor(row),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (row.isDirectory) scheme.primary else tintFor(row, change, scheme, statusSuccess),
                                    )
                                }
                            },
                            trailing = {
                                if (row.isFile && change != null) DiffStatText(change.added, change.removed)
                                if (!selecting) {
                                    ExpressiveIconButton(onClick = { menuNode = node }) {
                                        Icon(Icons.Filled.MoreVert, contentDescription = uiContext.getString(R.string.settings_provider_actions_cd, (row.name).toString()),
                                            tint = scheme.onSurfaceVariant)
                                    }
                                } else Spacer(Modifier.width(8.dp))
                            })
                    }

                    if (visible.isEmpty()) {
                        item(key = "\u0000empty") {
                            ExpressiveEmptyState(Icons.Outlined.FolderOff,
                                if (filter.isNotBlank()) uiContext.getString(R.string.ui_nothing_matches, (filter).toString())
                                else uiContext.getString(R.string.ui_empty_directory), seed = 6)
                        }
                    }
                }
            }
        }
    }

    // ---- long-press sheet: fully expanded, divider-separated tap targets ----
    menuNode?.let { node ->
        @OptIn(ExperimentalMaterial3Api::class) ModalBottomSheet(
            onDismissRequest = { menuNode = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
            containerColor = scheme.surfaceContainerLow,
        ) {
            Text(
                node.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                node.relPath,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(8.dp))
            val divider = @Composable { _: Modifier -> Spacer(Modifier.height(2.dp)) }
            SheetAction(if (node.isDirectory) Icons.Outlined.Folder else Icons.Outlined.OpenInNew,
                if (node.isDirectory) uiContext.getString(R.string.ui_open) else uiContext.getString(R.string.ui_open_in_editor)) {
                menuNode = null
                if (node.isDirectory) currentPath = node.relPath else onOpenFile(node.relPath)
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.DriveFileRenameOutline, uiContext.getString(R.string.ui_rename_764)) {
                menuNode = null
                renamingNode = node
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.ContentCopy, uiContext.getString(R.string.ui_copy_to)) {
                menuNode = null
                pickCopyDest = node
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.Folder, uiContext.getString(R.string.ui_move_to)) {
                menuNode = null
                pickMoveDest = node
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.FileCopy, "Дублировать") {
                menuNode = null
                perform("Дублирование «${node.name}»") {
                    val parentDir = fs?.resolve(currentPath) ?: return@perform
                    FileOps.duplicate(node, parentDir)
                }
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.FolderZip, "Сжать в ZIP") {
                menuNode = null
                compressTargets = listOf(node)
            }
            if (node.isFile && FileOps.isZipArchiveName(node.name)) {
                divider(Modifier.padding(horizontal = 16.dp))
                SheetAction(Icons.Outlined.Unarchive, "Распаковать") {
                    menuNode = null
                    extractTarget = node
                }
                divider(Modifier.padding(horizontal = 16.dp))
                SheetAction(Icons.Outlined.Info, "Содержимое архива") {
                    menuNode = null
                    inspectZipTarget = node
                }
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.Link, "Копировать путь") {
                menuNode = null
                clipboard.setText(AnnotatedString(node.relPath))
                toast("Путь скопирован: ${node.relPath}")
            }
            FileOps.realFileOrNull(node)?.absolutePath?.let { absPath ->
                divider(Modifier.padding(horizontal = 16.dp))
                SheetAction(Icons.Outlined.Link, "Копировать абсолютный путь") {
                    menuNode = null
                    clipboard.setText(AnnotatedString(absPath))
                    toast("Абсолютный путь скопирован")
                }
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.Info, "Свойства") {
                menuNode = null
                propertiesTarget = node
            }
            divider(Modifier.padding(horizontal = 16.dp))
            SheetAction(Icons.Outlined.Delete, uiContext.getString(R.string.settings_action_delete), tint = scheme.error) {
                menuNode = null
                deletingNode = node
            }
            if (node.isFile) {
                divider(Modifier.padding(horizontal = 16.dp))
                SheetAction(Icons.Outlined.Share, uiContext.getString(R.string.ui_share_767)) {
                    menuNode = null
                    scope.launch {
                        runCatching { FileOps.share(context, node) }
                            .onFailure { toast(it.message ?: uiContext.getString(R.string.ui_share_failed)) }
                    }
                }
                divider(Modifier.padding(horizontal = 16.dp))
                SheetAction(Icons.Outlined.OpenInNew, uiContext.getString(R.string.ui_open_externally)) {
                    menuNode = null
                    scope.launch {
                        runCatching { FileOps.openWith(context, node) }
                            .onFailure { toast(it.message ?: uiContext.getString(R.string.ui_no_app_can_open_this)) }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    // ---- rename / create / delete / destination dialogs ----
    renamingNode?.let { node ->
        NameDialog(
            title = uiContext.getString(R.string.ui_rename_770, (node.name).toString()),
            initialName = node.name,
            takenNames = entries.mapTo(HashSet()) { it.name },
            confirmLabel = uiContext.getString(R.string.ui_rename),
            isDirectory = node.isDirectory,
            isRename = true,
            onDismiss = { renamingNode = null },
            onConfirm = { newName ->
                renamingNode = null
                perform(uiContext.getString(R.string.ui_renamed)) {
                    val parentDir = fs?.resolve(currentPath) ?: throw com.bekode.app.tools.ToolFailure("Папка недоступна")
                    FileOps.rename(node, parentDir, newName)
                }
            },
        )
    }

    if (creatingFolder) {
        NameDialog(
            title = uiContext.getString(R.string.ui_new_folder),
            initialName = "",
            takenNames = entries.mapTo(HashSet()) { it.name },
            confirmLabel = uiContext.getString(R.string.ui_create),
            isDirectory = true,
            onDismiss = { creatingFolder = false },
            onConfirm = { name ->
                perform(uiContext.getString(R.string.ui_created, (name).toString())) {
                    val dirNode = fs?.resolve(currentPath) ?: return@perform
                    dirNode.createDir(name)
                    creatingFolder = false
                }
            },
        )
    }
    if (creatingFile) {
        NameDialog(
            title = uiContext.getString(R.string.ui_new_file),
            initialName = "",
            takenNames = entries.mapTo(HashSet()) { it.name },
            confirmLabel = uiContext.getString(R.string.ui_create),
            onDismiss = { creatingFile = false },
            onConfirm = { name ->
                perform(uiContext.getString(R.string.ui_created, (name).toString())) {
                    val dirNode = fs?.resolve(currentPath) ?: return@perform
                    dirNode.createFile(name)
                    creatingFile = false
                }
            },
        )
    }

    deletingNode?.let { node ->
        AlertDialog(
            onDismissRequest = { deletingNode = null },
            title = { Text(uiContext.getString(R.string.settings_bulk_delete_one_title, (node.name).toString())) },
            text = {
                Text(
                    if (node.isDirectory)
                        uiContext.getString(R.string.ui_the_folder_and_everything_inside_it_will)
                    else uiContext.getString(R.string.ui_this_file_will_be_removed_permanently),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deletingNode = null
                    perform(uiContext.getString(R.string.ui_deleted, (node.name).toString())) { node.delete() }
                }) { Text(uiContext.getString(R.string.settings_action_delete), color = scheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingNode = null }) { Text(uiContext.getString(R.string.settings_action_cancel)) } },
        )
    }

    pickCopyDest?.let { src ->
        DestinationPickerDialog(
            fs = fs,
            startPath = currentPath,
            mustAvoidSubtreeOf = src.relPath,
            confirmLabel = uiContext.getString(R.string.ui_copy_here),
            onDismiss = { pickCopyDest = null },
            onPick = { destDir ->
                pickCopyDest = null
                perform(uiContext.getString(R.string.ui_copied, (src.name).toString())) { FileOps.copy(src, destDir, src.name) }
            },
        )
    }
    pickMoveDest?.let { src ->
        DestinationPickerDialog(
            fs = fs,
            startPath = currentPath,
            mustAvoidSubtreeOf = src.relPath,
            confirmLabel = uiContext.getString(R.string.ui_move_here),
            onDismiss = { pickMoveDest = null },
            onPick = { destDir ->
                pickMoveDest = null
                perform(uiContext.getString(R.string.ui_moved, (src.name).toString())) { FileOps.move(src, destDir, src.name) }
            },
        )
    }

    if (batchAction == "Delete") {
        AlertDialog(
            onDismissRequest = { batchAction = null },
            title = { Text(uiContext.getString(R.string.ui_delete_items, (batchTargets.size).toString())) },
            text = {
                Text(
                    batchTargets.take(8).joinToString("\n") { it.name } +
                        (if (batchTargets.size > 8) "\n…and ${batchTargets.size - 8} more" else "") +
                        uiContext.getString(R.string.ui_these_items_and_any_folder_contents_will),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val nodes = batchTargets
                    batchAction = null
                    runBatch(uiContext.getString(R.string.ui_deleted_784), nodes) { node -> check(node.delete()) { uiContext.getString(R.string.ui_could_not_delete_this_item) } }
                }) { Text(uiContext.getString(R.string.settings_action_delete), color = scheme.error) }
            },
            dismissButton = { TextButton(onClick = { batchAction = null }) { Text(uiContext.getString(R.string.settings_action_cancel)) } },
        )
    }
    if (batchAction == "Copy" || batchAction == "Move") {
        val action = batchAction!!
        DestinationPickerDialog(
            fs = fs,
            startPath = currentPath,
            mustAvoidSubtrees = batchTargets.filter { it.isDirectory }.map { it.relPath },
            confirmLabel = uiContext.getString(R.string.ui_batch_destination_confirm,
                uiContext.getString(if (action == "Copy") R.string.ui_copy else R.string.ui_move), batchTargets.size.toString()),
            onDismiss = { batchAction = null },
            onPick = { destination ->
                val nodes = batchTargets
                batchAction = null
                runBatch(if (action == "Copy") uiContext.getString(R.string.settings_shizuku_copied) else uiContext.getString(R.string.ui_moved_786), nodes) { node ->
                    if (action == "Copy") FileOps.copy(node, destination, node.name, preserveAll = true)
                    else FileOps.move(node, destination, node.name)
                }
            },
        )
    }
    if (batchErrors.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { batchErrors = emptyList() },
            title = { Text(uiContext.getString(R.string.ui_some_items_could_not_be_processed)) },
            text = {
                Text(
                    batchErrors.joinToString("\n\n"),
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { batchErrors = emptyList() }) { Text(uiContext.getString(R.string.ui_ok)) } },
        )
    }

    compressTargets?.let { nodes ->
        CompressZipDialog(
            defaultName = FileOps.defaultArchiveName(nodes),
            itemCount = nodes.size,
            onDismiss = { compressTargets = null },
            onConfirm = { archiveName, excludeHeavy ->
                compressTargets = null
                val f = fs ?: return@CompressZipDialog
                val targetPath = currentPath
                zipBusy = true
                zipProgress = null
                scope.launch {
                    try {
                        val destDir = withContext(Dispatchers.IO) { f.resolve(targetPath) }
                        val res = FileOps.compressToZip(
                            nodes = nodes,
                            destDir = destDir,
                            archiveName = archiveName,
                            excludeHeavyFolders = excludeHeavy,
                            onProgress = { p -> scope.launch { zipProgress = p } },
                        )
                        toast("Архив создан: ${res.archive.name} (${res.fileCount} файлов)")
                        if (selecting) closeSelection()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        batchErrors = listOf(error.message ?: "Не удалось создать архив")
                    } finally {
                        zipBusy = false
                        zipProgress = null
                        refreshTick++
                    }
                }
            },
        )
    }

    extractTarget?.let { archive ->
        ExtractZipDialog(
            archiveName = archive.name,
            subfolderName = FileOps.defaultExtractFolderName(archive.name),
            onDismiss = { extractTarget = null },
            onConfirm = { intoSubfolder ->
                extractTarget = null
                val f = fs ?: return@ExtractZipDialog
                val targetPath = currentPath
                zipBusy = true
                zipProgress = null
                scope.launch {
                    try {
                        val destDir = withContext(Dispatchers.IO) { f.resolve(targetPath) }
                        val res = FileOps.extractZip(
                            archive = archive,
                            destDir = destDir,
                            intoSubfolder = intoSubfolder,
                            onProgress = { p -> scope.launch { zipProgress = p } },
                        )
                        toast("Распаковано файлов: ${res.extractedFiles}")
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        batchErrors = listOf(error.message ?: "Не удалось распаковать архив")
                    } finally {
                        zipBusy = false
                        zipProgress = null
                        refreshTick++
                    }
                }
            },
        )
    }

    inspectZipTarget?.let { archive ->
        ZipContentsDialog(
            archive = archive,
            onDismiss = { inspectZipTarget = null },
            onExtract = {
                inspectZipTarget = null
                extractTarget = archive
            },
        )
    }

    propertiesTarget?.let { node ->
        FilePropertiesDialog(
            node = node,
            onCopy = { label, value ->
                clipboard.setText(AnnotatedString(value))
                toast("$label скопирован")
            },
            onDismiss = { propertiesTarget = null },
        )
    }

    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            title = { Text("Сортировка") },
            text = {
                Column {
                    FileSortMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    sortMode = mode
                                    filesPrefs.edit().putString("sort_mode", mode.name).apply()
                                    showSortDialog = false
                                }
                                .padding(vertical = 4.dp),
                        ) {
                            RadioButton(selected = sortMode == mode, onClick = {
                                sortMode = mode
                                filesPrefs.edit().putString("sort_mode", mode.name).apply()
                                showSortDialog = false
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(
                        "Папки всегда отображаются сверху.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSortDialog = false }) {
                    Text(uiContext.getString(R.string.settings_action_cancel))
                }
            },
        )
    }

    // ---- workspace switcher sheet + add/delete flows ----
    githubProject?.let { (id, name) ->
        com.bekode.app.ui.github.GitHubPublishDialog(container, id, name,
            onDismiss = { githubProject = null; refreshTick++ })
    }
    if (showWorkspaceSheet) {
        com.bekode.app.ui.common.ShizukuWorkspaceWarningEffect(container.shizuku)
        com.bekode.app.ui.chat.components.WorkspaceSwitcher(container, sessionId = sessionId,
            currentWorkspaceId = currentWorkspace?.id, onSelect = ::selectWorkspace,
            onDismiss = { showWorkspaceSheet = false }, onError = { toast(it) }, chatContext = sessionId != null)
    }
    }
}

// ---------------------------------------------------------------------------
// Diff badges & row helpers

/** GitHub-style "+N −M" mono badge: additions success-green, deletions red. */
@Composable
fun DiffStatText(added: Long, removed: Long, modifier: Modifier = Modifier) {
    if (added == 0L && removed == 0L) return
    val colors = LocalStatusColors.current
    val scheme = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (added > 0) {
            Text(
                "+$added",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = HarnessMono,
                color = colors.success,
            )
        }
        if (removed > 0) {
            Spacer(Modifier.width(4.dp))
            Text(
                "−$removed",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = HarnessMono,
                color = scheme.error,
            )
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, title: String, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val danger = tint == scheme.error
    ExpressiveListRow(0, 1, title, dense = true, onClick = onClick, titleColor = tint, modifier = Modifier.padding(horizontal = 12.dp),
        leading = {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp),
                    tint = if (danger) scheme.error else scheme.onSurfaceVariant)
            }
        })
}

internal enum class FileSortMode(val label: String) {
    NAME_ASC("По имени (А–Я / A–Z)"),
    NAME_DESC("По имени (Я–А / Z–A)"),
    MODIFIED_DESC("По дате изменения"),
    SIZE_DESC("По размеру");

    fun comparator(): Comparator<FileRow> = when (this) {
        NAME_ASC -> compareBy<FileRow>({ !it.isDirectory }, { it.name.lowercase() })
        NAME_DESC -> compareBy<FileRow> { !it.isDirectory }.thenByDescending { it.name.lowercase() }
        MODIFIED_DESC -> compareBy<FileRow> { !it.isDirectory }.thenByDescending { it.lastModified }.thenBy { it.name.lowercase() }
        SIZE_DESC -> compareBy<FileRow> { !it.isDirectory }.thenByDescending { it.size }.thenBy { it.name.lowercase() }
    }
}

/** One listing entry, read once on the IO thread so drawing never touches the filesystem. */
internal class FileRow(
    val node: FsNode,
    val relPath: String,
    val name: String,
    val isDirectory: Boolean,
    val isFile: Boolean,
    val size: Long,
    val lastModified: Long,
    val childCount: Int?,
)

private fun FsNode.toRow(): FileRow {
    val directory = isDirectory
    // A real folder answers its child count with one read. SAF and SSH would need a full listing per row.
    val children = if (directory) (this as? com.bekode.app.workspace.FileFsNode)?.file?.list()?.size else null
    return FileRow(this, relPath, name, directory, !directory && isFile, if (directory) 0L else length, lastModified, children)
}

private fun iconFor(row: FileRow): ImageVector = when {
    row.isDirectory -> Icons.Outlined.Folder
    else -> when (row.name.substringAfterLast('.', "").lowercase()) {
        "kt", "kts", "java", "py", "js", "ts", "jsx", "tsx", "c", "cpp", "h", "gradle" -> Icons.Outlined.Code
        "json", "xml", "yaml", "yml", "toml", "ini" -> Icons.Outlined.DataObject
        "png", "jpg", "jpeg", "gif", "webp", "svg" -> Icons.Outlined.Image
        "mp3", "wav", "ogg", "m4a", "flac" -> Icons.Outlined.MusicNote
        "mp4", "mov", "webm", "mkv", "avi" -> Icons.Outlined.Movie
        "zip", "jar", "tar", "gz", "7z", "rar" -> Icons.Outlined.FolderZip
        else -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }
}

private fun subtitleFor(row: FileRow): String = when {
    row.node is com.bekode.app.workspace.SshFs.RemoteNode && row.isDirectory -> "Remote folder"
    row.isDirectory -> row.childCount?.let { "$it items" } ?: "Folder"
    else -> formatFileSize(row.size)
}

internal fun formatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${bytes / (1024 * 1024)} MB"
}

private fun tintFor(
    row: FileRow,
    change: SessionFileChangeEntity?,
    scheme: androidx.compose.material3.ColorScheme,
    success: Color,
): Color = when {
    change == null || row.isDirectory -> scheme.onSurfaceVariant
    change.isNew -> success
    else -> success.copy(alpha = 0.85f)
}

private fun parentOf(path: String): String {
    val segments = path.split('/').filter { it.isNotBlank() }
    return if (segments.size <= 1) "." else segments.dropLast(1).joinToString("/")
}

// ---------------------------------------------------------------------------
// Shared name-entry dialog (rename + new file/folder)

/**
 * Text entry validating against path-illegal characters and [takenNames].
 * Blank names never enable confirm; duplicates show an inline warning and
 * block submission.
 */
@Composable
fun NameDialog(
    title: String,
    initialName: String,
    takenNames: Set<String>,
    confirmLabel: String,
    isDirectory: Boolean = false,
    isRename: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    var value by remember(title, initialName) {
        val end = if (isRename) FileNameRules.selectionEndForRename(initialName, isDirectory) else initialName.length
        mutableStateOf(TextFieldValue(initialName, TextRange(0, end.coerceIn(0, initialName.length))))
    }
    val validation = FileNameRules.validate(
        raw = value.text,
        takenNames = takenNames,
        currentName = if (isRename) initialName else null,
        isDirectory = isDirectory,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(10.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    isError = !validation.isValid,
                )
                if (!validation.isValid) {
                    Text(
                        validation.errorMessage ?: uiContext.getString(R.string.ui_that_name_isn_t_valid),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else if (validation.extensionChanged) {
                    val fromLabel = validation.oldExtension.ifEmpty { "без расширения" }
                    val toLabel = validation.newExtension.ifEmpty { "без расширения" }
                    Text(
                        "Внимание: расширение изменится ($fromLabel → $toLabel).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validation.isValid,
                onClick = { onDismiss(); onConfirm(validation.trimmed) },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(uiContext.getString(R.string.settings_action_cancel)) } },
    )
}

@Composable
private fun CompressZipDialog(
    defaultName: String,
    itemCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean) -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    var name by remember(defaultName) { mutableStateOf(defaultName) }
    var excludeHeavy by remember { mutableStateOf(true) }
    val trimmed = name.trim()
    val valid = trimmed.isNotEmpty() && !trimmed.contains('/') && !trimmed.contains('\\') &&
        !trimmed.contains('\u0000') && trimmed != "." && trimmed != ".."
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(10.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Сжать в ZIP ($itemCount)", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    isError = !valid,
                    label = { Text("Имя архива") },
                )
                if (!valid) {
                    Text(
                        "Введите корректное имя файла без / \\ и NUL.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { excludeHeavy = !excludeHeavy },
                ) {
                    Checkbox(checked = excludeHeavy, onCheckedChange = { excludeHeavy = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Исключать .git и node_modules", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(trimmed, excludeHeavy) }) {
                Text("Сжать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(uiContext.getString(R.string.settings_action_cancel)) }
        },
    )
}

@Composable
private fun ExtractZipDialog(
    archiveName: String,
    subfolderName: String,
    onDismiss: () -> Unit,
    onConfirm: (Boolean) -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    var intoSubfolder by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(10.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Распаковать $archiveName", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { intoSubfolder = true },
                ) {
                    RadioButton(selected = intoSubfolder, onClick = { intoSubfolder = true })
                    Spacer(Modifier.width(8.dp))
                    Text("В подпапку «$subfolderName/»", style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { intoSubfolder = false },
                ) {
                    RadioButton(selected = !intoSubfolder, onClick = { intoSubfolder = false })
                    Spacer(Modifier.width(8.dp))
                    Text("В эту папку (без перезаписи)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(intoSubfolder) }) { Text("Распаковать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(uiContext.getString(R.string.settings_action_cancel)) }
        },
    )
}

@Composable
private fun ZipContentsDialog(
    archive: FsNode,
    onDismiss: () -> Unit,
    onExtract: () -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    var loading by remember(archive.relPath) { mutableStateOf(true) }
    var error by remember(archive.relPath) { mutableStateOf<String?>(null) }
    var entries by remember(archive.relPath) { mutableStateOf<List<ZipEntryInfo>>(emptyList()) }
    LaunchedEffect(archive.relPath) {
        loading = true
        error = null
        entries = runCatching { FileOps.listZipEntries(archive) }
            .getOrElse { e ->
                error = e.message ?: "Не удалось прочитать архив"
                emptyList()
            }
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(10.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Содержимое: ${archive.name}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            when {
                loading -> Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                }
                error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                entries.isEmpty() -> Text("Архив пуст.", style = MaterialTheme.typography.bodySmall)
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(entries) { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Icon(
                                if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                entry.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = HarnessMono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!entry.isDirectory && entry.size >= 0L) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    formatFileSize(entry.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !loading && error == null, onClick = onExtract) { Text("Распаковать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(uiContext.getString(R.string.settings_action_cancel)) }
        },
    )
}

@Composable
private fun FilePropertiesDialog(
    node: FsNode,
    onCopy: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    var props by remember(node.relPath) { mutableStateOf<FileProperties?>(null) }
    var error by remember(node.relPath) { mutableStateOf<String?>(null) }
    LaunchedEffect(node.relPath) {
        error = null
        props = runCatching { FileOps.propertiesOf(node) }
            .getOrElse { e ->
                error = e.message ?: "Не удалось прочитать свойства"
                null
            }
    }
    val dateFormat = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(10.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Свойства: ${node.name}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            ) {
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } else if (props == null) {
                    Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    }
                } else {
                    val p = props!!
                    PropertyRow("Относительный путь", p.relPath)
                    p.absolutePath?.let { PropertyRow("Абсолютный путь", it) }
                    PropertyRow(
                        "Размер",
                        if (p.isDirectory) "${formatFileSize(p.sizeBytes)} (${p.fileCount} файлов, ${p.dirCount} папок)"
                        else "${formatFileSize(p.sizeBytes)} (${p.sizeBytes} B)",
                    )
                    if (p.lastModified > 0L) {
                        PropertyRow("Изменён", dateFormat.format(java.util.Date(p.lastModified)))
                    }
                    p.mimeType?.let { PropertyRow("MIME-тип", it) }
                    p.sha256?.let { hash ->
                        Column {
                            Text("SHA-256", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(hash, style = MaterialTheme.typography.bodySmall, fontFamily = HarnessMono)
                            TextButton(onClick = { onCopy("SHA-256", hash) }) {
                                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Копировать SHA-256")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(uiContext.getString(R.string.ui_ok)) }
        },
    )
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = HarnessMono)
    }
}
