package com.example

import androidx.compose.ui.geometry.Rect
import com.example.data.EmojiData
import com.example.ime.KeyboardKeyRegistry
import com.example.ime.KeyboardLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutsTest {

    @Test
    fun dialpadNumberRowsFollowStrictLtrLayout() {
        assertEquals(
            listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            ),
            EmojiData.dialpadNumberRows
        )
    }

    @Test
    fun symbolsPagesContainZeroDigitsAndPreserveAllOriginalSymbols() {
        val page1Flat = EmojiData.kbSymbolsPage1.flatten()
        val page2Flat = EmojiData.kbSymbolsPage2.flatten()
        val allSymbols = page1Flat + page2Flat

        for (digit in '0'..'9') {
            assertFalse("Digit $digit must NOT appear in symbols keyboard!", allSymbols.contains(digit.toString()))
        }

        // Verify original page 1 symbols were all preserved
        val requiredOriginal = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/", "*", "\"", "'", ":", "؛", "،", "!", "؟", "«", "»")
        for (sym in requiredOriginal) {
            assertTrue("Missing original symbol $sym", allSymbols.contains(sym))
        }
    }

    @Test
    fun everySymbolAndDigitHasConciseArabicTalkBackLabel() {
        val glyphs = (EmojiData.kbSymbolsPage1.flatten() +
            EmojiData.kbSymbolsPage2.flatten() +
            EmojiData.dialpadNumberRows.flatten() +
            listOf("0", " ", "\n")).distinct()

        for (glyph in glyphs) {
            val label = KeyboardLayouts.accessibilityLabelFor(glyph)
            assertTrue("Blank TalkBack label for '$glyph'", label.isNotBlank())
        }
    }

    @Test
    fun longPressVariantsContainOnlyEssentialArabicLetters() {
        assertEquals(listOf("أ", "إ", "آ", "ء"), KeyboardLayouts.longPressVariants["ا"])
        assertEquals(listOf("ي", "ئ"), KeyboardLayouts.longPressVariants["ى"])
        assertEquals(listOf("ى", "ئ"), KeyboardLayouts.longPressVariants["ي"])
        assertEquals(listOf("ئ", "ؤ"), KeyboardLayouts.longPressVariants["ء"])
        assertEquals(listOf("ح", "خ"), KeyboardLayouts.longPressVariants["ج"])

        val allVariants = KeyboardLayouts.longPressVariants.values.flatten()
        assertFalse(allVariants.contains("ٱ"))
        assertFalse(allVariants.contains("چ"))
        assertFalse(allVariants.contains("گ"))
        assertFalse(allVariants.contains("پ"))
        assertFalse(allVariants.contains("ڤ"))
    }

    @Test
    fun deliberateLongPressDelayAndGboardDragSelectionWorkCorrectly() {
        assertEquals(3000L, KeyboardKeyRegistry.LONG_PRESS_VARIANTS_MS)

        val anchor = Rect(left = 200f, top = 400f, right = 290f, bottom = 500f)
        val slots = listOf(
            Rect(left = 100f, top = 280f, right = 190f, bottom = 380f), // أ
            Rect(left = 200f, top = 280f, right = 290f, bottom = 380f), // إ
            Rect(left = 300f, top = 280f, right = 390f, bottom = 380f), // آ
            Rect(left = 400f, top = 280f, right = 490f, bottom = 380f)  // ء
        )

        // Direct hits on strip
        assertEquals(0, KeyboardKeyRegistry.resolveVariantIndex(140f, 330f, anchor, slots))
        assertEquals(1, KeyboardKeyRegistry.resolveVariantIndex(245f, 330f, anchor, slots))
        assertEquals(3, KeyboardKeyRegistry.resolveVariantIndex(445f, 330f, anchor, slots))

        // Sliding horizontally while staying near the anchor key row still selects cleanly (like Gboard)
        assertEquals(2, KeyboardKeyRegistry.resolveVariantIndex(345f, 450f, anchor, slots))

        // Sliding into tiny gap between pills snaps to nearest pill (zero dead zones)
        assertEquals(0, KeyboardKeyRegistry.resolveVariantIndex(192f, 330f, anchor, slots))
        assertEquals(1, KeyboardKeyRegistry.resolveVariantIndex(198f, 330f, anchor, slots))

        // Sliding far outside vertically or horizontally cancels (-1)
        assertEquals(-1, KeyboardKeyRegistry.resolveVariantIndex(245f, 100f, anchor, slots))
        assertEquals(-1, KeyboardKeyRegistry.resolveVariantIndex(245f, 650f, anchor, slots))
        assertEquals(-1, KeyboardKeyRegistry.resolveVariantIndex(20f, 330f, anchor, slots))
        assertEquals(-1, KeyboardKeyRegistry.resolveVariantIndex(600f, 330f, anchor, slots))
    }
}
