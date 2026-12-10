package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class IsoSyncRepository(private val db: FirebaseFirestore) {

    // CRITICAL: Always initialize with the named database from R.string.firestore_database_id
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google before syncing with IsoSync.")
    }

    fun observeEntities(): Flow<List<KnowledgeEntity>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/entities"
        emitAll(
            db.collection("users").document(uid).collection("entities")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        KnowledgeEntity::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeConnectors(): Flow<List<ConnectorProfile>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/connectors"
        emitAll(
            db.collection("users").document(uid).collection("connectors")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ConnectorProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSyncLogs(): Flow<List<SyncEventLog>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/sync_logs"
        emitAll(
            db.collection("users").document(uid).collection("sync_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncEventLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createEntity(draft: IsomorphicDraft): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entities"
        return try {
            val uid = requireUserId()
            val cleanTitle = draft.title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }

            val cleanSummary = draft.summary.trim().take(2000)
            val cleanRaw = draft.rawContent.trim().take(20000)
            val cleanRef = draft.sourceRef.trim().take(300)
            val device = currentDeviceLabel().take(100)
            val cleanClaims = draft.keyClaims.map { it.trim().take(280) }.filter { it.isNotEmpty() }.take(20)
            val cleanTags = draft.tags.map { it.trim().lowercase().take(40) }.filter { it.isNotEmpty() }.distinct().take(15)
            val cleanLinks = draft.suggestedLinkedIds.filter { it.isNotBlank() }.distinct().take(30)
            val boundedConfidence = draft.confidence.coerceIn(0.0, 1.0)

            val canonicalJson = IsomorphicFormatter.buildCanonicalJson(
                entityType = draft.entityType,
                title = cleanTitle,
                summary = cleanSummary,
                sourcePlatform = draft.sourcePlatform,
                sourceRef = cleanRef,
                sourceDevice = device,
                keyClaims = cleanClaims,
                tags = cleanTags,
                linkedEntityIds = cleanLinks,
                schemaVersion = 1L,
                confidence = boundedConfidence,
                domainAttributes = draft.domainAttributes
            ).take(25000)

            val docRef = db.collection("users").document(uid).collection("entities").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "entityType" to draft.entityType.name,
                "title" to cleanTitle,
                "summary" to cleanSummary,
                "rawContent" to cleanRaw,
                "canonicalJson" to canonicalJson,
                "sourcePlatform" to draft.sourcePlatform.name,
                "sourceRef" to cleanRef,
                "sourceDevice" to device,
                "keyClaims" to cleanClaims,
                "tags" to cleanTags,
                "linkedEntityIds" to cleanLinks,
                "schemaVersion" to 1L,
                "isomorphicConfidence" to boundedConfidence,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateEntity(
        entityId: String,
        entityType: EntityType,
        title: String,
        summary: String,
        sourcePlatform: SourcePlatform,
        sourceRef: String,
        keyClaims: List<String>,
        tags: List<String>,
        linkedEntityIds: List<String>,
        nextSchemaVersion: Long,
        confidence: Double
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entities/$entityId"
        return try {
            val uid = requireUserId()
            require(entityId.isNotBlank()) { "Entity ID must not be blank." }
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }

            val cleanSummary = summary.trim().take(2000)
            val cleanRef = sourceRef.trim().take(300)
            val device = currentDeviceLabel().take(100)
            val cleanClaims = keyClaims.map { it.trim().take(280) }.filter { it.isNotEmpty() }.take(20)
            val cleanTags = tags.map { it.trim().lowercase().take(40) }.filter { it.isNotEmpty() }.distinct().take(15)
            val cleanLinks = linkedEntityIds.filter { it.isNotBlank() && it != entityId }.distinct().take(30)
            val boundedVersion = nextSchemaVersion.coerceIn(1L, 100L)
            val boundedConfidence = confidence.coerceIn(0.0, 1.0)

            val canonicalJson = IsomorphicFormatter.buildCanonicalJson(
                entityType = entityType,
                title = cleanTitle,
                summary = cleanSummary,
                sourcePlatform = sourcePlatform,
                sourceRef = cleanRef,
                sourceDevice = device,
                keyClaims = cleanClaims,
                tags = cleanTags,
                linkedEntityIds = cleanLinks,
                schemaVersion = boundedVersion,
                confidence = boundedConfidence
            ).take(25000)

            val docRef = db.collection("users").document(uid).collection("entities").document(entityId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "entityType" to entityType.name,
                    "title" to cleanTitle,
                    "summary" to cleanSummary,
                    "canonicalJson" to canonicalJson,
                    "sourcePlatform" to sourcePlatform.name,
                    "sourceRef" to cleanRef,
                    "sourceDevice" to device,
                    "keyClaims" to cleanClaims,
                    "tags" to cleanTags,
                    "linkedEntityIds" to cleanLinks,
                    "schemaVersion" to boundedVersion,
                    "isomorphicConfidence" to boundedConfidence,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateEntityLinks(entityId: String, linkedEntityIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entities/$entityId"
        return try {
            val uid = requireUserId()
            require(entityId.isNotBlank()) { "Entity ID must not be blank." }
            val cleanLinks = linkedEntityIds.filter { it.isNotBlank() && it != entityId }.distinct().take(30)
            val docRef = db.collection("users").document(uid).collection("entities").document(entityId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "linkedEntityIds" to cleanLinks,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteEntity(entityId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entities/$entityId"
        return try {
            val uid = requireUserId()
            require(entityId.isNotBlank()) { "Entity ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("entities").document(entityId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createConnector(
        name: String,
        connectorType: ConnectorType,
        platformLabel: String,
        endpointUrl: String,
        httpMethod: ConnectorHttpMethod,
        authHeaderName: String,
        localTokenConfigured: Boolean,
        initialNote: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/connectors"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Connector name cannot be empty." }
            val cleanPlatform = platformLabel.trim().ifEmpty { connectorType.displayName }.take(60)
            val docRef = db.collection("users").document(uid).collection("connectors").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "connectorType" to connectorType.name,
                "platformLabel" to cleanPlatform,
                "endpointUrl" to endpointUrl.trim().take(500),
                "httpMethod" to httpMethod.name,
                "authHeaderName" to authHeaderName.trim().take(80),
                "localTokenConfigured" to localTokenConfigured,
                "lastSyncStatus" to SyncStatus.READY.name,
                "lastLatencyMs" to 0L,
                "lastSyncNote" to initialNote.trim().take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConnectorConfig(
        connectorId: String,
        name: String,
        connectorType: ConnectorType,
        platformLabel: String,
        endpointUrl: String,
        httpMethod: ConnectorHttpMethod,
        authHeaderName: String,
        localTokenConfigured: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/connectors/$connectorId"
        return try {
            val uid = requireUserId()
            require(connectorId.isNotBlank()) { "Connector ID must not be blank." }
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Connector name cannot be empty." }
            val cleanPlatform = platformLabel.trim().ifEmpty { connectorType.displayName }.take(60)
            val docRef = db.collection("users").document(uid).collection("connectors").document(connectorId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "connectorType" to connectorType.name,
                    "platformLabel" to cleanPlatform,
                    "endpointUrl" to endpointUrl.trim().take(500),
                    "httpMethod" to httpMethod.name,
                    "authHeaderName" to authHeaderName.trim().take(80),
                    "localTokenConfigured" to localTokenConfigured,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordConnectorSync(
        connectorId: String,
        status: SyncStatus,
        latencyMs: Long,
        note: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/connectors/$connectorId"
        return try {
            val uid = requireUserId()
            require(connectorId.isNotBlank()) { "Connector ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("connectors").document(connectorId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lastSyncStatus" to status.name,
                    "lastLatencyMs" to latencyMs.coerceIn(0L, 600000L),
                    "lastSyncNote" to note.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConnector(connectorId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/connectors/$connectorId"
        return try {
            val uid = requireUserId()
            require(connectorId.isNotBlank()) { "Connector ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("connectors").document(connectorId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendSyncLog(
        connectorName: String,
        direction: SyncDirection,
        status: LogStatus,
        summary: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sync_logs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("sync_logs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "connectorName" to connectorName.trim().ifEmpty { "IsoSync" }.take(100),
                "direction" to direction.name,
                "status" to status.name,
                "summary" to summary.trim().ifEmpty { "Sync completed" }.take(400),
                "deviceLabel" to currentDeviceLabel().take(100),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchEntitiesOnce(): Result<List<KnowledgeEntity>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entities"
        return try {
            val uid = requireUserId()
            path = "users/$uid/entities"
            val snapshot = db.collection("users").document(uid).collection("entities")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .get()
                .await()
            val list = snapshot.toObjects(
                KnowledgeEntity::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeAutonomyEvents(): Flow<List<AutonomyEvent>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/autonomy_events"
        emitAll(
            db.collection("users").document(uid).collection("autonomy_events")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AutonomyEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAutonomyBriefings(): Flow<List<AutonomyBriefing>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/autonomy_briefings"
        emitAll(
            db.collection("users").document(uid).collection("autonomy_briefings")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AutonomyBriefing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordAutonomyEvent(
        actionType: AutonomyActionType,
        entityId: String,
        secondaryEntityId: String = "",
        title: String,
        detail: String,
        sourceFile: String = "",
        rollbackJson: String = ""
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/autonomy_events"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("autonomy_events").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "actionType" to actionType.name,
                "entityId" to entityId.trim().take(128),
                "secondaryEntityId" to secondaryEntityId.trim().take(128),
                "title" to title.trim().ifEmpty { actionType.displayName }.take(180),
                "detail" to detail.trim().take(1000),
                "sourceFile" to sourceFile.trim().take(300),
                "deviceLabel" to currentDeviceLabel().take(100),
                "undone" to false,
                "rollbackJson" to rollbackJson.take(15000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAutonomyEventUndone(eventId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/autonomy_events/$eventId"
        return try {
            val uid = requireUserId()
            require(eventId.isNotBlank()) { "Event ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("autonomy_events").document(eventId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "undone" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAutonomyBriefing(
        draft: GeneratedBriefingDraft,
        analyzedEntityCount: Int
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/autonomy_briefings"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("autonomy_briefings").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "headline" to draft.headline.trim().ifEmpty { "Vault Intelligence Briefing" }.take(200),
                "convergences" to draft.convergences.map { it.trim().take(280) }.filter { it.isNotEmpty() }.take(8),
                "contradictions" to draft.contradictions.map { it.trim().take(280) }.filter { it.isNotEmpty() }.take(8),
                "knowledgeGaps" to draft.knowledgeGaps.map { it.trim().take(280) }.filter { it.isNotEmpty() }.take(8),
                "recommendedActions" to draft.recommendedActions.map { it.trim().take(280) }.filter { it.isNotEmpty() }.take(8),
                "analyzedEntityCount" to analyzedEntityCount.coerceIn(0, 10000).toLong(),
                "deviceLabel" to currentDeviceLabel().take(100),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeAgentMessages(): Flow<List<AgentMessage>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/agent_messages"
        emitAll(
            db.collection("users").document(uid).collection("agent_messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AgentMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).reversed()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun appendAgentMessage(
        role: AgentMessageRole,
        content: String,
        intentType: AgentIntentType,
        referencedEntityIds: List<String> = emptyList(),
        actionSummary: String = "",
        personaName: String = ""
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agent_messages"
        return try {
            val uid = requireUserId()
            val cleanContent = content.trim().take(6000)
            require(cleanContent.isNotEmpty()) { "Message content cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("agent_messages").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to role.name,
                "content" to cleanContent,
                "intentType" to intentType.name,
                "referencedEntityIds" to referencedEntityIds.filter { it.isNotBlank() }.distinct().take(10),
                "actionSummary" to actionSummary.trim().take(240),
                "personaName" to personaName.trim().take(60),
                "deviceLabel" to currentDeviceLabel().take(100),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAgentMessages(): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agent_messages"
        return try {
            val uid = requireUserId()
            path = "users/$uid/agent_messages"
            val snapshot = db.collection("users").document(uid).collection("agent_messages")
                .limit(100)
                .get()
                .await()
            if (snapshot.isEmpty) return Result.success(0)
            val batch = db.batch()
            snapshot.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(snapshot.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observePersonaProfiles(): Flow<List<PersonaProfile>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/persona_profiles"
        emitAll(
            db.collection("users").document(uid).collection("persona_profiles")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PersonaProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPersonaProfile(
        name: String,
        tagline: String,
        instructionText: String,
        enableResonanceAction: Boolean,
        enableMultiEntity: Boolean,
        accentStyle: PersonaAccentStyle
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/persona_profiles"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            val cleanInstruction = instructionText.trim().take(12000)
            require(cleanName.isNotEmpty()) { "Persona name cannot be empty." }
            require(cleanInstruction.isNotEmpty()) { "Instruction document cannot be empty." }

            val docRef = db.collection("users").document(uid).collection("persona_profiles").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "tagline" to tagline.trim().take(140),
                "instructionText" to cleanInstruction,
                "enableResonanceAction" to enableResonanceAction,
                "enableMultiEntity" to enableMultiEntity,
                "accentStyle" to accentStyle.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePersonaProfile(
        profileId: String,
        name: String,
        tagline: String,
        instructionText: String,
        enableResonanceAction: Boolean,
        enableMultiEntity: Boolean,
        accentStyle: PersonaAccentStyle
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/persona_profiles/$profileId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank()) { "Profile ID cannot be blank." }
            val cleanName = name.trim().take(60)
            val cleanInstruction = instructionText.trim().take(12000)
            require(cleanName.isNotEmpty()) { "Persona name cannot be empty." }
            require(cleanInstruction.isNotEmpty()) { "Instruction document cannot be empty." }

            val docRef = db.collection("users").document(uid).collection("persona_profiles").document(profileId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "tagline" to tagline.trim().take(140),
                    "instructionText" to cleanInstruction,
                    "enableResonanceAction" to enableResonanceAction,
                    "enableMultiEntity" to enableMultiEntity,
                    "accentStyle" to accentStyle.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePersonaProfile(profileId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/persona_profiles/$profileId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank()) { "Profile ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("persona_profiles").document(profileId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
