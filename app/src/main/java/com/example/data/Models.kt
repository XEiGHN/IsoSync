package com.example.data

import android.os.Build
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EntityType(val displayName: String) {
    PROJECT("Project"),
    THEORY("Theory"),
    CONCEPT("Concept");

    companion object {
        fun fromRaw(raw: String?): EntityType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CONCEPT
    }
}

enum class SourcePlatform(val displayName: String, val shortCode: String) {
    GEMINI("Gemini", "GEM"),
    CHATGPT("ChatGPT", "GPT"),
    CLAUDE("Claude", "CLD"),
    PERPLEXITY("Perplexity", "PPX"),
    GOOGLE_DRIVE("Google Drive", "DRV"),
    CUSTOM_API("Custom API", "API"),
    MANUAL("Manual", "MAN");

    companion object {
        fun fromRaw(raw: String?): SourcePlatform =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class ConnectorType(val displayName: String) {
    GOOGLE_DRIVE_DOC("Google Drive / Docs"),
    REST_API("REST API"),
    WEBHOOK("Webhook");

    companion object {
        fun fromRaw(raw: String?): ConnectorType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REST_API
    }
}

enum class ConnectorHttpMethod(val label: String) {
    GET("GET"),
    POST("POST"),
    DRIVE_SAF("DRIVE_SAF");

    companion object {
        fun fromRaw(raw: String?): ConnectorHttpMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: POST
    }
}

enum class SyncStatus(val displayName: String) {
    READY("Ready"),
    SYNCED("Synced"),
    ERROR("Error");

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: READY
    }
}

enum class SyncDirection(val displayName: String) {
    INGEST("Ingest"),
    EXPORT("Export"),
    CONVERT("Convert"),
    WEBHOOK_SYNC("API Sync");

    companion object {
        fun fromRaw(raw: String?): SyncDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CONVERT
    }
}

enum class LogStatus(val displayName: String) {
    SUCCESS("Success"),
    ERROR("Error");

    companion object {
        fun fromRaw(raw: String?): LogStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SUCCESS
    }
}

enum class IsomorphicFormat(val label: String, val extension: String, val mimeType: String) {
    CANONICAL_JSON("Canonical JSON", "json", "application/json"),
    MARKDOWN("Markdown", "md", "text/markdown"),
    YAML("YAML", "yaml", "text/plain"),
    AI_CONTEXT_PROMPT("AI Context", "txt", "text/plain")
}

@Keep
@IgnoreExtraProperties
data class KnowledgeEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entityType: String = EntityType.CONCEPT.name,
    val title: String = "",
    val summary: String = "",
    val rawContent: String = "",
    val canonicalJson: String = "",
    val sourcePlatform: String = SourcePlatform.MANUAL.name,
    val sourceRef: String = "",
    val sourceDevice: String = "",
    val keyClaims: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val linkedEntityIds: List<String> = emptyList(),
    val schemaVersion: Long = 1L,
    val isomorphicConfidence: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): EntityType = EntityType.fromRaw(entityType)
    fun parsedPlatform(): SourcePlatform = SourcePlatform.fromRaw(sourcePlatform)
}

@Keep
@IgnoreExtraProperties
data class ConnectorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val connectorType: String = ConnectorType.REST_API.name,
    val platformLabel: String = "",
    val endpointUrl: String = "",
    val httpMethod: String = ConnectorHttpMethod.POST.name,
    val authHeaderName: String = "Authorization",
    val localTokenConfigured: Boolean = false,
    val lastSyncStatus: String = SyncStatus.READY.name,
    val lastLatencyMs: Long = 0L,
    val lastSyncNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): ConnectorType = ConnectorType.fromRaw(connectorType)
    fun parsedMethod(): ConnectorHttpMethod = ConnectorHttpMethod.fromRaw(httpMethod)
    fun parsedStatus(): SyncStatus = SyncStatus.fromRaw(lastSyncStatus)
}

@Keep
@IgnoreExtraProperties
data class SyncEventLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val connectorName: String = "",
    val direction: String = SyncDirection.CONVERT.name,
    val status: String = LogStatus.SUCCESS.name,
    val summary: String = "",
    val deviceLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedDirection(): SyncDirection = SyncDirection.fromRaw(direction)
    fun parsedStatus(): LogStatus = LogStatus.fromRaw(status)
}

data class IsomorphicDraft(
    val entityType: EntityType,
    val title: String,
    val summary: String,
    val rawContent: String,
    val sourcePlatform: SourcePlatform,
    val sourceRef: String,
    val keyClaims: List<String>,
    val tags: List<String>,
    val suggestedLinkedIds: List<String>,
    val confidence: Double,
    val domainAttributes: Map<String, String> = emptyMap(),
    val mergeTargetEntityId: String? = null,
    val mergeRationale: String = ""
)

enum class AutonomyActionType(val displayName: String) {
    AUTO_INGEST("Auto-Ingested"),
    AUTO_MERGE("Auto-Merged"),
    AUTO_LINK("Auto-Linked"),
    BRIEFING_UPDATED("AI Briefing");

    companion object {
        fun fromRaw(raw: String?): AutonomyActionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO_INGEST
    }
}

@Keep
@IgnoreExtraProperties
data class AutonomyEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actionType: String = AutonomyActionType.AUTO_INGEST.name,
    val entityId: String = "",
    val secondaryEntityId: String = "",
    val title: String = "",
    val detail: String = "",
    val sourceFile: String = "",
    val deviceLabel: String = "",
    val undone: Boolean = false,
    val rollbackJson: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedAction(): AutonomyActionType = AutonomyActionType.fromRaw(actionType)
}

@Keep
@IgnoreExtraProperties
data class AutonomyBriefing(
    @DocumentId val id: String = "",
    val userId: String = "",
    val headline: String = "",
    val convergences: List<String> = emptyList(),
    val contradictions: List<String> = emptyList(),
    val knowledgeGaps: List<String> = emptyList(),
    val recommendedActions: List<String> = emptyList(),
    val analyzedEntityCount: Long = 0L,
    val deviceLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class WatchedFolderConfig(
    val uriString: String,
    val displayName: String,
    val addedAtMs: Long,
    val lastFileCount: Int = 0,
    val lastScannedMs: Long = 0L
)

data class DiscoveredConceptLink(
    val sourceEntityId: String,
    val targetEntityId: String,
    val rationale: String,
    val confidence: Double
)

data class GeneratedBriefingDraft(
    val headline: String,
    val convergences: List<String>,
    val contradictions: List<String>,
    val knowledgeGaps: List<String>,
    val recommendedActions: List<String>
)

enum class AgentMessageRole {
    USER,
    AGENT;

    companion object {
        fun fromRaw(raw: String?): AgentMessageRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AGENT
    }
}

enum class AgentIntentType(val badgeLabel: String) {
    QUERY("Vault Query"),
    CAPTURE("Idea Capture"),
    AUTONOMY_ACTION("Autonomy Action"),
    ONBOARDING("Guide");

    companion object {
        fun fromRaw(raw: String?): AgentIntentType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUERY
    }
}

enum class AgentOrbitalState(val statusText: String) {
    IDLE("Orbital Ready"),
    THINKING("Synthesizing…"),
    STREAMING("Streaming Live…"),
    EXECUTING_ACTION("Executing Pipeline…"),
    SUCCESS("Synced"),
    ERROR("Attention Needed")
}

enum class PersonaAccentStyle(val displayName: String) {
    CYAN("Electric Cyan"),
    INDIGO("Luminous Indigo"),
    EMERALD("Resonant Emerald");

    companion object {
        fun fromRaw(raw: String?): PersonaAccentStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CYAN
    }
}

@Keep
@IgnoreExtraProperties
data class PersonaProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val tagline: String = "",
    val instructionText: String = "",
    val enableResonanceAction: Boolean = false,
    val enableMultiEntity: Boolean = true,
    val accentStyle: String = PersonaAccentStyle.CYAN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedAccent(): PersonaAccentStyle = PersonaAccentStyle.fromRaw(accentStyle)
}

@Keep
@IgnoreExtraProperties
data class AgentMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = AgentMessageRole.AGENT.name,
    val content: String = "",
    val intentType: String = AgentIntentType.QUERY.name,
    val referencedEntityIds: List<String> = emptyList(),
    val actionSummary: String = "",
    val personaName: String = "",
    val deviceLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedRole(): AgentMessageRole = AgentMessageRole.fromRaw(role)
    fun parsedIntent(): AgentIntentType = AgentIntentType.fromRaw(intentType)
}

fun currentDeviceLabel(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    val combined = when {
        model.isBlank() && manufacturer.isBlank() -> "Android Device"
        model.startsWith(manufacturer, ignoreCase = true) -> model
        manufacturer.isBlank() -> model
        else -> "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
    }
    return combined.take(96)
}
