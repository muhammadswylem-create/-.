package com.example

import com.example.data.OpenRouterClient
import com.example.data.OpenRouterStore
import com.example.data.WritingStyleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenRouterClientTest {

    @Test
    fun writingStyleCatalogHasExactNineteenStylesAcrossFiveCategories() {
        assertEquals(5, WritingStyleCatalog.categories.size)
        assertEquals(19, WritingStyleCatalog.allStyles.size)
        val numbers = WritingStyleCatalog.allStyles.map { it.number }
        assertEquals((1..19).toList(), numbers)
        val ids = WritingStyleCatalog.allStyles.map { it.id }.toSet()
        assertEquals(19, ids.size)
    }

    @Test
    fun buildRequestJsonOmitsProviderWhenBlankAndLocksProviderWhenPresent() {
        val withoutProvider = OpenRouterClient.buildRequestJson(
            model = "Anthropic/Claude-3.5-Sonnet",
            provider = "   ",
            temperature = 0.7f,
            systemPrompt = "sys",
            userText = "مرحبا"
        )
        assertEquals("Anthropic/Claude-3.5-Sonnet", withoutProvider.getString("model"))
        assertFalse(withoutProvider.has("provider"))
        assertEquals(0.7, withoutProvider.getDouble("temperature"), 0.01)

        val withProvider = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o-mini",
            provider = "OpenAI",
            temperature = 5.0f, // must clamp to 2.0
            systemPrompt = "sys",
            userText = "مرحبا"
        )
        assertEquals(2.0, withProvider.getDouble("temperature"), 0.01)
        assertTrue(withProvider.has("provider"))
        val providerObj = withProvider.getJSONObject("provider")
        assertEquals("OpenAI", providerObj.getJSONArray("only").getString(0))
        assertFalse(providerObj.getBoolean("allow_fallbacks"))
    }

    @Test
    fun extractAssistantContentSupportsStringAndArrayParts() {
        val strJson = """{"choices":[{"message":{"content":"مرحبا يا صديقي."}}]}"""
        assertEquals("مرحبا يا صديقي.", OpenRouterClient.extractAssistantContent(strJson))

        val arrJson = """{"choices":[{"message":{"content":[{"type":"text","text":"أهلًا "},{"type":"text","text":"بك"}]}}]}"""
        assertEquals("أهلًا بك", OpenRouterClient.extractAssistantContent(arrJson))
    }

    @Test
    fun mapHttpErrorToArabicReturnsClearMessagesWithoutLeakingKeys() {
        val secretKey = "sk-or-v1-SUPERSECRETKEY123456"
        val authErr = OpenRouterClient.mapHttpErrorToArabic(401, "Invalid API key $secretKey")
        assertTrue(authErr.contains("المفتاح غير صحيح"))
        assertFalse(authErr.contains(secretKey))

        val creditErr = OpenRouterClient.mapHttpErrorToArabic(402, "Insufficient credits")
        assertTrue(creditErr.contains("رصيد"))

        val modelErr = OpenRouterClient.mapHttpErrorToArabic(404, "Model not found")
        assertTrue(modelErr.contains("النموذج غير موجود"))

        val providerErr = OpenRouterClient.mapHttpErrorToArabic(404, "No endpoints found for provider routing")
        assertTrue(providerErr.contains("المزود غير متاح"))

        val unavailableErr = OpenRouterClient.mapHttpErrorToArabic(503, "provider temporarily unavailable")
        assertTrue(unavailableErr.contains("المزود غير متاح"))
    }

    @Test
    fun authorPayloadOmitsMaxTokensForUnrestrictedCreativeWriting() {
        val userMessage = OpenRouterClient.buildAuthorUserMessage(
            outline = "فكرة مقال عن أهمية القراءة اليومية\n- تطوير التفكير\n- هدوء النفس",
            writingInstructions = "أسلوب أدبي إبداعي مشوق بالفصحى مع فقرات مترابطة"
        )
        assertTrue(userMessage.contains("تعليمات نظام الكتابة"))
        assertTrue(userMessage.contains("أسلوب أدبي إبداعي"))
        assertTrue(userMessage.contains("رؤوس الأقلام"))
        assertTrue(userMessage.contains("تطوير التفكير"))

        val payload = OpenRouterClient.buildRequestJson(
            model = "anthropic/claude-3.5-sonnet",
            provider = "Anthropic",
            temperature = 0.9f,
            systemPrompt = OpenRouterClient.buildAuthorSystemPrompt(),
            userText = userMessage,
            maxTokens = null
        )
        assertFalse(payload.has("max_tokens"))
        assertEquals("anthropic/claude-3.5-sonnet", payload.getString("model"))
        assertEquals(0.9, payload.getDouble("temperature"), 0.01)
        assertTrue(payload.getJSONObject("provider").getJSONArray("only").getString(0) == "Anthropic")
    }

    @Test
    fun authorUserMessageHandlesBlankInstructionsCleanly() {
        val userMessage = OpenRouterClient.buildAuthorUserMessage(
            outline = "قصة قصيرة عن الأمل",
            writingInstructions = "   "
        )
        assertFalse(userMessage.contains("تعليمات نظام الكتابة"))
        assertTrue(userMessage.contains("قصة قصيرة عن الأمل"))
        assertTrue(OpenRouterClient.buildAuthorSystemPrompt().contains("مؤلف"))
    }

    @Test
    fun authorWebSearchAddsOpenRouterServerToolAndSupportsLegacyPluginFallback() {
        val withTool = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o",
            provider = "",
            temperature = 0.8f,
            systemPrompt = OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = true),
            userText = "أحدث أخبار التكنولوجيا",
            maxTokens = null,
            enableWebSearch = true,
            useLegacyWebPlugin = false
        )
        assertFalse(withTool.has("max_tokens"))
        assertTrue(withTool.has("tools"))
        assertFalse(withTool.has("plugins"))
        assertEquals(
            "openrouter:web_search",
            withTool.getJSONArray("tools").getJSONObject(0).getString("type")
        )
        assertTrue(OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = true).contains("البحث في الإنترنت"))

        val withLegacyPlugin = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o",
            provider = "",
            temperature = 0.8f,
            systemPrompt = "sys",
            userText = "خبر حديث",
            maxTokens = null,
            enableWebSearch = true,
            useLegacyWebPlugin = true
        )
        assertFalse(withLegacyPlugin.has("tools"))
        assertTrue(withLegacyPlugin.has("plugins"))
        assertEquals("web", withLegacyPlugin.getJSONArray("plugins").getJSONObject(0).getString("id"))

        val withoutSearch = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o",
            provider = "",
            temperature = 0.8f,
            systemPrompt = OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = false),
            userText = "قصة خيالية",
            maxTokens = null,
            enableWebSearch = false
        )
        assertFalse(withoutSearch.has("tools"))
        assertFalse(withoutSearch.has("plugins"))
        assertFalse(OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = false).contains("البحث في الإنترنت"))

        assertTrue(OpenRouterClient.shouldFallbackToWebPlugin(400, "tools parameter not supported"))
        assertTrue(OpenRouterClient.shouldFallbackToWebPlugin(400, "invalid tool openrouter:web_search"))
        assertFalse(OpenRouterClient.shouldFallbackToWebPlugin(401, "invalid api key"))
    }

    @Test
    fun proofreadPromptEmpowersTypoAndDictationErrorCorrection() {
        val proofread = WritingStyleCatalog.findById("proofread")!!
        val prompt = WritingStyleCatalog.buildSystemPrompt(proofread)
        assertTrue(prompt.contains("المطبعية"))
        assertTrue(prompt.contains("الإملاء الصوتي"))
        assertTrue(prompt.contains("لا تتردد"))
        assertTrue(prompt.contains("متناسقة"))
    }

    @Test
    fun promptsAvoidPreachyLecturingAndRespectRequestedTone() {
        val authorPrompt = OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = true)
        assertTrue(authorPrompt.contains("دون وعظ"))
        assertTrue(authorPrompt.contains("دون تلطيف"))

        val boldStyle = WritingStyleCatalog.findById("bold")!!
        val boldPrompt = WritingStyleCatalog.buildSystemPrompt(boldStyle)
        assertTrue(boldPrompt.contains("لا تلطف النبرة"))
        assertTrue(boldPrompt.contains("دون وعظ"))

        val politeStyle = WritingStyleCatalog.findById("polite")!!
        val politePrompt = WritingStyleCatalog.buildSystemPrompt(politeStyle)
        assertFalse(politePrompt.contains("لا تلطف النبرة"))
        assertTrue(politePrompt.contains("دون وعظ"))
    }

    @Test
    fun unifiedTemperatureIsExactAcrossJsonFormattingAndModes() {
        assertEquals(0.0f, OpenRouterStore.clampTemperature(-0.5f), 0.0001f)
        assertEquals(2.0f, OpenRouterStore.clampTemperature(3.5f), 0.0001f)
        assertEquals(0.7f, OpenRouterStore.clampTemperature(Float.NaN), 0.0001f)
        assertEquals(0.65f, OpenRouterStore.clampTemperature(0.65f), 0.0001f)

        assertEquals("0.0", OpenRouterStore.formatTemperature(0.0f))
        assertEquals("0.7", OpenRouterStore.formatTemperature(0.7f))
        assertEquals("0.65", OpenRouterStore.formatTemperature(0.65f))
        assertEquals("1.2", OpenRouterStore.formatTemperature(1.2f))
        assertEquals("2.0", OpenRouterStore.formatTemperature(2.0f))

        val proofreadPayload = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o",
            provider = "",
            temperature = 0.7f,
            systemPrompt = WritingStyleCatalog.buildSystemPrompt(WritingStyleCatalog.findById("proofread")!!),
            userText = "تجربة"
        )
        assertTrue(proofreadPayload.toString().contains("\"temperature\":0.7"))
        assertFalse(proofreadPayload.toString().contains("0.699999"))

        val authorPrimaryPayload = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o",
            provider = "",
            temperature = 0.65f,
            systemPrompt = OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = true),
            userText = "موضوع",
            maxTokens = null,
            enableWebSearch = true,
            useLegacyWebPlugin = false
        )
        val authorFallbackPayload = OpenRouterClient.buildRequestJson(
            model = "openai/gpt-4o",
            provider = "",
            temperature = 0.65f,
            systemPrompt = OpenRouterClient.buildAuthorSystemPrompt(enableWebSearch = true),
            userText = "موضوع",
            maxTokens = null,
            enableWebSearch = true,
            useLegacyWebPlugin = true
        )
        assertTrue(authorPrimaryPayload.toString().contains("\"temperature\":0.65"))
        assertTrue(authorFallbackPayload.toString().contains("\"temperature\":0.65"))
    }
}


