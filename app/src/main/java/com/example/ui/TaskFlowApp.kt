package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Upcoming
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.NavDestination
import com.example.model.TaskWithDetails
import com.example.ui.components.BulkSelectionBar
import com.example.ui.components.TaskEditorSheet
import com.example.ui.components.TaskHistoryDialog
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.ArchiveScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.CompletedHistoryScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ListsScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartListsScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.TodayUpcomingScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.TaskFlowTheme
import com.example.util.DateTimeUtils

private data class NavItemMeta(
  val destination: NavDestination,
  val icon: ImageVector,
)

private val AllNavMeta = listOf(
  NavItemMeta(NavDestination.HOME, Icons.Rounded.Home),
  NavItemMeta(NavDestination.AI_ASSISTANT, Icons.Rounded.AutoAwesome),
  NavItemMeta(NavDestination.TODAY, Icons.Rounded.Today),
  NavItemMeta(NavDestination.UPCOMING, Icons.Rounded.Upcoming),
  NavItemMeta(NavDestination.CALENDAR, Icons.Rounded.CalendarMonth),
  NavItemMeta(NavDestination.NOTES, Icons.AutoMirrored.Rounded.StickyNote2),
  NavItemMeta(NavDestination.PROJECTS, Icons.Rounded.Folder),
  NavItemMeta(NavDestination.LISTS, Icons.Rounded.ListAlt),
  NavItemMeta(NavDestination.FAVORITES, Icons.Rounded.Favorite),
  NavItemMeta(NavDestination.SMART_LISTS, Icons.Rounded.FilterList),
  NavItemMeta(NavDestination.SEARCH, Icons.Rounded.Search),
  NavItemMeta(NavDestination.COMPLETED, Icons.Rounded.CheckCircle),
  NavItemMeta(NavDestination.ARCHIVE, Icons.Rounded.Archive),
  NavItemMeta(NavDestination.TRASH, Icons.Rounded.DeleteOutline),
  NavItemMeta(NavDestination.STATS, Icons.Rounded.Analytics),
  NavItemMeta(NavDestination.SETTINGS, Icons.Rounded.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFlowApp(
  initialTaskId: Long? = null,
  viewModel: TaskFlowViewModel = viewModel(),
) {
  val context = LocalContext.current
  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
  val lists by viewModel.lists.collectAsStateWithLifecycle()
  val projects by viewModel.projects.collectAsStateWithLifecycle()
  val tags by viewModel.tags.collectAsStateWithLifecycle()
  val smartLists by viewModel.smartLists.collectAsStateWithLifecycle()
  val notes by viewModel.notes.collectAsStateWithLifecycle()
  val aiCommandHistory by viewModel.aiCommandHistory.collectAsStateWithLifecycle()
  val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
  val aiProcessing by viewModel.aiProcessing.collectAsStateWithLifecycle()
  val aiDraftInput by viewModel.aiDraftInput.collectAsStateWithLifecycle()
  val voiceInputState by viewModel.voiceInputState.collectAsStateWithLifecycle()
  val isAiSpeaking by viewModel.isAiSpeaking.collectAsStateWithLifecycle()
  val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
  val completionLogs by viewModel.completionLogs.collectAsStateWithLifecycle()
  val syncState by viewModel.syncState.collectAsStateWithLifecycle()

  val currentDest by viewModel.currentDestination.collectAsStateWithLifecycle()
  val activeListId by viewModel.activeListId.collectAsStateWithLifecycle()
  val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
  val activeSmartListId by viewModel.activeSmartListId.collectAsStateWithLifecycle()
  val selectedTaskIds by viewModel.selectedTaskIds.collectAsStateWithLifecycle()
  val undoStack by viewModel.undoStack.collectAsStateWithLifecycle()
  val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
  val backupPreview by viewModel.backupPreview.collectAsStateWithLifecycle()

  var showEditor by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<TaskWithDetails?>(null) }
  var presetDueEpochDay by remember { mutableStateOf<Long?>(null) }
  var presetListId by remember { mutableStateOf<Long?>(null) }
  var presetProjectId by remember { mutableStateOf<Long?>(null) }
  var historyDialogTask by remember { mutableStateOf<TaskWithDetails?>(null) }
  var showMoreSheet by remember { mutableStateOf(false) }
  var handledDeepLink by remember { mutableStateOf(false) }

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(initialTaskId, allTasks) {
    if (!handledDeepLink && initialTaskId != null && initialTaskId > 0L) {
      val match = allTasks.firstOrNull { it.task.id == initialTaskId }
      if (match != null) {
        handledDeepLink = true
        editingTask = match
        showEditor = true
      }
    }
  }

  LaunchedEffect(Unit) {
    viewModel.feedback.collect { fb ->
      val res =
        snackbarHostState.showSnackbar(
          message = fb.message,
          actionLabel = if (fb.canUndo) "Отменить" else null,
          duration = SnackbarDuration.Short,
        )
      if (res == SnackbarResult.ActionPerformed && fb.canUndo) {
        viewModel.undoLastAction()
      }
    }
  }

  if (currentDest != NavDestination.HOME) {
    BackHandler { viewModel.navigateTo(NavDestination.HOME) }
  }

  val openNewTask: (Long?, Long?, Long?) -> Unit = { dueDay, listId, projId ->
    editingTask = null
    presetDueEpochDay = dueDay
    presetListId = listId
    presetProjectId = projId
    showEditor = true
  }

  val openEditTask: (TaskWithDetails) -> Unit = { task ->
    editingTask = task
    presetDueEpochDay = null
    presetListId = null
    presetProjectId = null
    showEditor = true
  }

  TaskFlowTheme(preferences = prefs) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val isWideScreen = maxWidth >= 680.dp

      val fabVisible =
        currentDest !in setOf(
          NavDestination.SETTINGS,
          NavDestination.STATS,
          NavDestination.TRASH,
          NavDestination.ARCHIVE,
          NavDestination.AI_ASSISTANT,
          NavDestination.NOTES,
        )

      Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (isWideScreen) {
          CollapsibleSidebar(
            expanded = prefs.sidebarExpanded,
            currentDest = currentDest,
            onToggleExpand = {
              viewModel.updatePreferences { it.copy(sidebarExpanded = !it.sidebarExpanded) }
            },
            onSelect = { viewModel.navigateTo(it) },
          )
        }

        Scaffold(
          modifier = Modifier.weight(1f),
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          topBar = {
            TopAppBar(
              title = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = if (currentDest == NavDestination.HOME) "TaskFlow" else currentDest.label,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  )
                  if (prefs.demoModeActive) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                      Text(
                        text = "ДЕМО",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
              },
              actions = {
                if (undoStack.isNotEmpty()) {
                  IconButton(
                    onClick = { viewModel.undoLastAction() },
                    modifier = Modifier.testTag("top_undo_btn"),
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Отменить действие")
                  }
                }
                if (prefs.aiEnabled) {
                  IconButton(
                    onClick = { viewModel.navigateTo(NavDestination.AI_ASSISTANT) },
                    modifier = Modifier.testTag("top_ai_btn"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Mic,
                      contentDescription = "Открыть TaskFlow AI",
                      tint =
                        if (currentDest == NavDestination.AI_ASSISTANT)
                          MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
                IconButton(
                  onClick = { viewModel.navigateTo(NavDestination.SEARCH) },
                  modifier = Modifier.testTag("top_search_btn"),
                ) {
                  Icon(Icons.Rounded.Search, contentDescription = "Поиск и фильтры")
                }
                IconButton(
                  onClick = { viewModel.navigateTo(NavDestination.STATS) },
                  modifier = Modifier.testTag("top_stats_btn"),
                ) {
                  Icon(Icons.Rounded.Analytics, contentDescription = "Статистика")
                }
                IconButton(
                  onClick = { viewModel.navigateTo(NavDestination.SETTINGS) },
                  modifier = Modifier.testTag("top_settings_btn"),
                ) {
                  Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
              },
              colors =
                TopAppBarDefaults.topAppBarColors(
                  containerColor = MaterialTheme.colorScheme.background
                ),
            )
          },
          floatingActionButton = {
            if (fabVisible) {
              FloatingActionButton(
                onClick = {
                  val defaultDay =
                    if (currentDest == NavDestination.TODAY)
                      DateTimeUtils.currentEpochDay(prefs.timezoneId)
                    else null
                  openNewTask(defaultDay, activeListId, activeProjectId)
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_new_task"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = "Создать задачу")
              }
            }
          },
          bottomBar = {
            if (!isWideScreen) {
              NavigationBar {
                val primaryTabs = listOf(
                  NavDestination.HOME to Icons.Rounded.Home,
                  NavDestination.TODAY to Icons.Rounded.Today,
                  NavDestination.CALENDAR to Icons.Rounded.CalendarMonth,
                  NavDestination.PROJECTS to Icons.Rounded.Folder,
                )
                primaryTabs.forEach { (dest, icon) ->
                  NavigationBarItem(
                    selected = currentDest == dest,
                    onClick = { viewModel.navigateTo(dest) },
                    icon = { Icon(icon, contentDescription = dest.label) },
                    label = {
                      Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier.testTag("bottom_nav_${dest.route}"),
                  )
                }
                val isMoreActive =
                  currentDest !in primaryTabs.map { it.first }
                NavigationBarItem(
                  selected = isMoreActive,
                  onClick = { showMoreSheet = true },
                  icon = { Icon(Icons.Rounded.MoreHoriz, contentDescription = "Все разделы") },
                  label = { Text("Ещё", maxLines = 1) },
                  modifier = Modifier.testTag("bottom_nav_more"),
                )
              }
            }
          },
        ) { innerPadding ->
          Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            BulkSelectionBar(
              selectedCount = selectedTaskIds.size,
              lists = lists,
              timezoneId = prefs.timezoneId,
              onSelectAll = {
                val activeIds =
                  allTasks.filter { !it.task.isDeleted && !it.task.isArchived }.map { it.task.id }
                viewModel.selectAll(activeIds)
              },
              onClearSelection = { viewModel.clearSelection() },
              onCompleteSelected = { viewModel.bulkComplete(true) },
              onSetPriority = { viewModel.bulkSetPriority(it) },
              onMoveToList = { viewModel.bulkMoveToList(it) },
              onReschedule = { viewModel.bulkReschedule(it) },
              onDeleteSelected = { viewModel.bulkTrash() },
            )

            Box(
              modifier = Modifier.weight(1f).widthIn(max = 980.dp).fillMaxWidth(),
            ) {
              val animDuration = if (prefs.animationsEnabled) 220 else 0
              Crossfade(
                targetState = currentDest,
                animationSpec = tween(durationMillis = animDuration),
                label = "main_nav_crossfade",
              ) { dest ->
                when (dest) {
                  NavDestination.HOME ->
                    HomeScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      selectedTaskIds = selectedTaskIds,
                      onQuickAdd = { title ->
                        viewModel.quickAddTask(
                          title = title,
                          dueDateEpochDay = DateTimeUtils.currentEpochDay(prefs.timezoneId),
                        )
                      },
                      onOpenNewTask = {
                        openNewTask(DateTimeUtils.currentEpochDay(prefs.timezoneId), null, null)
                      },
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicate = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchive = viewModel::archiveTask,
                      onDelete = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                      onUpdatePrefs = viewModel::updatePreferences,
                      onOpenAiAssistant = { viewModel.navigateTo(NavDestination.AI_ASSISTANT) },
                    )

                  NavDestination.TODAY, NavDestination.UPCOMING ->
                    TodayUpcomingScreen(
                      isTodayOnly = dest == NavDestination.TODAY,
                      prefs = prefs,
                      allTasks = allTasks,
                      selectedTaskIds = selectedTaskIds,
                      sortTasks = viewModel::sortTasks,
                      onOpenNewTask = { day -> openNewTask(day, null, null) },
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicate = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchive = viewModel::archiveTask,
                      onDelete = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.CALENDAR ->
                    CalendarScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      selectedTaskIds = selectedTaskIds,
                      onOpenNewTaskForDate = { day -> openNewTask(day, null, null) },
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicate = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchive = viewModel::archiveTask,
                      onDelete = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.PROJECTS ->
                    ProjectsScreen(
                      prefs = prefs,
                      projects = projects,
                      allTasks = allTasks,
                      activeProjectId = activeProjectId,
                      selectedTaskIds = selectedTaskIds,
                      onOpenProject = viewModel::openProjectDetail,
                      onOpenNewTaskForProject = { projId -> openNewTask(null, null, projId) },
                      onSaveProject = viewModel::saveProject,
                      onDuplicateProject = viewModel::duplicateProject,
                      onDeleteProject = viewModel::deleteProject,
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicateTask = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchiveTask = viewModel::archiveTask,
                      onDeleteTask = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.LISTS ->
                    ListsScreen(
                      prefs = prefs,
                      lists = lists,
                      tags = tags,
                      allTasks = allTasks,
                      activeListId = activeListId,
                      selectedTaskIds = selectedTaskIds,
                      onOpenList = viewModel::openListDetail,
                      onOpenNewTaskForList = { listId -> openNewTask(null, listId, null) },
                      onSaveList = viewModel::saveList,
                      onMoveListOrder = viewModel::moveListOrder,
                      onDuplicateList = viewModel::duplicateList,
                      onDeleteList = viewModel::deleteList,
                      onCreateTag = viewModel::createTag,
                      onDeleteTag = viewModel::deleteTag,
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicateTask = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchiveTask = viewModel::archiveTask,
                      onDeleteTask = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.FAVORITES ->
                    FavoritesScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      selectedTaskIds = selectedTaskIds,
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicate = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchive = viewModel::archiveTask,
                      onDelete = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.SMART_LISTS ->
                    SmartListsScreen(
                      prefs = prefs,
                      smartLists = smartLists,
                      allTasks = allTasks,
                      activeSmartListId = activeSmartListId,
                      selectedTaskIds = selectedTaskIds,
                      parseSmartFilter = viewModel::parseSmartFilter,
                      filterAndSort = viewModel::filterAndSort,
                      onOpenSmartList = viewModel::openSmartList,
                      onDeleteSmartList = viewModel::deleteSmartList,
                      onGoToSearch = { viewModel.navigateTo(NavDestination.SEARCH) },
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicate = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchive = viewModel::archiveTask,
                      onDelete = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.SEARCH ->
                    SearchScreen(
                      prefs = prefs,
                      filterConfig = searchFilter,
                      allTasks = allTasks,
                      lists = lists,
                      projects = projects,
                      tags = tags,
                      selectedTaskIds = selectedTaskIds,
                      filterAndSort = viewModel::filterAndSort,
                      onUpdateFilter = viewModel::updateSearchFilter,
                      onSaveAsSmartList = viewModel::saveCurrentFilterAsSmartList,
                      onEditTask = openEditTask,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onToggleSelect = viewModel::toggleTaskSelection,
                      onTogglePin = viewModel::togglePin,
                      onToggleFavorite = viewModel::toggleFavorite,
                      onDuplicate = viewModel::duplicateTask,
                      onReschedule = { id, day -> viewModel.rescheduleTask(id, day) },
                      onArchive = viewModel::archiveTask,
                      onDelete = viewModel::moveToTrash,
                      onShowHistory = { historyDialogTask = it },
                    )

                  NavDestination.COMPLETED ->
                    CompletedHistoryScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      completionLogs = completionLogs,
                      onToggleComplete = viewModel::toggleTaskCompletion,
                      onEditTask = openEditTask,
                      onArchive = viewModel::archiveTask,
                    )

                  NavDestination.ARCHIVE ->
                    ArchiveScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      onRestoreFromArchive = { id -> viewModel.archiveTask(id, false) },
                      onDeleteToTrash = viewModel::moveToTrash,
                    )

                  NavDestination.TRASH ->
                    TrashScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      onRestore = viewModel::restoreFromTrash,
                      onDeletePermanently = viewModel::deletePermanently,
                      onEmptyTrash = viewModel::emptyTrash,
                    )

                  NavDestination.STATS ->
                    StatisticsScreen(
                      prefs = prefs,
                      allTasks = allTasks,
                      completionLogs = completionLogs,
                      lists = lists,
                      projects = projects,
                    )

                  NavDestination.NOTES ->
                    NotesScreen(
                      prefs = prefs,
                      notes = notes,
                      onSaveNote = viewModel::saveNote,
                      onTogglePin = viewModel::toggleNotePin,
                      onToggleFavorite = viewModel::toggleNoteFavorite,
                      onDeleteNote = viewModel::deleteNote,
                      onConvertNoteToTask = viewModel::convertNoteToTask,
                    )

                  NavDestination.AI_ASSISTANT ->
                    AiAssistantScreen(
                      prefs = prefs,
                      messages = aiMessages,
                      isProcessing = aiProcessing,
                      draftInput = aiDraftInput,
                      voiceState = voiceInputState,
                      isSpeaking = isAiSpeaking,
                      isAiConfigured = viewModel.isAiConfigured(prefs),
                      statusNotice = viewModel.aiStatusNotice(prefs),
                      hasRecordPermission = viewModel::hasRecordAudioPermission,
                      onDraftChange = viewModel::updateAiDraftInput,
                      onSubmitPrompt = { text -> viewModel.submitAiPrompt(text) },
                      onStartListening = viewModel::startVoiceListening,
                      onStopListening = viewModel::stopVoiceListening,
                      onClearVoiceError = viewModel::clearVoiceError,
                      onSpeakText = viewModel::speakAiText,
                      onStopSpeaking = viewModel::stopAiSpeaking,
                      onNewConversation = viewModel::startNewAiConversation,
                      onResolveConfirmation = viewModel::resolveAiConfirmation,
                      onOpenAiSettings = { viewModel.navigateTo(NavDestination.SETTINGS) },
                      onSaveGeminiApiKey = { key ->
                        val cleaned = com.example.ai.GeminiApiTaskAiRepository.normalizeApiKey(key)
                        viewModel.updatePreferences { it.copy(geminiApiKey = cleaned) }
                      },
                    )

                  NavDestination.SETTINGS ->
                    SettingsScreen(
                      prefs = prefs,
                      syncState = syncState,
                      backupPreview = backupPreview,
                      availableVoices = availableVoices,
                      aiCommandHistory = aiCommandHistory,
                      isAiConfigured = viewModel.isAiConfigured(prefs),
                      aiStatusNotice = viewModel.aiStatusNotice(prefs),
                      onUpdatePrefs = viewModel::updatePreferences,
                      onResetDefaults = viewModel::resetSettingsToDefaults,
                      onExportBackup = { uri -> viewModel.exportBackupToUri(context, uri) },
                      onInspectBackup = { uri -> viewModel.inspectBackupFromUri(context, uri) },
                      onConfirmRestoreBackup = viewModel::confirmRestoreBackup,
                      onDismissBackupPreview = viewModel::dismissBackupPreview,
                      onToggleDemoMode = viewModel::toggleDemoMode,
                      onRequestCloudSync = viewModel::requestCloudSync,
                      onTestAiVoice = viewModel::testAiVoiceSample,
                      onClearAiHistory = viewModel::clearAiCommandHistory,
                    )
                }
              }
            }
          }
        }
      }
    }

    if (showEditor) {
      TaskEditorSheet(
        initialTask = editingTask,
        initialDueEpochDay = presetDueEpochDay,
        initialListId = presetListId,
        initialProjectId = presetProjectId,
        prefs = prefs,
        lists = lists,
        projects = projects,
        tags = tags,
        onCreateTag = viewModel::createTag,
        onResolveFileName = { uri -> viewModel.resolveFileName(context, uri) },
        onSave = { req -> viewModel.saveTask(req) { showEditor = false } },
        onDismiss = { showEditor = false },
      )
    }

    historyDialogTask?.let { t ->
      TaskHistoryDialog(
        taskTitle = t.task.title,
        history = t.history,
        prefs = prefs,
        onDismiss = { historyDialogTask = null },
      )
    }

    if (showMoreSheet) {
      ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            "Все разделы TaskFlow",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
          )
          AllNavMeta.forEach { meta ->
            val selected = currentDest == meta.destination
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable {
                    showMoreSheet = false
                    viewModel.navigateTo(meta.destination)
                  }
                  .testTag("more_nav_${meta.destination.route}"),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(14.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = meta.icon,
                  contentDescription = null,
                  tint =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = meta.destination.label,
                  style = MaterialTheme.typography.titleSmall,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }
  }
}

@Composable
private fun CollapsibleSidebar(
  expanded: Boolean,
  currentDest: NavDestination,
  onToggleExpand: () -> Unit,
  onSelect: (NavDestination) -> Unit,
) {
  Surface(
    modifier = Modifier.width(if (expanded) 232.dp else 76.dp).fillMaxHeight(),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(vertical = 12.dp, horizontal = 10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center,
      ) {
        if (expanded) {
          Text(
            text = "TaskFlow",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
          )
        }
        IconButton(onClick = onToggleExpand, modifier = Modifier.testTag("sidebar_toggle")) {
          Icon(
            imageVector =
              if (expanded) Icons.AutoMirrored.Rounded.MenuOpen else Icons.Rounded.Menu,
            contentDescription = if (expanded) "Свернуть панель" else "Развернуть панель",
          )
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

      Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        AllNavMeta.forEach { meta ->
          val selected = currentDest == meta.destination
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelect(meta.destination) }
                .testTag("sidebar_${meta.destination.route}"),
            shape = RoundedCornerShape(12.dp),
            color =
              if (selected) MaterialTheme.colorScheme.primaryContainer
              else androidx.compose.ui.graphics.Color.Transparent,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
            ) {
              Icon(
                imageVector = meta.icon,
                contentDescription = meta.destination.label,
                tint =
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
              if (expanded) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = meta.destination.label,
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}
