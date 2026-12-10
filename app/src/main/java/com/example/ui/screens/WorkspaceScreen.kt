package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AutonomyBriefing
import com.example.data.EntityType
import com.example.data.KnowledgeEntity
import com.example.data.SourcePlatform
import com.example.ui.StreamState
import com.example.ui.SynthesisState
import com.example.ui.WorkspaceAnalytics
import com.example.ui.components.ConceptLinkGraphCard
import com.example.ui.components.EntityTypeBadge
import com.example.ui.components.IsoSyncEmptyState
import com.example.ui.components.PlatformChipBadge
import com.example.ui.components.TelemetryKpiCard
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.LocalIsoSyncColors

@Composable
fun WorkspaceScreen(
    entitiesState: StreamState<List<KnowledgeEntity>>,
    analytics: WorkspaceAnalytics,
    selectedEntityId: String?,
    synthesisState: SynthesisState,
    comparisonSynthesisState: SynthesisState,
    onSelectEntity: (String?) -> Unit,
    onNavigateToConverter: () -> Unit,
    onSaveEntityEdit: (
        KnowledgeEntity,
        EntityType,
        String,
        String,
        SourcePlatform,
        String,
        List<String>,
        List<String>
    ) -> Unit,
    onToggleLink: (KnowledgeEntity, KnowledgeEntity) -> Unit,
    onDeleteEntity: (KnowledgeEntity) -> Unit,
    onRunSynthesis: (KnowledgeEntity) -> Unit,
    onResetSynthesis: () -> Unit,
    onRunEntityComparison: (KnowledgeEntity, KnowledgeEntity) -> Unit,
    onResetEntityComparison: () -> Unit,
    onExportLogged: (String) -> Unit,
    onFeedback: (String) -> Unit,
    autonomyEnabled: Boolean = true,
    latestBriefing: AutonomyBriefing? = null,
    activeAutonomyCount: Int = 0,
    isSweepRunning: Boolean = false,
    onOpenAutonomyHub: () -> Unit = {},
    onRetrySync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<EntityType?>(null) }
    var selectedPlatformFilter by remember { mutableStateOf<SourcePlatform?>(null) }
    var showGraphPreview by remember { mutableStateOf(true) }
    var comparePartnerId by remember(selectedEntityId) { mutableStateOf<String?>(null) }

    val allEntities = (entitiesState as? StreamState.Success)?.data.orEmpty()
    val filteredEntities = remember(allEntities, searchQuery, selectedTypeFilter, selectedPlatformFilter) {
        val q = searchQuery.trim().lowercase()
        allEntities.filter { entity ->
            val typeOk = selectedTypeFilter == null || entity.parsedType() == selectedTypeFilter
            val platformOk = selectedPlatformFilter == null || entity.parsedPlatform() == selectedPlatformFilter
            val queryOk = q.isEmpty() ||
                entity.title.lowercase().contains(q) ||
                entity.summary.lowercase().contains(q) ||
                entity.tags.any { it.lowercase().contains(q) } ||
                entity.sourceRef.lowercase().contains(q)
            typeOk && platformOk && queryOk
        }
    }

    val selectedEntity = remember(allEntities, selectedEntityId) {
        allEntities.firstOrNull { it.id == selectedEntityId }
    }
    val comparePartner = remember(allEntities, comparePartnerId) {
        allEntities.firstOrNull { it.id == comparePartnerId }
    }

    if (selectedEntity != null && comparePartner != null && selectedEntity.id != comparePartner.id) {
        EntityCompareScreen(
            entityA = selectedEntity,
            entityB = comparePartner,
            comparisonState = comparisonSynthesisState,
            onClose = {
                comparePartnerId = null
                onResetEntityComparison()
            },
            onToggleLink = { onToggleLink(selectedEntity, comparePartner) },
            onRunComparison = { onRunEntityComparison(selectedEntity, comparePartner) },
            onResetComparison = onResetEntityComparison,
            modifier = modifier
        )
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 780.dp

        if (!isTwoPane && selectedEntity != null) {
            EntityDetailPane(
                entity = selectedEntity,
                allEntities = allEntities,
                synthesisState = synthesisState,
                showBackNavigation = true,
                onClose = { onSelectEntity(null) },
                onSelectEntity = { onSelectEntity(it.id) },
                onSaveEdit = { type, title, summary, platform, ref, claims, tags ->
                    onSaveEntityEdit(selectedEntity, type, title, summary, platform, ref, claims, tags)
                },
                onToggleLink = { target -> onToggleLink(selectedEntity, target) },
                onCompareWith = { partner -> comparePartnerId = partner.id },
                onDelete = {
                    onDeleteEntity(selectedEntity)
                    onSelectEntity(null)
                },
                onRunSynthesis = { onRunSynthesis(selectedEntity) },
                onResetSynthesis = onResetSynthesis,
                onExportLogged = onExportLogged,
                onFeedback = onFeedback
            )
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(if (isTwoPane) 0.48f else 1f)
                        .fillMaxHeight()
                ) {
                    WorkspaceListPane(
                        entitiesState = entitiesState,
                        allEntities = allEntities,
                        filteredEntities = filteredEntities,
                        analytics = analytics,
                        selectedEntityId = selectedEntityId,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        selectedTypeFilter = selectedTypeFilter,
                        onSelectTypeFilter = { selectedTypeFilter = it },
                        selectedPlatformFilter = selectedPlatformFilter,
                        onSelectPlatformFilter = { selectedPlatformFilter = it },
                        showGraphPreview = showGraphPreview,
                        onToggleGraphPreview = { showGraphPreview = !showGraphPreview },
                        onSelectEntity = { onSelectEntity(it.id) },
                        onNavigateToConverter = onNavigateToConverter,
                        autonomyEnabled = autonomyEnabled,
                        latestBriefing = latestBriefing,
                        activeAutonomyCount = activeAutonomyCount,
                        isSweepRunning = isSweepRunning,
                        onOpenAutonomyHub = onOpenAutonomyHub,
                        onRetrySync = onRetrySync
                    )

                    FloatingActionButton(
                        onClick = onNavigateToConverter,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .testTag("workspace_ingest_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Ingest and normalize new record"
                        )
                    }
                }

                if (isTwoPane) {
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(
                        modifier = Modifier
                            .weight(0.52f)
                            .fillMaxHeight()
                    ) {
                        if (selectedEntity != null) {
                            EntityDetailPane(
                                entity = selectedEntity,
                                allEntities = allEntities,
                                synthesisState = synthesisState,
                                showBackNavigation = false,
                                onClose = { onSelectEntity(null) },
                                onSelectEntity = { onSelectEntity(it.id) },
                                onSaveEdit = { type, title, summary, platform, ref, claims, tags ->
                                    onSaveEntityEdit(selectedEntity, type, title, summary, platform, ref, claims, tags)
                                },
                                onToggleLink = { target -> onToggleLink(selectedEntity, target) },
                                onCompareWith = { partner -> comparePartnerId = partner.id },
                                onDelete = {
                                    onDeleteEntity(selectedEntity)
                                    onSelectEntity(null)
                                },
                                onRunSynthesis = { onRunSynthesis(selectedEntity) },
                                onResetSynthesis = onResetSynthesis,
                                onExportLogged = onExportLogged,
                                onFeedback = onFeedback
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                IsoSyncEmptyState(
                                    icon = Icons.Outlined.AutoAwesome,
                                    title = "Select a Canonical Record",
                                    description = "Tap any project, theory, concept, or graph node on the left to inspect its isomorphic JSON/Markdown/YAML schema, compare records side-by-side, and run cross-platform Gemini synthesis.",
                                    actionLabel = "Ingest New Source",
                                    onAction = onNavigateToConverter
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
private fun WorkspaceListPane(
    entitiesState: StreamState<List<KnowledgeEntity>>,
    allEntities: List<KnowledgeEntity>,
    filteredEntities: List<KnowledgeEntity>,
    analytics: WorkspaceAnalytics,
    selectedEntityId: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedTypeFilter: EntityType?,
    onSelectTypeFilter: (EntityType?) -> Unit,
    selectedPlatformFilter: SourcePlatform?,
    onSelectPlatformFilter: (SourcePlatform?) -> Unit,
    showGraphPreview: Boolean,
    onToggleGraphPreview: () -> Unit,
    onSelectEntity: (KnowledgeEntity) -> Unit,
    onNavigateToConverter: () -> Unit,
    autonomyEnabled: Boolean,
    latestBriefing: AutonomyBriefing?,
    activeAutonomyCount: Int,
    isSweepRunning: Boolean,
    onOpenAutonomyHub: () -> Unit,
    onRetrySync: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Autonomy Pulse Banner
        item {
            AutonomyPulseBanner(
                autonomyEnabled = autonomyEnabled,
                latestBriefing = latestBriefing,
                activeAutonomyCount = activeAutonomyCount,
                isSweepRunning = isSweepRunning,
                onClick = onOpenAutonomyHub
            )
        }

        // KPI Telemetry Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryKpiCard(
                    title = "Entities",
                    value = "${analytics.totalEntities}",
                    subtitle = "${analytics.projectCount}P · ${analytics.theoryCount}T · ${analytics.conceptCount}C",
                    icon = Icons.Filled.Layers,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TelemetryKpiCard(
                    title = "Links",
                    value = "${analytics.totalLinks}",
                    subtitle = "${analytics.activePlatforms} AI sources",
                    icon = Icons.Filled.Link,
                    accentColor = semantic.theoryIndigo,
                    modifier = Modifier.weight(1f)
                )
                TelemetryKpiCard(
                    title = "Consistency",
                    value = if (analytics.totalEntities > 0) "${(analytics.averageConfidence * 100).toInt()}%" else "Live",
                    subtitle = "${analytics.healthyConnectors}/${analytics.totalConnectors} bridges",
                    icon = Icons.Filled.CloudDone,
                    accentColor = semantic.conceptEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Interactive Concept Graph Card
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "KNOWLEDGE TOPOLOGY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = showGraphPreview,
                        onClick = onToggleGraphPreview,
                        label = { Text(if (showGraphPreview) "Hide Graph" else "Show Graph") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Hub,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
                if (showGraphPreview) {
                    ConceptLinkGraphCard(
                        entities = allEntities,
                        selectedEntityId = selectedEntityId,
                        onSelectEntity = onSelectEntity,
                        canvasHeight = 200.dp
                    )
                }
            }
        }

        // Search + Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.cd_search)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = stringResource(R.string.cd_clear_search)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { onSelectTypeFilter(null) },
                        label = { Text("All (${allEntities.size})") }
                    )
                    EntityType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedTypeFilter == type,
                            onClick = {
                                onSelectTypeFilter(if (selectedTypeFilter == type) null else type)
                            },
                            label = { Text(type.displayName) },
                            modifier = Modifier.testTag("filter_type_${type.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourcePlatform.entries.forEach { platform ->
                        FilterChip(
                            selected = selectedPlatformFilter == platform,
                            onClick = {
                                onSelectPlatformFilter(if (selectedPlatformFilter == platform) null else platform)
                            },
                            label = { Text(platform.displayName) }
                        )
                    }
                }
            }
        }

        when (entitiesState) {
            is StreamState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            is StreamState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = entitiesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onRetrySync,
                                modifier = Modifier.testTag("workspace_retry_sync_button")
                            ) {
                                Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }

            is StreamState.Success -> {
                if (filteredEntities.isEmpty()) {
                    item {
                        IsoSyncEmptyState(
                            icon = Icons.Outlined.AutoAwesome,
                            title = if (allEntities.isEmpty()) {
                                "Your Unified Vault Is Ready"
                            } else {
                                "No Matching Records"
                            },
                            description = if (allEntities.isEmpty()) {
                                "Capture insights from Gemini, ChatGPT, Claude, Google Drive, or custom APIs using the Isomorphic Converter to sync them in real time across your devices."
                            } else {
                                "Try clearing your search or platform filter to view all ${allEntities.size} synced records."
                            },
                            actionLabel = if (allEntities.isEmpty()) "Open Isomorphic Converter" else null,
                            onAction = if (allEntities.isEmpty()) onNavigateToConverter else null
                        )
                    }
                } else {
                    items(filteredEntities, key = { it.id }) { entity ->
                        KnowledgeEntityCard(
                            entity = entity,
                            isSelected = entity.id == selectedEntityId,
                            onClick = { onSelectEntity(entity) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutonomyPulseBanner(
    autonomyEnabled: Boolean,
    latestBriefing: AutonomyBriefing?,
    activeAutonomyCount: Int,
    isSweepRunning: Boolean,
    onClick: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    val accent = when {
        isSweepRunning -> MaterialTheme.colorScheme.primary
        autonomyEnabled -> semantic.conceptEmerald
        else -> MaterialTheme.colorScheme.outline
    }
    val statusLabel = when {
        isSweepRunning -> "AUTONOMY SWEEPING…"
        autonomyEnabled -> "AUTONOMY ENGINE LIVE · 30M + ON-OPEN"
        else -> "AUTONOMY PAUSED"
    }
    val headlineText = latestBriefing?.headline?.takeIf { it.isNotBlank() }
        ?: "Watch a folder to auto-collect, merge & link cross-platform AI files."

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workspace_autonomy_pulse_card")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isSweepRunning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.5.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.AutoMode,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Text(
                    text = headlineText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeAutonomyCount > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${activeAutonomyCount.coerceAtMost(99)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open Autonomy Hub",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun KnowledgeEntityCard(
    entity: KnowledgeEntity,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entity_card_${entity.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EntityTypeBadge(entity.parsedType())
                    PlatformChipBadge(entity.parsedPlatform())
                }
                Text(
                    text = "v${entity.schemaVersion} · ${(entity.isomorphicConfidence * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = entity.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (entity.summary.isNotBlank()) {
                Text(
                    text = entity.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entity.keyClaims.size} claims · ${entity.linkedEntityIds.size} links",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${entity.sourceDevice.ifBlank { "Cloud" }} · ${formatRelativeTimestamp(entity.updatedAt?.toDate())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
