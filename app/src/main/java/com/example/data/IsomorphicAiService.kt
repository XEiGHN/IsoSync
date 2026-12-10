package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "IsomorphicAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val ISO_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val ISO_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val ISO_TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

fun formatFriendlyAiError(e: Throwable, fallbackLabel: String = "AI request could not complete. Please retry."): String {
    if (e is TimeoutCancellationException || e is RequestTimeoutException) {
        return "AI response took too long. Check your connection and tap Retry."
    }
    val raw = e.message.orEmpty()
    val lower = raw.lowercase()
    return when {
        "app check" in lower || "403" in lower ->
            "App verification check failed. Re-open IsoSync with internet access and retry."
        "quota" in lower || "429" in lower || "resource_exhausted" in lower || "high demand" in lower ->
            "AI service is temporarily busy. Wait a few seconds and tap Retry."
        "unable to resolve host" in lower || "network" in lower || "failed to connect" in lower || "no address" in lower ->
            "No internet connection detected. Reconnect and tap Retry."
        raw.isNotBlank() && raw.length <= 160 -> raw
        else -> fallbackLabel
    }
}

class IsomorphicAiService {

    private val normalizationSchema = Schema.obj(
        properties = mapOf(
            "entityType" to Schema.enumeration(
                values = listOf("PROJECT", "THEORY", "CONCEPT"),
                description = "Classify the input as a PROJECT, THEORY, or CONCEPT."
            ),
            "title" to Schema.string(
                description = "A concise, crystal-clear canonical title (max 120 chars)."
            ),
            "summary" to Schema.string(
                description = "A structured 2-4 sentence normalized executive summary preserving core meaning."
            ),
            "keyClaims" to Schema.array(
                items = Schema.string(),
                description = "3 to 7 discrete structured assertions, principles, or architectural requirements."
            ),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "3 to 8 concise lowercase semantic tags without leading # symbols."
            ),
            "suggestedLinkedIds" to Schema.array(
                items = Schema.string(),
                description = "Exact IDs from the provided existing entities catalog that semantically connect to this entry."
            ),
            "confidence" to Schema.double(
                description = "Isomorphic schema conversion confidence from 0.0 to 1.0."
            ),
            "domainDomain" to Schema.string(
                description = "Primary knowledge domain (e.g., Systems Architecture, Category Theory, AI Sync, Finance)."
            ),
            "maturityStage" to Schema.enumeration(
                values = listOf("EXPLORATORY", "HYPOTHESIS", "ACTIVE_BUILD", "VERIFIED"),
                description = "Current maturity level of the project, theory, or concept."
            ),
            "mergeTargetEntityId" to Schema.string(
                description = "Exact ID of an existing entity if this input is a revision, duplicate, or direct evolution of it; otherwise empty string."
            ),
            "mergeRationale" to Schema.string(
                description = "Short explanation of why this merges/upgrades an existing entity, or empty string if creating a new record."
            )
        )
    )

    private val linkDiscoverySchema = Schema.obj(
        properties = mapOf(
            "links" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sourceEntityId" to Schema.string(description = "Exact ID of first entity from catalog"),
                        "targetEntityId" to Schema.string(description = "Exact ID of second entity from catalog"),
                        "rationale" to Schema.string(description = "Concise 1-sentence reason these cross-platform entities connect"),
                        "confidence" to Schema.double(description = "Link confidence score from 0.0 to 1.0")
                    )
                ),
                description = "Up to 4 highest-value undiscovered conceptual links between distinct entities."
            )
        )
    )

    private val briefingSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(
                description = "Crisp 1-sentence executive synthesis headline summarizing the vault state (max 140 chars)."
            ),
            "convergences" to Schema.array(
                items = Schema.string(),
                description = "2 to 5 concrete cross-platform convergences where theories, projects, or notes reinforce each other."
            ),
            "contradictions" to Schema.array(
                items = Schema.string(),
                description = "1 to 4 detected tensions, contradictions, or schema mismatches across entities."
            ),
            "knowledgeGaps" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 missing links, untested assumptions, or undocumented interfaces."
            ),
            "recommendedActions" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 high-leverage next steps for the user."
            )
        )
    )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        temp: Float,
        maxTokens: Int = 4096
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            temperature = temp
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val normalizerPrimary by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, normalizationSchema, 0.2f, 4096)
    }
    private val normalizerFallback by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, normalizationSchema, 0.2f, 4096)
    }

    private val linkPrimary by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, linkDiscoverySchema, 0.15f, 3072)
    }
    private val linkFallback by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, linkDiscoverySchema, 0.15f, 3072)
    }

    private val briefingPrimary by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, briefingSchema, 0.25f, 4096)
    }
    private val briefingFallback by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, briefingSchema, 0.25f, 4096)
    }

    private val synthesisPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                temperature = 0.35f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }
    private val synthesisFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                temperature = 0.35f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || ISO_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return ISO_TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                ISO_TRANSIENT_PHRASES.any { phrase -> phrase in msg }
        }
        return false
    }

    private suspend fun collectStreamWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        suspend fun streamAll(model: GenerativeModel): String {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            return buffer.toString().trim()
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { streamAll(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(AI_TAG, "Primary model hit transient error; switching to fallback", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) { streamAll(fallback) }
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val cleaned = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val slice = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        return JSONObject(slice)
    }

    suspend fun normalizeRawInput(
        rawText: String,
        sourcePlatform: SourcePlatform,
        sourceRef: String,
        existingEntities: List<KnowledgeEntity>
    ): Result<IsomorphicDraft> {
        val trimmedInput = rawText.trim()
        if (trimmedInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("Provide text, JSON, or a document to normalize."))
        }

        val catalogLines = existingEntities.take(35).joinToString("\n") { entity ->
            "- id=${entity.id} | type=${entity.entityType} | title=${entity.title} | ref=${entity.sourceRef} | tags=${entity.tags.joinToString(",")}"
        }.ifBlank { "(No existing vault records yet)" }

        val prompt = buildString {
            appendLine("You are the IsoSync Autonomous Isomorphic Conversion Engine.")
            appendLine("Transform heterogeneous content from any AI platform, watched folder document, or API payload into one clean canonical schema record while preserving structural meaning.")
            appendLine("If this input is clearly a revision, duplicate, or direct evolution of an existing entity in the catalog (same file/sourceRef or same core project/theory), set mergeTargetEntityId to that exact ID and explain why in mergeRationale. Otherwise set mergeTargetEntityId to empty string.")
            appendLine()
            appendLine("Source Platform: ${sourcePlatform.displayName}")
            if (sourceRef.isNotBlank()) appendLine("Source Reference: $sourceRef")
            appendLine()
            appendLine("Existing Vault Entities (use ONLY exact IDs from this list for suggestedLinkedIds or mergeTargetEntityId):")
            appendLine(catalogLines)
            appendLine()
            appendLine("Raw Input Payload:")
            appendLine(trimmedInput.take(12000))
        }

        return try {
            val jsonString = collectStreamWithFallback(normalizerPrimary, normalizerFallback, prompt)
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty conversion payload."))
            }

            val json = extractJsonObject(jsonString)
            val entityType = EntityType.fromRaw(json.optString("entityType", "CONCEPT"))
            val title = json.optString("title", "Untitled Record").trim().ifEmpty { "Untitled Record" }.take(160)
            val summary = json.optString("summary", "").trim().take(2000)

            val claimsArray = json.optJSONArray("keyClaims")
            val claims = buildList {
                if (claimsArray != null) {
                    for (i in 0 until claimsArray.length()) {
                        val c = claimsArray.optString(i).trim()
                        if (c.isNotEmpty()) add(c.take(280))
                    }
                }
            }.take(20)

            val tagsArray = json.optJSONArray("tags")
            val tags = buildList {
                if (tagsArray != null) {
                    for (i in 0 until tagsArray.length()) {
                        val t = tagsArray.optString(i).trim().lowercase().removePrefix("#")
                        if (t.isNotEmpty()) add(t.take(40))
                    }
                }
            }.distinct().take(15)

            val validExistingIds = existingEntities.map { it.id }.toSet()
            val rawMergeTarget = json.optString("mergeTargetEntityId", "").trim()
            val mergeTargetId = rawMergeTarget.takeIf { it in validExistingIds }
            val mergeRationale = json.optString("mergeRationale", "").trim().take(400)

            val linksArray = json.optJSONArray("suggestedLinkedIds")
            val suggestedLinks = buildList {
                if (linksArray != null) {
                    for (i in 0 until linksArray.length()) {
                        val candidateId = linksArray.optString(i).trim()
                        if (candidateId in validExistingIds && candidateId != mergeTargetId) {
                            add(candidateId)
                        }
                    }
                }
            }.distinct().take(30)

            val confidence = json.optDouble("confidence", 0.88).coerceIn(0.0, 1.0)
            val domain = json.optString("domainDomain", "General Systems").trim().take(80)
            val stage = json.optString("maturityStage", "EXPLORATORY").trim().take(40)

            Result.success(
                IsomorphicDraft(
                    entityType = entityType,
                    title = title,
                    summary = summary,
                    rawContent = trimmedInput.take(20000),
                    sourcePlatform = sourcePlatform,
                    sourceRef = sourceRef.trim().take(300),
                    keyClaims = claims,
                    tags = tags,
                    suggestedLinkedIds = suggestedLinks,
                    confidence = confidence,
                    domainAttributes = mapOf(
                        "domain" to domain,
                        "maturityStage" to stage
                    ),
                    mergeTargetEntityId = mergeTargetId,
                    mergeRationale = mergeRationale
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Isomorphic normalization failed", e)
            Result.failure(IllegalStateException(formatFriendlyAiError(e, "Isomorphic normalization failed. Please retry.")))
        }
    }

    suspend fun discoverConceptLinks(
        entities: List<KnowledgeEntity>
    ): Result<List<DiscoveredConceptLink>> {
        if (entities.size < 2) return Result.success(emptyList())

        val idSet = entities.map { it.id }.toSet()
        val existingPairs = mutableSetOf<Pair<String, String>>()
        entities.forEach { e ->
            e.linkedEntityIds.forEach { t ->
                val pair = if (e.id < t) e.id to t else t to e.id
                existingPairs.add(pair)
            }
        }

        val catalog = entities.take(28).joinToString("\n") { e ->
            "- id=${e.id} | type=${e.entityType} | platform=${e.sourcePlatform} | title=${e.title} | summary=${e.summary.take(180)} | tags=${e.tags.joinToString(",")}"
        }

        val prompt = buildString {
            appendLine("You are the IsoSync Autonomous Graph Linker.")
            appendLine("Identify up to 4 high-value, non-obvious conceptual bridges between pairs of entities that are NOT already linked.")
            appendLine("Prefer cross-platform bridges (e.g., connecting a Theory from Claude or Drive with a Project from Gemini or ChatGPT). Only propose strong links with confidence >= 0.72.")
            appendLine()
            appendLine("Vault Entities:")
            appendLine(catalog)
        }

        return try {
            val rawJson = collectStreamWithFallback(linkPrimary, linkFallback, prompt)
            if (rawJson.isBlank()) return Result.success(emptyList())
            val root = extractJsonObject(rawJson)
            val arr = root.optJSONArray("links") ?: return Result.success(emptyList())

            val discovered = mutableListOf<DiscoveredConceptLink>()
            val seenNewPairs = mutableSetOf<Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val src = obj.optString("sourceEntityId").trim()
                val dst = obj.optString("targetEntityId").trim()
                val rationale = obj.optString("rationale").trim().take(280)
                val confidence = obj.optDouble("confidence", 0.0).coerceIn(0.0, 1.0)
                if (src in idSet && dst in idSet && src != dst && confidence >= 0.72) {
                    val canonicalPair = if (src < dst) src to dst else dst to src
                    if (canonicalPair !in existingPairs && canonicalPair !in seenNewPairs) {
                        seenNewPairs.add(canonicalPair)
                        discovered.add(
                            DiscoveredConceptLink(
                                sourceEntityId = src,
                                targetEntityId = dst,
                                rationale = rationale.ifEmpty { "Shared isomorphic concepts across platforms." },
                                confidence = confidence
                            )
                        )
                    }
                }
            }
            Result.success(discovered.take(3))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Autonomous link discovery failed", e)
            Result.failure(IllegalStateException(formatFriendlyAiError(e, "Auto-link discovery failed. Please retry.")))
        }
    }

    suspend fun generateIntelligenceBriefing(
        entities: List<KnowledgeEntity>
    ): Result<GeneratedBriefingDraft> {
        if (entities.isEmpty()) {
            return Result.failure(IllegalStateException("Add or sync at least one record before generating an AI briefing."))
        }

        val digestInput = entities.take(30).joinToString("\n\n") { e ->
            buildString {
                append("[${e.parsedType().displayName} | ${e.parsedPlatform().displayName} | v${e.schemaVersion}] ${e.title}")
                if (e.summary.isNotBlank()) append("\nSummary: ${e.summary.take(240)}")
                if (e.keyClaims.isNotEmpty()) append("\nClaims: ${e.keyClaims.take(4).joinToString(" ; ")}")
                if (e.tags.isNotEmpty()) append("\nTags: ${e.tags.joinToString(", ")}")
                append("\nLinks: ${e.linkedEntityIds.size}")
            }
        }

        val prompt = buildString {
            appendLine("You are the IsoSync Proactive Intelligence Analyst.")
            appendLine("Review the user's unified cross-platform vault of Projects, Theories, and Concepts.")
            appendLine("Synthesize a sharp, actionable briefing highlighting cross-platform convergences, contradictions/tensions between claims or architectures, knowledge gaps, and concrete next steps.")
            appendLine()
            appendLine("Vault Snapshot (${entities.size} total records):")
            appendLine(digestInput)
        }

        return try {
            val rawJson = collectStreamWithFallback(briefingPrimary, briefingFallback, prompt)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Briefing model returned an empty response."))
            }
            val root = extractJsonObject(rawJson)

            fun readList(key: String): List<String> {
                val arr = root.optJSONArray(key) ?: return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i).trim()
                        if (item.isNotEmpty()) add(item.take(280))
                    }
                }.take(8)
            }

            Result.success(
                GeneratedBriefingDraft(
                    headline = root.optString("headline", "Cross-Platform Intelligence Briefing").trim()
                        .ifEmpty { "Cross-Platform Intelligence Briefing" }
                        .take(200),
                    convergences = readList("convergences"),
                    contradictions = readList("contradictions"),
                    knowledgeGaps = readList("knowledgeGaps"),
                    recommendedActions = readList("recommendedActions")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Briefing generation failed", e)
            Result.failure(IllegalStateException(formatFriendlyAiError(e, "Intelligence briefing failed. Please retry.")))
        }
    }

    fun synthesizeCrossPlatformStream(
        primary: KnowledgeEntity,
        linkedEntities: List<KnowledgeEntity>,
        allEntities: List<KnowledgeEntity>
    ): Flow<String> = flow {
        val relatedContext = if (linkedEntities.isNotEmpty()) {
            linkedEntities
        } else {
            allEntities.filter { it.id != primary.id }.take(5)
        }

        val prompt = buildString {
            appendLine("You are the IsoSync Cross-Platform Research Synthesizer.")
            appendLine("Analyze the focal entity alongside related records imported from other AI platforms and documents.")
            appendLine("Produce a crisp, high-signal synthesis with 3 short sections:")
            appendLine("1. Isomorphic Alignment (where structures, models, or goals converge across platforms)")
            appendLine("2. Tensions & Gaps (contradictions, missing invariants, or schema friction)")
            appendLine("3. Next Actionable Unification Steps (concrete steps across technical architecture and workflow)")
            appendLine()
            appendLine("=== FOCAL ENTITY ===")
            appendLine("Type: ${primary.parsedType().displayName} | Platform: ${primary.parsedPlatform().displayName}")
            appendLine("Title: ${primary.title}")
            appendLine("Summary: ${primary.summary}")
            if (primary.keyClaims.isNotEmpty()) {
                appendLine("Claims: ${primary.keyClaims.joinToString(" ; ")}")
            }
            appendLine()
            appendLine("=== RELATED CROSS-PLATFORM ENTITIES ===")
            if (relatedContext.isEmpty()) {
                appendLine("(No linked entities yet — evaluate this focal entity's internal consistency and suggest cross-platform schema bridges.)")
            } else {
                relatedContext.forEach { rel ->
                    appendLine("- [${rel.parsedType().displayName} | ${rel.parsedPlatform().displayName}] ${rel.title}: ${rel.summary}")
                    if (rel.keyClaims.isNotEmpty()) {
                        appendLine("  Claims: ${rel.keyClaims.take(3).joinToString(" ; ")}")
                    }
                }
            }
        }

        val accumulated = StringBuilder()
        var usedFallback = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                synthesisPrimary.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (accumulated.isBlank()) {
                usedFallback = true
                Log.w(AI_TAG, "Synthesis primary timed out; switching to fallback", e)
            } else {
                throw e
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isBlank() && isTransientAiFailure(e)) {
                usedFallback = true
                Log.w(AI_TAG, "Synthesis primary hit transient failure; switching to fallback", e)
            } else {
                throw IllegalStateException(formatFriendlyAiError(e, "Synthesis failed. Please retry."))
            }
        }

        if (usedFallback) {
            try {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    synthesisFallback.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text.orEmpty()
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            emit(accumulated.toString())
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IllegalStateException(formatFriendlyAiError(e, "Synthesis failed. Please retry."))
            }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("Synthesis model returned an empty response.")
        }
    }
}
