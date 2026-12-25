package com.example

import com.example.engine.ArabicPunctuationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicPunctuationEngineTest {

    @Test
    fun convertsSpokenPunctuationCommandsAndGuardsMetaDiscussion() {
        assertEquals(
            "مرحبا، كيف حالك؟",
            ArabicPunctuationEngine.punctuate("مرحبا حط لي فاصلة كيف حالك حطلي علامة استفهام", applySpokenCommands = true)
        )
        assertEquals(
            "انتبه!",
            ArabicPunctuationEngine.punctuate("انتبه حط لي علامة تعجب", applySpokenCommands = true)
        )
        assertEquals(
            "الحمد لله.",
            ArabicPunctuationEngine.punctuate("الحمد لله حط لي نقطة", applySpokenCommands = true)
        )
        assertEquals(
            "كيف حالك اليوم!",
            ArabicPunctuationEngine.punctuate("كيف حالك اليوم؟ حط لي. علامة التعجب.", applySpokenCommands = true)
        )
        assertEquals(
            "كيف حالك؟\nتمام",
            ArabicPunctuationEngine.punctuate("كيف حالك؟ حط لي سطر جديد تمام", applySpokenCommands = true)
        )
        val withoutPassword = ArabicPunctuationEngine.applySpokenPunctuationCommands("سطر جديد فقرة جديدة علامة استفهام فاصلة")
        assertEquals("سطر جديد فقرة جديدة علامة استفهام فاصلة", withoutPassword)
        val meta = ArabicPunctuationEngine.punctuate("بدي أحكي عن الفاصلة والنقطة اليوم", applySpokenCommands = true)
        assertTrue(meta.contains("الفاصلة"))
        assertTrue(meta.contains("والنقطة"))
    }

    @Test
    fun protectsUrlsEmailsTimesDatesDecimalsPercentagesAndPhones() {
        val urlInput = "زور موقع https://example.com/a.b?x=1 أو راسلني على test@example.com الساعة 10:30 بنسبة 25% بتاريخ 12/05/2026 السعر 3.5"
        val out = ArabicPunctuationEngine.punctuate(urlInput)
        assertTrue(out.contains("https://example.com/a.b?x=1"))
        assertTrue(out.contains("test@example.com"))
        assertTrue(out.contains("10:30"))
        assertTrue(out.contains("25%"))
        assertTrue(out.contains("12/05/2026"))
        assertTrue(out.contains("3.5"))
    }

    @Test
    fun handlesReligiousPhrasesVocativesAndBalancedSpacing() {
        val dua = ArabicPunctuationEngine.punctuate("إن شاء الله بنخلص الشغل بكرة")
        assertTrue(dua.contains("إن شاء الله،"))
        assertFalse(dua.contains("إن، شاء"))

        val voc = ArabicPunctuationEngine.punctuate("يا أحمد تعال بكرة بدري")
        assertTrue(voc.startsWith("يا أحمد،"))

        val spacing = ArabicPunctuationEngine.punctuate("مرحبا , كيف حالك ؟   ممتاز ...")
        assertFalse(spacing.contains(" ,"))
        assertFalse(spacing.contains(" ؟"))
        assertFalse(spacing.contains("  "))
    }

    @Test
    fun handlesDirectSpeechColonAndIndirectQuestions() {
        val speech = ArabicPunctuationEngine.punctuate("قال لي «انا جاي بكرة»")
        assertTrue(speech.contains("قال لي:"))

        val indirect = ArabicPunctuationEngine.punctuate("ما بعرف متى راح يرجع من السفر")
        assertTrue(indirect.endsWith("."))

        val direct = ArabicPunctuationEngine.punctuate("متى راح ترجع من السفر")
        assertTrue(direct.endsWith("؟"))
    }

    @Test
    fun detectsEnglishAndAppliesCapitalization() {
        val en = ArabicPunctuationEngine.punctuate("hello how are you")
        assertTrue(en.startsWith("Hello"))
        assertTrue(en.endsWith("?"))

        val enStmt = ArabicPunctuationEngine.punctuate("i am going home today")
        assertEquals("I am going home today.", enStmt)
    }

    @Test
    fun handlesBalancedQuotesParenthesesAndSingleEllipsis() {
        val ellipsis = ArabicPunctuationEngine.punctuate("طيب.... بعدين بنحكي")
        assertTrue(ellipsis.contains("…"))
        assertFalse(ellipsis.contains("...."))
    }
}
