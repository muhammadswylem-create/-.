package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val key: String, val labelAr: String) {
    SYSTEM("system", "تلقائي (حسب النظام)"),
    DARK("dark", "أسود داكن جداً"),
    LIGHT("light", "فاتح");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class KeyboardHeight(val key: String, val labelAr: String, val rowHeightDp: Int) {
    COMPACT("compact", "مدمج", 44),
    NORMAL("normal", "قياسي", 50),
    TALL("tall", "مريح وكبير", 56);

    companion object {
        fun fromKey(key: String?): KeyboardHeight = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

enum class SpeechDialect(val code: String, val labelAr: String, val shortLabel: String) {
    PALESTINIAN("ar-PS", "العامية الفلسطينية", "فلسطيني"),
    JORDANIAN("ar-JO", "الأردنية والشامية", "أردني"),
    MSA("ar-SA", "العربية الفصحى / السعودية", "فصحى"),
    EGYPTIAN("ar-EG", "العامية المصرية", "مصري"),
    LEBANESE("ar-LB", "العامية اللبنانية", "لبناني"),
    EMIRATI("ar-AE", "العامية الخليجية / الإماراتية", "خليجي"),
    MOROCCAN("ar-MA", "الدارجة المغربية", "مغربي"),
    ENGLISH("en-US", "الإنجليزية (English)", "EN");

    companion object {
        fun fromCode(code: String?): SpeechDialect =
            entries.firstOrNull { it.code == code } ?: PALESTINIAN
    }
}

data class FaseehSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val keyboardHeight: KeyboardHeight = KeyboardHeight.NORMAL,
    val speechDialect: SpeechDialect = SpeechDialect.PALESTINIAN,
    val autoReadbackTalkBack: Boolean = true,
    val autoReadbackTts: Boolean = false,
    val showNumberRow: Boolean = true,
    val showPunctuationBar: Boolean = true,
    val hapticFeedback: Boolean = true,
    val quickDeleteAll: Boolean = true,
    val autoPunctuation: Boolean = true,
    val spokenPunctuationCommands: Boolean = true,
    val spokenEmojiCommands: Boolean = true,
    val autoTaaMarbutaFix: Boolean = true,
    val autoEnglishBrands: Boolean = true,
    val convertSpokenNumbers: Boolean = true,
    val keyboardLanguage: String = "ar",
    val recentEmojis: List<String> = listOf("😊", "😂", "❤️", "🙏", "👍", "🔥", "✨", "🥰", "😍", "🎉", "🌹", "🤝")
)

/**
 * Shared synchronous settings repository backed by SharedPreferences so both
 * MainActivity (Compose UI) and FaseehInputMethodService stay instantly synchronized.
 *
 * NOTE: By explicit user requirement, profanity / offensive-word filtering is ALWAYS
 * permanently disabled with zero toggle anywhere in settings.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<FaseehSettings> = _settings.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _settings.value = readSettings()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun readSettings(): FaseehSettings {
        val recentRaw = prefs.getString(KEY_RECENT_EMOJIS, null)
        val recentList = if (recentRaw.isNullOrBlank()) {
            FaseehSettings().recentEmojis
        } else {
            recentRaw.split(EMOJI_SEP).filter { it.isNotBlank() }
        }
        return FaseehSettings(
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME, ThemeMode.DARK.key)),
            keyboardHeight = KeyboardHeight.fromKey(prefs.getString(KEY_HEIGHT, KeyboardHeight.NORMAL.key)),
            speechDialect = SpeechDialect.fromCode(prefs.getString(KEY_DIALECT, SpeechDialect.PALESTINIAN.code)),
            autoReadbackTalkBack = prefs.getBoolean(KEY_READBACK_TALKBACK, true),
            autoReadbackTts = prefs.getBoolean(KEY_READBACK_TTS, false),
            showNumberRow = prefs.getBoolean(KEY_NUMBER_ROW, true),
            showPunctuationBar = prefs.getBoolean(KEY_PUNCT_BAR, true),
            hapticFeedback = prefs.getBoolean(KEY_HAPTIC, true),
            quickDeleteAll = prefs.getBoolean(KEY_QUICK_DELETE_ALL, true),
            autoPunctuation = prefs.getBoolean(KEY_AUTO_PUNCT, true),
            spokenPunctuationCommands = prefs.getBoolean(KEY_SPOKEN_PUNCT_COMMANDS, true),
            spokenEmojiCommands = prefs.getBoolean(KEY_SPOKEN_EMOJI_COMMANDS, true),
            autoTaaMarbutaFix = prefs.getBoolean(KEY_AUTO_TAA, true),
            autoEnglishBrands = prefs.getBoolean(KEY_AUTO_EN_BRANDS, true),
            convertSpokenNumbers = prefs.getBoolean(KEY_CONVERT_NUMBERS, true),
            keyboardLanguage = prefs.getString(KEY_KB_LANG, "ar") ?: "ar",
            recentEmojis = recentList
        )
    }

    fun setThemeMode(mode: ThemeMode) = update { putString(KEY_THEME, mode.key) }
    fun setKeyboardHeight(height: KeyboardHeight) = update { putString(KEY_HEIGHT, height.key) }
    fun setSpeechDialect(dialect: SpeechDialect) = update { putString(KEY_DIALECT, dialect.code) }
    fun setAutoReadbackTalkBack(enabled: Boolean) = update { putBoolean(KEY_READBACK_TALKBACK, enabled) }
    fun setAutoReadbackTts(enabled: Boolean) = update { putBoolean(KEY_READBACK_TTS, enabled) }
    fun setShowNumberRow(enabled: Boolean) = update { putBoolean(KEY_NUMBER_ROW, enabled) }
    fun setShowPunctuationBar(enabled: Boolean) = update { putBoolean(KEY_PUNCT_BAR, enabled) }
    fun setHapticFeedback(enabled: Boolean) = update { putBoolean(KEY_HAPTIC, enabled) }
    fun setQuickDeleteAll(enabled: Boolean) = update { putBoolean(KEY_QUICK_DELETE_ALL, enabled) }
    fun setAutoPunctuation(enabled: Boolean) = update { putBoolean(KEY_AUTO_PUNCT, enabled) }
    fun setSpokenPunctuationCommands(enabled: Boolean) = update { putBoolean(KEY_SPOKEN_PUNCT_COMMANDS, enabled) }
    fun setSpokenEmojiCommands(enabled: Boolean) = update { putBoolean(KEY_SPOKEN_EMOJI_COMMANDS, enabled) }
    fun setAutoTaaMarbutaFix(enabled: Boolean) = update { putBoolean(KEY_AUTO_TAA, enabled) }
    fun setAutoEnglishBrands(enabled: Boolean) = update { putBoolean(KEY_AUTO_EN_BRANDS, enabled) }
    fun setConvertSpokenNumbers(enabled: Boolean) = update { putBoolean(KEY_CONVERT_NUMBERS, enabled) }
    fun setKeyboardLanguage(lang: String) = update { putString(KEY_KB_LANG, lang) }

    fun pushRecentEmoji(emoji: String) {
        val current = _settings.value.recentEmojis.toMutableList()
        current.remove(emoji)
        current.add(0, emoji)
        val trimmed = current.take(24)
        update { putString(KEY_RECENT_EMOJIS, trimmed.joinToString(EMOJI_SEP)) }
    }

    private fun update(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _settings.value = readSettings()
    }

    fun close() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "faseeh_prefs"
        private const val KEY_THEME = "theme_mode_v2"
        private const val KEY_HEIGHT = "keyboard_height"
        private const val KEY_DIALECT = "speech_dialect"
        private const val KEY_READBACK_TALKBACK = "readback_talkback"
        private const val KEY_READBACK_TTS = "readback_tts"
        private const val KEY_NUMBER_ROW = "show_number_row"
        private const val KEY_PUNCT_BAR = "show_punctuation_bar"
        private const val KEY_HAPTIC = "haptic_feedback"
        private const val KEY_QUICK_DELETE_ALL = "quick_delete_all"
        private const val KEY_AUTO_PUNCT = "auto_punctuation_v2"
        private const val KEY_SPOKEN_PUNCT_COMMANDS = "spoken_punctuation_commands"
        private const val KEY_SPOKEN_EMOJI_COMMANDS = "spoken_emoji_commands"
        private const val KEY_AUTO_TAA = "auto_taa_marbuta"
        private const val KEY_AUTO_EN_BRANDS = "auto_english_brands"
        private const val KEY_CONVERT_NUMBERS = "convert_spoken_numbers"
        private const val KEY_KB_LANG = "keyboard_language"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val EMOJI_SEP = "\u001F"
    }
}
