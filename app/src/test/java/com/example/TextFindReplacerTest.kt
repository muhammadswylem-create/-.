package com.example

import com.example.ime.TextFindReplacer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFindReplacerTest {

    @Test
    fun replacesUserExampleWordCleanly() {
        val source = "يكتب علامات الترقيم في مواضيعها الصحيحة تلقائيا"
        assertEquals(1, TextFindReplacer.countMatches(source, "مواضيعها"))

        val result = TextFindReplacer.replace(source, "مواضيعها", "موضعها")
        assertEquals("يكتب علامات الترقيم في موضعها الصحيحة تلقائيا", result.updatedText)
        assertEquals(1, result.replacements)
        assertTrue(result.usedWholeWord)
    }

    @Test
    fun wholeWordPriorityProtectsLongerArabicWords() {
        val source = "في البيت فيه خير كبير"
        assertEquals(1, TextFindReplacer.countMatches(source, "في"))

        val result = TextFindReplacer.replace(source, "في", "داخل")
        assertEquals("داخل البيت فيه خير كبير", result.updatedText)
        assertEquals(1, result.replacements)
        assertTrue(result.usedWholeWord)
    }

    @Test
    fun fallsBackToLiteralSubstringForAttachedProclitics() {
        val source = "النص بمواضيعها الصحيحة"
        assertEquals(1, TextFindReplacer.countMatches(source, "مواضيعها"))

        val result = TextFindReplacer.replace(source, "مواضيعها", "موضعها")
        assertEquals("النص بموضعها الصحيحة", result.updatedText)
        assertEquals(1, result.replacements)
        assertFalse(result.usedWholeWord)
    }

    @Test
    fun handlesMissingAndBlankTargetsSafely() {
        val source = "رسالة طويلة جدا"
        assertEquals(0, TextFindReplacer.countMatches(source, "غيرموجود"))
        assertEquals(0, TextFindReplacer.countMatches(source, "   "))

        val notFound = TextFindReplacer.replace(source, "غيرموجود", "بديل")
        assertEquals(source, notFound.updatedText)
        assertEquals(0, notFound.replacements)
    }

    @Test
    fun wholeWordMatchesAdjacentToArabicPunctuation() {
        val source = "في المدرسة، فيه خير. شو في؟"
        val res = TextFindReplacer.replace(source, "في", "داخل")
        assertEquals("داخل المدرسة، فيه خير. شو داخل؟", res.updatedText)
        assertEquals(2, res.replacements)
        assertTrue(res.usedWholeWord)
    }

    @Test
    fun findOccurrencesReturnsOrderedMatchesWithArabicOrdinalsAndContext() {
        val source = "الكتاب تحت الطاولة والقلم تحت الكرسي والدفتر تحت المكتب"
        val found = TextFindReplacer.findOccurrences(source, "تحت")

        assertEquals(3, found.size)
        assertEquals(1, found[0].order)
        assertEquals("الموضع الأول", found[0].ordinalLabelAr)
        assertTrue(found[0].contextSnippet.contains("الكتاب تحت الطاولة"))

        assertEquals(2, found[1].order)
        assertEquals("الموضع الثاني", found[1].ordinalLabelAr)
        assertTrue(found[1].contextSnippet.contains("تحت الكرسي"))

        assertEquals(3, found[2].order)
        assertEquals("الموضع الثالث", found[2].ordinalLabelAr)
        assertTrue(found[2].contextSnippet.contains("تحت المكتب"))
    }

    @Test
    fun replaceSelectedReplacesOnlyChosenOccurrence() {
        val source = "المفتاح تحت الطاولة والشنطة تحت الكرسي والورقة تحت الكتاب"
        val found = TextFindReplacer.findOccurrences(source, "تحت")

        val res = TextFindReplacer.replaceSelected(source, found, setOf(2), "فوق")
        assertEquals("المفتاح تحت الطاولة والشنطة فوق الكرسي والورقة تحت الكتاب", res.updatedText)
        assertEquals(1, res.replacements)
        assertTrue(res.usedWholeWord)
    }

    @Test
    fun replaceSelectedHandlesMultipleNonAdjacentOccurrencesWithDifferentLength() {
        val source = "هنا تحت واحد، وهناك تحت اثنين، ثم تحت ثلاثة، وآخر تحت أربعة، وخامس تحت خمسة"
        val found = TextFindReplacer.findOccurrences(source, "تحت")
        assertEquals(5, found.size)

        val res = TextFindReplacer.replaceSelected(source, found, setOf(1, 4), "أعلى منه")
        assertEquals(
            "هنا أعلى منه واحد، وهناك تحت اثنين، ثم تحت ثلاثة، وآخر أعلى منه أربعة، وخامس تحت خمسة",
            res.updatedText
        )
        assertEquals(2, res.replacements)
    }

    @Test
    fun replaceSelectedWithEmptySelectionChangesNothing() {
        val source = "الأول تحت والثاني تحت"
        val found = TextFindReplacer.findOccurrences(source, "تحت")
        val res = TextFindReplacer.replaceSelected(source, found, emptySet(), "فوق")
        assertEquals(source, res.updatedText)
        assertEquals(0, res.replacements)
    }

    @Test
    fun ordinalLabelCoversFirstTenAndBeyond() {
        assertEquals("الموضع الأول", TextFindReplacer.ordinalLabelAr(1))
        assertEquals("الموضع الرابع", TextFindReplacer.ordinalLabelAr(4))
        assertEquals("الموضع الخامس", TextFindReplacer.ordinalLabelAr(5))
        assertEquals("الموضع العاشر", TextFindReplacer.ordinalLabelAr(10))
        assertEquals("الموضع رقم 11", TextFindReplacer.ordinalLabelAr(11))
    }

    @Test
    fun findOccurrencesWholeWordIgnoresExtendedWordForms() {
        val source = "العلبة تحت الصندوق وتحتها ورقة صغيرة تحت المكتب"
        val found = TextFindReplacer.findOccurrences(source, "تحت")
        assertEquals(2, found.size)
        val res = TextFindReplacer.replaceSelected(source, found, setOf(2), "فوق")
        assertEquals("العلبة تحت الصندوق وتحتها ورقة صغيرة فوق المكتب", res.updatedText)
    }

    @Test
    fun supportsPunctuationAndEmojisForFindDeleteAndReplace() {
        // Delete specific punctuation mark occurrence
        val punctSource = "كيف حالك؟ شو أخبارك؟ تمام؟"
        val qMarks = TextFindReplacer.findOccurrences(punctSource, "؟")
        assertEquals(3, qMarks.size)
        val removedFirst = TextFindReplacer.replaceSelected(punctSource, qMarks, setOf(1), "")
        assertEquals("كيف حالك شو أخبارك؟ تمام؟", removedFirst.updatedText)
        val replacedLast = TextFindReplacer.replaceSelected(punctSource, qMarks, setOf(3), "!")
        assertEquals("كيف حالك؟ شو أخبارك؟ تمام!", replacedLast.updatedText)

        // Find and replace emoji including heart variation selector tolerance
        val emojiSource = "يسعد صباحك ❤️ يومك حلو 😂 جدا ❤️"
        assertEquals(2, TextFindReplacer.countMatches(emojiSource, "❤️"))
        assertEquals(2, TextFindReplacer.countMatches(emojiSource, "❤"))
        val laughFound = TextFindReplacer.findOccurrences(emojiSource, "😂")
        assertEquals(1, laughFound.size)
        val swapped = TextFindReplacer.replace(emojiSource, "😂", "😊")
        assertEquals("يسعد صباحك ❤️ يومك حلو 😊 جدا ❤️", swapped.updatedText)

        // Delete all occurrences of an emoji cleanly
        val deletedHearts = TextFindReplacer.replace(emojiSource, "❤️", "")
        assertEquals("يسعد صباحك  يومك حلو 😂 جدا ", deletedHearts.updatedText)
    }
}


