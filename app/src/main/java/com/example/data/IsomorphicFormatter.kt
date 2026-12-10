package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object IsomorphicFormatter {

    private fun isoTimestamp(date: Date?): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(date ?: Date())
    }

    fun buildCanonicalJson(
        entityType: EntityType,
        title: String,
        summary: String,
        sourcePlatform: SourcePlatform,
        sourceRef: String,
        sourceDevice: String,
        keyClaims: List<String>,
        tags: List<String>,
        linkedEntityIds: List<String>,
        schemaVersion: Long,
        confidence: Double,
        domainAttributes: Map<String, String> = emptyMap(),
        updatedAt: Date? = null
    ): String {
        val root = JSONObject().apply {
            put("schema", "isosync.canonical/v$schemaVersion")
            put("entityType", entityType.name)
            put("title", title)
            put("summary", summary)
            put("provenance", JSONObject().apply {
                put("sourcePlatform", sourcePlatform.name)
                put("sourceRef", sourceRef)
                put("sourceDevice", sourceDevice)
                put("isomorphicConfidence", confidence)
                put("synchronizedAt", isoTimestamp(updatedAt))
            })
            put("keyClaims", JSONArray(keyClaims))
            put("tags", JSONArray(tags))
            put("linkedEntityIds", JSONArray(linkedEntityIds))
            if (domainAttributes.isNotEmpty()) {
                val attrObj = JSONObject()
                domainAttributes.forEach { (k, v) -> attrObj.put(k, v) }
                put("attributes", attrObj)
            }
        }
        return root.toString(2).take(24500)
    }

    fun formatEntity(
        entity: KnowledgeEntity,
        format: IsomorphicFormat,
        linkedEntities: List<KnowledgeEntity> = emptyList()
    ): String {
        return when (format) {
            IsomorphicFormat.CANONICAL_JSON -> {
                if (entity.canonicalJson.isNotBlank()) {
                    try {
                        JSONObject(entity.canonicalJson).toString(2)
                    } catch (_: Exception) {
                        buildCanonicalJson(
                            entityType = entity.parsedType(),
                            title = entity.title,
                            summary = entity.summary,
                            sourcePlatform = entity.parsedPlatform(),
                            sourceRef = entity.sourceRef,
                            sourceDevice = entity.sourceDevice,
                            keyClaims = entity.keyClaims,
                            tags = entity.tags,
                            linkedEntityIds = entity.linkedEntityIds,
                            schemaVersion = entity.schemaVersion,
                            confidence = entity.isomorphicConfidence,
                            updatedAt = entity.updatedAt?.toDate()
                        )
                    }
                } else {
                    buildCanonicalJson(
                        entityType = entity.parsedType(),
                        title = entity.title,
                        summary = entity.summary,
                        sourcePlatform = entity.parsedPlatform(),
                        sourceRef = entity.sourceRef,
                        sourceDevice = entity.sourceDevice,
                        keyClaims = entity.keyClaims,
                        tags = entity.tags,
                        linkedEntityIds = entity.linkedEntityIds,
                        schemaVersion = entity.schemaVersion,
                        confidence = entity.isomorphicConfidence,
                        updatedAt = entity.updatedAt?.toDate()
                    )
                }
            }

            IsomorphicFormat.MARKDOWN -> buildString {
                appendLine("---")
                appendLine("schema: isosync.canonical/v${entity.schemaVersion}")
                appendLine("type: ${entity.parsedType().name}")
                appendLine("source: ${entity.parsedPlatform().displayName}")
                if (entity.sourceRef.isNotBlank()) appendLine("ref: ${entity.sourceRef}")
                appendLine("device: ${entity.sourceDevice.ifBlank { "Unknown" }}")
                appendLine("confidence: ${"%.2f".format(Locale.US, entity.isomorphicConfidence)}")
                appendLine("tags: [${entity.tags.joinToString(", ")}]")
                appendLine("---")
                appendLine()
                appendLine("# ${entity.title}")
                appendLine()
                appendLine("## Summary")
                appendLine(entity.summary.ifBlank { "_No summary provided._" })
                if (entity.keyClaims.isNotEmpty()) {
                    appendLine()
                    appendLine("## Key Claims & Axioms")
                    entity.keyClaims.forEach { claim ->
                        appendLine("- $claim")
                    }
                }
                if (linkedEntities.isNotEmpty()) {
                    appendLine()
                    appendLine("## Linked Entities")
                    linkedEntities.forEach { link ->
                        appendLine("- [[${link.title}]] (${link.parsedType().displayName} · ${link.parsedPlatform().displayName})")
                    }
                }
            }.trimEnd()

            IsomorphicFormat.YAML -> buildString {
                appendLine("schema: \"isosync.canonical/v${entity.schemaVersion}\"")
                appendLine("entity_type: ${entity.parsedType().name}")
                appendLine("title: \"${escapeYaml(entity.title)}\"")
                appendLine("summary: \"${escapeYaml(entity.summary)}\"")
                appendLine("provenance:")
                appendLine("  platform: ${entity.parsedPlatform().name}")
                appendLine("  source_ref: \"${escapeYaml(entity.sourceRef)}\"")
                appendLine("  device: \"${escapeYaml(entity.sourceDevice)}\"")
                appendLine("  confidence: ${"%.2f".format(Locale.US, entity.isomorphicConfidence)}")
                appendLine("tags:")
                if (entity.tags.isEmpty()) appendLine("  []")
                else entity.tags.forEach { appendLine("  - \"${escapeYaml(it)}\"") }
                appendLine("key_claims:")
                if (entity.keyClaims.isEmpty()) appendLine("  []")
                else entity.keyClaims.forEach { appendLine("  - \"${escapeYaml(it)}\"") }
                appendLine("linked_ids:")
                if (entity.linkedEntityIds.isEmpty()) appendLine("  []")
                else entity.linkedEntityIds.forEach { appendLine("  - \"$it\"") }
            }.trimEnd()

            IsomorphicFormat.AI_CONTEXT_PROMPT -> buildString {
                appendLine("[ISOSYNC CANONICAL CONTEXT BLOCK v${entity.schemaVersion}]")
                appendLine("Entity Type: ${entity.parsedType().displayName}")
                appendLine("Title: ${entity.title}")
                appendLine("Origin Platform: ${entity.parsedPlatform().displayName}")
                appendLine("Summary: ${entity.summary}")
                if (entity.keyClaims.isNotEmpty()) {
                    appendLine("Core Propositions:")
                    entity.keyClaims.forEachIndexed { i, claim ->
                        appendLine("${i + 1}. $claim")
                    }
                }
                if (entity.tags.isNotEmpty()) {
                    appendLine("Semantic Tags: ${entity.tags.joinToString(", ")}")
                }
                if (linkedEntities.isNotEmpty()) {
                    appendLine("Cross-Linked Context:")
                    linkedEntities.forEach { linked ->
                        appendLine("- ${linked.title} (${linked.parsedType().displayName}): ${linked.summary.take(160)}")
                    }
                }
                appendLine("Instruction: Preserve these canonical definitions and links when extending or analyzing this ${entity.parsedType().displayName.lowercase()}.")
            }.trimEnd()
        }
    }

    fun buildVaultExportJson(entities: List<KnowledgeEntity>): String {
        val root = JSONObject().apply {
            put("schema", "isosync.vault.export/v1")
            put("exportedAt", isoTimestamp(Date()))
            put("recordCount", entities.size)
            val arr = JSONArray()
            entities.forEach { entity ->
                val obj = try {
                    if (entity.canonicalJson.isNotBlank()) JSONObject(entity.canonicalJson)
                    else JSONObject(
                        buildCanonicalJson(
                            entityType = entity.parsedType(),
                            title = entity.title,
                            summary = entity.summary,
                            sourcePlatform = entity.parsedPlatform(),
                            sourceRef = entity.sourceRef,
                            sourceDevice = entity.sourceDevice,
                            keyClaims = entity.keyClaims,
                            tags = entity.tags,
                            linkedEntityIds = entity.linkedEntityIds,
                            schemaVersion = entity.schemaVersion,
                            confidence = entity.isomorphicConfidence,
                            updatedAt = entity.updatedAt?.toDate()
                        )
                    )
                } catch (_: Exception) {
                    JSONObject().put("title", entity.title).put("summary", entity.summary)
                }
                obj.put("entityId", entity.id)
                arr.put(obj)
            }
            put("entities", arr)
        }
        return root.toString(2)
    }

    private fun escapeYaml(input: String): String =
        input.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")
}
