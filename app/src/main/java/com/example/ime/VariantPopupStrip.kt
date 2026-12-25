package com.example.ime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * Same-window Gboard-style horizontal popup strip for long-press alternative letters.
 * Rendered in the same window as the keyboard so a single continuous press can:
 *   1. Hold a key deliberately (800ms) -> strip opens right above the key
 *   2. Slide left/right across pills in the SAME gesture -> live highlight + haptic (+ TalkBack speech)
 *   3. Lift finger -> commits selected letter and dismisses strip immediately
 */
@Composable
fun VariantPopupStrip(
    registry: KeyboardKeyRegistry,
    rootOriginInWindow: Offset,
    rootWidthPx: Int
) {
    val anchor = registry.openVariantsAnchorBounds ?: return
    val variants = registry.openVariantsList
    if (!registry.hasOpenVariants || variants.isEmpty()) return

    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.roundToPx() }
    val edgePadPx = with(density) { 6.dp.roundToPx() }
    val estPillWidthPx = with(density) { 50.dp.roundToPx() }
    val estHeightPx = with(density) { 60.dp.roundToPx() }
    val estContainerPadPx = with(density) { 12.dp.roundToPx() }

    var stripWidthPx by remember(registry.openVariantsKeyId) { mutableIntStateOf(0) }
    var stripHeightPx by remember(registry.openVariantsKeyId) { mutableIntStateOf(0) }
    val slotBoundsMap = remember(registry.openVariantsKeyId, variants) {
        mutableStateMapOf<Int, Rect>()
    }

    LaunchedEffect(slotBoundsMap.size, variants.size, registry.openVariantsKeyId) {
        if (slotBoundsMap.size == variants.size) {
            registry.updateVariantSlotBounds(
                List(variants.size) { idx -> slotBoundsMap[idx] ?: Rect.Zero }
            )
        }
    }

    val effectiveWidthPx = if (stripWidthPx > 0) stripWidthPx else (variants.size * estPillWidthPx + estContainerPadPx)
    val effectiveHeightPx = if (stripHeightPx > 0) stripHeightPx else estHeightPx

    val anchorCenterXInRoot = ((anchor.left + anchor.right) / 2f) - rootOriginInWindow.x
    val anchorTopInRoot = anchor.top - rootOriginInWindow.y
    val maxOffsetX = (rootWidthPx - effectiveWidthPx - edgePadPx).coerceAtLeast(edgePadPx)
    val offsetX = (anchorCenterXInRoot - effectiveWidthPx / 2f)
        .roundToInt()
        .coerceIn(edgePadPx, maxOffsetX)
    val offsetY = (anchorTopInRoot - effectiveHeightPx - gapPx)
        .roundToInt()
        .coerceAtLeast(0)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            shadowElevation = 10.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .zIndex(50f)
                .offset { IntOffset(offsetX, offsetY) }
                .onSizeChanged { size ->
                    stripWidthPx = size.width
                    stripHeightPx = size.height
                }
                .testTag("variant_popup_strip")
                .semantics { isTraversalGroup = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                variants.forEachIndexed { index, variant ->
                    val isSelected = index == registry.selectedVariantIndex
                    val labelAr = KeyboardLayouts.accessibilityLabelFor(variant)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .height(48.dp)
                            .onGloballyPositioned { coords ->
                                val bounds = coords.boundsInWindow()
                                slotBoundsMap[index] = bounds
                                if (slotBoundsMap.size == variants.size) {
                                    registry.updateVariantSlotBounds(
                                        List(variants.size) { idx -> slotBoundsMap[idx] ?: Rect.Zero }
                                    )
                                }
                            }
                            .clickable {
                                registry.selectedVariantIndex = index
                                registry.commitSelectedVariantAndDismiss()
                            }
                            .testTag("variant_popup_item_$index")
                            .semantics {
                                role = Role.Button
                                selected = isSelected
                                contentDescription = labelAr
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = variant,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
