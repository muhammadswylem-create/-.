package com.example

import com.example.data.TaaMarbutaStore
import com.example.ime.FieldReadMode
import com.example.ime.FieldTextSnapshotResolver
import com.example.ime.ReplaceWordsExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplaceWordsExtractorTest {

    @Test
    fun extractsOnlyWordsEndingInHaaOrTaaMarbutaWithExactOffsets() {
        val text = "المدرسه بعيدة اليوم وعليه الذهاب للجامعة"
        val dict = setOf("مدرسة", "جامعة")
        val items = ReplaceWordsExtractor.extract(text, dict)

        assertEquals(4, items.size)
        assertEquals("المدرسه", items[0].currentWord)
        assertEquals("المدرسة", items[0].toggledWord)
        assertTrue(items[0].isInDictionary)
        assertEquals("مدرسة", items[0].matchedDictionaryKey)

        assertEquals("بعيدة", items[1].currentWord)
        assertEquals("بعيده", items[1].toggledWord)
        assertFalse(items[1].isInDictionary)
        assertNull(items[1].matchedDictionaryKey)

        assertEquals("وعليه", items[2].currentWord)
        assertFalse(items[2].isInDictionary)

        assertEquals("للجامعة", items[3].currentWord)
        assertTrue(items[3].isInDictionary)
        assertEquals("جامعة", items[3].matchedDictionaryKey)

        for (item in items) {
            assertEquals(item.currentWord, text.substring(item.startIndex, item.endIndex))
        }
    }

    @Test
    fun canonicalDictionaryKeyStripsDefiniteArticleAndNormalizesTaa() {
        assertEquals("مدرسة", TaaMarbutaStore.canonicalDictionaryKey("المدرسه"))
        assertEquals("سيارة", TaaMarbutaStore.canonicalDictionaryKey("بالسياره"))
        assertEquals("مدينة", TaaMarbutaStore.canonicalDictionaryKey("والمدينه"))
        assertEquals("حارة", TaaMarbutaStore.canonicalDictionaryKey("هالحاره"))
        assertEquals("مشكلة", TaaMarbutaStore.canonicalDictionaryKey("عالمشكله"))
        assertEquals("بقلاوة", TaaMarbutaStore.canonicalDictionaryKey("وبالبقلاوه"))
        assertEquals("حمارة", TaaMarbutaStore.canonicalDictionaryKey("وهالحماره"))
        assertEquals("حارة", TaaMarbutaStore.canonicalDictionaryKey("بهالحاره"))
        assertEquals("فكرة", TaaMarbutaStore.canonicalDictionaryKey("فكره"))
        assertEquals("علامة", TaaMarbutaStore.canonicalDictionaryKey("علامة"))
        assertEquals("هالة", TaaMarbutaStore.canonicalDictionaryKey("هالة"))
    }

    @Test
    fun findMatchingKeyResolvesColloquialAndCompoundPrefixes() {
        val dict = setOf("حارة", "بقلاوة", "مشكلة")
        assertEquals("حارة", TaaMarbutaStore.findMatchingKey("هالحاره", dict))
        assertEquals("حارة", TaaMarbutaStore.findMatchingKey("عالحاره", dict))
        assertEquals("حارة", TaaMarbutaStore.findMatchingKey("هلحاره", dict))
        assertEquals("حارة", TaaMarbutaStore.findMatchingKey("علحاره", dict))
        assertEquals("حارة", TaaMarbutaStore.findMatchingKey("وبهالحاره", dict))
        assertEquals("بقلاوة", TaaMarbutaStore.findMatchingKey("وهالبقلاوه", dict))
        assertEquals("مشكلة", TaaMarbutaStore.findMatchingKey("وعالمشكله", dict))
        assertEquals("مشكلة", TaaMarbutaStore.findMatchingKey("لهالمشكله", dict))
        assertEquals("حارة", TaaMarbutaStore.findMatchingKey("عحاره", dict))
        assertNull(TaaMarbutaStore.findMatchingKey("هبه", dict))
    }

    @Test
    fun snapshotResolverPrefersExtractedThenSurroundingThenNull() {
        val extracted = FieldTextSnapshotResolver.resolveFromDirectReads(
            extractedText = "شو المشكلة",
            extractedSelStart = 10,
            extractedSelEnd = 10,
            beforeCursor = "قديم",
            afterCursor = ""
        )
        assertNotNull(extracted)
        assertEquals(FieldReadMode.EXTRACTED, extracted?.mode)
        assertEquals("شو المشكلة", extracted?.text)

        val surrounding = FieldTextSnapshotResolver.resolveFromDirectReads(
            extractedText = "",
            extractedSelStart = -1,
            extractedSelEnd = -1,
            beforeCursor = "مرحبا ",
            afterCursor = "عليه"
        )
        assertNotNull(surrounding)
        assertEquals(FieldReadMode.SURROUNDING, surrounding?.mode)
        assertEquals("مرحبا عليه", surrounding?.text)
        assertEquals(6, surrounding?.beforeLen)
        assertEquals(4, surrounding?.afterLen)

        val missing = FieldTextSnapshotResolver.resolveFromDirectReads(
            extractedText = null,
            extractedSelStart = -1,
            extractedSelEnd = -1,
            beforeCursor = "",
            afterCursor = ""
        )
        assertNull(missing)
    }

    @Test
    fun snapshotTogglesExactOccurrenceAndMarksSessionCacheReadOnly() {
        val snap = FieldTextSnapshotResolver.fromSelectAll("المدرسة حلوة وعليه")
        assertTrue(snap.canReplaceInField)
        val items = ReplaceWordsExtractor.extract(snap.text, setOf("مدرسة"))
        val toggled = snap.withToggledItem(items[2])
        assertNotNull(toggled)
        assertEquals("المدرسة حلوة وعليه", snap.text)
        assertEquals("المدرسة حلوة وعلية", toggled?.text)

        val cacheSnap = FieldTextSnapshotResolver.fromSessionCache("المدرسة")
        assertFalse(cacheSnap.canReplaceInField)
    }

    @Test
    fun extractsAndTogglesWordsAdjacentToArabicAndLatinPunctuation() {
        val text = "المدرسه، والسيارة. حلوه؟ فكره؛ (جامعه) «قصه»!"
        val dict = setOf("مدرسة", "سيارة", "حلوة", "فكرة", "جامعة")
        val items = ReplaceWordsExtractor.extract(text, dict)

        assertEquals(
            listOf("المدرسه", "والسيارة", "حلوه", "فكره", "جامعه", "قصه"),
            items.map { it.currentWord }
        )
        assertTrue(items[0].isInDictionary)
        assertEquals("مدرسة", items[0].matchedDictionaryKey)

        // Ensure toggling preserves trailing punctuation (، . ؟ ؛ ) ») exactly
        val snap = FieldTextSnapshotResolver.fromSelectAll(text)
        val afterComma = snap.withToggledItem(items[0])
        assertEquals("المدرسة، والسيارة. حلوه؟ فكره؛ (جامعه) «قصه»!", afterComma?.text)

        val afterQuestion = afterComma?.withToggledItem(items[2])
        assertEquals("المدرسة، والسيارة. حلوة؟ فكره؛ (جامعه) «قصه»!", afterQuestion?.text)

        val afterSemicolon = afterQuestion?.withToggledItem(items[3])
        assertEquals("المدرسة، والسيارة. حلوة؟ فكرة؛ (جامعه) «قصه»!", afterSemicolon?.text)
    }
}
