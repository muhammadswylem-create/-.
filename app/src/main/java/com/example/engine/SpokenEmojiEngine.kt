package com.example.engine

data class SpokenEmojiEntry(
    val emoji: String,
    val nameAr: String,
    val primaryPhrase: String,
    val aliases: List<String> = emptyList(),
    /**
     * When true and multi-word, the phrase can convert directly in the middle of a sentence
     * (e.g., "قلب أحمر", "وجه مبتسم", "علامة صح").
     * Single everyday words (e.g., "باذنجان", "نار", "تفاح", "لايك") convert ONLY when preceded
     * by an explicit trigger keyword ("رمز تعبيري", "الرمز التعبيري", "ايموجي", "إيموجي", "حط رمز").
     */
    val allowInlineWithoutPrefix: Boolean = false
) {
    val allPhrases: List<String>
        get() = listOf(primaryPhrase) + aliases
}

data class SpokenEmojiCategory(
    val id: String,
    val titleAr: String,
    val pickerKeywords: List<String>,
    val entries: List<SpokenEmojiEntry>
)

data class SpokenEmojiResult(
    val text: String,
    val pickerCategoryTitle: String? = null,
    val pickerEntries: List<SpokenEmojiEntry> = emptyList()
) {
    val shouldOpenPicker: Boolean
        get() = pickerEntries.isNotEmpty() && !pickerCategoryTitle.isNullOrBlank()
}

/**
 * Comprehensive Arabic spoken-emoji catalog & two-mode command engine (MSA & Palestinian colloquial).
 *
 * Two-mode trigger system centered on the SINGLE unified password «حط لي» (or STT-joined «حطلي»):
 * 1. Exact emoji name (e.g., «حط لي قلب أحمر», «حط لي قلب أبيض», «حط لي باذنجان»):
 *    commits the emoji directly.
 * 2. Category title (e.g., «حط لي ضحك», «حط لي حركات اليد», «حط لي فواكه»,
 *    «حط لي خضروات», «حط لي طعام», «حط لي حيوانات», «حط لي قلوب»):
 *    does NOT print the command phrase; instead returns matching entries to display an in-keyboard
 *    dropdown picker so the user taps the exact emoji manually.
 *
 * STRICT: Without «حط لي» / «حطلي», NO emoji phrase is ever converted automatically.
 * Tolerates minor punctuation Google STT sometimes inserts right after «حط لي» or between
 * words of the emoji name (e.g., «حط لي. قلب. احمر» -> ❤️).
 */
object SpokenEmojiEngine {

    /** Single unified trigger password (tolerates STT joining as «حطلي»). */
    val triggerPrefixes: List<String> = listOf(
        "حط لي",
        "حطلي"
    )

    val categories: List<SpokenEmojiCategory> = listOf(
        SpokenEmojiCategory(
            id = "laugh_smile",
            titleAr = "الضحك والوجوه المبتسمة",
            pickerKeywords = listOf(
                "الضحك والوجوه المبتسمة", "الضحك والابتسام", "وجوه مبتسمة", "الوجوه المبتسمة",
                "وجوه ضاحكة", "الوجوه الضاحكة", "ابتسامات", "الابتسامات", "ابتسامة", "ابتسام",
                "ضحك", "الضحك", "فرح", "سعادة", "بسمة"
            ),
            entries = listOf(
                SpokenEmojiEntry("😂", "ضحك مع دموع", "ضحك مع دموع", listOf("دموع الفرح", "وجه ضاحك بدموع", "ضحكة بدموع", "هاها", "هها"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤣", "ضحك هستيري", "ضحك هستيري", listOf("ميت ضحك", "ضحك كثير", "فطس ضحك", "ضحك مايل"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😀", "ابتسامة عريضة", "ابتسامة عريضة", listOf("وجه بشوش", "مبتسم عريض"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😃", "وجه مبتسم بفرح", "وجه فرحان", listOf("مبتسم سعيد", "فرحان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😄", "وجه ضاحك سعيد", "وجه ضاحك", listOf("وجه سعيد", "ضاحك", "سعيد", "مبسوط"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😁", "ابتسامة أسنان", "ابتسامة اسنان", listOf("كشرة فرح", "ابتسامة كبيرة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😆", "يضحك بشدة", "يضحك بشدة", listOf("ضحكة قوية", "ضحكة عيون مغمضة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😅", "ابتسامة محرجة", "ابتسامة محرجة", listOf("ضحكة مع عرق", "ضحكة محرجة", "احراج"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙂", "ابتسامة خفيفة", "ابتسامة خفيفة", listOf("ابتسامة لطيفة", "وجه لطيف"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙃", "وجه مقلوب", "وجه مقلوب", listOf("مقلوب", "ابتسامة مقلوبة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😉", "غمزة", "غمزة", listOf("وجه يغمز", "يغمز"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("😊", "وجه مبتسم", "وجه مبتسم", listOf("ابتسامة خجولة", "مبتسم", "وجه خجول"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😌", "وجه مرتاح", "وجه مرتاح", listOf("مرتاح", "راحة بال"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😍", "عيون قلوب", "عيون قلوب", listOf("وجه بعيون قلوب", "قلوب بالعيون", "عاشق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥰", "وجه محب", "وجه محب", listOf("وجه كله قلوب", "حب كثير", "محب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😘", "قبلة بقلب", "قبلة بقلب", listOf("بوسة بقلب", "قبلة", "بوسة", "بوسه"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😗", "وجه يقبّل", "وجه يقبل", listOf("بوسة عادية"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😙", "قبلة بابتسامة", "قبلة بابتسامة", listOf("بوسة مبتسمة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😚", "قبلة بخجل", "قبلة بخجل", listOf("بوسة خجولة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😋", "وجه يتلذذ", "وجه يتلذذ", listOf("لذيذ", "زاكي", "يتلذذ"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😛", "وجه يخرج لسانه", "وجه بلسان", listOf("لسان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("😜", "غمزة بلسان", "غمزة بلسان", listOf("لسان وغمزة", "يمزح"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤪", "وجه مجنون", "وجه مجنون", listOf("مجنون مرح", "هبل"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😝", "لسان وضحك", "لسان وضحك", listOf("يضحك بلسان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😎", "نظارة شمس", "نظارة شمس", listOf("وجه بنظارة", "كول", "شياكة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤩", "عيون نجوم", "عيون نجوم", listOf("وجه منبهر", "مذهول", "منبهر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥳", "وجه احتفال", "وجه احتفال", listOf("حفلة وجه", "عيد سعيد وجه"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤗", "وجه يحضن", "وجه يحضن", listOf("حضن", "احضان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤭", "ضحكة مكتومة", "ضحكة مكتومة", listOf("يغطي فمه ضاحك", "خجل ضحك"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫣", "يختلس النظر", "يختلس النظر", listOf("يطل من بين اصابعه"), allowInlineWithoutPrefix = true)
            )
        ),
        SpokenEmojiCategory(
            id = "feelings_reactions",
            titleAr = "الوجوه التعبيرية والمشاعر",
            pickerKeywords = listOf(
                "الوجوه التعبيرية والمشاعر", "وجوه تعبيرية", "الوجوه التعبيرية",
                "وجوه", "الوجوه", "تعابير", "التعابير", "مشاعر", "المشاعر",
                "حزن", "الحزن", "بكاء", "البكاء", "غضب", "الغضب", "زعل", "خوف", "تعب"
            ),
            entries = listOf(
                SpokenEmojiEntry("😢", "وجه حزين", "وجه حزين", listOf("حزين", "دمعة", "دمعه", "زعلان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😭", "بكاء شديد", "بكاء شديد", listOf("بكي", "بكاء", "دموع كثير", "ميت بكي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😥", "حزين ومتعب", "حزين ومتعب", listOf("حزين بدمعة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😓", "عرق وتعب", "وجه متعرق", listOf("تعب وعرق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😰", "قلق وخوف", "وجه قلق", listOf("قلقان", "خايف"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😞", "خائب الأمل", "وجه محبط", listOf("محبط", "خيبات"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😔", "حزين ومنكسر", "وجه مهموم", listOf("مهموم", "تأمل حزين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😟", "وجه قلقان", "وجه متوتر", listOf("متوتر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("😕", "وجه محتار", "وجه محتار", listOf("محتار", "حيران"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙁", "وجه عابس", "وجه عابس", listOf("عابس", "مكشر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("☹️", "وجه حزين جدًا", "وجه حزين جدا", listOf("كشرة كبيرة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😣", "وجه متألم", "وجه متألم", listOf("متألم", "منضغط"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😫", "وجه منهك", "وجه منهك", listOf("منهك", "هلكان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😩", "وجه تعبان", "وجه تعبان", listOf("تعبان كثير", "زهقان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥺", "وجه ترجي", "وجه ترجي", listOf("متوسل", "عيون بريئة", "رجاء"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥹", "دموع تأثر", "دموع تأثر", listOf("عيون دامعة", "متأثر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😤", "ينفخ غضبًا", "بخار من الانف", listOf("منفعل", "زعلان ومقهور"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😠", "وجه متضايق", "وجه معصب", listOf("معصب", "متضايق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😡", "وجه غاضب", "وجه غاضب", listOf("غاضب", "غضبان", "عصبي", "احمر غاضب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤬", "غضب شديد وشتم", "غضب شديد", listOf("شتائم", "غاضب جدا"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😮", "وجه مندهش", "وجه مندهش", listOf("مندهش", "متفاجئ", "دهشة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😯", "وجه مذهول", "وجه ساكت مندهش", listOf("مستغرب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😲", "وجه مصدوم", "وجه مصدوم", listOf("مصدوم"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("😳", "محرج ومتفاجئ", "وجه محرج", listOf("خدود حمراء", "منصدم خجل"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤯", "انفجار رأس", "انفجار راس", listOf("انفجار رأس", "راسي انفجر", "مصدوم كثير"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😱", "صرخة خوف", "وجه يصرخ", listOf("خوف وصدمة", "صرخة رعب", "يا ويلي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤔", "وجه مفكر", "وجه مفكر", listOf("تفكير", "يفكر", "بفكر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤨", "يرفع حاجبه", "يرفع حاجبه", listOf("مستغرب بشك", "شك"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🧐", "وجه مدقق", "وجه مدقق", listOf("عدسة", "تدقيق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😐", "وجه محايد", "وجه محايد", listOf("بدون تعبير", "صفر تعبير"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😑", "وجه جامد", "وجه جامد", listOf("غير معبر", "لا تعليق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙄", "تدوير العيون", "تدوير العيون", listOf("عيون للاعلى", "ملل", "زهق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😏", "ابتسامة ساخرة", "ابتسامة ساخرة", listOf("ابتسامة مكر", "ساخر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😒", "غير مقتنع", "غير مقتنع", listOf("متذمر", "مليت"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥱", "يتثاءب", "يتثاءب", listOf("تثاؤب", "ملل ونعس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("😴", "وجه نعسان", "وجه نعسان", listOf("نعسان", "نايم", "نوم"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤤", "يسيل لعابه", "يسيل لعابه", listOf("يشتهي الاكل"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😵", "وجه دايخ", "وجه دايخ", listOf("دايخ", "دوخة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🤐", "فم مغلق بسحاب", "فم مغلق", listOf("سحاب فم", "لن اتكلم"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤫", "وجه صامت", "وجه صامت", listOf("اسكت", "صمت", "اشش", "سر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤥", "أنف طويل كذب", "انف طويل", listOf("كذاب", "بينوكيو"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("😇", "وجه ملاك", "وجه ملاك", listOf("وجه بريء", "ملاك", "بريء"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤒", "وجه مريض", "وجه مريض", listOf("مريض", "حرارة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤕", "رأس مضمد", "راس مضمد", listOf("مصاب", "ضمادة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤢", "غثيان", "وجه غثيان", listOf("غثيان", "قرف"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🤮", "تقيؤ", "يتقيأ", listOf("تقيؤ", "مقرف"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🤧", "عطس وزكام", "يعطس", listOf("زكام", "رشح", "منديل"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥵", "حر شديد", "حر شديد", listOf("شوب", "وجه حران"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥶", "برد شديد", "برد شديد", listOf("متجمد", "وجه بردان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫠", "وجه يذوب", "وجه يذوب", listOf("ذاب", "ذوبان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤡", "وجه مهرج", "مهرج", listOf("وجه مهرج"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("💀", "جمجمة", "جمجمة", listOf("موت ضحك جمجمة"), allowInlineWithoutPrefix = false)
            )
        ),
        SpokenEmojiCategory(
            id = "hands_gestures",
            titleAr = "حركات اليد والأصابع",
            pickerKeywords = listOf(
                "حركات اليد والأصابع", "حركات اليد والاصابع", "حركات اليد", "اشارات اليد", "إشارات اليد",
                "ايماءات اليد", "إيماءات اليد", "أصابع", "الأصابع", "اصابع", "الاصابع", "أصبع", "إصبع",
                "يدين", "اليدين", "يد", "اليد", "إيماءات", "ايماءات", "حركات", "الحركات", "إشارات", "اشارات"
            ),
            entries = listOf(
                SpokenEmojiEntry("👍", "إعجاب لايك", "لايك", listOf("ابهام لفوق", "إبهام لأعلى", "اعجاب", "موافق"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("👎", "عدم إعجاب", "ديسلايك", listOf("ابهام لتحت", "إبهام لأسفل", "غير موافق"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("👌", "إشارة تمام", "اوكي", listOf("أوكي", "مية مية", "مضبوط"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🤌", "أصابع مضمومة", "اصابع مضمومة", listOf("أصابع مضمومة", "شو بدك", "لحظة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤏", "إشارة قليل", "اصابع قليل", listOf("شوية", "قليل جدا"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("✌️", "علامة النصر", "علامة النصر", listOf("نصر", "علامة السلام", "اصبعين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤞", "أصابع متقاطعة", "اصابع متقاطعة", listOf("تمني الحظ", "إن شاء الله"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫰", "قلب صغير بالأصابع", "قلب بالاصابع", listOf("قلب باليد", "فرصة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤟", "إشارة أحبك", "اشارة احبك", listOf("احبك باليد"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤘", "إشارة روك", "اشارة روك", listOf("قرون يد"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤙", "إشارة اتصال", "اشارة اتصال", listOf("كلمني", "شاكا"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👈", "إشارة لليسار", "اشارة لليسار", listOf("اصبع يسار", "يسار"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👉", "إشارة لليمين", "اشارة لليمين", listOf("اصبع يمين", "يمين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👆", "إشارة للأعلى", "اشارة للاعلى", listOf("اصبع للاعلى", "فوق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👇", "إشارة للأسفل", "اشارة للاسفل", listOf("اصبع لتحت", "تحت"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("☝️", "إصبع واحد لأعلى", "اصبع واحد", listOf("إصبع واحد", "اصبع لفوق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫵", "إصبع يشير إليك", "اصبع يشير اليك", listOf("أنت", "انت"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🖕", "إصبع أوسط", "اصبع اوسط", listOf("إصبع أوسط"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("✋", "يد مرفوعة", "يد مرفوعة", listOf("كف مفتوح", "ستوب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤚", "ظهر اليد", "ظهر اليد", listOf("كف مرفوع"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🖐️", "خمس أصابع", "خمس اصابع", listOf("خمسة باليد", "كف خمسة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🖖", "تحية فولكان", "تحية فولكان", listOf("اصابع مفترقة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👋", "تلويح يد", "تلويح يد", listOf("تلويح", "باي", "مع السلامة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👏", "تصفيق", "تصفيق", listOf("زقفة", "صفقة", "برافو"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🙌", "رفع اليدين", "رفع اليدين", listOf("ارفع يديك", "يا سلام"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫶", "قلب باليدين", "قلب باليدين", listOf("يدين قلب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👐", "يدان مفتوحتان", "يدان مفتوحتان", listOf("كفين مفتوحين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤲", "دعاء بالكفين", "كفين دعاء", listOf("دعاء", "يارب", "آمين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙏", "شكر ودعاء", "يدين مضمومة", listOf("شكرا", "يسلمو"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤝", "مصافحة", "مصافحة", listOf("تصافح", "اتفاق"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("💪", "عضلات", "عضلات", listOf("يد قوية", "قوة", "بطل"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("👊", "قبضة أمامية", "قبضة", listOf("بوكس", "لكمة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("✊", "قبضة مرفوعة", "قبضة مرفوعة", listOf("يد مضمومة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤛", "قبضة يسار", "قبضة يسار", listOf("بوكس يسار"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤜", "قبضة يمين", "قبضة يمين", listOf("بوكس يمين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("✍️", "يد تكتب", "يد تكتب", listOf("كتابة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫡", "تحية عسكرية", "تحية عسكرية", listOf("سلام عسكري"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💅", "طلاء أظافر", "طلاء اظافر", listOf("مناكير"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤳", "يد سيلفي", "سيلفي", listOf("تصوير سيلفي"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫂", "عناق", "عناق", listOf("حضن كبير"), allowInlineWithoutPrefix = false)
            )
        ),
        SpokenEmojiCategory(
            id = "hearts_love",
            titleAr = "القلوب والورود",
            pickerKeywords = listOf(
                "القلوب والورود", "قلوب", "القلوب", "قلب", "القلب", "حب", "الحب",
                "ورود", "الورود", "ورد", "الورد", "زهور", "الزهور", "زهرة"
            ),
            entries = listOf(
                SpokenEmojiEntry("❤️", "قلب أحمر", "قلب أحمر", listOf("قلب احمر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🧡", "قلب برتقالي", "قلب برتقالي", listOf("قلب اورنج"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💛", "قلب أصفر", "قلب أصفر", listOf("قلب اصفر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💚", "قلب أخضر", "قلب أخضر", listOf("قلب اخضر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💙", "قلب أزرق", "قلب أزرق", listOf("قلب ازرق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💜", "قلب بنفسجي", "قلب بنفسجي", listOf("قلب موف"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🖤", "قلب أسود", "قلب أسود", listOf("قلب اسود"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤍", "قلب أبيض", "قلب أبيض", listOf("قلب ابيض"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🤎", "قلب بني", "قلب بني", listOf("قلب قهوي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🩷", "قلب وردي", "قلب وردي", listOf("قلب زهري", "قلب بينك"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🩵", "قلب سماوي", "قلب سماوي", listOf("قلب ازرق فاتح"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🩶", "قلب رمادي", "قلب رمادي", listOf("قلب سكني"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💔", "قلب مكسور", "قلب مكسور", listOf("قلب مجروح", "مكسور القلب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("❤️‍🔥", "قلب مشتعل", "قلب مشتعل", listOf("قلب نار", "قلب يحترق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("❤️‍🩹", "قلب مضمد", "قلب مضمد", listOf("قلب متعافي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💖", "قلب لامع", "قلب لامع", listOf("قلب يلمع", "قلب بريق"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💕", "قلبين", "قلبين", listOf("قلبان", "قلوب وردية"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("💞", "قلوب دوّارة", "قلوب دوارة", listOf("قلوب تلف"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💓", "قلب نابض", "قلب نابض", listOf("نبض قلب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💗", "قلب متضخم", "قلب متضخم", listOf("قلب كبير"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💘", "قلب بسهم", "قلب بسهم", listOf("سهم الحب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💝", "قلب هدية", "قلب هدية", listOf("قلب بشريط"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌹", "وردة حمراء", "وردة حمراء", listOf("ورده حمراء", "وردة", "ورده"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥀", "وردة ذابلة", "وردة ذابلة", listOf("ورده ذابله"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌷", "توليب", "وردة توليب", listOf("توليب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌸", "زهرة وردية", "زهرة وردية", listOf("وردة وردية", "زهرة كرز"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌺", "وردة استوائية", "وردة استوائية", listOf("زهرة حمراء"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌻", "دوار الشمس", "دوار الشمس", listOf("عباد الشمس"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌼", "زهرة بيضاء", "زهرة بيضاء", listOf("وردة صفراء"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💐", "باقة ورد", "باقة ورد", listOf("بوكيه ورد"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌿", "غصن أخضر", "غصن اخضر", listOf("غصن زيتون", "نعنع"), allowInlineWithoutPrefix = true)
            )
        ),
        SpokenEmojiCategory(
            id = "vegetables",
            titleAr = "الخضروات",
            pickerKeywords = listOf("الخضروات", "خضروات", "الخضار", "خضار", "خضرة", "الخضرة"),
            entries = listOf(
                SpokenEmojiEntry("🍆", "باذنجان", "باذنجان", listOf("باذنجانة", "بيذنجان", "بدنجان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍅", "طماطم وبندورة", "طماطم", listOf("بندورة", "بندوره"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥒", "خيار", "خيار", listOf("خيارة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥕", "جزر", "جزر", listOf("جزرة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌽", "ذرة", "ذرة", listOf("ذره", "كوز ذرة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌶️", "فلفل حار", "فلفل حار", listOf("شطة", "شطه", "فلفل احمر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫑", "فلفل حلو", "فلفل حلو", listOf("فليفلة", "فليفله", "فلفل اخضر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥔", "بطاطا", "بطاطا", listOf("بطاطس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍠", "بطاطا حلوة", "بطاطا حلوة", listOf("بطاطا مشوية"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🧄", "ثوم", "ثوم", listOf("توم", "ثومة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🧅", "بصل", "بصل", listOf("بصلة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥦", "بروكلي", "بروكلي", listOf("قرنبيط اخضر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥬", "خس", "خس", listOf("ملفوف", "ورقيات", "سبانخ"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫛", "بازلاء", "بازلاء", listOf("بازيلا", "فاصوليا"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍄", "فطر", "فطر", listOf("مشروم"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥑", "أفوكادو", "افوكادو", listOf("أفوكادو"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫒", "زيتون", "زيتون", listOf("زيتونة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫘", "فاصوليا", "فاصوليا حمراء", listOf("لوبيا", "حبوب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥜", "فول سوداني", "فول سوداني", listOf("فستق"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌰", "كستناء", "كستناء", listOf("ابو فروة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫚", "زنجبيل", "زنجبيل", listOf("جنزبيل"), allowInlineWithoutPrefix = false)
            )
        ),
        SpokenEmojiCategory(
            id = "fruits",
            titleAr = "الفواكه",
            pickerKeywords = listOf("الفواكه", "فواكه", "فواكة", "الفاكهة", "فاكهة", "فاكهه"),
            entries = listOf(
                SpokenEmojiEntry("🍎", "تفاح أحمر", "تفاح احمر", listOf("تفاح أحمر", "تفاح", "تفاحة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🍏", "تفاح أخضر", "تفاح اخضر", listOf("تفاح أخضر", "تفاحة خضراء"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🍐", "كمثرى", "كمثرى", listOf("اجاص", "إجاص", "نجاص"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍊", "برتقال", "برتقال", listOf("برتقالة", "يوسفي", "كلامنتينا"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍋", "ليمون", "ليمون", listOf("ليمونة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍌", "موز", "موز", listOf("موزة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍉", "بطيخ", "بطيخ", listOf("بطيخة", "دلاع"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍇", "عنب", "عنب", listOf("عنقود عنب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍓", "فراولة", "فراولة", listOf("فراوله", "توت ارضي"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫐", "توت أزرق", "توت ازرق", listOf("توت أزرق", "توت"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🍈", "شمام", "شمام", listOf("بطيخ اصفر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍒", "كرز", "كرز", listOf("كرزة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍑", "خوخ", "خوخ", listOf("دراق", "خوخة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥭", "مانجا", "مانجا", listOf("مانجو"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍍", "أناناس", "اناناس", listOf("أناناس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥥", "جوز هند", "جوز هند", listOf("جوز الهند", "كوكونات"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥝", "كيوي", "كيوي", listOf("ثمرة كيوي"), allowInlineWithoutPrefix = false)
            )
        ),
        SpokenEmojiCategory(
            id = "food_drinks",
            titleAr = "الطعام والمشروبات",
            pickerKeywords = listOf(
                "الطعام والمشروبات", "طعام", "الطعام", "أكل", "الأكل", "اكل",
                "وجبات", "الوجبات", "مشروبات", "المشروبات", "حلويات", "الحلويات", "مأكولات"
            ),
            entries = listOf(
                SpokenEmojiEntry("🍞", "خبز", "خبز", listOf("عيش", "رغيف"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥐", "كرواسون", "كرواسون", listOf("كرواسان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥖", "خبز فرنسي", "خبز فرنسي", listOf("باغيت"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫓", "خبز عربي", "خبز عربي", listOf("طابون", "كماج"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🧀", "جبنة", "جبنة", listOf("جبنه", "جبن"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥚", "بيضة", "بيضة", listOf("بيض"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍳", "بيض مقلي", "بيض مقلي", listOf("مقلاة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥩", "لحم", "لحمة", listOf("ستيك", "لحم"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍗", "دجاج", "دجاج", listOf("جاج", "فخذ دجاج"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌭", "هوت دوغ", "هوت دوغ", listOf("نقانق"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍔", "برغر", "برغر", listOf("همبرغر", "برجر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍟", "بطاطا مقلية", "بطاطا مقلية", listOf("بطاطس مقلية", "فرايز"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🍕", "بيتزا", "بيتزا", listOf("شريحة بيتزا"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥪", "سندويش", "سندويش", listOf("شطيرة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌮", "تاكو", "تاكو", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌯", "بوريتو", "بوريتو", listOf("لفافة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥙", "شاورما وفلافل", "شاورما", listOf("فلافل", "سندويش شاورما"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🧆", "فلافل", "حبات فلافل", listOf("طعمية"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥗", "سلطة", "سلطة", listOf("صحن سلطة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍲", "طبخ", "طبخة", listOf("شوربة", "مرقة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍜", "نودلز", "نودلز", listOf("رامين", "اندومي"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍝", "معكرونة", "معكرونة", listOf("باستا", "سباغيتي"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍚", "أرز", "رز", listOf("أرز", "صحن رز"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍣", "سوشي", "سوشي", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍤", "جمبري", "جمبري", listOf("روبيان", "قريدس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍿", "فشار", "فشار", listOf("بوشار"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍦", "آيس كريم", "ايس كريم", listOf("بوظة", "أيس كريم"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🍩", "دونات", "دونات", listOf("دونتس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍪", "كوكيز", "بسكويت", listOf("كوكيز"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🎂", "كعكة عيد ميلاد", "كعكة عيد ميلاد", listOf("تورتة", "كيكة عيد ميلاد"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍰", "كيك", "كيك", listOf("قطعة كيك", "حلوى"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🧁", "كب كيك", "كب كيك", listOf("مافن"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍫", "شوكولاتة", "شوكولاتة", listOf("شوكولاته", "شوكولا"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍬", "حلوى", "ملبس", listOf("بونبون"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍭", "مصاصة", "مصاصة", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🍯", "عسل", "عسل", listOf("مرطبان عسل"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("☕", "قهوة", "فنجان قهوة", listOf("قهوة", "قهوه", "كوفي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🫖", "إبريق شاي", "ابريق شاي", listOf("براد شاي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🍵", "شاي", "كاسة شاي", listOf("شاي", "شاي اخضر"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🧃", "عصير", "عصير", listOf("علبة عصير"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🥤", "مشروب غازي", "مشروب غازي", listOf("كولا", "بيبسي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥛", "حليب", "كاسة حليب", listOf("حليب", "لبن"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💧", "قطرة ماء", "ماء", listOf("مي", "قطرة ماء"), allowInlineWithoutPrefix = false)
            )
        ),
        SpokenEmojiCategory(
            id = "animals",
            titleAr = "الحيوانات والطيور",
            pickerKeywords = listOf(
                "الحيوانات والطيور", "حيوانات", "الحيوانات", "حيوان", "الحيوان",
                "طيور", "الطيور", "طير", "حيوانات بحرية", "حشرات"
            ),
            entries = listOf(
                SpokenEmojiEntry("🐶", "كلب", "كلب", listOf("جرو", "وجه كلب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐱", "قطة", "قطة", listOf("بسة", "بسينة", "قط", "وجه قطة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐭", "فأر", "فأر", listOf("فار"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐹", "هامستر", "هامستر", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐰", "أرنب", "ارنب", listOf("أرنب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦊", "ثعلب", "ثعلب", listOf("تعلب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐻", "دب", "دب", listOf("دبدوب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐼", "باندا", "باندا", listOf("دب باندا"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐨", "كوالا", "كوالا", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐯", "نمر", "نمر", listOf("وجه نمر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦁", "أسد", "اسد", listOf("أسد", "ملك الغابة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐮", "بقرة", "بقرة", listOf("بقره"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐷", "خنزير", "خنزير", listOf("وجه خنزير"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐸", "ضفدع", "ضفدع", listOf("ضفدعة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐵", "قرد", "قرد", listOf("سعدان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🙈", "قرد يغطي عينيه", "قرد يغطي عينيه", listOf("قرد خجلان"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙉", "قرد يغطي أذنيه", "قرد يغطي اذنيه", listOf("قرد ما يسمع"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🙊", "قرد يغطي فمه", "قرد يغطي فمه", listOf("قرد ما يحكي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🐔", "دجاجة", "دجاجة", listOf("دجاجه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐧", "بطريق", "بطريق", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐦", "طائر", "عصفور", listOf("طائر", "طير"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐤", "صوص", "صوص", listOf("كتكوت"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦆", "بطة", "بطة", listOf("بطه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦅", "نسر", "نسر", listOf("صقر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦉", "بومة", "بومة", listOf("بومه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🕊️", "حمامة سلام", "حمامة سلام", listOf("حمامة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🦇", "خفاش", "خفاش", listOf("وطواط"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐺", "ذئب", "ذئب", listOf("ديب"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐴", "حصان", "حصان", listOf("خيل", "فرس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦄", "يونيكورن", "يونيكورن", listOf("حصان سحري"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐝", "نحلة", "نحلة", listOf("نحله"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦋", "فراشة", "فراشة", listOf("فراشه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐌", "حلزون", "حلزون", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐞", "دعسوقة", "دعسوقة", listOf("خنفساء"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐜", "نملة", "نملة", listOf("نمله"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐢", "سلحفاة", "سلحفاة", listOf("سلحفاه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐍", "ثعبان", "افعى", listOf("أفعى", "حية", "ثعبان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐙", "أخطبوط", "اخطبوط", listOf("أخطبوط"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐠", "سمكة", "سمكة", listOf("سمك", "سمكه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐬", "دولفين", "دولفين", listOf("دلفين"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐳", "حوت", "حوت", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦈", "قرش", "سمكة قرش", listOf("قرش"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐊", "تمساح", "تمساح", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐘", "فيل", "فيل", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦒", "زرافة", "زرافة", listOf("زرافه"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐪", "جمل", "جمل", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐑", "خروف", "خروف", listOf("نعجة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🐐", "ماعز", "ماعز", listOf("عنزة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦚", "طاووس", "طاووس", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🦜", "ببغاء", "ببغاء", listOf("ببغان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🫏", "حمار", "حمار", listOf(), allowInlineWithoutPrefix = false)
            )
        ),
        SpokenEmojiCategory(
            id = "hype_celebration",
            titleAr = "الحماس والاحتفال والنجاح",
            pickerKeywords = listOf(
                "الحماس والاحتفال والنجاح", "احتفال", "الاحتفال", "حماس", "الحماس",
                "نجاح", "النجاح", "مبروك", "حفلة", "الحفلة", "رياضة", "الرياضة"
            ),
            entries = listOf(
                SpokenEmojiEntry("🔥", "نار", "نار", listOf("شعلة", "مولع", "حريقة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("✨", "بريق ونجوم", "نجوم لامعة", listOf("بريق", "لمعة", "شرارات"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("⭐", "نجمة", "نجمة ذهبية", listOf("نجمة", "نجمه"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌟", "نجمة لامعة", "نجمة لامعة", listOf("نجمة مضيئة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🎉", "احتفال", "مبروك", listOf("تهنئة", "حفلة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🎊", "زينة احتفال", "زينة احتفال", listOf("كونفيتي"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🎈", "بالون", "بالون", listOf("بلون"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🎁", "هدية", "هدية", listOf("هديه", "علبة هدية"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💯", "مئة بالمئة", "مية بالمية", listOf("ميه بالميه", "مئة بالمئة", "100%"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🏆", "كأس", "كأس ذهبي", listOf("كأس", "بطولة", "فوز"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥇", "ميدالية ذهبية", "ميدالية ذهبية", listOf("مركز أول", "المركز الاول"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥈", "ميدالية فضية", "ميدالية فضية", listOf("مركز ثاني"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🥉", "ميدالية برونزية", "ميدالية برونزية", listOf("مركز ثالث"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("👑", "تاج", "تاج ذهبي", listOf("تاج", "ملك"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("💎", "ألماس", "الماسة", listOf("ألماس", "الماس", "جوهرة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🚀", "صاروخ", "صاروخ", listOf("انطلاق"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🎯", "هدف", "علامة هدف", listOf("تصويب"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("⚡", "برق", "برق", listOf("صاعقة", "طاقة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("⚽", "كرة قدم", "كرة قدم", listOf("طابة"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🏀", "كرة سلة", "كرة سلة", listOf(), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🎮", "ألعاب فيديو", "العاب فيديو", listOf("يد بلايستيشن", "جيمنج"), allowInlineWithoutPrefix = true)
            )
        ),
        SpokenEmojiCategory(
            id = "symbols_life",
            titleAr = "الرموز والحياة اليومية",
            pickerKeywords = listOf(
                "الرموز والحياة اليومية", "رموز", "الرموز", "علامات", "العلامات",
                "طقس", "الطقس", "أعلام", "الأعلام", "اعلام", "مواصلات", "أشياء"
            ),
            entries = listOf(
                SpokenEmojiEntry("✅", "علامة صح", "علامة صح", listOf("مربع صح", "تم بنجاح"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("❌", "علامة خطأ", "علامة خطأ", listOf("علامة خطا", "اكس", "إكس", "غلط"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("⚠️", "تحذير", "علامة تحذير", listOf("تحذير", "تنبيه"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("📌", "دبوس", "دبوس", listOf("تثبيت"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("📍", "موقع", "دبوس موقع", listOf("موقع", "لوكيشن"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("💡", "فكرة", "لمبة", listOf("مصباح", "فكرة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌙", "هلال", "هلال", listOf("قمر", "هلال رمضان"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("☀️", "شمس", "شمس", listOf("شموسة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🌧️", "مطر", "غيمة مطر", listOf("مطر", "شتاء"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🌈", "قوس قزح", "قوس قزح", listOf(), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("❄️", "ثلج", "ثلج", listOf("ندفة ثلج"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("📞", "تلفون", "سماعة تلفون", listOf("تلفون", "اتصال"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("📱", "جوال", "جوال", listOf("موبايل", "هاتف"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("💻", "لابتوب", "لابتوب", listOf("كمبيوتر"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("📷", "كاميرا", "كاميرا", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🎵", "موسيقى", "نوتة موسيقية", listOf("موسيقى", "اغنية"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🎧", "سماعات", "سماعات", listOf("هيدفون"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🎤", "ميكروفون", "ميكروفون", listOf("مايك"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("💰", "نقود", "كيس نقود", listOf("مصاري", "فلوس"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🔑", "مفتاح", "مفتاح", listOf(), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🚗", "سيارة", "سيارة", listOf("سياره"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("✈️", "طائرة", "طائرة", listOf("طيارة"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🏠", "بيت", "بيت", listOf("منزل", "دار"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🕌", "مسجد", "مسجد", listOf("الاقصى", "جامع"), allowInlineWithoutPrefix = false),
                SpokenEmojiEntry("🇵🇸", "علم فلسطين", "علم فلسطين", listOf("فلسطين"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🇯🇴", "علم الأردن", "علم الاردن", listOf("علم الأردن"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🇪🇬", "علم مصر", "علم مصر", listOf(), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🇸🇦", "علم السعودية", "علم السعودية", listOf(), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🇦🇪", "علم الإمارات", "علم الامارات", listOf("علم الإمارات"), allowInlineWithoutPrefix = true),
                SpokenEmojiEntry("🇱🇧", "علم لبنان", "علم لبنان", listOf(), allowInlineWithoutPrefix = true)
            )
        )
    )

    val allEntries: List<SpokenEmojiEntry> = categories.flatMap { it.entries }

    private val AR = "\\u0600-\\u06FF"

    private data class CompiledEmojiRule(
        val regex: Regex,
        val emoji: String,
        val isMultiWord: Boolean
    )

    private data class CompiledCategoryRule(
        val regex: Regex,
        val titleAr: String,
        val entries: List<SpokenEmojiEntry>
    )

    // Pre-build regex for the single unified trigger password «حط لي» / «حطلي».
    // Tolerates minor STT punctuation inside or right after trigger (e.g., "حط لي. قلب. احمر").
    private val prefixRegexPattern: String = "حط[\\s،.؛:]*لي"

    // 1. Multi-word prefixed exact rules (checked FIRST so "حط لي قلب أحمر" beats category "قلب")
    private val prefixedMultiWordRules: List<CompiledEmojiRule> by lazy {
        buildPrefixedRules(onlyMultiWord = true)
    }

    // 2. Category picker rules ("حط لي ضحك", "حط لي حركات اليد", "حط لي خضروات", ...)
    private val categoryPickerRules: List<CompiledCategoryRule> by lazy {
        val pairs = mutableListOf<Triple<String, String, List<SpokenEmojiEntry>>>()
        for (cat in categories) {
            for (kw in cat.pickerKeywords) {
                pairs.add(Triple(kw, cat.titleAr, cat.entries))
            }
        }
        pairs.sortedByDescending { it.first.length }.map { (keyword, title, entries) ->
            val flex = toFlexibleArabicRegex(keyword, allowPunctuationBetween = true)
            val pattern = "(?<![$AR])(?:$prefixRegexPattern)[\\s،.؛:!?؟]+$flex[\\s،.؛:!?؟]*(?![$AR])"
            CompiledCategoryRule(Regex(pattern), title, entries)
        }
    }

    // 3. Single-word prefixed exact rules ("حط لي باذنجان", "حط لي لايك", "حط لي تفاح")
    private val prefixedSingleWordRules: List<CompiledEmojiRule> by lazy {
        buildPrefixedRules(onlyMultiWord = false)
    }

    private fun buildPrefixedRules(onlyMultiWord: Boolean): List<CompiledEmojiRule> {
        val list = mutableListOf<Pair<String, String>>()
        val seen = mutableSetOf<String>()
        for (entry in allEntries) {
            for (phrase in entry.allPhrases) {
                val norm = normalizeKey(phrase)
                val isMulti = norm.contains(' ')
                if (isMulti != onlyMultiWord) continue
                if (seen.add(norm)) {
                    list.add(phrase to entry.emoji)
                }
            }
        }
        return list.sortedByDescending { it.first.length }.map { (phrase, emoji) ->
            val flex = toFlexibleArabicRegex(phrase, allowPunctuationBetween = true)
            // Also trim stray punctuation STT adds right after "حط لي قلب. احمر."
            val pattern = "(?<![$AR])(?:$prefixRegexPattern)[\\s،.؛:!?؟]+$flex(?:[،.؛:!?؟](?=\\s|$))?(?![$AR])"
            CompiledEmojiRule(Regex(pattern), emoji, onlyMultiWord)
        }
    }

    /**
     * Processes spoken Arabic emoji commands using the SINGLE unified «حط لي» / «حطلي» trigger:
     * - Exact name after «حط لي» (even with STT punctuation like «حط لي قلب. احمر»):
     *   commits the emoji directly.
     * - Category title after «حط لي» (e.g., «حط لي ضحك», «حط لي حركات اليد»,
     *   «حط لي فواكه», «حط لي خضروات», «حط لي طعام», «حط لي حيوانات»):
     *   removes the trigger phrase and returns [SpokenEmojiResult.pickerEntries] to open the
     *   in-keyboard dropdown picker.
     * - STRICT: Without «حط لي» / «حطلي», NO emoji phrase (single-word OR multi-word) is ever converted!
     */
    fun processDictation(input: String): SpokenEmojiResult {
        if (input.isBlank()) return SpokenEmojiResult(input)

        var text = input

        // Step 1: Exact multi-word names after «حط لي» FIRST
        // (e.g., "حط لي قلب. احمر" -> ❤️, NOT hearts category picker!)
        for (rule in prefixedMultiWordRules) {
            if (rule.regex.containsMatchIn(text)) {
                text = rule.regex.replace(text, rule.emoji)
            }
        }

        // Step 2: Category trigger after «حط لي» -> open in-keyboard dropdown picker!
        // (e.g., "حط لي ضحك" -> picker of laugh & smile emojis)
        var pickerTitle: String? = null
        var pickerEntries: List<SpokenEmojiEntry> = emptyList()
        for (catRule in categoryPickerRules) {
            if (catRule.regex.containsMatchIn(text)) {
                pickerTitle = catRule.titleAr
                pickerEntries = catRule.entries
                text = catRule.regex.replace(text, " ")
                break
            }
        }

        // Step 3: Exact single-word names after «حط لي» (e.g., "حط لي باذنجان" -> 🍆)
        for (rule in prefixedSingleWordRules) {
            if (rule.regex.containsMatchIn(text)) {
                text = rule.regex.replace(text, rule.emoji)
            }
        }

        val cleaned = text
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\s+([،؛؟!.:,?])"), "$1")
            .trim()

        return SpokenEmojiResult(
            text = cleaned,
            pickerCategoryTitle = pickerTitle,
            pickerEntries = pickerEntries
        )
    }

    /** Convenience text-only wrapper for tests and callers that do not display a picker. */
    fun applySpokenEmojiCommands(input: String): String = processDictation(input).text

    fun endsWithEmoji(text: String): Boolean {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return false
        val lastCp = trimmed.codePointBefore(trimmed.length)
        val type = Character.getType(lastCp)
        return type == Character.OTHER_SYMBOL.toInt() ||
            lastCp in 0x1F000..0x1FAFF ||
            lastCp in 0x2600..0x27BF ||
            lastCp == 0xFE0F ||
            lastCp == 0x200D
    }

    private fun normalizeKey(raw: String): String = raw
        .trim()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace(Regex("\\s+"), " ")

    private fun toFlexibleArabicRegex(phrase: String, allowPunctuationBetween: Boolean): String = buildString {
        val words = phrase.trim().split(Regex("\\s+"))
        words.forEachIndexed { wi, word ->
            if (wi > 0) {
                append(if (allowPunctuationBetween) "[\\s،.؛:]+" else "\\s+")
            }
            for (ch in word) {
                when (ch) {
                    'ا', 'أ', 'إ', 'آ' -> append("[اأإآ]")
                    'ة', 'ه' -> append("[ةه]")
                    'ي', 'ى' -> append("[يى]")
                    '%', '.', '+', '*', '?', '^', '$', '(', ')', '[', ']', '{', '}', '|', '\\' -> {
                        append('\\')
                        append(ch)
                    }
                    else -> append(ch)
                }
            }
        }
    }
}
