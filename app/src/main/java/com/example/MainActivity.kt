package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AgentIntentType
import com.example.data.SourcePlatform
import com.example.data.SweepProgress
import com.example.data.currentDeviceLabel
import com.example.firebase.configureAppCheck
import com.example.firebase.performSignOut
import com.example.ui.IsoSyncViewModel
import com.example.ui.StreamState
import com.example.ui.components.LiveSyncBadge
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutonomyScreen
import com.example.ui.screens.CommandHomeScreen
import com.example.ui.screens.ConnectorsScreen
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.IsoSyncTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class IsoSyncTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    WORKSPACE(R.string.nav_workspace, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    AUTONOMY(R.string.nav_autonomy, Icons.Filled.AutoMode, Icons.Outlined.AutoMode),
    CONVERT(R.string.nav_convert, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    CONNECTORS(R.string.nav_connectors, Icons.Filled.Hub, Icons.Outlined.Hub)
}

data class PendingSharePayload(
    val text: String,
    val subject: String,
    val timestampMs: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {

    private val pendingShareState = mutableStateOf<PendingSharePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        captureShareIntent(intent)

        setContent {
            IsoSyncTheme {
                IsoSyncRoot(
                    pendingShare = pendingShareState.value,
                    onConsumeShare = { pendingShareState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShareIntent(intent)
    }

    private fun captureShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
            if (!sharedText.isNullOrEmpty()) {
                pendingShareState.value = PendingSharePayload(
                    text = sharedText,
                    subject = sharedSubject
                )
            }
        }
    }
}

@Composable
private fun IsoSyncRoot(
    pendingShare: PendingSharePayload?,
    onConsumeShare: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = currentUser!!.uid
        val displayEmail = currentUser?.email ?: currentUser?.displayName ?: "Signed in"
        key(uid) {
            IsoSyncAuthenticatedShell(
                currentUserId = uid,
                userLabel = displayEmail,
                pendingShare = pendingShare,
                onConsumeShare = onConsumeShare
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsoSyncAuthenticatedShell(
    currentUserId: String,
    userLabel: String,
    pendingShare: PendingSharePayload?,
    onConsumeShare: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: IsoSyncViewModel = viewModel(
        key = currentUserId,
        factory = IsoSyncViewModel.factory(context)
    )

    val entitiesState by viewModel.entitiesState.collectAsStateWithLifecycle()
    val connectorsState by viewModel.connectorsState.collectAsStateWithLifecycle()
    val syncLogsState by viewModel.syncLogsState.collectAsStateWithLifecycle()
    val autonomyEventsState by viewModel.autonomyEventsState.collectAsStateWithLifecycle()
    val autonomyBriefingsState by viewModel.autonomyBriefingsState.collectAsStateWithLifecycle()
    val autonomyLocalState by viewModel.autonomyLocalState.collectAsStateWithLifecycle()
    val agentMessagesState by viewModel.agentMessagesState.collectAsStateWithLifecycle()
    val microAgentState by viewModel.microAgentState.collectAsStateWithLifecycle()
    val allPersonas by viewModel.allPersonas.collectAsStateWithLifecycle()
    val activePersona by viewModel.activePersona.collectAsStateWithLifecycle()
    val availableDialogueVoices by viewModel.availableDialogueVoices.collectAsStateWithLifecycle()
    val activeDialogueVoices by viewModel.activeDialogueVoices.collectAsStateWithLifecycle()
    val sweepProgress by viewModel.sweepProgress.collectAsStateWithLifecycle()
    val undoingEventId by viewModel.undoingEventId.collectAsStateWithLifecycle()
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val converterState by viewModel.converterState.collectAsStateWithLifecycle()
    val executionState by viewModel.connectorExecutionState.collectAsStateWithLifecycle()
    val synthesisState by viewModel.synthesisState.collectAsStateWithLifecycle()
    val comparisonSynthesisState by viewModel.comparisonSynthesisState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(IsoSyncTab.HOME) }
    var showAnalyticsView by remember { mutableStateOf(false) }
    var selectedEntityId by remember { mutableStateOf<String?>(null) }
    var showAccountMenu by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = showAnalyticsView) {
        showAnalyticsView = false
    }

    LaunchedEffect(currentUserId) {
        viewModel.triggerOnOpenSweepIfDue()
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    if (pendingShare != null) {
        val inferredPlatform = remember(pendingShare.text) {
            when {
                pendingShare.text.contains("chatgpt", ignoreCase = true) -> SourcePlatform.CHATGPT
                pendingShare.text.contains("claude", ignoreCase = true) -> SourcePlatform.CLAUDE
                pendingShare.text.contains("perplexity", ignoreCase = true) -> SourcePlatform.PERPLEXITY
                pendingShare.text.contains("gemini", ignoreCase = true) -> SourcePlatform.GEMINI
                else -> SourcePlatform.MANUAL
            }
        }
        AlertDialog(
            onDismissRequest = onConsumeShare,
            title = { Text("Route Shared Content") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose how IsoSync should process this shared snippet (${inferredPlatform.displayName}):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Text(
                            text = pendingShare.text.take(280),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Button(
                        onClick = {
                            val prompt = buildString {
                                if (pendingShare.subject.isNotBlank()) {
                                    appendLine("Shared context (${pendingShare.subject}):")
                                } else {
                                    appendLine("Analyze and connect this shared snippet to my synced vault:")
                                }
                                append(pendingShare.text.take(2600))
                            }
                            showAnalyticsView = false
                            currentTab = IsoSyncTab.HOME
                            viewModel.sendAgentPrompt(prompt, AgentIntentType.QUERY)
                            onConsumeShare()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_route_discuss_agent")
                    ) {
                        Text("Discuss with ${activePersona.name}")
                    }
                    OutlinedButton(
                        onClick = {
                            showAnalyticsView = false
                            currentTab = IsoSyncTab.HOME
                            viewModel.sendAgentPrompt(pendingShare.text.take(2600), AgentIntentType.CAPTURE)
                            onConsumeShare()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_route_capture_agent")
                    ) {
                        Text("Auto-Capture via Micro Agent")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.stageExternalInput(
                                text = pendingShare.text,
                                platform = inferredPlatform,
                                sourceRef = pendingShare.subject.ifBlank { "Android Share Sheet" },
                                fromShareSheet = true
                            )
                            showAnalyticsView = false
                            currentTab = IsoSyncTab.CONVERT
                            onConsumeShare()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_route_open_converter")
                    ) {
                        Text("Open in Isomorphic Converter")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onConsumeShare) {
                    Text("Dismiss")
                }
            }
        )
    }

    val allEntities = (entitiesState as? StreamState.Success)?.data.orEmpty()
    val autonomyEvents = (autonomyEventsState as? StreamState.Success)?.data.orEmpty()
    val activeAutonomyCount = remember(autonomyEvents) { autonomyEvents.count { !it.undone } }
    val latestBriefing = (autonomyBriefingsState as? StreamState.Success)?.data?.firstOrNull()
    val defaultWatchedFolderName = autonomyLocalState.watchedFolders.firstOrNull()?.displayName ?: "IsoSync_Inbox"
    val isSweepRunning = sweepProgress is SweepProgress.Running
    val syncHasError = entitiesState is StreamState.Error || connectorsState is StreamState.Error
    val deviceLabel = remember { currentDeviceLabel() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    navigationIcon = {
                        if (showAnalyticsView) {
                            IconButton(
                                onClick = { showAnalyticsView = false },
                                modifier = Modifier.testTag("analytics_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back from Analytics"
                                )
                            }
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_isosync_icon_1795946283242),
                                contentDescription = stringResource(R.string.cd_app_emblem),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Column {
                                Text(
                                    text = if (showAnalyticsView) stringResource(R.string.nav_analytics) else stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = deviceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        Box(
                            modifier = Modifier
                                .clickable(enabled = syncHasError) { viewModel.retryCloudSync() }
                                .testTag("top_bar_sync_status_badge")
                        ) {
                            LiveSyncBadge(
                                label = if (syncHasError) "Retry Sync" else "Cloud Live",
                                isError = syncHasError
                            )
                        }
                        IconButton(
                            onClick = { showAnalyticsView = !showAnalyticsView },
                            modifier = Modifier.testTag("top_bar_analytics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Analytics,
                                contentDescription = stringResource(R.string.cd_open_analytics),
                                tint = if (showAnalyticsView) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("account_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = stringResource(R.string.action_sign_out),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = userLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {},
                                    enabled = false
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_sign_out)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showAccountMenu = false
                                        performSignOut(
                                            credentialManager = credentialManager,
                                            scope = scope
                                        )
                                    },
                                    modifier = Modifier.testTag("sign_out_menu_item")
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        IsoSyncTab.entries.forEach { tab ->
                            val selected = !showAnalyticsView && currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    showAnalyticsView = false
                                    currentTab = tab
                                },
                                icon = {
                                    if (tab == IsoSyncTab.AUTONOMY && activeAutonomyCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(
                                                        if (activeAutonomyCount > 99) "99+" else "$activeAutonomyCount"
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        IsoSyncTab.entries.forEach { tab ->
                            val selected = !showAnalyticsView && currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    showAnalyticsView = false
                                    currentTab = tab
                                },
                                icon = {
                                    if (tab == IsoSyncTab.AUTONOMY && activeAutonomyCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(
                                                        if (activeAutonomyCount > 99) "99+" else "$activeAutonomyCount"
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                        NavigationRailItem(
                            selected = showAnalyticsView,
                            onClick = { showAnalyticsView = true },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Analytics,
                                    contentDescription = stringResource(R.string.nav_analytics)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_analytics), maxLines = 1) },
                            modifier = Modifier.testTag("rail_tab_analytics")
                        )
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (showAnalyticsView) {
                        AnalyticsScreen(
                            entities = allEntities,
                            analytics = analytics,
                            selectedEntityId = selectedEntityId,
                            onSelectEntityAndInspect = { entity ->
                                selectedEntityId = entity.id
                                showAnalyticsView = false
                                currentTab = IsoSyncTab.WORKSPACE
                            }
                        )
                    } else {
                        when (currentTab) {
                            IsoSyncTab.HOME -> CommandHomeScreen(
                                analytics = analytics,
                                entities = allEntities,
                                autonomyLocalState = autonomyLocalState,
                                sweepProgress = sweepProgress,
                                latestBriefing = latestBriefing,
                                activeAutonomyCount = activeAutonomyCount,
                                messagesState = agentMessagesState,
                                microAgentState = microAgentState,
                                allPersonas = allPersonas,
                                activePersona = activePersona,
                                availableDialogueVoices = availableDialogueVoices,
                                activeDialogueVoices = activeDialogueVoices,
                                onSelectPersona = viewModel::selectPersona,
                                onSavePersonaProfile = { existingId, name, tagline, instructions, resonance, multiEntity, accent, onComplete ->
                                    viewModel.savePersonaProfile(
                                        existingId = existingId,
                                        name = name,
                                        tagline = tagline,
                                        instructionText = instructions,
                                        enableResonanceAction = resonance,
                                        enableMultiEntity = multiEntity,
                                        accentStyle = accent,
                                        onComplete = onComplete
                                    )
                                },
                                onDeletePersonaProfile = viewModel::deletePersonaProfile,
                                onToggleDialogueVoice = viewModel::toggleDialogueVoice,
                                onAddCustomDialogueVoice = viewModel::addCustomDialogueVoice,
                                onClearDialogueVoices = viewModel::clearDialogueVoices,
                                onTranslateMessage = { text -> viewModel.translateAgentMessage(text) },
                                onGenerateSessionSummary = viewModel::generateSessionSummaryDraft,
                                onSendPrompt = viewModel::sendAgentPrompt,
                                onCommitPendingCapture = {
                                    viewModel.commitPendingAgentCapture { newId ->
                                        selectedEntityId = newId
                                    }
                                },
                                onOpenPendingCaptureInConverter = {
                                    viewModel.stagePendingCaptureInConverter()
                                    currentTab = IsoSyncTab.CONVERT
                                },
                                onDismissPendingCapture = viewModel::dismissPendingAgentCapture,
                                onClearThread = viewModel::clearAgentThread,
                                onInspectEntity = { entityId ->
                                    selectedEntityId = entityId
                                    currentTab = IsoSyncTab.WORKSPACE
                                },
                                onOpenVault = { currentTab = IsoSyncTab.WORKSPACE },
                                onOpenAutonomy = { currentTab = IsoSyncTab.AUTONOMY },
                                onOpenAnalytics = { showAnalyticsView = true },
                                onOpenConverter = { currentTab = IsoSyncTab.CONVERT },
                                onSaveDirectCapture = viewModel::saveDirectCaptureFallback,
                                onRetryCloudSync = viewModel::retryCloudSync
                            )

                            IsoSyncTab.WORKSPACE -> WorkspaceScreen(
                                entitiesState = entitiesState,
                                analytics = analytics,
                                selectedEntityId = selectedEntityId,
                                synthesisState = synthesisState,
                                comparisonSynthesisState = comparisonSynthesisState,
                                onSelectEntity = { selectedEntityId = it },
                                onNavigateToConverter = { currentTab = IsoSyncTab.CONVERT },
                                onSaveEntityEdit = { entity, type, title, summary, platform, ref, claims, tags ->
                                    viewModel.updateExistingEntity(
                                        entity = entity,
                                        entityType = type,
                                        title = title,
                                        summary = summary,
                                        sourcePlatform = platform,
                                        sourceRef = ref,
                                        keyClaims = claims,
                                        tags = tags
                                    )
                                },
                                onToggleLink = { src, target -> viewModel.toggleEntityLink(src, target) },
                                onDeleteEntity = { viewModel.deleteEntity(it) },
                                onRunSynthesis = { viewModel.runCrossPlatformSynthesis(it) },
                                onResetSynthesis = { viewModel.resetSynthesis() },
                                onRunEntityComparison = { entityA, entityB ->
                                    viewModel.runEntityComparisonSynthesis(entityA, entityB)
                                },
                                onResetEntityComparison = { viewModel.resetComparisonSynthesis() },
                                onExportLogged = { fileName -> viewModel.recordDriveExport(fileName, 1) },
                                onFeedback = { viewModel.showStatusMessage(it) },
                                autonomyEnabled = autonomyLocalState.engineEnabled,
                                latestBriefing = latestBriefing,
                                activeAutonomyCount = activeAutonomyCount,
                                isSweepRunning = isSweepRunning,
                                onOpenAutonomyHub = { currentTab = IsoSyncTab.AUTONOMY },
                                onRetrySync = viewModel::retryCloudSync
                            )

                            IsoSyncTab.AUTONOMY -> AutonomyScreen(
                                localState = autonomyLocalState,
                                sweepProgress = sweepProgress,
                                eventsState = autonomyEventsState,
                                briefingsState = autonomyBriefingsState,
                                undoingEventId = undoingEventId,
                                vaultCount = allEntities.size,
                                onToggleEngine = viewModel::setAutonomyEnabled,
                                onAddWatchedFolder = viewModel::addWatchedFolder,
                                onRemoveWatchedFolder = viewModel::removeWatchedFolder,
                                onRunSweepNow = { viewModel.runAutonomousSweep() },
                                onRunAutoLinkNow = viewModel::runAutoLinkDiscoveryNow,
                                onRefreshBriefingNow = viewModel::refreshBriefingNow,
                                onUndoEvent = viewModel::undoAutonomyEvent,
                                onInspectEntity = { entityId ->
                                    selectedEntityId = entityId
                                    currentTab = IsoSyncTab.WORKSPACE
                                },
                                onFeedback = viewModel::showStatusMessage,
                                onRetrySync = viewModel::retryCloudSync
                            )

                            IsoSyncTab.CONVERT -> ConverterScreen(
                                state = converterState,
                                existingEntities = allEntities,
                                onRawInputChange = viewModel::updateConverterRawInput,
                                onPlatformChange = viewModel::updateConverterPlatform,
                                onSourceRefChange = viewModel::updateConverterSourceRef,
                                onStageExternal = { text, platform, ref ->
                                    viewModel.stageExternalInput(text, platform, ref, fromShareSheet = false)
                                },
                                onRunAiNormalize = viewModel::runIsomorphicNormalization,
                                onQuickManualDraft = viewModel::createQuickManualDraft,
                                onUpdateDraft = viewModel::updateDraftPreview,
                                onCommitDraft = {
                                    viewModel.commitDraftToVault { newId ->
                                        selectedEntityId = newId
                                        currentTab = IsoSyncTab.WORKSPACE
                                    }
                                },
                                onClearBuffer = viewModel::clearConverterBuffer,
                                onFeedback = viewModel::showStatusMessage
                            )

                            IsoSyncTab.CONNECTORS -> ConnectorsScreen(
                                connectorsState = connectorsState,
                                syncLogsState = syncLogsState,
                                entities = allEntities,
                                executionState = executionState,
                                onSaveConnector = viewModel::saveConnector,
                                onDeleteConnector = viewModel::deleteConnector,
                                onExecuteConnectorSync = viewModel::executeConnectorSync,
                                onImportToConverter = { text, platform, ref ->
                                    viewModel.stageExternalInput(text, platform, ref, fromShareSheet = false)
                                    currentTab = IsoSyncTab.CONVERT
                                    viewModel.showStatusMessage("Loaded \"$ref\" into Isomorphic Converter.")
                                },
                                onRecordDriveExport = viewModel::recordDriveExport,
                                onFeedback = viewModel::showStatusMessage,
                                defaultWatchedFolderName = defaultWatchedFolderName
                            )
                        }
                    }
                }
            }
        }
    }
}
