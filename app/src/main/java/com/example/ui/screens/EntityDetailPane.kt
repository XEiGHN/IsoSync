package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EntityType
import com.example.data.IsomorphicFormat
import com.example.data.IsomorphicFormatter
import com.example.data.KnowledgeEntity
import com.example.data.SourcePlatform
import com.example.ui.SynthesisState
import com.example.ui.components.EntityTypeBadge
import com.example.ui.components.PlatformChipBadge
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.components.writeTextToDocumentUri
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntityDetailPane(
    entity: KnowledgeEntity,
    allEntities: List<KnowledgeEntity>,
    synthesisState: SynthesisState,
    showBackNavigation: Boolean,
    onClose: () -> Unit,
    onSelectEntity: (KnowledgeEntity) -> Unit,
    onSaveEdit: (
        EntityType,
        String,
        String,
        SourcePlatform,
        String,
        List<String>,
        List<String>
    ) -> Unit,
    onToggleLink: (KnowledgeEntity) -> Unit,
    onCompareWith: (KnowledgeEntity) -> Unit,
    onDelete: () -> Unit,
    onRunSynthesis: () -> Unit,
    onResetSynthesis: () -> Unit,
    onExportLogged: (String) -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (showBackNavigation) {
        BackHandler(onBack = onClose)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFormat by remember(entity.id) { mutableStateOf(IsomorphicFormat.CANONICAL_JSON) }
    var isEditing by remember(entity.id) { mutableStateOf(false) }
    var showLinkDialog by remember(entity.id) { mutableStateOf(false) }
    var showComparePicker by remember(entity.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember(entity.id) { mutableStateOf(false) }

    // Editable fields
    var editType by remember(entity.id, isEditing) { mutableStateOf(entity.parsedType()) }
    var editTitle by remember(entity.id, isEditing) { mutableStateOf(entity.title) }
    var editSummary by remember(entity.id, isEditing) { mutableStateOf(entity.summary) }
    var editPlatform by remember(entity.id, isEditing) { mutableStateOf(entity.parsedPlatform()) }
    var editSourceRef by remember(entity.id, isEditing) { mutableStateOf(entity.sourceRef) }
    var editClaimsText by remember(entity.id, isEditing) { mutableStateOf(entity.keyClaims.joinToString("\n")) }
    var editTagsText by remember(entity.id, isEditing) { mutableStateOf(entity.tags.joinToString(", ")) }

    LaunchedEffect(entity.id) {
        onResetSynthesis()
    }

    val linkedEntities = remember(entity.linkedEntityIds, allEntities) {
        val idSet = entity.linkedEntityIds.toSet()
        allEntities.filter { it.id in idSet }
    }

    val formattedPayload = remember(entity, selectedFormat, linkedEntities) {
        IsomorphicFormatter.formatEntity(entity, selectedFormat, linkedEntities)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = writeTextToDocumentUri(context, uri, formattedPayload)
                res.fold(
                    onSuccess = { name -> onExportLogged(name) },
                    onFailure = { err -> onFeedback(err.localizedMessage ?: "Export failed.") }
                )
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showBackNavigation) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_close_detail)
                            )
                        }
                    }
                    EntityTypeBadge(entity.parsedType())
                    PlatformChipBadge(entity.parsedPlatform())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (allEntities.size > 1) {
                        IconButton(
                            onClick = { showComparePicker = true },
                            modifier = Modifier.testTag("detail_compare_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CompareArrows,
                                contentDescription = stringResource(R.string.cd_compare_records),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier.testTag("detail_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit entity",
                            tint = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (isEditing) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Edit Canonical Record",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EntityType.entries.forEach { t ->
                                FilterChip(
                                    selected = editType == t,
                                    onClick = { editType = t },
                                    label = { Text(t.displayName) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it.take(160) },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editSummary,
                            onValueChange = { editSummary = it.take(2000) },
                            label = { Text("Executive Summary") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editSourceRef,
                            onValueChange = { editSourceRef = it.take(300) },
                            label = { Text("Source Reference (Drive doc / URL / Session)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editClaimsText,
                            onValueChange = { editClaimsText = it },
                            label = { Text("Key Claims (one per line)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editTagsText,
                            onValueChange = { editTagsText = it },
                            label = { Text("Tags (comma separated)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { isEditing = false }) {
                                Text("Cancel")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (editTitle.isNotBlank()) {
                                        val claims = editClaimsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                        val tags = editTagsText.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                                        onSaveEdit(
                                            editType,
                                            editTitle,
                                            editSummary,
                                            editPlatform,
                                            editSourceRef,
                                            claims,
                                            tags
                                        )
                                        isEditing = false
                                    }
                                },
                                modifier = Modifier.testTag("detail_save_edit_button")
                            ) {
                                Text("Save & Sync")
                            }
                        }
                    }
                }
            } else {
                // Read-mode header & summary
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "v${entity.schemaVersion} · ${(entity.isomorphicConfidence * 100).toInt()}% match · ${entity.sourceDevice.ifBlank { "Synced" }} · ${formatRelativeTimestamp(entity.updatedAt?.toDate())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entity.sourceRef.isNotBlank()) {
                        Text(
                            text = "Ref: ${entity.sourceRef}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = entity.summary.ifBlank { "No summary recorded." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (entity.keyClaims.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "KEY CLAIMS & AXIOMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            entity.keyClaims.forEach { claim ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "▸",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = claim,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        if (entity.tags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entity.tags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Linked Concepts section
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Cross-Platform Concept Links (${linkedEntities.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(
                            onClick = { showLinkDialog = true },
                            modifier = Modifier.testTag("manage_links_button")
                        ) {
                            Text("Manage")
                        }
                    }

                    if (linkedEntities.isEmpty()) {
                        Text(
                            text = "No linked concepts yet. Link related projects or theories to strengthen cross-platform synthesis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            linkedEntities.forEach { target ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.clickable { onSelectEntity(target) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        EntityTypeBadge(target.parsedType())
                                        Text(
                                            text = target.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Isomorphic Format Switcher & Drive Export
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Isomorphic Format Inspector",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IsomorphicFormat.entries.forEach { format ->
                            FilterChip(
                                selected = selectedFormat == format,
                                onClick = { selectedFormat = format },
                                label = { Text(format.label) },
                                modifier = Modifier.testTag("format_chip_${format.name.lowercase()}")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = formattedPayload,
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyTextToClipboard(context, entity.title, formattedPayload)
                                onFeedback("Copied ${selectedFormat.label} to clipboard.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_format_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_payload),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        Button(
                            onClick = {
                                val slug = entity.title.lowercase()
                                    .replace(Regex("[^a-z0-9]+"), "_")
                                    .trim('_')
                                    .ifEmpty { "isosync_record" }
                                exportLauncher.launch("${slug}.${selectedFormat.extension}")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_drive_record_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = stringResource(R.string.cd_export_drive),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Save to Drive")
                        }
                    }
                }
            }

            // Cross-Platform AI Synthesis Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Gemini Cross-Platform Synthesis",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "Compare this record with linked concepts across platforms to detect isomorphic bridges, tensions, and next steps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onRunSynthesis,
                        enabled = synthesisState !is SynthesisState.Loading && synthesisState !is SynthesisState.Streaming,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_synthesis_button")
                    ) {
                        if (synthesisState is SynthesisState.Loading || synthesisState is SynthesisState.Streaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Synthesizing…")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Synthesize Across Linked Concepts")
                        }
                    }

                    when (synthesisState) {
                        is SynthesisState.Streaming -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest
                            ) {
                                Text(
                                    text = synthesisState.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        is SynthesisState.Success -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = synthesisState.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        is SynthesisState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = synthesisState.message,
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

    if (showLinkDialog) {
        val candidates = remember(allEntities, entity.id) {
            allEntities.filter { it.id != entity.id }
        }
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Manage Concept Links") },
            text = {
                if (candidates.isEmpty()) {
                    Text("Add more projects, theories, or concepts to build cross-platform links.")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        candidates.forEach { candidate ->
                            val isLinked = candidate.id in entity.linkedEntityIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleLink(candidate) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isLinked,
                                    onCheckedChange = { onToggleLink(candidate) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${candidate.parsedType().displayName} · ${candidate.parsedPlatform().displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinkDialog = false }) {
                    Text("Done")
                }
            }
        )
    }

    if (showComparePicker) {
        val candidates = remember(allEntities, entity.id) {
            allEntities.filter { it.id != entity.id }
        }
        AlertDialog(
            onDismissRequest = { showComparePicker = false },
            title = { Text("Compare With Another Record") },
            text = {
                if (candidates.isEmpty()) {
                    Text("Add another record to your vault to run a cross-platform comparison.")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        candidates.forEach { candidate ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showComparePicker = false
                                        onCompareWith(candidate)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        EntityTypeBadge(candidate.parsedType())
                                        PlatformChipBadge(candidate.parsedPlatform())
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showComparePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Canonical Record?") },
            text = {
                Text("This permanently removes \"${entity.title}\" and cleans up its cross-platform links across all synced devices.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
