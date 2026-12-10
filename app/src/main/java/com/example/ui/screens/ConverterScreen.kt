package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.data.EntityType
import com.example.data.IsomorphicDraft
import com.example.data.IsomorphicFormat
import com.example.data.IsomorphicFormatter
import com.example.data.KnowledgeEntity
import com.example.data.SourcePlatform
import com.example.data.currentDeviceLabel
import com.example.ui.ConversionState
import com.example.ui.ConverterBufferState
import com.example.ui.components.EntityTypeBadge
import com.example.ui.components.readTextFromClipboard
import com.example.ui.components.readTextFromDocumentUri
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConverterScreen(
    state: ConverterBufferState,
    existingEntities: List<KnowledgeEntity>,
    onRawInputChange: (String) -> Unit,
    onPlatformChange: (SourcePlatform) -> Unit,
    onSourceRefChange: (String) -> Unit,
    onStageExternal: (String, SourcePlatform, String) -> Unit,
    onRunAiNormalize: () -> Unit,
    onQuickManualDraft: () -> Unit,
    onUpdateDraft: ((IsomorphicDraft) -> IsomorphicDraft) -> Unit,
    onCommitDraft: () -> Unit,
    onClearBuffer: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewFormat by remember { mutableStateOf(IsomorphicFormat.CANONICAL_JSON) }

    val drivePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = readTextFromDocumentUri(context, uri)
                res.fold(
                    onSuccess = { doc ->
                        onStageExternal(doc.content, SourcePlatform.GOOGLE_DRIVE, doc.displayName)
                        onFeedback("Imported \"${doc.displayName}\" (${doc.content.length} chars) from Drive.")
                    },
                    onFailure = { err ->
                        onFeedback(err.localizedMessage ?: "Could not read selected document.")
                    }
                )
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Isomorphic Conversion Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Capture from any AI app Share Sheet, clipboard, Google Drive, or raw notes — then normalize into one canonical cross-platform schema.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.stagedFromShareSheet) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Captured from Android Share Sheet — review platform and tap Normalize Isomorphically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Quick Ingestion Channel Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val pasted = readTextFromClipboard(context)
                        if (pasted != null) {
                            onRawInputChange(pasted)
                            onFeedback("Captured ${pasted.length} chars from clipboard.")
                        } else {
                            onFeedback("Clipboard is currently empty.")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("capture_clipboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Clipboard", maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        drivePickerLauncher.launch(
                            arrayOf("text/*", "application/json", "application/xml", "*/*")
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_drive_converter_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Drive / Doc", maxLines = 1)
                }

                if (state.rawInput.isNotBlank() || state.conversionState !is ConversionState.Idle) {
                    TextButton(
                        onClick = onClearBuffer,
                        modifier = Modifier.testTag("clear_converter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear buffer",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Source Platform Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SOURCE AI PLATFORM / CHANNEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourcePlatform.entries.forEach { platform ->
                        FilterChip(
                            selected = state.selectedPlatform == platform,
                            onClick = { onPlatformChange(platform) },
                            label = { Text(platform.displayName) },
                            modifier = Modifier.testTag("source_platform_${platform.name.lowercase()}")
                        )
                    }
                }
            }

            // Raw Payload Input
            OutlinedTextField(
                value = state.rawInput,
                onValueChange = onRawInputChange,
                label = { Text("Raw AI Output, Theory Draft, JSON, or Document Text") },
                placeholder = {
                    Text("Paste a response from ChatGPT, Claude, Gemini, Perplexity, or import a Google Drive document…")
                },
                minLines = 6,
                maxLines = 12,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_raw_input")
            )

            OutlinedTextField(
                value = state.sourceRef,
                onValueChange = onSourceRefChange,
                label = { Text("Source Reference (optional filename, thread name, or API endpoint)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_source_ref_input")
            )

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRunAiNormalize,
                    enabled = state.rawInput.isNotBlank() &&
                        state.conversionState !is ConversionState.Normalizing &&
                        !state.isSaving,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(50.dp)
                        .testTag("normalize_ai_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.conversionState is ConversionState.Normalizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Normalizing…")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Normalize with Gemini")
                    }
                }

                OutlinedButton(
                    onClick = onQuickManualDraft,
                    enabled = state.rawInput.isNotBlank() &&
                        state.conversionState !is ConversionState.Normalizing &&
                        !state.isSaving,
                    modifier = Modifier
                        .weight(0.95f)
                        .height(50.dp)
                        .testTag("quick_draft_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Transform,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Direct Draft", maxLines = 1)
                }
            }

            // Conversion Result / Preview
            when (val conv = state.conversionState) {
                is ConversionState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = conv.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is ConversionState.PreviewReady -> {
                    val draft = conv.draft
                    val previewEntity = remember(draft) {
                        KnowledgeEntity(
                            entityType = draft.entityType.name,
                            title = draft.title,
                            summary = draft.summary,
                            rawContent = draft.rawContent,
                            sourcePlatform = draft.sourcePlatform.name,
                            sourceRef = draft.sourceRef,
                            sourceDevice = currentDeviceLabel(),
                            keyClaims = draft.keyClaims,
                            tags = draft.tags,
                            linkedEntityIds = draft.suggestedLinkedIds,
                            schemaVersion = 1L,
                            isomorphicConfidence = draft.confidence
                        )
                    }
                    val formatted = remember(previewEntity, previewFormat, existingEntities) {
                        val linked = existingEntities.filter { it.id in draft.suggestedLinkedIds }
                        IsomorphicFormatter.formatEntity(previewEntity, previewFormat, linked)
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                        text = "Canonical Schema Preview",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "${(draft.confidence * 100).toInt()}% match",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EntityType.entries.forEach { t ->
                                    FilterChip(
                                        selected = draft.entityType == t,
                                        onClick = { onUpdateDraft { it.copy(entityType = t) } },
                                        label = { Text(t.displayName) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = draft.title,
                                onValueChange = { v -> onUpdateDraft { it.copy(title = v.take(160)) } },
                                label = { Text("Canonical Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = draft.summary,
                                onValueChange = { v -> onUpdateDraft { it.copy(summary = v.take(2000)) } },
                                label = { Text("Normalized Summary") },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (draft.keyClaims.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "EXTRACTED CLAIMS (${draft.keyClaims.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    draft.keyClaims.forEach { claim ->
                                        Text(
                                            text = "▸ $claim",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (existingEntities.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "CONCEPT LINKS (TAP TO TOGGLE)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        existingEntities.take(12).forEach { target ->
                                            val linked = target.id in draft.suggestedLinkedIds
                                            FilterChip(
                                                selected = linked,
                                                onClick = {
                                                    onUpdateDraft { d ->
                                                        val next = if (linked) {
                                                            d.suggestedLinkedIds - target.id
                                                        } else {
                                                            (d.suggestedLinkedIds + target.id).distinct()
                                                        }
                                                        d.copy(suggestedLinkedIds = next)
                                                    }
                                                },
                                                label = { Text(target.title.take(26)) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Isomorphic Format Preview Tabs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IsomorphicFormat.entries.forEach { format ->
                                    FilterChip(
                                        selected = previewFormat == format,
                                        onClick = { previewFormat = format },
                                        label = { Text(format.label) }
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
                                    text = formatted,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Button(
                                onClick = onCommitDraft,
                                enabled = draft.title.isNotBlank() && !state.isSaving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("commit_draft_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (state.isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Syncing to Vault…")
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Commit & Sync to Central Vault")
                                }
                            }
                        }
                    }
                }

                else -> Unit
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
