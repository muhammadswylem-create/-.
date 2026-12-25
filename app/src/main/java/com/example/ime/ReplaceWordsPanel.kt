package com.example.ime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TaaMarbutaStore

/**
 * Represents a single occurrence of a word ending in ة or ه inside the active editor field.
 */
data class ReplaceableWordItem(
    val id: Int,
    val currentWord: String,
    val startIndex: Int,
    val endIndex: Int,
    val matchedDictionaryKey: String?,
    val suggestedDictionaryKey: String
) {
    val isInDictionary: Boolean get() = matchedDictionaryKey != null

    val toggledWord: String
        get() = when {
            currentWord.endsWith('ه') -> currentWord.dropLast(1) + 'ة'
            currentWord.endsWith('ة') -> currentWord.dropLast(1) + 'ه'
            else -> currentWord
        }
}

/**
 * Pure helper extracting all words ending in ه or ة from [text] with exact character offsets
 * and matching them against [dictionarySet].
 */
object ReplaceWordsExtractor {
    private val arabicWordRegex = Regex("[${TaaMarbutaStore.ARABIC_LETTER_CLASS}]+")

    fun extract(text: String, dictionarySet: Set<String>): List<ReplaceableWordItem> {
        var nextId = 0
        return arabicWordRegex.findAll(text)
            .filter { match ->
                val w = match.value
                w.length >= 2 && (w.endsWith('ه') || w.endsWith('ة'))
            }
            .map { match ->
                val word = match.value
                ReplaceableWordItem(
                    id = nextId++,
                    currentWord = word,
                    startIndex = match.range.first,
                    endIndex = match.range.last + 1,
                    matchedDictionaryKey = TaaMarbutaStore.findMatchingKey(word, dictionarySet),
                    suggestedDictionaryKey = TaaMarbutaStore.canonicalDictionaryKey(word)
                )
            }
            .toList()
    }
}

@Composable
fun ReplaceWordsKeyboardPanel(
    items: List<ReplaceableWordItem>,
    isReadOnlyFallback: Boolean,
    onToggleWordEnding: (ReplaceableWordItem) -> Unit,
    onAddOrRemoveFromDictionary: (ReplaceableWordItem) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        // Accessible header bar with heading semantics + Refresh + Close (all 48.dp touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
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
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "استبدال الكلمات (${items.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .testTag("refresh_replace_words_button")
                        .semantics { contentDescription = "تحديث الكلمات من الحقل" }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .testTag("close_replace_words_button")
                        .semantics { contentDescription = "إغلاق استبدال الكلمات" }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isReadOnlyFallback && items.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "عرض من ذاكرة الجلسة؛ قد يمنع هذا الحقل التعديل التلقائي، لكن يمكنك الإضافة أو الحذف من القاموس.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "لا توجد كلمات تنتهي بالتاء المربوطة (ة) أو الهاء (ه) في النص الحالي.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRefresh,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("تحديث")
                        }
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("العودة للحروف")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val targetEnding = if (item.currentWord.endsWith('ه')) "ة" else "ه"
                    val dictTarget = item.matchedDictionaryKey ?: item.suggestedDictionaryKey

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.currentWord,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { contentDescription = "كلمة ${item.currentWord}" }
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (item.isInDictionary) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = if (item.isInDictionary) "محفوظة بالقاموس" else "غير محفوظة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isInDictionary) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onToggleWordEnding(item) },
                                    enabled = !isReadOnlyFallback,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(48.dp)
                                        .testTag("replace_word_instant_${item.id}")
                                        .semantics {
                                            contentDescription = if (isReadOnlyFallback) {
                                                "تعذر الاستبدال التلقائي داخل هذا الحقل"
                                            } else {
                                                "استبدال فوري إلى ${item.toggledWord}"
                                            }
                                        }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "استبدال فوري ($targetEnding)",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (item.isInDictionary) {
                                    OutlinedButton(
                                        onClick = { onAddOrRemoveFromDictionary(item) },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("replace_word_dict_btn_${item.id}")
                                            .semantics {
                                                contentDescription = "حذف كلمة $dictTarget من القاموس"
                                            }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("حذف", style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onAddOrRemoveFromDictionary(item) },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("replace_word_dict_btn_${item.id}")
                                            .semantics {
                                                contentDescription = "إضافة كلمة $dictTarget إلى القاموس"
                                            }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("إضافة", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
