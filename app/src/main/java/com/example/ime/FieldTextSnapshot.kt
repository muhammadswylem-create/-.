package com.example.ime

/**
 * Strategy used to obtain the current text inside an active editor (WhatsApp, browser WebView, etc.).
 */
enum class FieldReadMode {
    EXTRACTED,
    SURROUNDING,
    SELECT_ALL,
    SESSION_CACHE,
    NONE
}

/**
 * Immutable snapshot of the text read from the active input field at the moment
 * the user opens (or refreshes) the «استبدال الكلمات» panel.
 */
data class FieldTextSnapshot(
    val text: String = "",
    val mode: FieldReadMode = FieldReadMode.NONE,
    val beforeLen: Int = 0,
    val afterLen: Int = 0,
    val originalSelStart: Int = -1,
    val originalSelEnd: Int = -1
) {
    val canReplaceInField: Boolean
        get() = text.isNotEmpty() && mode != FieldReadMode.NONE && mode != FieldReadMode.SESSION_CACHE

    /**
     * Returns a copy with [item] replaced by [item.toggledWord], if offsets are valid.
     */
    fun withToggledItem(item: ReplaceableWordItem): FieldTextSnapshot? {
        val newWord = item.toggledWord
        if (newWord == item.currentWord) return null
        if (item.startIndex < 0 || item.endIndex > text.length || item.startIndex >= item.endIndex) return null
        if (text.substring(item.startIndex, item.endIndex) != item.currentWord) return null

        val updatedText = buildString(text.length) {
            append(text.substring(0, item.startIndex))
            append(newWord)
            append(text.substring(item.endIndex))
        }
        return copy(text = updatedText)
    }
}

/**
 * Pure helper to pick the best available text snapshot from standard InputConnection outputs
 * plus an optional in-session dictated text buffer fallback.
 */
object FieldTextSnapshotResolver {
    fun resolveFromDirectReads(
        extractedText: String?,
        extractedSelStart: Int,
        extractedSelEnd: Int,
        beforeCursor: String?,
        afterCursor: String?
    ): FieldTextSnapshot? {
        if (!extractedText.isNullOrEmpty()) {
            return FieldTextSnapshot(
                text = extractedText,
                mode = FieldReadMode.EXTRACTED,
                originalSelStart = extractedSelStart,
                originalSelEnd = extractedSelEnd
            )
        }
        val before = beforeCursor.orEmpty()
        val after = afterCursor.orEmpty()
        val combined = before + after
        if (combined.isNotEmpty()) {
            return FieldTextSnapshot(
                text = combined,
                mode = FieldReadMode.SURROUNDING,
                beforeLen = before.length,
                afterLen = after.length
            )
        }
        return null
    }

    fun fromSelectAll(selectedAllText: String): FieldTextSnapshot {
        return FieldTextSnapshot(
            text = selectedAllText,
            mode = FieldReadMode.SELECT_ALL
        )
    }

    fun fromSessionCache(cachedText: String): FieldTextSnapshot {
        return FieldTextSnapshot(
            text = cachedText,
            mode = FieldReadMode.SESSION_CACHE
        )
    }
}
