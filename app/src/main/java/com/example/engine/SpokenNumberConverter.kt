package com.example.engine

import com.example.data.TaaMarbutaStore

/**
 * Converts spoken Arabic (MSA & Palestinian colloquial, masculine & feminine)
 * number words into Western digits (0-9) before inserting dictated text:
 * - Single digits: صفر=0, واحد/وحدة=1, اثنان/اثنين/تنين/تنتين=2, ثلاثة/تلاتة/ثلاث/تلات=3, ...
 * - Teens 11..19 (both MSA and Palestinian variants)
 * - Tens 20..90, hundreds (مئة/مية/مئتين/ميتين/300..900), thousands (ألف/ألفين/3000..10000)
 * - Compound numbers merged into ONE digit (e.g. "ألف وميتين وخمسة وتلاتين" -> "1235")
 * - Consecutive single digits joined WITHOUT spaces (phone numbers & codes: "صفر خمسة تسعة تسعة" -> "0599")
 * - Leaves already-numeric digits returned by Google intact
 */
object SpokenNumberConverter {

    private const val AR = TaaMarbutaStore.ARABIC_LETTER_CLASS
    private val arabicWordRegex = Regex("[$AR]+")

    private val unitMap: Map<String, Int> = mapOf(
        "صفر" to 0,
        "واحد" to 1, "وحدة" to 1, "وحده" to 1, "واحدة" to 1, "واحده" to 1, "إحدى" to 1, "احدى" to 1,
        "اثنان" to 2, "اثنين" to 2, "اثنتان" to 2, "اثنتين" to 2,
        "اتنين" to 2, "تنين" to 2, "تنتين" to 2, "ثنتين" to 2, "اثنا" to 2, "اثني" to 2, "اثنتا" to 2, "اثنتي" to 2,
        "ثلاثة" to 3, "ثلاثه" to 3, "ثلاث" to 3, "تلاتة" to 3, "تلاته" to 3, "تلات" to 3, "تلت" to 3,
        "أربعة" to 4, "أربعه" to 4, "اربعة" to 4, "اربعه" to 4, "أربع" to 4, "اربع" to 4,
        "خمسة" to 5, "خمسه" to 5, "خمس" to 5,
        "ستة" to 6, "سته" to 6, "ست" to 6,
        "سبعة" to 7, "سبعه" to 7, "سبع" to 7,
        "ثمانية" to 8, "ثمانيه" to 8, "ثماني" to 8, "ثمان" to 8,
        "تمانية" to 8, "تمانيه" to 8, "تمنية" to 8, "تمنيه" to 8, "تمن" to 8,
        "تسعة" to 9, "تسعه" to 9, "تسع" to 9
    )

    private val teenMap: Map<String, Int> = mapOf(
        "عشرة" to 10, "عشره" to 10, "عشر" to 10,
        "أحدعشر" to 11, "احداشر" to 11, "حداشر" to 11, "إحداشر" to 11, "حدعش" to 11, "إحدعش" to 11, "احدعش" to 11,
        "اتناشر" to 12, "اطناشر" to 12, "إطناشر" to 12, "طناشر" to 12, "إتناشر" to 12, "اثناشر" to 12, "تنعش" to 12, "تنتعش" to 12, "اتنعش" to 12, "اطنعش" to 12,
        "تلتعشر" to 13, "ثلتعشر" to 13, "تلطعشر" to 13, "تلتاشر" to 13, "تلطاشر" to 13, "ثلاثتاشر" to 13, "تلتعش" to 13, "ثلتعش" to 13, "تلطعش" to 13, "ثلاثتعش" to 13,
        "اربعطعشر" to 14, "أربعطعشر" to 14, "اربعطاشر" to 14, "أربعطاشر" to 14, "اربعتاشر" to 14, "اربعطعش" to 14, "أربعطعش" to 14, "اربعتعش" to 14,
        "خمستعشر" to 15, "خمسطعشر" to 15, "خمستاشر" to 15, "خمسطاشر" to 15, "خمسطعش" to 15, "خمستعش" to 15,
        "ستتعشر" to 16, "ستطعشر" to 16, "ستتاشر" to 16, "سطاشر" to 16, "ستطعش" to 16, "ستتعش" to 16,
        "سبعتعشر" to 17, "سبعطعشر" to 17, "سبعتاشر" to 17, "سبعطاشر" to 17, "سبعطعش" to 17, "سبعتعش" to 17,
        "تمنتاعشر" to 18, "تمنطعشر" to 18, "ثمنطعشر" to 18, "تمنتاشر" to 18, "ثمنتاشر" to 18, "تمنطاشر" to 18, "تمنطعش" to 18, "ثمنطعش" to 18, "تمنتعش" to 18,
        "تسعتعشر" to 19, "تسعطعشر" to 19, "تسعتاشر" to 19, "تسعطاشر" to 19, "تسعطعش" to 19, "تسعتعش" to 19
    )

    private val tensMap: Map<String, Int> = mapOf(
        "عشرين" to 20, "عشرون" to 20,
        "ثلاثين" to 30, "ثلاثون" to 30, "تلاتين" to 30,
        "أربعين" to 40, "اربعين" to 40, "أربعون" to 40, "اربعون" to 40,
        "خمسين" to 50, "خمسون" to 50,
        "ستين" to 60, "ستون" to 60,
        "سبعين" to 70, "سبعون" to 70,
        "ثمانين" to 80, "ثمانون" to 80, "تمانين" to 80,
        "تسعين" to 90, "تسعون" to 90
    )

    private val hundredsSingleMap: Map<String, Int> = mapOf(
        "مئة" to 100, "مائة" to 100, "مية" to 100, "ميه" to 100,
        "مئتين" to 200, "مائتين" to 200, "مئتان" to 200, "ميتين" to 200,
        "ثلاثمئة" to 300, "ثلاثمائة" to 300, "تلاتمية" to 300, "تلتماية" to 300, "تلتمية" to 300, "تلتميه" to 300,
        "أربعمئة" to 400, "اربعمئة" to 400, "أربعمائة" to 400, "اربعمية" to 400, "أربعمية" to 400, "اربعميه" to 400,
        "خمسمئة" to 500, "خمسمائة" to 500, "خمسمية" to 500, "خمسميه" to 500,
        "ستمئة" to 600, "ستمائة" to 600, "ستمية" to 600, "ستميه" to 600,
        "سبعمئة" to 700, "سبعمائة" to 700, "سبعمية" to 700, "سبعميه" to 700,
        "ثمانمئة" to 800, "ثمانمائة" to 800, "تمانمية" to 800, "تمنمية" to 800, "تمنميه" to 800,
        "تسعمئة" to 900, "تسعمائة" to 900, "تسعمية" to 900, "تسعميه" to 900
    )

    private val thousandsSingleMap: Map<String, Int> = mapOf(
        "ألف" to 1000, "الف" to 1000,
        "ألفين" to 2000, "الفين" to 2000, "ألفان" to 2000, "الفان" to 2000
    )

    private val multiWordTeens: List<Pair<Regex, String>> = listOf(
        Regex("(?<![$AR])([وفبل])?(?:أحد|احد|إحدى|احدى)\\s+عشر[ةه]?(?![$AR])") to "11",
        Regex("(?<![$AR])([وفبل])?(?:اثنا|اثني|اثنتا|اثنتي)\\s+عشر[ةه]?(?![$AR])") to "12",
        Regex("(?<![$AR])([وفبل])?(?:ثلاثة|ثلاثه|تلاتة|تلاته|ثلاث|تلات)\\s+عشر[ةه]?(?![$AR])") to "13",
        Regex("(?<![$AR])([وفبل])?(?:أربعة|أربعه|اربعة|اربعه|أربع|اربع)\\s+عشر[ةه]?(?![$AR])") to "14",
        Regex("(?<![$AR])([وفبل])?(?:خمسة|خمسه|خمس)\\s+عشر[ةه]?(?![$AR])") to "15",
        Regex("(?<![$AR])([وفبل])?(?:ستة|سته|ست)\\s+عشر[ةه]?(?![$AR])") to "16",
        Regex("(?<![$AR])([وفبل])?(?:سبعة|سبعه|سبع)\\s+عشر[ةه]?(?![$AR])") to "17",
        Regex("(?<![$AR])([وفبل])?(?:ثمانية|ثمانيه|تمانية|تمانيه|ثماني|ثمان|تمن)\\s+عشر[ةه]?(?![$AR])") to "18",
        Regex("(?<![$AR])([وفبل])?(?:تسعة|تسعه|تسع)\\s+عشر[ةه]?(?![$AR])") to "19"
    )

    private val multiWordHundreds: List<Pair<Regex, Int>> = listOf(
        Regex("(?<![$AR])([وفبل])?(?:ثلاث|تلات|تلت)\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 300,
        Regex("(?<![$AR])([وفبل])?(?:أربع|اربع)\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 400,
        Regex("(?<![$AR])([وفبل])?خمس\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 500,
        Regex("(?<![$AR])([وفبل])?ست\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 600,
        Regex("(?<![$AR])([وفبل])?سبع\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 700,
        Regex("(?<![$AR])([وفبل])?(?:ثماني|ثمان|تمن)\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 800,
        Regex("(?<![$AR])([وفبل])?تسع\\s+(?:مئة|مائة|مية|ميه)(?![$AR])") to 900
    )

    private val multiWordThousands: List<Pair<Regex, Int>> = listOf(
        Regex("(?<![$AR])([وفبل])?(?:ثلاث|ثلاثة|تلات|تلاتة|تلت)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 3000,
        Regex("(?<![$AR])([وفبل])?(?:أربع|أربعة|اربع|اربعة)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 4000,
        Regex("(?<![$AR])([وفبل])?(?:خمس|خمسة|خمسه)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 5000,
        Regex("(?<![$AR])([وفبل])?(?:ست|ستة|سته)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 6000,
        Regex("(?<![$AR])([وفبل])?(?:سبع|سبعة|سبعه)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 7000,
        Regex("(?<![$AR])([وفبل])?(?:ثماني|ثمانية|ثمان|تمن|تمانية)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 8000,
        Regex("(?<![$AR])([وفبل])?(?:تسع|تسعة|تسعه)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 9000,
        Regex("(?<![$AR])([وفبل])?(?:عشر|عشرة|عشره)\\s+(?:آلاف|الاف|ألف|الف)(?![$AR])") to 10000
    )

    private val numericLabelWords = setOf(
        "رقم", "صفحة", "صفحه", "ساعة", "ساعه", "الساعة", "الساعه", "دقيقة", "دقيقه",
        "متر", "كيلو", "حبة", "حبه", "شخص", "أشخاص", "اشخاص", "دينار", "شيكل", "دولار",
        "ليرة", "ليره", "درهم", "ريال", "مرة", "مره", "مرات", "سنة", "سنه", "يوم", "أيام", "ايام",
        "شهر", "أشهر", "اشهر", "شهور", "ثانية", "ثانيه", "كود", "رمز", "الرمز", "باسوورد",
        "طابق", "عمارة", "عماره", "شقة", "شقه", "باب", "قسم", "جوال", "تلفون", "هاتف", "نقطة", "علامة"
    )

    // Non-numeric idioms where "واحد", "ست", "وحدة", "تمن", "ثلاث" mean a word, not a digit
    private val ambiguousUnitWords = setOf("واحد", "وحدة", "وحده", "ست", "تمن")
    private val ambiguousNounFollowers = setOf(
        "صاحبي", "صاحبك", "صاحبه", "زلمة", "زلمه", "شخص", "شاب", "بنت", "مرا", "مرة", "واحد",
        "البيت", "الكل", "ناس", "ثاني", "تاني", "سكنية", "سكنيه", "صحية", "صحيه", "مركزية", "مركزيه",
        "إدارية", "ادارية", "عسكرية", "عسكريه", "كاملة", "كامله", "متكاملة", "متكامله",
        "أمي", "امي", "أبي", "ابي", "جدي", "ستي", "الدار", "المحل", "الشغل"
    )

    private val allSpokenLookup: Map<String, Int> by lazy {
        LinkedHashMap<String, Int>().apply {
            putAll(unitMap)
            putAll(teenMap)
            putAll(tensMap)
            putAll(hundredsSingleMap)
            putAll(thousandsSingleMap)
        }
    }

    private val compoundJoinRegex = Regex("(?<![$AR0_9])(\\d+)\\s+و(\\d+)(?![$AR0_9])")
    private const val AR0_9 = "${TaaMarbutaStore.ARABIC_LETTER_CLASS}0-9"

    fun convert(input: String): String {
        if (input.isBlank()) return input

        // 1. Convert Eastern Arabic-Indic (٠-٩) and Persian (۰-۹) digits to Western (0-9)
        var text = buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                    in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                    else -> append(ch)
                }
            }
        }

        // 2. Multi-word thousands, hundreds, and teens (preserving optional proclitic و/ف/ب/ل)
        for ((regex, value) in multiWordThousands) {
            text = regex.replace(text) { mr -> "${mr.groupValues[1]}$value" }
        }
        for ((regex, value) in multiWordHundreds) {
            text = regex.replace(text) { mr -> "${mr.groupValues[1]}$value" }
        }
        for ((regex, value) in multiWordTeens) {
            text = regex.replace(text) { mr -> "${mr.groupValues[1]}$value" }
        }

        // 3. Token-level conversion with smart context awareness for ambiguous words
        val tokens = text.split(" ")
        val resolved = Array(tokens.size) { "" }
        val isNumToken = BooleanArray(tokens.size) { false }
        val isSingleDigitToken = BooleanArray(tokens.size) { false }
        val rawWords = tokens.map { stripPunct(it) }

        for (i in tokens.indices) {
            val tok = tokens[i]
            val clean = rawWords[i]
            if (clean.isEmpty()) {
                resolved[i] = tok
                continue
            }

            // Preserve already-numeric digits (e.g. "0599", "25")
            if (clean.all { it in '0'..'9' }) {
                resolved[i] = tok
                isNumToken[i] = true
                isSingleDigitToken[i] = clean.length == 1
                continue
            }

            val strippedProclitic = stripLeadingConjunction(clean)
            val pref = strippedProclitic.first
            val core = strippedProclitic.second

            val value = allSpokenLookup[core]
            if (value == null) {
                resolved[i] = tok
                continue
            }

            // Check context if the word is ambiguous ("واحد", "ست", "وحدة", "تمن")
            val skipAmbiguous = if (core in ambiguousUnitWords) {
                val prevClean = if (i > 0) rawWords[i - 1] else ""
                val nextClean = if (i + 1 < rawWords.size) rawWords[i + 1] else ""
                val nextNoWaw = stripLeadingConjunction(nextClean).second
                val prevIsNum = (i > 0 && isNumToken[i - 1]) ||
                    stripLeadingConjunction(prevClean).second in allSpokenLookup
                val nextIsNum = (i + 1 < rawWords.size && rawWords[i + 1].all { it in '0'..'9' }) ||
                    nextNoWaw in allSpokenLookup
                val prevIsLabel = prevClean in numericLabelWords ||
                    stripLeadingConjunction(prevClean).second in numericLabelWords
                val isAlone = tokens.count { it.isNotBlank() } == 1
                val nextIsNounBlocker = nextClean in ambiguousNounFollowers

                when {
                    nextIsNounBlocker && !prevIsLabel && !prevIsNum -> true
                    prevIsNum || nextIsNum || prevIsLabel || isAlone -> false
                    core == "ست" || core == "تمن" -> true
                    core == "واحد" && nextClean.isNotEmpty() -> true
                    else -> false
                }
            } else {
                false
            }

            if (skipAmbiguous) {
                resolved[i] = tok
                continue
            }

            // Rebuild token preserving any attached leading/trailing punctuation
            val replaced = replaceCoreInsideToken(tok, clean, "$pref$value")
            resolved[i] = replaced
            isNumToken[i] = true
            isSingleDigitToken[i] = pref.isEmpty() && value in 0..9
        }

        // 4. Rejoin tokens & merge compound Arabic numbers (e.g. "1000 و200 و5 و30" -> "1235")
        var merged = mergeCompoundDigits(resolved.toList())

        // 5. Join consecutive standalone single digits WITHOUT spaces (e.g. "0 5 9 9 1 2 3" -> "0599123")
        merged = joinConsecutiveSingleDigits(merged)

        return merged
    }

    private fun mergeCompoundDigits(tokens: List<String>): String {
        val out = tokens.toMutableList()
        val curRegex = Regex("^([^0-9]*)(\\d+)([،.؟!؛:]*)$")
        val nextRegex = Regex("^و(\\d+)([،.؟!؛:]*)$")

        // Priority passes guarantee "1000 و200 و5 و30" -> "1000 و200 و35" -> "1000 و235" -> "1235"
        val passes: List<(Long, Long) -> Boolean> = listOf(
            { l, r -> l in 1..9 && r in setOf(20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L) },
            { l, r -> l in 100..900 && l % 100 == 0L && r in 1..99 },
            { l, r -> l >= 1000 && l % 1000 == 0L && r in 1..999 },
            { l, r -> canMergeCompound(l, r) }
        )

        for (matcher in passes) {
            var changed = true
            while (changed) {
                changed = false
                var i = 0
                while (i + 1 < out.size) {
                    val curMatch = curRegex.find(out[i])
                    val nextMatch = nextRegex.find(out[i + 1])
                    if (curMatch != null && nextMatch != null && curMatch.groupValues[3].isEmpty()) {
                        val leftVal = curMatch.groupValues[2].toLongOrNull()
                        val rightVal = nextMatch.groupValues[1].toLongOrNull()
                        if (leftVal != null && rightVal != null && matcher(leftVal, rightVal)) {
                            val combined = leftVal + rightVal
                            out[i] = "${curMatch.groupValues[1]}$combined${nextMatch.groupValues[2]}"
                            out.removeAt(i + 1)
                            changed = true
                            continue
                        }
                    }
                    i++
                }
            }
        }
        return out.joinToString(" ")
    }

    /**
     * Valid Arabic compound additions:
     * - unit (1..9) + tens (20..90) -> e.g. 5 + 20 = 25
     * - thousands (1000..999000) + smaller (< 1000) -> e.g. 1000 + 235 = 1235
     * - hundreds (100..900) + smaller (< 100) -> e.g. 200 + 50 = 250
     */
    private fun canMergeCompound(left: Long, right: Long): Boolean {
        return when {
            left in 1..9 && right in setOf(20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L) -> true
            left >= 1000 && left % 1000 == 0L && right in 1..999 -> true
            left >= 100 && left % 100 == 0L && right in 1..99 -> true
            left >= 1000 && left % 100 == 0L && right in 1..99 -> true
            else -> false
        }
    }

    /**
     * Joins consecutive single digits (0..9) without spaces for phone numbers & verification codes:
     * "صفر خمسة تسعة تسعة 1 2 3" -> "0599123"
     * Keeps multi-digit numbers separated (e.g. "20 30" stays "20 30") unless it's a phone sequence.
     */
    private fun joinConsecutiveSingleDigits(input: String): String {
        val parts = input.split(" ")
        if (parts.size < 2) return input

        val out = mutableListOf<String>()
        var i = 0
        while (i < parts.size) {
            val startSingle = isPureSingleDigit(parts[i])
            if (startSingle) {
                var j = i + 1
                while (j < parts.size && isPureSingleDigit(parts[j])) {
                    j++
                }
                val trailingClean = if (j == parts.size - 1 || j < parts.size) {
                    Regex("^(\\d)([،.؟!؛:]+)$").find(parts[j])
                } else null
                if (j - i >= 2) {
                    val buf = StringBuilder()
                    for (k in i until j) buf.append(parts[k])
                    if (trailingClean != null) {
                        buf.append(trailingClean.groupValues[1])
                        buf.append(trailingClean.groupValues[2])
                        j++
                    }
                    out.add(buf.toString())
                    i = j
                    continue
                }
            }
            out.add(parts[i])
            i++
        }
        return out.joinToString(" ")
    }

    private fun isPureSingleDigit(token: String): Boolean =
        token.length == 1 && token[0] in '0'..'9'

    private fun stripLeadingConjunction(word: String): Pair<String, String> {
        if (word in allSpokenLookup) return "" to word
        if (word.startsWith("و") && word.length >= 3) {
            val rest = word.drop(1)
            if (rest in allSpokenLookup) return "و" to rest
        }
        if (word.startsWith("ب") && word.length >= 4) {
            val rest = word.drop(1)
            if (rest in allSpokenLookup) return "ب" to rest
        }
        return "" to word
    }

    private fun stripPunct(token: String): String =
        token.trim('،', ',', '.', '؟', '?', '!', '؛', ';', ':', '"', '\'', '«', '»', '(', ')', '[', ']', '…')

    private fun replaceCoreInsideToken(original: String, core: String, replacement: String): String {
        val idx = original.indexOf(core)
        if (idx < 0) return replacement
        return original.substring(0, idx) + replacement + original.substring(idx + core.length)
    }
}
