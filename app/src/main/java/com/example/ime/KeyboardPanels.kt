package com.example.ime

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EmojiCategory
import com.example.data.EmojiData

@Composable
fun NumbersKeyboardPanel(
    rowHeightDp: Int,
    onCommitDigit: (String) -> Unit
) {
    val keyHeight = (rowHeightDp * 1.15f).toInt().coerceAtLeast(54)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EmojiData.dialpadNumberRows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { digit ->
                    KeyboardKeySurface(
                        keyId = "dial_r${rIdx}_$digit",
                        label = digit,
                        contentDesc = KeyboardLayouts.accessibilityLabelFor(digit),
                        variants = KeyboardLayouts.longPressVariants[digit],
                        fontSizeSp = 26,
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight.dp),
                        isSpecial = false,
                        onSelectVariant = onCommitDigit,
                        onClick = { onCommitDigit(digit) }
                    )
                }
            }
        }

        // Bottom dialpad row: "." | "0" | "-" (strict LTR order with large centered 0)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { isTraversalGroup = true },
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KeyboardKeySurface(
                keyId = "dial_dot",
                label = ".",
                contentDesc = KeyboardLayouts.accessibilityLabelFor("."),
                fontSizeSp = 24,
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight.dp),
                isSpecial = true,
                onClick = { onCommitDigit(".") }
            )
            KeyboardKeySurface(
                keyId = "dial_0",
                label = "0",
                contentDesc = KeyboardLayouts.accessibilityLabelFor("0"),
                variants = KeyboardLayouts.longPressVariants["0"],
                fontSizeSp = 26,
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight.dp),
                isSpecial = false,
                onSelectVariant = onCommitDigit,
                onClick = { onCommitDigit("0") }
            )
            KeyboardKeySurface(
                keyId = "dial_dash",
                label = "-",
                contentDesc = KeyboardLayouts.accessibilityLabelFor("-"),
                variants = listOf("+", "#", "*", "—", "_"),
                fontSizeSp = 24,
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight.dp),
                isSpecial = true,
                onSelectVariant = onCommitDigit,
                onClick = { onCommitDigit("-") }
            )
        }
    }
}

@Composable
fun SymbolsKeyboardPanel(
    page: Int,
    rowHeightDp: Int,
    onCommitSymbol: (String) -> Unit
) {
    val rows = if (page == 1) EmojiData.kbSymbolsPage1 else EmojiData.kbSymbolsPage2
    val symHeight = (rowHeightDp + 6).coerceAtLeast(52)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        rows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEachIndexed { cIdx, glyph ->
                    KeyboardKeySurface(
                        keyId = "sym_p${page}_${rIdx}_${cIdx}_$glyph",
                        label = glyph,
                        contentDesc = KeyboardLayouts.accessibilityLabelFor(glyph),
                        modifier = Modifier
                            .weight(1f)
                            .height(symHeight.dp),
                        isSpecial = false,
                        onClick = { onCommitSymbol(glyph) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmojiKeyboardPanel(
    recentEmojis: List<String>,
    searchQuery: String,
    isSearchActive: Boolean,
    onToggleSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onBackToAlpha: () -> Unit,
    onQuickSearchChip: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(EmojiCategory.SMILEYS) }
    val emojis = remember(selectedCategory, recentEmojis, searchQuery) {
        if (searchQuery.isNotBlank()) {
            EmojiData.search(searchQuery)
        } else {
            EmojiData.emojisFor(selectedCategory, recentEmojis)
        }
    }

    val quickChips = listOf("حب", "ضحك", "فلسطين", "قهوة", "ورد", "مبروك", "دعاء", "نار")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        // Samsung-style Emoji Search Bar inside keyboard
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(
                        width = if (isSearchActive) 1.5.dp else 0.dp,
                        color = if (isSearchActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable(onClick = onToggleSearch)
                    .testTag("ime_emoji_search_bar")
                    .semantics { contentDescription = "البحث في الإيموجي" }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (searchQuery.isBlank()) "ابحث في الإيموجي (مثال: حب، ضحك، فلسطين)..." else searchQuery,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (searchQuery.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = onClearSearch) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "مسح البحث",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(48.dp)
                    .combinedClickable(
                        onClick = onBackspace,
                        onLongClick = onClearAll,
                        onLongClickLabel = "حذف النص بالكامل"
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = "حذف"
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Quick Arabic search tags row
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(quickChips) { chip ->
                val selected = searchQuery == chip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .height(34.dp)
                        .clickable { onQuickSearchChip(if (selected) "" else chip) }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Emoji grid
        Box(modifier = Modifier.weight(1f)) {
            if (emojis.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "لا توجد نتائج مطابقة للبحث",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 48.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(emojis, key = { "${it.category.name}_${it.glyph}_${it.nameAr}" }) { entry ->
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectEmoji(entry.glyph) }
                                .semantics { contentDescription = entry.nameAr },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = entry.glyph, fontSize = 24.sp)
                        }
                    }
                }
            }
        }

        // Bottom Samsung-style category tabs + ABC back key
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .height(44.dp)
                        .clickable(onClick = onBackToAlpha)
                        .semantics {
                            role = Role.Button
                            contentDescription = "حروف"
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("أبج", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            items(EmojiCategory.entries) { cat ->
                val isSelected = searchQuery.isBlank() && selectedCategory == cat
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        )
                        .clickable {
                            onClearSearch()
                            selectedCategory = cat
                        }
                        .semantics { contentDescription = cat.labelAr },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = cat.iconGlyph, fontSize = 18.sp)
                }
            }
        }
    }
}
