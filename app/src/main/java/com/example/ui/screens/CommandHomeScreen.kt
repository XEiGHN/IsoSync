package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AgentIntentType
import com.example.data.AgentMessage
import com.example.data.AgentMessageRole
import com.example.data.AgentOrbitalState
import com.example.data.AutonomyBriefing
import com.example.data.AutonomyLocalState
import com.example.data.IsomorphicDraft
import com.example.data.KnowledgeEntity
import com.example.data.PersonaAccentStyle
import com.example.data.PersonaProfile
import com.example.data.SweepProgress
import com.example.ui.MicroAgentUiState
import com.example.ui.StreamState
import com.example.ui.WorkspaceAnalytics
import com.example.ui.components.EntityTypeBadge
import com.example.ui.components.IsoOrbitalAgentCore
import com.example.ui.components.ResonanceMessageView
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle

private data class QuickAgentAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val isCaptureToggle: Boolean = false,
    val isSessionSummary: Boolean = false,
    val prompt: String = "",
    val forcedIntent: AgentIntentType? = null
)

private val QUICK_AGENT_ACTIONS = listOf(
    QuickAgentAction(
        id = "synthesize",
        label = "Synthesize Vault",
        icon = Icons.Filled.AutoAwesome,
        prompt = "Synthesize my synced vault: summarize my active projects, core theories, and highest-leverage cross-platform links.",
        forcedIntent = AgentIntentType.QUERY
    ),
    QuickAgentAction(
        id = "capture",
        label = "Capture Idea",
        icon = Icons.Filled.AddCircleOutline,
        isCaptureToggle = true
    ),
    QuickAgentAction(
        id = "session_log",
        label = "Save Session Log",
        icon = Icons.Filled.Description,
        isSessionSummary = true
    ),
    QuickAgentAction(
        id = "sweep",
        label = "Run Folder Sweep",
        icon = Icons.Filled.Sync,
        prompt = "Run folder sweep",
        forcedIntent = AgentIntentType.AUTONOMY_ACTION
    ),
    QuickAgentAction(
        id = "autolink",
        label = "Auto-Link Graph",
        icon = Icons.Filled.Link,
        prompt = "Auto-link concepts across my vault",
        forcedIntent = AgentIntentType.AUTONOMY_ACTION
    ),
    QuickAgentAction(
        id = "briefing",
        label = "Refresh Briefing",
        icon = Icons.Filled.Refresh,
        prompt = "Refresh intelligence briefing",
        forcedIntent = AgentIntentType.AUTONOMY_ACTION
    ),
    QuickAgentAction(
        id = "explain",
        label = "Explain Schema",
        icon = Icons.Filled.School,
        prompt = "Explain IsoSync's isomorphic schema, watched folders, and undoable autonomy workflow.",
        forcedIntent = AgentIntentType.ONBOARDING
    )
)

@Composable
fun CommandHomeScreen(
    analytics: WorkspaceAnalytics,
    entities: List<KnowledgeEntity>,
    autonomyLocalState: AutonomyLocalState,
    sweepProgress: SweepProgress,
    latestBriefing: AutonomyBriefing?,
    activeAutonomyCount: Int,
    messagesState: StreamState<List<AgentMessage>>,
    microAgentState: MicroAgentUiState,
    allPersonas: List<PersonaProfile>,
    activePersona: PersonaProfile,
    availableDialogueVoices: List<String>,
    activeDialogueVoices: List<String>,
    onSelectPersona: (String) -> Unit,
    onSavePersonaProfile: (
        existingId: String?,
        name: String,
        tagline: String,
        instructionText: String,
        enableResonanceAction: Boolean,
        enableMultiEntity: Boolean,
        accentStyle: PersonaAccentStyle,
        onComplete: (String?) -> Unit
    ) -> Unit,
    onDeletePersonaProfile: (PersonaProfile) -> Unit,
    onToggleDialogueVoice: (String) -> Unit,
    onAddCustomDialogueVoice: (String) -> Unit,
    onClearDialogueVoices: () -> Unit,
    onTranslateMessage: (String) -> Unit,
    onGenerateSessionSummary: () -> Unit,
    onSendPrompt: (String, AgentIntentType?) -> Unit,
    onCommitPendingCapture: () -> Unit,
    onOpenPendingCaptureInConverter: () -> Unit,
    onDismissPendingCapture: () -> Unit,
    onClearThread: () -> Unit,
    onInspectEntity: (String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenAutonomy: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenConverter: () -> Unit,
    onSaveDirectCapture: (String) -> Unit = {},
    onRetryCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var captureMode by remember { mutableStateOf(false) }
    var showPersonaStudio by remember { mutableStateOf(false) }
    var showAddVoiceDialog by remember { mutableStateOf(false) }
    var newVoiceInput by remember { mutableStateOf("") }
    var showPhoneToolsDrawer by remember { mutableStateOf(false) }

    val messages = (messagesState as? StreamState.Success)?.data.orEmpty()
    val entityById = remember(entities) { entities.associateBy { it.id } }

    val effectiveOrbitalState = when {
        sweepProgress is SweepProgress.Running -> AgentOrbitalState.EXECUTING_ACTION
        else -> microAgentState.orbitalState
    }
    val effectiveStatusDetail = when (sweepProgress) {
        is SweepProgress.Running -> sweepProgress.stage
        else -> microAgentState.statusDetail
    }
    val isBusy = effectiveOrbitalState == AgentOrbitalState.THINKING ||
        effectiveOrbitalState == AgentOrbitalState.STREAMING ||
        effectiveOrbitalState == AgentOrbitalState.EXECUTING_ACTION

    fun handleSend() {
        val clean = inputText.trim()
        if (clean.isEmpty() || isBusy) return
        val forced = if (captureMode) AgentIntentType.CAPTURE else null
        inputText = ""
        captureMode = false
        onSendPrompt(clean, forced)
    }

    fun handleQuickAction(action: QuickAgentAction) {
        when {
            action.isCaptureToggle -> captureMode = !captureMode
            action.isSessionSummary -> if (!isBusy) onGenerateSessionSummary()
            !isBusy -> {
                captureMode = false
                onSendPrompt(action.prompt, action.forcedIntent)
            }
        }
    }

    if (showPersonaStudio) {
        PersonaStudioDialog(
            allPersonas = allPersonas,
            activePersonaId = activePersona.id,
            onSelectPersona = onSelectPersona,
            onSavePersona = onSavePersonaProfile,
            onDeletePersona = onDeletePersonaProfile,
            onDismiss = { showPersonaStudio = false }
        )
    }

    if (showAddVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showAddVoiceDialog = false },
            title = { Text("Add Dialogue Voice") },
            text = {
                OutlinedTextField(
                    value = newVoiceInput,
                    onValueChange = { newVoiceInput = it.take(28) },
                    label = { Text("Voice or AI Name") },
                    placeholder = { Text("e.g., Jay, Copilot, DeepSeek") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomDialogueVoice(newVoiceInput)
                        newVoiceInput = ""
                        showAddVoiceDialog = false
                    },
                    enabled = newVoiceInput.isNotBlank()
                ) {
                    Text("Add Voice")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddVoiceDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        val isWide = maxWidth >= 820.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Left Pane: Orbital Command Deck, Persona Switcher, Voices, Vitals & Quick Launchpad
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OrbitalHeroCard(
                        orbitalState = effectiveOrbitalState,
                        activePersona = activePersona,
                        statusDetail = effectiveStatusDetail,
                        watchedFoldersCount = autonomyLocalState.watchedFolders.size,
                        latestBriefing = latestBriefing,
                        compact = false
                    )

                    PersonaSwitcherBar(
                        allPersonas = allPersonas,
                        activePersona = activePersona,
                        onSelectPersona = onSelectPersona,
                        onOpenStudio = { showPersonaStudio = true }
                    )

                    if (activePersona.enableMultiEntity) {
                        DialogueVoicesBar(
                            availableVoices = availableDialogueVoices,
                            activeVoices = activeDialogueVoices,
                            onToggleVoice = onToggleDialogueVoice,
                            onAddVoiceClick = { showAddVoiceDialog = true },
                            onClearVoices = onClearDialogueVoices
                        )
                    }

                    CommandTelemetryGrid(
                        analytics = analytics,
                        activeAutonomyCount = activeAutonomyCount,
                        onOpenVault = onOpenVault,
                        onOpenAnalytics = onOpenAnalytics,
                        onOpenAutonomy = onOpenAutonomy,
                        onOpenConverter = onOpenConverter
                    )

                    QuickActionsWrapBlock(
                        captureMode = captureMode,
                        isBusy = isBusy,
                        onActionClick = ::handleQuickAction
                    )
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Right Pane: Full-height Synced Micro Agent Thread + Command Bar
                Column(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight()
                ) {
                    ThreadHeaderBar(
                        activePersonaName = activePersona.name,
                        messageCount = messages.size,
                        onClearThread = onClearThread
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    AgentThreadList(
                        messagesState = messagesState,
                        messages = messages,
                        entityById = entityById,
                        activePersona = activePersona,
                        microAgentState = microAgentState,
                        isBusy = isBusy,
                        onTranslateMessage = onTranslateMessage,
                        onInspectEntity = onInspectEntity,
                        onCommitPendingCapture = onCommitPendingCapture,
                        onOpenPendingCaptureInConverter = onOpenPendingCaptureInConverter,
                        onDismissPendingCapture = onDismissPendingCapture,
                        onRetry = { retryPrompt ->
                            onSendPrompt(retryPrompt, microAgentState.lastIntentForRetry)
                        },
                        onSaveDirectCapture = onSaveDirectCapture,
                        onRetryCloudSync = onRetryCloudSync,
                        modifier = Modifier.weight(1f)
                    )

                    CommandInputDock(
                        inputText = inputText,
                        onInputChange = { inputText = it.take(3000) },
                        activePersona = activePersona,
                        activeVoicesCount = activeDialogueVoices.size,
                        captureMode = captureMode,
                        onToggleCaptureMode = { captureMode = !captureMode },
                        isBusy = isBusy,
                        onSend = ::handleSend
                    )
                }
            }
        } else {
            // Streamlined Phone-First Layout: 1 Pinned Compact Header + Collapsible Tools Drawer + 70%+ Chat Canvas + Pinned Quick-Action Strip + Input Dock
            Column(modifier = Modifier.fillMaxSize()) {
                CompactPhoneCommandHeader(
                    orbitalState = effectiveOrbitalState,
                    activePersona = activePersona,
                    allPersonas = allPersonas,
                    statusDetail = effectiveStatusDetail,
                    latestBriefing = latestBriefing,
                    messageCount = messages.size,
                    activeVoicesCount = activeDialogueVoices.size,
                    toolsExpanded = showPhoneToolsDrawer,
                    onSelectPersona = onSelectPersona,
                    onOpenPersonaStudio = { showPersonaStudio = true },
                    onToggleTools = { showPhoneToolsDrawer = !showPhoneToolsDrawer },
                    onClearThread = onClearThread
                )

                // Collapsible Tools & Vitals Drawer (collapsed by default so chat owns the screen)
                AnimatedVisibility(
                    visible = showPhoneToolsDrawer,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompactVitalsRow(
                                analytics = analytics,
                                activeAutonomyCount = activeAutonomyCount,
                                onOpenVault = onOpenVault,
                                onOpenAnalytics = onOpenAnalytics,
                                onOpenAutonomy = onOpenAutonomy
                            )

                            if (activePersona.enableMultiEntity) {
                                DialogueVoicesBar(
                                    availableVoices = availableDialogueVoices,
                                    activeVoices = activeDialogueVoices,
                                    onToggleVoice = onToggleDialogueVoice,
                                    onAddVoiceClick = { showAddVoiceDialog = true },
                                    onClearVoices = onClearDialogueVoices
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = latestBriefing?.headline?.takeIf { it.isNotBlank() }
                                        ?: "${autonomyLocalState.watchedFolders.size} watched folder(s) · ${analytics.totalEntities} synced records",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(onClick = onOpenAutonomy)
                                )
                                TextButton(
                                    onClick = {
                                        showPhoneToolsDrawer = false
                                        showPersonaStudio = true
                                    },
                                    modifier = Modifier.testTag("open_persona_studio_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Tune,
                                        contentDescription = stringResource(R.string.cd_open_persona_studio),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Profiles", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Dedicated Conversation Canvas (70%+ of phone screen height)
                AgentThreadList(
                    messagesState = messagesState,
                    messages = messages,
                    entityById = entityById,
                    activePersona = activePersona,
                    microAgentState = microAgentState,
                    isBusy = isBusy,
                    onTranslateMessage = onTranslateMessage,
                    onInspectEntity = onInspectEntity,
                    onCommitPendingCapture = onCommitPendingCapture,
                    onOpenPendingCaptureInConverter = onOpenPendingCaptureInConverter,
                    onDismissPendingCapture = onDismissPendingCapture,
                    onRetry = { retryPrompt ->
                        onSendPrompt(retryPrompt, microAgentState.lastIntentForRetry)
                    },
                    onSaveDirectCapture = onSaveDirectCapture,
                    onRetryCloudSync = onRetryCloudSync,
                    modifier = Modifier.weight(1f)
                )

                // Pinned Slim Quick-Action Strip directly above the input dock
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QUICK_AGENT_ACTIONS.forEach { action ->
                                if (action.isCaptureToggle) {
                                    FilterChip(
                                        selected = captureMode,
                                        onClick = { handleQuickAction(action) },
                                        label = { Text(action.label, maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = action.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("agent_chip_${action.id}")
                                    )
                                } else {
                                    AssistChip(
                                        onClick = { handleQuickAction(action) },
                                        enabled = !isBusy,
                                        label = { Text(action.label, maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = action.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("agent_chip_${action.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                CommandInputDock(
                    inputText = inputText,
                    onInputChange = { inputText = it.take(3000) },
                    activePersona = activePersona,
                    activeVoicesCount = activeDialogueVoices.size,
                    captureMode = captureMode,
                    onToggleCaptureMode = { captureMode = !captureMode },
                    isBusy = isBusy,
                    onSend = ::handleSend
                )
            }
        }
    }
}

@Composable
private fun CompactPhoneCommandHeader(
    orbitalState: AgentOrbitalState,
    activePersona: PersonaProfile,
    allPersonas: List<PersonaProfile>,
    statusDetail: String,
    latestBriefing: AutonomyBriefing?,
    messageCount: Int,
    activeVoicesCount: Int,
    toolsExpanded: Boolean,
    onSelectPersona: (String) -> Unit,
    onOpenPersonaStudio: () -> Unit,
    onToggleTools: () -> Unit,
    onClearThread: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    val personaAccent = when (activePersona.parsedAccent()) {
        PersonaAccentStyle.CYAN -> MaterialTheme.colorScheme.primary
        PersonaAccentStyle.INDIGO -> semantic.theoryIndigo
        PersonaAccentStyle.EMERALD -> semantic.conceptEmerald
    }
    var personaMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("command_home_orbital_hero")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IsoOrbitalAgentCore(
                state = orbitalState,
                coreSize = 44.dp,
                accentStyle = activePersona.parsedAccent()
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = personaAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, personaAccent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .clickable { personaMenuExpanded = true }
                            .testTag("phone_persona_dropdown_trigger")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = activePersona.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = personaAccent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = if (personaMenuExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = "Switch identity profile",
                                tint = personaAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = personaMenuExpanded,
                        onDismissRequest = { personaMenuExpanded = false }
                    ) {
                        allPersonas.forEach { profile ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (profile.id == activePersona.id) FontWeight.Bold else FontWeight.Normal
                                        )
                                        if (profile.tagline.isNotBlank()) {
                                            Text(
                                                text = profile.tagline,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                },
                                leadingIcon = {
                                    if (profile.id == activePersona.id) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null
                                        )
                                    }
                                },
                                onClick = {
                                    personaMenuExpanded = false
                                    onSelectPersona(profile.id)
                                },
                                modifier = Modifier.testTag("persona_chip_${profile.id}")
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Manage Profiles & Drive Import") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                personaMenuExpanded = false
                                onOpenPersonaStudio()
                            }
                        )
                    }
                }

                Text(
                    text = if (orbitalState != AgentOrbitalState.IDLE) {
                        statusDetail
                    } else {
                        latestBriefing?.headline?.takeIf { it.isNotBlank() } ?: statusDetail
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleTools,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_command_tools_button")
            ) {
                if (activeVoicesCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge { Text("$activeVoicesCount") }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Toggle vitals and dialogue voices",
                            tint = if (toolsExpanded) personaAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Toggle vitals and dialogue voices",
                        tint = if (toolsExpanded) personaAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (messageCount > 0) {
                IconButton(
                    onClick = onClearThread,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("clear_agent_thread_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_agent_thread),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonaSwitcherBar(
    allPersonas: List<PersonaProfile>,
    activePersona: PersonaProfile,
    onSelectPersona: (String) -> Unit,
    onOpenStudio: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ACTIVE IDENTITY PROFILE",
                style = MonoBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onOpenStudio,
                modifier = Modifier.testTag("open_persona_studio_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = stringResource(R.string.cd_open_persona_studio),
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Profiles & Drive Import", style = MaterialTheme.typography.labelSmall)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            allPersonas.forEach { profile ->
                FilterChip(
                    selected = profile.id == activePersona.id,
                    onClick = { onSelectPersona(profile.id) },
                    label = { Text(profile.name, maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    modifier = Modifier.testTag("persona_chip_${profile.id}")
                )
            }
        }
    }
}

@Composable
private fun DialogueVoicesBar(
    availableVoices: List<String>,
    activeVoices: List<String>,
    onToggleVoice: (String) -> Unit,
    onAddVoiceClick: () -> Unit,
    onClearVoices: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (activeVoices.isEmpty()) {
                        "MULTI-ENTITY DIALOGUE VOICES (OPTIONAL)"
                    } else {
                        "COORDINATING ${activeVoices.size} VOICE(S)"
                    },
                    style = MonoBadgeStyle,
                    color = if (activeVoices.isEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            if (activeVoices.isNotEmpty()) {
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onClearVoices)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            availableVoices.forEach { voice ->
                FilterChip(
                    selected = voice in activeVoices,
                    onClick = { onToggleVoice(voice) },
                    label = { Text(voice, maxLines = 1) },
                    modifier = Modifier.testTag("dialogue_voice_$voice")
                )
            }
            AssistChip(
                onClick = onAddVoiceClick,
                label = { Text("Voice", maxLines = 1) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add custom dialogue voice",
                        modifier = Modifier.size(15.dp)
                    )
                },
                modifier = Modifier.testTag("add_dialogue_voice_chip")
            )
        }
    }
}

@Composable
private fun OrbitalHeroCard(
    orbitalState: AgentOrbitalState,
    activePersona: PersonaProfile,
    statusDetail: String,
    watchedFoldersCount: Int,
    latestBriefing: AutonomyBriefing?,
    compact: Boolean
) {
    val semantic = LocalIsoSyncColors.current
    val personaAccent = when (activePersona.parsedAccent()) {
        PersonaAccentStyle.CYAN -> MaterialTheme.colorScheme.primary
        PersonaAccentStyle.INDIGO -> semantic.theoryIndigo
        PersonaAccentStyle.EMERALD -> semantic.conceptEmerald
    }
    val accent = when (orbitalState) {
        AgentOrbitalState.IDLE, AgentOrbitalState.STREAMING -> personaAccent
        AgentOrbitalState.THINKING -> semantic.theoryIndigo
        AgentOrbitalState.EXECUTING_ACTION, AgentOrbitalState.SUCCESS -> semantic.conceptEmerald
        AgentOrbitalState.ERROR -> MaterialTheme.colorScheme.error
    }

    val atmosphericBrush = Brush.radialGradient(
        colors = listOf(
            accent.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.surfaceContainer
        )
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("command_home_orbital_hero")
    ) {
        Box(modifier = Modifier.background(atmosphericBrush)) {
            if (compact) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    IsoOrbitalAgentCore(
                        state = orbitalState,
                        coreSize = 68.dp,
                        accentStyle = activePersona.parsedAccent()
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = activePersona.name.uppercase(),
                                style = MonoBadgeStyle,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "· ${orbitalState.statusText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = statusDetail,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = latestBriefing?.headline?.takeIf { it.isNotBlank() }
                                ?: activePersona.tagline.ifBlank { "$watchedFoldersCount watched folder(s) · Synced in real time" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IsoOrbitalAgentCore(
                        state = orbitalState,
                        coreSize = 116.dp,
                        accentStyle = activePersona.parsedAccent()
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${activePersona.name.uppercase()} · ${orbitalState.statusText.uppercase()}",
                            style = MonoBadgeStyle,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = activePersona.tagline.ifBlank { "IsoSync Command Center" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (latestBriefing != null && latestBriefing.headline.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Briefing: ${latestBriefing.headline}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactVitalsRow(
    analytics: WorkspaceAnalytics,
    activeAutonomyCount: Int,
    onOpenVault: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenAutonomy: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VitalShortcutPill(
            icon = Icons.Filled.Layers,
            label = "${analytics.totalEntities} Vault",
            accent = MaterialTheme.colorScheme.primary,
            onClick = onOpenVault,
            modifier = Modifier
                .weight(1f)
                .testTag("home_vital_vault")
        )
        VitalShortcutPill(
            icon = Icons.Filled.Analytics,
            label = "${analytics.totalLinks} Links",
            accent = semantic.theoryIndigo,
            onClick = onOpenAnalytics,
            modifier = Modifier
                .weight(1f)
                .testTag("home_vital_analytics")
        )
        VitalShortcutPill(
            icon = Icons.Filled.AutoMode,
            label = if (activeAutonomyCount > 0) "$activeAutonomyCount Inbox" else "Autonomy",
            accent = semantic.conceptEmerald,
            onClick = onOpenAutonomy,
            modifier = Modifier
                .weight(1f)
                .testTag("home_vital_autonomy")
        )
    }
}

@Composable
private fun CommandTelemetryGrid(
    analytics: WorkspaceAnalytics,
    activeAutonomyCount: Int,
    onOpenVault: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenAutonomy: () -> Unit,
    onOpenConverter: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VitalShortcutPill(
                icon = Icons.Filled.Layers,
                label = "${analytics.totalEntities} Entities",
                accent = MaterialTheme.colorScheme.primary,
                onClick = onOpenVault,
                modifier = Modifier.weight(1f)
            )
            VitalShortcutPill(
                icon = Icons.Filled.Analytics,
                label = "Analytics (${analytics.totalLinks})",
                accent = semantic.theoryIndigo,
                onClick = onOpenAnalytics,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VitalShortcutPill(
                icon = Icons.Filled.AutoMode,
                label = "Autonomy ($activeAutonomyCount)",
                accent = semantic.conceptEmerald,
                onClick = onOpenAutonomy,
                modifier = Modifier.weight(1f)
            )
            VitalShortcutPill(
                icon = Icons.Filled.AutoAwesome,
                label = "Converter",
                accent = MaterialTheme.colorScheme.primary,
                onClick = onOpenConverter,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun VitalShortcutPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActionsWrapBlock(
    captureMode: Boolean,
    isBusy: Boolean,
    onActionClick: (QuickAgentAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "QUICK MICRO AGENT COMMANDS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QUICK_AGENT_ACTIONS.forEach { action ->
                if (action.isCaptureToggle) {
                    FilterChip(
                        selected = captureMode,
                        onClick = { onActionClick(action) },
                        label = { Text(action.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                } else {
                    AssistChip(
                        onClick = { onActionClick(action) },
                        enabled = !isBusy,
                        label = { Text(action.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreadHeaderBar(
    activePersonaName: String,
    messageCount: Int,
    onClearThread: () -> Unit,
    compactPadding: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compactPadding) 2.dp else 16.dp,
                vertical = if (compactPadding) 2.dp else 10.dp
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${activePersonaName.uppercase()} THREAD ($messageCount)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (messageCount > 0) {
            TextButton(
                onClick = onClearThread,
                modifier = Modifier.testTag("clear_agent_thread_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = stringResource(R.string.cd_clear_agent_thread),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Clear")
            }
        }
    }
}

@Composable
private fun AgentThreadList(
    messagesState: StreamState<List<AgentMessage>>,
    messages: List<AgentMessage>,
    entityById: Map<String, KnowledgeEntity>,
    activePersona: PersonaProfile,
    microAgentState: MicroAgentUiState,
    isBusy: Boolean,
    onTranslateMessage: (String) -> Unit,
    onInspectEntity: (String) -> Unit,
    onCommitPendingCapture: () -> Unit,
    onOpenPendingCaptureInConverter: () -> Unit,
    onDismissPendingCapture: () -> Unit,
    onRetry: (String) -> Unit,
    onSaveDirectCapture: (String) -> Unit,
    onRetryCloudSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    val isNearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total == 0 || lastVisible >= total - 3
        }
    }

    // Jump to latest when a new turn starts, completes, or produces a draft — without fighting upward scrolling during streaming
    LaunchedEffect(
        messages.size,
        microAgentState.inFlightUserPrompt,
        microAgentState.pendingCapture != null,
        microAgentState.errorMessage != null
    ) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0 && (messages.isNotEmpty() || microAgentState.inFlightUserPrompt != null || microAgentState.pendingCapture != null)) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LaunchedEffect(microAgentState.streamingReplyText.length / 80) {
        if (microAgentState.streamingReplyText.isNotEmpty() && isNearBottom) {
            val total = listState.layoutInfo.totalItemsCount
            if (total > 0) {
                listState.animateScrollToItem(total - 1)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (messagesState) {
            is StreamState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }

            is StreamState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onRetryCloudSync,
                                modifier = Modifier.testTag("agent_thread_retry_sync_button")
                            ) {
                                Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }

            is StreamState.Success -> {
                if (messages.isEmpty() &&
                    microAgentState.inFlightUserPrompt == null &&
                    microAgentState.streamingReplyText.isEmpty() &&
                    !isBusy
                ) {
                    item { EmptyAgentPromptCard(activePersona = activePersona) }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        AgentMessageBubble(
                            message = msg,
                            entityById = entityById,
                            isBusy = isBusy,
                            onTranslateMessage = onTranslateMessage,
                            onInspectEntity = onInspectEntity
                        )
                    }
                }
            }
        }

        // Optimistic user bubble while turn is in flight (not yet persisted to Firestore so failures don't leave duplicates)
        val inFlightPrompt = microAgentState.inFlightUserPrompt
        if (!inFlightPrompt.isNullOrBlank()) {
            item(key = "in_flight_user_prompt") {
                OptimisticUserBubble(content = inFlightPrompt)
            }
        }

        if (microAgentState.streamingReplyText.isNotEmpty() ||
            microAgentState.orbitalState == AgentOrbitalState.THINKING ||
            microAgentState.orbitalState == AgentOrbitalState.EXECUTING_ACTION
        ) {
            item(key = "streaming_agent_bubble") {
                StreamingAgentBubble(
                    activePersonaName = activePersona.name,
                    orbitalState = microAgentState.orbitalState,
                    statusDetail = microAgentState.statusDetail,
                    streamingText = microAgentState.streamingReplyText
                )
            }
        }

        val pendingDraft = microAgentState.pendingCapture
        if (pendingDraft != null) {
            item(key = "inline_capture_preview") {
                InlineCapturePreviewCard(
                    draft = pendingDraft,
                    isCommitting = microAgentState.isCommittingCapture,
                    onCommit = onCommitPendingCapture,
                    onOpenInConverter = onOpenPendingCaptureInConverter,
                    onDismiss = onDismissPendingCapture
                )
            }
        }

        val err = microAgentState.errorMessage
        if (err != null) {
            item(key = "agent_error_retry") {
                AgentErrorRetryCard(
                    message = err,
                    retryPrompt = microAgentState.lastPromptForRetry,
                    failedCaptureRawText = microAgentState.failedCaptureRawText,
                    onRetry = onRetry,
                    onSaveDirectCapture = onSaveDirectCapture
                )
            }
        }
    }
}

@Composable
private fun OptimisticUserBubble(content: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = 16.dp,
                bottomEnd = 4.dp
            ),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "YOU · SENDING",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun EmptyAgentPromptCard(activePersona: PersonaProfile) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${activePersona.name} is tuned to your synced vault",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Converse across your Gemini, ChatGPT, Claude, and Drive records, switch profiles at the top, tap Translate on any reply for plain operational steps, or pick a Quick Action below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgentMessageBubble(
    message: AgentMessage,
    entityById: Map<String, KnowledgeEntity>,
    isBusy: Boolean,
    onTranslateMessage: (String) -> Unit,
    onInspectEntity: (String) -> Unit
) {
    val isUser = message.parsedRole() == AgentMessageRole.USER
    val semantic = LocalIsoSyncColors.current
    val containerColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val borderColor = if (isUser) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val speakerLabel = if (isUser) {
        "YOU"
    } else {
        val personaPrefix = message.personaName.ifBlank { "ORBITAL AGENT" }.uppercase()
        "$personaPrefix · ${message.parsedIntent().badgeLabel.uppercase()}"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = speakerLabel,
                        style = MonoBadgeStyle,
                        color = if (isUser) MaterialTheme.colorScheme.primary else semantic.conceptEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRelativeTimestamp(message.createdAt?.toDate()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isUser) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    ResonanceMessageView(
                        text = message.content,
                        bodyStyle = MaterialTheme.typography.bodyMedium,
                        bodyColor = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (message.actionSummary.isNotBlank()) {
                                "${message.actionSummary} · ${message.deviceLabel}"
                            } else {
                                message.deviceLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!message.personaName.startsWith("Translate")) {
                            TextButton(
                                onClick = { onTranslateMessage(message.content) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("translate_msg_${message.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = stringResource(R.string.cd_translate_message),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Translate", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                val validCitations = message.referencedEntityIds.mapNotNull { id -> entityById[id] }
                if (validCitations.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        validCitations.forEach { entity ->
                            AssistChip(
                                onClick = { onInspectEntity(entity.id) },
                                label = {
                                    Text(
                                        text = entity.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Hub,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.testTag("agent_citation_${entity.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAgentBubble(
    activePersonaName: String,
    orbitalState: AgentOrbitalState,
    statusDetail: String,
    streamingText: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(0.96f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${activePersonaName.uppercase()} · ${orbitalState.statusText.uppercase()}",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (streamingText.isNotBlank()) {
                ResonanceMessageView(
                    text = streamingText,
                    bodyStyle = MaterialTheme.typography.bodyMedium,
                    bodyColor = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(
                    text = statusDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InlineCapturePreviewCard(
    draft: IsomorphicDraft,
    isCommitting: Boolean,
    onCommit: () -> Unit,
    onOpenInConverter: () -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    AnimatedVisibility(visible = true, enter = fadeIn()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.5.dp, semantic.conceptEmerald.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("agent_capture_preview_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EntityTypeBadge(draft.entityType)
                        Text(
                            text = "ISOMORPHIC CAPTURE · ${(draft.confidence * 100).toInt()}%",
                            style = MonoBadgeStyle,
                            color = semantic.conceptEmerald
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isCommitting,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss capture preview",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = draft.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = draft.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (draft.keyClaims.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        draft.keyClaims.take(3).forEach { claim ->
                            Text(
                                text = "• $claim",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCommit,
                        enabled = !isCommitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("agent_commit_capture_button")
                    ) {
                        if (isCommitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Saving…")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Commit to Vault", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenInConverter,
                        enabled = !isCommitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("agent_open_converter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Converter", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentErrorRetryCard(
    message: String,
    retryPrompt: String?,
    failedCaptureRawText: String?,
    onRetry: (String) -> Unit,
    onSaveDirectCapture: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!failedCaptureRawText.isNullOrBlank()) {
                    TextButton(
                        onClick = { onSaveDirectCapture(failedCaptureRawText) },
                        modifier = Modifier.testTag("agent_save_direct_draft_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Save Direct Draft", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
                if (!retryPrompt.isNullOrBlank()) {
                    TextButton(
                        onClick = { onRetry(retryPrompt) },
                        modifier = Modifier.testTag("agent_retry_prompt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandInputDock(
    inputText: String,
    onInputChange: (String) -> Unit,
    activePersona: PersonaProfile,
    activeVoicesCount: Int,
    captureMode: Boolean,
    onToggleCaptureMode: () -> Unit,
    isBusy: Boolean,
    onSend: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (captureMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(semantic.conceptEmerald.copy(alpha = 0.12f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CAPTURE MODE · Input will auto-normalize into a Vault draft",
                        style = MonoBadgeStyle,
                        color = semantic.conceptEmerald
                    )
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onToggleCaptureMode)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            when {
                                captureMode -> "Describe an idea, theory, or note to capture…"
                                activeVoicesCount > 0 -> "Speak with ${activePersona.name} ($activeVoicesCount voices active)…"
                                else -> "Ask ${activePersona.name}, type \"Translate\", or run a sweep…"
                            }
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_home_input")
                )
                IconButton(
                    onClick = onSend,
                    enabled = inputText.isNotBlank() && !isBusy,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("command_home_send_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_agent_prompt),
                            tint = if (captureMode) semantic.conceptEmerald else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
