package com.example

import com.example.engine.ArabicTextRefiner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicTextRefinerTest {

    @Test
    fun convertsOnlyAllowListedWordsWithAndWithoutDefiniteArticle() {
        val allowList = setOf("مدرسة", "سيارة", "مشكلة", "مسكرة", "قهوة", "زاكية")
        val result = ArabicTextRefiner.refine(
            rawInput = "شو المشكله يا زلمه السياره مسكره بس القهوه زاكيه عليه",
            allowedTaaMarbutaWords = allowList
        )
        assertTrue(result.refined.contains("المشكلة"))
        assertTrue(result.refined.contains("السيارة"))
        assertTrue(result.refined.contains("مسكرة"))
        assertTrue(result.refined.contains("القهوة"))
        assertTrue(result.refined.contains("زاكية"))
        assertTrue(result.refined.contains("زلمه"))
        assertTrue(result.refined.contains("عليه"))
        assertTrue(result.refined.endsWith("؟"))
    }

    @Test
    fun neverConvertsWordsMissingFromAllowList() {
        val allowList = setOf("مدرسة")
        val result = ArabicTextRefiner.refine(
            rawInput = "المدرسه بعيده والمروحه معطله وبطيخه حلوه",
            allowedTaaMarbutaWords = allowList,
            addPunctuation = false
        )
        assertEquals("المدرسة بعيده والمروحه معطله وبطيخه حلوه", result.refined)
        assertEquals(1, result.taaMarbutaFixes)
    }

    @Test
    fun handlesArabicProcliticsForAllowListedWords() {
        val allowList = setOf("مدرسة", "فكرة", "مدينة")
        val result = ArabicTextRefiner.refine(
            rawInput = "بالمدرسه والفكره والمدينه وكتابه",
            allowedTaaMarbutaWords = allowList,
            addPunctuation = false
        )
        assertEquals("بالمدرسة والفكرة والمدينة وكتابه", result.refined)
        assertEquals(3, result.taaMarbutaFixes)
    }

    @Test
    fun detectsGreetingPrefixedAndTagQuestionsAccurately() {
        val greetingQ = ArabicTextRefiner.refine("مرحبا كيف حالك اليوم", allowedTaaMarbutaWords = emptySet())
        assertEquals("مرحبا، كيف حالك اليوم؟", greetingQ.refined)

        val tagQ = ArabicTextRefiner.refine("الحل سهل مش هيك", allowedTaaMarbutaWords = emptySet())
        assertEquals("الحل سهل، مش هيك؟", tagQ.refined)

        val declarative = ArabicTextRefiner.refine("ما بعرف وين راح امبارح", allowedTaaMarbutaWords = emptySet())
        assertTrue(declarative.refined.endsWith("."))

        val singleQ = ArabicTextRefiner.refine("عنجد", allowedTaaMarbutaWords = emptySet())
        assertEquals("عنجد؟", singleQ.refined)
    }

    @Test
    fun convertsSpokenTechAndBrandNamesToEnglish() {
        val res = ArabicTextRefiner.refine(
            rawInput = "عندي جوال سامسونج جلاكسي وبفتح جوجل والواتساب وتوك باك",
            allowedTaaMarbutaWords = emptySet(),
            addPunctuation = false
        )
        assertTrue(res.refined.contains("Samsung"))
        assertTrue(res.refined.contains("Galaxy"))
        assertTrue(res.refined.contains("Google"))
        assertTrue(res.refined.contains("WhatsApp"))
        assertTrue(res.refined.contains("TalkBack"))

        val off = ArabicTextRefiner.refine(
            rawInput = "جوجل وسامسونج",
            allowedTaaMarbutaWords = emptySet(),
            addPunctuation = false,
            convertEnglishBrands = false
        )
        assertEquals("جوجل وسامسونج", off.refined)
    }

    @Test
    fun addsNaturalPunctuationWithoutRepeatingOrBreakingShortPhrases() {
        val allowList = setOf("مدرسة", "فكرة", "حلوة")
        val question = ArabicTextRefiner.refine(
            rawInput = "وين رايح بكره على المدرسه",
            allowedTaaMarbutaWords = allowList
        )
        assertEquals("وين رايح بكره على المدرسة؟", question.refined)

        val connector = ArabicTextRefiner.refine(
            rawInput = "الفكره حلوه بس الوقت ضيق كثير",
            allowedTaaMarbutaWords = allowList
        )
        assertTrue(connector.refined.contains("الفكرة"))
        assertTrue(connector.refined.contains("حلوة، بس"))
        assertTrue(connector.refined.endsWith("."))

        val duplicate = ArabicTextRefiner.refine(
            rawInput = "اليوم الجو حلو،، بس الهواء بارد..؟؟",
            allowedTaaMarbutaWords = allowList
        )
        assertFalse(duplicate.refined.contains("،،"))
        assertFalse(duplicate.refined.contains(".."))
        assertFalse(duplicate.refined.contains("؟؟"))
        assertFalse(duplicate.refined.contains(".؟"))
    }

    @Test
    fun doesNotPutCommaAfterEveryWord() {
        val result = ArabicTextRefiner.refine(
            rawInput = "انا رايح على السوق اليوم الصبح",
            allowedTaaMarbutaWords = emptySet()
        )
        assertEquals("انا رايح على السوق اليوم الصبح.", result.refined)
        assertFalse(result.refined.contains("،"))
    }

    @Test
    fun addsExclamationForPalestinianPraise() {
        val res = ArabicTextRefiner.refine(
            rawInput = "يا سلام الفكره كثير حلوه",
            allowedTaaMarbutaWords = setOf("فكرة", "حلوة")
        )
        assertTrue(res.refined.contains("الفكرة"))
        assertTrue(res.refined.contains("حلوة"))
        assertTrue(res.refined.endsWith("!"))
    }

    @Test
    fun convertsSpokenArabicNumbersAndIndicDigitsToEnglishDigits() {
        val single = ArabicTextRefiner.refine(
            rawInput = "بدي ثلاثه كيلو تفاح وعندي خمسه وعشرين دقيقة ورقم واحد",
            allowedTaaMarbutaWords = emptySet(),
            addPunctuation = false
        )
        assertEquals("بدي 3 كيلو تفاح وعندي 25 دقيقة ورقم 1", single.refined)

        val teenAndColloquial = ArabicTextRefiner.refine(
            rawInput = "ثلاثة عشر وسبعه وعشرة ومية و٠٥٩٩",
            allowedTaaMarbutaWords = emptySet(),
            addPunctuation = false
        )
        assertEquals("13 و7 و10 و100 و0599", teenAndColloquial.refined)

        val pronounSafe = ArabicTextRefiner.refine(
            rawInput = "واحد صاحبي اجا اليوم",
            allowedTaaMarbutaWords = emptySet(),
            addPunctuation = false
        )
        assertEquals("واحد صاحبي اجا اليوم", pronounSafe.refined)

        val disabled = ArabicTextRefiner.refine(
            rawInput = "ثلاثه",
            allowedTaaMarbutaWords = emptySet(),
            addPunctuation = false,
            convertSpokenNumbers = false
        )
        assertEquals("ثلاثه", disabled.refined)
    }

    @Test
    fun punctuateFullTextHandlesMultiSentenceParagraphWithoutMutatingWords() {
        val raw = "مرحبا انا خلصت الشغل اليوم بس الوقت ضيق كثير كيف حالك اليوم"
        val res = ArabicTextRefiner.punctuateFullText(raw)
        assertTrue(res.refined.contains("مرحبا،"))
        assertTrue(res.refined.contains("اليوم، بس"))
        assertTrue(res.refined.contains("كثير."))
        assertTrue(res.refined.endsWith("كيف حالك اليوم؟"))
        assertEquals(0, res.taaMarbutaFixes)

        // Words like "المدرسه" or "ثلاثه" must NOT be mutated by punctuation button
        val unchangedWords = ArabicTextRefiner.punctuateFullText("المدرسه بعيده بس عندي ثلاثه كتب")
        assertTrue(unchangedWords.refined.contains("المدرسه"))
        assertTrue(unchangedWords.refined.contains("ثلاثه"))
        assertTrue(unchangedWords.refined.contains("، بس"))
    }

    @Test
    fun refinesWordsFollowedByArabicPunctuation() {
        val allowList = setOf("مدرسة", "حلوة", "فكرة", "مشكلة")
        val res = ArabicTextRefiner.refine(
            rawInput = "المدرسه، حلوه. شو المشكله؟ عندي فكره؛ جوجل، وثلاثه.",
            allowedTaaMarbutaWords = allowList,
            addPunctuation = false
        )
        assertEquals("المدرسة، حلوة. شو المشكلة؟ عندي فكرة؛ Google، و3.", res.refined)
        assertEquals(4, res.taaMarbutaFixes)
    }

    @Test
    fun dictationInsertsPauseCommasAndSkipsPeriodOnIncompleteClause() {
        val paused = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "انا رحت على السوق جبت اغراض ورجعت",
            allowedTaaMarbutaWords = emptySet(),
            pauseAnchors = listOf("على السوق")
        )
        assertTrue(paused.refined.contains("على السوق، جبت"))
        assertTrue(paused.refined.endsWith("."))

        // Must NOT put a comma right after a dangling word like "بدي"
        val danglingPause = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "انا بدي اروح على الشغل",
            allowedTaaMarbutaWords = emptySet(),
            pauseAnchors = listOf("انا بدي")
        )
        assertFalse(danglingPause.refined.contains("بدي،"))

        // Must NOT put a period when the mic stops mid-thought
        val cutOff = ArabicTextRefiner.refineDictationUtterance(
            rawInput = "انا طالع من البيت عشان",
            allowedTaaMarbutaWords = emptySet()
        )
        assertFalse(cutOff.refined.endsWith("."))
        assertTrue(ArabicTextRefiner.isIncompleteClause("انا طالع من البيت عشان"))
        assertTrue(ArabicTextRefiner.isContinuationClause("بس الوقت ضيق"))
        assertTrue(ArabicTextRefiner.isContinuationClause("عشان هيك تأخرت"))
    }

    @Test
    fun smartFixRemovesAndConvertsStrayPeriodsInsidePalestinianIdeas() {
        val raw = "انا بدي. اروح على المدرسه. بس الوقت ضيق كثير. مش هيك"
        val res = ArabicTextRefiner.smartFixFullText(
            rawInput = raw,
            allowedTaaMarbutaWords = setOf("مدرسة")
        )
        assertFalse(res.refined.contains("بدي."))
        assertTrue(res.refined.contains("بدي اروح"))
        assertTrue(res.refined.contains("المدرسة، بس"))
        assertTrue(res.refined.contains("كثير، مش هيك؟"))

        val greetingAndTail = ArabicTextRefiner.smartFixFullText(
            rawInput = "مرحبا. وين رايح. بكرة",
            allowedTaaMarbutaWords = emptySet()
        )
        assertEquals("مرحبا، وين رايح بكرة؟", greetingAndTail.refined)
    }

    @Test
    fun distinguishesPalestinianInquiriesFromDeclarativeIdeas() {
        assertEquals(
            "بينفع تيجي بكرة؟",
            ArabicTextRefiner.refineDictationUtterance("بينفع تيجي بكرة", emptySet()).refined
        )
        assertEquals(
            "حبيت أستفسر عن السعر؟",
            ArabicTextRefiner.refineDictationUtterance("حبيت أستفسر عن السعر", emptySet()).refined
        )
        assertEquals(
            "وصلتك الرسالة؟",
            ArabicTextRefiner.refineDictationUtterance("وصلتك الرسالة", emptySet()).refined
        )
        assertEquals(
            "وصلت البيت وارتحت.",
            ArabicTextRefiner.refineDictationUtterance("وصلت البيت وارتحت", emptySet()).refined
        )
        assertEquals(
            "مش عارف وين راح صاحبي.",
            ArabicTextRefiner.refineDictationUtterance("مش عارف وين راح صاحبي", emptySet()).refined
        )
    }

    @Test
    fun colloquialPrefixesFixAllowListedWordsWithoutCorruptingUnlistedWords() {
        val allowList = setOf("حارة", "بقلاوة", "حمارة", "مشكلة")
        val input = "هالحاره عالحاره هللحاره هلحاره علحاره وهالحاره وعالحاره بهالحاره لهالحاره عهالحاره وبهالحاره وبالحاره وعحاره هحاره هالبقلاوه وبالبقلاوه هالمشكله وبالمشكله وعالمشكله وهلمشكله وعلمشكله هالحماره عالحماره وبالحماره وعالحماره هل مشكله"
        val res = ArabicTextRefiner.refine(
            rawInput = input,
            allowedTaaMarbutaWords = allowList,
            addPunctuation = false
        )
        assertEquals(
            "هالحارة عالحارة هللحاره هلحارة علحارة وهالحارة وعالحارة بهالحارة لهالحارة عهالحارة وبهالحارة وبالحارة وعحارة هحارة هالبقلاوة وبالبقلاوة هالمشكلة وبالمشكلة وعالمشكلة وهلمشكلة وعلمشكلة هالحمارة عالحمارة وبالحمارة وعالحمارة هل مشكلة",
            res.refined
        )

        // Verify non-matching words ending in ه remain completely untouched
        val safeCheck = ArabicTextRefiner.refine(
            rawInput = "بيته ووجهه وكتابه وهبه وعلمه وهالمه وكلمه وعالمه",
            allowedTaaMarbutaWords = allowList,
            addPunctuation = false
        )
        assertEquals("بيته ووجهه وكتابه وهبه وعلمه وهالمه وكلمه وعالمه", safeCheck.refined)
    }
}
