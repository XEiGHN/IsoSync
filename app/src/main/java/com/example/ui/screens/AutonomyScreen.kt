package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AutonomyActionType
import com.example.data.AutonomyBriefing
import com.example.data.AutonomyEvent
import com.example.data.AutonomyLocalState
import com.example.data.SweepProgress
import com.example.ui.StreamState
import com.example.ui.components.IsoSyncEmptyState
import com.example.ui.components.LiveSyncBadge
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle
import java.util.Date

@Composable
fun AutonomyScreen(
    localState: AutonomyLocalState,
    sweepProgress: SweepProgress,
    eventsState: StreamState<List<AutonomyEvent>>,
    briefingsState: StreamState<List<AutonomyBriefing>>,
    undoingEventId: String?,
    vaultCount: Int,
    onToggleEngine: (Boolean) -> Unit,
    onAddWatchedFolder: (Uri) -> Unit,
    onRemoveWatchedFolder: (String, String) -> Unit,
    onRunSweepNow: () -> Unit,
    onRunAutoLinkNow: () -> Unit,
    onRefreshBriefingNow: () -> Unit,
    onUndoEvent: (AutonomyEvent) -> Unit,
    onInspectEntity: (String) -> Unit,
    onFeedback: (String) -> Unit,
    onRetrySync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some providers grant read access without persistable flags; still scan immediately.
            }
            onAddWatchedFolder(uri)
        }
    }

    val events = (eventsState as? StreamState.Success)?.data.orEmpty()
    val briefings = (briefingsState as? StreamState.Success)?.data.orEmpty()
    val latestBriefing = briefings.firstOrNull()
    val isRunning = sweepProgress is SweepProgress.Running

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 820.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        AutonomyEngineControlCard(
                            localState = localState,
                            sweepProgress = sweepProgress,
                            isRunning = isRunning,
                            onToggleEngine = onToggleEngine,
                            onRunSweepNow = onRunSweepNow,
                            onRunAutoLinkNow = onRunAutoLinkNow,
                            onWatchFolder = { folderPicker.launch(null) }
                        )
                    }
                    item {
                        WatchedFoldersCard(
                            localState = localState,
                            onWatchFolder = { folderPicker.launch(null) },
                            onRemoveFolder = onRemoveWatchedFolder
                        )
                    }
                    item {
                        ProactiveBriefingCard(
                            briefing = latestBriefing,
                            isRunning = isRunning,
                            vaultCount = vaultCount,
                            onRefresh = onRefreshBriefingNow
                        )
                    }
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        ActivityInboxHeader(events = events)
                    }
                    if (eventsState is StreamState.Loading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (eventsState is StreamState.Error) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = eventsState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onRetrySync,
                                        modifier = Modifier.testTag("autonomy_retry_sync_button")
                                    ) {
                                        Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                            }
                        }
                    } else if (events.isEmpty()) {
                        item {
                            IsoSyncEmptyState(
                                icon = Icons.Filled.AutoMode,
                                title = "Undoable Activity Inbox",
                                description = "Every auto-ingested file, schema merge/upgrade, and auto-discovered link appears here with 1-tap Undo.",
                                actionLabel = "Run Autonomous Sweep",
                                onAction = onRunSweepNow
                            )
                        }
                    } else {
                        items(events, key = { it.id }) { event ->
                            AutonomyInboxEventCard(
                                event = event,
                                isUndoing = undoingEventId == event.id,
                                onUndo = { onUndoEvent(event) },
                                onInspect = {
                                    if (event.entityId.isNotBlank() && event.parsedAction() != AutonomyActionType.BRIEFING_UPDATED) {
                                        onInspectEntity(event.entityId)
                                    } else {
                                        onFeedback("Viewing briefing details in Autonomy Hub.")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    AutonomyEngineControlCard(
                        localState = localState,
                        sweepProgress = sweepProgress,
                        isRunning = isRunning,
                        onToggleEngine = onToggleEngine,
                        onRunSweepNow = onRunSweepNow,
                        onRunAutoLinkNow = onRunAutoLinkNow,
                        onWatchFolder = { folderPicker.launch(null) }
                    )
                }

                item {
                    WatchedFoldersCard(
                        localState = localState,
                        onWatchFolder = { folderPicker.launch(null) },
                        onRemoveFolder = onRemoveWatchedFolder
                    )
                }

                item {
                    ProactiveBriefingCard(
                        briefing = latestBriefing,
                        isRunning = isRunning,
                        vaultCount = vaultCount,
                        onRefresh = onRefreshBriefingNow
                    )
                }

                item {
                    ActivityInboxHeader(events = events)
                }

                when (eventsState) {
                    is StreamState.Loading -> {
                        item {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    is StreamState.Error -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = eventsState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onRetrySync,
                                        modifier = Modifier.testTag("autonomy_retry_sync_button")
                                    ) {
                                        Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                            }
                        }
                    }

                    is StreamState.Success -> {
                        if (events.isEmpty()) {
                            item {
                                IsoSyncEmptyState(
                                    icon = Icons.Filled.AutoMode,
                                    title = "Activity Inbox Ready",
                                    description = "Point IsoSync at a folder or run an autonomous sweep. Auto-ingested records, schema merges, and concept links appear here with 1-tap Undo.",
                                    actionLabel = "Run Autonomous Sweep",
                                    onAction = onRunSweepNow
                                )
                            }
                        } else {
                            items(events, key = { it.id }) { event ->
                                AutonomyInboxEventCard(
                                    event = event,
                                    isUndoing = undoingEventId == event.id,
                                    onUndo = { onUndoEvent(event) },
                                    onInspect = {
                                        if (event.entityId.isNotBlank() && event.parsedAction() != AutonomyActionType.BRIEFING_UPDATED) {
                                            onInspectEntity(event.entityId)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun AutonomyEngineControlCard(
    localState: AutonomyLocalState,
    sweepProgress: SweepProgress,
    isRunning: Boolean,
    onToggleEngine: (Boolean) -> Unit,
    onRunSweepNow: () -> Unit,
    onRunAutoLinkNow: () -> Unit,
    onWatchFolder: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Autonomous Data Engine",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Full Auto-Commit · 30m Background + On-Open",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Switch(
                    checked = localState.engineEnabled,
                    onCheckedChange = onToggleEngine,
                    modifier = Modifier.testTag("autonomy_master_switch")
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiveSyncBadge(
                    label = if (localState.engineEnabled) "Engine Active · 30m" else "Engine Paused",
                    isError = !localState.engineEnabled
                )
                Text(
                    text = if (localState.lastSweepEpochMs > 0L) {
                        "Last sweep ${formatRelativeTimestamp(Date(localState.lastSweepEpochMs))}"
                    } else {
                        "${localState.indexedFileCount} hashes indexed"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = when (sweepProgress) {
                    is SweepProgress.Running -> sweepProgress.stage
                    is SweepProgress.Error -> sweepProgress.message
                    is SweepProgress.Completed -> sweepProgress.summary
                    SweepProgress.Idle -> localState.lastSweepSummary
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (sweepProgress is SweepProgress.Error) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isRunning) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunSweepNow,
                    enabled = !isRunning,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("run_autonomous_sweep_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_run_sweep),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Run Sweep", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRunAutoLinkNow,
                    enabled = !isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("run_auto_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Auto-Link", maxLines = 1)
                }
            }

            if (localState.watchedFolders.isEmpty()) {
                OutlinedButton(
                    onClick = onWatchFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watch_folder_cta_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreateNewFolder,
                        contentDescription = stringResource(R.string.cd_watch_folder),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Watch a Folder for Auto-Sync")
                }
            }
        }
    }
}

@Composable
private fun WatchedFoldersCard(
    localState: AutonomyLocalState,
    onWatchFolder: () -> Unit,
    onRemoveFolder: (String, String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Icon(
                        imageVector = Icons.Filled.FolderCopy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Watched Folders (${localState.watchedFolders.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(
                    onClick = onWatchFolder,
                    modifier = Modifier.testTag("add_watched_folder_button")
                ) {
                    Text("+ Watch Folder")
                }
            }

            if (localState.watchedFolders.isEmpty()) {
                Text(
                    text = "Select any device or Drive-synced folder containing .md, .txt, .json, .yaml, or .csv files. IsoSync fingerprints files with SHA-256 so only new or edited files are auto-normalized and merged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                localState.watchedFolders.forEach { folder ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${folder.lastFileCount} eligible files · " +
                                        if (folder.lastScannedMs > 0L) "scanned ${formatRelativeTimestamp(Date(folder.lastScannedMs))}"
                                        else "pending first scan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onRemoveFolder(folder.uriString, folder.displayName) }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Stop watching ${folder.displayName}",
                                    tint = MaterialTheme.colorScheme.error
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
private fun ProactiveBriefingCard(
    briefing: AutonomyBriefing?,
    isRunning: Boolean,
    vaultCount: Int,
    onRefresh: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, semantic.theoryIndigo.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = semantic.theoryIndigo,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Proactive AI Briefing",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(
                    onClick = onRefresh,
                    enabled = !isRunning && vaultCount > 0,
                    modifier = Modifier.testTag("refresh_briefing_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh")
                }
            }

            if (briefing == null) {
                Text(
                    text = if (vaultCount == 0) {
                        "Once your vault receives its first synced records, Gemini automatically generates cross-platform convergence and contradiction briefings here."
                    } else {
                        "Tap Refresh or Run Sweep to analyze your $vaultCount vault record(s) for cross-platform convergences, contradictions, and knowledge gaps."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = briefing.headline,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Analyzed ${briefing.analyzedEntityCount} entities · ${briefing.deviceLabel} · ${formatRelativeTimestamp(briefing.createdAt?.toDate())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (briefing.convergences.isNotEmpty()) {
                    BriefingSection(
                        title = "CONVERGENCES",
                        items = briefing.convergences,
                        accent = semantic.conceptEmerald
                    )
                }
                if (briefing.contradictions.isNotEmpty()) {
                    BriefingSection(
                        title = "CONTRADICTIONS & TENSIONS",
                        items = briefing.contradictions,
                        accent = MaterialTheme.colorScheme.error
                    )
                }
                if (briefing.knowledgeGaps.isNotEmpty()) {
                    BriefingSection(
                        title = "KNOWLEDGE GAPS",
                        items = briefing.knowledgeGaps,
                        accent = semantic.warningAmber
                    )
                }
                if (briefing.recommendedActions.isNotEmpty()) {
                    BriefingSection(
                        title = "RECOMMENDED NEXT ACTIONS",
                        items = briefing.recommendedActions,
                        accent = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun BriefingSection(
    title: String,
    items: List<String>,
    accent: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = MonoBadgeStyle,
            color = accent
        )
        items.forEach { item ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text("▸", style = MaterialTheme.typography.bodySmall, color = accent)
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ActivityInboxHeader(events: List<AutonomyEvent>) {
    val activeCount = events.count { !it.undone }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "UNDOABLE ACTIVITY INBOX ($activeCount ACTIVE)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Synced across devices",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun AutonomyInboxEventCard(
    event: AutonomyEvent,
    isUndoing: Boolean,
    onUndo: () -> Unit,
    onInspect: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    val action = event.parsedAction()
    val badgeColor = when {
        event.undone -> MaterialTheme.colorScheme.onSurfaceVariant
        action == AutonomyActionType.AUTO_INGEST -> MaterialTheme.colorScheme.primary
        action == AutonomyActionType.AUTO_MERGE -> semantic.conceptEmerald
        action == AutonomyActionType.AUTO_LINK -> semantic.theoryIndigo
        else -> MaterialTheme.colorScheme.secondary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !event.undone && action != AutonomyActionType.BRIEFING_UPDATED, onClick = onInspect)
            .testTag("autonomy_event_${event.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (event.undone) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (event.undone) MaterialTheme.colorScheme.outlineVariant else badgeColor.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (event.undone) "UNDONE" else action.displayName.uppercase(),
                        style = MonoBadgeStyle,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = formatRelativeTimestamp(event.createdAt?.toDate()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (event.undone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )

            if (event.detail.isNotBlank()) {
                Text(
                    text = event.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = listOfNotNull(
                        event.sourceFile.takeIf { it.isNotBlank() },
                        event.deviceLabel.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (!event.undone && action != AutonomyActionType.BRIEFING_UPDATED) {
                    TextButton(
                        onClick = onUndo,
                        enabled = !isUndoing,
                        modifier = Modifier.testTag("undo_event_${event.id}")
                    ) {
                        if (isUndoing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = stringResource(R.string.cd_undo_action),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Undo")
                        }
                    }
                } else if (event.undone) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Action undone",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
