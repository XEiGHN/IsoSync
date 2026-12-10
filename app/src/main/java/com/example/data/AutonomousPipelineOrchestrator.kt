package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import org.json.JSONObject

private const val ORCH_TAG = "AutonomyOrchestrator"

sealed interface SweepProgress {
    data object Idle : SweepProgress
    data class Running(val stage: String) : SweepProgress
    data class Completed(val summary: String) : SweepProgress
    data class Error(val message: String) : SweepProgress
}

data class SweepOutcome(
    val scannedFiles: Int,
    val ingestedCount: Int,
    val mergedCount: Int,
    val failedFileCount: Int,
    val inaccessibleFolders: List<String>,
    val linksWiredCount: Int,
    val briefingGenerated: Boolean,
    val summary: String
)

class AutonomousPipelineOrchestrator(
    private val context: Context,
    private val repository: IsoSyncRepository,
    private val aiService: IsomorphicAiService,
    private val folderStore: WatchedFolderStore
) {

    suspend fun runSweep(
        triggerLabel: String,
        forceIntelligenceRefresh: Boolean = false,
        onProgress: (String) -> Unit = {}
    ): Result<SweepOutcome> {
        if (Firebase.auth.currentUser == null) {
            return Result.failure(IllegalStateException("Sign in with Google to run autonomous sweeps."))
        }
        if (!sweepMutex.tryLock()) {
            return Result.failure(IllegalStateException("An autonomous sweep is already in progress."))
        }

        return try {
            val local = folderStore.getSnapshot()
            val folders = local.watchedFolders

            var ingested = 0
            var merged = 0
            var failedFiles = 0
            var lastFileError: String? = null
            val inaccessibleFolders = mutableListOf<String>()
            var linksWired = 0
            var briefingCreated = false
            var scannedFiles = 0

            onProgress("Loading current vault state…")
            val entitiesResult = repository.fetchEntitiesOnce()
            val workingEntities = entitiesResult.getOrElse { err ->
                return Result.failure(err)
            }.toMutableList()

            // 1. Scan Watched Folders for SHA-256 deltas (new & edited files)
            val folderFileCounts = mutableMapOf<String, Int>()
            if (folders.isNotEmpty()) {
                onProgress("Scanning ${folders.size} watched folder(s) for changes…")
                val knownHashes = folderStore.getFileHashes()
                val scanReport = WatchedFolderScanner.scanForChanges(
                    context = context,
                    folders = folders,
                    knownHashes = knownHashes,
                    maxChangedPerSweep = 5
                )
                scannedFiles = scanReport.totalEligibleFiles
                folderFileCounts.putAll(scanReport.folderFileCounts)
                inaccessibleFolders.addAll(scanReport.inaccessibleFolders)

                for ((index, changed) in scanReport.changedFiles.withIndex()) {
                    onProgress("Normalizing ${index + 1}/${scanReport.changedFiles.size}: ${changed.fileName}")
                    val sourceRefLabel = "${changed.folderName}/${changed.fileName}"
                    val normResult = aiService.normalizeRawInput(
                        rawText = changed.content,
                        sourcePlatform = changed.inferredPlatform,
                        sourceRef = sourceRefLabel,
                        existingEntities = workingEntities
                    )

                    val draft = normResult.getOrNull()
                    if (draft == null) {
                        failedFiles++
                        lastFileError = normResult.exceptionOrNull()?.localizedMessage
                        Log.w(ORCH_TAG, "Skipping ${changed.fileName}: $lastFileError")
                        continue
                    }

                    // Determine merge target: exact sourceRef match OR Gemini duplicate/evolution match
                    val mergeTarget = workingEntities.firstOrNull {
                        it.sourceRef.equals(sourceRefLabel, ignoreCase = true)
                    } ?: draft.mergeTargetEntityId?.let { targetId ->
                        workingEntities.firstOrNull { it.id == targetId }
                    }

                    if (mergeTarget != null) {
                        val rollbackJson = serializeEntityRollback(mergeTarget, changed.fileUri)
                        val mergedClaims = (mergeTarget.keyClaims + draft.keyClaims)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .take(20)
                        val mergedTags = (mergeTarget.tags + draft.tags)
                            .map { it.trim().lowercase() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .take(15)
                        val nextVersion = (mergeTarget.schemaVersion + 1L).coerceAtMost(100L)
                        val mergedTitle = draft.title.ifBlank { mergeTarget.title }
                        val mergedSummary = draft.summary.ifBlank { mergeTarget.summary }

                        val updateRes = repository.updateEntity(
                            entityId = mergeTarget.id,
                            entityType = draft.entityType,
                            title = mergedTitle,
                            summary = mergedSummary,
                            sourcePlatform = changed.inferredPlatform,
                            sourceRef = sourceRefLabel,
                            keyClaims = mergedClaims,
                            tags = mergedTags,
                            linkedEntityIds = mergeTarget.linkedEntityIds,
                            nextSchemaVersion = nextVersion,
                            confidence = draft.confidence
                        )
                        if (updateRes.isSuccess) {
                            merged++
                            folderStore.recordProcessedHash(changed.fileUri, changed.sha256)
                            val updatedInMemory = mergeTarget.copy(
                                entityType = draft.entityType.name,
                                title = mergedTitle,
                                summary = mergedSummary,
                                sourcePlatform = changed.inferredPlatform.name,
                                sourceRef = sourceRefLabel,
                                keyClaims = mergedClaims,
                                tags = mergedTags,
                                schemaVersion = nextVersion,
                                isomorphicConfidence = draft.confidence
                            )
                            val idx = workingEntities.indexOfFirst { it.id == mergeTarget.id }
                            if (idx >= 0) workingEntities[idx] = updatedInMemory

                            val rationale = draft.mergeRationale.ifBlank {
                                if (changed.isRevision) "Detected edited file in watched folder and upgraded schema to v$nextVersion."
                                else "Detected duplicate/overlapping entity and merged claims into v$nextVersion."
                            }
                            repository.recordAutonomyEvent(
                                actionType = AutonomyActionType.AUTO_MERGE,
                                entityId = mergeTarget.id,
                                title = "Upgraded \"${mergedTitle.take(80)}\" to v$nextVersion",
                                detail = rationale,
                                sourceFile = sourceRefLabel,
                                rollbackJson = rollbackJson
                            )
                        } else {
                            failedFiles++
                            lastFileError = updateRes.exceptionOrNull()?.localizedMessage
                        }
                    } else {
                        val createRes = repository.createEntity(draft)
                        val newId = createRes.getOrNull()
                        if (newId != null) {
                            ingested++
                            folderStore.recordProcessedHash(changed.fileUri, changed.sha256)

                            // Wire suggested bidirectional links
                            draft.suggestedLinkedIds.forEach { targetId ->
                                val target = workingEntities.firstOrNull { it.id == targetId }
                                if (target != null && newId !in target.linkedEntityIds) {
                                    val updatedLinks = (target.linkedEntityIds + newId).distinct().take(30)
                                    repository.updateEntityLinks(targetId, updatedLinks)
                                    val tIdx = workingEntities.indexOfFirst { it.id == targetId }
                                    if (tIdx >= 0) {
                                        workingEntities[tIdx] = target.copy(linkedEntityIds = updatedLinks)
                                    }
                                }
                            }

                            workingEntities.add(
                                0,
                                KnowledgeEntity(
                                    id = newId,
                                    entityType = draft.entityType.name,
                                    title = draft.title,
                                    summary = draft.summary,
                                    rawContent = draft.rawContent,
                                    sourcePlatform = draft.sourcePlatform.name,
                                    sourceRef = sourceRefLabel,
                                    sourceDevice = currentDeviceLabel(),
                                    keyClaims = draft.keyClaims,
                                    tags = draft.tags,
                                    linkedEntityIds = draft.suggestedLinkedIds,
                                    schemaVersion = 1L,
                                    isomorphicConfidence = draft.confidence
                                )
                            )

                            val rollbackJson = JSONObject().apply {
                                put("fileUri", changed.fileUri)
                            }.toString()

                            repository.recordAutonomyEvent(
                                actionType = AutonomyActionType.AUTO_INGEST,
                                entityId = newId,
                                title = "Auto-ingested ${draft.entityType.displayName}: ${draft.title.take(80)}",
                                detail = "Normalized from $sourceRefLabel (${(draft.confidence * 100).toInt()}% match) with ${draft.keyClaims.size} claims.",
                                sourceFile = sourceRefLabel,
                                rollbackJson = rollbackJson
                            )
                        } else {
                            failedFiles++
                            lastFileError = createRes.exceptionOrNull()?.localizedMessage
                        }
                    }
                }
            }

            // 2. Autonomous Cross-Platform Concept Linking
            val shouldRunIntelligence = ingested > 0 || merged > 0 || forceIntelligenceRefresh
            if (shouldRunIntelligence && workingEntities.size >= 2) {
                onProgress("Discovering cross-platform concept links…")
                linksWired = runConceptDiscoveryPass(workingEntities)
            }

            // 3. Proactive AI Briefing (Convergences, Contradictions & Gaps)
            if (shouldRunIntelligence && workingEntities.isNotEmpty()) {
                onProgress("Synthesizing proactive AI intelligence briefing…")
                val briefRes = aiService.generateIntelligenceBriefing(workingEntities)
                briefRes.getOrNull()?.let { briefingDraft ->
                    val savedBrief = repository.saveAutonomyBriefing(briefingDraft, workingEntities.size)
                    if (savedBrief.isSuccess) {
                        briefingCreated = true
                        repository.recordAutonomyEvent(
                            actionType = AutonomyActionType.BRIEFING_UPDATED,
                            entityId = savedBrief.getOrDefault(""),
                            title = briefingDraft.headline.take(140),
                            detail = "${briefingDraft.convergences.size} convergences · ${briefingDraft.contradictions.size} contradictions · ${briefingDraft.knowledgeGaps.size} gaps.",
                            sourceFile = triggerLabel
                        )
                    }
                }
            }

            val summary = buildString {
                if (folders.isEmpty() && !forceIntelligenceRefresh) {
                    append("No watched folders selected yet.")
                } else {
                    append("$triggerLabel: ")
                    val parts = mutableListOf<String>()
                    if (scannedFiles > 0) parts.add("$scannedFiles files checked")
                    if (ingested > 0) parts.add("$ingested ingested")
                    if (merged > 0) parts.add("$merged merged/upgraded")
                    if (linksWired > 0) parts.add("$linksWired links wired")
                    if (briefingCreated) parts.add("briefing updated")
                    if (failedFiles > 0) parts.add("$failedFiles skipped (AI/sync error)")
                    if (inaccessibleFolders.isNotEmpty()) {
                        parts.add("re-grant folder access: ${inaccessibleFolders.joinToString(", ")}")
                    }
                    if (parts.isEmpty()) append("Vault up to date (0 file changes).")
                    else append(parts.joinToString(" · "))
                    if (failedFiles > 0 && ingested == 0 && merged == 0 && !lastFileError.isNullOrBlank()) {
                        append(" — ${lastFileError.take(110)}")
                    }
                }
            }

            folderStore.recordSweepOutcome(summary, folderFileCounts)
            if (ingested > 0 || merged > 0 || linksWired > 0 || briefingCreated || failedFiles > 0) {
                repository.appendSyncLog(
                    connectorName = "Autonomy Engine",
                    direction = SyncDirection.INGEST,
                    status = if (failedFiles > 0 && ingested == 0 && merged == 0) LogStatus.ERROR else LogStatus.SUCCESS,
                    summary = summary
                )
            }

            Result.success(
                SweepOutcome(
                    scannedFiles = scannedFiles,
                    ingestedCount = ingested,
                    mergedCount = merged,
                    failedFileCount = failedFiles,
                    inaccessibleFolders = inaccessibleFolders,
                    linksWiredCount = linksWired,
                    briefingGenerated = briefingCreated,
                    summary = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(ORCH_TAG, "Autonomous sweep failed", e)
            Result.failure(e)
        } finally {
            sweepMutex.unlock()
        }
    }

    suspend fun runConceptDiscoveryOnly(): Result<Int> {
        if (Firebase.auth.currentUser == null) {
            return Result.failure(IllegalStateException("Sign in required."))
        }
        val entities = repository.fetchEntitiesOnce().getOrElse { return Result.failure(it) }.toMutableList()
        if (entities.size < 2) {
            return Result.success(0)
        }
        val count = runConceptDiscoveryPass(entities)
        return Result.success(count)
    }

    suspend fun generateBriefingOnly(): Result<String> {
        val entities = repository.fetchEntitiesOnce().getOrElse { return Result.failure(it) }
        if (entities.isEmpty()) {
            return Result.failure(IllegalStateException("Add at least 1 record to your vault before generating a briefing."))
        }
        val draft = aiService.generateIntelligenceBriefing(entities).getOrElse { return Result.failure(it) }
        val savedId = repository.saveAutonomyBriefing(draft, entities.size).getOrElse { return Result.failure(it) }
        val cleanHeadline = draft.headline.trim().ifEmpty { "Vault Intelligence Briefing Updated" }
        repository.recordAutonomyEvent(
            actionType = AutonomyActionType.BRIEFING_UPDATED,
            entityId = savedId,
            title = cleanHeadline.take(140),
            detail = "${draft.convergences.size} convergences · ${draft.contradictions.size} tensions · ${draft.recommendedActions.size} next steps.",
            sourceFile = "Manual Briefing Refresh"
        )
        return Result.success(cleanHeadline)
    }

    suspend fun undoAutonomyEvent(
        event: AutonomyEvent,
        allEntities: List<KnowledgeEntity>
    ): Result<String> {
        if (event.undone) {
            return Result.failure(IllegalStateException("This action was already undone."))
        }

        return when (event.parsedAction()) {
            AutonomyActionType.AUTO_INGEST -> {
                if (event.entityId.isBlank()) {
                    return Result.failure(IllegalStateException("Missing entity reference for undo."))
                }
                val delRes = repository.deleteEntity(event.entityId)
                if (delRes.isFailure) return Result.failure(delRes.exceptionOrNull()!!)
                // Clean up reverse links
                allEntities.filter { event.entityId in it.linkedEntityIds }.forEach { linked ->
                    repository.updateEntityLinks(
                        linked.id,
                        linked.linkedEntityIds.filterNot { it == event.entityId }
                    )
                }
                // Clear stored file fingerprint so the file can be cleanly re-ingested if desired
                extractRollbackFileUri(event.rollbackJson)?.let { uri ->
                    folderStore.removeProcessedHash(uri)
                }
                repository.markAutonomyEventUndone(event.id)
                Result.success("Reverted auto-ingested record and cleared its local file fingerprint.")
            }

            AutonomyActionType.AUTO_MERGE -> {
                if (event.entityId.isBlank() || event.rollbackJson.isBlank()) {
                    return Result.failure(IllegalStateException("No pre-merge rollback snapshot available."))
                }
                try {
                    val snap = JSONObject(event.rollbackJson)
                    val prevType = EntityType.fromRaw(snap.optString("entityType", "CONCEPT"))
                    val prevTitle = snap.optString("title").ifBlank { return Result.failure(IllegalStateException("Corrupt rollback snapshot.")) }
                    val prevSummary = snap.optString("summary", "")
                    val prevPlatform = SourcePlatform.fromRaw(snap.optString("sourcePlatform", "MANUAL"))
                    val prevRef = snap.optString("sourceRef", "")
                    val prevClaims = readJsonStringList(snap.optJSONArray("keyClaims"))
                    val prevTags = readJsonStringList(snap.optJSONArray("tags"))
                    val prevLinks = readJsonStringList(snap.optJSONArray("linkedEntityIds"))
                    val prevVersion = snap.optLong("schemaVersion", 1L).coerceIn(1L, 100L)
                    val prevConfidence = snap.optDouble("isomorphicConfidence", 0.85).coerceIn(0.0, 1.0)

                    val restoreRes = repository.updateEntity(
                        entityId = event.entityId,
                        entityType = prevType,
                        title = prevTitle,
                        summary = prevSummary,
                        sourcePlatform = prevPlatform,
                        sourceRef = prevRef,
                        keyClaims = prevClaims,
                        tags = prevTags,
                        linkedEntityIds = prevLinks,
                        nextSchemaVersion = prevVersion,
                        confidence = prevConfidence
                    )
                    if (restoreRes.isFailure) return Result.failure(restoreRes.exceptionOrNull()!!)
                    val fileUri = snap.optString("fileUri").trim()
                    if (fileUri.isNotEmpty()) {
                        folderStore.removeProcessedHash(fileUri)
                    }
                    repository.markAutonomyEventUndone(event.id)
                    Result.success("Restored \"$prevTitle\" back to v$prevVersion.")
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }

            AutonomyActionType.AUTO_LINK -> {
                val src = allEntities.firstOrNull { it.id == event.entityId }
                val dst = allEntities.firstOrNull { it.id == event.secondaryEntityId }
                if (src != null && event.secondaryEntityId in src.linkedEntityIds) {
                    repository.updateEntityLinks(src.id, src.linkedEntityIds.filterNot { it == event.secondaryEntityId })
                }
                if (dst != null && event.entityId in dst.linkedEntityIds) {
                    repository.updateEntityLinks(dst.id, dst.linkedEntityIds.filterNot { it == event.entityId })
                }
                repository.markAutonomyEventUndone(event.id)
                Result.success("Removed auto-discovered concept link.")
            }

            AutonomyActionType.BRIEFING_UPDATED -> {
                repository.markAutonomyEventUndone(event.id)
                Result.success("Dismissed briefing event.")
            }
        }
    }

    private fun extractRollbackFileUri(rollbackJson: String): String? {
        if (rollbackJson.isBlank()) return null
        return try {
            JSONObject(rollbackJson).optString("fileUri").trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun runConceptDiscoveryPass(workingEntities: MutableList<KnowledgeEntity>): Int {
        val discovered = aiService.discoverConceptLinks(workingEntities).getOrNull().orEmpty()
        var wiredCount = 0
        for (link in discovered) {
            val src = workingEntities.firstOrNull { it.id == link.sourceEntityId } ?: continue
            val dst = workingEntities.firstOrNull { it.id == link.targetEntityId } ?: continue
            if (dst.id in src.linkedEntityIds) continue

            val newSrcLinks = (src.linkedEntityIds + dst.id).distinct().take(30)
            val newDstLinks = (dst.linkedEntityIds + src.id).distinct().take(30)
            val r1 = repository.updateEntityLinks(src.id, newSrcLinks)
            val r2 = repository.updateEntityLinks(dst.id, newDstLinks)
            if (r1.isSuccess && r2.isSuccess) {
                wiredCount++
                val sIdx = workingEntities.indexOfFirst { it.id == src.id }
                if (sIdx >= 0) workingEntities[sIdx] = src.copy(linkedEntityIds = newSrcLinks)
                val dIdx = workingEntities.indexOfFirst { it.id == dst.id }
                if (dIdx >= 0) workingEntities[dIdx] = dst.copy(linkedEntityIds = newDstLinks)

                repository.recordAutonomyEvent(
                    actionType = AutonomyActionType.AUTO_LINK,
                    entityId = src.id,
                    secondaryEntityId = dst.id,
                    title = "Linked \"${src.title.take(38)}\" ↔ \"${dst.title.take(38)}\"",
                    detail = "${link.rationale} (${(link.confidence * 100).toInt()}% confidence)",
                    sourceFile = "${src.parsedPlatform().displayName} ↔ ${dst.parsedPlatform().displayName}"
                )
            }
        }
        return wiredCount
    }

    private fun serializeEntityRollback(entity: KnowledgeEntity, fileUri: String): String {
        return JSONObject().apply {
            put("entityType", entity.entityType)
            put("title", entity.title)
            put("summary", entity.summary.take(2000))
            put("sourcePlatform", entity.sourcePlatform)
            put("sourceRef", entity.sourceRef)
            put("keyClaims", JSONArray(entity.keyClaims))
            put("tags", JSONArray(entity.tags))
            put("linkedEntityIds", JSONArray(entity.linkedEntityIds))
            put("schemaVersion", entity.schemaVersion)
            put("isomorphicConfidence", entity.isomorphicConfidence)
            put("fileUri", fileUri)
        }.toString().take(14800)
    }

    private fun readJsonStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val v = array.optString(i).trim()
                if (v.isNotEmpty()) add(v)
            }
        }
    }

    companion object {
        private val sweepMutex = Mutex()
    }
}
