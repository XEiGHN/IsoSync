package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.KnowledgeEntity
import com.example.ui.SynthesisState
import com.example.ui.components.EntityTypeBadge
import com.example.ui.components.PlatformChipBadge
import com.example.ui.components.ResonanceMessageView
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntityCompareScreen(
    entityA: KnowledgeEntity,
    entityB: KnowledgeEntity,
    comparisonState: SynthesisState,
    onClose: () -> Unit,
    onToggleLink: () -> Unit,
    onRunComparison: () -> Unit,
    onResetComparison: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val semantic = LocalIsoSyncColors.current
    val isLinked = entityB.id in entityA.linkedEntityIds

    val sharedTags = remember(entityA.tags, entityB.tags) {
        entityA.tags.map { it.lowercase() }.toSet()
            .intersect(entityB.tags.map { it.lowercase() }.toSet())
            .sorted()
    }
    val uniqueTagsA = remember(entityA.tags, sharedTags) {
        entityA.tags.map { it.lowercase() }.filterNot { it in sharedTags }.distinct().sorted()
    }
    val uniqueTagsB = remember(entityB.tags, sharedTags) {
        entityB.tags.map { it.lowercase() }.filterNot { it in sharedTags }.distinct().sorted()
    }

    LaunchedEffect(entityA.id, entityB.id) {
        onResetComparison()
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("entity_compare_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isSideBySide = maxWidth >= 780.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("compare_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Close comparison view"
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CompareArrows,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Cross-Platform Compare",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${entityA.parsedPlatform().displayName} vs. ${entityB.parsedPlatform().displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onToggleLink,
                        modifier = Modifier.testTag("compare_toggle_link_button")
                    ) {
                        Icon(
                            imageVector = if (isLinked) Icons.Filled.LinkOff else Icons.Filled.Link,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isLinked) "Unlink" else "Link", maxLines = 1)
                    }
                }

                // Shared vs Unique Tags Overlap Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "TAG OVERLAP (${sharedTags.size} SHARED)",
                            style = MonoBadgeStyle,
                            color = semantic.conceptEmerald
                        )
                        if (sharedTags.isEmpty()) {
                            Text(
                                text = "No overlapping tags yet — run AI Cross-Compare below to uncover hidden semantic bridges.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sharedTags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = semantic.conceptEmerald.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, semantic.conceptEmerald.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantic.conceptEmerald,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Adaptive Side-by-Side (Tablet) or Stacked (Phone) Record Cards
                if (isSideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CompareEntityCard(
                            label = "RECORD A",
                            entity = entityA,
                            uniqueTags = uniqueTagsA,
                            modifier = Modifier.weight(1f)
                        )
                        CompareEntityCard(
                            label = "RECORD B",
                            entity = entityB,
                            uniqueTags = uniqueTagsB,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    CompareEntityCard(
                        label = "RECORD A",
                        entity = entityA,
                        uniqueTags = uniqueTagsA,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CompareEntityCard(
                        label = "RECORD B",
                        entity = entityB,
                        uniqueTags = uniqueTagsB,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // AI Cross-Compare Synthesis Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Gemini AI Cross-Compare",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Analyze convergences, contradictions, and unification paths across both records.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = onRunComparison,
                            enabled = comparisonState !is SynthesisState.Loading && comparisonState !is SynthesisState.Streaming,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_entity_comparison_button")
                        ) {
                            if (comparisonState is SynthesisState.Loading || comparisonState is SynthesisState.Streaming) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Comparing Records…")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CompareArrows,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Run AI Cross-Compare")
                            }
                        }

                        when (comparisonState) {
                            is SynthesisState.Streaming -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                                ) {
                                    ResonanceMessageView(
                                        text = comparisonState.text,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            is SynthesisState.Success -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                                ) {
                                    ResonanceMessageView(
                                        text = comparisonState.text,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            is SynthesisState.Error -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = comparisonState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            else -> Unit
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompareEntityCard(
    label: String,
    entity: KnowledgeEntity,
    uniqueTags: List<String>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                Text(
                    text = "$label · v${entity.schemaVersion}",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EntityTypeBadge(entity.parsedType())
                    PlatformChipBadge(entity.parsedPlatform())
                }
            }

            Text(
                text = entity.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = entity.summary.ifBlank { "No summary recorded." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (entity.keyClaims.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "KEY CLAIMS (${entity.keyClaims.size})",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                entity.keyClaims.take(5).forEach { claim ->
                    Text(
                        text = "▸ $claim",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (uniqueTags.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "UNIQUE TAGS",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uniqueTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
