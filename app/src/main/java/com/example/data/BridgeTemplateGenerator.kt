package com.example.data

enum class BridgeTemplateType(
    val label: String,
    val fileName: String,
    val mimeType: String,
    val subtitle: String
) {
    APPS_SCRIPT_DRIVE(
        label = "Google Drive Script",
        fileName = "isosync_drive_watcher.gs",
        mimeType = "text/plain",
        subtitle = "Google Apps Script that exports edited Google Docs into Markdown/JSON for IsoSync watched folders or webhooks."
    ),
    WEBHOOK_BLUEPRINT(
        label = "Webhook / n8n",
        fileName = "isosync_webhook_blueprint.json",
        mimeType = "application/json",
        subtitle = "Drop-in JSON contract & automation mapping for n8n, Make, or Zapier to feed ChatGPT/Claude/Perplexity outputs."
    ),
    AI_PROMPT_BRIDGE(
        label = "AI Export Prompt",
        fileName = "isosync_ai_bridge_prompt.md",
        mimeType = "text/markdown",
        subtitle = "Paste into any AI chat so responses export directly in IsoSync's isomorphic frontmatter format."
    )
}

object BridgeTemplateGenerator {

    fun generateTemplate(
        type: BridgeTemplateType,
        folderName: String,
        webhookUrl: String,
        platformFocus: String
    ): String {
        val safeFolder = folderName.trim().ifEmpty { "IsoSync_Inbox" }.replace("\"", "")
        val safeWebhook = webhookUrl.trim()
            .takeIf { it.startsWith("https://") }
            ?: "https://YOUR_HTTPS_WEBHOOK_ENDPOINT/v1/isosync"
        val safePlatform = platformFocus.trim().ifEmpty { "Gemini / ChatGPT / Claude" }

        return when (type) {
            BridgeTemplateType.APPS_SCRIPT_DRIVE -> """
/**
 * IsoSync Autonomous Google Drive Bridge (Google Apps Script)
 * 1. Open https://script.google.com and create a new project.
 * 2. Paste this script and set a Time-Driven Trigger every 15 or 30 minutes.
 * 3. Point your Android IsoSync Watched Folder to the "$safeFolder" mirror folder
 *    OR enable the HTTPS webhook push below using your own secure token.
 */
const WATCH_FOLDER_NAME = "$safeFolder";
const EXPORT_SUBFOLDER_NAME = "IsoSync_Normalized_Drop";
const OPTIONAL_WEBHOOK_URL = "$safeWebhook";

function syncDriveDocsToIsoSync() {
  const props = PropertiesService.getScriptProperties();
  const lastRunMs = Number(props.getProperty("ISOSYNC_LAST_RUN_MS") || 0);
  const folders = DriveApp.getFoldersByName(WATCH_FOLDER_NAME);
  if (!folders.hasNext()) {
    throw new Error("Create a Drive folder named: " + WATCH_FOLDER_NAME);
  }

  const root = folders.next();
  const exportFolder = getOrCreateSubfolder_(root, EXPORT_SUBFOLDER_NAME);
  const files = root.getFiles();
  let exportedCount = 0;

  while (files.hasNext()) {
    const file = files.next();
    if (file.getLastUpdated().getTime() <= lastRunMs) continue;

    const mime = file.getMimeType();
    let bodyText = "";
    if (mime === MimeType.GOOGLE_DOCS) {
      bodyText = DocumentApp.openById(file.getId()).getBody().getText();
    } else if (mime.indexOf("text/") === 0 || mime === "application/json") {
      bodyText = file.getBlob().getDataAsString("UTF-8");
    } else {
      continue;
    }

    const mdPayload = [
      "---",
      "schema: isosync.canonical/v1",
      "source: GOOGLE_DRIVE",
      "title: " + file.getName(),
      "updated: " + file.getLastUpdated().toISOString(),
      "---",
      "",
      bodyText.slice(0, 16000)
    ].join("\n");

    const outName = file.getName().replace(/[^a-zA-Z0-9_-]+/g, "_") + ".md";
    upsertTextFile_(exportFolder, outName, mdPayload);
    exportedCount++;
  }

  props.setProperty("ISOSYNC_LAST_RUN_MS", String(Date.now()));
  Logger.log("IsoSync exported " + exportedCount + " updated document(s).");
}

function getOrCreateSubfolder_(parent, name) {
  const existing = parent.getFoldersByName(name);
  return existing.hasNext() ? existing.next() : parent.createFolder(name);
}

function upsertTextFile_(folder, name, content) {
  const existing = folder.getFilesByName(name);
  if (existing.hasNext()) {
    existing.next().setContent(content);
  } else {
    folder.createFile(name, content, MimeType.PLAIN_TEXT);
  }
}
""".trimIndent()

            BridgeTemplateType.WEBHOOK_BLUEPRINT -> """
{
  "bridgeName": "IsoSync Autonomous Multi-AI Webhook Contract",
  "targetFolder": "$safeFolder",
  "endpointUrl": "$safeWebhook",
  "httpMethod": "POST",
  "requiredHeaders": {
    "Content-Type": "application/json",
    "Authorization": "Bearer REPLACE_WITH_YOUR_SECRET_IN_AUTOMATION_TOOL"
  },
  "isomorphicPayloadSchema": {
    "schema": "isosync.canonical/v1",
    "entityType": "PROJECT | THEORY | CONCEPT",
    "sourcePlatform": "GEMINI | CHATGPT | CLAUDE | PERPLEXITY | GOOGLE_DRIVE | CUSTOM_API",
    "title": "{{ai_response.title}}",
    "summary": "{{ai_response.summary}}",
    "keyClaims": [
      "{{ai_response.claim_1}}",
      "{{ai_response.claim_2}}"
    ],
    "tags": ["isomorphism", "cross-platform"],
    "sourceRef": "$safePlatform :: {{workflow.execution_id}}"
  },
  "automationNotes": [
    "Drop resulting .json or .md files into your Android-synced '$safeFolder' directory for automatic 30-min IsoSync ingestion.",
    "IsoSync automatically deduplicates by SHA-256 content hash and merges revisions into existing entities."
  ]
}
""".trimIndent()

            BridgeTemplateType.AI_PROMPT_BRIDGE -> """
# IsoSync Autonomous Export Wrapper ($safePlatform)

When summarizing our session, theory, or project architecture, format your final output as a single downloadable Markdown block ready for IsoSync's watched folder (`$safeFolder`):

```markdown
---
schema: isosync.canonical/v1
source: $safePlatform
entityType: PROJECT | THEORY | CONCEPT
tags: [tag1, tag2, tag3]
---

# <Concise Canonical Title>

## Executive Summary
<2-4 sentences preserving core invariants and cross-platform terminology>

## Key Claims & Axioms
- <Claim 1>
- <Claim 2>
- <Claim 3>

## Cross-Platform Bridges
- Related projects or theories to connect: <names>
- Open tensions or unresolved assumptions: <items>
```

Save this file into `$safeFolder` on your Galaxy phone or tablet. IsoSync's Autonomy Engine will automatically detect it, merge revisions or upgrade schema versions, link related concepts, and update your Intelligence Briefing.
""".trimIndent()
        }
    }
}
