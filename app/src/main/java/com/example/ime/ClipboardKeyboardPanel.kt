package com.example.ime

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ClipboardEntry
import com.example.data.ClipboardEntryType
import com.example.data.ClipboardStore

@Composable
fun ClipboardKeyboardPanel(
    entries: List<ClipboardEntry>,
    clipboardStore: ClipboardStore,
    onPasteEntry: (ClipboardEntry) -> Unit,
    onTogglePin: (ClipboardEntry) -> Unit,
    onDeleteEntry: (ClipboardEntry) -> Unit,
    onClose: () -> Unit
) {
    val pinned = remember(entries) { entries.filter { it.isPinned }.sortedByDescending { it.timestampMs } }
    val recent = remember(entries) { entries.filter { !it.isPinned }.sortedByDescending { it.timestampMs } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(256.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        // Header with Close button returning to Alpha keys
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "الحافظة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp)
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .height(48.dp)
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = "إغلاق الحافظة" }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("إغلاق", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (pinned.isEmpty() && recent.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "الحافظة فارغة. تُحفظ النصوص والصور المنسوخة تلقائيًا هنا.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (pinned.isNotEmpty()) {
                    item {
                        Text(
                            text = "المثبتة (${pinned.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    items(pinned, key = { "pin_${it.id}" }) { entry ->
                        ClipboardRowCard(
                            entry = entry,
                            clipboardStore = clipboardStore,
                            onPaste = { onPasteEntry(entry) },
                            onTogglePin = { onTogglePin(entry) },
                            onDelete = { onDeleteEntry(entry) }
                        )
                    }
                }

                if (recent.isNotEmpty()) {
                    item {
                        Text(
                            text = "الأخيرة — تُحذف تلقائيًا بعد ساعة (${recent.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    items(recent, key = { "rec_${it.id}" }) { entry ->
                        ClipboardRowCard(
                            entry = entry,
                            clipboardStore = clipboardStore,
                            onPaste = { onPasteEntry(entry) },
                            onTogglePin = { onTogglePin(entry) },
                            onDelete = { onDeleteEntry(entry) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipboardRowCard(
    entry: ClipboardEntry,
    clipboardStore: ClipboardStore,
    onPaste: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val spokenContent = if (entry.type == ClipboardEntryType.IMAGE) {
        "صورة منسوخة"
    } else {
        entry.text
    }
    val pinActionDesc = if (entry.isPinned) {
        "إلغاء تثبيت $spokenContent"
    } else {
        "تثبيت $spokenContent"
    }
    val deleteActionDesc = "حذف $spokenContent"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (entry.isPinned) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = false) {}
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Main clickable content area (pastes text or image on tap)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(if (entry.type == ClipboardEntryType.IMAGE) 68.dp else 48.dp)
                    .clickable(onClick = onPaste)
                    .semantics { contentDescription = spokenContent },
                contentAlignment = Alignment.CenterStart
            ) {
                if (entry.type == ClipboardEntryType.IMAGE) {
                    val bitmap = remember(entry.imageFileName) {
                        BitmapFactory.decodeFile(clipboardStore.imageFileFor(entry).absolutePath)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "صورة منسوخة",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Text(
                            text = "صورة منسوخة",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.width(2.dp))

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.semantics { contentDescription = pinActionDesc }
            ) {
                Icon(
                    imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = pinActionDesc,
                    tint = if (entry.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.semantics { contentDescription = deleteActionDesc }
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = deleteActionDesc,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
