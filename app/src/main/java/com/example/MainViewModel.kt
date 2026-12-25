package com.example

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FaseehSettings
import com.example.data.KeyboardHeight
import com.example.data.OpenRouterClient
import com.example.data.OpenRouterConfig
import com.example.data.OpenRouterResult
import com.example.data.OpenRouterStore
import com.example.data.SettingsStore
import com.example.data.SpeechDialect
import com.example.data.TaaMarbutaStore
import com.example.data.ThemeMode
import com.example.engine.ArabicTextRefiner
import com.example.ime.SpeechController
import com.example.ime.SpeechUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SetupStatus(
    val imeEnabled: Boolean = false,
    val imeSelected: Boolean = false,
    val micPermissionGranted: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    val settingsStore = SettingsStore(appContext)
    val taaMarbutaStore = TaaMarbutaStore(appContext)
    val openRouterStore = OpenRouterStore(appContext)

    val settings: StateFlow<FaseehSettings> = settingsStore.settings
    val taaMarbutaWords: StateFlow<List<String>> = taaMarbutaStore.words
    val openRouterConfig: StateFlow<OpenRouterConfig> = openRouterStore.config

    private val _isTestingOpenRouter = MutableStateFlow(false)
    val isTestingOpenRouter: StateFlow<Boolean> = _isTestingOpenRouter.asStateFlow()

    private val _openRouterTestMessage = MutableStateFlow<String?>(null)
    val openRouterTestMessage: StateFlow<String?> = _openRouterTestMessage.asStateFlow()

    private val _openRouterTestSuccess = MutableStateFlow<Boolean?>(null)
    val openRouterTestSuccess: StateFlow<Boolean?> = _openRouterTestSuccess.asStateFlow()

    private val _setupStatus = MutableStateFlow(SetupStatus())
    val setupStatus: StateFlow<SetupStatus> = _setupStatus.asStateFlow()

    private val _sandboxText = MutableStateFlow("")
    val sandboxText: StateFlow<String> = _sandboxText.asStateFlow()

    private val _refinerInput = MutableStateFlow("شو المشكله يا زلمه السياره مسكره بس القهوه زاكيه كثير")
    val refinerInput: StateFlow<String> = _refinerInput.asStateFlow()

    private val _refinerOutcome = MutableStateFlow<ArabicTextRefiner.RefinementResult?>(null)
    val refinerOutcome: StateFlow<ArabicTextRefiner.RefinementResult?> = _refinerOutcome.asStateFlow()

    private val speechController: SpeechController = SpeechController(
        context = appContext,
        onFinalTranscript = { raw, pauseAnchors ->
            val current = settings.value
            val refined = ArabicTextRefiner.refineDictationUtterance(
                rawInput = raw,
                allowedTaaMarbutaWords = taaMarbutaStore.wordSet(),
                fixTaaMarbuta = current.autoTaaMarbutaFix,
                addPunctuation = current.autoPunctuation,
                applySpokenPunctuationCommands = current.spokenPunctuationCommands,
                applySpokenEmojiCommands = current.spokenEmojiCommands,
                convertEnglishBrands = current.autoEnglishBrands,
                convertSpokenNumbers = current.convertSpokenNumbers,
                pauseAnchors = pauseAnchors
            ).refined
            val existing = _sandboxText.value
            _sandboxText.value = if (existing.isBlank()) refined else "$existing $refined"
            if (current.autoReadbackTts) {
                speechController.speakArabic(refined)
            }
        }
    )

    val speechState: StateFlow<SpeechUiState> = speechController.state

    init {
        refreshSetupStatus()
        runRefinerSample()
    }

    fun refreshSetupStatus() {
        val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val pkg = appContext.packageName
        val enabledList = imm?.enabledInputMethodList.orEmpty()
        val isEnabled = enabledList.any { it.packageName == pkg }
        val defaultIme = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ).orEmpty()
        val isSelected = defaultIme.startsWith("$pkg/")
        val micGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        _setupStatus.value = SetupStatus(
            imeEnabled = isEnabled,
            imeSelected = isSelected,
            micPermissionGranted = micGranted
        )
    }

    fun updateSandboxText(value: String) {
        _sandboxText.value = value
    }

    fun applyLocalRefinementToSandbox() {
        val current = _sandboxText.value
        if (current.isBlank()) return
        val res = ArabicTextRefiner.refine(
            rawInput = current,
            allowedTaaMarbutaWords = taaMarbutaStore.wordSet(),
            fixTaaMarbuta = settings.value.autoTaaMarbutaFix,
            addPunctuation = settings.value.autoPunctuation,
            convertEnglishBrands = settings.value.autoEnglishBrands,
            convertSpokenNumbers = settings.value.convertSpokenNumbers
        )
        _sandboxText.value = res.refined
        Toast.makeText(
            appContext,
            "تم التصحيح (${res.taaMarbutaFixes} تاء مربوطة، ${res.punctuationAdded} علامة ترقيم)",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun speakSandbox() {
        val text = _sandboxText.value.ifBlank { "مرحبًا بك في لوحة مفاتيح فصيح." }
        speechController.speakArabic(text)
    }

    fun toggleSandboxMic() {
        speechController.toggleListening(settings.value.speechDialect)
    }

    fun updateRefinerInput(value: String) {
        _refinerInput.value = value
    }

    fun runRefinerSample() {
        val current = settings.value
        _refinerOutcome.value = ArabicTextRefiner.refine(
            rawInput = _refinerInput.value,
            allowedTaaMarbutaWords = taaMarbutaStore.wordSet(),
            fixTaaMarbuta = current.autoTaaMarbutaFix,
            addPunctuation = current.autoPunctuation,
            convertEnglishBrands = current.autoEnglishBrands,
            convertSpokenNumbers = current.convertSpokenNumbers
        )
    }

    fun addTaaMarbutaWord(raw: String): Result<String> {
        val res = taaMarbutaStore.addWord(raw)
        if (res.isSuccess) {
            runRefinerSample()
        }
        return res
    }

    fun deleteTaaMarbutaWord(word: String) {
        taaMarbutaStore.deleteWord(word)
        runRefinerSample()
    }

    fun exportTaaMarbutaToUri(uri: Uri): Result<Int> {
        return try {
            val json = taaMarbutaStore.exportToJson()
            val count = taaMarbutaStore.words.value.size
            val stream = appContext.contentResolver.openOutputStream(uri)
                ?: return Result.failure(IllegalStateException("تعذر فتح الملف للكتابة."))
            stream.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseTaaMarbutaBackupFromUri(uri: Uri): Result<List<String>> {
        return try {
            val stream = appContext.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("تعذر قراءة الملف المختار."))
            val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            TaaMarbutaStore.parseWordsFromBackup(raw)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun applyTaaMarbutaImport(words: List<String>, replaceExisting: Boolean): Result<TaaMarbutaStore.ImportSummary> {
        val res = taaMarbutaStore.applyImportedWords(words, replaceExisting)
        if (res.isSuccess) {
            runRefinerSample()
        }
        return res
    }

    fun copyToClipboard(label: String, value: String) {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(appContext, "تم النسخ: $value", Toast.LENGTH_SHORT).show()
    }

    fun pushRecentEmoji(emoji: String) = settingsStore.pushRecentEmoji(emoji)

    fun setThemeMode(mode: ThemeMode) = settingsStore.setThemeMode(mode)
    fun setKeyboardHeight(height: KeyboardHeight) = settingsStore.setKeyboardHeight(height)
    fun setSpeechDialect(dialect: SpeechDialect) {
        settingsStore.setSpeechDialect(dialect)
        runRefinerSample()
    }
    fun setAutoReadbackTalkBack(enabled: Boolean) = settingsStore.setAutoReadbackTalkBack(enabled)
    fun setAutoReadbackTts(enabled: Boolean) = settingsStore.setAutoReadbackTts(enabled)
    fun setShowNumberRow(enabled: Boolean) = settingsStore.setShowNumberRow(enabled)
    fun setShowPunctuationBar(enabled: Boolean) = settingsStore.setShowPunctuationBar(enabled)
    fun setHapticFeedback(enabled: Boolean) = settingsStore.setHapticFeedback(enabled)
    fun setQuickDeleteAll(enabled: Boolean) = settingsStore.setQuickDeleteAll(enabled)
    fun setAutoPunctuation(enabled: Boolean) {
        settingsStore.setAutoPunctuation(enabled)
        runRefinerSample()
    }

    fun setSpokenPunctuationCommands(enabled: Boolean) {
        settingsStore.setSpokenPunctuationCommands(enabled)
    }

    fun setSpokenEmojiCommands(enabled: Boolean) {
        settingsStore.setSpokenEmojiCommands(enabled)
    }
    fun setAutoTaaMarbutaFix(enabled: Boolean) {
        settingsStore.setAutoTaaMarbutaFix(enabled)
        runRefinerSample()
    }
    fun setAutoEnglishBrands(enabled: Boolean) {
        settingsStore.setAutoEnglishBrands(enabled)
        runRefinerSample()
    }
    fun setConvertSpokenNumbers(enabled: Boolean) {
        settingsStore.setConvertSpokenNumbers(enabled)
        runRefinerSample()
    }

    fun saveOpenRouterSettings(model: String, provider: String, temperature: Float, newApiKeyOrNull: String?) {
        openRouterStore.saveSettings(
            modelExact = model,
            providerExact = provider,
            temperature = temperature,
            apiKeyOrNull = newApiKeyOrNull
        )
        _openRouterTestMessage.value = null
        _openRouterTestSuccess.value = null
    }

    fun deleteOpenRouterApiKey() {
        openRouterStore.clearApiKey()
        _openRouterTestMessage.value = null
        _openRouterTestSuccess.value = null
    }

    fun testOpenRouterConnection(model: String, provider: String, temperature: Float, newApiKeyOrNull: String?) {
        if (_isTestingOpenRouter.value) return
        val keyToUse = newApiKeyOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: openRouterStore.readApiKey()
        val modelToUse = model.trim()
        val providerToUse = provider.trim()

        _isTestingOpenRouter.value = true
        _openRouterTestMessage.value = null
        _openRouterTestSuccess.value = null
        viewModelScope.launch {
            val result = OpenRouterClient.testConnection(
                modelExact = modelToUse,
                providerExact = providerToUse,
                temperature = temperature,
                apiKey = keyToUse
            )
            _isTestingOpenRouter.value = false
            when (result) {
                is OpenRouterResult.Success -> {
                    _openRouterTestSuccess.value = true
                    _openRouterTestMessage.value = "نجح الاتصال"
                }
                is OpenRouterResult.Error -> {
                    _openRouterTestSuccess.value = false
                    _openRouterTestMessage.value = result.messageAr
                }
            }
        }
    }

    override fun onCleared() {
        speechController.release()
        settingsStore.close()
        openRouterStore.close()
        super.onCleared()
    }
}
