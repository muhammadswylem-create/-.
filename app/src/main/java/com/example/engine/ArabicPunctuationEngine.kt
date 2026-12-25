package com.example.engine

import com.example.data.TaaMarbutaStore

/**
 * Comprehensive Arabic (MSA & Palestinian colloquial) and mixed-English punctuation engine.
 *
 * Guarantees:
 * - NEVER modifies user words (never converts Palestinian to MSA or vice versa).
 * - Preserves numbers, decimals, dates, times, phone numbers, percentages, URLs, emails,
 *   filenames, and known abbreviations intact.
 * - Executes explicit spoken punctuation commands (e.g. "حط فاصلة", "نقطة", "علامة استفهام",
 *   "سطر جديد", "فقرة جديدة") unless the user is discussing/explaining the mark itself.
 * - Detects MSA vs Palestinian style: formal punctuation in MSA, lighter natural punctuation
 *   in Palestinian colloquial.
 * - Handles vocatives, opening transitions, contrast, result, conditionals, enumerations,
 *   colons (direct speech & lists), intact religious/dua phrases, indirect questions,
 *   incomplete suspended thoughts (single …), balanced quotes/parentheses, and spacing.
 */
object ArabicPunctuationEngine {

    private const val AR = TaaMarbutaStore.ARABIC_LETTER_CLASS
    private val hasArabicLetterRegex = Regex("[$AR]")
    private val hasEnglishLetterRegex = Regex("[A-Za-z]")

    enum class Style { MSA, PALESTINIAN, ENGLISH }

    // Protected tokens: URLs, emails, dates, times, decimals, percentages, phones, filenames, abbreviations
    private val protectedPatterns: List<Regex> = listOf(
        Regex("https?://\\S+", RegexOption.IGNORE_CASE),
        Regex("www\\.\\S+", RegexOption.IGNORE_CASE),
        Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"),
        Regex("\\b\\d{1,4}[/-]\\d{1,2}[/-]\\d{1,4}\\b"),
        Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b"),
        Regex("\\b\\d+\\.\\d+%?\\b"),
        Regex("\\b\\d+%"),
        Regex("\\b\\+?\\d[\\d\\-]{6,}\\d\\b"),
        Regex("\\b\\w+\\.(?:pdf|doc|docx|xls|xlsx|ppt|jpg|jpeg|png|mp3|mp4|zip|apk|txt|json|csv|kt|java)\\b", RegexOption.IGNORE_CASE),
        Regex("(?<![$AR])(?:د|أ|م|ص|ج|ط|هـ|إلخ|الخ)\\.(?!\\S)"),
        Regex("\\b(?:Dr|Mr|Mrs|Ms|Prof|vs|etc|e\\.g|i\\.e)\\.")
    )

    // Unified single trigger password for ALL spoken punctuation commands: «حط لي» (or STT-joined «حطلي»)
    // Replaces preceding stray punctuation (e.g. "اليوم؟ حط لي. علامة التعجب." -> "اليوم!")
    private const val PUNCT_TRIGGER_REPLACE =
        "(?:[،.؟!؛:,?\\s]+|(?<![$AR]))حط[\\s،.؛:]*لي[\\s،.؛:!?؟]+"
    // Keeps preceding sentence punctuation when starting a new line/paragraph or opening bracket/quote
    private const val PUNCT_TRIGGER_KEEP =
        "(?:[ \\t]+|(?<![$AR]))حط[\\s،.؛:]*لي[\\s،.؛:!?؟]+"
    private const val OPT_END_PUNCT = "(?:[،.؛:!?؟](?=\\s|$))?"

    // Spoken punctuation commands (longest first so multi-word phrases match before single words).
    // STRICT: NO punctuation command fires without «حط لي» / «حطلي»!
    private val spokenCommands: List<Pair<Regex, String>> = listOf(
        Regex("$PUNCT_TRIGGER_KEEP(?:ال)?فقر[ةه]\\s+(?:ال)?جديد[ةه]$OPT_END_PUNCT(?![$AR])") to "\n\n",
        Regex("$PUNCT_TRIGGER_KEEP(?:ال)?سطر\\s+(?:ال)?جديد$OPT_END_PUNCT(?![$AR])") to "\n",
        Regex("$PUNCT_TRIGGER_REPLACE(?:ثلاث\\s+نقاط|نقاط\\s+(?:ال)?حذف)$OPT_END_PUNCT(?![$AR])") to "…",
        Regex("$PUNCT_TRIGGER_REPLACE(?:علام[ةه]\\s+(?:ال)?استفهام|علام[ةه]\\s+(?:ال)?سؤال|(?:ال)?استفهام|(?:ال)?سؤال)$OPT_END_PUNCT(?![$AR])") to "؟",
        Regex("$PUNCT_TRIGGER_REPLACE(?:علام[ةه]\\s+(?:ال)?تعجب|(?:ال)?تعجب)$OPT_END_PUNCT(?![$AR])") to "!",
        Regex("$PUNCT_TRIGGER_REPLACE(?:ال)?فاصل[ةه]\\s+(?:ال)?منقوط[ةه]$OPT_END_PUNCT(?![$AR])") to "؛",
        Regex("$PUNCT_TRIGGER_REPLACE(?:نقطتين\\s+فوق\\s+بعض|نقطتان\\s+ر[أا]سيتان|نقطتين\\s+ر[أا]سيتين|(?:ال)?نقطتين)$OPT_END_PUNCT(?![$AR])") to ":",
        Regex("$PUNCT_TRIGGER_KEEP(?:افتح\\s+قوس|قوس\\s+(?:ال)?مفتوح|قوس\\s+فتح|قوس\\s+مفتوح)$OPT_END_PUNCT(?![$AR])") to "(",
        Regex("$PUNCT_TRIGGER_REPLACE(?:(?:سك[ّ]?ر|أغلق|اغلق)\\s+قوس|قوس\\s+(?:ال)?مغلق|قوس\\s+مسكر|قوس\\s+[إا]غلاق|قوس\\s+مغلق)$OPT_END_PUNCT(?![$AR])") to ")",
        Regex("$PUNCT_TRIGGER_KEEP(?:افتح\\s+تنصيص|تنصيص\\s+مفتوح|بداي[ةه]\\s+تنصيص|علام[ةه]\\s+تنصيص\\s+فتح)$OPT_END_PUNCT(?![$AR])") to "«",
        Regex("$PUNCT_TRIGGER_REPLACE(?:(?:سك[ّ]?ر|أغلق|اغلق)\\s+تنصيص|تنصيص\\s+مغلق|تنصيص\\s+مسكر|نهاي[ةه]\\s+تنصيص|علام[ةه]\\s+تنصيص\\s+[إا]غلاق)$OPT_END_PUNCT(?![$AR])") to "»",
        Regex("$PUNCT_TRIGGER_KEEP(?:علام[ةه]\\s+(?:ال)?اقتباس|(?:ال)?اقتباس)$OPT_END_PUNCT(?![$AR])") to "\"",
        Regex("$PUNCT_TRIGGER_REPLACE(?:ال)?شرط[ةه]\\s+(?:ال)?طويل[ةه]$OPT_END_PUNCT(?![$AR])") to "—",
        Regex("$PUNCT_TRIGGER_REPLACE(?:ال)?فاصل[ةه]$OPT_END_PUNCT(?![$AR])") to "،",
        Regex("$PUNCT_TRIGGER_REPLACE(?:ال)?نقط[ةه]$OPT_END_PUNCT(?![$AR])") to ".",
        Regex("$PUNCT_TRIGGER_REPLACE(?:ال)?شرط[ةه]$OPT_END_PUNCT(?![$AR])") to "-"
    )

    data class SpokenPunctuationGuideItem(
        val displayOutput: String,
        val sayPhrase: String,
        val descriptionAr: String
    )

    /** Single source of truth displayed inside the app under the Spoken Punctuation toggle. */
    val spokenCommandGuide: List<SpokenPunctuationGuideItem> = listOf(
        SpokenPunctuationGuideItem("!", "حط لي علامة التعجب", "علامة تعجب (تستبدل ما قبلها تلقائيًا)"),
        SpokenPunctuationGuideItem("؟", "حط لي علامة الاستفهام", "علامة استفهام أو سؤال"),
        SpokenPunctuationGuideItem("،", "حط لي فاصلة", "فاصلة عربية"),
        SpokenPunctuationGuideItem(".", "حط لي نقطة", "نقطة نهاية الجملة"),
        SpokenPunctuationGuideItem("؛", "حط لي فاصلة منقوطة", "فاصلة منقوطة"),
        SpokenPunctuationGuideItem(":", "حط لي نقطتين", "نقطتان رأسيتان"),
        SpokenPunctuationGuideItem("…", "حط لي ثلاث نقاط", "علامة حذف ثلاث نقاط"),
        SpokenPunctuationGuideItem("—", "حط لي شرطة طويلة", "شرطة طويلة"),
        SpokenPunctuationGuideItem("-", "حط لي شرطة", "شرطة قصيرة"),
        SpokenPunctuationGuideItem("(", "حط لي افتح قوس", "فتح قوس دائري"),
        SpokenPunctuationGuideItem(")", "حط لي أغلق قوس", "إغلاق قوس دائري"),
        SpokenPunctuationGuideItem("«", "حط لي افتح تنصيص", "فتح علامة تنصيص عربية"),
        SpokenPunctuationGuideItem("»", "حط لي أغلق تنصيص", "إغلاق علامة تنصيص عربية"),
        SpokenPunctuationGuideItem("\"", "حط لي اقتباس", "علامة اقتباس مزدوجة"),
        SpokenPunctuationGuideItem("↵", "حط لي سطر جديد", "الانتقال إلى سطر جديد"),
        SpokenPunctuationGuideItem("¶", "حط لي فقرة جديدة", "ترك سطر فارغ وبدء فقرة جديدة")
    )

    // Meta-discussion clues where the user is explaining the punctuation mark itself
    private val metaDiscussionHints = listOf(
        "معنى", "معناها", "اسمها", "تسمى", "الفرق بين", "شرح", "كلمة فاصلة", "كلمة نقطة",
        "عن الفاصلة", "عن النقطة", "عن علامة", "نستخدم", "متى نضع", "شو يعني"
    )

    // Style markers
    private val palestinianMarkers = setOf(
        "شو", "ايش", "إيش", "ليش", "ليه", "وين", "مين", "إيمتى", "امتى", "أيمتى", "قديش", "أكم", "اكم",
        "بدي", "بدك", "بدنا", "بدو", "بدها", "عشان", "علشان", "مشان", "بس", "لأنو", "لانو", "لإنه",
        "هسا", "هلق", "هلقيت", "زلمة", "زلمه", "كتير", "كثير", "مش", "هيك", "إحنا", "احنا", "انت",
        "زاكي", "زاكية", "منيح", "بزبط", "بينفع", "حكيت", "حكى", "رح", "راح"
    )
    private val msaMarkers = setOf(
        "هل", "لماذا", "أين", "ماذا", "متى", "الذي", "التي", "الذين", "سوف", "ليس", "ليست",
        "لذلك", "ولكن", "حيث", "بينما", "بالمقابل", "ينبغي", "يجب", "يمكننا", "نرجو", "تحية",
        "أرجو", "بالإضافة", "وبالتالي", "غير أن", "إلا أن", "مع ذلك"
    )

    // Intact religious/dua units — never split internally with commas
    val intactReligiousPhrases = listOf(
        "إن شاء الله", "ان شاء الله", "الحمد لله", "ما شاء الله", "سبحان الله",
        "جزاك الله خيرا", "جزاك الله خيرًا", "بارك الله فيك", "الله يعطيك العافية",
        "الله يوفقك", "الله يسعدك", "الله يحفظك", "توكلنا على الله", "بسم الله"
    )
    private val soloReligiousExclamations = setOf("ما شاء الله", "سبحان الله")
    private val soloReligiousStatements = setOf("الحمد لله", "إن شاء الله", "ان شاء الله", "بسم الله")

    // Opening transitions/fillers (take a comma after when introducing a clause)
    private val openingTransitions = listOf(
        "السلام عليكم ورحمة الله وبركاته", "السلام عليكم ورحمة الله", "السلام عليكم", "سلام عليكم",
        "يعطيك العافية", "يعطيك العافيه", "صباح الخير", "صباح الورد", "صباح النور",
        "مساء الخير", "مساء الورد", "مساء النور", "أهلا وسهلا", "اهلا وسهلا", "يا هلا",
        "على فكرة", "بالمناسبة", "في البداية", "في النهاية", "ع كل حال", "على كل حال",
        "أولا", "أولاً", "ثانيا", "ثانياً", "ثالثا", "ثالثاً", "أخيرا", "أخيراً",
        "بصراحة", "الصراحة", "صراحة", "للأسف", "المهم", "اسمع", "شوف", "مرحبا", "أهلا", "اهلا", "سلام", "طيب"
    )

    // Contrast & result words that naturally take a preceding comma
    private val contrastPhraseConnectors = listOf(
        "إلا أن", "الا ان", "غير أن", "غير ان", "مع ذلك", "ومع ذلك", "ومع هيك", "بالمقابل",
        "عشان هيك", "علشان هيك", "منشان هيك", "مشان هيك", "في النهاية", "على كل حال", "ع كل حال"
    )
    private val contrastSingleConnectors = setOf("لكن", "ولكن", "بس", "لذلك", "ولهذا", "لهيك", "وبالتالي", "بينما")

    // Vocative openers
    private val vocativePrefixes = setOf("يا", "أبو", "ابو", "أم", "ام")

    // Colon triggers before direct speech or explanation/list
    private val directSpeechVerbs = listOf("قلت له", "قالت لي", "قال لي", "حكى لي", "قال", "قالت", "سأل", "سألت", "أجاب", "أجابت", "حكى", "حكت")
    private val listIntroWords = listOf("التالي", "التالية", "الآتي", "وهي", "وهو", "مثل", "مثلا", "كالتالي")

    // Question indicators
    private val msaQuestionStarters = listOf("هل ", "ماذا ", "أين ", "اين ", "متى ", "لماذا ", "كم ", "أي ", "اي ", "من ", "كيف ", "ما ")
    private val psQuestionStarters = listOf("شو ", "إيش ", "ايش ", "ويش ", "ليش ", "ليه ", "وين ", "وينو ", "وينها ", "لوين ", "من وين ", "مين ", "إيمتى ", "امتى ", "أيمتى ", "قديش ", "بقديش ", "أكم ", "اكم ", "بكم ", "بينفع ", "بنفع ", "بزبط ", "بظبط ", "بتقدر ", "بتعرف ", "عندك ", "في عندك ", "فيه عندك ", "ممكن ", "بدي أسألك ", "بدي اسألك ", "ممكن أسألك ", "ممكن اسألك ", "حبيت أستفسر ", "حبيت استفسر ", "عندي سؤال ", "عندي استفسار ")
    private val englishQuestionStarters = listOf("what ", "why ", "where ", "when ", "who ", "how ", "is ", "are ", "do ", "does ", "did ", "can ", "could ", "would ", "will ", "should ")
    private val questionTags = listOf("مش هيك", "مش صح", "مش مزبوط", "ولا لا", "ولا لأ", "ولا شو", "ولا كيف", "فاهم علي", "فهمت علي", "أو لا", "او لا", "صح", "مزبوط")
    private val indirectQuestionBlockers = listOf(
        "ما بعرف", "مش عارف", "ما بعرفش", "لا أعرف", "لا اعرف", "خبرني عن",
        "قال إنه", "قال انه", "قال لي", "حكى لي", "حكى إنه", "حكى انه",
        "سألته", "سألتها", "سألني", "بسبب", "مش مهم"
    )
    private val exclamationStarters = listOf("يا سلام", "يا عيني", "يسلمو", "يسلموا", "برافو", "مبروك", "عاش", "رائع", "خرافي", "انتبه", "احذر", "دير بالك")

    fun detectStyle(sentence: String): Style {
        val hasAr = hasArabicLetterRegex.containsMatchIn(sentence)
        val hasEn = hasEnglishLetterRegex.containsMatchIn(sentence)
        if (!hasAr && hasEn) return Style.ENGLISH

        val tokens = sentence.split(Regex("\\s+")).map { it.trim('،', '.', '؟', '!', '؛', ':', '"', '\'', '«', '»') }
        var psScore = 0
        var msaScore = 0
        for (t in tokens) {
            if (t in palestinianMarkers) psScore++
            if (t in msaMarkers) msaScore++
        }
        return if (msaScore > psScore) Style.MSA else Style.PALESTINIAN
    }

    /**
     * Applies explicit spoken punctuation commands guarded by the trigger password «علامة ترقيم» /
     * «علامة الترقيم» (plus direct «سطر جديد» / «فقرة جديدة»).
     * Tolerates STT punctuation right before/after the trigger password (e.g.
     * "كيف حالك اليوم؟ علامة ترقيم. علامة التعجب." -> "كيف حالك اليوم!").
     */
    fun applySpokenPunctuationCommands(input: String, periodReplacement: String = "."): String {
        if (input.isBlank()) return input
        val isMeta = metaDiscussionHints.any { input.contains(it) }
        if (isMeta) return input

        var text = input
        for ((regex, replacement) in spokenCommands) {
            val actual = if (replacement == ".") periodReplacement else replacement
            text = regex.replace(text, actual)
        }
        var cleaned = cleanSpacing(text)
        if (periodReplacement != "." && cleaned.contains(periodReplacement)) {
            val escaped = Regex.escape(periodReplacement)
            cleaned = cleaned
                .replace(Regex("[ \\t]+$escaped"), periodReplacement)
                .replace(Regex("$escaped([^\\s\\n»\"')\\]])"), "$periodReplacement $1")
        }
        return cleaned
    }

    /**
     * Full context-aware punctuation pass for a complete text (used on OpenRouter results,
     * manual punctuation button, and smart fix). Preserves every user word.
     */
    fun punctuate(input: String, allowFinalPeriod: Boolean = true, applySpokenCommands: Boolean = false): String {
        if (input.isBlank()) return input

        var working = if (applySpokenCommands) applySpokenPunctuationCommands(input) else input
        working = working.replace("...", "…")

        // Protect URLs, emails, dates, times, decimals, percentages, phones, filenames, abbreviations
        val placeholders = LinkedHashMap<String, String>()
        working = protectTokens(working, placeholders)

        // Process line-by-line preserving intentional newlines & paragraphs
        val out = working.split('\n').joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) "" else punctuateLine(trimmed, allowFinalPeriod)
        }

        // Restore protected tokens verbatim
        var restored = out
        for ((token, original) in placeholders) {
            restored = restored.replace(token, original)
        }
        return restored
    }

    private fun punctuateLine(line: String, allowFinalPeriod: Boolean): String {
        val style = detectStyle(line)
        var text = line.replace(Regex("[ \\t]+"), " ").trim()

        // Normalize ASCII punctuation attached to Arabic letters (never in pure English sentences!)
        if (style != Style.ENGLISH) {
            text = text
                .replace(Regex("([$AR])\\s*,"), "$1،")
                .replace(Regex("([$AR])\\s*\\?"), "$1؟")
                .replace(Regex("([$AR])\\s*;"), "$1؛")
        }

        // Remove leading stray punctuation (never start a sentence with ، . ؟ ! ؛ :)
        text = text.trimStart('،', ',', '.', '؟', '?', '!', '؛', ';', ':').trimStart()
        if (text.isEmpty()) return ""

        // Collapse duplicate/conflicting punctuation marks
        text = collapseMarks(text)

        // Add colon after direct-speech verbs or list intros (skip indirect "قال إنه / حكى إنه")
        text = insertSmartColons(text, style)

        // Apply opening transitions & religious phrases safely (intact units!)
        text = applyOpeningAndReligiousCommas(text, style)

        // Vocatives at start/end/middle
        text = applyVocativeCommas(text, style)

        // Contrast & result connectors (لكن / بس / لذلك / عشان هيك / مع ذلك ...)
        text = applyContrastAndResultCommas(text, style)

        // Long conditional split (إذا / لو / لما / قبل ما / بعد ما)
        text = applyLongConditionalComma(text, style)

        // Trailing question tags (مش هيك / ولا لا / فاهم علي ...)
        text = applyQuestionTagComma(text, style)

        // Balance unclosed quotes or parentheses
        text = balanceDelimiters(text)

        // Handle final punctuation if line doesn't already end with one
        text = cleanSpacing(text)
        if (text.isNotEmpty() && !isSentenceTerminator(text.last()) && !SpokenEmojiEngine.endsWithEmoji(text)) {
            val isQ = isSmartQuestion(text, style)
            val isEx = !isQ && isSmartExclamation(text)
            val soloRelig = soloReligiousStatements.any { text == it }
            val soloReligEx = soloReligiousExclamations.any { text == it }
            val wordCount = text.split(Regex("\\s+")).count { it.isNotBlank() }

            text = when {
                isQ -> if (style == Style.ENGLISH) "$text?" else "$text؟"
                soloReligEx || isEx -> "$text!"
                soloRelig -> "$text."
                allowFinalPeriod && wordCount >= 2 -> "$text."
                else -> text
            }
        }

        // If sentence ends with a closing quote/paren after ?/!, never append a period after it
        text = text
            .replace(Regex("([؟?!])([»\"')])\\."), "$1$2")
            .replace(Regex("\\s+([،؛؟!.:,?])"), "$1")

        // Capitalize start of next sentence in English-only segments
        if (style == Style.ENGLISH) {
            text = capitalizeEnglishSentences(text)
        }

        return cleanSpacing(text)
    }

    private fun protectTokens(input: String, store: LinkedHashMap<String, String>): String {
        var text = input
        var idx = 0
        for (pattern in protectedPatterns) {
            text = pattern.replace(text) { mr ->
                val key = "\uE000P${idx++}\uE001"
                store[key] = mr.value
                key
            }
        }
        return text
    }

    private fun insertSmartColons(input: String, style: Style): String {
        if (style == Style.ENGLISH) return input
        var text = input
        for (verb in directSpeechVerbs) {
            val r = Regex("(?<![$AR])($verb)\\s+(?!إن|ان|إنه|انه|إنها|انها|إنو|انو|:)([^:]{2,})")
            if (r.containsMatchIn(text)) {
                text = r.replace(text) { mr ->
                    val after = mr.groupValues[2].trimStart()
                    if (after.startsWith("«") || after.startsWith("\"") || verb in listOf("قلت له", "قالت لي", "قال لي", "حكى لي")) {
                        "${mr.groupValues[1]}: $after"
                    } else {
                        mr.value
                    }
                }
            }
        }
        for (intro in listIntroWords) {
            val r = Regex("(?<![$AR])($intro)\\s+(?!:)([${AR}0-9]+)")
            text = r.replace(text) { mr ->
                val token = mr.groupValues[1]
                if (token == "مثلا") mr.value else "$token: ${mr.groupValues[2]}"
            }
        }
        return text
    }

    private fun applyOpeningAndReligiousCommas(input: String, style: Style): String {
        if (style == Style.ENGLISH) {
            val low = input.lowercase()
            for (g in listOf("good morning", "good evening", "good afternoon", "hello", "hey", "hi")) {
                if (low.startsWith("$g ") && !low.startsWith("$g,")) {
                    val rest = input.substring(g.length).trimStart()
                    if (rest.isNotEmpty() && !isAnyPunctuation(rest.first())) {
                        return "${input.substring(0, g.length)}, $rest"
                    }
                }
            }
            return input
        }
        var text = input
        val comma = "،"

        // Religious phrase at START introducing another clause -> comma after (intact unit!)
        for (phrase in intactReligiousPhrases) {
            if (text.startsWith("$phrase ") && !text.startsWith("$phrase$comma")) {
                val rest = text.removePrefix(phrase).trimStart()
                if (rest.split(Regex("\\s+")).size >= 2 && !isAnyPunctuation(rest.first())) {
                    return "$phrase$comma $rest"
                }
            }
        }

        // Opening transition/greeting at start -> comma after
        for (opener in openingTransitions) {
            if (text.startsWith("$opener ") && !text.startsWith("$opener$comma")) {
                val rest = text.removePrefix(opener).trimStart()
                val firstRest = rest.substringBefore(' ').trim()
                if (rest.split(Regex("\\s+")).size >= 2 &&
                    !isAnyPunctuation(rest.first()) &&
                    firstRest !in setOf("عليك", "عليكم", "يا", "أخي", "حبيبي", "صديقي")
                ) {
                    return "$opener$comma $rest"
                }
            }
        }
        return text
    }

    private fun applyVocativeCommas(input: String, style: Style): String {
        if (style == Style.ENGLISH) return input
        var text = input

        // Opening vocative: "يا أحمد كيف حالك" -> "يا أحمد، كيف حالك"
        val startVoc = Regex("^(يا\\s+[$AR]+)\\s+([^،.؟!؛:]+)")
        startVoc.find(text)?.let { m ->
            val voc = m.groupValues[1]
            val rest = text.substring(voc.length).trimStart()
            val nameWord = voc.substringAfter(' ')
            if (nameWord !in setOf("سلام", "عيني", "ريت", "رب", "الله", "هلا", "ويلي") &&
                rest.split(Regex("\\s+")).size >= 2 &&
                !isAnyPunctuation(rest.first())
            ) {
                text = "$voc، $rest"
            }
        }

        // Trailing vocative: "كيف حالك يا أحمد" -> "كيف حالك، يا أحمد"
        val endVoc = Regex("(?<=\\S)\\s+(يا\\s+[$AR]+)([؟.!]?)$")
        endVoc.find(text)?.let { m ->
            val beforeIdx = m.range.first
            val nameWord = m.groupValues[1].substringAfter(' ')
            if (nameWord !in setOf("سلام", "عيني", "رب", "الله") &&
                beforeIdx > 0 && !isAnyPunctuation(text[beforeIdx - 1]) &&
                text.substring(0, beforeIdx).split(Regex("\\s+")).size >= 2
            ) {
                text = text.substring(0, beforeIdx) + "، " + m.groupValues[1] + m.groupValues[2]
            }
        }
        return text
    }

    private fun applyContrastAndResultCommas(input: String, style: Style): String {
        if (style == Style.ENGLISH) return input
        var text = input

        for (phrase in contrastPhraseConnectors) {
            val r = Regex("(?<=\\S)\\s+(?=($phrase)(?:\\s|$))")
            text = r.replace(text) { mr ->
                val idx = mr.range.first
                if (idx >= 5 && !isAnyPunctuation(text[idx - 1])) "، " else mr.value
            }
        }

        val words = text.split(" ").toMutableList()
        var sincePunct = 0
        for (i in words.indices) {
            val w = words[i]
            if (w.isNotEmpty() && isAnyPunctuation(w.last())) {
                sincePunct = 0
                continue
            }
            sincePunct++
            val clean = w.trimEnd('،', '.', '؟', '!', '؛', ':')
            if (i >= 2 && i < words.lastIndex && sincePunct >= 2 && clean in contrastSingleConnectors) {
                val prev = words[i - 1]
                if (prev.isNotEmpty() && !isAnyPunctuation(prev.last())) {
                    // Never put comma before و unless the word is literally ولكن/ولهذا (attached inside word)
                    words[i - 1] = "$prev،"
                    sincePunct = 1
                }
            }
        }
        return words.joinToString(" ")
    }

    private fun applyLongConditionalComma(input: String, style: Style): String {
        if (style == Style.ENGLISH) return input
        val words = input.split(" ")
        if (words.size < 8) return input
        val first = words.first()
        if (first !in setOf("إذا", "اذا", "لو", "لما")) return input
        // Look for natural answer-clause marker in the middle of a long conditional
        for (i in 4 until words.size - 2) {
            val clean = words[i].trimEnd('،', '.', '؟', '!')
            if (clean.startsWith("ف") && clean.length >= 3 || clean in setOf("رح", "سوف", "لازم", "بدك", "بكون")) {
                val prev = words[i - 1]
                if (prev.isNotEmpty() && !isAnyPunctuation(prev.last())) {
                    val mutable = words.toMutableList()
                    mutable[i - 1] = "$prev،"
                    return mutable.joinToString(" ")
                }
            }
        }
        return input
    }

    private fun applyQuestionTagComma(input: String, style: Style): String {
        if (style == Style.ENGLISH) return input
        for (tag in questionTags) {
            val r = Regex("(?<=\\S)\\s+($tag)([؟.!]?)$")
            val m = r.find(input) ?: continue
            val idxBefore = m.range.first
            if (idxBefore > 0 && !isAnyPunctuation(input[idxBefore - 1]) &&
                input.substring(0, idxBefore).split(Regex("\\s+")).size >= 2
            ) {
                return input.substring(0, idxBefore) + "، " + m.groupValues[1] + m.groupValues[2]
            }
        }
        return input
    }

    private fun isSmartQuestion(text: String, style: Style): Boolean {
        val trimmed = text.trim()
        val lastClause = trimmed.substringAfterLast('،').substringAfterLast(',').trim()

        if (style == Style.ENGLISH) {
            val low = lastClause.lowercase()
            return englishQuestionStarters.any { low.startsWith(it) }
        }

        // Guard against indirect / reported questions ("ما بعرف وين راح.", "سألته متى بيجي.")
        if (indirectQuestionBlockers.any { trimmed.startsWith(it) || lastClause.startsWith(it) }) {
            return false
        }

        if (questionTags.any { trimmed.endsWith(" $it") || lastClause == it || lastClause.endsWith(" $it") }) {
            return true
        }
        if (msaQuestionStarters.any { trimmed.startsWith(it) || lastClause.startsWith(it) } ||
            psQuestionStarters.any { trimmed.startsWith(it) || lastClause.startsWith(it) }
        ) {
            return true
        }
        return false
    }

    private fun isSmartExclamation(text: String): Boolean {
        val trimmed = text.trim()
        val lastClause = trimmed.substringAfterLast('،').trim()
        return exclamationStarters.any {
            trimmed == it || trimmed.startsWith("$it ") || lastClause == it || lastClause.startsWith("$it ")
        }
    }

    private fun balanceDelimiters(input: String): String {
        var text = input
        val openParens = text.count { it == '(' }
        val closeParens = text.count { it == ')' }
        if (openParens > closeParens) {
            text += ")".repeat(openParens - closeParens)
        }
        val openArabQuotes = text.count { it == '«' }
        val closeArabQuotes = text.count { it == '»' }
        if (openArabQuotes > closeArabQuotes) {
            text += "»".repeat(openArabQuotes - closeArabQuotes)
        }
        if (text.count { it == '"' } % 2 == 1) {
            text += "\""
        }
        return text
    }

    private fun collapseMarks(input: String): String {
        return input
            .replace(Regex("،{2,}"), "،")
            .replace(Regex(",{2,}"), ",")
            .replace(Regex("؟{2,}"), "؟")
            .replace(Regex("\\?{2,}"), "?")
            .replace(Regex("!{2,}"), "!")
            .replace(Regex("؛{2,}"), "؛")
            .replace(Regex(":{2,}"), ":")
            .replace(Regex("…{2,}"), "…")
            .replace(Regex("(?<!\\.)\\.{2}(?!\\.)"), ".")
            .replace(Regex("\\.{3,}"), "…")
            .replace(Regex("،\\s*([.؟!؛:])"), "$1")
            .replace(Regex("([؟?!])\\s*\\."), "$1")
            .replace(Regex("\\.\\s*([؟?!])"), "$1")
    }

    private fun cleanSpacing(input: String): String {
        return input
            .replace(Regex("[ \\t]+([،؛؟!.:,?])"), "$1")
            .replace(Regex("([\\(«])\\s+"), "$1")
            .replace(Regex("\\s+([\\)»])"), "$1")
            .replace(Regex("([،؛؟!.:,?])([^\\s\\d\\n»\"')\\]])"), "$1 $2")
            .replace(Regex("[ \\t]{2,}"), " ")
            .trim()
    }

    private fun capitalizeEnglishSentences(input: String): String {
        val sb = StringBuilder(input.length)
        var capitalizeNext = true
        for (ch in input) {
            if (capitalizeNext && ch in 'a'..'z') {
                sb.append(ch.uppercaseChar())
                capitalizeNext = false
            } else {
                sb.append(ch)
                if (ch == '.' || ch == '?' || ch == '!') {
                    capitalizeNext = true
                } else if (!ch.isWhitespace()) {
                    capitalizeNext = false
                }
            }
        }
        return sb.toString()
    }

    private fun isSentenceTerminator(ch: Char): Boolean =
        ch == '.' || ch == '؟' || ch == '?' || ch == '!' || ch == '…'

    private fun isAnyPunctuation(ch: Char): Boolean =
        ch == '،' || ch == ',' || ch == '؛' || ch == ';' || ch == '؟' || ch == '?' ||
            ch == '!' || ch == '.' || ch == ':' || ch == '…'
}
