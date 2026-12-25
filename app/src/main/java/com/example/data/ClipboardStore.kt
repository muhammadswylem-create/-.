package com.example.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class ClipboardEntryType {
    TEXT,
    IMAGE
}

data class ClipboardEntry(
    val id: String,
    val type: ClipboardEntryType,
    val text: String = "",
    val imageFileName: String = "",
    val isPinned: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Persistent clipboard repository inside internal app storage:
 * - Saves copied TEXT and IMAGE clips automatically via OnPrimaryClipChangedListener.
 * - Unpinned entries expire automatically after 1 full hour (3,600,000 ms).
 * - Pinned entries NEVER expire and survive keyboard restarts and app updates.
 */
class ClipboardStore(context: Context) {

    private val appContext = context.applicationContext
    private val imagesDir = File(appContext.filesDir, "clipboard_images").apply { mkdirs() }
    private val indexFile = File(appContext.filesDir, "clipboard_index.json")

    private val _entries = MutableStateFlow<List<ClipboardEntry>>(emptyList())
    val entries: StateFlow<List<ClipboardEntry>> = _entries.asStateFlow()

    init {
        refreshAndPrune()
    }

    fun refreshAndPrune(): List<ClipboardEntry> {
        val now = System.currentTimeMillis()
        val loaded = loadRaw()
        val kept = mutableListOf<ClipboardEntry>()
        var changed = false

        for (item in loaded) {
            val expired = !item.isPinned && (now - item.timestampMs >= EXPIRY_MS)
            val missingImage = item.type == ClipboardEntryType.IMAGE &&
                !File(imagesDir, item.imageFileName).exists()
            if (expired || missingImage) {
                if (item.type == ClipboardEntryType.IMAGE) {
                    File(imagesDir, item.imageFileName).delete()
                }
                changed = true
            } else {
                kept.add(item)
            }
        }

        val sorted = kept.sortedByDescending { it.timestampMs }
        if (changed) {
            saveRaw(sorted)
        }
        _entries.value = sorted
        return sorted
    }

    fun capturePrimaryClip(clipboardManager: ClipboardManager?) {
        val clip = try {
            clipboardManager?.primaryClip
        } catch (_: Exception) {
            null
        } ?: return
        if (clip.itemCount == 0) return

        val item = clip.getItemAt(0) ?: return
        val desc = clip.description

        // 1. Check image clip first
        val uri = item.uri
        val isImageMime = desc != null && (
            desc.hasMimeType("image/*") ||
                desc.hasMimeType("image/png") ||
                desc.hasMimeType("image/jpeg") ||
                desc.hasMimeType("image/webp")
            )
        if (uri != null && (isImageMime || isLikelyImageUri(uri))) {
            saveImageClip(uri)
            return
        }

        // 2. Otherwise check text clip
        val text = item.coerceToText(appContext)?.toString().orEmpty()
        if (text.isNotEmpty()) {
            saveTextClip(text)
        }
    }

    fun saveTextClip(text: String) {
        if (text.isBlank()) return
        val current = refreshAndPrune().toMutableList()
        // Move duplicate text to top while preserving pin state
        val existing = current.firstOrNull { it.type == ClipboardEntryType.TEXT && it.text == text }
        if (existing != null) {
            current.remove(existing)
            current.add(0, existing.copy(timestampMs = System.currentTimeMillis()))
        } else {
            current.add(
                0,
                ClipboardEntry(
                    id = "txt_${UUID.randomUUID().toString().take(8)}",
                    type = ClipboardEntryType.TEXT,
                    text = text,
                    isPinned = false,
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
        val capped = trimUnpinned(current)
        saveRaw(capped)
        _entries.value = capped
    }

    private fun saveImageClip(sourceUri: Uri) {
        try {
            val bytes = appContext.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return
            if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return

            val current = refreshAndPrune().toMutableList()
            // Deduplicate rapid repeated clipboard change callbacks with identical byte size
            val newestImg = current.firstOrNull { it.type == ClipboardEntryType.IMAGE }
            if (newestImg != null) {
                val f = File(imagesDir, newestImg.imageFileName)
                if (f.exists() && f.length() == bytes.size.toLong() &&
                    (System.currentTimeMillis() - newestImg.timestampMs) < 3_000L
                ) {
                    return
                }
            }

            val fileName = "clip_${UUID.randomUUID().toString().take(8)}.png"
            val outFile = File(imagesDir, fileName)
            FileOutputStream(outFile).use { it.write(bytes) }

            current.add(
                0,
                ClipboardEntry(
                    id = "img_${UUID.randomUUID().toString().take(8)}",
                    type = ClipboardEntryType.IMAGE,
                    imageFileName = fileName,
                    isPinned = false,
                    timestampMs = System.currentTimeMillis()
                )
            )
            val capped = trimUnpinned(current)
            saveRaw(capped)
            _entries.value = capped
        } catch (_: Exception) {
            // Ignore unreadable URIs silently without crashing IME
        }
    }

    fun togglePin(id: String) {
        val current = refreshAndPrune().map {
            if (it.id == id) it.copy(isPinned = !it.isPinned) else it
        }
        saveRaw(current)
        _entries.value = current
    }

    fun deleteEntry(id: String) {
        val current = refreshAndPrune().toMutableList()
        val target = current.firstOrNull { it.id == id } ?: return
        if (target.type == ClipboardEntryType.IMAGE) {
            File(imagesDir, target.imageFileName).delete()
        }
        current.removeAll { it.id == id }
        saveRaw(current)
        _entries.value = current
    }

    fun imageFileFor(entry: ClipboardEntry): File = File(imagesDir, entry.imageFileName)

    fun imageUriFor(entry: ClipboardEntry): Uri {
        val authority = "${appContext.packageName}.fileprovider"
        return FileProvider.getUriForFile(appContext, authority, imageFileFor(entry))
    }

    private fun isLikelyImageUri(uri: Uri): Boolean {
        val type = try {
            appContext.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }
        return type?.startsWith("image/") == true
    }

    private fun trimUnpinned(list: List<ClipboardEntry>): List<ClipboardEntry> {
        val pinned = list.filter { it.isPinned }.sortedByDescending { it.timestampMs }
        val unpinned = list.filter { !it.isPinned }.sortedByDescending { it.timestampMs }
        val dropped = unpinned.drop(MAX_UNPINNED)
        dropped.forEach {
            if (it.type == ClipboardEntryType.IMAGE) File(imagesDir, it.imageFileName).delete()
        }
        return (pinned + unpinned.take(MAX_UNPINNED)).sortedByDescending { it.timestampMs }
    }

    private fun loadRaw(): List<ClipboardEntry> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val type = runCatching {
                    ClipboardEntryType.valueOf(obj.getString("type"))
                }.getOrDefault(ClipboardEntryType.TEXT)
                ClipboardEntry(
                    id = obj.getString("id"),
                    type = type,
                    text = obj.optString("text", ""),
                    imageFileName = obj.optString("imageFileName", ""),
                    isPinned = obj.optBoolean("isPinned", false),
                    timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveRaw(items: List<ClipboardEntry>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("type", item.type.name)
                    put("text", item.text)
                    put("imageFileName", item.imageFileName)
                    put("isPinned", item.isPinned)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        indexFile.writeText(arr.toString())
    }

    companion object {
        const val EXPIRY_MS = 3_600_000L // 1 full hour
        private const val MAX_UNPINNED = 40
        private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024 // 12MB cap
    }
}
