package com.example

import com.example.engine.ArabicPunctuationEngine
import com.example.engine.ArabicTextRefiner
import com.example.engine.SpokenEmojiEngine
import com.example.ime.computeBackwardWordDeleteLength
import com.example.ime.removeLastGraphemeOrCodePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenEmojiEngineTest {

    @Test
    fun unifiedTriggerPasswordReplacesPrecedingPunctuationAndRespectsToggle() {
        val exactUserExample = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا يا صاحبي. كيف حالك ما هي اخر اخبارك اليوم؟ حط لي. علامة التعجب.",
            addPunctuation = false,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = false
        ).refined
        assertEquals("مرحبا يا صاحبي. كيف حالك ما هي اخر اخبارك اليوم!", exactUserExample)

        val commaAndQuestion = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا حط لي فاصلة كيف حالك حطلي علامة استفهام",
            addPunctuation = false,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = false
        ).refined
        assertEquals("مرحبا، كيف حالك؟", commaAndQuestion)

        // When spoken punctuation is explicitly OFF, leave spoken words untouched
        val disabled = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا حط لي فاصلة كيف حالك حط لي علامة استفهام",
            addPunctuation = false,
            applySpokenPunctuationCommands = false,
            applySpokenEmojiCommands = false
        ).refined
        assertEquals("مرحبا حط لي فاصلة كيف حالك حط لي علامة استفهام", disabled)
    }

    @Test
    fun noPunctuationOrEmojiEverFiresWithoutUnifiedPassword() {
        // Without «حط لي», NONE of these punctuation commands (including سطر جديد / فقرة جديدة) may fire!
        val plainPunct = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "هذه نقطة مهمة وهناك فاصلة وعلامة استفهام وعلامة تعجب سطر جديد فقرة جديدة",
            addPunctuation = false,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = true
        ).refined
        assertEquals("هذه نقطة مهمة وهناك فاصلة وعلامة استفهام وعلامة تعجب سطر جديد فقرة جديدة", plainPunct)

        // Old triggers like «علامة ترقيم» or «رمز تعبيري» must NOT trigger either!
        val oldTriggers = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا علامة ترقيم فاصلة كيفك رمز تعبيري قلب أحمر",
            addPunctuation = false,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = true
        ).refined
        assertEquals("مرحبا علامة ترقيم فاصلة كيفك رمز تعبيري قلب أحمر", oldTriggers)

        // Multi-word emoji phrases WITHOUT «حط لي» must NEVER convert either!
        assertEquals("يسعد صباحك قلب أحمر", SpokenEmojiEngine.applySpokenEmojiCommands("يسعد صباحك قلب أحمر"))
        assertEquals("تمام يا معلم وجه مبتسم", SpokenEmojiEngine.applySpokenEmojiCommands("تمام يا معلم وجه مبتسم"))
        assertEquals("والله ضحك مع دموع", SpokenEmojiEngine.applySpokenEmojiCommands("والله ضحك مع دموع"))
        assertEquals("ممتاز علامة صح", SpokenEmojiEngine.applySpokenEmojiCommands("ممتاز علامة صح"))
        assertEquals("مضبوط ميه بالميه", SpokenEmojiEngine.applySpokenEmojiCommands("مضبوط ميه بالميه"))
        assertEquals("اشتريت باذنجان وتفاح", SpokenEmojiEngine.applySpokenEmojiCommands("اشتريت باذنجان وتفاح"))
        assertEquals("فواكه", SpokenEmojiEngine.applySpokenEmojiCommands("فواكه"))
        assertFalse(SpokenEmojiEngine.processDictation("ضحك").shouldOpenPicker)
        assertFalse(SpokenEmojiEngine.processDictation("رمز تعبيري ضحك").shouldOpenPicker)
    }

    @Test
    fun unifiedPasswordInsertsExactEmojisWithSttPunctuationTolerance() {
        assertEquals("❤️", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي قلب. احمر"))
        assertEquals("❤️", SpokenEmojiEngine.applySpokenEmojiCommands("حطلي قلب أحمر"))
        assertEquals("🤍", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي قلب أبيض"))
        assertEquals("🤍", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي قلب ابيض"))
        assertEquals("🍆", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي باذنجان"))
        assertEquals("🍎", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي تفاح"))
        assertEquals("🔥", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي نار"))
        assertEquals("👍", SpokenEmojiEngine.applySpokenEmojiCommands("حط لي لايك"))
        assertEquals("يسعد صباحك ❤️", SpokenEmojiEngine.applySpokenEmojiCommands("يسعد صباحك حط لي قلب أحمر"))
        assertEquals("تمام يا معلم 😊", SpokenEmojiEngine.applySpokenEmojiCommands("تمام يا معلم حط لي وجه مبتسم"))
        assertEquals("والله 😂", SpokenEmojiEngine.applySpokenEmojiCommands("والله حط لي ضحك مع دموع"))
        assertEquals("ممتاز ✅", SpokenEmojiEngine.applySpokenEmojiCommands("ممتاز حط لي علامة صح"))
        assertEquals("مضبوط 💯", SpokenEmojiEngine.applySpokenEmojiCommands("مضبوط حط لي ميه بالميه"))
    }

    @Test
    fun unifiedPasswordCategoryTitlesOpenDropdownPickerWithoutPrintingCommand() {
        val categoryTriggers = listOf(
            "حط لي ضحك",
            "حطلي حركات اليد",
            "حط لي خضروات",
            "حط لي. فواكه.",
            "حط لي طعام",
            "حط لي حيوانات",
            "حط لي قلوب"
        )
        categoryTriggers.forEach { phrase ->
            val res = SpokenEmojiEngine.processDictation(phrase)
            assertTrue("Expected picker to open for '$phrase'", res.shouldOpenPicker)
            assertTrue("Expected command text removed for '$phrase', got '${res.text}'", res.text.isBlank())
            assertTrue("Expected non-empty picker entries for '$phrase'", res.pickerEntries.isNotEmpty())
        }

        // Combined utterance: regular speech stays, picker opens, trigger phrase is stripped
        val mixed = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "صباح الخير حط لي ضحك",
            addPunctuation = false,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = true
        )
        assertEquals("صباح الخير", mixed.refined)
        assertTrue(mixed.emojiPickerEntries.isNotEmpty())
        assertFalse(mixed.emojiPickerTitle.isNullOrBlank())

        // Picker-only utterance still passes entries through ArabicTextRefiner
        val onlyPicker = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "حط لي فواكه",
            addPunctuation = true,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = true
        )
        assertEquals("", onlyPicker.refined)
        assertTrue(onlyPicker.emojiPickerEntries.isNotEmpty())
        assertFalse(onlyPicker.emojiPickerTitle.isNullOrBlank())
    }

    @Test
    fun dictationCombinesSpokenPunctuationAndEmojiWithSinglePasswordWithoutTrailingPeriod() {
        val result = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "صباح الخير حط لي فاصلة كيفك اليوم حط لي علامة استفهام حط لي قلب أحمر",
            addPunctuation = true,
            applySpokenPunctuationCommands = true,
            applySpokenEmojiCommands = true
        ).refined

        assertTrue("Expected comma & question mark & heart: $result", result.contains("،") && result.contains("؟") && result.contains("❤️"))
        assertFalse("Should not append ugly period right after emoji: $result", result.endsWith("❤️."))
        assertTrue(SpokenEmojiEngine.endsWithEmoji("صباح الخير ❤️"))
    }

    @Test
    fun spokenPunctuationWorksInAllFourCombinationsAndSurvivesAutoPunctuation() {
        // 1. Auto OFF + Spoken ON
        val offOn = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا حط لي نقطة كيف حالك حط لي علامة استفهام",
            addPunctuation = false,
            applySpokenPunctuationCommands = true
        ).refined
        assertEquals("مرحبا. كيف حالك؟", offOn)

        // 2. Auto ON + Spoken ON: explicit spoken period after greeting MUST remain '.' (not become '،')!
        val onOn = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا حط لي نقطة اليوم عندي اجتماع مهم",
            addPunctuation = true,
            applySpokenPunctuationCommands = true
        ).refined
        assertTrue("Explicit spoken period must survive auto-punctuation: $onOn", onOn.contains("مرحبا."))

        // 3. Auto ON + Spoken ON: explicit "حط لي سطر جديد" stays a real newline!
        val onOnNewline = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا حط لي سطر جديد كيف حالك",
            addPunctuation = true,
            applySpokenPunctuationCommands = true
        ).refined
        assertTrue("Expected real newline to be preserved: $onOnNewline", onOnNewline.contains("\n"))

        // 4. Auto ON + Spoken OFF: spoken command stays literal, auto-punctuation still runs
        val onOff = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "مرحبا حط لي فاصلة اليوم عندي اجتماع",
            addPunctuation = true,
            applySpokenPunctuationCommands = false
        ).refined
        assertTrue("When spoken commands are OFF, command phrase should remain literal: $onOff", onOff.contains("فاصلة"))
    }

    @Test
    fun backwardWordDeleteAndGraphemeBackspaceHandleEmojisSafely() {
        assertEquals(0, computeBackwardWordDeleteLength(""))
        assertEquals(1, computeBackwardWordDeleteLength("أ"))
        assertEquals(3, computeBackwardWordDeleteLength("   "))
        assertEquals(5, computeBackwardWordDeleteLength("مرحبا"))
        assertEquals(6, computeBackwardWordDeleteLength("مرحبا "))
        assertEquals(4, computeBackwardWordDeleteLength("كيف حالك"))
        assertEquals(5, computeBackwardWordDeleteLength("كيف حالك "))
        assertEquals(1, computeBackwardWordDeleteLength("سطر\n"))
        assertEquals(2, computeBackwardWordDeleteLength("hello\r\n"))
        assertEquals(3, computeBackwardWordDeleteLength("سطر\n   "))
        assertEquals(4, computeBackwardWordDeleteLength("سطر\nكلمة"))
        assertEquals(2, computeBackwardWordDeleteLength("مرحبا 😂"))
        assertEquals(3, computeBackwardWordDeleteLength("مرحبا 😂 "))

        // Grapheme/code-point safe deletion inside Edit Text & emoji search
        assertEquals("", removeLastGraphemeOrCodePoint(""))
        assertEquals("مرحبا ", removeLastGraphemeOrCodePoint("مرحبا 😂"))
        assertEquals("حب ", removeLastGraphemeOrCodePoint("حب ❤️"))
        assertEquals("علم ", removeLastGraphemeOrCodePoint("علم 🇵🇸"))
        assertEquals("مرحب", removeLastGraphemeOrCodePoint("مرحبا"))
    }

    @Test
    fun guidesAreRichAndPopulated() {
        assertTrue(ArabicPunctuationEngine.spokenCommandGuide.size >= 16)
        assertTrue(ArabicPunctuationEngine.spokenCommandGuide.all { it.sayPhrase.startsWith("حط لي") })
        assertTrue(SpokenEmojiEngine.categories.size >= 10)
        assertTrue(SpokenEmojiEngine.allEntries.size >= 200)
    }
}
