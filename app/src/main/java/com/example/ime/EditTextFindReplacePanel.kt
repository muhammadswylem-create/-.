package com.example.ime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.TaaMarbutaStore

enum class EditTextFieldTarget(val labelAr: String) {
    ORIGINAL("النص أو الرمز الأصلي"),
    REPLACEMENT("البديل (فارغ للحذف)")
}

/**
 * Deletes the last visual symbol/code point without ever splitting UTF-16 surrogate pairs
 * (emojis like 😂, 🍆), variation selectors (❤️), regional flag pairs (🇵🇸), or ZWJ sequences.
 */
internal fun removeLastGraphemeOrCodePoint(text: String): String {
    if (text.isEmpty()) return text
    var idx = text.length
    // Remove trailing variation selector(s) + base code point
    while (idx > 0) {
        val cp = text.codePointBefore(idx)
        idx -= Character.charCount(cp)
        if (cp == 0xFE0F || cp == 0xFE0E) {
            continue
        }
        // If preceded by a ZWJ (U+200D), keep removing the joined cluster
        if (idx > 0 && text.codePointBefore(idx) == 0x200D) {
            idx--
            continue
        }
        // If we removed a Regional Indicator, remove its paired Regional Indicator (country flags like 🇵🇸)
        if (cp in 0x1F1E6..0x1F1FF && idx > 0) {
            val prevCp = text.codePointBefore(idx)
            if (prevCp in 0x1F1E6..0x1F1FF) {
                idx -= Character.charCount(prevCp)
            }
        }
        break
    }
    return text.substring(0, idx.coerceAtLeast(0))
}

internal fun normalizeEditSearchTarget(raw: String): String =
    if (raw.isNotEmpty() && raw.isBlank()) raw else raw.trim()

data class EditTextReplaceStatus(
    val message: String,
    val isError: Boolean = false
)

data class FindReplaceResult(
    val updatedText: String,
    val replacements: Int,
    val usedWholeWord: Boolean
)

data class TextMatchOccurrence(
    val order: Int,
    val startIndex: Int,
    val endIndex: Int,
    val matchedText: String,
    val snippetBefore: String,
    val snippetAfter: String,
    val usedWholeWord: Boolean
) {
    val ordinalLabelAr: String get() = TextFindReplacer.ordinalLabelAr(order)
    val contextSnippet: String get() = "$snippetBefore$matchedText$snippetAfter"
}

/**
 * Pure find-and-replace engine for the active input field.
 * Tries whole-word matching first so short words like "في" never corrupt "فيه",
 * then falls back to exact literal substring matching so Arabic proclitics like "بمواضيعها" still match "مواضيعها".
 * Supports ordered occurrence listing so the user can choose 1, 2, or ALL matches.
 */
object TextFindReplacer {

    fun countMatches(source: String, rawTarget: String): Int {
        return findOccurrences(source, rawTarget).size
    }

    fun findOccurrences(source: String, rawTarget: String): List<TextMatchOccurrence> {
        val target = normalizeEditSearchTarget(rawTarget)
        if (source.isEmpty() || target.isEmpty()) return emptyList()

        val hasWordChars = target.any { it.isLetterOrDigit() }
        val chosen: Pair<List<MatchResult>, Boolean> = if (!hasWordChars) {
            // Pure punctuation, whitespace, or emoji — match literally so every mark/emoji is found!
            val exact = Regex.fromLiteral(target).findAll(source).toList()
            if (exact.isNotEmpty()) {
                exact to false
            } else {
                // Tolerate missing/extra emoji variation selector U+FE0F (e.g. ❤ vs ❤️)
                val stripped = target.replace("\uFE0F", "").replace("\uFE0E", "")
                if (stripped.isNotEmpty() && stripped != target) {
                    val flexPattern = buildVariationTolerantRegex(stripped)
                    flexPattern.findAll(source).toList() to false
                } else if (stripped.isNotEmpty()) {
                    val flexPattern = buildVariationTolerantRegex(stripped)
                    flexPattern.findAll(source).toList() to false
                } else {
                    emptyList<MatchResult>() to false
                }
            }
        } else {
            val wholeWordRegex = buildWholeWordRegex(target)
            val wholeMatches = wholeWordRegex.findAll(source).toList()
            if (wholeMatches.isNotEmpty()) {
                wholeMatches to true
            } else {
                Regex.fromLiteral(target).findAll(source).toList() to false
            }
        }

        val (matches, usedWhole) = chosen
        return matches.mapIndexed { idx, mr ->
            val start = mr.range.first
            val end = mr.range.last + 1
            val (before, after) = extractContextWindow(source, start, end)
            TextMatchOccurrence(
                order = idx + 1,
                startIndex = start,
                endIndex = end,
                matchedText = mr.value,
                snippetBefore = before,
                snippetAfter = after,
                usedWholeWord = usedWhole
            )
        }
    }

    private fun buildVariationTolerantRegex(baseWithoutVs: String): Regex {
        val sb = StringBuilder()
        var i = 0
        while (i < baseWithoutVs.length) {
            val cp = baseWithoutVs.codePointAt(i)
            val charStr = String(Character.toChars(cp))
            sb.append(Regex.escape(charStr))
            sb.append("[\uFE0E\uFE0F]?")
            i += Character.charCount(cp)
        }
        return Regex(sb.toString())
    }

    fun replace(
        source: String,
        rawTarget: String,
        rawReplacement: String
    ): FindReplaceResult {
        val occurrences = findOccurrences(source, rawTarget)
        if (occurrences.isEmpty()) {
            return FindReplaceResult(source, 0, usedWholeWord = false)
        }
        return replaceSelected(
            source = source,
            occurrences = occurrences,
            selectedOrders = occurrences.map { it.order }.toSet(),
            rawReplacement = rawReplacement
        )
    }

    fun replaceSelected(
        source: String,
        occurrences: List<TextMatchOccurrence>,
        selectedOrders: Set<Int>,
        rawReplacement: String
    ): FindReplaceResult {
        if (source.isEmpty() || occurrences.isEmpty() || selectedOrders.isEmpty()) {
            return FindReplaceResult(source, 0, usedWholeWord = occurrences.firstOrNull()?.usedWholeWord ?: false)
        }
        val replacement = rawReplacement.trim()
        val toReplace = occurrences
            .filter { it.order in selectedOrders }
            .sortedByDescending { it.startIndex }

        if (toReplace.isEmpty()) {
            return FindReplaceResult(source, 0, usedWholeWord = occurrences.first().usedWholeWord)
        }

        val builder = StringBuilder(source)
        var replaced = 0
        for (occ in toReplace) {
            if (occ.startIndex >= 0 && occ.endIndex <= builder.length && occ.startIndex < occ.endIndex) {
                val slice = builder.substring(occ.startIndex, occ.endIndex)
                if (slice == occ.matchedText) {
                    builder.replace(occ.startIndex, occ.endIndex, replacement)
                    replaced++
                }
            }
        }
        return FindReplaceResult(
            updatedText = builder.toString(),
            replacements = replaced,
            usedWholeWord = occurrences.first().usedWholeWord
        )
    }

    fun ordinalLabelAr(order: Int): String = when (order) {
        1 -> "الموضع الأول"
        2 -> "الموضع الثاني"
        3 -> "الموضع الثالث"
        4 -> "الموضع الرابع"
        5 -> "الموضع الخامس"
        6 -> "الموضع السادس"
        7 -> "الموضع السابع"
        8 -> "الموضع الثامن"
        9 -> "الموضع التاسع"
        10 -> "الموضع العاشر"
        else -> "الموضع رقم $order"
    }

    private fun extractContextWindow(source: String, start: Int, end: Int): Pair<String, String> {
        val maxSideChars = 26
        val lineStart = source.lastIndexOf('\n', startIndex = (start - 1).coerceAtLeast(0)).let {
            if (it == -1 || start == 0) 0 else it + 1
        }
        val lineEnd = source.indexOf('\n', startIndex = end).let {
            if (it == -1) source.length else it
        }

        var rawBeforeStart = (start - maxSideChars).coerceAtLeast(lineStart)
        if (rawBeforeStart > lineStart) {
            val nextSpace = source.indexOf(' ', rawBeforeStart)
            if (nextSpace != -1 && nextSpace < start) {
                rawBeforeStart = nextSpace + 1
            }
        }
        // Avoid splitting a UTF-16 surrogate pair (emoji) at the start boundary
        if (rawBeforeStart in 1 until source.length &&
            Character.isLowSurrogate(source[rawBeforeStart]) &&
            Character.isHighSurrogate(source[rawBeforeStart - 1])
        ) {
            rawBeforeStart--
        }
        val beforePrefix = if (rawBeforeStart > lineStart) "…" else ""
        val beforeText = beforePrefix + source.substring(rawBeforeStart, start)

        var rawAfterEnd = (end + maxSideChars).coerceAtMost(lineEnd)
        if (rawAfterEnd < lineEnd) {
            val prevSpace = source.lastIndexOf(' ', rawAfterEnd)
            if (prevSpace != -1 && prevSpace >= end) {
                rawAfterEnd = prevSpace
            }
        }
        // Avoid splitting a UTF-16 surrogate pair (emoji) at the end boundary
        if (rawAfterEnd in 1 until source.length &&
            Character.isLowSurrogate(source[rawAfterEnd]) &&
            Character.isHighSurrogate(source[rawAfterEnd - 1])
        ) {
            rawAfterEnd++
        }
        val afterSuffix = if (rawAfterEnd < lineEnd) "…" else ""
        val afterText = source.substring(end, rawAfterEnd) + afterSuffix

        return beforeText to afterText
    }

    private fun buildWholeWordRegex(target: String): Regex {
        val escaped = Regex.escape(target)
        val letterClass = TaaMarbutaStore.ARABIC_LETTER_CLASS
        val hasArabic = target.any { it in '\u0621'..'\u063A' || it in '\u0641'..'\u064A' || it in '\u066E'..'\u06D5' }
        val pattern = if (hasArabic) {
            "(?<![$letterClass])$escaped(?![$letterClass])"
        } else {
            "(?<![A-Za-z0-9_])$escaped(?![A-Za-z0-9_])"
        }
        return Regex(pattern)
    }
}

/**
 * Compact in-keyboard Find & Replace panel with two input boxes
 * («الكلمة الأصلية» and «الكلمة البديلة») plus ordered occurrence selection
 * so the user can replace 1, 2, specific matches, or «الجميع» at once.
 */
@Composable
fun EditTextFindReplacePanel(
    targetQuery: String,
    replacementQuery: String,
    activeTarget: EditTextFieldTarget,
    activeInputSubMode: KeyboardMode = KeyboardMode.ALPHA,
    matchCount: Int,
    occurrences: List<TextMatchOccurrence>,
    selectedOrders: Set<Int>,
    showResults: Boolean,
    isReadOnlyFallback: Boolean,
    status: EditTextReplaceStatus?,
    onSelectTarget: (EditTextFieldTarget) -> Unit,
    onSelectInputSubMode: (KeyboardMode) -> Unit = {},
    onClearTarget: (EditTextFieldTarget) -> Unit,
    onSearchOccurrences: () -> Unit,
    onToggleOccurrence: (Int) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplySelectedReplace: () -> Unit,
    onBackToTyping: () -> Unit,
    onRefreshField: () -> Unit,
    onClose: () -> Unit
) {
    val hasTarget = normalizeEditSearchTarget(targetQuery).isNotEmpty()
    val isDeleteMode = replacementQuery.trim().isEmpty()
    val matchLabel = when {
        isReadOnlyFallback -> "تعذر تعديل هذا الحقل"
        !hasTarget -> "نص أو رمز أو إيموجي"
        matchCount == 0 -> "غير موجود بالنص"
        matchCount == 1 -> "موضع واحد"
        matchCount == 2 -> "موضعان"
        else -> "$matchCount مواضع"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header row: heading + compact match status pill + Refresh + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) { heading() }
            ) {
                Icon(
                    imageVector = Icons.Filled.FindReplace,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "تعديل النص",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        isReadOnlyFallback -> MaterialTheme.colorScheme.errorContainer
                        hasTarget && matchCount > 0 -> MaterialTheme.colorScheme.primaryContainer
                        hasTarget && matchCount == 0 -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = matchLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isReadOnlyFallback -> MaterialTheme.colorScheme.onErrorContainer
                            hasTarget && matchCount > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                            hasTarget && matchCount == 0 -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefreshField,
                    modifier = Modifier
                        .testTag("edit_text_refresh_button")
                        .semantics { contentDescription = "إعادة قراءة النص من الحقل" }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .testTag("edit_text_close_button")
                        .semantics { contentDescription = "إغلاق تعديل النص" }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Two compact side-by-side input fields
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactFindReplaceBox(
                label = "الأصل (نص/رمز)",
                placeholder = "مثال: ؟ أو 😂",
                value = targetQuery,
                isActive = !showResults && activeTarget == EditTextFieldTarget.ORIGINAL,
                testTag = "edit_text_original_field",
                onSelect = { onSelectTarget(EditTextFieldTarget.ORIGINAL) },
                onClear = { onClearTarget(EditTextFieldTarget.ORIGINAL) },
                modifier = Modifier.weight(1f)
            )
            CompactFindReplaceBox(
                label = "البديل (فارغ للحذف)",
                placeholder = "اتركه فارغًا للحذف",
                value = replacementQuery,
                isActive = !showResults && activeTarget == EditTextFieldTarget.REPLACEMENT,
                testTag = "edit_text_replacement_field",
                onSelect = { onSelectTarget(EditTextFieldTarget.REPLACEMENT) },
                onClear = { onClearTarget(EditTextFieldTarget.REPLACEMENT) },
                modifier = Modifier.weight(1f)
            )
        }

        if (!showResults) {
            // Search phase action row + inline input-mode chips (Letters / Symbols / Emoji)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onSearchOccurrences,
                    enabled = hasTarget && !isReadOnlyFallback,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("edit_text_search_button")
                        .semantics {
                            contentDescription = "بحث وعرض المواضع بالترتيب"
                        }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "بحث",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                EditSubModeChip(
                    label = "حروف",
                    icon = Icons.Filled.Keyboard,
                    selected = activeInputSubMode == KeyboardMode.ALPHA,
                    testTag = "edit_submode_alpha",
                    onClick = { onSelectInputSubMode(KeyboardMode.ALPHA) },
                    modifier = Modifier.weight(1f)
                )
                EditSubModeChip(
                    label = "رموز",
                    icon = Icons.Filled.Tag,
                    selected = activeInputSubMode == KeyboardMode.SYMBOLS || activeInputSubMode == KeyboardMode.NUMBERS,
                    testTag = "edit_submode_symbols",
                    onClick = { onSelectInputSubMode(KeyboardMode.SYMBOLS) },
                    modifier = Modifier.weight(1f)
                )
                EditSubModeChip(
                    label = "إيموجي",
                    icon = Icons.Filled.EmojiEmotions,
                    selected = activeInputSubMode == KeyboardMode.EMOJI,
                    testTag = "edit_submode_emoji",
                    onClick = { onSelectInputSubMode(KeyboardMode.EMOJI) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (status != null) {
                StatusFeedbackPill(status = status, modifier = Modifier.fillMaxWidth())
            }
        } else {
            // Ordered occurrence selection list (1st, 2nd, 3rd... + «الجميع» at top)
            val allSelected = occurrences.isNotEmpty() && selectedOrders.size == occurrences.size
            val selectedCount = selectedOrders.size

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top «الجميع» toggle row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onToggleSelectAll)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("edit_text_select_all_occurrences")
                            .semantics {
                                role = Role.Checkbox
                                contentDescription = "الجميع، تحديد أو إلغاء تحديد كل المواضع (${occurrences.size})"
                                stateDescription = if (allSelected) "محدد بالكامل" else if (selectedCount > 0) "محدد $selectedCount من ${occurrences.size}" else "غير محدد"
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (allSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "الجميع (${occurrences.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selectedCount > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (selectedCount == 0) "اختر ما تريد تعديله" else "المحدد: $selectedCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedCount > 0) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 104.dp, max = 200.dp)
                            .testTag("edit_text_occurrences_list")
                    ) {
                        items(occurrences, key = { "${it.order}_${it.startIndex}" }) { occ ->
                            val isSelected = occ.order in selectedOrders
                            OccurrenceRow(
                                occurrence = occ,
                                isSelected = isSelected,
                                onToggle = { onToggleOccurrence(occ.order) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                    }
                }
            }

            if (status != null) {
                StatusFeedbackPill(status = status, modifier = Modifier.fillMaxWidth())
            }

            // Results action row: Replace Selected + Back to Typing
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApplySelectedReplace,
                    enabled = selectedCount > 0 && !isReadOnlyFallback,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_text_apply_replace_button")
                        .semantics {
                            val actionWord = if (isDeleteMode) "حذف" else "استبدال"
                            contentDescription = when {
                                selectedCount == 0 -> "$actionWord المحدد، اختر موضعًا واحدًا على الأقل"
                                allSelected -> "$actionWord الجميع، عدد المواضع $selectedCount"
                                else -> "$actionWord المحدد، عدد المواضع $selectedCount"
                            }
                        }
                ) {
                    Icon(
                        imageVector = if (isDeleteMode) Icons.Filled.DeleteOutline else Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            isDeleteMode && selectedCount == 0 -> "حذف المحدد"
                            isDeleteMode && allSelected && occurrences.size > 1 -> "حذف الجميع ($selectedCount)"
                            isDeleteMode -> "حذف المحدد ($selectedCount)"
                            selectedCount == 0 -> "استبدال المحدد"
                            allSelected && occurrences.size > 1 -> "استبدال الجميع ($selectedCount)"
                            else -> "استبدال المحدد ($selectedCount)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onBackToTyping,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("edit_text_back_to_typing_button")
                        .semantics {
                            contentDescription = "رجوع إلى لوحة الكتابة"
                        }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "رجوع",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun OccurrenceRow(
    occurrence: TextMatchOccurrence,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val annotatedContext = buildAnnotatedString {
        append(occurrence.snippetBefore)
        withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) {
            append(occurrence.matchedText)
        }
        append(occurrence.snippetAfter)
    }

    Surface(
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onToggle)
            .testTag("edit_occurrence_${occurrence.order}")
            .semantics {
                role = Role.Checkbox
                contentDescription = "${occurrence.ordinalLabelAr}: ${occurrence.contextSnippet}"
                stateDescription = if (isSelected) "محددة" else "غير محددة"
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = null,
                tint = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = occurrence.ordinalLabelAr,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = annotatedContext,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatusFeedbackPill(
    status: EditTextReplaceStatus,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (status.isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        modifier = modifier
    ) {
        Text(
            text = status.message,
            style = MaterialTheme.typography.labelSmall,
            color = if (status.isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CompactFindReplaceBox(
    label: String,
    placeholder: String,
    value: String,
    isActive: Boolean,
    testTag: String,
    onSelect: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isActive) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clickable(onClick = onSelect)
            .testTag(testTag)
            .semantics {
                contentDescription = if (value.isBlank()) label else "$label: $value"
                stateDescription = if (isActive) "محدد للكتابة" else "اضغط للكتابة هنا"
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(contentAlignment = Alignment.CenterStart) {
                    val display = if (value.isEmpty()) placeholder else "$value${if (isActive) "│" else ""}"
                    Text(
                        text = display,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (value.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (value.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.semantics { contentDescription = "مسح $label" }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Clear,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditSubModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics {
                role = Role.Tab
                contentDescription = "لوحة $label داخل تعديل النص"
                stateDescription = if (selected) "نشطة" else "غير نشطة"
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

