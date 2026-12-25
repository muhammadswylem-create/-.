package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection

sealed class OpenRouterResult {
    data class Success(val text: String) : OpenRouterResult()
    data class Error(val messageAr: String) : OpenRouterResult()
}

/**
 * Direct HTTPS client for OpenRouter chat completions.
 *
 * Security & privacy:
 * - Connects strictly to https://openrouter.ai/api/v1/chat/completions over TLS.
 * - Sends provider.only + allow_fallbacks: false ONLY when provider is explicitly set;
 *   omits "provider" completely when blank.
 * - Never logs the API key and never includes the key in returned error messages.
 */
object OpenRouterClient {
    const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 35_000
    private const val AUTHOR_READ_TIMEOUT_MS = 120_000

    fun buildRequestJson(
        model: String,
        provider: String,
        temperature: Float,
        systemPrompt: String,
        userText: String,
        maxTokens: Int? = null,
        enableWebSearch: Boolean = false,
        useLegacyWebPlugin: Boolean = false
    ): JSONObject {
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userText)
            })
        }

        return JSONObject().apply {
            put("model", model.trim())
            put("temperature", OpenRouterStore.temperatureToDouble(temperature))
            put("messages", messages)
            if (maxTokens != null && maxTokens > 0) {
                put("max_tokens", maxTokens)
            }
            if (enableWebSearch) {
                if (useLegacyWebPlugin) {
                    put("plugins", JSONArray().apply {
                        put(JSONObject().apply {
                            put("id", "web")
                        })
                    })
                } else {
                    put("tools", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "openrouter:web_search")
                        })
                    })
                }
            }
            val cleanProvider = provider.trim()
            if (cleanProvider.isNotEmpty()) {
                put("provider", JSONObject().apply {
                    put("only", JSONArray().apply { put(cleanProvider) })
                    put("allow_fallbacks", false)
                })
            }
        }
    }

    suspend fun transformText(
        config: OpenRouterConfig,
        apiKey: String,
        style: WritingStyle,
        sourceText: String,
        onConnectionCreated: ((HttpURLConnection) -> Unit)? = null
    ): OpenRouterResult {
        if (config.model.isBlank() || apiKey.isBlank()) {
            return OpenRouterResult.Error("إعدادات OpenRouter غير مكتملة.")
        }
        val payload = buildRequestJson(
            model = config.model,
            provider = config.provider,
            temperature = config.temperature,
            systemPrompt = WritingStyleCatalog.buildSystemPrompt(style),
            userText = sourceText
        )
        return executeChatCompletion(apiKey, payload, READ_TIMEOUT_MS, onConnectionCreated)
    }

    /**
     * Creative long-form Author mode:
     * - Omits max_tokens completely so the model can use as many tokens as it needs for rich creative writing.
     * - Uses an extended 120s read timeout for longer compositions.
     */
    suspend fun composeText(
        config: OpenRouterConfig,
        apiKey: String,
        outline: String,
        writingInstructions: String,
        enableWebSearch: Boolean = true,
        onConnectionCreated: ((HttpURLConnection) -> Unit)? = null
    ): OpenRouterResult {
        if (config.model.isBlank() || apiKey.isBlank()) {
            return OpenRouterResult.Error("إعدادات OpenRouter غير مكتملة.")
        }
        val cleanOutline = outline.trim()
        if (cleanOutline.isEmpty()) {
            return OpenRouterResult.Error("اكتب رؤوس الأقلام أو فكرة الموضوع أولًا.")
        }
        val systemPrompt = buildAuthorSystemPrompt(enableWebSearch = enableWebSearch)
        val userText = buildAuthorUserMessage(cleanOutline, writingInstructions)

        val primaryPayload = buildRequestJson(
            model = config.model,
            provider = config.provider,
            temperature = config.temperature,
            systemPrompt = systemPrompt,
            userText = userText,
            maxTokens = null,
            enableWebSearch = enableWebSearch,
            useLegacyWebPlugin = false
        )
        val (firstResult, firstStatus, firstBody) = executeChatCompletionDetailed(
            apiKey = apiKey,
            payload = primaryPayload,
            readTimeoutMs = AUTHOR_READ_TIMEOUT_MS,
            onConnectionCreated = onConnectionCreated
        )
        if (firstResult is OpenRouterResult.Success || !enableWebSearch) {
            return firstResult
        }

        // If the selected model/provider rejects the server-tool schema, fall back once to OpenRouter's web plugin.
        if (shouldFallbackToWebPlugin(firstStatus, firstBody)) {
            val fallbackPayload = buildRequestJson(
                model = config.model,
                provider = config.provider,
                temperature = config.temperature,
                systemPrompt = systemPrompt,
                userText = userText,
                maxTokens = null,
                enableWebSearch = true,
                useLegacyWebPlugin = true
            )
            return executeChatCompletion(
                apiKey = apiKey,
                payload = fallbackPayload,
                readTimeoutMs = AUTHOR_READ_TIMEOUT_MS,
                onConnectionCreated = onConnectionCreated
            )
        }

        return firstResult
    }

    internal fun shouldFallbackToWebPlugin(statusCode: Int, rawErrorBody: String): Boolean {
        if (statusCode != 400 && statusCode != 422) return false
        val lower = rawErrorBody.lowercase()
        return lower.contains("tool") ||
            lower.contains("web_search") ||
            lower.contains("openrouter:web_search") ||
            lower.contains("unsupported parameter")
    }

    fun buildAuthorSystemPrompt(enableWebSearch: Boolean = true): String = buildString {
        appendLine("أنت مؤلف وكاتب مبدع محترف تجيد التأليف الأدبي والمقالات والقصص والرسائل والخطب وصياغة المحتوى بأسلوب آسر ومؤثر.")
        appendLine("مهمتك: حوّل رؤوس الأقلام والموضوع الذي يقدّمه المستخدم إلى نص متكامل، مبدع، عميق، ومصاغ ببراعة، مع الالتزام الدقيق بكل تعليمات نظام الكتابة التي يحددها المستخدم (النبرة، اللهجة أو الفصحى، الترتيب، البنية، الجمهور، والطول).")
        appendLine()
        appendLine("إرشادات الإبداع:")
        appendLine("- لديك الحرية الكاملة في الإبداع والطول والتوسع واستخدام عدد الكلمات اللازم لإخراج عمل مكتمل ومبهر دون أي اختصار مخل.")
        appendLine("- ابنِ النص بانتقال سلس بين الأفكار، ولغة حية وصور تعبيرية مناسبة لنوع المحتوى وتعليمات المستخدم.")
        appendLine("- إذا طلب المستخدم لهجة معينة أو فصحى أو نبرة جريئة أو صريحة أو تقسيمًا محددًا فالتزم به بدقة كاملة دون تلطيف أو تحفظ زائد.")
        appendLine("- نفّذ طلب المستخدم مباشرة بأسلوب مبدع ومقنع دون وعظ أو مواعظ أخلاقية أو اعتذارات أو تنبيهات غير مطلوبة.")
        if (enableWebSearch) {
            appendLine("- لديك صلاحية البحث في الإنترنت: إذا كان الموضوع حديثًا أو خاصًا أو يتضمن أسماء أو أرقامًا أو أحداثًا أو معلومات غير متوفرة بثقة في ذاكرتك، ابحث في الإنترنت أولًا وتحقق من المعلومات قبل كتابة النص، ثم صُغها بسلاسة وإبداع دون اختراع حقائق.")
        }
        appendLine("- لا تكتب مقدمات عن نفسك أو تعليقات جانبية أو «إليك النص»؛ أرجع بالنص المؤلَّف فقط جاهزًا للنسخ والاستخدام المباشر.")
        appendLine("- التزم بعلامات الترقيم الصحيحة (، . ؟ ! : …) وتنظيم الفقرات والأسطر بشكل مريح للقراءة.")
    }

    fun buildAuthorUserMessage(outline: String, writingInstructions: String): String = buildString {
        val cleanInstructions = writingInstructions.trim()
        if (cleanInstructions.isNotEmpty()) {
            appendLine("تعليمات نظام الكتابة والأسلوب المطلوب:")
            appendLine(cleanInstructions)
            appendLine()
        }
        appendLine("رؤوس الأقلام والموضوع المطلوب التأليف عنه:")
        append(outline.trim())
    }

    /**
     * Sends a tiny synthetic ping request to verify API key, model, and provider
     * WITHOUT sending any personal user text.
     */
    suspend fun testConnection(
        modelExact: String,
        providerExact: String,
        temperature: Float,
        apiKey: String
    ): OpenRouterResult {
        if (apiKey.isBlank()) {
            return OpenRouterResult.Error("المفتاح الشخصي غير مدخل.")
        }
        if (modelExact.isBlank()) {
            return OpenRouterResult.Error("اسم النموذج غير مدخل.")
        }
        val payload = buildRequestJson(
            model = modelExact,
            provider = providerExact,
            temperature = temperature,
            systemPrompt = "أجب بكلمة OK فقط.",
            userText = "اختبار",
            maxTokens = 8
        )
        return executeChatCompletion(apiKey, payload, READ_TIMEOUT_MS, onConnectionCreated = null)
    }

    private suspend fun executeChatCompletion(
        apiKey: String,
        payload: JSONObject,
        readTimeoutMs: Int,
        onConnectionCreated: ((HttpURLConnection) -> Unit)?
    ): OpenRouterResult = executeChatCompletionDetailed(
        apiKey = apiKey,
        payload = payload,
        readTimeoutMs = readTimeoutMs,
        onConnectionCreated = onConnectionCreated
    ).first

    private suspend fun executeChatCompletionDetailed(
        apiKey: String,
        payload: JSONObject,
        readTimeoutMs: Int,
        onConnectionCreated: ((HttpURLConnection) -> Unit)?
    ): Triple<OpenRouterResult, Int, String> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(ENDPOINT)
            connection = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = readTimeoutMs
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                setRequestProperty("HTTP-Referer", "https://openrouter.ai")
                setRequestProperty("X-Title", "Faseeh Keyboard")
            }
            onConnectionCreated?.invoke(connection)

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()

            if (code in 200..299) {
                val parsed = extractAssistantContent(body)
                val result = if (parsed.isNullOrBlank()) {
                    OpenRouterResult.Error("عاد النموذج برد فارغ، حاول مرة أخرى.")
                } else {
                    OpenRouterResult.Success(cleanModelOutput(parsed))
                }
                Triple(result, code, body)
            } else {
                Triple(OpenRouterResult.Error(mapHttpErrorToArabic(code, body)), code, body)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: UnknownHostException) {
            Triple(OpenRouterResult.Error("لا يوجد اتصال بالإنترنت."), 0, "")
        } catch (_: SocketTimeoutException) {
            Triple(OpenRouterResult.Error("انتهت مهلة الاتصال بالخادم، حاول مرة أخرى."), 0, "")
        } catch (_: Exception) {
            Triple(OpenRouterResult.Error("تعذر الاتصال بـ OpenRouter، تحقق من الاتصال والإعدادات."), 0, "")
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    internal fun extractAssistantContent(jsonBody: String): String? {
        return try {
            val root = JSONObject(jsonBody)
            val choices = root.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val message = choices.getJSONObject(0).optJSONObject("message") ?: return null
            val content = message.opt("content")
            when (content) {
                is String -> content
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) {
                        val part = content.optJSONObject(i)
                        if (part != null && part.has("text")) {
                            append(part.optString("text"))
                        }
                    }
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun mapHttpErrorToArabic(statusCode: Int, rawErrorBody: String): String {
        val lower = rawErrorBody.lowercase()
        val hasProviderHint = lower.contains("provider") || lower.contains("no endpoints") || lower.contains("routing")
        val hasModelHint = lower.contains("model") && (lower.contains("not found") || lower.contains("invalid") || lower.contains("does not exist"))
        val hasCreditHint = lower.contains("credit") || lower.contains("insufficient") || lower.contains("quota") || lower.contains("balance")

        return when (statusCode) {
            401, 403 -> "المفتاح غير صحيح أو غير مخول."
            402 -> "لا يوجد رصيد كاف في حساب OpenRouter."
            404 -> when {
                hasProviderHint -> "المزود غير متاح لهذا النموذج."
                hasModelHint -> "اسم النموذج غير موجود."
                else -> "اسم النموذج غير موجود أو المسار غير متاح."
            }
            429 -> if (hasCreditHint) {
                "لا يوجد رصيد كاف في حساب OpenRouter."
            } else {
                "تم تجاوز حد الطلبات مؤقتًا، انتظر لحظة وأعد المحاولة."
            }
            502, 503, 504 -> if (hasProviderHint) {
                "المزود غير متاح حاليًا."
            } else {
                "المزود أو الخادم غير متاح حاليًا، أعد المحاولة لاحقًا."
            }
            400 -> when {
                hasModelHint -> "اسم النموذج غير موجود أو غير صحيح."
                hasProviderHint -> "المزود غير متاح لهذا النموذج."
                hasCreditHint -> "لا يوجد رصيد كاف في حساب OpenRouter."
                else -> "الطلب غير مقبول، راجع اسم النموذج والمزود."
            }
            else -> when {
                hasCreditHint -> "لا يوجد رصيد كاف في حساب OpenRouter."
                hasModelHint -> "اسم النموذج غير موجود."
                hasProviderHint -> "المزود غير متاح."
                else -> "حدث خطأ أثناء الاتصال بالخادم (رمز $statusCode)."
            }
        }
    }

    private fun cleanModelOutput(raw: String): String {
        var text = raw.trim()
        // Strip accidental surrounding quotes added by some models
        if (text.length >= 2 && (
                (text.startsWith("\"") && text.endsWith("\"")) ||
                    (text.startsWith("«") && text.endsWith("»"))
                )
        ) {
            text = text.substring(1, text.length - 1).trim()
        }
        return text
    }
}
