package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BridgeTemplateGenerator
import com.example.data.BridgeTemplateType
import com.example.data.ConnectorHttpMethod
import com.example.data.ConnectorProfile
import com.example.data.ConnectorType
import com.example.data.ConnectorUrlValidator
import com.example.data.IsomorphicFormatter
import com.example.data.KnowledgeEntity
import com.example.data.LogStatus
import com.example.data.SourcePlatform
import com.example.data.SyncEventLog
import com.example.data.SyncStatus
import com.example.ui.ConnectorExecutionState
import com.example.ui.StreamState
import com.example.ui.components.IsoSyncEmptyState
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.components.readTextFromDocumentUri
import com.example.ui.components.writeTextToDocumentUri
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.launch

@Composable
fun ConnectorsScreen(
    connectorsState: StreamState<List<ConnectorProfile>>,
    syncLogsState: StreamState<List<SyncEventLog>>,
    entities: List<KnowledgeEntity>,
    executionState: ConnectorExecutionState,
    onSaveConnector: (
        existingId: String?,
        name: String,
        connectorType: ConnectorType,
        platformLabel: String,
        endpointUrl: String,
        httpMethod: ConnectorHttpMethod,
        authHeaderName: String,
        localToken: String?,
        clearLocalToken: Boolean,
        onComplete: (String?) -> Unit
    ) -> Unit,
    onDeleteConnector: (ConnectorProfile) -> Unit,
    onExecuteConnectorSync: (ConnectorProfile) -> Unit,
    onImportToConverter: (String, SourcePlatform, String) -> Unit,
    onRecordDriveExport: (String, Int) -> Unit,
    onFeedback: (String) -> Unit,
    defaultWatchedFolderName: String = "IsoSync_Inbox",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalIsoSyncColors.current

    var editingConnector by remember { mutableStateOf<ConnectorProfile?>(null) }
    var showConnectorDialog by remember { mutableStateOf(false) }

    val driveImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = readTextFromDocumentUri(context, uri)
                res.fold(
                    onSuccess = { doc ->
                        onImportToConverter(doc.content, SourcePlatform.GOOGLE_DRIVE, doc.displayName)
                    },
                    onFailure = { err ->
                        onFeedback(err.localizedMessage ?: "Failed to read Drive document.")
                    }
                )
            }
        }
    }

    val vaultExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = IsomorphicFormatter.buildVaultExportJson(entities)
                val res = writeTextToDocumentUri(context, uri, json)
                res.fold(
                    onSuccess = { fileName -> onRecordDriveExport(fileName, entities.size) },
                    onFailure = { err -> onFeedback(err.localizedMessage ?: "Drive export failed.") }
                )
            }
        }
    }

    val connectors = (connectorsState as? StreamState.Success)?.data.orEmpty()
    val syncLogs = (syncLogsState as? StreamState.Success)?.data.orEmpty()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Connectors & Secure API Layer",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Bridge Google Drive documents and external HTTPS webhooks/APIs into your canonical Firestore vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Google Drive & Docs Bridge Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Google Drive & Docs Bridge",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Zero-permission Android Document Picker · Direct Drive read & export",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    driveImportLauncher.launch(
                                        arrayOf("text/*", "application/json", "application/xml", "*/*")
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_import_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Import Doc", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    vaultExportLauncher.launch("isosync_vault_snapshot.json")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_export_vault_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Export Vault", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Autonomous Bridge Template Studio
            item {
                BridgeTemplateStudioCard(
                    defaultFolderName = defaultWatchedFolderName,
                    defaultWebhookUrl = connectors.firstOrNull { it.endpointUrl.startsWith("https://") }?.endpointUrl.orEmpty(),
                    onRecordDriveExport = onRecordDriveExport,
                    onFeedback = onFeedback
                )
            }

            // Live API Response Preview (if a connector just returned payload text)
            val lastResult = executionState.lastResult
            if (lastResult != null && !lastResult.responseBody.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, semantic.conceptEmerald.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Latest Response · ${executionState.lastConnectorName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.conceptEmerald
                            )
                            Text(
                                text = lastResult.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = lastResult.responseBody.take(600),
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    onImportToConverter(
                                        lastResult.responseBody,
                                        SourcePlatform.CUSTOM_API,
                                        executionState.lastConnectorName
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pipe_response_to_converter_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Normalize Response in Converter")
                            }
                        }
                    }
                }
            }

            // Custom REST API & Webhook Profiles Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "API, WEBHOOK & DRIVE PROFILES (${connectors.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            editingConnector = null
                            showConnectorDialog = true
                        },
                        modifier = Modifier.testTag("add_connector_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.cd_add_connector),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add Connector")
                    }
                }
            }

            when (connectorsState) {
                is StreamState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is StreamState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = connectorsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                is StreamState.Success -> {
                    if (connectors.isEmpty()) {
                        item {
                            IsoSyncEmptyState(
                                icon = Icons.Filled.Api,
                                title = "No Connectors Configured Yet",
                                description = "Add an HTTPS REST API or webhook endpoint to push/pull canonical payloads, or import a Google Drive document above.",
                                actionLabel = "Add HTTPS Connector",
                                onAction = {
                                    editingConnector = null
                                    showConnectorDialog = true
                                }
                            )
                        }
                    } else {
                        items(connectors, key = { it.id }) { connector ->
                            ConnectorProfileCard(
                                connector = connector,
                                isSyncing = executionState.syncingConnectorId == connector.id,
                                onSync = { onExecuteConnectorSync(connector) },
                                onEdit = {
                                    editingConnector = connector
                                    showConnectorDialog = true
                                },
                                onDelete = { onDeleteConnector(connector) }
                            )
                        }
                    }
                }
            }

            // Real-Time Sync Telemetry Log
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "REAL-TIME SYNC TELEMETRY LOG",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (syncLogs.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "Conversions, Drive exports, and API sync runs across your devices will appear here in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(syncLogs.take(20), key = { it.id }) { log ->
                    val ok = log.parsedStatus() == LogStatus.SUCCESS
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${log.parsedDirection().displayName.uppercase()} · ${log.connectorName}",
                                    style = MonoBadgeStyle,
                                    color = if (ok) semantic.conceptEmerald else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatRelativeTimestamp(log.createdAt?.toDate()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = log.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Device: ${log.deviceLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showConnectorDialog) {
        ConnectorEditorDialog(
            existing = editingConnector,
            onDismiss = { showConnectorDialog = false },
            onSave = { name, type, platform, url, method, header, token, clearToken, onError ->
                onSaveConnector(
                    editingConnector?.id,
                    name,
                    type,
                    platform,
                    url,
                    method,
                    header,
                    token,
                    clearToken
                ) { error ->
                    if (error == null) {
                        showConnectorDialog = false
                    } else {
                        onError(error)
                    }
                }
            }
        )
    }
}

@Composable
private fun BridgeTemplateStudioCard(
    defaultFolderName: String,
    defaultWebhookUrl: String,
    onRecordDriveExport: (String, Int) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalIsoSyncColors.current

    var selectedType by remember { mutableStateOf(BridgeTemplateType.APPS_SCRIPT_DRIVE) }
    var folderName by remember(defaultFolderName) {
        mutableStateOf(defaultFolderName.ifBlank { "IsoSync_Inbox" })
    }
    var webhookUrl by remember(defaultWebhookUrl) { mutableStateOf(defaultWebhookUrl) }
    var expanded by remember { mutableStateOf(true) }

    val generatedCode = remember(selectedType, folderName, webhookUrl) {
        BridgeTemplateGenerator.generateTemplate(
            type = selectedType,
            folderName = folderName,
            webhookUrl = webhookUrl,
            platformFocus = "Gemini / ChatGPT / Claude / Perplexity"
        )
    }

    val saveTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = writeTextToDocumentUri(context, uri, generatedCode)
                res.fold(
                    onSuccess = { savedName ->
                        onRecordDriveExport(savedName, 1)
                        onFeedback("Saved bridge template \"$savedName\".")
                    },
                    onFailure = { err ->
                        onFeedback(err.localizedMessage ?: "Failed to save bridge template.")
                    }
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, semantic.theoryIndigo.copy(alpha = 0.45f)),
        modifier = Modifier.testTag("bridge_template_studio_card")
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        tint = semantic.theoryIndigo
                    )
                    Column {
                        Text(
                            text = "Autonomous Bridge Template Studio",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Generate zero-secret Drive scripts, webhook contracts & AI export wrappers",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Hide" else "Open")
                }
            }

            if (expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BridgeTemplateType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("template_chip_${type.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = selectedType.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = { folderName = it.take(64) },
                        label = { Text("Watched Folder") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedType != BridgeTemplateType.AI_PROMPT_BRIDGE) {
                        OutlinedTextField(
                            value = webhookUrl,
                            onValueChange = { webhookUrl = it.take(240) },
                            label = { Text("HTTPS Webhook (opt.)") },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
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
                        text = generatedCode,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 14,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            copyTextToClipboard(context, selectedType.label, generatedCode)
                            onFeedback("Copied ${selectedType.label} to clipboard.")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_bridge_template_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Template", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { saveTemplateLauncher.launch(selectedType.fileName) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_bridge_template_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Drive", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectorProfileCard(
    connector: ConnectorProfile,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = LocalIsoSyncColors.current
    val statusColor = when (connector.parsedStatus()) {
        SyncStatus.SYNCED -> semantic.conceptEmerald
        SyncStatus.ERROR -> MaterialTheme.colorScheme.error
        SyncStatus.READY -> MaterialTheme.colorScheme.primary
    }
    val isNetworkConnector = connector.parsedType() != ConnectorType.GOOGLE_DRIVE_DOC

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = connector.parsedMethod().label,
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = connector.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit connector",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete connector",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (connector.endpointUrl.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Https,
                        contentDescription = null,
                        tint = semantic.conceptEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = connector.endpointUrl,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${connector.parsedStatus().displayName} · ${connector.lastLatencyMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
                if (connector.localTokenConfigured) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Device token active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (connector.lastSyncNote.isNotBlank()) {
                Text(
                    text = connector.lastSyncNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isNetworkConnector) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Button(
                    onClick = onSync,
                    enabled = !isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_connector_button_${connector.id}")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Executing HTTPS Sync…")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = stringResource(R.string.cd_sync_connector),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (connector.parsedMethod() == ConnectorHttpMethod.POST) "Push Vault & Sync" else "Pull Endpoint")
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectorEditorDialog(
    existing: ConnectorProfile?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        connectorType: ConnectorType,
        platformLabel: String,
        endpointUrl: String,
        httpMethod: ConnectorHttpMethod,
        authHeaderName: String,
        localToken: String?,
        clearLocalToken: Boolean,
        onError: (String) -> Unit
    ) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var connectorType by remember(existing) {
        mutableStateOf(
            existing?.parsedType()?.takeIf { it != ConnectorType.GOOGLE_DRIVE_DOC } ?: ConnectorType.WEBHOOK
        )
    }
    var platformLabel by remember(existing) { mutableStateOf(existing?.platformLabel ?: "Custom AI Bridge") }
    var endpointUrl by remember(existing) { mutableStateOf(existing?.endpointUrl ?: "https://") }
    var httpMethod by remember(existing) {
        mutableStateOf(
            existing?.parsedMethod()?.takeIf { it != ConnectorHttpMethod.DRIVE_SAF } ?: ConnectorHttpMethod.POST
        )
    }
    var authHeaderName by remember(existing) { mutableStateOf(existing?.authHeaderName?.ifBlank { "Authorization" } ?: "Authorization") }
    var localToken by remember { mutableStateOf("") }
    var clearToken by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Add Secure API / Webhook" else "Edit Connector")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ConnectorType.WEBHOOK, ConnectorType.REST_API).forEach { t ->
                        FilterChip(
                            selected = connectorType == t,
                            onClick = { connectorType = t },
                            label = { Text(t.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    label = { Text("Connector Name") },
                    placeholder = { Text("e.g., n8n AI Sync Bridge") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = platformLabel,
                    onValueChange = { platformLabel = it.take(60) },
                    label = { Text("Platform Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = {
                        endpointUrl = it.take(500)
                        validationError = ConnectorUrlValidator.validateExternalHttpsUrl(it)
                    },
                    label = { Text("HTTPS Endpoint URL") },
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = {
                        Text(validationError ?: "Requires https:// public host (local/private IPs blocked)")
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ConnectorHttpMethod.POST, ConnectorHttpMethod.GET).forEach { m ->
                        FilterChip(
                            selected = httpMethod == m,
                            onClick = { httpMethod = m },
                            label = { Text(m.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = authHeaderName,
                    onValueChange = { authHeaderName = it.take(80) },
                    label = { Text("Auth Header Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = localToken,
                    onValueChange = {
                        localToken = it
                        if (it.isNotEmpty()) clearToken = false
                    },
                    label = {
                        Text(
                            if (existing?.localTokenConfigured == true) "Replace Local Token (optional)"
                            else "API Key / Bearer Token (device-only)"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    supportingText = {
                        Text("Stored strictly in local device DataStore — never uploaded to cloud.")
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing?.localTokenConfigured == true) {
                    TextButton(onClick = {
                        clearToken = !clearToken
                        if (clearToken) localToken = ""
                    }) {
                        Text(if (clearToken) "Will clear saved local token" else "Remove saved local token")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        connectorType,
                        platformLabel,
                        endpointUrl,
                        httpMethod,
                        authHeaderName,
                        localToken.takeIf { it.isNotBlank() },
                        clearToken
                    ) { err -> validationError = err }
                },
                modifier = Modifier.testTag("save_connector_confirm_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
