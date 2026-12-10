package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PersonaAccentStyle
import com.example.data.PersonaCatalog
import com.example.data.PersonaProfile
import com.example.ui.components.readTextFromDocumentUri
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonaStudioDialog(
    allPersonas: List<PersonaProfile>,
    activePersonaId: String,
    onSelectPersona: (String) -> Unit,
    onSavePersona: (
        existingId: String?,
        name: String,
        tagline: String,
        instructionText: String,
        enableResonanceAction: Boolean,
        enableMultiEntity: Boolean,
        accentStyle: PersonaAccentStyle,
        onComplete: (String?) -> Unit
    ) -> Unit,
    onDeletePersona: (PersonaProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalIsoSyncColors.current

    var editingMode by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var tagline by remember { mutableStateOf("") }
    var instructionText by remember { mutableStateOf("") }
    var enableResonanceAction by remember { mutableStateOf(true) }
    var enableMultiEntity by remember { mutableStateOf(true) }
    var accentStyle by remember { mutableStateOf(PersonaAccentStyle.INDIGO) }
    var formError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    fun openEditorFor(profile: PersonaProfile?, isClone: Boolean = false) {
        editingMode = true
        formError = null
        if (profile == null) {
            editingId = null
            name = ""
            tagline = ""
            instructionText = ""
            enableResonanceAction = true
            enableMultiEntity = true
            accentStyle = PersonaAccentStyle.INDIGO
        } else {
            editingId = if (isClone || PersonaCatalog.isBuiltIn(profile.id)) null else profile.id
            name = if (isClone) "${profile.name} Custom".take(60) else profile.name
            tagline = profile.tagline
            instructionText = profile.instructionText
            enableResonanceAction = profile.enableResonanceAction
            enableMultiEntity = profile.enableMultiEntity
            accentStyle = profile.parsedAccent()
        }
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = readTextFromDocumentUri(context, uri)
            res.fold(
                onSuccess = { doc ->
                    editingMode = true
                    if (name.isBlank()) {
                        name = doc.displayName
                            .substringBeforeLast('.')
                            .replace('_', ' ')
                            .trim()
                            .take(60)
                    }
                    if (tagline.isBlank()) {
                        tagline = "Imported Identity Profile from ${doc.displayName}".take(140)
                    }
                    instructionText = doc.content.take(12000)
                    if (doc.content.contains("Resonance", ignoreCase = true)) {
                        enableResonanceAction = true
                    }
                    formError = null
                },
                onFailure = { err ->
                    formError = err.localizedMessage ?: "Could not read selected file."
                }
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
                .testTag("persona_studio_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (editingMode) {
                                if (editingId == null) "New Identity Profile" else "Edit Identity Profile"
                            } else {
                                "Identity Profile Studio"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Built-in Lumina & Luminexus v2.0 + cloud-synced Drive profiles",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Identity Profile Studio"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (!editingMode) {
                    // Action strip: Import from Drive + Create Custom
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                openEditorFor(null)
                                importDocumentLauncher.launch(
                                    arrayOf("text/*", "application/json", "application/octet-stream")
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("persona_import_drive_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Import from Drive", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = { openEditorFor(null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("persona_new_custom_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Create Custom", maxLines = 1)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        allPersonas.forEach { profile ->
                            val isBuiltIn = PersonaCatalog.isBuiltIn(profile.id)
                            val isActive = profile.id == activePersonaId
                            val accentColor = when (profile.parsedAccent()) {
                                PersonaAccentStyle.CYAN -> MaterialTheme.colorScheme.primary
                                PersonaAccentStyle.INDIGO -> semantic.theoryIndigo
                                PersonaAccentStyle.EMERALD -> semantic.conceptEmerald
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) {
                                    accentColor.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = BorderStroke(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) accentColor else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = accentColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = profile.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = accentColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = if (isBuiltIn) "PRESET" else "SYNCED",
                                                    style = MonoBadgeStyle,
                                                    color = accentColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (isActive) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Active persona",
                                                tint = semantic.conceptEmerald,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    if (profile.tagline.isNotBlank()) {
                                        Text(
                                            text = profile.tagline,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (profile.enableResonanceAction) {
                                            Text(
                                                text = "• Resonance → Action",
                                                style = MonoBadgeStyle,
                                                color = semantic.conceptEmerald
                                            )
                                        }
                                        if (profile.enableMultiEntity) {
                                            Text(
                                                text = "• Multi-Entity",
                                                style = MonoBadgeStyle,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!isActive) {
                                            Button(
                                                onClick = {
                                                    onSelectPersona(profile.id)
                                                    onDismiss()
                                                },
                                                modifier = Modifier.testTag("activate_persona_${profile.id}")
                                            ) {
                                                Text("Activate")
                                            }
                                        }

                                        if (isBuiltIn) {
                                            OutlinedButton(
                                                onClick = { openEditorFor(profile, isClone = true) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Customize Copy")
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { openEditorFor(profile, isClone = false) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Edit")
                                            }
                                            IconButton(
                                                onClick = { onDeletePersona(profile) },
                                                modifier = Modifier.testTag("delete_persona_${profile.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = "Delete ${profile.name}",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Editor Form
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                importDocumentLauncher.launch(
                                    arrayOf("text/*", "application/json", "application/octet-stream")
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Load Instruction Document from Drive / Files")
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(60) },
                            label = { Text("Persona Name") },
                            placeholder = { Text("e.g., Lumina Architect") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("persona_name_input")
                        )

                        OutlinedTextField(
                            value = tagline,
                            onValueChange = { tagline = it.take(140) },
                            label = { Text("Short Tagline (${tagline.length}/140)") },
                            placeholder = { Text("Voice style, tone, or specialty") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = instructionText,
                            onValueChange = { instructionText = it.take(12000) },
                            label = { Text("Master Instruction Document (${instructionText.length}/12000)") },
                            placeholder = { Text("Paste or import your Identity Profile instructions…") },
                            minLines = 6,
                            maxLines = 10,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("persona_instruction_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Resonance → Action Callouts",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Pair symbolic insights with highlighted operational steps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enableResonanceAction,
                                onCheckedChange = { enableResonanceAction = it }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Multi-Entity Voice Facilitation",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Label and coordinate multiple AI/human voices cleanly",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enableMultiEntity,
                                onCheckedChange = { enableMultiEntity = it }
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "ORBITAL SIGNATURE COLOR",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PersonaAccentStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = accentStyle == style,
                                        onClick = { accentStyle = style },
                                        label = { Text(style.displayName) }
                                    )
                                }
                            }
                        }

                        if (formError != null) {
                            Text(
                                text = formError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                editingMode = false
                                formError = null
                            },
                            enabled = !isSaving
                        ) {
                            Text("Back")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                isSaving = true
                                formError = null
                                onSavePersona(
                                    editingId,
                                    name,
                                    tagline,
                                    instructionText,
                                    enableResonanceAction,
                                    enableMultiEntity,
                                    accentStyle
                                ) { err ->
                                    isSaving = false
                                    if (err != null) {
                                        formError = err
                                    } else {
                                        editingMode = false
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("persona_save_button")
                        ) {
                            Text(if (isSaving) "Syncing…" else "Save & Activate")
                        }
                    }
                }
            }
        }
    }
}
