package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.KnowledgeEntity
import com.example.data.currentDeviceLabel
import com.example.ui.WorkspaceAnalytics
import com.example.ui.components.ConceptLinkGraphCard
import com.example.ui.components.DeviceContinuityCard
import com.example.ui.components.PlatformDistributionCard
import com.example.ui.components.TelemetryKpiCard
import com.example.ui.theme.LocalIsoSyncColors

@Composable
fun AnalyticsScreen(
    entities: List<KnowledgeEntity>,
    analytics: WorkspaceAnalytics,
    selectedEntityId: String?,
    onSelectEntityAndInspect: (KnowledgeEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalIsoSyncColors.current
    val totalSafe = analytics.totalEntities.coerceAtLeast(1).toFloat()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Cross-Platform Analytics & Graph",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Live schema integrity, source diversity, concept graph connectivity, and multi-device sync provenance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryKpiCard(
                        title = "Total Vault",
                        value = "${analytics.totalEntities}",
                        subtitle = "Canonical records",
                        icon = Icons.Filled.Layers,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryKpiCard(
                        title = "Graph Density",
                        value = "${analytics.totalLinks}",
                        subtitle = if (analytics.totalEntities > 0) {
                            "${"%.1f".format(analytics.totalLinks.toDouble() / analytics.totalEntities)} links/node"
                        } else {
                            "0 links/node"
                        },
                        icon = Icons.Filled.Hub,
                        accentColor = semantic.theoryIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryKpiCard(
                        title = "Avg Match",
                        value = if (analytics.totalEntities > 0) "${(analytics.averageConfidence * 100).toInt()}%" else "—",
                        subtitle = "Isomorphic fidelity",
                        icon = Icons.Filled.Analytics,
                        accentColor = semantic.conceptEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryKpiCard(
                        title = "Connectors",
                        value = "${analytics.healthyConnectors}/${analytics.totalConnectors}",
                        subtitle = "Healthy bridges",
                        icon = Icons.Filled.CloudDone,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                ConceptLinkGraphCard(
                    entities = entities,
                    selectedEntityId = selectedEntityId,
                    onSelectEntity = onSelectEntityAndInspect,
                    canvasHeight = 290.dp
                )
            }

            item {
                PlatformDistributionCard(analytics = analytics)
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Entity Architecture Composition",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        CompositionMeterRow(
                            label = "Projects",
                            count = analytics.projectCount,
                            ratio = analytics.projectCount / totalSafe,
                            color = semantic.projectCyan
                        )
                        CompositionMeterRow(
                            label = "Theories",
                            count = analytics.theoryCount,
                            ratio = analytics.theoryCount / totalSafe,
                            color = semantic.theoryIndigo
                        )
                        CompositionMeterRow(
                            label = "Concepts",
                            count = analytics.conceptCount,
                            ratio = analytics.conceptCount / totalSafe,
                            color = semantic.conceptEmerald
                        )
                    }
                }
            }

            item {
                DeviceContinuityCard(
                    deviceCounts = analytics.deviceCounts,
                    currentDevice = currentDeviceLabel()
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun CompositionMeterRow(
    label: String,
    count: Int,
    ratio: Float,
    color: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$count (${(ratio * 100).toInt()}%)",
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }
}
