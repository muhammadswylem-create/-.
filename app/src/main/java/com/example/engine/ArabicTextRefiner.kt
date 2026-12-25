package com.example.engine

import com.example.data.TaaMarbutaStore

/**
 * Arabic & Palestinian colloquial post-processing engine.
 *
 * STRICT RULES:
 * 1. Taa Marbuta (ة): Converts ONLY words explicitly present in [allowedTaaMarbutaWords]
 *    (stored with trailing ة), matching both with and without definite article (ال / وال / بال / فال / كال / لل)
 *    and simple proclitics (و / ف / ب / ل). NEVER converts any word not in the list.
 * 2. English brands/tech (optional, default ON): Converts unambiguous spoken brand/tech names
 *    such as جوجل -> Google, سامسونج -> Samsung, واتساب -> WhatsApp, توك باك -> TalkBack.
 * 3. Punctuation & Questions: Detects direct, greeting-prefixed, embedded, and tag questions
 *    in Palestinian/Levantine & MSA Arabic; places natural commas after greetings/fillers and
 *    before clause connectors without repeating marks or putting commas after every word.
 * 4. Never filters, masks, or removes any offensive or colloquial words.
 */
object ArabicTextRefiner {

    data class RefinementResult(
        val original: String,
        val refined: String,
        val taaMarbutaFixes: Int,
        val punctuationAdded: Int,
        val changes: List<String>,
        val emojiPickerTitle: String? = null,
        val emojiPickerEntries: List<SpokenEmojiEntry> = emptyList()
    )

    private val definitePrefixRegex get() = TaaMarbutaStore.definitePrefixRegex
    private val simplePrefixRegex get() = TaaMarbutaStore.simplePrefixRegex

    private const val AR = TaaMarbutaStore.ARABIC_LETTER_CLASS
    private val arabicWordTokenRegex = Regex("[$AR]+")
    private val hasArabicLetterRegex = Regex("[$AR]")

    // Multi-word Arabic phrases -> English brand/tech names (checked longest first)
    // Allows optional attached proclitic (و/ف/ب/ل) and/or definite article (ال), preserving the proclitic.
    private val multiWordEnglishTerms: List<Pair<Regex, String>> = listOf(
        Regex("(?<![$AR])([وفبل])?(?:ال)?شات\\s+جي\\s+بي\\s+تي(?![$AR])") to "ChatGPT",
        Regex("(?<![$AR])([وفبل])?(?:ال)?يوتيوب\\s+ميوزك(?![$AR])") to "YouTube Music",
        Regex("(?<![$AR])([وفبل])?(?:ال)?واتس\\s+اب(?![$AR])") to "WhatsApp",
        Regex("(?<![$AR])([وفبل])?(?:ال)?واتس\\s+آب(?![$AR])") to "WhatsApp",
        Regex("(?<![$AR])([وفبل])?(?:ال)?فيس\\s+بوك(?![$AR])") to "Facebook",
        Regex("(?<![$AR])([وفبل])?(?:ال)?تيك\\s+توك(?![$AR])") to "TikTok",
        Regex("(?<![$AR])([وفبل])?(?:ال)?سناب\\s+شات(?![$AR])") to "Snapchat",
        Regex("(?<![$AR])([وفبل])?(?:ال)?واي\\s+فاي(?![$AR])") to "Wi-Fi",
        Regex("(?<![$AR])([وفبل])?(?:ال)?توك\\s+باك(?![$AR])") to "TalkBack",
        Regex("(?<![$AR])([وفبل])?(?:ال)?لينكد\\s+ان(?![$AR])") to "LinkedIn",
        Regex("(?<![$AR])([وفبل])?(?:ال)?لينكد\\s+إن(?![$AR])") to "LinkedIn",
        Regex("(?<![$AR])([وفبل])?(?:ال)?جيت\\s+هاب(?![$AR])") to "GitHub",
        Regex("(?<![$AR])([وفبل])?(?:ال)?باي\\s+بال(?![$AR])") to "PayPal",
        Regex("(?<![$AR])([وفبل])?(?:ال)?اوبن\\s+راوتر(?![$AR])") to "OpenRouter",
        Regex("(?<![$AR])([وفبل])?(?:ال)?أوبن\\s+راوتر(?![$AR])") to "OpenRouter",
        Regex("(?<![$AR])([وفبل])?(?:ال)?بي\\s+دي\\s+اف(?![$AR])") to "PDF",
        Regex("(?<![$AR])([وفبل])?(?:ال)?بي\\s+دي\\s+إف(?![$AR])") to "PDF",
        Regex("(?<![$AR])([وفبل])?(?:ال)?يو\\s+اس\\s+بي(?![$AR])") to "USB",
        Regex("(?<![$AR])([وفبل])?(?:ال)?جي\\s+بي\\s+اس(?![$AR])") to "GPS",
        Regex("(?<![$AR])([وفبل])?(?:ال)?جي\\s+بي\\s+إس(?![$AR])") to "GPS",
        Regex("(?<![$AR])([وفبل])?(?:ال)?جوجل\\s+ماب(?:ز)?(?![$AR])") to "Google Maps",
        Regex("(?<![$AR])([وفبل])?(?:ال)?قوقل\\s+ماب(?:ز)?(?![$AR])") to "Google Maps"
    )

    // Unambiguous single-word Arabic -> English brand/tech names (carefully excludes normal Arabic nouns!)
    private val singleWordEnglishTerms: Map<String, String> = mapOf(
        "جوجل" to "Google",
        "قوقل" to "Google",
        "سامسونج" to "Samsung",
        "سامسونغ" to "Samsung",
        "واتساب" to "WhatsApp",
        "يوتيوب" to "YouTube",
        "فيسبوك" to "Facebook",
        "انستقرام" to "Instagram",
        "إنستقرام" to "Instagram",
        "انستغرام" to "Instagram",
        "إنستغرام" to "Instagram",
        "انستا" to "Instagram",
        "تيكتوك" to "TikTok",
        "تليجرام" to "Telegram",
        "تيليجرام" to "Telegram",
        "تلغرام" to "Telegram",
        "تليغرام" to "Telegram",
        "تويتر" to "Twitter",
        "اندرويد" to "Android",
        "أندرويد" to "Android",
        "ايفون" to "iPhone",
        "آيفون" to "iPhone",
        "ايباد" to "iPad",
        "آيباد" to "iPad",
        "آبل" to "Apple",
        "ويندوز" to "Windows",
        "جيميل" to "Gmail",
        "جيمايل" to "Gmail",
        "كروم" to "Chrome",
        "مايكروسوفت" to "Microsoft",
        "امازون" to "Amazon",
        "أمازون" to "Amazon",
        "نتفليكس" to "Netflix",
        "سبوتيفاي" to "Spotify",
        "جيبورد" to "Gboard",
        "بلوتوث" to "Bluetooth",
        "وايفاي" to "Wi-Fi",
        "جيميني" to "Gemini",
        "جيمناي" to "Gemini",
        "بايثون" to "Python",
        "كوتلن" to "Kotlin",
        "توكباك" to "TalkBack",
        "بيكسبي" to "Bixby",
        "سناب" to "Snapchat",
        "سوني" to "Sony",
        "نوكيا" to "Nokia",
        "شاومي" to "Xiaomi",
        "هواوي" to "Huawei",
        "اوبو" to "Oppo",
        "أوبو" to "Oppo",
        "ماكدونالدز" to "McDonald's",
        "ستاربكس" to "Starbucks",
        "اوبر" to "Uber",
        "أوبر" to "Uber",
        "فوتوشوب" to "Photoshop",
        "اكسل" to "Excel",
        "إكسل" to "Excel",
        "وورد" to "Word",
        "باوربوينت" to "PowerPoint",
        "زوم" to "Zoom",
        "سكايب" to "Skype",
        "ديسكورد" to "Discord",
        "ريديت" to "Reddit",
        "جالكسي" to "Galaxy",
        "جلاكسي" to "Galaxy",
        "الترا" to "Ultra",
        "ألترا" to "Ultra"
    )

    // Opening greetings / fillers that naturally take an Arabic comma (،) before the main clause
    private val openingGreetings = listOf(
        "السلام عليكم ورحمة الله وبركاته",
        "السلام عليكم ورحمة الله",
        "السلام عليكم",
        "سلام عليكم",
        "يعطيك العافية",
        "يعطيك العافيه",
        "الله يعطيك العافية",
        "صباح الخير",
        "صباح الورد",
        "صباح النور",
        "مساء الخير",
        "مساء الورد",
        "مساء النور",
        "أهلا وسهلا",
        "اهلا وسهلا",
        "يا هلا",
        "مرحبا",
        "أهلا",
        "اهلا",
        "سلام",
        "والله",
        "طيب",
        "حسنا",
        "حسناً",
        "اسمع",
        "شوف",
        "قولي",
        "قلي",
        "صحيح",
        "على فكرة",
        "بصراحة",
        "الصراحة",
        "المهم",
        "أولا",
        "أولاً",
        "ثانيا",
        "ثانياً",
        "أخيرا",
        "أخيراً"
    )

    // Strong question starters (Palestinian, Levantine & MSA)
    private val questionStarters = listOf(
        "شو ", "إيش ", "ايش ", "ويش ", "عن شو ", "لشو ", "مشان شو ", "عشان شو ",
        "وين ", "وينو ", "وينها ", "وينهم ", "لوين ", "من وين ",
        "كيف ", "ليش ", "ليه ", "لي ", "لماذا ",
        "قديش ", "بقديش ", "أكم ", "اكم ", "كم ", "بكم ", "كم واحد ", "قديش صار ",
        "إمتى ", "امتى ", "أيمتى ", "متى ", "من متى ", "أي ساعة ", "اي ساعه ",
        "ع أي ", "على أي ", "أي وقت ", "اي وقت ",
        "مين ", "لمن ", "مع مين ", "عند مين ", "لأي ", "اي ", "أي ",
        "مالك ", "مالو ", "مالها ", "مالهم ", "مالكم ", "مالنا ",
        "عنجد ", "عن جد ", "منجد ", "بالله عليك ",
        "هل ", "هل ممكن ", "ممكن ", "أيمكن ", "أليس ", "ألا ", "أين ", "ماذا ",
        "بتقدر ", "بتقدري ", "بتقدروا ", "تقدر ", "بتعرف ", "بتعرفي ", "تعرف ",
        "بينفع ", "بنفع ", "بزبط ", "بظبط ", "يزبط ", "يظبط ",
        "عندك ", "عندكم ", "في عندك ", "فيه عندك ", "في حدا ", "فيه حدا ", "حدا عنده ",
        "هل يوجد ", "في مجال ", "فيه مجال ",
        "بدي أسألك ", "بدي اسألك ", "ممكن أسألك ", "ممكن اسألك ",
        "حبيت أستفسر ", "حبيت استفسر ", "عندي سؤال ", "عندي استفسار ",
        "بتفهمني ", "سامعني ", "بتوافق ", "موافق ", "صار معك ",
        "جاهز ", "جاهزين ", "وصلتك ", "وصلتلك ", "شفتها ", "شفته ", "شفتهم ", "لقيتها ", "لقيته ",
        "صرت ", "وصلت ", "خلصت "
    )

    // Unambiguous question phrases (work even mid-sentence after a greeting/vocative!)
    private val embeddedQuestionPatterns = listOf(
        Regex("(?:^|\\s)(شو|إيش|ايش|وين|وينو|وينها|وينهم|لوين|من وين|كيف|ليش|ليه|قديش|بقديش|أكم|اكم|بكم|إمتى|امتى|أيمتى|متى|مين|لماذا|أين|ماذا|هل|أليس|بتقدر|بتعرف|بينفع|بزبط|بظبط|عندك|في عندك|فيه عندك|ممكن أسألك|ممكن اسألك|بدي أسألك|بدي اسألك|حبيت أستفسر|حبيت استفسر|عندي استفسار|عندي سؤال)(?:\\s|$)"),
        Regex("(?:^|\\s)(شو رأيك|شو رايك|ايش رأيك|كيف حالك|كيف أمورك|كيف امورك|كيفك|شو أخبارك|شو اخبارك|شو صار|شو قصة|شو الحل|شو نعمل|متى جاي|متى بتوصل|إمتى بتيجي|امتى بتيجي|وين رايح|وين صرت|شو بدك|شو بتعمل|قديش الساعة|كم الساعة|شو الوضع|على شو)(?:\\s|$|[،.!؟])")
    )

    // Palestinian inquiry phrases that signal a question/request for info even with indirect phrasing
    private val inquiryLeadPhrases = listOf(
        "بدي أسألك", "بدي اسألك", "ممكن أسألك", "ممكن اسألك",
        "حبيت أستفسر", "حبيت استفسر", "عندي سؤال", "عندي استفسار",
        "سؤال بسيط", "سؤال سريع", "ممكن تحكيلي", "ممكن تقولي", "ممكن تقلي",
        "بتقدر تقولي", "بتقدر تقلي", "بتعرف إذا", "بتعرف اذا", "بتعرف شو", "بتعرف وين", "بتعرف متى", "بتعرف ليش"
    )

    // Question tags appearing at the end of a clause or sentence
    private val endQuestionTags = listOf(
        "مش هيك", "مش صح", "مش مزبوط", "ولا لأ", "ولا لا", "ولا شو", "ولا كيف", "أو لا", "او لا",
        "صح", "صحيح", "مزبوط", "معقول", "تمام", "ماشي", "متفقين"
    )

    // Words that indicate a sentence was cut off MID-THOUGHT (must NOT end with a period!)
    private val danglingEndWords = setOf(
        "و", "ف", "بس", "لكن", "ولكن", "عشان", "علشان", "مشان",
        "لأنه", "لانه", "لأنو", "لانو", "لأنها", "لانها", "لأنهم", "لانهم",
        "في", "من", "على", "ع", "عن", "مع", "عند", "إلى", "الى",
        "لما", "لو", "إذا", "اذا", "إن", "ان", "أن", "انه", "إنه", "انها", "إنها", "انو", "إنو",
        "اللي", "الي", "اللى", "مش", "ما", "لا", "ولا",
        "بدي", "بدك", "بدنا", "بدو", "بدها", "بدهم", "لازم", "ممكن",
        "حابب", "حابة", "حابه", "ناوي", "لسه", "لسا",
        "كمان", "برضه", "برضو", "يعني", "قصدي", "المهم",
        "أول", "اول", "ثاني", "تاني", "زي", "مثل", "حتى", "بدون", "غير",
        "قبل", "بعد", "بين", "فوق", "تحت", "قدام", "ورا", "جنب", "حول",
        "يا", "أبو", "ابو", "أم", "ام", "بصراحة", "الصراحة", "صراحة",
        "طيب", "اسمع", "شوف", "قولي", "قلي", "أقولك", "اقولك", "بقولك", "والله"
    )

    // Words that indicate a clause CONTINUES the previous idea (stray "." before them -> "، ")
    private val continuationStartWords = setOf(
        "بس", "لكن", "ولكن", "ولكنه", "لكنه", "لكنها",
        "عشان", "علشان", "مشان", "وعشان", "ومشان", "وبس", "وكمان", "ومع",
        "لأنه", "لانه", "لأنو", "لانو", "لأنها", "لانها", "لأنهم", "لانهم", "ولأنه", "ولانه",
        "اللي", "الي", "اللى", "و", "ف", "كمان", "برضه", "برضو",
        "وبعدين", "بعدين", "ولذلك", "ولهيك", "لهيك", "وبالتالي",
        "يعني", "مثلا", "مثلًا", "خصوصا", "خصوصًا", "وإلا", "والا",
        "لحد", "حتى", "وبالآخر", "وبالاخر", "بالعكس", "أصلا", "اصلا",
        "فهو", "وهو", "وهي", "وهم", "ولو", "وإذا", "واذا", "فإذا", "وإني", "واني"
    )

    private val continuationStartPhrases = listOf(
        "عشان هيك", "علشان هيك", "مشان هيك", "ومع هيك", "ومع ذلك", "غير هيك",
        "في نفس الوقت", "بنفس الوقت", "ع كل حال", "على كل حال", "بشكل عام",
        "من جهة ثانية", "من جهة تانية", "غير إنه", "غير انه", "لدرجة إنه", "لدرجة انه",
        "لحد ما", "زي ما", "مثل ما", "بعد ما", "قبل ما", "أول ما", "اول ما"
    )

    // Natural clause connectors that merit a preceding Arabic comma (،) in longer sentences
    private val commaConnectors = setOf(
        "بس", "لكن", "ولكن", "لأنه", "لانه", "لأنو", "لانو", "لأنها", "لانها",
        "عشان", "علشان", "مشان", "بينما", "لذلك", "لهيك", "وبالتالي", "بصراحة", "الصراحة",
        "صراحة", "خصوصا", "خصوصًا", "مثلا", "مثلًا", "المهم", "يعني", "وإلا", "والا",
        "كمان", "برضه", "برضو", "أصلا", "اصلا"
    )

    private val phraseConnectors = listOf(
        "على فكرة", "عشان هيك", "علشان هيك", "مشان هيك", "في النهاية", "وبالنهاية",
        "ومع هيك", "ومع ذلك", "على كل حال", "ع كل حال", "غير هيك", "بنفس الوقت", "في نفس الوقت"
    )

    private val exclamationMarkers = listOf(
        "يا سلام", "ما شاء الله", "يسلمو", "يسلموا", "برافو", "يا عيني",
        "مش معقول", "مبروك", "الله يبارك", "الله يسعدك", "عاش", "رائع", "ممتاز", "خرافي", "روعة"
    )

    // Greeting-only phrases that can end with ! or . when standing alone
    private val soloGreetingExclamations = listOf(
        "يعطيك العافية", "يعطيك العافيه", "أهلا وسهلا", "اهلا وسهلا", "يا هلا", "الله يسعدك"
    )

    fun refine(
        rawInput: String,
        allowedTaaMarbutaWords: Set<String> = TaaMarbutaStore.defaultWordsSorted().toSet(),
        fixTaaMarbuta: Boolean = true,
        addPunctuation: Boolean = true,
        convertEnglishBrands: Boolean = true,
        convertSpokenNumbers: Boolean = true
    ): RefinementResult {
        val original = rawInput.trim()
        if (original.isBlank()) {
            return RefinementResult(original, "", 0, 0, emptyList())
        }

        val changes = mutableListOf<String>()
        var taaFixes = 0
        var punctFixes = 0
        var brandFixes = 0

        // Normalize whitespace & convert accidental ASCII punctuation attached to Arabic words
        var text = original
            .replace(Regex("\\s+"), " ")
            .replace(Regex("([$AR])\\s*,"), "$1،")
            .replace(Regex("([$AR])\\s*\\?"), "$1؟")
            .replace(Regex("([$AR])\\s*;"), "$1؛")
            .trim()

        // Step 0: Convert spoken Arabic/Palestinian number words and Arabic-Indic digits to English digits (0-9)
        // Runs BEFORE Taa Marbuta so words like "ثلاثه" become "3" directly instead of "ثلاثة".
        if (convertSpokenNumbers) {
            val numberResult = convertArabicNumbersToEnglishDigits(text)
            if (numberResult != text) {
                text = numberResult
                changes.add("تحويل الأرقام إلى إنجليزية")
            }
        }

        // Step 1: STRICT dictionary-only Taa Marbuta (ة) conversion
        if (fixTaaMarbuta && allowedTaaMarbutaWords.isNotEmpty()) {
            text = arabicWordTokenRegex.replace(text) { match ->
                val word = match.value
                val fixed = fixWordFromAllowList(word, allowedTaaMarbutaWords)
                if (fixed != word) {
                    taaFixes++
                    changes.add("$word ← $fixed")
                }
                fixed
            }
        }

        // Step 2: Optional automatic Arabic -> English brand/tech name conversion
        if (convertEnglishBrands) {
            for ((regex, english) in multiWordEnglishTerms) {
                if (regex.containsMatchIn(text)) {
                    text = regex.replace(text) { mr ->
                        brandFixes++
                        val pref = mr.groupValues.getOrNull(1).orEmpty()
                        if (pref.isNotEmpty()) "$pref $english" else english
                    }
                    changes.add(english)
                }
            }
            text = arabicWordTokenRegex.replace(text) { match ->
                val word = match.value
                val converted = convertSingleEnglishBrand(word)
                if (converted != word) {
                    brandFixes++
                    changes.add("$word ← $converted")
                }
                converted
            }
        }

        // Step 3: Stronger, natural Arabic punctuation & question detection
        if (addPunctuation && (hasArabicLetterRegex.containsMatchIn(text) || text.contains(Regex("[A-Za-z]")))) {
            val beforePunct = text

            text = collapseDuplicatePunctuation(text)

            // 3a. Add a natural comma after an opening greeting/filler when followed by a clause
            for (greeting in openingGreetings) {
                val pattern = Regex("^($greeting)\\s+(\\S+)")
                val m = pattern.find(text)
                if (m != null && !text.startsWith("$greeting،") && !text.startsWith("$greeting,")) {
                    val rest = text.substring(m.groupValues[1].length).trimStart()
                    val restWordCount = rest.split(" ").count { it.isNotBlank() }
                    if (restWordCount >= 2 && !isPunctuation(rest.first())) {
                        // Do not break "صباح الخير عليك" -> skip very short preposition continuation
                        val firstRest = m.groupValues[2]
                        if (firstRest !in setOf("عليك", "عليكم", "يا", "أخي", "حبيبي", "صديقي")) {
                            text = "${m.groupValues[1]}، $rest"
                            punctFixes++
                            break
                        }
                    }
                }
            }

            // 3b. Add a comma before a trailing question tag (e.g. "الحل سهل، مش هيك؟")
            for (tag in listOf("مش هيك", "ولا لأ", "ولا لا", "ولا شو")) {
                val tagRegex = Regex("(?<=\\S)\\s+($tag)([؟.!]?)$")
                val m = tagRegex.find(text)
                if (m != null) {
                    val idxBefore = m.range.first
                    if (idxBefore > 0 && !isPunctuation(text[idxBefore - 1]) && text.substring(0, idxBefore).split(" ").size >= 2) {
                        text = text.substring(0, idxBefore) + "، " + m.groupValues[1] + m.groupValues[2]
                        punctFixes++
                        break
                    }
                }
            }

            val rawWords = text.split(" ").filter { it.isNotBlank() }

            // 3c. Mid-sentence connectors ONLY when sentence has >= 5 words (never after every word!)
            if (rawWords.size >= 5) {
                for (phrase in phraseConnectors) {
                    val regex = Regex("(?<=\\S)\\s+(?=($phrase)(\\s|$))")
                    text = regex.replace(text) { mr ->
                        val idx = mr.range.first
                        if (idx > 0 && !isPunctuation(text[idx - 1]) && idx >= 6) {
                            punctFixes++
                            "، "
                        } else {
                            mr.value
                        }
                    }
                }

                val words = text.split(" ").toMutableList()
                var wordsSinceLastComma = 0
                for (i in words.indices) {
                    val w = words[i]
                    if (w.endsWith('،') || w.endsWith('.') || w.endsWith('؟') || w.endsWith('!') || w.endsWith('؛')) {
                        wordsSinceLastComma = 0
                        continue
                    }
                    wordsSinceLastComma++
                    val clean = w.trimEnd('،', '.', '؟', '!', '؛', ':')
                    if (i >= 2 && i <= words.size - 2 && wordsSinceLastComma >= 3 && clean in commaConnectors) {
                        val prev = words[i - 1]
                        if (prev.isNotEmpty() && !isPunctuation(prev.last())) {
                            words[i - 1] = "$prev،"
                            wordsSinceLastComma = 1
                            punctFixes++
                        }
                    }
                }
                text = words.joinToString(" ")
            }

            // 3d. Smart closing punctuation (stronger question & exclamation detection!)
            text = collapseDuplicatePunctuation(text)
            if (text.isNotEmpty() && !isPunctuation(text.last())) {
                val trimmed = text.trimStart()
                val wordCount = trimmed.split(" ").count { it.isNotBlank() }
                // Evaluate the final clause (after the last comma) as well as the full text
                val lastClause = trimmed.substringAfterLast('،').trim()

                val isQuestion = isQuestionText(trimmed, lastClause)
                val isExclamation = !isQuestion && (
                    exclamationMarkers.any { trimmed == it || trimmed.startsWith("$it ") || lastClause == it || lastClause.startsWith("$it ") } ||
                        soloGreetingExclamations.any { trimmed == it }
                    )

                text = when {
                    isQuestion -> "$text؟"
                    isExclamation -> "$text!"
                    wordCount >= 2 -> "$text."
                    else -> text
                }
                if (text != beforePunct) punctFixes++
            }

            // Final cleanup: no spaces before punctuation, no duplicate/mixed marks
            text = collapseDuplicatePunctuation(
                text
                    .replace(Regex("\\s+([،؛؟!.:])"), "$1")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
            )

            if (text != beforePunct && punctFixes == 0) {
                punctFixes = 1
            }
            if (punctFixes > 0) {
                changes.add("ضبط علامات الترقيم والأسئلة")
            }
        }

        return RefinementResult(
            original = original,
            refined = text,
            taaMarbutaFixes = taaFixes,
            punctuationAdded = punctFixes,
            changes = changes
        )
    }

    /**
     * Context-aware dictation refinement for live voice input:
     * - Applies numbers, Taa Marbuta allow-list, and English brands.
     * - Inserts Arabic commas (،) at real short pauses detected mid-session via [pauseAnchors].
     * - Adds (؟) for questions/inquiries, (!) for exclamations, and (.) ONLY when the idea looks complete.
     * - NEVER slaps a period on an incomplete/cut-off clause (e.g. ending in بدي / عشان / بس / في / و / اللي...).
     */
    fun refineDictationUtterance(
        rawInput: String,
        allowedTaaMarbutaWords: Set<String> = TaaMarbutaStore.defaultWordsSorted().toSet(),
        fixTaaMarbuta: Boolean = true,
        addPunctuation: Boolean = true,
        applySpokenPunctuationCommands: Boolean = addPunctuation,
        applySpokenEmojiCommands: Boolean = false,
        convertEnglishBrands: Boolean = true,
        convertSpokenNumbers: Boolean = true,
        pauseAnchors: List<String> = emptyList()
    ): RefinementResult {
        val base = refine(
            rawInput = rawInput,
            allowedTaaMarbutaWords = allowedTaaMarbutaWords,
            fixTaaMarbuta = fixTaaMarbuta,
            addPunctuation = false,
            convertEnglishBrands = convertEnglishBrands,
            convertSpokenNumbers = convertSpokenNumbers
        )
        if (base.refined.isBlank()) return base

        var text = base.refined
        var punctFixes = 0
        val changes = base.changes.toMutableList()

        // Step 1: Explicit spoken punctuation commands (independent: works with auto-punctuation ON or OFF!)
        val explicitDotMarker = "\uE001"
        if (applySpokenPunctuationCommands) {
            val withSpokenPunct = ArabicPunctuationEngine.applySpokenPunctuationCommands(
                input = text,
                periodReplacement = if (addPunctuation) explicitDotMarker else "."
            )
            if (withSpokenPunct != text) {
                text = withSpokenPunct
                punctFixes++
                changes.add("أوامر ترقيم منطوقة")
            }
        }

        // Step 2: Explicit spoken emoji commands (independent toggle!)
        var emojiPickerTitle: String? = null
        var emojiPickerEntries: List<SpokenEmojiEntry> = emptyList()
        if (applySpokenEmojiCommands) {
            val emojiResult = SpokenEmojiEngine.processDictation(text)
            if (emojiResult.text != text) {
                text = emojiResult.text
                changes.add("أوامر إيموجي منطوقة")
            }
            if (emojiResult.shouldOpenPicker) {
                emojiPickerTitle = emojiResult.pickerCategoryTitle
                emojiPickerEntries = emojiResult.pickerEntries
                changes.add("قائمة إيموجي: ${emojiResult.pickerCategoryTitle}")
            }
        }

        // If the entire utterance was just a category trigger (e.g., "حط لي ضحك"), return empty text + picker!
        if (text.isBlank()) {
            return RefinementResult(
                original = base.original,
                refined = "",
                taaMarbutaFixes = base.taaMarbutaFixes,
                punctuationAdded = punctFixes,
                changes = changes,
                emojiPickerTitle = emojiPickerTitle,
                emojiPickerEntries = emojiPickerEntries
            )
        }

        // If auto-punctuation is OFF, return right here preserving spoken punctuation & emojis cleanly!
        if (!addPunctuation) {
            return RefinementResult(
                original = base.original,
                refined = text,
                taaMarbutaFixes = base.taaMarbutaFixes,
                punctuationAdded = punctFixes,
                changes = changes,
                emojiPickerTitle = emojiPickerTitle,
                emojiPickerEntries = emojiPickerEntries
            )
        }

        // Step 3: Auto-punctuation (pause commas, stray period repair, smart closing marks)
        // Explicit spoken periods stay protected so repairStrayPeriods never overrides them.
        if (pauseAnchors.isNotEmpty()) {
            val (withPauses, pauseCount) = applyPauseCommas(text, pauseAnchors)
            if (pauseCount > 0) {
                text = withPauses
                punctFixes += pauseCount
                changes.add("فاصلة عند التوقف القصير ($pauseCount)")
            }
        }

        val (repaired, strayFixes) = repairStrayPeriods(text)
        if (strayFixes > 0) {
            text = repaired
            punctFixes += strayFixes
        }

        // Restore explicitly spoken periods before final line-by-line punctuation polish
        text = text.replace(explicitDotMarker, ".")

        val lines = text.split('\n')
        val polishedLines = lines.map { rawLine ->
            if (rawLine.isBlank()) {
                ""
            } else {
                val allowPeriod = !isIncompleteClause(rawLine) && !SpokenEmojiEngine.endsWithEmoji(rawLine)
                val (punctuated, added) = punctuateParagraph(rawLine, allowFinalPeriod = allowPeriod)
                punctFixes += added
                ArabicPunctuationEngine.punctuate(punctuated, allowFinalPeriod = allowPeriod, applySpokenCommands = false)
            }
        }
        text = polishedLines.joinToString("\n")

        if (punctFixes > 0) {
            changes.add("ضبط علامات الترقيم والسياق")
        }

        return RefinementResult(
            original = base.original,
            refined = text,
            taaMarbutaFixes = base.taaMarbutaFixes,
            punctuationAdded = punctFixes,
            changes = changes,
            emojiPickerTitle = emojiPickerTitle,
            emojiPickerEntries = emojiPickerEntries
        )
    }

    /**
     * Full-field smart repair for the «تصحيح ذكي» button:
     * - ALWAYS strips/fixes stray periods inside incomplete Palestinian/Arabic ideas.
     * - Optionally applies numbers, Taa Marbuta allow-list, and English brands.
     * - Re-punctuates multi-sentence text using full question/inquiry/exclamation/idea context.
     */
    fun smartFixFullText(
        rawInput: String,
        allowedTaaMarbutaWords: Set<String> = TaaMarbutaStore.defaultWordsSorted().toSet(),
        fixTaaMarbuta: Boolean = true,
        convertEnglishBrands: Boolean = true,
        convertSpokenNumbers: Boolean = true
    ): RefinementResult {
        if (rawInput.isBlank()) {
            return RefinementResult(rawInput, rawInput, 0, 0, emptyList())
        }

        val changes = mutableListOf<String>()
        var strayRemoved = 0
        var taaFixes = 0
        var punctFixes = 0

        val lines = rawInput.split('\n')
        val processedLines = lines.map { rawLine ->
            val trimmedLine = rawLine.trim()
            if (trimmedLine.isEmpty()) return@map ""

            val (repaired, sFixes) = repairStrayPeriods(trimmedLine)
            strayRemoved += sFixes

            val wordFixed = refine(
                rawInput = repaired,
                allowedTaaMarbutaWords = allowedTaaMarbutaWords,
                fixTaaMarbuta = fixTaaMarbuta,
                addPunctuation = false,
                convertEnglishBrands = convertEnglishBrands,
                convertSpokenNumbers = convertSpokenNumbers
            )
            taaFixes += wordFixed.taaMarbutaFixes

            val trailingIncomplete = isIncompleteClause(wordFixed.refined)
            val (punctuated, pAdded) = punctuateParagraph(wordFixed.refined, allowFinalPeriod = !trailingIncomplete)
            val polished = ArabicPunctuationEngine.punctuate(punctuated, allowFinalPeriod = !trailingIncomplete, applySpokenCommands = false)
            punctFixes += pAdded
            polished
        }

        val finalOutput = processedLines.joinToString("\n")
        if (strayRemoved > 0) changes.add("إزالة/تصحيح $strayRemoved نقطة زائدة")
        if (taaFixes > 0) changes.add("تصحيح $taaFixes كلمة بالتاء المربوطة")
        if (punctFixes > 0) changes.add("ضبط علامات الترقيم والأسئلة")

        return RefinementResult(
            original = rawInput,
            refined = finalOutput,
            taaMarbutaFixes = taaFixes,
            punctuationAdded = strayRemoved + punctFixes,
            changes = changes
        )
    }

    /**
     * Adds Arabic punctuation (، . ؟ !) across an entire multi-sentence dictated text
     * and fixes stray mid-idea periods, WITHOUT modifying words, Taa Marbuta spelling,
     * numbers, or brand names.
     */
    fun punctuateFullText(rawInput: String): RefinementResult {
        if (rawInput.isBlank()) {
            return RefinementResult(rawInput, rawInput, 0, 0, emptyList())
        }

        val lines = rawInput.split('\n')
        var totalPunctAdded = 0
        val processedLines = lines.map { line ->
            val trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) {
                ""
            } else {
                val (repaired, strayFixes) = repairStrayPeriods(trimmedLine)
                val incomplete = isIncompleteClause(repaired)
                val (punctuated, added) = punctuateParagraph(repaired, allowFinalPeriod = !incomplete)
                val polished = ArabicPunctuationEngine.punctuate(punctuated, allowFinalPeriod = !incomplete, applySpokenCommands = false)
                totalPunctAdded += strayFixes + added
                polished
            }
        }

        val finalOutput = processedLines.joinToString("\n")
        val changes = if (totalPunctAdded > 0) {
            listOf("إضافة وتصحيح علامات الترقيم ($totalPunctAdded)")
        } else {
            emptyList()
        }
        return RefinementResult(
            original = rawInput,
            refined = finalOutput,
            taaMarbutaFixes = 0,
            punctuationAdded = totalPunctAdded,
            changes = changes
        )
    }

    /**
     * Returns true when [raw] ends mid-idea (e.g. dangling preposition/connector/verb like "بدي" or "عشان"),
     * so we must NOT place a period there when the microphone stops early.
     */
    fun isIncompleteClause(raw: String): Boolean {
        val cleaned = raw.trim().trimEnd('.', '،', '؛', ':').trim()
        if (cleaned.isEmpty()) return false
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        val last = words.last().trim('"', '\'', '«', '»', '(', ')')
        if (last in danglingEndWords) return true

        // Short filler/opener alone (e.g. "بصراحة", "على فكرة", "المهم") is incomplete
        val lowerJoined = words.joinToString(" ")
        if (words.size <= 2 && lowerJoined in listOf("على فكرة", "ع كل حال", "على كل حال", "عشان هيك", "علشان هيك", "مشان هيك", "يعني مثلا", "زي ما")) {
            return true
        }
        // Dangling two-word Palestinian lead-in
        if (words.size >= 2) {
            val lastTwo = "${words[words.size - 2]} $last"
            if (lastTwo in setOf("بدي أقول", "بدي اقول", "عشان هيك", "زي ما", "مثل ما", "بعد ما", "قبل ما", "لحد ما", "أول ما", "اول ما", "في حال", "مع إنو", "مع انو", "مع إنه", "مع انه")) {
                return true
            }
        }
        return false
    }

    /**
     * Returns true when [raw] starts as a continuation of a previous Palestinian/Arabic idea
     * (e.g. "بس...", "عشان...", "لأنه...", "اللي...", "وكمان...", "ومع هيك...").
     */
    fun isContinuationClause(raw: String): Boolean {
        val trimmed = raw.trim().trimStart('"', '\'', '«', '»', '(').trim()
        if (trimmed.isEmpty()) return false
        if (continuationStartPhrases.any { trimmed == it || trimmed.startsWith("$it ") }) {
            return true
        }
        val firstWord = trimmed.split(Regex("\\s+")).firstOrNull()?.trimEnd('،', '.', '؟', '!', '؛', ':').orEmpty()
        return firstWord in continuationStartWords
    }

    /**
     * Inserts Arabic commas (،) at pause boundaries reported by SpeechController while keeping
     * Google's more accurate final transcript wording and avoiding commas after dangling words.
     */
    fun applyPauseCommas(text: String, pauseAnchors: List<String>): Pair<String, Int> {
        var result = text
        var inserted = 0
        for (anchor in pauseAnchors) {
            val anchorWords = anchor.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (anchorWords.isEmpty()) continue
            val lastAnchorWord = anchorWords.last()
            if (lastAnchorWord in danglingEndWords) continue

            val pattern = anchorWords.joinToString("\\s+") { Regex.escape(it) }
            val regex = Regex("(?<![$AR])($pattern)(?=\\s+[$AR])")
            val m = regex.find(result) ?: continue
            val endPos = m.range.last + 1
            // Skip if punctuation already sits at this pause boundary
            if (endPos < result.length && isPunctuation(result[endPos])) continue
            // Ensure the next word isn't already a continuation tag handled separately
            val nextWord = result.substring(endPos).trimStart().split(Regex("\\s+")).firstOrNull().orEmpty()
            if (nextWord.isEmpty() || nextWord.first().let { isPunctuation(it) }) continue

            result = result.substring(0, endPos) + "،" + result.substring(endPos)
            inserted++
        }
        return result to inserted
    }

    /**
     * Repairs stray periods placed inside the middle of an incomplete Palestinian/Arabic idea.
     * - Removes `.` after dangling words (e.g. "أنا بدي. أروح" -> "أنا بدي أروح").
     * - Turns `.` before continuations/connectors/tags into `، ` (e.g. "حلوة. بس غالية" -> "حلوة، بس غالية").
     * - Turns `.` after standalone opening greetings/fillers into `، ` (e.g. "مرحبا. كيف حالك" -> "مرحبا، كيف حالك").
     * - Merges a stray `.` right before a short 1-2 word tail of a question (e.g. "وين رايح. بكرة" -> "وين رايح بكرة؟").
     */
    fun repairStrayPeriods(input: String): Pair<String, Int> {
        if (!input.contains('.')) return input to 0

        var text = input.replace(Regex("[ \\t]+"), " ").trim()
        var fixes = 0

        // Match single periods NOT part of decimals (3.5) and NOT part of ellipsis (...)
        val periodRegex = Regex("(?<![0-9.])\\.(?![0-9.])")
        val matches = periodRegex.findAll(text).toList().asReversed()

        for (m in matches) {
            val dotIdx = m.range.first
            val before = text.substring(0, dotIdx).trimEnd()
            val after = text.substring(dotIdx + 1).trimStart()
            if (before.isEmpty() || after.isEmpty()) continue

            val beforeClause = before.substringAfterLast('.').substringAfterLast('؟').substringAfterLast('!').trim()
            val beforeWords = beforeClause.split(Regex("\\s+")).filter { it.isNotBlank() }
            val lastWord = beforeWords.lastOrNull()?.trimEnd('،', '؛', ':').orEmpty()

            val afterFirstSentence = after.substringBefore('.').substringBefore('؟').substringBefore('!').trim()
            val afterWords = afterFirstSentence.split(Regex("\\s+")).filter { it.isNotBlank() }
            val firstAfter = afterWords.firstOrNull()?.trimEnd('،', '؛', ':').orEmpty()

            val replacement: String? = when {
                // Case A: Dangling word before period -> delete stray period completely!
                lastWord in danglingEndWords || isIncompleteClause(beforeClause) -> " "

                // Case B: Continuation word/phrase right after period -> turn period into Arabic comma!
                isContinuationClause(afterFirstSentence) -> "، "

                // Case C: Trailing Palestinian question tag after period ("الحل سهل. مش هيك")
                endQuestionTags.any { tag ->
                    afterFirstSentence == tag || afterFirstSentence.startsWith("$tag ")
                } -> "، "

                // Case D: Greeting/filler followed by period ("مرحبا. كيف حالك", "يعطيك العافية. بدي أسألك")
                openingGreetings.any { g -> beforeClause == g } -> "، "

                // Case E: Question split before a 1-2 word time/place tail ("وين رايح. بكرة", "شو صار. مبارح")
                afterWords.size in 1..2 &&
                    questionStarters.any { beforeClause.startsWith(it) } &&
                    !isQuestionText(afterFirstSentence, afterFirstSentence) &&
                    openingGreetings.none { afterFirstSentence.startsWith(it) } &&
                    firstAfter !in setOf("أنا", "انا", "إحنا", "احنا", "هو", "هي") -> " "

                else -> null
            }

            if (replacement != null) {
                val trimBefore = text.substring(0, dotIdx).trimEnd()
                val trimAfter = text.substring(dotIdx + 1).trimStart()
                text = "$trimBefore$replacement$trimAfter"
                fixes++
            }
        }

        if (fixes > 0) {
            text = collapseDuplicatePunctuation(
                text
                    .replace(Regex("\\s+([،؛؟!.:])"), "$1")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
            )
        }
        return text to fixes
    }

    private fun punctuateParagraph(paragraph: String, allowFinalPeriod: Boolean = true): Pair<String, Int> {
        var text = paragraph
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("([$AR])\\s*,"), "$1،")
            .replace(Regex("([$AR])\\s*\\?"), "$1؟")
            .replace(Regex("([$AR])\\s*;"), "$1؛")
            .trim()
        text = collapseDuplicatePunctuation(text)

        if (!hasArabicLetterRegex.containsMatchIn(text) && !text.contains(Regex("[A-Za-z]"))) {
            return text to 0
        }

        // Preserve any already-punctuated sentence boundaries (split keeping terminator)
        val segments = splitPreservingSentenceEndings(text)
        var added = 0
        val rebuilt = mutableListOf<String>()

        for ((rawSeg, existingEnd) in segments) {
            val cleanedSeg = rawSeg.trim()
            if (cleanedSeg.isEmpty()) continue

            if (existingEnd.isNotEmpty()) {
                // Existing sentence already has . / ؟ / ! — add internal commas if missing, preserve terminator
                val res = punctuateSingleClause(cleanedSeg, forceEndPunctuation = false)
                added += res.second
                rebuilt.add("${res.first}$existingEnd")
            } else {
                // Unpunctuated run: split into natural sub-sentences first
                val subClauses = splitUnpunctuatedArabicClauses(cleanedSeg)
                for ((subIdx, sub) in subClauses.withIndex()) {
                    val trimmedSub = sub.trim()
                    if (trimmedSub.isEmpty()) continue
                    val isLastSub = subIdx == subClauses.lastIndex
                    val subIncomplete = isIncompleteClause(trimmedSub)
                    val shouldEnd = when {
                        !isLastSub && !subIncomplete -> true
                        isLastSub && !allowFinalPeriod -> false
                        isLastSub && subIncomplete -> false
                        else -> subClauses.size > 1 ||
                            trimmedSub.split(" ").count { it.isNotBlank() } >= 2 ||
                            isQuestionText(trimmedSub, trimmedSub.substringAfterLast('،').trim())
                    }
                    val res = punctuateSingleClause(trimmedSub, forceEndPunctuation = shouldEnd)
                    added += res.second
                    rebuilt.add(res.first)
                }
            }
        }

        var result = rebuilt.joinToString(" ")
        result = collapseDuplicatePunctuation(
            result
                .replace(Regex("\\s+([،؛؟!.:])"), "$1")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
        )
        if (result != paragraph && added == 0) added = 1
        return result to added
    }

    private fun splitPreservingSentenceEndings(text: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val regex = Regex("([^.؟!]+?)([.؟!]+|$)")
        for (m in regex.findAll(text)) {
            val body = m.groupValues[1].trim()
            val end = m.groupValues[2].trim()
            if (body.isNotEmpty()) {
                result.add(body to end)
            }
        }
        return result
    }

    private val clauseNonBreakPrevWords = setOf(
        "و", "ف", "في", "من", "على", "عن", "إلى", "الى", "مع", "بس", "لكن", "ولكن",
        "لأنه", "لانه", "لأنو", "لانو", "لأنها", "لانها", "عشان", "علشان", "إن", "ان", "أن",
        "لو", "إذا", "اذا", "اللي", "الي", "مش", "ما", "لا", "بدي", "بدك", "بدنا", "بدو",
        "أعرف", "اعرف", "بعرف", "عارف", "أقول", "اقول", "بقول", "بقولك", "أشوف", "اشوف",
        "أسأل", "اسأل", "اسألك", "أسألك", "سألت", "حكيت", "قال", "قالت", "يعني", "ولا", "يا"
    )

    private val freshGreetingBreakPhrases = listOf(
        "السلام عليكم ورحمة الله وبركاته",
        "السلام عليكم ورحمة الله",
        "السلام عليكم",
        "سلام عليكم",
        "يعطيك العافية",
        "يعطيك العافيه",
        "صباح الخير",
        "صباح النور",
        "مساء الخير",
        "مساء النور",
        "أهلا وسهلا",
        "اهلا وسهلا",
        "يا هلا",
        "مرحبا"
    )

    private val freshQuestionBreakPhrases = listOf(
        "كيف حالك", "كيف أمورك", "كيف امورك", "كيفك", "شو أخبارك", "شو اخبارك", "شو رأيك", "شو رايك",
        "شو صار", "شو بدك", "شو بتعمل", "شو قصة", "شو الحل", "شو نعمل",
        "وين رايح", "وين صرت", "وين أنت", "وين انت", "من وين", "لوين رايح",
        "متى جاي", "متى بتوصل", "إمتى بتيجي", "امتى بتيجي", "قديش الساعة", "كم الساعة", "قديش سعر",
        "هل عندك", "هل ممكن", "بينفع", "بزبط", "ليش تأخرت", "ليش ما", "مين قال", "عندك وقت",
        "بدي أسألك", "بدي اسألك", "ممكن أسألك", "ممكن اسألك", "حبيت أستفسر", "حبيت استفسر"
    )

    private val freshTransitionBreakWords = setOf(
        "المهم", "أولا", "أولاً", "ثانيا", "ثانياً", "أخيرا", "أخيراً",
        "وبالنسبة", "بصراحة", "الصراحة", "طيب", "اسمع"
    )

    private fun splitUnpunctuatedArabicClauses(text: String): List<String> {
        val words = text.split(" ").filter { it.isNotBlank() }
        if (words.size < 4) return listOf(text)

        val breakIndices = mutableSetOf<Int>()

        for (i in 3 until words.size) {
            val prevClean = words[i - 1].trimEnd('،', '؛', ':')
            if (prevClean in clauseNonBreakPrevWords || words[i - 1].endsWith('،')) continue

            // Check multi-word fresh greetings
            val tail = words.subList(i, minOf(words.size, i + 5)).joinToString(" ")
            val startsFreshGreeting = freshGreetingBreakPhrases.any { tail == it || tail.startsWith("$it ") }
            if (startsFreshGreeting) {
                breakIndices.add(i)
                continue
            }

            // Check multi-word fresh independent questions
            val startsFreshQuestion = freshQuestionBreakPhrases.any { tail == it || tail.startsWith("$it ") }
            if (startsFreshQuestion) {
                breakIndices.add(i)
                continue
            }

            // Check strong transition markers when preceded by a long enough clause
            val currClean = words[i].trimEnd('،', '؛', ':')
            if (i >= 5 && currClean in freshTransitionBreakWords) {
                breakIndices.add(i)
                continue
            }
        }

        if (breakIndices.isEmpty()) return listOf(text)

        val clauses = mutableListOf<String>()
        var start = 0
        for (idx in breakIndices.sorted()) {
            if (idx - start >= 2) {
                clauses.add(words.subList(start, idx).joinToString(" "))
                start = idx
            }
        }
        if (start < words.size) {
            clauses.add(words.subList(start, words.size).joinToString(" "))
        }
        return clauses
    }

    private fun punctuateSingleClause(input: String, forceEndPunctuation: Boolean): Pair<String, Int> {
        var text = input.trim()
        val before = text
        var punctFixes = 0

        // 1. Add a natural comma after an opening greeting/filler when followed by a clause
        for (greeting in openingGreetings) {
            val pattern = Regex("^($greeting)\\s+(\\S+)")
            val m = pattern.find(text)
            if (m != null && !text.startsWith("$greeting،") && !text.startsWith("$greeting,")) {
                val rest = text.substring(m.groupValues[1].length).trimStart()
                val restWordCount = rest.split(" ").count { it.isNotBlank() }
                if (restWordCount >= 2 && !isPunctuation(rest.first())) {
                    val firstRest = m.groupValues[2]
                    if (firstRest !in setOf("عليك", "عليكم", "يا", "أخي", "حبيبي", "صديقي")) {
                        text = "${m.groupValues[1]}، $rest"
                        punctFixes++
                        break
                    }
                }
            }
        }

        // 2. Add a comma before a trailing question tag (e.g., "الحل سهل، مش هيك؟")
        for (tag in listOf("مش هيك", "ولا لأ", "ولا لا", "ولا شو")) {
            val tagRegex = Regex("(?<=\\S)\\s+($tag)([؟.!]?)$")
            val m = tagRegex.find(text)
            if (m != null) {
                val idxBefore = m.range.first
                if (idxBefore > 0 && !isPunctuation(text[idxBefore - 1]) && text.substring(0, idxBefore).split(" ").size >= 2) {
                    text = text.substring(0, idxBefore) + "، " + m.groupValues[1] + m.groupValues[2]
                    punctFixes++
                    break
                }
            }
        }

        // 3. Mid-sentence phrase & word connectors (never after every word!)
        val rawWords = text.split(" ").filter { it.isNotBlank() }
        if (rawWords.size >= 5) {
            for (phrase in phraseConnectors) {
                val regex = Regex("(?<=\\S)\\s+(?=($phrase)(\\s|$))")
                text = regex.replace(text) { mr ->
                    val idx = mr.range.first
                    if (idx > 0 && !isPunctuation(text[idx - 1]) && idx >= 6) {
                        punctFixes++
                        "، "
                    } else {
                        mr.value
                    }
                }
            }

            val words = text.split(" ").toMutableList()
            var wordsSinceLastComma = 0
            for (i in words.indices) {
                val w = words[i]
                if (w.endsWith('،') || w.endsWith('.') || w.endsWith('؟') || w.endsWith('!') || w.endsWith('؛')) {
                    wordsSinceLastComma = 0
                    continue
                }
                wordsSinceLastComma++
                val clean = w.trimEnd('،', '.', '؟', '!', '؛', ':')
                if (i >= 2 && i <= words.size - 2 && wordsSinceLastComma >= 3 && clean in commaConnectors) {
                    val prev = words[i - 1]
                    if (prev.isNotEmpty() && !isPunctuation(prev.last())) {
                        words[i - 1] = "$prev،"
                        wordsSinceLastComma = 1
                        punctFixes++
                    }
                }
            }
            text = words.joinToString(" ")
        }

        // 4. Smart closing punctuation (question / exclamation / period)
        text = collapseDuplicatePunctuation(text)
        if (forceEndPunctuation && text.isNotEmpty() && !isPunctuation(text.last()) && !SpokenEmojiEngine.endsWithEmoji(text)) {
            val trimmed = text.trimStart()
            val wordCount = trimmed.split(" ").count { it.isNotBlank() }
            val lastClause = trimmed.substringAfterLast('،').trim()
            val isQuestion = isQuestionText(trimmed, lastClause)
            val isExclamation = !isQuestion && (
                exclamationMarkers.any { trimmed == it || trimmed.startsWith("$it ") || lastClause == it || lastClause.startsWith("$it ") } ||
                    soloGreetingExclamations.any { trimmed == it }
                )

            text = when {
                isQuestion -> "$text؟"
                isExclamation -> "$text!"
                wordCount >= 2 -> "$text."
                else -> text
            }
            if (text != before) punctFixes++
        }

        return text to punctFixes
    }

    private fun isQuestionText(fullText: String, lastClause: String): Boolean {
        // Explicit question tags at the end
        if (endQuestionTags.any { tag ->
                fullText.endsWith(" $tag") || lastClause == tag || lastClause.endsWith(" $tag")
            }
        ) {
            return true
        }
        // Indirect Palestinian inquiry phrases ("بدي أسألك عن...", "حبيت أستفسر...", "ممكن تقولي متى...")
        if (inquiryLeadPhrases.any { fullText.startsWith(it) || lastClause.startsWith(it) }) {
            return true
        }
        // Starts with a question word (either whole sentence or final clause after comma)
        if (questionStarters.any { fullText.startsWith(it) || lastClause.startsWith(it) }) {
            // Avoid turning declarative "وصلت البيت." / "خلصت الشغل." / "صرت جاهز." into questions!
            if ((fullText.startsWith("وصلت ") || fullText.startsWith("خلصت ") || fullText.startsWith("صرت ")) &&
                !embeddedQuestionPatterns.any { it.containsMatchIn(fullText) } &&
                !fullText.endsWith("؟")
            ) {
                return false
            }
            // Avoid turning "عندي سؤال" alone vs "عندي سيارة." (only "عندي سؤال/استفسار" is in questionStarters)
            if ((fullText.startsWith("بدي أعرف") || fullText.startsWith("بدي اعرف")) &&
                !embeddedQuestionPatterns.any { it.containsMatchIn(fullText) }
            ) {
                return false
            }
            return true
        }
        // Single-word Palestinian questions (e.g. "شو", "وين", "ليش", "كيف", "قديش", "عنجد", "معقول")
        val singleWordQuestions = setOf(
            "شو", "إيش", "ايش", "وين", "لوين", "كيف", "كيفك", "ليش", "ليه",
            "قديش", "أكم", "اكم", "متى", "إمتى", "امتى", "مين", "عنجد", "منجد", "معقول", "جد",
            "صحيح", "مزبوط", "بينفع", "بزبط", "جاهز"
        )
        if (fullText in singleWordQuestions || lastClause in singleWordQuestions) {
            return true
        }
        // Vocative or greeting followed by an embedded question (e.g., "يا زلمه وين رايح", "أبو أحمد شو صار")
        if (embeddedQuestionPatterns.any { it.containsMatchIn(lastClause) }) {
            val declarativeQuestionBlockers = listOf(
                "ما بعرف ", "مش عارف ", "لا أعرف ", "ما بعرفش ", "بقولك ", "خبرني عن ",
                "بسبب ", "لما ", "حين ", "اللي ", "الي ", "مش مهم "
            )
            if (declarativeQuestionBlockers.any { fullText.startsWith(it) || lastClause.startsWith(it) }) {
                return false
            }
            return true
        }
        return false
    }

    private fun convertSingleEnglishBrand(word: String): String {
        singleWordEnglishTerms[word]?.let { return it }

        // Handle definite article attached to brand (e.g., الواتساب -> WhatsApp, السامسونج -> Samsung)
        if (word.startsWith("ال") && word.length > 3) {
            val bare = word.removePrefix("ال")
            singleWordEnglishTerms[bare]?.let { return it }
        }
        // Handle conjunction/preposition + optional article (e.g., والواتساب -> وWhatsApp? Keep spaced Arabic preposition!)
        val prefMatch = Regex("^(وال|فال|بال|كال|لل)").find(word)
        if (prefMatch != null) {
            val pref = prefMatch.value.first()
            val bare = word.removeRange(prefMatch.range)
            singleWordEnglishTerms[bare]?.let { return "$pref $it" }
        }
        val simplePref = Regex("^(و|ب|ف|ل)").find(word)
        if (simplePref != null && word.length >= 4) {
            val bare = word.removeRange(simplePref.range)
            singleWordEnglishTerms[bare]?.let { return "${simplePref.value} $it" }
        }
        return word
    }

    private fun fixWordFromAllowList(word: String, allowList: Set<String>): String {
        if (word.length < 2 || !word.endsWith('ه')) return word

        val candidateWithTaa = word.dropLast(1) + 'ة'
        if (candidateWithTaa in allowList) {
            return candidateWithTaa
        }

        val defMatch = definitePrefixRegex.find(candidateWithTaa)
        if (defMatch != null) {
            val bare = candidateWithTaa.removeRange(defMatch.range)
            val minLen = if (defMatch.value.endsWith("ال") || defMatch.value.endsWith("لل")) 2 else 3
            if (bare.length >= minLen && bare in allowList) {
                return candidateWithTaa
            }
        }

        val simpleMatch = simplePrefixRegex.find(candidateWithTaa)
        if (simpleMatch != null) {
            val bare = candidateWithTaa.removeRange(simpleMatch.range)
            if (bare.length >= 3 && bare in allowList) {
                return candidateWithTaa
            }
        }

        return word
    }

    private fun collapseDuplicatePunctuation(input: String): String {
        return input
            .replace(Regex("،{2,}"), "،")
            .replace(Regex("؟{2,}"), "؟")
            .replace(Regex("!{2,}"), "!")
            .replace(Regex("؛{2,}"), "؛")
            .replace(Regex(":{2,}"), ":")
            .replace(Regex("(?<!\\.)\\.{2}(?!\\.)"), ".")
            .replace(Regex("\\.{4,}"), "…")
            .replace(Regex("،\\s*([.؟!؛:])"), "$1")
            .replace(Regex("([؟!])\\s*\\."), "$1")
            .replace(Regex("\\.\\s*([؟!])"), "$1")
    }

    private fun convertArabicNumbersToEnglishDigits(input: String): String {
        return SpokenNumberConverter.convert(input)
    }

    private fun isPunctuation(ch: Char): Boolean =
        ch == '،' || ch == '؛' || ch == '؟' || ch == '!' || ch == '.' || ch == ':' || ch == ',' || ch == '?' || ch == '…'
}
