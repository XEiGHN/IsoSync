package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.EntityType
import com.example.data.KnowledgeEntity
import com.example.data.SourcePlatform
import com.example.ui.WorkspaceAnalytics
import com.example.ui.theme.LocalIsoSyncColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConceptLinkGraphCard(
    entities: List<KnowledgeEntity>,
    selectedEntityId: String?,
    onSelectEntity: (KnowledgeEntity) -> Unit,
    canvasHeight: Dp = 230.dp,
    modifier: Modifier = Modifier
) {
    val semantic = LocalIsoSyncColors.current
    val visibleNodes = remember(entities) { entities.take(18) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val projectColor = semantic.projectCyan
    val theoryColor = semantic.theoryIndigo
    val conceptColor = semantic.conceptEmerald
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val primaryGlow = MaterialTheme.colorScheme.primary
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLowest

    val nodePositions = remember(visibleNodes, canvasSize) {
        if (visibleNodes.isEmpty() || canvasSize.width == 0 || canvasSize.height == 0) {
            emptyList()
        } else {
            val cx = canvasSize.width / 2f
            val cy = canvasSize.height / 2f
            val maxRadius = min(cx, cy) * 0.74f
            visibleNodes.mapIndexed { index, entity ->
                val ringFactor = when {
                    visibleNodes.size == 1 -> 0f
                    index == 0 && visibleNodes.size > 4 -> 0.12f
                    index % 2 == 0 -> 0.92f
                    else -> 0.56f
                }
                val angle = (2.0 * PI * index / visibleNodes.size.coerceAtLeast(1)) - PI / 2.0
                val x = cx + (maxRadius * ringFactor * cos(angle)).toFloat()
                val y = cy + (maxRadius * ringFactor * sin(angle)).toFloat()
                entity to Offset(x, y)
            }
        }
    }

    val selectedEntity = remember(visibleNodes, selectedEntityId) {
        visibleNodes.firstOrNull { it.id == selectedEntityId }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                        imageVector = Icons.Outlined.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Isomorphic Concept Graph",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${visibleNodes.size} nodes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            if (visibleNodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(surfaceBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Normalize projects, theories, or concepts to populate your cross-platform link topology.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .background(surfaceBg)
                        .testTag("concept_graph_canvas")
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(nodePositions) {
                            detectTapGestures { tapOffset ->
                                val hit = nodePositions.minByOrNull { (_, pos) ->
                                    hypot(tapOffset.x - pos.x, tapOffset.y - pos.y)
                                }
                                if (hit != null && hypot(tapOffset.x - hit.second.x, tapOffset.y - hit.second.y) <= 56f) {
                                    onSelectEntity(hit.first)
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxR = min(size.width, size.height) * 0.37f

                        // Orbital reference rings
                        drawCircle(
                            color = gridColor.copy(alpha = 0.35f),
                            radius = maxR,
                            center = center,
                            style = Stroke(width = 1.5f)
                        )
                        drawCircle(
                            color = gridColor.copy(alpha = 0.22f),
                            radius = maxR * 0.56f,
                            center = center,
                            style = Stroke(width = 1.5f)
                        )

                        val posById = nodePositions.associate { it.first.id to it.second }

                        // Draw edges between linked entities
                        nodePositions.forEach { (entity, start) ->
                            entity.linkedEntityIds.forEach { targetId ->
                                val end = posById[targetId] ?: return@forEach
                                if (entity.id < targetId) {
                                    val isHighlighted = selectedEntityId == entity.id || selectedEntityId == targetId
                                    drawLine(
                                        color = if (isHighlighted) primaryGlow.copy(alpha = 0.9f)
                                        else gridColor.copy(alpha = 0.7f),
                                        start = start,
                                        end = end,
                                        strokeWidth = if (isHighlighted) 3.5f else 1.8f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        // Draw nodes
                        nodePositions.forEach { (entity, pos) ->
                            val nodeColor = when (entity.parsedType()) {
                                EntityType.PROJECT -> projectColor
                                EntityType.THEORY -> theoryColor
                                EntityType.CONCEPT -> conceptColor
                            }
                            val isSelected = entity.id == selectedEntityId
                            val isNeighbor = selectedEntity != null &&
                                (entity.id in selectedEntity.linkedEntityIds || selectedEntity.id in entity.linkedEntityIds)
                            val radius = when {
                                isSelected -> 17f
                                isNeighbor -> 13f
                                else -> 10.5f
                            }

                            if (isSelected) {
                                drawCircle(
                                    color = nodeColor.copy(alpha = 0.28f),
                                    radius = radius * 1.9f,
                                    center = pos
                                )
                            }
                            drawCircle(
                                color = nodeColor,
                                radius = radius,
                                center = pos
                            )
                            drawCircle(
                                color = surfaceBg,
                                radius = radius * 0.42f,
                                center = pos
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LegendDot(label = "Project", color = projectColor)
                        LegendDot(label = "Theory", color = theoryColor)
                        LegendDot(label = "Concept", color = conceptColor)
                    }
                    Text(
                        text = selectedEntity?.title ?: "Tap a node to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PlatformDistributionCard(
    analytics: WorkspaceAnalytics,
    modifier: Modifier = Modifier
) {
    val semantic = LocalIsoSyncColors.current
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        semantic.theoryIndigo,
        semantic.conceptEmerald,
        semantic.warningAmber,
        MaterialTheme.colorScheme.error,
        MaterialTheme.colorScheme.onSurfaceVariant
    )
    val sortedPlatforms = remember(analytics.platformCounts) {
        analytics.platformCounts.entries.sortedByDescending { it.value }
    }
    val total = analytics.totalEntities.coerceAtLeast(1)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Cross-Platform Source Distribution",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(14.dp))

            if (sortedPlatforms.isEmpty()) {
                Text(
                    text = "No platform sources ingested yet. Import from Gemini, ChatGPT, Claude, Drive, or Custom APIs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    Box(
                        modifier = Modifier.size(110.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val strokeWidth = 18f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth)
                            )
                            var startAngle = -90f
                            sortedPlatforms.forEachIndexed { idx, (_, count) ->
                                val sweep = (count.toFloat() / total.toFloat()) * 360f
                                drawArc(
                                    color = palette[idx % palette.size],
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 2f).coerceAtLeast(2f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${analytics.activePlatforms}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "SOURCES",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sortedPlatforms.forEachIndexed { idx, (platform, count) ->
                            val color = palette[idx % palette.size]
                            val ratio = count.toFloat() / total.toFloat()
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = platform.displayName,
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
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = color,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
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
fun DeviceContinuityCard(
    deviceCounts: Map<String, Int>,
    currentDevice: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Multi-Device Sync Continuity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Active endpoint: $currentDevice",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (deviceCounts.isEmpty()) {
                Text(
                    text = "Records created on your Galaxy phones and tablets appear here with live device provenance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                deviceCounts.entries.sortedByDescending { it.value }.forEach { (device, count) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = device,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$count synced",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
