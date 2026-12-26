package com.prem.tejas.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.ai.modelmanager.ui.ModelManagerScreen
import com.prem.tejas.ai.modelmanager.ui.ModelManagerThemePalette
import com.prem.tejas.ai.modelmanager.ui.ModelManagerViewModel
import com.prem.tejas.ui.screens.assistant.AssistantScreen
import com.prem.tejas.ui.screens.battery.BatteryScreen
import com.prem.tejas.ui.screens.calendar.CalendarScreen
import com.prem.tejas.ui.screens.common.ModulePlaceholderScreen
import com.prem.tejas.ui.screens.devicedashboard.DeviceDashboardScreen
import com.prem.tejas.ui.screens.documents.DocumentPreviewScreen
import com.prem.tejas.ui.screens.documents.DocumentsScreen
import com.prem.tejas.ui.screens.explore.ExploreScreen
import com.prem.tejas.ui.screens.goals.GoalsScreen
import com.prem.tejas.ui.screens.habits.HabitsScreen
import com.prem.tejas.ui.screens.hardware.HardwareScreen
import com.prem.tejas.ui.screens.home.HomeScreen
import com.prem.tejas.ui.screens.knowledgesearch.KnowledgeSearchScreen
import com.prem.tejas.ui.screens.memory.MemoryScreen
import com.prem.tejas.ui.screens.network.NetworkScreen
import com.prem.tejas.ui.screens.notes.NotesScreen
import com.prem.tejas.ui.screens.ocr.OcrScreen
import com.prem.tejas.ui.screens.memory.MemoryManagementScreen
import com.prem.tejas.ui.screens.pdfviewer.PdfViewerScreen
import com.prem.tejas.ui.screens.profile.ProfileScreen
import com.prem.tejas.ui.screens.reminders.RemindersScreen
import com.prem.tejas.ui.screens.scan.DocumentScanScreen
import com.prem.tejas.ui.screens.settings.SettingsScreen
import com.prem.tejas.ui.screens.storage.StorageScreen
import com.prem.tejas.ui.screens.tasks.TasksScreen
import com.prem.tejas.domain.knowledge.KnowledgeCitationTarget
import com.prem.tejas.domain.model.TimelineNavigationTarget
import com.prem.tejas.ui.screens.timeline.TimelineScreen
import com.prem.tejas.ui.theme.TejasTheme
import com.prem.tejas.ui.theme.TejasThemeMode
import kotlinx.coroutines.launch

@Composable
fun TejasNavigation(
    themeMode: TejasThemeMode = TejasThemeMode.DARK,
    onThemeModeChange: (TejasThemeMode) -> Unit = {},
    pendingExternalModule: String? = null,
    onConsumeExternalModule: () -> Unit = {},
    pendingCalendarEventId: Long? = null,
    onConsumeCalendarEventId: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var currentDestination by rememberSaveable { mutableStateOf(TejasDestination.HOME) }
    var activeModulePlaceholder by rememberSaveable { mutableStateOf<String?>(null) }
    var returnModuleOnBack by rememberSaveable { mutableStateOf<String?>(null) }
    var activePdfDocumentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var activePdfInitialPage by rememberSaveable { mutableStateOf(1) }
    var activeTextPreviewDocumentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var activeOcrDocumentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var activeScanMode by rememberSaveable { mutableStateOf(false) }
    var pendingNoteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingDocumentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var timelineCalendarEventId by rememberSaveable { mutableStateOf<Long?>(null) }
    var assistantHomeEntryToken by rememberSaveable { mutableStateOf(0L) }
    val homeListState = rememberLazyListState()
    val exploreListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val modelManagerViewModel: ModelManagerViewModel = hiltViewModel()
    val modelManagerState by modelManagerViewModel.uiState.collectAsStateWithLifecycle()
    val colors = TejasTheme.colors
    val activeModelSummary = remember(modelManagerState.activeSnapshot, modelManagerState.installedModels) {
        val resident = modelManagerState.activeSnapshot.residentModel
        val installedCount = modelManagerState.installedModels.size
        when {
            resident != null -> "${resident.displayName} · Active in RAM"
            installedCount > 0 -> "$installedCount local model(s) installed · Unloaded"
            else -> "No local model installed · Tap to download or import"
        }
    }
    val assistantModelBadge = remember(modelManagerState.activeSnapshot, modelManagerState.installedModels) {
        modelManagerState.activeSnapshot.residentModel?.displayName
            ?: modelManagerState.activeSnapshot.preferredModel?.let { "${it.displayName} (Off)" }
            ?: if (modelManagerState.installedModels.isNotEmpty()) "Load Model" else "Models"
    }

    fun popModule() {
        activeModulePlaceholder = returnModuleOnBack
        returnModuleOnBack = null
    }

    fun openFromDashboard(target: String) {
        returnModuleOnBack = "Device Dashboard"
        activeModulePlaceholder = target
    }

    LaunchedEffect(pendingExternalModule) {
        if (pendingExternalModule != null) {
            activeModulePlaceholder = pendingExternalModule
            onConsumeExternalModule()
        }
    }

    fun showNotice(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(
        enabled = activeScanMode ||
            activeOcrDocumentId != null ||
            activePdfDocumentId != null ||
            activeTextPreviewDocumentId != null ||
            activeModulePlaceholder != null ||
            currentDestination != TejasDestination.HOME
    ) {
        if (activeScanMode) {
            activeScanMode = false
        } else if (activeOcrDocumentId != null) {
            activeOcrDocumentId = null
        } else if (activePdfDocumentId != null) {
            activePdfDocumentId = null
        } else if (activeTextPreviewDocumentId != null) {
            activeTextPreviewDocumentId = null
        } else if (activeModulePlaceholder != null) {
            popModule()
        } else {
            currentDestination = TejasDestination.HOME
        }
    }

    SpatialBackground(modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (activePdfDocumentId == null) {
                    FloatingTejasNavigation(
                        currentDestination = currentDestination,
                        onDestinationSelected = { destination ->
                            if (destination == TejasDestination.ASSISTANT && currentDestination == TejasDestination.HOME) {
                                assistantHomeEntryToken += 1L
                            }
                            activeOcrDocumentId = null
                            activePdfDocumentId = null
                            activeModulePlaceholder = null
                            returnModuleOnBack = null
                            currentDestination = destination
                        }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .consumeWindowInsets(innerPadding)
            ) {
                val scanMode = activeScanMode
                val ocrDocId = activeOcrDocumentId
                val pdfDocId = activePdfDocumentId
                val textPreviewDocId = activeTextPreviewDocumentId
                val moduleTitle = activeModulePlaceholder
                if (scanMode) {
                    DocumentScanScreen(
                        onBack = { activeScanMode = false },
                        onSavedToDocuments = { docId ->
                            activeScanMode = false
                            pendingDocumentId = docId
                            activeModulePlaceholder = "Documents"
                        },
                        onSavedAndRunOcr = { docId ->
                            activeScanMode = false
                            activeOcrDocumentId = docId
                        },
                        onShowMessage = ::showNotice
                    )
                } else if (ocrDocId != null) {
                    OcrScreen(
                        documentId = ocrDocId,
                        onBack = { activeOcrDocumentId = null },
                        onSelectDocument = { activeOcrDocumentId = it },
                        onScanNewDocument = {
                            activeOcrDocumentId = null
                            activeScanMode = true
                        },
                        onShowMessage = ::showNotice
                    )
                } else if (pdfDocId != null) {
                    PdfViewerScreen(
                        documentId = pdfDocId,
                        initialPageNumber = activePdfInitialPage,
                        onBack = {
                            activePdfDocumentId = null
                            activePdfInitialPage = 1
                        },
                        onOpenOcr = { activeOcrDocumentId = pdfDocId }
                    )
                } else if (textPreviewDocId != null) {
                    DocumentPreviewScreen(
                        documentId = textPreviewDocId,
                        onBack = { activeTextPreviewDocumentId = null },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Tasks") {
                    TasksScreen(
                        onBack = { activeModulePlaceholder = null },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Reminders") {
                    RemindersScreen(
                        onBack = { activeModulePlaceholder = null },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Calendar") {
                    CalendarScreen(
                        onBack = { activeModulePlaceholder = null },
                        onShowMessage = ::showNotice,
                        focusEventId = timelineCalendarEventId ?: pendingCalendarEventId,
                        onConsumeFocusEventId = {
                            timelineCalendarEventId = null
                            onConsumeCalendarEventId()
                        }
                    )
                } else if (moduleTitle == "Habits") {
                    HabitsScreen(
                        onBack = { activeModulePlaceholder = null },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Goals") {
                    GoalsScreen(
                        onBack = { activeModulePlaceholder = null },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Battery") {
                    BatteryScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Device Memory") {
                    MemoryScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Storage") {
                    StorageScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Network") {
                    NetworkScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Hardware & System") {
                    HardwareScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Memory Management") {
                    MemoryManagementScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "My Profile") {
                    ProfileScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "AI Models") {
                    ModelManagerScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice,
                        palette = ModelManagerThemePalette(
                            accentPrimary = colors.accentPrimary,
                            accentSecondary = colors.accentSecondary,
                            electricPurple = colors.electricPurple,
                            mutedLavender = colors.mutedLavender,
                            glassFillTop = colors.glassFillTop,
                            glassFillBottom = colors.glassFillBottom,
                            glassBorderCyan = colors.glassBorderCyan,
                            borderSubtle = colors.borderSubtle,
                            success = colors.success,
                            warning = colors.warning,
                            surfaceElevated = colors.surfaceElevated
                        ),
                        viewModel = modelManagerViewModel
                    )
                } else if (moduleTitle == "Device Dashboard" || moduleTitle == "Device Status") {
                    DeviceDashboardScreen(
                        onBack = ::popModule,
                        onOpenBattery = { openFromDashboard("Battery") },
                        onOpenMemory = { openFromDashboard("Device Memory") },
                        onOpenStorage = { openFromDashboard("Storage") },
                        onOpenNetwork = { openFromDashboard("Network") },
                        onOpenHardware = { openFromDashboard("Hardware & System") }
                    )
                } else if (moduleTitle == "Notes") {
                    NotesScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice,
                        initialNoteId = pendingNoteId,
                        onConsumeInitialNoteId = { pendingNoteId = null }
                    )
                } else if (moduleTitle == "Documents") {
                    DocumentsScreen(
                        onBack = ::popModule,
                        onShowMessage = ::showNotice,
                        onOpenPdf = { docId ->
                            activePdfInitialPage = 1
                            activePdfDocumentId = docId
                        },
                        onOpenTextPreview = { docId ->
                            activeTextPreviewDocumentId = docId
                        },
                        onOpenOcr = { docId -> activeOcrDocumentId = docId },
                        onScanNewDocument = { activeScanMode = true },
                        initialDocumentId = pendingDocumentId,
                        onConsumeInitialDocumentId = { pendingDocumentId = null }
                    )
                } else if (moduleTitle == "OCR") {
                    OcrScreen(
                        documentId = null,
                        onBack = ::popModule,
                        onSelectDocument = { docId -> activeOcrDocumentId = docId },
                        onScanNewDocument = { activeScanMode = true },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle == "Knowledge Search") {
                    KnowledgeSearchScreen(
                        onBack = ::popModule,
                        onOpenNote = { noteId ->
                            returnModuleOnBack = "Knowledge Search"
                            pendingNoteId = noteId
                            activeModulePlaceholder = "Notes"
                        },
                        onOpenDocument = { docId ->
                            returnModuleOnBack = "Knowledge Search"
                            pendingDocumentId = docId
                            activeModulePlaceholder = "Documents"
                        },
                        onOpenOcrPage = { docId, pageNumber ->
                            activePdfInitialPage = pageNumber
                            activePdfDocumentId = docId
                        },
                        onShowMessage = ::showNotice
                    )
                } else if (moduleTitle != null) {
                    ModulePlaceholderScreen(
                        title = moduleTitle,
                        onBack = { activeModulePlaceholder = null }
                    )
                } else {
                    Crossfade(
                        targetState = currentDestination,
                        animationSpec = tween(durationMillis = 220),
                        label = "tejas_destination_transition"
                    ) { destination ->
                        when (destination) {
                            TejasDestination.HOME -> HomeScreen(
                                listState = homeListState,
                                onNotificationClick = {
                                    showNotice("Notifications — Coming soon")
                                },
                                onAssistantClick = {
                                    assistantHomeEntryToken += 1L
                                    currentDestination = TejasDestination.ASSISTANT
                                },
                                onAssistantSuggestionClick = { suggestion ->
                                    when (suggestion) {
                                        "Plan my day" -> activeModulePlaceholder = "Calendar"
                                        "Set a goal" -> activeModulePlaceholder = "Goals"
                                        else -> showNotice("Focus mode — Coming soon")
                                    }
                                },
                                onQuickActionClick = { action ->
                                    if (action.opensExploreTab) {
                                        currentDestination = TejasDestination.EXPLORE
                                    } else {
                                        activeModulePlaceholder = action.label
                                    }
                                },
                                onDashboardDestinationClick = { destination ->
                                    activeModulePlaceholder = destination.routeTitle
                                }
                            )

                            TejasDestination.ASSISTANT -> AssistantScreen(
                                onShowNotice = ::showNotice,
                                activeModelLabel = assistantModelBadge,
                                homeEntryToken = assistantHomeEntryToken,
                                onOpenModelManager = {
                                    returnModuleOnBack = null
                                    activeModulePlaceholder = "AI Models"
                                },
                                onOpenCitationTarget = { target ->
                                    returnModuleOnBack = null
                                    when (target) {
                                        is KnowledgeCitationTarget.Note -> {
                                            pendingNoteId = target.noteId
                                            activeModulePlaceholder = "Notes"
                                        }
                                        is KnowledgeCitationTarget.PdfPage -> {
                                            activePdfInitialPage = target.pageNumber
                                            activePdfDocumentId = target.documentId
                                        }
                                        is KnowledgeCitationTarget.Document -> {
                                            pendingDocumentId = target.documentId
                                            activeModulePlaceholder = "Documents"
                                        }
                                    }
                                }
                            )

                            TejasDestination.EXPLORE -> ExploreScreen(
                                listState = exploreListState,
                                onModuleClick = { module ->
                                    if (module.opensAssistantTab) {
                                        currentDestination = TejasDestination.ASSISTANT
                                    } else if (module.id == "device_memory") {
                                        activeModulePlaceholder = "Device Memory"
                                    } else {
                                        activeModulePlaceholder = module.title
                                    }
                                }
                            )

                            TejasDestination.TIMELINE -> TimelineScreen(
                                onNavigate = { target ->
                                    when (target) {
                                        is TimelineNavigationTarget.NoteEditor -> {
                                            pendingNoteId = target.noteId
                                            activeModulePlaceholder = "Notes"
                                        }
                                        is TimelineNavigationTarget.PdfDocument -> {
                                            activePdfInitialPage = 1
                                            activePdfDocumentId = target.documentId
                                        }
                                        is TimelineNavigationTarget.TextDocument -> {
                                            activeTextPreviewDocumentId = target.documentId
                                        }
                                        is TimelineNavigationTarget.ExternalDocument -> Unit
                                        is TimelineNavigationTarget.OcrResult -> {
                                            activeOcrDocumentId = target.documentId
                                        }
                                        TimelineNavigationTarget.Tasks -> activeModulePlaceholder = "Tasks"
                                        TimelineNavigationTarget.Reminders -> activeModulePlaceholder = "Reminders"
                                        TimelineNavigationTarget.Habits -> activeModulePlaceholder = "Habits"
                                        TimelineNavigationTarget.Goals -> activeModulePlaceholder = "Goals"
                                        is TimelineNavigationTarget.Calendar -> {
                                            timelineCalendarEventId = target.eventId
                                            activeModulePlaceholder = "Calendar"
                                        }
                                    }
                                },
                                onShowMessage = ::showNotice
                            )

                            TejasDestination.SETTINGS -> SettingsScreen(
                                themeMode = themeMode,
                                onThemeModeChange = onThemeModeChange,
                                onOpenProfile = { activeModulePlaceholder = "My Profile" },
                                onOpenMemoryManagement = { activeModulePlaceholder = "Memory Management" },
                                activeModelSubtitle = activeModelSummary,
                                onOpenModelManager = {
                                    returnModuleOnBack = null
                                    activeModulePlaceholder = "AI Models"
                                },
                                onShowNotice = ::showNotice
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = TejasTheme.colors
    val baseColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.purpleSurface.copy(alpha = 0.55f),
                        colors.darkPurple.copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.12f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.85f, size.height * 0.12f)
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.brandCyan.copy(alpha = 0.10f),
                        colors.brandBlue.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.38f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.12f, size.height * 0.38f)
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.electricPurple.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.92f),
                    radius = size.width * 0.75f
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.5f, size.height * 0.92f)
            )
        }
        content()
    }
}
