package com.example.ime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.OpenRouterStore

enum class AuthorFieldTarget(val labelAr: String, val shortLabelAr: String) {
    OUTLINE("رؤوس الأقلام والموضوع", "رؤوس الأقلام"),
    INSTRUCTIONS("تعليمات نظام الكتابة", "تعليمات الكتابة")
}

/**
 * In-keyboard creative Author panel («المؤلف») powered by OpenRouter.
 * Pure black AMOLED styling with compact TalkBack-first navigation:
 * - Two side-by-side 48.dp tabs switch between «رؤوس الأقلام» and «تعليمات الكتابة».
 * - A single clean active-field readout avoids nested clickable/scroll focus traps so
 *   TalkBack reaches the typing keys and Spacebar effortlessly.
 */
@Composable
fun AuthorComposerPanel(
    outlineText: String,
    instructionsText: String,
    activeTarget: AuthorFieldTarget,
    webSearchEnabled: Boolean,
    isConfigured: Boolean,
    temperature: Float,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectTarget: (AuthorFieldTarget) -> Unit,
    onClearTarget: (AuthorFieldTarget) -> Unit,
    onToggleWebSearch: () -> Unit,
    onGenerate: () -> Unit,
    onCancelRequest: () -> Unit,
    onOpenOpenRouterSettings: () -> Unit,
    onBackToStyles: () -> Unit,
    onClose: () -> Unit
) {
    val canGenerate = isConfigured && !isLoading && outlineText.trim().isNotEmpty()
    val tempLabel = OpenRouterStore.formatTemperature(temperature)
    val activeValue = if (activeTarget == AuthorFieldTarget.OUTLINE) outlineText else instructionsText
    val activePlaceholder = if (activeTarget == AuthorFieldTarget.OUTLINE) {
        "اكتب أو أملي النقاط والأفكار التي تريد التأليف عنها..."
    } else {
        "مثال: مقال إبداعي مشوّق، نبرة جريئة أو عامية، فقرات مرتبة..."
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 1. Header row: Back to styles + Heading + Unified Temperature + Close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { isTraversalGroup = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBackToStyles,
                    modifier = Modifier
                        .testTag("author_back_to_styles_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "رجوع إلى أساليب الكتابة"
                        }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) { heading() }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Create,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "المؤلف",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .testTag("author_temperature_badge")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "حرارة النموذج الموحدة $tempLabel"
                        }
                ) {
                    Text(
                        text = "الحرارة: $tempLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .testTag("author_close_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "إغلاق المؤلف"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 2. Two crisp 48.dp field tabs (no nested clickables, clear TalkBack selection state)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { isTraversalGroup = true },
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuthorFieldTab(
                target = AuthorFieldTarget.OUTLINE,
                isActive = activeTarget == AuthorFieldTarget.OUTLINE,
                hasContent = outlineText.isNotBlank(),
                testTag = "author_outline_field",
                modifier = Modifier.weight(1f),
                onClick = { onSelectTarget(AuthorFieldTarget.OUTLINE) }
            )
            AuthorFieldTab(
                target = AuthorFieldTarget.INSTRUCTIONS,
                isActive = activeTarget == AuthorFieldTarget.INSTRUCTIONS,
                hasContent = instructionsText.isNotBlank(),
                testTag = "author_instructions_field",
                modifier = Modifier.weight(1f),
                onClick = { onSelectTarget(AuthorFieldTarget.INSTRUCTIONS) }
            )
        }

        // 3. Clean single active-field readout + separate sibling clear button (zero focus trap)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 72.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .semantics(mergeDescendants = true) {
                            contentDescription = if (activeValue.isBlank()) {
                                "${activeTarget.labelAr}: فارغ"
                            } else {
                                "${activeTarget.labelAr}: $activeValue"
                            }
                        }
                ) {
                    val display = if (activeValue.isEmpty()) activePlaceholder else "$activeValue│"
                    Text(
                        text = display,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (activeValue.isNotEmpty()) FontWeight.Medium else FontWeight.Normal,
                        color = if (activeValue.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                if (activeValue.isNotEmpty()) {
                    IconButton(
                        onClick = { onClearTarget(activeTarget) },
                        modifier = Modifier
                            .testTag("author_clear_active_button")
                            .semantics {
                                role = Role.Button
                                contentDescription = "مسح ${activeTarget.labelAr}"
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (!isConfigured) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "إعدادات OpenRouter غير مكتملة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onOpenOpenRouterSettings,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("author_open_openrouter_settings")
                            .semantics {
                                role = Role.Button
                                contentDescription = "فتح إعدادات OpenRouter"
                            }
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("الإعدادات", maxLines = 1)
                    }
                }
            }
        }

        // 4. Primary actions row: Generate + Web search toggle
        if (isLoading) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "جاري تأليف النص بإبداع...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onCancelRequest,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("author_cancel_request_button")
                            .semantics {
                                role = Role.Button
                                contentDescription = "إلغاء التأليف"
                            }
                    ) {
                        Text("إلغاء")
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { isTraversalGroup = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGenerate,
                    enabled = canGenerate,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("author_generate_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "تأليف النص الإبداعي باستخدام OpenRouter"
                        }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Create,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "تأليف النص",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                // Web Search permission toggle (default ON)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (webSearchEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (webSearchEnabled) 1.5.dp else 1.dp,
                        color = if (webSearchEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable(enabled = !isLoading, onClick = onToggleWebSearch)
                        .testTag("author_web_search_toggle")
                        .semantics {
                            role = Role.Checkbox
                            contentDescription = "البحث في الإنترنت"
                            stateDescription = if (webSearchEnabled) "مفعّل" else "معطّل"
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = if (webSearchEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (webSearchEnabled) "بحث الويب: مفعل" else "بحث الويب: معطل",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (webSearchEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthorFieldTab(
    target: AuthorFieldTarget,
    isActive: Boolean,
    hasContent: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val borderColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val contentColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusDesc = buildString {
        append(if (isActive) "محدد للكتابة" else "غير محدد")
        append(if (hasContent) "، يحتوي نصًا" else "، فارغ")
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics {
                role = Role.Tab
                selected = isActive
                contentDescription = target.labelAr
                stateDescription = statusDesc
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (hasContent) "${target.shortLabelAr} •" else target.shortLabelAr,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
