package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent allow-list dictionary of Arabic & Palestinian colloquial words that end in Taa Marbuta (ة).
 *
 * Stored as a JSON array in SharedPreferences so user additions and deletions persist across app updates.
 * Includes zero-permission JSON backup export and merge/replace import support via SAF.
 */
class TaaMarbutaStore(context: Context) {

    data class ImportSummary(
        val addedCount: Int,
        val totalAfter: Int
    )

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _words = MutableStateFlow(loadWords())
    val words: StateFlow<List<String>> = _words.asStateFlow()

    fun wordSet(): Set<String> = _words.value.toSet()

    fun addWord(raw: String): Result<String> {
        val candidate = normalizeCandidate(raw)
        if (candidate.length < 2) {
            return Result.failure(IllegalArgumentException("يرجى إدخال كلمة عربية صالحة."))
        }
        if (!isArabicLetterOnly(candidate)) {
            return Result.failure(IllegalArgumentException("يرجى إدخال حروف عربية فقط."))
        }
        if (!candidate.endsWith('ة')) {
            return Result.failure(IllegalArgumentException("الكلمة يجب أن تنتهي بالتاء المربوطة (ة) أو الهاء (ه)."))
        }

        val current = _words.value.toMutableSet()
        if (!current.add(candidate)) {
            return Result.failure(IllegalArgumentException("الكلمة «$candidate» موجودة بالفعل في القائمة."))
        }
        val sorted = current.sorted()
        saveWords(sorted)
        _words.value = sorted
        return Result.success(candidate)
    }

    fun deleteWord(word: String) {
        val current = _words.value.toMutableSet()
        if (current.remove(word)) {
            val sorted = current.sorted()
            saveWords(sorted)
            _words.value = sorted
        }
    }

    fun exportToJson(): String {
        val arr = JSONArray()
        _words.value.sorted().forEach { arr.put(it) }
        return JSONObject()
            .put("version", 1)
            .put("app", "faseeh")
            .put("count", arr.length())
            .put("words", arr)
            .toString(2)
    }

    fun applyImportedWords(
        importedWords: List<String>,
        replaceExisting: Boolean
    ): Result<ImportSummary> {
        val cleaned = importedWords
            .map { normalizeCandidate(it) }
            .filter { it.length >= 2 && it.endsWith('ة') && isArabicLetterOnly(it) }
            .toSet()

        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("لا توجد كلمات عربية صالحة بالتاء المربوطة في الملف."))
        }

        val current = if (replaceExisting) emptySet() else _words.value.toSet()
        val addedCount = cleaned.count { it !in current }
        val merged = (current + cleaned).sorted()
        saveWords(merged)
        _words.value = merged
        return Result.success(ImportSummary(addedCount = addedCount, totalAfter = merged.size))
    }

    private fun loadWords(): List<String> {
        val raw = prefs.getString(KEY_WORDS_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultWordsSorted()
            saveWords(defaults)
            return defaults
        }
        return try {
            val arr = JSONArray(raw)
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val item = normalizeCandidate(arr.optString(i))
                    if (item.length >= 2 && item.endsWith('ة')) {
                        add(item)
                    }
                }
            }.distinct().sorted()
            list
        } catch (_: Exception) {
            defaultWordsSorted()
        }
    }

    private fun saveWords(sortedWords: List<String>) {
        val arr = JSONArray()
        sortedWords.forEach { arr.put(it) }
        prefs.edit().putString(KEY_WORDS_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "faseeh_taa_marbuta_prefs"
        private const val KEY_WORDS_JSON = "words_json_v1"

        /**
         * Strict Unicode ranges for Arabic LETTERS only — intentionally EXCLUDES Arabic
         * punctuation (، U+060C, ؛ U+061B, ؟ U+061F), tatweel (ـ U+0640), digits (٠-٩),
         * and combining harakat so words followed by punctuation still match cleanly.
         */
        const val ARABIC_LETTER_CLASS = "\u0621-\u063A\u0641-\u064A\u066E-\u066F\u0671-\u06D3\u06D5"
        private val arabicLetterOnlyRegex = Regex("^[$ARABIC_LETTER_CLASS]+$")

        fun isArabicLetterOnly(word: String): Boolean =
            word.isNotEmpty() && arabicLetterOnlyRegex.matches(word)

        /**
         * Unambiguous definite-article prefixes (standard + colloquial + compound) safe to strip
         * even without checking a dictionary (e.g., for suggesting a clean base word).
         */
        private val canonicalDefinitePrefixRegex = Regex(
            "^(?:وبهال|وفهال|وكهال|ولهال|وعهال|وبعال|وكعال|ولعال|" +
                "وبال|وفال|وكال|وهال|وعال|بهال|فهال|لهال|عهال|كهال|بعال|لعال|" +
                "ولل|فلل|بلل|كلل|" +
                "وال|فال|بال|كال|هال|عال|لل|ال)"
        )

        /**
         * Full allow-list-verified definite & colloquial prefixes (including forms written without
         * the alif such as هلـ / علـ / وهلـ / وعلـ). Only applied when the bare stem exists in the
         * user's Taa Marbuta allow-list.
         */
        val definitePrefixRegex = Regex(
            "^(?:وبهال|وفهال|وكهال|ولهال|وعهال|وبعال|وكعال|ولعال|" +
                "وبهل|وفهل|وكهل|ولهل|وعهل|وبعل|وكعل|ولعل|" +
                "وبال|وفال|وكال|وهال|وعال|بهال|فهال|لهال|عهال|كهال|بعال|لعال|" +
                "بهل|فهل|لهل|عهل|كهل|بعل|لعل|" +
                "ولل|فلل|بلل|كلل|وهل|وعل|" +
                "وال|فال|بال|كال|هال|عال|لل|هل|عل|ال)"
        )

        /**
         * Single and compound proclitics without ال (e.g., عحارة، هحارة، وبحارة، وكفكرة).
         * Only applied when the remaining stem is >= 3 letters and exists in the allow-list.
         */
        val simplePrefixRegex = Regex("^(?:وب|وف|وك|ول|وع|وه|و|ف|ب|ل|ك|ع|ه)")
        private val diacriticsRegex = Regex("[\u064B-\u065F\u0670\u0640]")

        /**
         * Normalizes user-entered or imported text into a canonical word ending in ة.
         */
        fun normalizeCandidate(raw: String): String {
            val stripped = raw
                .replace(diacriticsRegex, "")
                .trim()
                .trim('،', '.', '؟', '!', '؛', ':', '"', '\'', '«', '»', '(', ')')
            return when {
                stripped.endsWith('ه') && stripped.length >= 2 -> stripped.dropLast(1) + 'ة'
                else -> stripped
            }
        }

        /**
         * Computes a clean dictionary base key by stripping only unambiguous definite-article
         * prefixes (standard + colloquial such as هال/عال/وبال/وهال/وعال/بهال/لهال) and normalizing
         * trailing ه -> ة. Does NOT strip bare هل/عل or single root letters so words such as
         * علامة, فكرة, or وردة stay intact.
         */
        fun canonicalDictionaryKey(word: String): String {
            val normalized = normalizeCandidate(word)
            val m = canonicalDefinitePrefixRegex.find(normalized)
            if (m != null) {
                val bare = normalized.removeRange(m.range)
                if (bare.length >= 2) return bare
            }
            return normalized
        }

        /**
         * Returns the exact dictionary entry matching [word] (exact, with/without standard or
         * colloquial definite-article prefixes, or with Arabic/colloquial proclitics), or null.
         */
        fun findMatchingKey(word: String, dictionarySet: Set<String>): String? {
            if (dictionarySet.isEmpty()) return null
            val candidate = normalizeCandidate(word)
            if (candidate.length < 2 || !candidate.endsWith('ة')) return null
            if (candidate in dictionarySet) return candidate

            val defMatch = definitePrefixRegex.find(candidate)
            if (defMatch != null) {
                val bare = candidate.removeRange(defMatch.range)
                val minLen = if (defMatch.value.endsWith("ال") || defMatch.value.endsWith("لل")) 2 else 3
                if (bare.length >= minLen && bare in dictionarySet) return bare
            }

            val simpleMatch = simplePrefixRegex.find(candidate)
            if (simpleMatch != null) {
                val bare = candidate.removeRange(simpleMatch.range)
                if (bare.length >= 3 && bare in dictionarySet) return bare
            }

            return null
        }

        /**
         * Parses backup content exported as JSON object ({"words":[...]}), plain JSON array,
         * or newline-separated plain text list.
         */
        fun parseWordsFromBackup(rawContent: String): Result<List<String>> {
            val trimmed = rawContent.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("الملف المختار فارغ."))
            }

            val extracted = try {
                when {
                    trimmed.startsWith("{") -> {
                        val obj = JSONObject(trimmed)
                        val arr = obj.optJSONArray("words")
                            ?: return Result.failure(IllegalArgumentException("صيغة ملف النسخة الاحتياطية غير صحيحة."))
                        buildList {
                            for (i in 0 until arr.length()) {
                                add(arr.optString(i))
                            }
                        }
                    }

                    trimmed.startsWith("[") -> {
                        val arr = JSONArray(trimmed)
                        buildList {
                            for (i in 0 until arr.length()) {
                                add(arr.optString(i))
                            }
                        }
                    }

                    else -> {
                        trimmed.split(Regex("[\\r\\n,،;؛\\t]+"))
                    }
                }
            } catch (e: Exception) {
                return Result.failure(IllegalArgumentException("تعذر قراءة الملف: تأكد أنه بصيغة JSON أو نص عادي."))
            }

            val normalized = extracted
                .map { normalizeCandidate(it) }
                .filter { it.length >= 2 && it.endsWith('ة') && isArabicLetterOnly(it) }
                .distinct()
                .sorted()

            if (normalized.isEmpty()) {
                return Result.failure(IllegalArgumentException("لم يُعثر على كلمات عربية صالحة بالتاء المربوطة في الملف."))
            }
            return Result.success(normalized)
        }

        fun defaultWordsSorted(): List<String> = listOf(
            "أستاذة", "إجازة", "إدارة", "إشارة", "إضافة", "إملاءة", "أغنية", "أكلة", "أهمية",
            "بداية", "بطاقة", "بكرة", "بناية", "بيئة", "تجربة", "تذكارة", "تذكرة", "ترجمة",
            "تشكيلة", "تصليحة", "تغطية", "تقنية", "تلفزة", "جامعة", "جريدة", "جلسة", "جمعة",
            "جميلة", "جملة", "جولة", "حاجة", "حارة", "حالة", "حبة", "حديقة", "حركة", "حصة",
            "حفلة", "حقيبة", "حكاية", "حلاوة", "حلقة", "حلوة", "خالة", "خدمة", "خطة", "خمسة",
            "خطوة", "خيارية", "دقيقة", "دولة", "ذاكرة", "راية", "رحلة", "رسالة", "رسمة", "رغبة",
            "رياضة", "زاكية", "زاوية", "زراعة", "زهرة", "زيارة", "ساعة", "ساحة", "سباحة",
            "سريعة", "سعادة", "سفارة", "سلامة", "سلة", "سمعة", "سنة", "سهولة", "سيارة",
            "شاشة", "شركة", "شغلة", "شقة", "شمسية", "شنطة", "صاحية", "صالة", "صحافة", "صحة",
            "صفحة", "صلاة", "صناعة", "صورة", "طاولة", "طريقة", "طبخة", "طلعة", "طويلة",
            "عائلة", "عادة", "عارفة", "عاملة", "عباية", "عربية", "عطلة", "علامة", "عمارة",
            "عمرة", "عملة", "عيادة", "غرفة", "غسالة", "غالية", "فاكهة", "فترة", "فرصة", "فكرة",
            "قاعة", "قائمة", "قصة", "قضية", "قطعة", "قريبة", "قوة", "قهوة", "كاتبة", "كبيرة",
            "كلمة", "كمية", "كنبة", "كويسة", "لحظة", "لغة", "لعبة", "لجنة", "ليلة", "مادة",
            "مباراة", "متعبة", "مجلة", "مجموعة", "محادثة", "محاضرة", "محطة", "محفظة",
            "مديرة", "مدرسة", "مدينة", "مرتاحة", "مرحلة", "مرضية", "مروحة", "مساعدة", "مسافة",
            "مسألة", "مسكرة", "مشكلة", "مصلحة", "مضبوطة", "معالجة", "معلومة", "مفتوحة", "مفيدة",
            "مقابلة", "مقالة", "مكتبة", "ملاحظة", "ممتازة", "مناسبة", "منطقة", "مهمة", "ميزة",
            "ناجحة", "نافذة", "نجمة", "نتيجة", "نصيحة", "نقطة", "نهاية", "هدية", "واضحة",
            "ورشة", "ورقة", "وزارة", "وسيلة", "وصية", "وظيفة", "ولادة"
        ).map { normalizeCandidate(it) }.distinct().sorted()
    }
}
