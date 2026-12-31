package com.bekode.app.ui

import com.bekode.app.ui.theme.*
import com.bekode.app.ui.theme.HarnessGlassSurface as Surface
import com.bekode.app.ui.common.ExpressiveDropdownMenu as DropdownMenu
import com.bekode.app.ui.common.ExpressiveDropdownMenuItem as DropdownMenuItem

import com.bekode.app.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import com.bekode.app.ui.common.ExpressiveIconButton
import com.bekode.app.ui.common.expressivePressFeedback
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuOpen
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bekode.app.agent.RunManager
import com.bekode.app.data.MessageHit
import com.bekode.app.data.db.ProjectEntity
import com.bekode.app.data.db.WorkProjectEntity
import com.bekode.app.data.db.SessionEntity
import com.bekode.app.ui.common.GlassActiveUnderline
import com.bekode.app.ui.common.GlassEmptyFolderMark
import com.bekode.app.ui.common.LiquidGlassTokens
import com.bekode.app.ui.common.SwipeDismissibleSnackbarHost
import com.bekode.app.ui.common.isLiquidDarkTheme
import com.bekode.app.ui.common.liquidAmbientBackdrop
import com.bekode.app.ui.common.liquidGlass
import com.bekode.app.ui.theme.LocalStatusColors
import com.bekode.app.ui.common.formatRelativeTime
import com.bekode.app.ui.theme.expressiveEffectsSpec
import com.bekode.app.ui.theme.expressiveSpatialSpec
import com.bekode.app.data.db.SavedAnswerRow
import com.bekode.app.ui.common.Button
import com.bekode.app.ui.common.Checkbox
import com.bekode.app.ui.common.TextButton

internal enum class SidebarProjectAction { OPEN, RENAME, PIN, ARCHIVE, DELETE }
internal enum class SidebarChatAction { SELECT, RENAME, PIN, ARCHIVE, DETAILS, DELETE }
internal enum class SidebarActivity { WORKING, NEEDS_YOU }
private data class SidebarNavItem(
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    val action: () -> Unit,
)

internal fun sidebarActivity(running: Boolean, pendingPlan: String?, live: RunManager.LiveRunState? = null): SidebarActivity? = when {
    !pendingPlan.isNullOrBlank() || live?.pendingApproval != null || live?.pendingQuestion != null ||
        live?.pendingEnvironment != null || !live?.pendingPlan.isNullOrBlank() -> SidebarActivity.NEEDS_YOU
    running || live?.running == true -> SidebarActivity.WORKING
    else -> null
}

/** Pinned and archived rows appear once; legacy chats keep a reachable home. */
internal data class SidebarChats(
    val pinned: List<SessionEntity>, val projects: Map<String, List<SessionEntity>>,
    val other: List<SessionEntity>, val archived: List<SessionEntity>,
) {
    companion object {
        fun of(projects: List<ProjectEntity>, sessions: List<SessionEntity>, pinned: Set<String>, archived: Set<String>): SidebarChats {
            val known = projects.mapTo(mutableSetOf()) { it.id }
            val active = sessions.filterNot { it.id in archived }
            val rest = active.filterNot { it.id in pinned }
            return SidebarChats(active.filter { it.id in pinned }, rest.filter { it.projectId in known }.groupBy { it.projectId!! },
                rest.filter { it.projectId !in known }, sessions.filter { it.id in archived })
        }
    }
}

/** Separate conversation and project views, shared by phone and desktop. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProjectNavigationSidebar(
    projects: List<ProjectEntity>, sessions: List<SessionEntity>, selectedSession: String?, selectedProject: String?,
    pinned: Set<String>, archived: Set<String>, query: String, onQueryChange: (String) -> Unit,
    messageHits: List<MessageHit>, fuzzy: Boolean, onFuzzyChange: () -> Unit,
    activity: @Composable (SessionEntity) -> SidebarActivity?,
    onNewChat: () -> Unit, onChat: (String) -> Unit, onMessage: (MessageHit) -> Unit,
    onProjectChat: (WorkProjectEntity) -> Unit, onProjects: () -> Unit,
    onChatActions: (SessionEntity) -> Unit, onAction: (SessionEntity, SidebarChatAction) -> Unit,
    onBuild: () -> Unit, onTerminal: () -> Unit, onAutomation: () -> Unit, onProviders: () -> Unit, onSettings: () -> Unit,
    workspaceLabel: String, workspaceSummary: String, onWorkspaces: () -> Unit,
    onCollapse: () -> Unit, currentRoute: String?, projectCreationEnabled: Boolean = true,
    changesSummary: String? = null, onChanges: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    projectsView: Boolean = false, onProjectsViewChange: (Boolean) -> Unit = {},
    projectPins: Set<String> = emptySet(), projectArchives: Set<String> = emptySet(),
    onProjectAction: (WorkProjectEntity, SidebarProjectAction) -> Unit = { _, _ -> },
    workProjects: List<WorkProjectEntity> = emptyList(), onCreateProject: () -> Unit = {},
    chatOnly: Boolean = false,
    sectionSwitchEnabled: Boolean = true,
    onSelectSection: (com.bekode.app.data.ConversationKind) -> Unit = {},
    selectedChats: Set<String> = emptySet(),
    onSelectedChatsChange: (Set<String>) -> Unit = {},
    onSelectedChatsAction: (Set<String>, SidebarChatAction) -> Unit = { _, _ -> },
    selectionBusy: Boolean = false,
    savedAnswers: List<SavedAnswerRow> = emptyList(),
    onOpenSavedAnswer: (SavedAnswerRow) -> Unit = {},
    opened: Boolean = true,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val glass = LocalHarnessGlass.current.mode != HarnessGlassMode.OFF
    var expandedProjects by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // Workspace groups start open; only the ones the user folds are remembered.
    var collapsedWorkspaces by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var showSaved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(projectsView, chatOnly) { showArchived = false; showSaved = false }
    // The Saved button only exists while something is saved, so leave its list rather than strand an empty one.
    LaunchedEffect(savedAnswers.isEmpty()) { if (savedAnswers.isEmpty()) showSaved = false }
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    var footerHeight by remember { mutableStateOf(0.dp) }
    val currentProject = sessions.firstOrNull { it.id == selectedSession }?.workProjectId ?: selectedProject
    val expanded = expandedProjects
    val grouped = remember(projects, sessions, pinned, archived) { SidebarChats.of(projects, sessions, pinned, archived) }
    val matching = remember(sessions, projects, query) {
        val names = projects.associate { it.id to it.name }
        sessions.filter { it.title.contains(query.trim(), true) || names[it.projectId]?.contains(query.trim(), true) == true }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val selection = selectedChats intersect sessions.mapTo(mutableSetOf()) { it.id }
    val selecting = selection.isNotEmpty() || selectionBusy
    val selectableIds = when {
        query.isNotBlank() -> (matching.map { it.id } + messageHits.map { it.sessionId }).toSet() intersect sessions.mapTo(mutableSetOf()) { it.id }
        showSaved -> emptySet()
        projectsView -> sessions.filter { it.id !in archived && it.workProjectId in expandedProjects && workProjects.any { p -> p.id == it.workProjectId && (p.id in projectArchives) == showArchived } }.mapTo(mutableSetOf()) { it.id }
        showArchived -> grouped.archived.mapTo(mutableSetOf()) { it.id }
        else -> sessions.filter { it.id !in archived }.mapTo(mutableSetOf()) { it.id }
    }
    fun toggle(id: String) { if (!selectionBusy) onSelectedChatsChange(if (id in selection) selection - id else selection + id) }
    androidx.activity.compose.BackHandler(selecting && !selectionBusy) { onSelectedChatsChange(emptySet()) }
    val dark = isLiquidDarkTheme()
    val mutedColor = LiquidGlassTokens.mutedContent(dark)
    val activeInk = if (dark) Color(0xFFF3F6FF) else scheme.onSurface
    var tuneMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    @Composable fun Chat(chat: SessionEntity, indented: Boolean = false, showProject: Boolean = false) {
        SidebarChatRow(chat, chat.id == selectedSession, chat.id in pinned, chat.id in archived, activity(chat),
            projectName = if (showProject) projects.firstOrNull { it.id == chat.projectId }?.name else null,
            indented = indented, onClick = { keyboard?.hide(); if (selecting) toggle(chat.id) else onChat(chat.id) },
            onActions = { if (selecting) toggle(chat.id) else onChatActions(chat) },
            onAction = { if (it == SidebarChatAction.SELECT) onSelectedChatsChange(selection + chat.id) else onAction(chat, it) },
            selecting = selecting, checked = chat.id in selection)
    }
    @Composable fun FloatingToolsSheet() {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.animation.AnimatedVisibility(
            toolsOpen,
            enter = androidx.compose.animation.expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = androidx.compose.animation.core.tween(180),
            ) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)),
            exit = androidx.compose.animation.shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = androidx.compose.animation.core.tween(140),
            ) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)),
        ) {
            val panelShape = RoundedCornerShape(22.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                    .liquidGlass(panelShape, elevated = true, strongBorder = true)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!chatOnly) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SidebarToolTile("Terminal", Icons.Outlined.Terminal, Modifier.weight(1f),
                            selected = currentRoute?.startsWith("terminal") == true, onClick = { toolsOpen = false; onTerminal() })
                        SidebarToolTile("Build & test", Icons.Outlined.Build, Modifier.weight(1f),
                            selected = currentRoute?.startsWith("build-test") == true, onClick = { toolsOpen = false; onBuild() })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SidebarToolTile(ctx.getString(R.string.ui_scheduled_tasks), Icons.Outlined.Schedule, Modifier.weight(1f),
                            selected = currentRoute == "automation", onClick = { toolsOpen = false; onAutomation() })
                        changesSummary?.let {
                            SidebarToolTile(it, Icons.Outlined.Difference, Modifier.weight(1f), onClick = { toolsOpen = false; onChanges() })
                        } ?: SidebarToolTile(
                            ctx.getString(R.string.settings_providers_title), Icons.Outlined.Hub, Modifier.weight(1f),
                            selected = currentRoute == "providers", onClick = { toolsOpen = false; onProviders() },
                        )
                    }
                    SidebarToolTile(workspaceLabel, Icons.Outlined.FolderOpen, Modifier.fillMaxWidth(),
                        subtitle = workspaceSummary, onClick = { toolsOpen = false; onWorkspaces() })
                    if (changesSummary != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SidebarToolTile(
                                ctx.getString(R.string.settings_providers_title), Icons.Outlined.Hub, Modifier.weight(1f),
                                selected = currentRoute == "providers", onClick = { toolsOpen = false; onProviders() },
                            )
                            SidebarToolTile(
                                ctx.getString(if (showArchived) R.string.ui_chats else R.string.ui_archived_chats),
                                if (showArchived) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Archive,
                                Modifier.weight(1f),
                                selected = showArchived,
                                onClick = { toolsOpen = false; onQueryChange(""); showSaved = false; showArchived = !showArchived },
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SidebarToolTile(
                                ctx.getString(R.string.conversation_new_code_chat), Icons.Outlined.EditNote, Modifier.weight(1f),
                                onClick = { toolsOpen = false; onNewChat() },
                            )
                            SidebarToolTile(
                                ctx.getString(if (showArchived) R.string.ui_chats else R.string.ui_archived_chats),
                                if (showArchived) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Archive,
                                Modifier.weight(1f),
                                selected = showArchived,
                                onClick = { toolsOpen = false; onQueryChange(""); showSaved = false; showArchived = !showArchived },
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SidebarToolTile(
                            ctx.getString(R.string.chat_label_new_chat), Icons.Outlined.EditNote, Modifier.weight(1f),
                            onClick = { toolsOpen = false; onNewChat() },
                        )
                        SidebarToolTile(
                            ctx.getString(R.string.settings_providers_title), Icons.Outlined.Hub, Modifier.weight(1f),
                            selected = currentRoute == "providers", onClick = { toolsOpen = false; onProviders() },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (savedAnswers.isNotEmpty()) {
                            SidebarToolTile(
                                ctx.getString(R.string.sidebar_saved_answers), Icons.Outlined.BookmarkBorder, Modifier.weight(1f),
                                selected = showSaved,
                                onClick = { toolsOpen = false; onQueryChange(""); showArchived = false; showSaved = !showSaved },
                            )
                        }
                        SidebarToolTile(
                            ctx.getString(if (showArchived) R.string.ui_chats else R.string.ui_archived_chats),
                            if (showArchived) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Archive,
                            Modifier.weight(1f),
                            selected = showArchived,
                            onClick = { toolsOpen = false; onQueryChange(""); showSaved = false; showArchived = !showArchived },
                        )
                    }
                }
            }
        }
    }
    @Composable fun Footer() {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        Column(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { footerHeight = with(density) { it.height.toDp() } }
                .padding(bottom = 12.dp),
        ) {
            FloatingToolsSheet()
            val barShape = RoundedCornerShape(28.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(64.dp)
                    .liquidGlass(barShape, elevated = true, strongBorder = true)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val navItems = listOf(
                    SidebarNavItem(
                        ctx.getString(R.string.ui_tools),
                        if (toolsOpen) Icons.Rounded.GridView else Icons.Outlined.GridView,
                        toolsOpen,
                    ) { toolsOpen = !toolsOpen },
                    SidebarNavItem(
                        ctx.getString(R.string.ui_projects),
                        Icons.Outlined.Layers,
                        !toolsOpen && projectsView,
                    ) {
                        toolsOpen = false
                        if (chatOnly) onProjects() else onProjectsViewChange(!projectsView)
                    },
                    SidebarNavItem(
                        ctx.getString(R.string.settings_page_title),
                        Icons.Outlined.Settings,
                        !toolsOpen && currentRoute == "settings",
                    ) {
                        toolsOpen = false
                        onSettings()
                    },
                )
                navItems.forEach { item ->
                    val tint by animateColorAsState(if (item.active) activeInk else mutedColor, label = "nav tint")
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = item.action)
                            .semantics { role = Role.Tab; selected = item.active },
                    ) {
                        Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(item.icon, item.label, Modifier.size(22.dp), tint = tint)
                            Text(
                                item.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = if (item.active) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        GlassActiveUnderline(
                            visible = item.active,
                            width = 28.dp,
                            height = 2.5.dp,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
                        )
                    }
                }
            }
        }
    }
    // Deep midnight obsidian backdrop with lightweight silk waves (zero GPU blur).
    val drawerShape = if (glass) RoundedCornerShape(32.dp) else androidx.compose.ui.graphics.RectangleShape
    androidx.compose.material3.Surface(
        color = Color.Transparent,
        contentColor = scheme.onSurface,
        shape = drawerShape,
        modifier = Modifier
            .fillMaxSize()
            .clip(drawerShape)
            .liquidAmbientBackdrop()
            .focusable()
            .semantics { contentDescription = uiContext.getString(R.string.ui_project_and_chat_sidebar) },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val short = maxHeight < 440.dp
            @Composable fun Header() {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                Column {
                    if (selecting) ChatSelectionToolbar(
                        if (selectionBusy) selectedChats.size else selection.size,
                        selectableIds.isNotEmpty() && selection.containsAll(selectableIds),
                        selection.all { it in archived },
                        selectionBusy,
                        onClose = { onSelectedChatsChange(emptySet()) },
                        onSelectAll = { onSelectedChatsChange(if (selection.containsAll(selectableIds)) emptySet() else selection + selectableIds) },
                        onAction = { onSelectedChatsAction(selection, it) },
                    )
                    if (!selecting) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            var brandReplay by remember { mutableIntStateOf(0) }
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clickable(remember { MutableInteractionSource() }, indication = null,
                                        onClickLabel = ctx.getString(R.string.ui_replay_intro)) { brandReplay++ },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                com.bekode.app.ui.common.SidebarBrandLogo(
                                    opened, 40.dp,
                                    description = ctx.getString(R.string.ui_androidharness_icon),
                                    replay = brandReplay,
                                )
                                com.bekode.app.ui.common.SidebarBrandName(
                                    "Bekode", opened,
                                    MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, letterSpacing = (-0.2).sp),
                                    Modifier.weight(1f), replay = brandReplay,
                                )
                            }
                            Box {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .liquidGlass(CircleShape)
                                        .clickable { tuneMenu = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Tune, ctx.getString(R.string.ui_tools), Modifier.size(19.dp), tint = activeInk)
                                }
                                DropdownMenu(tuneMenu, { tuneMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(if (chatOnly) R.string.chat_label_new_chat else R.string.conversation_new_code_chat)) },
                                        leadingIcon = { Icon(Icons.Outlined.EditNote, null) },
                                        enabled = projectCreationEnabled,
                                        onClick = { tuneMenu = false; onNewChat() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(if (projectsView) R.string.ui_chats else R.string.ui_projects)) },
                                        leadingIcon = { Icon(if (projectsView) Icons.Outlined.ChatBubbleOutline else Icons.Outlined.Layers, null) },
                                        onClick = { tuneMenu = false; onProjectsViewChange(!projectsView) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(if (showArchived) R.string.ui_chats else R.string.ui_archived_chats)) },
                                        leadingIcon = { Icon(if (showArchived) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Archive, null) },
                                        onClick = { tuneMenu = false; onQueryChange(""); showSaved = false; showArchived = !showArchived },
                                    )
                                    if (savedAnswers.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text(ctx.getString(R.string.sidebar_saved_answers)) },
                                            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
                                            onClick = { tuneMenu = false; onQueryChange(""); showArchived = false; showSaved = !showSaved },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(if (fuzzy) R.string.ui_contains_text else R.string.ui_match_words)) },
                                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                        onClick = { tuneMenu = false; onFuzzyChange() },
                                    )
                                }
                            }
                            Box {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .liquidGlass(CircleShape)
                                        .clickable { moreMenu = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.MoreVert, ctx.getString(R.string.ui_more_options), Modifier.size(19.dp), tint = activeInk)
                                }
                                DropdownMenu(moreMenu, { moreMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(R.string.ui_manage_projects)) },
                                        leadingIcon = { Icon(Icons.Outlined.Layers, null) },
                                        onClick = { moreMenu = false; onProjects() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(R.string.settings_providers_title)) },
                                        leadingIcon = { Icon(Icons.Outlined.Hub, null) },
                                        onClick = { moreMenu = false; onProviders() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(R.string.settings_page_title)) },
                                        leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                        onClick = { moreMenu = false; onSettings() },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(ctx.getString(R.string.ui_collapse_sidebar)) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.MenuOpen, null) },
                                        onClick = { moreMenu = false; onCollapse() },
                                    )
                                }
                            }
                        }
                        com.bekode.app.ui.chat.components.ConversationSectionSwitcher(
                            com.bekode.app.data.ConversationConfig(
                                if (chatOnly) com.bekode.app.data.ConversationKind.CHAT else com.bekode.app.data.ConversationKind.CODE
                            ),
                            sectionSwitchEnabled,
                            onSelectSection,
                        )
                    }
                    if (!selecting || !short) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            BasicTextField(
                                query, onQueryChange, singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                                cursorBrush = SolidColor(LiquidGlassTokens.activeIndicator(dark)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { contentDescription = ctx.getString(R.string.ui_search_chats_and_messages) },
                                decorationBox = { field ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .liquidGlass(CircleShape)
                                            .padding(start = 15.dp, end = if (query.isNotBlank()) 4.dp else 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = mutedColor)
                                        Spacer(Modifier.width(9.dp))
                                        Box(Modifier.weight(1f)) {
                                            if (query.isEmpty()) Text(
                                                ctx.getString(R.string.ui_search_chats),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = mutedColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            field()
                                        }
                                        if (query.isNotEmpty()) ExpressiveIconButton(onClick = { onQueryChange("") }) {
                                            Icon(Icons.Outlined.Close, ctx.getString(R.string.settings_search_clear), Modifier.size(17.dp), tint = mutedColor)
                                        }
                                    }
                                },
                            )
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .liquidGlass(CircleShape)
                                    .combinedClickable(
                                        enabled = projectCreationEnabled,
                                        onClick = { if (projectsView) onCreateProject() else onNewChat() },
                                        onLongClick = { if (projectsView) onNewChat() else onCreateProject() },
                                        onClickLabel = ctx.getString(if (projectsView) R.string.wp_create_project else R.string.chat_label_new_chat),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.CreateNewFolder,
                                    ctx.getString(if (projectsView) R.string.wp_create_project else R.string.chat_label_new_chat),
                                    Modifier.size(20.dp),
                                    tint = activeInk,
                                )
                            }
                        }
                        if (query.isNotBlank()) TextButton(
                            onClick = onFuzzyChange,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .semantics { stateDescription = if (fuzzy) ctx.getString(R.string.ui_contains_text) else ctx.getString(R.string.ui_match_words) },
                        ) {
                            Icon(Icons.Rounded.Tune, null, Modifier.size(14.dp)); Spacer(Modifier.width(6.dp))
                            Text(if (fuzzy) ctx.getString(R.string.ui_contains_text) else ctx.getString(R.string.ui_match_words), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxSize()) {
                if (!short || selecting) Header()
                val listDirection = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
                LazyColumn(Modifier.weight(1f).fillMaxWidth()
                    .swapEntrance(chatOnly to projectsView, (if (chatOnly || !projectsView) 1 else -1) * listDirection),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp)) {
                    if (short && !selecting) item(key = "sidebar-header") { Header() }
                    if (query.isNotBlank()) {
                        if (matching.isNotEmpty()) {
                            item { SidebarSectionHeader(uiContext.getString(R.string.ui_chats), true, null) }
                            items(matching, key = { "search:${it.id}" }) { Chat(it, showProject = true) }
                        }
                        if (messageHits.isNotEmpty()) {
                            item { SidebarSectionHeader(uiContext.getString(R.string.ui_messages), true, null) }
                            items(messageHits, key = { "message:${it.messageId}" }) { hit ->
                                MessageHitRow(hit, query, fuzzy, selectionChecked = if (selecting) hit.sessionId in selection else null) {
                                    keyboard?.hide(); if (selecting) toggle(hit.sessionId) else onMessage(hit)
                                }
                            }
                        }
                        if (matching.isEmpty() && messageHits.isEmpty()) item {
                            Text(uiContext.getString(R.string.ui_no_chats_found_try_another_title_or), Modifier.padding(20.dp),
                                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    } else if (projectsView) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (showArchived) uiContext.getString(R.string.ui_archived_projects) else uiContext.getString(R.string.ui_your_projects), Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                TextButton(onClick = onProjects) { Text(uiContext.getString(R.string.ui_manage_projects), style = MaterialTheme.typography.labelSmall) }
                                ExpressiveIconButton(onClick = onCreateProject, colors = IconButtonDefaults.filledTonalIconButtonColors()) {
                                    Icon(Icons.Outlined.Add, uiContext.getString(R.string.wp_create_project), Modifier.size(20.dp))
                                }
                            }
                        }
                        val visibleProjects = workProjects.filter { (it.id in projectArchives) == showArchived }
                            .sortedBy { if (it.id in projectPins) 0 else 1 }
                        visibleProjects.forEachIndexed { index, project ->
                            val chats = sessions.filter { it.workProjectId == project.id && it.id !in archived }
                                .sortedBy { if (it.id in pinned) 0 else 1 }
                            if (!showArchived && project.id in projectPins && index == 0) item { SidebarSectionHeader(uiContext.getString(R.string.ui_pinned), true, null) }
                            if (!showArchived && project.id !in projectPins && index > 0 && visibleProjects[index - 1].id in projectPins)
                                item { SidebarSectionHeader(uiContext.getString(R.string.ui_all_projects), true, null) }
                            item(key = "project:${project.id}") {
                                SidebarProjectRow(project, project.id in expanded, project.id in projectPins, project.id in projectArchives,
                                    project.id == currentProject, chats.size,
                                    onExpand = { expandedProjects = if (project.id in expanded) expanded - project.id else expanded + project.id },
                                    onNewChat = { onProjectChat(project) }, creationEnabled = projectCreationEnabled,
                                    onAction = { onProjectAction(project, it) },
                                    modifier = Modifier.animateItem(fadeInSpec = expressiveEffectsSpec(), placementSpec = expressiveSpatialSpec(), fadeOutSpec = expressiveEffectsSpec()))
                            }
                            if (project.id in expanded) {
                                items(chats, key = { "project-chat:${it.id}" }) { Chat(it, indented = true) }
                                if (chats.isEmpty()) item(key = "empty:${project.id}") {
                                    Text(uiContext.getString(R.string.ui_no_chats_yet), Modifier.padding(start = 54.dp, top = 4.dp, bottom = 12.dp),
                                        style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (visibleProjects.isEmpty()) item {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(if (showArchived) uiContext.getString(R.string.ui_no_archived_projects) else uiContext.getString(R.string.wp_projects_empty),
                                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                if (!showArchived) com.bekode.app.ui.common.FilledTonalButton(onClick = onCreateProject) {
                                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                                    Text(uiContext.getString(R.string.wp_create_project))
                                }
                            }
                        }
                    } else if (showSaved) {
                        item { SidebarSectionHeader(uiContext.getString(R.string.sidebar_saved_answers), true, null) }
                        items(savedAnswers, key = { "saved:${it.messageId}" }) { answer ->
                            SavedAnswerListRow(
                                answer, sessions.firstOrNull { it.id == answer.sessionId }?.title.orEmpty(),
                                Modifier.animateItem(fadeInSpec = expressiveEffectsSpec(), placementSpec = expressiveSpatialSpec(), fadeOutSpec = expressiveEffectsSpec()),
                            ) { keyboard?.hide(); onOpenSavedAnswer(answer) }
                        }
                    } else if (showArchived) {
                        item { SidebarSectionHeader(uiContext.getString(R.string.ui_archived_chats), true, null) }
                        items(grouped.archived, key = { "archive:${it.id}" }) { Chat(it, showProject = true) }
                        if (grouped.archived.isEmpty()) item {
                            Text(uiContext.getString(R.string.ui_no_archived_chats), Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    } else {
                        if (grouped.pinned.isNotEmpty()) {
                            item { SidebarSectionHeader(uiContext.getString(R.string.ui_pinned), true, null) }
                            items(grouped.pinned, key = { "pinned:${it.id}" }) { Chat(it, showProject = true) }
                        }
                        val recent = sessions.filter { it.id !in pinned && it.id !in archived }
                        if (recent.isNotEmpty() && chatOnly) {
                            item { SidebarSectionHeader(uiContext.getString(R.string.ui_recent_chats), true, null) }
                            items(recent, key = { "chat:${it.id}" }) { Chat(it, showProject = true) }
                        } else if (recent.isNotEmpty()) {
                            item { SidebarSectionHeader(uiContext.getString(R.string.conversation_recent_code_chats), true, null) }
                            // One folding group per workspace, ordered by its newest chat.
                            val byWorkspace = recent.groupBy { chat -> chat.projectId?.takeIf { id -> projects.any { it.id == id } } ?: "" }
                            for ((workspaceId, chats) in byWorkspace) {
                                val workspace = projects.firstOrNull { it.id == workspaceId }
                                val open = workspaceId !in collapsedWorkspaces
                                item(key = "workspace:$workspaceId") {
                                    SidebarWorkspaceHeader(workspace, chats.size, open,
                                        holdsSelection = !open && chats.any { it.id == selectedSession },
                                        modifier = Modifier.animateItem(fadeInSpec = expressiveEffectsSpec(), placementSpec = expressiveSpatialSpec(), fadeOutSpec = expressiveEffectsSpec())) {
                                        collapsedWorkspaces = if (open) collapsedWorkspaces + workspaceId else collapsedWorkspaces - workspaceId
                                    }
                                }
                                if (open) items(chats, key = { "chat:${it.id}" }) {
                                    Box(Modifier.animateItem(fadeInSpec = expressiveEffectsSpec(), placementSpec = expressiveSpatialSpec(), fadeOutSpec = expressiveEffectsSpec())) {
                                        Chat(it, indented = true)
                                    }
                                }
                            }
                        }
                        if (recent.isEmpty() && grouped.pinned.isEmpty()) item {
                            Column(
                                Modifier
                                    .fillParentMaxWidth()
                                    .fillParentMaxHeight(0.86f)
                                    .padding(horizontal = 32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                GlassEmptyFolderMark(size = 160.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    uiContext.getString(R.string.ui_your_conversations_will_appear_here),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = mutedColor.copy(alpha = 0.88f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    if (short) item { Footer() }
                }
                if (!short) Footer()
            }
            SwipeDismissibleSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (short) 8.dp else footerHeight + 8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarProjectRow(project: WorkProjectEntity, expanded: Boolean, pinned: Boolean, archived: Boolean,
    selected: Boolean, count: Int, onExpand: () -> Unit, onNewChat: () -> Unit, creationEnabled: Boolean,
    onAction: (SidebarProjectAction) -> Unit, modifier: Modifier = Modifier) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val press = remember { MutableInteractionSource() }
    // The row rounds off and tints while its chats are open, and the chevron turns with a spring.
    val corner by animateDpAsState(if (expanded || selected) 22.dp else 12.dp, expressiveSpatialSpec(), label = "project row shape")
    val darkRow = isLiquidDarkTheme()
    val fill by animateColorAsState(
        when {
            selected -> if (darkRow) Color.White.copy(alpha = 0.10f) else scheme.secondaryContainer
            expanded -> if (darkRow) Color.White.copy(alpha = 0.05f) else scheme.surfaceContainerHigh
            else -> Color.Transparent
        },
        expressiveEffectsSpec(), label = "project row color")
    val turn by androidx.compose.animation.core.animateFloatAsState(if (expanded) 90f else 0f, expressiveSpatialSpec(), label = "project chevron")
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    Row(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).background(fill, shape),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).expressivePressFeedback(press).clip(shape).secondaryClick { menu = true }
            .combinedClickable(interactionSource = press, indication = ripple(color = scheme.primary),
                onClick = onExpand, onLongClick = { menu = true })
            .semantics { contentDescription = "${if (expanded) uiContext.getString(R.string.ui_collapse) else uiContext.getString(R.string.ui_expand)} ${project.name}"; stateDescription = if (expanded) uiContext.getString(R.string.ui_expanded) else uiContext.getString(R.string.ui_collapsed) }
            .heightIn(min = 52.dp).padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
                Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = scheme.onSurfaceVariant)
            com.bekode.app.ui.common.ExpressiveIconBadge(Icons.Outlined.Layers, size = 30.dp, selected = selected)
            Column(Modifier.weight(1f)) {
                Text(project.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1, overflow = TextOverflow.Ellipsis)
                Text(com.bekode.app.ui.chat.components.projectWorkspaceCount(uiContext, project),
                    style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
            if (pinned) Icon(Icons.Outlined.PushPin, null, Modifier.size(12.dp), tint = scheme.onSurfaceVariant)
            Text(count.toString(), Modifier.background(scheme.surfaceContainerHighest, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        Box {
            ExpressiveIconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, uiContext.getString(R.string.ui_actions_for_project, (project.name).toString()), Modifier.size(18.dp), tint = scheme.onSurfaceVariant) }
            DropdownMenu(menu, { menu = false }) {
                if (!archived) DropdownMenuItem(text = { Text(uiContext.getString(R.string.chat_label_new_chat)) }, leadingIcon = { Icon(Icons.Outlined.Add, null) },
                    enabled = creationEnabled, modifier = Modifier.semantics { contentDescription = uiContext.getString(R.string.ui_new_chat_in, (project.name).toString()) },
                    onClick = { menu = false; onNewChat() })
                listOf(Triple(SidebarProjectAction.OPEN, uiContext.getString(R.string.ui_open_project), Icons.Outlined.FolderOpen),
                    Triple(SidebarProjectAction.RENAME, uiContext.getString(R.string.ui_rename_project), Icons.Outlined.Edit),
                    Triple(SidebarProjectAction.PIN, if (pinned) uiContext.getString(R.string.ui_unpin_project) else uiContext.getString(R.string.ui_pin_project), Icons.Outlined.PushPin),
                    Triple(SidebarProjectAction.ARCHIVE, if (archived) uiContext.getString(R.string.ui_restore_project) else uiContext.getString(R.string.ui_archive_project), Icons.Outlined.Archive)).forEach { (action, label, icon) ->
                    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = { menu = false; onAction(action) })
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text(uiContext.getString(R.string.ui_delete_project), color = scheme.error) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = scheme.error) },
                    onClick = { menu = false; onAction(SidebarProjectAction.DELETE) })
            }
        }
    }
}

@Composable
private fun SidebarSectionHeader(label: String, expanded: Boolean, onClick: (() -> Unit)?) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val contents: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = if (onClick == null) 34.dp else 40.dp).padding(start = 20.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (label == uiContext.getString(R.string.ui_pinned)) {
                Icon(Icons.Outlined.PushPin, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
            }
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                color = LiquidGlassTokens.mutedContent(isLiquidDarkTheme()))
            if (onClick != null) Icon(if (expanded) Icons.Outlined.KeyboardArrowDown else Icons.Rounded.ChevronRight,
                null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (onClick == null) contents() else androidx.compose.material3.Surface(onClick = onClick, color = Color.Transparent,
        modifier = Modifier.semantics { contentDescription = uiContext.getString(R.string.ui_chats_extra87, (label).toString()); stateDescription = if (expanded) uiContext.getString(R.string.ui_expanded) else uiContext.getString(R.string.ui_collapsed) }) { contents() }
}

/** A workspace's chats fold under this row. A folded group holding the open chat keeps a tint so it stays findable. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SidebarWorkspaceHeader(workspace: ProjectEntity?, count: Int, open: Boolean, holdsSelection: Boolean,
    modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val name = workspace?.name ?: uiContext.getString(R.string.sidebar_workspace_other)
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, expressiveSpatialSpec(), label = "workspace chevron")
    val corner by animateDpAsState(if (open) 14.dp else 22.dp, expressiveSpatialSpec(), label = "workspace row shape")
    val darkWs = isLiquidDarkTheme()
    val fill by animateColorAsState(
        when {
            holdsSelection -> if (darkWs) Color.White.copy(alpha = 0.10f) else scheme.secondaryContainer
            open -> Color.Transparent
            else -> if (darkWs) Color.White.copy(alpha = 0.04f) else scheme.surfaceContainer
        },
        expressiveEffectsSpec(), label = "workspace row color")
    val badgeShape = RoundedCornerShape(4.dp)
    val icon = when (workspace?.kind) {
        "APP" -> Icons.Outlined.PhoneAndroid
        "SSH" -> Icons.Outlined.Dns
        "SHELL" -> Icons.Outlined.Terminal
        null -> Icons.Outlined.ChatBubbleOutline
        else -> Icons.Outlined.FolderOpen
    }
    val shape = RoundedCornerShape(corner)
    Row(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clip(shape).background(fill, shape)
        .expressivePressFeedback(press)
        .clickable(interactionSource = press, indication = ripple(color = scheme.primary), onClick = onToggle)
        .semantics {
            contentDescription = "${uiContext.getString(if (open) R.string.ui_collapse else R.string.ui_expand)} $name"
            stateDescription = uiContext.getString(if (open) R.string.ui_expanded else R.string.ui_collapsed)
        }
        .heightIn(min = 44.dp).padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
            Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = scheme.onSurfaceVariant)
        Box(Modifier.size(26.dp).background(scheme.tertiaryContainer, badgeShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(14.dp), tint = scheme.onTertiaryContainer)
        }
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = if (holdsSelection) scheme.onSecondaryContainer else scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        androidx.compose.animation.AnimatedContent(count, transitionSpec = {
            (androidx.compose.animation.slideInVertically(expressiveSpatialSpec()) { it } + androidx.compose.animation.fadeIn(expressiveEffectsSpec())) togetherWith
                (androidx.compose.animation.slideOutVertically(expressiveSpatialSpec()) { -it } + androidx.compose.animation.fadeOut(expressiveEffectsSpec()))
        }, label = "workspace count") { shown ->
            Text(shown.toString(), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                modifier = Modifier.background(scheme.surfaceContainerHighest, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarChatRow(chat: SessionEntity, selected: Boolean, pinned: Boolean, archived: Boolean,
    activity: SidebarActivity?, projectName: String?, indented: Boolean, onClick: () -> Unit,
    onActions: () -> Unit, onAction: (SidebarChatAction) -> Unit, selecting: Boolean = false, checked: Boolean = false) {
    val press = remember { MutableInteractionSource() }
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val statusColors = LocalStatusColors.current
    var menu by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val hasDraft = remember(chat.conversationJson) {
        com.bekode.app.data.ConversationConfig.decode(chat.conversationJson).draftText.isNotBlank()
    }
    val active = (selecting && checked) || (!selecting && selected)
    val dark = isLiquidDarkTheme()
    val rowColor by animateColorAsState(
        when {
            active -> if (dark) Color.White.copy(alpha = 0.10f) else scheme.secondaryContainer
            focused -> scheme.onSurface.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        expressiveEffectsSpec(),
        label = "Chat selection",
    )
    val rowCorner by animateDpAsState(if (active) 16.dp else 14.dp, androidx.compose.animation.core.spring(0.70f, 560f), label = "Chat row shape")
    val rowShape = RoundedCornerShape(rowCorner)
    Row(Modifier.fillMaxWidth().padding(start = if (indented) 26.dp else 12.dp, end = 12.dp, top = 1.dp, bottom = 1.dp)) {
        if (indented) Box(Modifier.width(1.dp).height(50.dp).background(scheme.onSurface.copy(alpha = 0.08f)))
        Row(Modifier.weight(1f).padding(start = if (indented) 6.dp else 0.dp)
            .background(rowColor, rowShape)
            .then(if (active) Modifier.border(0.8.dp, if (dark) Color.White.copy(alpha = 0.12f) else scheme.outlineVariant, rowShape) else Modifier),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).expressivePressFeedback(press).clip(rowShape).secondaryClick(onActions).pointerHoverIcon(PointerIcon.Hand)
                .onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent { event ->
                    if (event.key == Key.Menu || event.key == Key.F10 && event.isShiftPressed) {
                        if (event.type == KeyEventType.KeyUp) onActions(); true
                    } else false
                }.combinedClickable(interactionSource = press, indication = ripple(color = scheme.primary), onClick = onClick, onLongClick = onActions, onLongClickLabel = uiContext.getString(R.string.ui_chat_actions))
                .semantics {
                    this.selected = if (selecting) checked else selected
                    if (selecting) { role = Role.Checkbox; toggleableState = if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }
                    contentDescription = uiContext.getString(if (selecting) R.string.sidebar_select_chat else R.string.ui_open_1656, chat.title)
                }
                .heightIn(min = 56.dp).padding(start = 16.dp, end = 2.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp).size(24.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(chat.title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) scheme.onSecondaryContainer else scheme.onSurface,
                            maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false))
                        if (hasDraft) Icon(Icons.Outlined.Edit, uiContext.getString(R.string.ui_draft), Modifier.size(12.dp), tint = scheme.primary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val color = when (activity) { SidebarActivity.WORKING -> statusColors.success; SidebarActivity.NEEDS_YOU -> statusColors.warning; null -> scheme.onSurfaceVariant }
                        if (activity == SidebarActivity.WORKING) SpinningCookie(color, size = 11.dp)
                        if (activity == SidebarActivity.NEEDS_YOU) Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, Modifier.size(13.dp), tint = color)
                        Text(listOfNotNull(when (activity) { SidebarActivity.WORKING -> uiContext.getString(R.string.ui_working_1753); SidebarActivity.NEEDS_YOU -> uiContext.getString(R.string.ui_needs_you); null -> projectName },
                            if (archived) uiContext.getString(R.string.ui_archived) else null,
                            if (activity == null) formatRelativeTime(chat.updatedAt) else null).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pinned) Icon(Icons.Outlined.PushPin, uiContext.getString(R.string.ui_pinned), Modifier.size(13.dp), tint = scheme.onSurfaceVariant)
            }
            if (!selecting) Box {
                ExpressiveIconButton(onClick = { menu = true }, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                    Icon(Icons.Outlined.MoreHoriz, uiContext.getString(R.string.settings_provider_actions_cd, (chat.title).toString()), Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                }
                DropdownMenu(menu, { menu = false }) {
                    listOf(Triple(SidebarChatAction.SELECT, uiContext.getString(R.string.sidebar_select), Icons.Outlined.Checklist),
                        Triple(SidebarChatAction.RENAME, uiContext.getString(R.string.ui_rename), Icons.Outlined.Edit),
                        Triple(SidebarChatAction.PIN, if (pinned) uiContext.getString(R.string.ui_unpin) else uiContext.getString(R.string.ui_pin), Icons.Outlined.PushPin),
                        Triple(SidebarChatAction.DETAILS, uiContext.getString(R.string.ui_chat_details), Icons.Outlined.Info),
                        Triple(SidebarChatAction.ARCHIVE, if (archived) uiContext.getString(R.string.ui_unarchive) else uiContext.getString(R.string.ui_archive), Icons.Outlined.Archive),
                        Triple(SidebarChatAction.DELETE, uiContext.getString(R.string.settings_action_delete), Icons.Outlined.DeleteOutline)).forEach { (action, label, icon) ->
                        DropdownMenuItem(text = { Text(label, color = if (action == SidebarChatAction.DELETE) scheme.error else scheme.onSurface) },
                            leadingIcon = { Icon(icon, null, tint = if (action == SidebarChatAction.DELETE) scheme.error else scheme.onSurfaceVariant) },
                            onClick = { menu = false; onAction(action) })
                    }
                }
            }
        }
    }
}
