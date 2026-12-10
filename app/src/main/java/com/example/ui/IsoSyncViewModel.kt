package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ActivePersonaStore
import com.example.data.AgentIntentType
import com.example.data.AgentMessage
import com.example.data.AgentMessageRole
import com.example.data.AgentOrbitalState
import com.example.data.AutonomousPipelineOrchestrator
import com.example.data.AutonomousSyncScheduler
import com.example.data.AutonomyBriefing
import com.example.data.AutonomyEvent
import com.example.data.AutonomyLocalState
import com.example.data.ConnectorHttpMethod
import com.example.data.ConnectorNetworkEngine
import com.example.data.ConnectorProfile
import com.example.data.ConnectorSyncResult
import com.example.data.ConnectorType
import com.example.data.ConnectorUrlValidator
import com.example.data.EntityType
import com.example.data.IsoSyncRepository
import com.example.data.IsomorphicAiService
import com.example.data.IsomorphicDraft
import com.example.data.IsomorphicFormatter
import com.example.data.KnowledgeEntity
import com.example.data.LocalConnectorSecretStore
import com.example.data.LogStatus
import com.example.data.MicroAgentCommandRoute
import com.example.data.MicroAgentService
import com.example.data.PersonaAccentStyle
import com.example.data.PersonaCatalog
import com.example.data.PersonaProfile
import com.example.data.SourcePlatform
import com.example.data.SweepProgress
import com.example.data.SyncDirection
import com.example.data.SyncEventLog
import com.example.data.SyncStatus
import com.example.data.WatchedFolderScanner
import com.example.data.WatchedFolderStore
import com.example.data.currentDeviceLabel
import com.example.data.formatFriendlyAiError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val VM_TAG = "IsoSyncViewModel"

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

sealed interface ConversionState {
    data object Idle : ConversionState
    data object Normalizing : ConversionState
    data class PreviewReady(val draft: IsomorphicDraft) : ConversionState
    data class Error(val message: String) : ConversionState
}

sealed interface SynthesisState {
    data object Idle : SynthesisState
    data object Loading : SynthesisState
    data class Streaming(val text: String) : SynthesisState
    data class Success(val text: String) : SynthesisState
    data class Error(val message: String) : SynthesisState
}

data class WorkspaceAnalytics(
    val totalEntities: Int = 0,
    val projectCount: Int = 0,
    val theoryCount: Int = 0,
    val conceptCount: Int = 0,
    val totalLinks: Int = 0,
    val activePlatforms: Int = 0,
    val averageConfidence: Double = 0.0,
    val platformCounts: Map<SourcePlatform, Int> = emptyMap(),
    val deviceCounts: Map<String, Int> = emptyMap(),
    val healthyConnectors: Int = 0,
    val totalConnectors: Int = 0
)

data class ConverterBufferState(
    val rawInput: String = "",
    val selectedPlatform: SourcePlatform = SourcePlatform.GEMINI,
    val sourceRef: String = "",
    val stagedFromShareSheet: Boolean = false,
    val conversionState: ConversionState = ConversionState.Idle,
    val isSaving: Boolean = false
)

data class ConnectorExecutionState(
    val syncingConnectorId: String? = null,
    val lastResult: ConnectorSyncResult? = null,
    val lastConnectorName: String = ""
)

data class MicroAgentUiState(
    val orbitalState: AgentOrbitalState = AgentOrbitalState.IDLE,
    val statusDetail: String = "Ready across your synced vault",
    val inFlightUserPrompt: String? = null,
    val streamingReplyText: String = "",
    val pendingCapture: IsomorphicDraft? = null,
    val isCommittingCapture: Boolean = false,
    val errorMessage: String? = null,
    val lastPromptForRetry: String? = null,
    val lastIntentForRetry: AgentIntentType? = null,
    val failedCaptureRawText: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class IsoSyncViewModel(
    private val appContext: Context,
    private val repository: IsoSyncRepository,
    private val aiService: IsomorphicAiService,
    private val microAgentService: MicroAgentService,
    private val secretStore: LocalConnectorSecretStore,
    private val networkEngine: ConnectorNetworkEngine,
    private val folderStore: WatchedFolderStore,
    private val personaStore: ActivePersonaStore,
    private val autonomyOrchestrator: AutonomousPipelineOrchestrator
) : ViewModel() {

    private val streamReconnectTrigger = MutableStateFlow(0)

    fun retryCloudSync() {
        streamReconnectTrigger.update { it + 1 }
        _statusBanner.value = "Reconnecting to your synced vault…"
    }

    val entitiesState: StateFlow<StreamState<List<KnowledgeEntity>>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observeEntities()
                .map<List<KnowledgeEntity>, StreamState<List<KnowledgeEntity>>> { StreamState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(StreamState.Error(root.message ?: "Failed to sync knowledge vault."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StreamState.Loading
        )

    val connectorsState: StateFlow<StreamState<List<ConnectorProfile>>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observeConnectors()
                .map<List<ConnectorProfile>, StreamState<List<ConnectorProfile>>> { StreamState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(StreamState.Error(root.message ?: "Failed to load connectors."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StreamState.Loading
        )

    val syncLogsState: StateFlow<StreamState<List<SyncEventLog>>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observeSyncLogs()
                .map<List<SyncEventLog>, StreamState<List<SyncEventLog>>> { StreamState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(StreamState.Error(root.message ?: "Failed to load sync logs."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StreamState.Loading
        )

    val autonomyEventsState: StateFlow<StreamState<List<AutonomyEvent>>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observeAutonomyEvents()
                .map<List<AutonomyEvent>, StreamState<List<AutonomyEvent>>> { StreamState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(StreamState.Error(root.message ?: "Failed to load autonomy inbox."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StreamState.Loading
        )

    val autonomyBriefingsState: StateFlow<StreamState<List<AutonomyBriefing>>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observeAutonomyBriefings()
                .map<List<AutonomyBriefing>, StreamState<List<AutonomyBriefing>>> { StreamState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(StreamState.Error(root.message ?: "Failed to load AI briefings."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StreamState.Loading
        )

    val autonomyLocalState: StateFlow<AutonomyLocalState> = folderStore.localState
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AutonomyLocalState()
        )

    val agentMessagesState: StateFlow<StreamState<List<AgentMessage>>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observeAgentMessages()
                .map<List<AgentMessage>, StreamState<List<AgentMessage>>> { StreamState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(StreamState.Error(root.message ?: "Failed to sync micro agent thread."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StreamState.Loading
        )

    private val customPersonasState: StateFlow<List<PersonaProfile>> = streamReconnectTrigger
        .flatMapLatest {
            repository.observePersonaProfiles()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val allPersonas: StateFlow<List<PersonaProfile>> = customPersonasState
        .map { custom -> PersonaCatalog.builtInPersonas + custom }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PersonaCatalog.builtInPersonas
        )

    val activePersona: StateFlow<PersonaProfile> = combine(
        personaStore.activePersonaIdFlow,
        allPersonas
    ) { activeId, list ->
        list.firstOrNull { it.id == activeId } ?: PersonaCatalog.luminaProfile
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PersonaCatalog.luminaProfile
    )

    val analytics: StateFlow<WorkspaceAnalytics> = combine(
        entitiesState,
        connectorsState
    ) { entState, connState ->
        val entities = (entState as? StreamState.Success)?.data.orEmpty()
        val connectors = (connState as? StreamState.Success)?.data.orEmpty()

        val platformMap = entities.groupingBy { it.parsedPlatform() }.eachCount()
        val deviceMap = entities
            .map { it.sourceDevice.ifBlank { "Unspecified" } }
            .groupingBy { it }
            .eachCount()

        val uniqueEdges = mutableSetOf<Pair<String, String>>()
        entities.forEach { e ->
            e.linkedEntityIds.forEach { target ->
                val edge = if (e.id < target) e.id to target else target to e.id
                uniqueEdges.add(edge)
            }
        }

        WorkspaceAnalytics(
            totalEntities = entities.size,
            projectCount = entities.count { it.parsedType() == EntityType.PROJECT },
            theoryCount = entities.count { it.parsedType() == EntityType.THEORY },
            conceptCount = entities.count { it.parsedType() == EntityType.CONCEPT },
            totalLinks = uniqueEdges.size,
            activePlatforms = platformMap.keys.size,
            averageConfidence = if (entities.isEmpty()) 0.0 else entities.map { it.isomorphicConfidence }.average(),
            platformCounts = platformMap,
            deviceCounts = deviceMap,
            healthyConnectors = connectors.count { it.parsedStatus() != SyncStatus.ERROR },
            totalConnectors = connectors.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = WorkspaceAnalytics()
    )

    private val _converterState = MutableStateFlow(ConverterBufferState())
    val converterState: StateFlow<ConverterBufferState> = _converterState.asStateFlow()

    private val _connectorExecutionState = MutableStateFlow(ConnectorExecutionState())
    val connectorExecutionState: StateFlow<ConnectorExecutionState> = _connectorExecutionState.asStateFlow()

    private val _synthesisState = MutableStateFlow<SynthesisState>(SynthesisState.Idle)
    val synthesisState: StateFlow<SynthesisState> = _synthesisState.asStateFlow()

    private val _comparisonSynthesisState = MutableStateFlow<SynthesisState>(SynthesisState.Idle)
    val comparisonSynthesisState: StateFlow<SynthesisState> = _comparisonSynthesisState.asStateFlow()

    private val _sweepProgress = MutableStateFlow<SweepProgress>(SweepProgress.Idle)
    val sweepProgress: StateFlow<SweepProgress> = _sweepProgress.asStateFlow()

    private val _undoingEventId = MutableStateFlow<String?>(null)
    val undoingEventId: StateFlow<String?> = _undoingEventId.asStateFlow()

    private val _microAgentState = MutableStateFlow(MicroAgentUiState())
    val microAgentState: StateFlow<MicroAgentUiState> = _microAgentState.asStateFlow()

    private val _availableDialogueVoices = MutableStateFlow(PersonaCatalog.DEFAULT_DIALOGUE_VOICES)
    val availableDialogueVoices: StateFlow<List<String>> = _availableDialogueVoices.asStateFlow()

    private val _activeDialogueVoices = MutableStateFlow<List<String>>(emptyList())
    val activeDialogueVoices: StateFlow<List<String>> = _activeDialogueVoices.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var onOpenSweepAttempted = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = folderStore.getSnapshot()
            AutonomousSyncScheduler.schedulePeriodicSync(appContext, snapshot.engineEnabled)
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showStatusMessage(message: String) {
        _statusBanner.value = message
    }

    // --- AUTONOMY ENGINE CONTROLS ---

    fun setAutonomyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            folderStore.setEngineEnabled(enabled)
            withContext(Dispatchers.IO) {
                AutonomousSyncScheduler.schedulePeriodicSync(appContext, enabled)
            }
            _statusBanner.value = if (enabled) {
                "Autonomy Engine active (30-min background sync + on-open)."
            } else {
                "Autonomy Engine paused."
            }
        }
    }

    fun addWatchedFolder(treeUri: Uri) {
        viewModelScope.launch {
            val displayName = WatchedFolderScanner.resolveFolderDisplayName(appContext, treeUri)
            folderStore.addWatchedFolder(treeUri.toString(), displayName)
            withContext(Dispatchers.IO) {
                AutonomousSyncScheduler.schedulePeriodicSync(appContext, true)
            }
            _statusBanner.value = "Watching \"$displayName\" — running initial delta scan…"
            runAutonomousSweep(triggerLabel = "Folder Added", forceIntelligenceRefresh = false)
        }
    }

    fun removeWatchedFolder(uriString: String, displayName: String) {
        viewModelScope.launch {
            folderStore.removeWatchedFolder(uriString)
            _statusBanner.value = "Stopped watching \"$displayName\"."
        }
    }

    fun triggerOnOpenSweepIfDue() {
        if (onOpenSweepAttempted) return
        onOpenSweepAttempted = true
        viewModelScope.launch {
            // Let initial UI frames and Firestore cache paint smoothly before sweeping
            delay(2_200L)
            val local = folderStore.getSnapshot()
            if (!local.engineEnabled || local.watchedFolders.isEmpty()) return@launch
            val elapsedMs = System.currentTimeMillis() - local.lastSweepEpochMs
            // Debounce on-open sweep to 2 minutes to avoid redundant scans on quick rotation
            if (elapsedMs < 120_000L) return@launch
            runAutonomousSweep(triggerLabel = "On-Open Sweep", forceIntelligenceRefresh = false)
        }
    }

    fun runAutonomousSweep(
        triggerLabel: String = "Manual Sweep",
        forceIntelligenceRefresh: Boolean = true
    ) {
        if (_sweepProgress.value is SweepProgress.Running) return
        viewModelScope.launch {
            _sweepProgress.value = SweepProgress.Running("Starting autonomous sweep…")
            val result = autonomyOrchestrator.runSweep(
                triggerLabel = triggerLabel,
                forceIntelligenceRefresh = forceIntelligenceRefresh,
                onProgress = { stage ->
                    _sweepProgress.value = SweepProgress.Running(stage)
                }
            )
            result.fold(
                onSuccess = { outcome ->
                    _sweepProgress.value = SweepProgress.Completed(outcome.summary)
                    _statusBanner.value = outcome.summary
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Autonomous sweep failed."
                    _sweepProgress.value = SweepProgress.Error(msg)
                    _statusBanner.value = msg
                }
            )
        }
    }

    fun runAutoLinkDiscoveryNow() {
        if (_sweepProgress.value is SweepProgress.Running) return
        viewModelScope.launch {
            _sweepProgress.value = SweepProgress.Running("Discovering cross-platform concept links…")
            val res = autonomyOrchestrator.runConceptDiscoveryOnly()
            res.fold(
                onSuccess = { count ->
                    val msg = if (count > 0) "Auto-wired $count new cross-platform link(s)."
                    else "All high-confidence concept links are already connected."
                    _sweepProgress.value = SweepProgress.Completed(msg)
                    _statusBanner.value = msg
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Auto-link discovery failed."
                    _sweepProgress.value = SweepProgress.Error(msg)
                    _statusBanner.value = msg
                }
            )
        }
    }

    fun refreshBriefingNow() {
        if (_sweepProgress.value is SweepProgress.Running) return
        viewModelScope.launch {
            _sweepProgress.value = SweepProgress.Running("Generating proactive Gemini briefing…")
            val res = autonomyOrchestrator.generateBriefingOnly()
            res.fold(
                onSuccess = { headline ->
                    val msg = "Briefing updated: $headline"
                    _sweepProgress.value = SweepProgress.Completed(msg)
                    _statusBanner.value = msg
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Briefing generation failed."
                    _sweepProgress.value = SweepProgress.Error(msg)
                    _statusBanner.value = msg
                }
            )
        }
    }

    fun undoAutonomyEvent(event: AutonomyEvent) {
        if (_undoingEventId.value != null || event.undone) return
        val allEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _undoingEventId.value = event.id
            val res = autonomyOrchestrator.undoAutonomyEvent(event, allEntities)
            _undoingEventId.value = null
            res.fold(
                onSuccess = { msg -> _statusBanner.value = msg },
                onFailure = { err -> _statusBanner.value = err.localizedMessage ?: "Undo failed." }
            )
        }
    }

    // --- CONVERTER & VAULT OPERATIONS ---

    fun stageExternalInput(
        text: String,
        platform: SourcePlatform,
        sourceRef: String = "",
        fromShareSheet: Boolean = false
    ) {
        _converterState.update {
            it.copy(
                rawInput = text.take(20000),
                selectedPlatform = platform,
                sourceRef = sourceRef.take(300),
                stagedFromShareSheet = fromShareSheet,
                conversionState = ConversionState.Idle
            )
        }
    }

    fun updateConverterRawInput(text: String) {
        _converterState.update { it.copy(rawInput = text.take(20000)) }
    }

    fun updateConverterPlatform(platform: SourcePlatform) {
        _converterState.update { it.copy(selectedPlatform = platform) }
    }

    fun updateConverterSourceRef(ref: String) {
        _converterState.update { it.copy(sourceRef = ref.take(300)) }
    }

    fun updateDraftPreview(transform: (IsomorphicDraft) -> IsomorphicDraft) {
        _converterState.update { current ->
            val preview = current.conversionState as? ConversionState.PreviewReady ?: return@update current
            current.copy(conversionState = ConversionState.PreviewReady(transform(preview.draft)))
        }
    }

    fun clearConverterBuffer() {
        _converterState.value = ConverterBufferState()
    }

    fun runIsomorphicNormalization() {
        val current = _converterState.value
        if (current.rawInput.isBlank()) {
            _converterState.update {
                it.copy(conversionState = ConversionState.Error("Paste text, import a Drive file, or capture clipboard content first."))
            }
            return
        }

        val existingEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _converterState.update { it.copy(conversionState = ConversionState.Normalizing) }
            val result = aiService.normalizeRawInput(
                rawText = current.rawInput,
                sourcePlatform = current.selectedPlatform,
                sourceRef = current.sourceRef,
                existingEntities = existingEntities
            )
            result.fold(
                onSuccess = { draft ->
                    _converterState.update {
                        it.copy(conversionState = ConversionState.PreviewReady(draft))
                    }
                },
                onFailure = { err ->
                    _converterState.update {
                        it.copy(
                            conversionState = ConversionState.Error(
                                err.localizedMessage ?: "Isomorphic normalization failed."
                            )
                        )
                    }
                }
            )
        }
    }

    fun createQuickManualDraft() {
        val current = _converterState.value
        val trimmed = current.rawInput.trim()
        if (trimmed.isEmpty()) {
            _converterState.update {
                it.copy(conversionState = ConversionState.Error("Enter content before creating a draft."))
            }
            return
        }
        val firstLine = trimmed.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(90)
        val draft = IsomorphicDraft(
            entityType = EntityType.CONCEPT,
            title = firstLine.ifEmpty { "Captured Note" },
            summary = trimmed.take(400),
            rawContent = trimmed,
            sourcePlatform = current.selectedPlatform,
            sourceRef = current.sourceRef,
            keyClaims = trimmed.lineSequence()
                .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                .filter { it.length in 10..240 }
                .take(4)
                .toList(),
            tags = listOf(current.selectedPlatform.name.lowercase(), "manual"),
            suggestedLinkedIds = emptyList(),
            confidence = 0.75
        )
        _converterState.update { it.copy(conversionState = ConversionState.PreviewReady(draft)) }
    }

    fun commitDraftToVault(onSaved: (String) -> Unit = {}) {
        val preview = (_converterState.value.conversionState as? ConversionState.PreviewReady)?.draft
            ?: return

        viewModelScope.launch {
            _converterState.update { it.copy(isSaving = true) }
            val createResult = repository.createEntity(preview)
            createResult.fold(
                onSuccess = { newId ->
                    val allEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
                    preview.suggestedLinkedIds.forEach { targetId ->
                        val target = allEntities.firstOrNull { it.id == targetId }
                        if (target != null && newId !in target.linkedEntityIds) {
                            repository.updateEntityLinks(targetId, target.linkedEntityIds + newId)
                        }
                    }

                    if (preview.sourcePlatform == SourcePlatform.GOOGLE_DRIVE && preview.sourceRef.isNotBlank()) {
                        registerOrUpdateDriveDocument(preview.sourceRef, preview.title)
                    }

                    repository.appendSyncLog(
                        connectorName = preview.sourcePlatform.displayName,
                        direction = SyncDirection.CONVERT,
                        status = LogStatus.SUCCESS,
                        summary = "Normalized ${preview.entityType.displayName} \"${preview.title.take(60)}\" (${(preview.confidence * 100).toInt()}% confidence)."
                    )
                    _converterState.value = ConverterBufferState()
                    _statusBanner.value = "Synced \"${preview.title}\" across your devices."
                    onSaved(newId)
                },
                onFailure = { err ->
                    _converterState.update {
                        it.copy(
                            isSaving = false,
                            conversionState = ConversionState.Error(
                                err.localizedMessage ?: "Failed to save record to Firestore."
                            )
                        )
                    }
                }
            )
        }
    }

    private suspend fun registerOrUpdateDriveDocument(fileName: String, title: String) {
        val existingConnectors = (connectorsState.value as? StreamState.Success)?.data.orEmpty()
        val match = existingConnectors.firstOrNull {
            it.parsedType() == ConnectorType.GOOGLE_DRIVE_DOC &&
                it.endpointUrl.equals(fileName, ignoreCase = true)
        }
        if (match != null) {
            repository.recordConnectorSync(
                connectorId = match.id,
                status = SyncStatus.SYNCED,
                latencyMs = 45L,
                note = "Imported into \"$title\""
            )
        } else {
            repository.createConnector(
                name = fileName.take(80),
                connectorType = ConnectorType.GOOGLE_DRIVE_DOC,
                platformLabel = "Google Drive",
                endpointUrl = fileName.take(400),
                httpMethod = ConnectorHttpMethod.DRIVE_SAF,
                authHeaderName = "",
                localTokenConfigured = false,
                initialNote = "Imported via Android Document Picker on ${currentDeviceLabel()}"
            )
        }
    }

    fun updateExistingEntity(
        entity: KnowledgeEntity,
        entityType: EntityType,
        title: String,
        summary: String,
        sourcePlatform: SourcePlatform,
        sourceRef: String,
        keyClaims: List<String>,
        tags: List<String>
    ) {
        viewModelScope.launch {
            val result = repository.updateEntity(
                entityId = entity.id,
                entityType = entityType,
                title = title,
                summary = summary,
                sourcePlatform = sourcePlatform,
                sourceRef = sourceRef,
                keyClaims = keyClaims,
                tags = tags,
                linkedEntityIds = entity.linkedEntityIds,
                nextSchemaVersion = (entity.schemaVersion + 1L).coerceAtMost(100L),
                confidence = entity.isomorphicConfidence
            )
            result.fold(
                onSuccess = {
                    repository.appendSyncLog(
                        connectorName = "Vault Editor",
                        direction = SyncDirection.CONVERT,
                        status = LogStatus.SUCCESS,
                        summary = "Updated \"${title.take(60)}\" to schema v${entity.schemaVersion + 1}."
                    )
                    _statusBanner.value = "Updated \"${title.take(40)}\" (v${entity.schemaVersion + 1})."
                },
                onFailure = { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to update record."
                }
            )
        }
    }

    fun toggleEntityLink(sourceEntity: KnowledgeEntity, targetEntity: KnowledgeEntity) {
        viewModelScope.launch {
            val alreadyLinked = targetEntity.id in sourceEntity.linkedEntityIds
            val updatedSourceLinks = if (alreadyLinked) {
                sourceEntity.linkedEntityIds.filterNot { it == targetEntity.id }
            } else {
                (sourceEntity.linkedEntityIds + targetEntity.id).distinct()
            }
            val updatedTargetLinks = if (alreadyLinked) {
                targetEntity.linkedEntityIds.filterNot { it == sourceEntity.id }
            } else {
                (targetEntity.linkedEntityIds + sourceEntity.id).distinct()
            }

            val res1 = repository.updateEntityLinks(sourceEntity.id, updatedSourceLinks)
            val res2 = repository.updateEntityLinks(targetEntity.id, updatedTargetLinks)
            if (res1.isSuccess && res2.isSuccess) {
                _statusBanner.value = if (alreadyLinked) {
                    "Unlinked \"${targetEntity.title.take(30)}\"."
                } else {
                    "Linked \"${sourceEntity.title.take(24)}\" ↔ \"${targetEntity.title.take(24)}\"."
                }
            } else {
                _statusBanner.value = "Could not update concept link."
            }
        }
    }

    fun deleteEntity(entity: KnowledgeEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteEntity(entity.id)
            res.fold(
                onSuccess = {
                    val others = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
                    others.filter { entity.id in it.linkedEntityIds }.forEach { linked ->
                        repository.updateEntityLinks(
                            linked.id,
                            linked.linkedEntityIds.filterNot { it == entity.id }
                        )
                    }
                    _statusBanner.value = "Deleted \"${entity.title.take(40)}\"."
                    onDeleted()
                },
                onFailure = { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to delete record."
                }
            )
        }
    }

    fun saveConnector(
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
    ) {
        if (name.isBlank()) {
            onComplete("Connector name is required.")
            return
        }
        if (connectorType != ConnectorType.GOOGLE_DRIVE_DOC) {
            val urlError = ConnectorUrlValidator.validateExternalHttpsUrl(endpointUrl)
            if (urlError != null) {
                onComplete(urlError)
                return
            }
        }

        viewModelScope.launch {
            val hasNewToken = !localToken.isNullOrBlank()
            if (existingId == null) {
                val res = repository.createConnector(
                    name = name,
                    connectorType = connectorType,
                    platformLabel = platformLabel,
                    endpointUrl = endpointUrl,
                    httpMethod = httpMethod,
                    authHeaderName = authHeaderName,
                    localTokenConfigured = hasNewToken,
                    initialNote = "Configured on ${currentDeviceLabel()}"
                )
                res.fold(
                    onSuccess = { newId ->
                        if (hasNewToken) secretStore.saveToken(newId, localToken!!)
                        _statusBanner.value = "Connector \"${name.trim()}\" saved."
                        onComplete(null)
                    },
                    onFailure = { err ->
                        onComplete(err.localizedMessage ?: "Failed to create connector.")
                    }
                )
            } else {
                val existingToken = secretStore.getToken(existingId)
                val finalHasToken = when {
                    clearLocalToken -> false
                    hasNewToken -> true
                    else -> !existingToken.isNullOrBlank()
                }
                val res = repository.updateConnectorConfig(
                    connectorId = existingId,
                    name = name,
                    connectorType = connectorType,
                    platformLabel = platformLabel,
                    endpointUrl = endpointUrl,
                    httpMethod = httpMethod,
                    authHeaderName = authHeaderName,
                    localTokenConfigured = finalHasToken
                )
                res.fold(
                    onSuccess = {
                        when {
                            clearLocalToken -> secretStore.removeToken(existingId)
                            hasNewToken -> secretStore.saveToken(existingId, localToken!!)
                        }
                        _statusBanner.value = "Updated connector \"${name.trim()}\"."
                        onComplete(null)
                    },
                    onFailure = { err ->
                        onComplete(err.localizedMessage ?: "Failed to update connector.")
                    }
                )
            }
        }
    }

    fun deleteConnector(connector: ConnectorProfile) {
        viewModelScope.launch {
            secretStore.removeToken(connector.id)
            val res = repository.deleteConnector(connector.id)
            if (res.isSuccess) {
                _statusBanner.value = "Removed connector \"${connector.name}\"."
            } else {
                _statusBanner.value = "Failed to remove connector."
            }
        }
    }

    fun executeConnectorSync(connector: ConnectorProfile) {
        viewModelScope.launch {
            _connectorExecutionState.value = ConnectorExecutionState(
                syncingConnectorId = connector.id,
                lastConnectorName = connector.name
            )
            val localToken = secretStore.getToken(connector.id)
            val vaultEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
            val payloadToPush = if (connector.parsedMethod() == ConnectorHttpMethod.POST) {
                IsomorphicFormatter.buildVaultExportJson(vaultEntities.take(25))
            } else {
                null
            }

            val result = networkEngine.executeSync(
                connector = connector,
                localToken = localToken,
                jsonPayloadToPush = payloadToPush
            )

            repository.recordConnectorSync(
                connectorId = connector.id,
                status = if (result.succeeded) SyncStatus.SYNCED else SyncStatus.ERROR,
                latencyMs = result.latencyMs,
                note = result.summary
            )
            repository.appendSyncLog(
                connectorName = connector.name,
                direction = SyncDirection.WEBHOOK_SYNC,
                status = if (result.succeeded) LogStatus.SUCCESS else LogStatus.ERROR,
                summary = "${connector.parsedMethod().label} ${result.summary}"
            )

            _connectorExecutionState.value = ConnectorExecutionState(
                syncingConnectorId = null,
                lastResult = result,
                lastConnectorName = connector.name
            )
            _statusBanner.value = "${connector.name}: ${result.summary}"
        }
    }

    fun recordDriveExport(fileName: String, entityCount: Int) {
        viewModelScope.launch {
            repository.appendSyncLog(
                connectorName = "Google Drive Export",
                direction = SyncDirection.EXPORT,
                status = LogStatus.SUCCESS,
                summary = "Exported $entityCount canonical record(s) to $fileName."
            )
            _statusBanner.value = "Exported to Drive: $fileName"
        }
    }

    fun runCrossPlatformSynthesis(primary: KnowledgeEntity) {
        val allEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
        val linked = allEntities.filter { it.id in primary.linkedEntityIds }

        viewModelScope.launch {
            _synthesisState.value = SynthesisState.Loading
            var finalText = ""
            try {
                aiService.synthesizeCrossPlatformStream(primary, linked, allEntities).collect { partial ->
                    finalText = partial
                    _synthesisState.value = SynthesisState.Streaming(partial)
                }
                _synthesisState.value = SynthesisState.Success(finalText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Cross-platform synthesis failed", e)
                _synthesisState.value = SynthesisState.Error(
                    formatFriendlyAiError(e, "Synthesis failed. Verify connection and retry.")
                )
            }
        }
    }

    fun resetSynthesis() {
        _synthesisState.value = SynthesisState.Idle
    }

    fun runEntityComparisonSynthesis(entityA: KnowledgeEntity, entityB: KnowledgeEntity) {
        viewModelScope.launch {
            _comparisonSynthesisState.value = SynthesisState.Loading
            try {
                val finalText = microAgentService.streamEntityComparison(
                    entityA = entityA,
                    entityB = entityB,
                    onPartial = { partial ->
                        _comparisonSynthesisState.value = SynthesisState.Streaming(partial)
                    }
                )
                if (finalText.isBlank()) {
                    _comparisonSynthesisState.value = SynthesisState.Error("Comparison returned empty output. Please retry.")
                } else {
                    _comparisonSynthesisState.value = SynthesisState.Success(finalText)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Entity comparison failed", e)
                _comparisonSynthesisState.value = SynthesisState.Error(
                    formatFriendlyAiError(e, "Failed to compare records. Please retry.")
                )
            }
        }
    }

    fun resetComparisonSynthesis() {
        _comparisonSynthesisState.value = SynthesisState.Idle
    }

    // --- PERSONA PROFILES & MULTI-ENTITY DIALOGUE VOICES ---

    fun selectPersona(personaId: String) {
        viewModelScope.launch {
            personaStore.setActivePersonaId(personaId)
            val chosen = allPersonas.value.firstOrNull { it.id == personaId }
            if (chosen != null) {
                _microAgentState.update {
                    it.copy(statusDetail = "${chosen.name} active across your synced vault")
                }
                _statusBanner.value = "Switched active persona to ${chosen.name}."
            }
        }
    }

    fun savePersonaProfile(
        existingId: String?,
        name: String,
        tagline: String,
        instructionText: String,
        enableResonanceAction: Boolean,
        enableMultiEntity: Boolean,
        accentStyle: PersonaAccentStyle,
        activateImmediately: Boolean = true,
        onComplete: (String?) -> Unit
    ) {
        if (name.trim().isEmpty()) {
            onComplete("Persona name is required.")
            return
        }
        if (instructionText.trim().isEmpty()) {
            onComplete("Instruction document text is required.")
            return
        }
        viewModelScope.launch {
            if (existingId == null || PersonaCatalog.isBuiltIn(existingId)) {
                val res = repository.createPersonaProfile(
                    name = name,
                    tagline = tagline,
                    instructionText = instructionText,
                    enableResonanceAction = enableResonanceAction,
                    enableMultiEntity = enableMultiEntity,
                    accentStyle = accentStyle
                )
                res.fold(
                    onSuccess = { newId ->
                        if (activateImmediately) {
                            personaStore.setActivePersonaId(newId)
                        }
                        _statusBanner.value = "Synced identity profile \"${name.trim()}\" across your devices."
                        onComplete(null)
                    },
                    onFailure = { err ->
                        onComplete(err.localizedMessage ?: "Failed to save persona profile.")
                    }
                )
            } else {
                val res = repository.updatePersonaProfile(
                    profileId = existingId,
                    name = name,
                    tagline = tagline,
                    instructionText = instructionText,
                    enableResonanceAction = enableResonanceAction,
                    enableMultiEntity = enableMultiEntity,
                    accentStyle = accentStyle
                )
                res.fold(
                    onSuccess = {
                        if (activateImmediately) {
                            personaStore.setActivePersonaId(existingId)
                        }
                        _statusBanner.value = "Updated identity profile \"${name.trim()}\"."
                        onComplete(null)
                    },
                    onFailure = { err ->
                        onComplete(err.localizedMessage ?: "Failed to update persona profile.")
                    }
                )
            }
        }
    }

    fun deletePersonaProfile(profile: PersonaProfile) {
        if (PersonaCatalog.isBuiltIn(profile.id)) return
        viewModelScope.launch {
            val res = repository.deletePersonaProfile(profile.id)
            res.fold(
                onSuccess = {
                    if (activePersona.value.id == profile.id) {
                        personaStore.setActivePersonaId(PersonaCatalog.ID_LUMINA)
                    }
                    _statusBanner.value = "Deleted identity profile \"${profile.name}\"."
                },
                onFailure = { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to delete persona profile."
                }
            )
        }
    }

    fun toggleDialogueVoice(voice: String) {
        val clean = voice.trim()
        if (clean.isEmpty()) return
        _activeDialogueVoices.update { current ->
            if (clean in current) current - clean else (current + clean).distinct().take(6)
        }
    }

    fun addCustomDialogueVoice(voice: String) {
        val clean = voice.trim().take(28)
        if (clean.isEmpty()) return
        _availableDialogueVoices.update { current ->
            if (current.any { it.equals(clean, ignoreCase = true) }) current else current + clean
        }
        _activeDialogueVoices.update { current ->
            if (current.any { it.equals(clean, ignoreCase = true) }) current else (current + clean).take(6)
        }
    }

    fun clearDialogueVoices() {
        _activeDialogueVoices.value = emptyList()
    }

    // --- INTERACTIVE ORBITAL MICRO AGENT ---

    fun sendAgentPrompt(rawPrompt: String, forcedIntent: AgentIntentType? = null) {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) return
        val currentOrbital = _microAgentState.value.orbitalState
        if (currentOrbital == AgentOrbitalState.THINKING ||
            currentOrbital == AgentOrbitalState.STREAMING ||
            currentOrbital == AgentOrbitalState.EXECUTING_ACTION
        ) {
            return
        }

        val currentPersona = activePersona.value
        val activeVoices = _activeDialogueVoices.value
        val route = microAgentService.classifyCommandRoute(trimmed, forcedIntent)
        val intentForRecord = when (route) {
            MicroAgentCommandRoute.CAPTURE_IDEA,
            MicroAgentCommandRoute.SESSION_SUMMARY -> AgentIntentType.CAPTURE
            MicroAgentCommandRoute.RUN_SWEEP,
            MicroAgentCommandRoute.AUTO_LINK,
            MicroAgentCommandRoute.REFRESH_BRIEFING -> AgentIntentType.AUTONOMY_ACTION
            MicroAgentCommandRoute.ONBOARDING -> AgentIntentType.ONBOARDING
            MicroAgentCommandRoute.TRANSLATE_LAST,
            MicroAgentCommandRoute.VAULT_QUERY -> AgentIntentType.QUERY
        }

        viewModelScope.launch {
            if (route == MicroAgentCommandRoute.SESSION_SUMMARY) {
                generateSessionSummaryDraft()
                return@launch
            }

            if (route == MicroAgentCommandRoute.TRANSLATE_LAST) {
                val recentMessages = (agentMessagesState.value as? StreamState.Success)?.data.orEmpty()
                val lastAgentReply = recentMessages.lastOrNull { it.parsedRole() == AgentMessageRole.AGENT }
                if (lastAgentReply == null) {
                    _statusBanner.value = "No prior agent message to translate yet."
                    return@launch
                }
                translateAgentMessage(lastAgentReply.content, recordUserCommand = true)
                return@launch
            }

            // Show user prompt optimistically while in flight; persist to Firestore only when the turn succeeds
            _microAgentState.update {
                it.copy(
                    orbitalState = if (intentForRecord == AgentIntentType.AUTONOMY_ACTION) {
                        AgentOrbitalState.EXECUTING_ACTION
                    } else {
                        AgentOrbitalState.THINKING
                    },
                    statusDetail = when (route) {
                        MicroAgentCommandRoute.CAPTURE_IDEA -> "Normalizing idea into canonical schema…"
                        MicroAgentCommandRoute.RUN_SWEEP -> "Sweeping watched folders & running AI pipeline…"
                        MicroAgentCommandRoute.AUTO_LINK -> "Discovering cross-platform concept links…"
                        MicroAgentCommandRoute.REFRESH_BRIEFING -> "Generating proactive vault briefing…"
                        MicroAgentCommandRoute.ONBOARDING -> "${currentPersona.name} preparing IsoSync guide…"
                        else -> "${currentPersona.name} synthesizing your synced vault…"
                    },
                    inFlightUserPrompt = trimmed,
                    streamingReplyText = "",
                    errorMessage = null,
                    lastPromptForRetry = trimmed,
                    lastIntentForRetry = forcedIntent,
                    failedCaptureRawText = null
                )
            }

            suspend fun persistUserTurn() {
                repository.appendAgentMessage(
                    role = AgentMessageRole.USER,
                    content = trimmed,
                    intentType = intentForRecord,
                    personaName = currentPersona.name
                )
            }

            try {
                when (route) {
                    MicroAgentCommandRoute.CAPTURE_IDEA -> {
                        val ideaText = microAgentService.stripCapturePrefix(trimmed)
                        val existingEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
                        val normRes = aiService.normalizeRawInput(
                            rawText = ideaText,
                            sourcePlatform = SourcePlatform.MANUAL,
                            sourceRef = "${currentPersona.name} · Micro Agent",
                            existingEntities = existingEntities
                        )
                        normRes.fold(
                            onSuccess = { draft ->
                                persistUserTurn()
                                val previewSummary = buildString {
                                    append("Normalized your idea as a **${draft.entityType.displayName}**: \"${draft.title}\". ")
                                    append(draft.summary)
                                    if (draft.keyClaims.isNotEmpty()) {
                                        append("\n\nKey claims: ${draft.keyClaims.take(3).joinToString(" • ")}")
                                    }
                                    append("\n\nTap **Commit to Vault** below to sync it across all your devices, or open it in Converter to fine-tune.")
                                }
                                repository.appendAgentMessage(
                                    role = AgentMessageRole.AGENT,
                                    content = previewSummary,
                                    intentType = AgentIntentType.CAPTURE,
                                    referencedEntityIds = draft.suggestedLinkedIds,
                                    actionSummary = "Draft ready: ${draft.entityType.displayName} (${(draft.confidence * 100).toInt()}%)",
                                    personaName = currentPersona.name
                                )
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.SUCCESS,
                                        statusDetail = "Normalized preview ready to commit",
                                        inFlightUserPrompt = null,
                                        streamingReplyText = "",
                                        pendingCapture = draft,
                                        errorMessage = null,
                                        failedCaptureRawText = null
                                    )
                                }
                            },
                            onFailure = { err ->
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.ERROR,
                                        statusDetail = "Capture normalization failed",
                                        inFlightUserPrompt = null,
                                        streamingReplyText = "",
                                        errorMessage = formatFriendlyAiError(err, "AI normalization failed. Retry or save directly as a draft."),
                                        failedCaptureRawText = ideaText
                                    )
                                }
                            }
                        )
                    }

                    MicroAgentCommandRoute.RUN_SWEEP -> {
                        _sweepProgress.value = SweepProgress.Running("Micro Agent initiated watched-folder sweep…")
                        val result = autonomyOrchestrator.runSweep(
                            triggerLabel = "Micro Agent Sweep",
                            forceIntelligenceRefresh = true,
                            onProgress = { stage ->
                                _sweepProgress.value = SweepProgress.Running(stage)
                                _microAgentState.update { it.copy(statusDetail = stage) }
                            }
                        )
                        result.fold(
                            onSuccess = { outcome ->
                                _sweepProgress.value = SweepProgress.Completed(outcome.summary)
                                persistUserTurn()
                                repository.appendAgentMessage(
                                    role = AgentMessageRole.AGENT,
                                    content = outcome.summary,
                                    intentType = AgentIntentType.AUTONOMY_ACTION,
                                    actionSummary = "Folder Sweep Completed",
                                    personaName = currentPersona.name
                                )
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.SUCCESS,
                                        statusDetail = outcome.summary,
                                        inFlightUserPrompt = null,
                                        streamingReplyText = "",
                                        errorMessage = null
                                    )
                                }
                                _statusBanner.value = outcome.summary
                            },
                            onFailure = { err ->
                                val msg = formatFriendlyAiError(err, "Watched-folder sweep failed.")
                                _sweepProgress.value = SweepProgress.Error(msg)
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.ERROR,
                                        statusDetail = "Sweep failed",
                                        inFlightUserPrompt = null,
                                        errorMessage = msg
                                    )
                                }
                            }
                        )
                    }

                    MicroAgentCommandRoute.AUTO_LINK -> {
                        _sweepProgress.value = SweepProgress.Running("Discovering cross-platform concept links…")
                        val res = autonomyOrchestrator.runConceptDiscoveryOnly()
                        res.fold(
                            onSuccess = { count ->
                                val msg = if (count > 0) {
                                    "Auto-wired $count new cross-platform concept link(s) across your vault. Every link is recorded in your Autonomy Inbox with 1-tap Undo."
                                } else {
                                    "All high-confidence cross-platform concept links are already wired in your vault."
                                }
                                _sweepProgress.value = SweepProgress.Completed(msg)
                                persistUserTurn()
                                repository.appendAgentMessage(
                                    role = AgentMessageRole.AGENT,
                                    content = msg,
                                    intentType = AgentIntentType.AUTONOMY_ACTION,
                                    actionSummary = if (count > 0) "Wired $count link(s)" else "Graph up to date",
                                    personaName = currentPersona.name
                                )
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.SUCCESS,
                                        statusDetail = "Auto-link pass complete",
                                        inFlightUserPrompt = null,
                                        streamingReplyText = "",
                                        errorMessage = null
                                    )
                                }
                                _statusBanner.value = msg
                            },
                            onFailure = { err ->
                                val msg = formatFriendlyAiError(err, "Auto-link discovery failed.")
                                _sweepProgress.value = SweepProgress.Error(msg)
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.ERROR,
                                        statusDetail = "Auto-link failed",
                                        inFlightUserPrompt = null,
                                        errorMessage = msg
                                    )
                                }
                            }
                        )
                    }

                    MicroAgentCommandRoute.REFRESH_BRIEFING -> {
                        _sweepProgress.value = SweepProgress.Running("Synthesizing intelligence briefing…")
                        val res = autonomyOrchestrator.generateBriefingOnly()
                        res.fold(
                            onSuccess = { headline ->
                                val msg = "Proactive AI Briefing refreshed: $headline\n\nOpen the Autonomy tab to review full convergences, contradictions, and knowledge gaps."
                                _sweepProgress.value = SweepProgress.Completed("Briefing updated: $headline")
                                persistUserTurn()
                                repository.appendAgentMessage(
                                    role = AgentMessageRole.AGENT,
                                    content = msg,
                                    intentType = AgentIntentType.AUTONOMY_ACTION,
                                    actionSummary = "Briefing Updated",
                                    personaName = currentPersona.name
                                )
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.SUCCESS,
                                        statusDetail = "Intelligence briefing refreshed",
                                        inFlightUserPrompt = null,
                                        streamingReplyText = "",
                                        errorMessage = null
                                    )
                                }
                                _statusBanner.value = "Briefing updated: $headline"
                            },
                            onFailure = { err ->
                                val msg = formatFriendlyAiError(err, "Briefing generation failed.")
                                _sweepProgress.value = SweepProgress.Error(msg)
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.ERROR,
                                        statusDetail = "Briefing failed",
                                        inFlightUserPrompt = null,
                                        errorMessage = msg
                                    )
                                }
                            }
                        )
                    }

                    MicroAgentCommandRoute.VAULT_QUERY,
                    MicroAgentCommandRoute.ONBOARDING,
                    MicroAgentCommandRoute.TRANSLATE_LAST,
                    MicroAgentCommandRoute.SESSION_SUMMARY -> {
                        val entities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
                        val latestBriefing = (autonomyBriefingsState.value as? StreamState.Success)?.data?.firstOrNull()
                        val recentMessages = (agentMessagesState.value as? StreamState.Success)?.data.orEmpty()
                        val watchedCount = autonomyLocalState.value.watchedFolders.size

                        val replyResult = microAgentService.streamVaultAgentReply(
                            userPrompt = trimmed,
                            persona = currentPersona,
                            activeVoices = activeVoices,
                            entities = entities,
                            latestBriefing = latestBriefing,
                            watchedFolderCount = watchedCount,
                            recentMessages = recentMessages,
                            onPartial = { partial ->
                                _microAgentState.update {
                                    it.copy(
                                        orbitalState = AgentOrbitalState.STREAMING,
                                        statusDetail = "${currentPersona.name} streaming live…",
                                        streamingReplyText = partial
                                    )
                                }
                            }
                        )

                        if (replyResult.cleanReply.isBlank()) {
                            _microAgentState.update {
                                it.copy(
                                    orbitalState = AgentOrbitalState.ERROR,
                                    statusDetail = "Empty response",
                                    inFlightUserPrompt = null,
                                    streamingReplyText = "",
                                    errorMessage = "Micro agent returned an empty response. Tap Retry."
                                )
                            }
                        } else {
                            val badge = when {
                                replyResult.referencedEntityIds.isNotEmpty() ->
                                    "Cited ${replyResult.referencedEntityIds.size} vault record(s)"
                                activeVoices.isNotEmpty() ->
                                    "Coordinated ${activeVoices.size} voice(s)"
                                else -> intentForRecord.badgeLabel
                            }
                            persistUserTurn()
                            repository.appendAgentMessage(
                                role = AgentMessageRole.AGENT,
                                content = replyResult.cleanReply,
                                intentType = intentForRecord,
                                referencedEntityIds = replyResult.referencedEntityIds,
                                actionSummary = badge,
                                personaName = currentPersona.name
                            )
                            _microAgentState.update {
                                it.copy(
                                    orbitalState = AgentOrbitalState.SUCCESS,
                                    statusDetail = "Synced across your devices",
                                    inFlightUserPrompt = null,
                                    streamingReplyText = "",
                                    errorMessage = null
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Micro agent execution failed", e)
                _microAgentState.update {
                    it.copy(
                        orbitalState = AgentOrbitalState.ERROR,
                        statusDetail = "Needs retry",
                        inFlightUserPrompt = null,
                        streamingReplyText = "",
                        errorMessage = formatFriendlyAiError(e, "Micro agent could not complete the request. Tap Retry.")
                    )
                }
            }
        }
    }

    fun saveDirectCaptureFallback(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        val currentPersona = activePersona.value
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(90)
        val draft = IsomorphicDraft(
            entityType = EntityType.CONCEPT,
            title = firstLine.ifEmpty { "Captured Idea" },
            summary = clean.take(400),
            rawContent = clean,
            sourcePlatform = SourcePlatform.MANUAL,
            sourceRef = "${currentPersona.name} · Direct Capture",
            keyClaims = clean.lineSequence()
                .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                .filter { it.length in 10..240 }
                .take(4)
                .toList(),
            tags = listOf("direct-capture", currentPersona.name.lowercase().replace(" ", "-").take(24)),
            suggestedLinkedIds = emptyList(),
            confidence = 0.78
        )
        _microAgentState.update {
            it.copy(
                orbitalState = AgentOrbitalState.SUCCESS,
                statusDetail = "Direct draft ready to commit",
                pendingCapture = draft,
                errorMessage = null,
                failedCaptureRawText = null
            )
        }
    }

    fun translateAgentMessage(sourceText: String, recordUserCommand: Boolean = false) {
        val cleanSource = sourceText.trim()
        if (cleanSource.isEmpty()) return
        val currentOrbital = _microAgentState.value.orbitalState
        if (currentOrbital == AgentOrbitalState.THINKING ||
            currentOrbital == AgentOrbitalState.STREAMING ||
            currentOrbital == AgentOrbitalState.EXECUTING_ACTION
        ) {
            return
        }

        val currentPersona = activePersona.value
        viewModelScope.launch {
            _microAgentState.update {
                it.copy(
                    orbitalState = AgentOrbitalState.THINKING,
                    statusDetail = "Translating to plain practical mode…",
                    inFlightUserPrompt = if (recordUserCommand) "Translate" else null,
                    streamingReplyText = "",
                    errorMessage = null,
                    failedCaptureRawText = null
                )
            }
            try {
                val translated = microAgentService.streamTranslateReply(
                    sourceText = cleanSource,
                    onPartial = { partial ->
                        _microAgentState.update {
                            it.copy(
                                orbitalState = AgentOrbitalState.STREAMING,
                                statusDetail = "Streaming plain practical translation…",
                                streamingReplyText = partial
                            )
                        }
                    }
                )
                if (translated.isBlank()) {
                    _microAgentState.update {
                        it.copy(
                            orbitalState = AgentOrbitalState.ERROR,
                            statusDetail = "Translation empty",
                            inFlightUserPrompt = null,
                            streamingReplyText = "",
                            errorMessage = "Translate returned empty output. Please retry."
                        )
                    }
                } else {
                    if (recordUserCommand) {
                        repository.appendAgentMessage(
                            role = AgentMessageRole.USER,
                            content = "Translate",
                            intentType = AgentIntentType.QUERY,
                            personaName = currentPersona.name
                        )
                    }
                    repository.appendAgentMessage(
                        role = AgentMessageRole.AGENT,
                        content = translated,
                        intentType = AgentIntentType.QUERY,
                        actionSummary = "Plain Practical Translation",
                        personaName = "Translate · ${currentPersona.name}"
                    )
                    _microAgentState.update {
                        it.copy(
                            orbitalState = AgentOrbitalState.SUCCESS,
                            statusDetail = "Translated to plain operational terms",
                            inFlightUserPrompt = null,
                            streamingReplyText = "",
                            errorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Translate protocol failed", e)
                _microAgentState.update {
                    it.copy(
                        orbitalState = AgentOrbitalState.ERROR,
                        statusDetail = "Translate failed",
                        inFlightUserPrompt = null,
                        streamingReplyText = "",
                        errorMessage = formatFriendlyAiError(e, "Could not translate message. Please retry.")
                    )
                }
            }
        }
    }

    fun generateSessionSummaryDraft() {
        val currentOrbital = _microAgentState.value.orbitalState
        if (currentOrbital == AgentOrbitalState.THINKING ||
            currentOrbital == AgentOrbitalState.STREAMING ||
            currentOrbital == AgentOrbitalState.EXECUTING_ACTION
        ) {
            return
        }
        val messages = (agentMessagesState.value as? StreamState.Success)?.data.orEmpty()
        if (messages.isEmpty()) {
            _statusBanner.value = "Start a conversation first before capturing a Session Summary."
            return
        }

        val currentPersona = activePersona.value
        val existingEntities = (entitiesState.value as? StreamState.Success)?.data.orEmpty()
        val transcript = messages.takeLast(14).joinToString("\n\n") { msg ->
            val speaker = if (msg.parsedRole() == AgentMessageRole.USER) {
                "Zane"
            } else {
                msg.personaName.ifBlank { currentPersona.name }
            }
            "[$speaker]: ${msg.content.take(900)}"
        }

        viewModelScope.launch {
            _microAgentState.update {
                it.copy(
                    orbitalState = AgentOrbitalState.EXECUTING_ACTION,
                    statusDetail = "Compiling Session Summary & Decision Log…",
                    inFlightUserPrompt = null,
                    streamingReplyText = "",
                    errorMessage = null,
                    failedCaptureRawText = null
                )
            }
            try {
                val summaryPrompt = buildString {
                    appendLine("Compile a structured Session Summary & Decision Log from this dialogue transcript.")
                    appendLine("Extract clear title, concise executive summary, key decisions/claims, and tags.")
                    appendLine()
                    appendLine(transcript)
                }
                val draft = aiService.normalizeRawInput(
                    rawText = summaryPrompt,
                    sourcePlatform = SourcePlatform.GEMINI,
                    sourceRef = "Session Log · ${currentPersona.name}",
                    existingEntities = existingEntities
                ).getOrThrow()

                val previewMsg = buildString {
                    append("Prepared your **Session Summary & Decision Log**: \"${draft.title}\". ")
                    append(draft.summary)
                    if (draft.keyClaims.isNotEmpty()) {
                        append("\n\nCaptured decisions & insights: ${draft.keyClaims.take(4).joinToString(" • ")}")
                    }
                    append("\n\nTap **Commit to Vault** below to preserve this session across all your devices.")
                }

                repository.appendAgentMessage(
                    role = AgentMessageRole.AGENT,
                    content = previewMsg,
                    intentType = AgentIntentType.CAPTURE,
                    referencedEntityIds = draft.suggestedLinkedIds,
                    actionSummary = "Session Summary & Decision Log Ready",
                    personaName = currentPersona.name
                )
                _microAgentState.update {
                    it.copy(
                        orbitalState = AgentOrbitalState.SUCCESS,
                        statusDetail = "Session summary draft ready to commit",
                        streamingReplyText = "",
                        pendingCapture = draft,
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Session summary generation failed", e)
                _microAgentState.update {
                    it.copy(
                        orbitalState = AgentOrbitalState.ERROR,
                        statusDetail = "Session summary failed",
                        errorMessage = formatFriendlyAiError(e, "Failed to compile session summary. Please retry."),
                        failedCaptureRawText = transcript.take(6000)
                    )
                }
            }
        }
    }

    fun commitPendingAgentCapture(onCommitted: (String) -> Unit) {
        val draft = _microAgentState.value.pendingCapture ?: return
        if (_microAgentState.value.isCommittingCapture) return
        val currentPersona = activePersona.value

        viewModelScope.launch {
            _microAgentState.update {
                it.copy(
                    isCommittingCapture = true,
                    orbitalState = AgentOrbitalState.EXECUTING_ACTION,
                    statusDetail = "Committing normalized record to Firestore…"
                )
            }
            val result = repository.createEntity(draft)
            result.fold(
                onSuccess = { newId ->
                    repository.appendSyncLog(
                        connectorName = currentPersona.name,
                        direction = SyncDirection.INGEST,
                        status = LogStatus.SUCCESS,
                        summary = "Captured ${draft.entityType.displayName} \"${draft.title.take(60)}\" directly from Command Home."
                    )
                    repository.appendAgentMessage(
                        role = AgentMessageRole.AGENT,
                        content = "Committed \"${draft.title}\" to your canonical Vault and synced across your devices.",
                        intentType = AgentIntentType.CAPTURE,
                        referencedEntityIds = listOf(newId),
                        actionSummary = "Saved to Vault",
                        personaName = currentPersona.name
                    )
                    _microAgentState.update {
                        it.copy(
                            isCommittingCapture = false,
                            pendingCapture = null,
                            orbitalState = AgentOrbitalState.SUCCESS,
                            statusDetail = "Saved \"${draft.title.take(32)}\""
                        )
                    }
                    _statusBanner.value = "Captured \"${draft.title.take(36)}\" into your Vault."
                    onCommitted(newId)
                },
                onFailure = { err ->
                    _microAgentState.update {
                        it.copy(
                            isCommittingCapture = false,
                            orbitalState = AgentOrbitalState.ERROR,
                            statusDetail = "Commit failed",
                            errorMessage = err.localizedMessage ?: "Failed to save record to Firestore."
                        )
                    }
                }
            )
        }
    }

    fun stagePendingCaptureInConverter() {
        val draft = _microAgentState.value.pendingCapture ?: return
        _converterState.value = ConverterBufferState(
            rawInput = draft.rawContent,
            selectedPlatform = draft.sourcePlatform,
            sourceRef = draft.sourceRef,
            stagedFromShareSheet = false,
            conversionState = ConversionState.PreviewReady(draft),
            isSaving = false
        )
        _microAgentState.update { it.copy(pendingCapture = null) }
    }

    fun dismissPendingAgentCapture() {
        _microAgentState.update {
            it.copy(
                pendingCapture = null,
                orbitalState = AgentOrbitalState.IDLE,
                statusDetail = "${activePersona.value.name} ready across your synced vault"
            )
        }
    }

    fun clearAgentThread() {
        viewModelScope.launch {
            val res = repository.clearAgentMessages()
            res.fold(
                onSuccess = { count ->
                    _microAgentState.value = MicroAgentUiState(
                        statusDetail = "${activePersona.value.name} ready across your synced vault"
                    )
                    _statusBanner.value = if (count > 0) "Cleared $count agent message(s)." else "Agent thread is already clear."
                },
                onFailure = { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to clear agent thread."
                }
            )
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appContext = context.applicationContext
                    val repo = IsoSyncRepository(appContext)
                    val ai = IsomorphicAiService()
                    val microAgent = MicroAgentService()
                    val folderStore = WatchedFolderStore(appContext)
                    val personaStore = ActivePersonaStore(appContext)
                    return IsoSyncViewModel(
                        appContext = appContext,
                        repository = repo,
                        aiService = ai,
                        microAgentService = microAgent,
                        secretStore = LocalConnectorSecretStore(appContext),
                        networkEngine = ConnectorNetworkEngine(),
                        folderStore = folderStore,
                        personaStore = personaStore,
                        autonomyOrchestrator = AutonomousPipelineOrchestrator(
                            context = appContext,
                            repository = repo,
                            aiService = ai,
                            folderStore = folderStore
                        )
                    ) as T
                }
            }
    }
}
