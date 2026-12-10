package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.security.MessageDigest

private val Context.autonomyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "isosync_autonomy_prefs"
)

data class AutonomyLocalState(
    val engineEnabled: Boolean = true,
    val lastSweepEpochMs: Long = 0L,
    val lastSweepSummary: String = "Ready — select a folder to begin automatic 30-min collection.",
    val watchedFolders: List<WatchedFolderConfig> = emptyList(),
    val indexedFileCount: Int = 0
)

data class ChangedWatchedFile(
    val fileUri: String,
    val fileName: String,
    val folderName: String,
    val sha256: String,
    val content: String,
    val inferredPlatform: SourcePlatform,
    val isRevision: Boolean
)

data class FolderScanReport(
    val totalEligibleFiles: Int,
    val changedFiles: List<ChangedWatchedFile>,
    val folderFileCounts: Map<String, Int>,
    val inaccessibleFolders: List<String>
)

class WatchedFolderStore(private val context: Context) {

    private val keyEnabled = booleanPreferencesKey("autonomy_enabled")
    private val keyLastSweepMs = longPreferencesKey("last_sweep_ms")
    private val keyLastSummary = stringPreferencesKey("last_sweep_summary")
    private val keyFoldersJson = stringPreferencesKey("watched_folders_json")
    private val keyFileHashesJson = stringPreferencesKey("file_hashes_json")

    val localState: Flow<AutonomyLocalState> = context.autonomyDataStore.data.map { prefs ->
        val folders = parseFolders(prefs[keyFoldersJson])
        val hashes = parseHashes(prefs[keyFileHashesJson])
        AutonomyLocalState(
            engineEnabled = prefs[keyEnabled] ?: true,
            lastSweepEpochMs = prefs[keyLastSweepMs] ?: 0L,
            lastSweepSummary = prefs[keyLastSummary]
                ?: if (folders.isEmpty()) "Ready — add a watched folder to start autonomous sync."
                else "Monitoring ${folders.size} folder(s) every 30 min.",
            watchedFolders = folders,
            indexedFileCount = hashes.size
        )
    }

    suspend fun getSnapshot(): AutonomyLocalState = localState.first()

    suspend fun setEngineEnabled(enabled: Boolean) {
        context.autonomyDataStore.edit { prefs ->
            prefs[keyEnabled] = enabled
        }
    }

    suspend fun addWatchedFolder(uriString: String, displayName: String) {
        context.autonomyDataStore.edit { prefs ->
            val existing = parseFolders(prefs[keyFoldersJson]).toMutableList()
            if (existing.none { it.uriString == uriString }) {
                existing.add(
                    WatchedFolderConfig(
                        uriString = uriString,
                        displayName = displayName.ifBlank { "Watched Folder" }.take(80),
                        addedAtMs = System.currentTimeMillis()
                    )
                )
            }
            prefs[keyFoldersJson] = serializeFolders(existing)
        }
    }

    suspend fun removeWatchedFolder(uriString: String) {
        context.autonomyDataStore.edit { prefs ->
            val updated = parseFolders(prefs[keyFoldersJson]).filterNot { it.uriString == uriString }
            prefs[keyFoldersJson] = serializeFolders(updated)
        }
    }

    suspend fun getFileHashes(): Map<String, String> {
        val prefs = context.autonomyDataStore.data.first()
        return parseHashes(prefs[keyFileHashesJson])
    }

    suspend fun recordProcessedHash(fileUri: String, sha256: String) {
        context.autonomyDataStore.edit { prefs ->
            val current = parseHashes(prefs[keyFileHashesJson]).toMutableMap()
            current[fileUri] = sha256
            // Keep index bounded to prevent unbounded preference growth
            if (current.size > 600) {
                val trimKeys = current.keys.take(current.size - 500)
                trimKeys.forEach { current.remove(it) }
            }
            prefs[keyFileHashesJson] = serializeHashes(current)
        }
    }

    suspend fun removeProcessedHash(fileUri: String) {
        context.autonomyDataStore.edit { prefs ->
            val current = parseHashes(prefs[keyFileHashesJson]).toMutableMap()
            current.remove(fileUri)
            prefs[keyFileHashesJson] = serializeHashes(current)
        }
    }

    suspend fun recordSweepOutcome(summary: String, folderFileCounts: Map<String, Int>) {
        val now = System.currentTimeMillis()
        context.autonomyDataStore.edit { prefs ->
            prefs[keyLastSweepMs] = now
            prefs[keyLastSummary] = summary.take(260)
            val updatedFolders = parseFolders(prefs[keyFoldersJson]).map { folder ->
                val count = folderFileCounts[folder.uriString]
                if (count != null) {
                    folder.copy(lastFileCount = count, lastScannedMs = now)
                } else {
                    folder
                }
            }
            prefs[keyFoldersJson] = serializeFolders(updatedFolders)
        }
    }

    private fun parseFolders(raw: String?): List<WatchedFolderConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uri = obj.optString("uri").trim()
                    if (uri.isNotEmpty()) {
                        add(
                            WatchedFolderConfig(
                                uriString = uri,
                                displayName = obj.optString("name", "Watched Folder"),
                                addedAtMs = obj.optLong("addedAtMs", 0L),
                                lastFileCount = obj.optInt("lastFileCount", 0),
                                lastScannedMs = obj.optLong("lastScannedMs", 0L)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeFolders(folders: List<WatchedFolderConfig>): String {
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("uri", f.uriString)
                    put("name", f.displayName)
                    put("addedAtMs", f.addedAtMs)
                    put("lastFileCount", f.lastFileCount)
                    put("lastScannedMs", f.lastScannedMs)
                }
            )
        }
        return arr.toString()
    }

    private fun parseHashes(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeHashes(hashes: Map<String, String>): String {
        val obj = JSONObject()
        hashes.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }
}

object WatchedFolderScanner {

    private val allowedExtensions = setOf("md", "markdown", "txt", "json", "yaml", "yml", "csv", "xml", "log")
    private const val MAX_FILE_BYTES = 120_000L
    private const val MAX_CHARS_PER_FILE = 16_000

    fun resolveFolderDisplayName(context: Context, treeUri: Uri): String {
        return try {
            DocumentFile.fromTreeUri(context, treeUri)?.name?.takeIf { it.isNotBlank() }
                ?: treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
                ?: "Watched Folder"
        } catch (_: Exception) {
            "Watched Folder"
        }
    }

    suspend fun scanForChanges(
        context: Context,
        folders: List<WatchedFolderConfig>,
        knownHashes: Map<String, String>,
        maxChangedPerSweep: Int = 5
    ): FolderScanReport = withContext(Dispatchers.IO) {
        var totalEligible = 0
        val changed = mutableListOf<ChangedWatchedFile>()
        val folderCounts = mutableMapOf<String, Int>()
        val inaccessible = mutableListOf<String>()

        for (folder in folders) {
            val treeUri = try {
                Uri.parse(folder.uriString)
            } catch (_: Exception) {
                inaccessible.add(folder.displayName)
                continue
            }

            val rootDoc = try {
                DocumentFile.fromTreeUri(context, treeUri)
            } catch (_: Exception) {
                null
            }

            if (rootDoc == null || !rootDoc.exists() || !rootDoc.canRead()) {
                inaccessible.add(folder.displayName)
                continue
            }

            val eligibleFiles = mutableListOf<DocumentFile>()
            collectEligibleFiles(rootDoc, depth = 0, out = eligibleFiles)
            folderCounts[folder.uriString] = eligibleFiles.size
            totalEligible += eligibleFiles.size

            // Prioritize newest modified files first
            val sortedFiles = eligibleFiles.sortedByDescending { it.lastModified() }
            for (doc in sortedFiles) {
                if (changed.size >= maxChangedPerSweep) break
                val fileName = doc.name ?: continue
                val fileUriStr = doc.uri.toString()
                val text = readSafeText(context, doc.uri) ?: continue
                if (text.isBlank()) continue

                val hash = sha256Hex(text)
                val previousHash = knownHashes[fileUriStr]
                if (previousHash != hash) {
                    changed.add(
                        ChangedWatchedFile(
                            fileUri = fileUriStr,
                            fileName = fileName,
                            folderName = folder.displayName,
                            sha256 = hash,
                            content = text,
                            inferredPlatform = inferPlatform(fileName, text),
                            isRevision = previousHash != null
                        )
                    )
                }
            }
        }

        FolderScanReport(
            totalEligibleFiles = totalEligible,
            changedFiles = changed,
            folderFileCounts = folderCounts,
            inaccessibleFolders = inaccessible
        )
    }

    private fun collectEligibleFiles(dir: DocumentFile, depth: Int, out: MutableList<DocumentFile>) {
        if (depth > 2 || out.size >= 150) return
        val children = try {
            dir.listFiles()
        } catch (_: Exception) {
            emptyArray()
        }
        for (child in children) {
            if (out.size >= 150) break
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                collectEligibleFiles(child, depth + 1, out)
            } else if (child.isFile && isEligibleFile(child, name)) {
                out.add(child)
            }
        }
    }

    private fun isEligibleFile(doc: DocumentFile, name: String): Boolean {
        val len = doc.length()
        if (len > MAX_FILE_BYTES) return false
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = doc.type?.lowercase().orEmpty()
        return ext in allowedExtensions || mime.startsWith("text/") || mime == "application/json"
    }

    private fun readSafeText(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    val sb = StringBuilder()
                    val buf = CharArray(4096)
                    var read = reader.read(buf)
                    while (read != -1 && sb.length < MAX_CHARS_PER_FILE) {
                        sb.append(buf, 0, read)
                        read = reader.read(buf)
                    }
                    sb.toString().trim()
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun inferPlatform(fileName: String, content: String): SourcePlatform {
        val sample = (fileName + " " + content.take(400)).lowercase()
        return when {
            "chatgpt" in sample || "openai" in sample || "gpt-4" in sample -> SourcePlatform.CHATGPT
            "claude" in sample || "anthropic" in sample -> SourcePlatform.CLAUDE
            "perplexity" in sample -> SourcePlatform.PERPLEXITY
            "gemini" in sample -> SourcePlatform.GEMINI
            "webhook" in sample || "endpoint" in sample -> SourcePlatform.CUSTOM_API
            else -> SourcePlatform.GOOGLE_DRIVE
        }
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
