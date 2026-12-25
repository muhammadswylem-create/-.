package com.example.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.data.ClipboardEntry
import com.example.data.ClipboardEntryType
import com.example.data.ClipboardStore
import com.example.data.SettingsStore
import com.example.data.TaaMarbutaStore
import com.example.data.ThemeMode
import com.example.engine.ArabicTextRefiner
import com.example.ui.theme.FaseehTheme
import android.content.ClipData
import com.example.data.OpenRouterClient
import com.example.data.OpenRouterConfig
import com.example.data.OpenRouterResult
import com.example.data.OpenRouterStore
import com.example.data.WritingStyle
import com.example.data.WritingStyleCatalog
import com.example.engine.ArabicPunctuationEngine
import com.example.engine.SpokenEmojiEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.net.HttpURLConnection

/**
 * Full Arabic & English system keyboard (InputMethodService) built with Jetpack Compose.
 * Wrapped in LiftToTypeFrameLayout so TalkBack Touch Exploration commits keys immediately
 * when the user lifts their finger off the hovered key.
 */
class FaseehInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private lateinit var settingsStore: SettingsStore
    private lateinit var clipboardStore: ClipboardStore
    private lateinit var taaMarbutaStore: TaaMarbutaStore
    private lateinit var openRouterStore: OpenRouterStore
    private lateinit var speechController: SpeechController
    private val keyRegistry = KeyboardKeyRegistry()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clipboardManager: ClipboardManager? = null
    private var rootView: View? = null
    private var liftHostView: LiftToTypeFrameLayout? = null
    private var currentEditorInfo: EditorInfo? = null

    private val keyboardMode = MutableStateFlow(KeyboardMode.ALPHA)
    private val replaceWordItems = MutableStateFlow<List<ReplaceableWordItem>>(emptyList())
    private val replaceWordsReadOnlyFallback = MutableStateFlow(false)
    private var fieldSnapshot = FieldTextSnapshot()
    private var activeFieldSignature: String = ""
    private val sessionCommittedBuffer = StringBuilder()

    // Compact two-field Find & Replace («تعديل النص») state
    private var isEditTextModeActive = false
    private val editFindQuery = MutableStateFlow("")
    private val editReplaceQuery = MutableStateFlow("")
    private val editActiveTarget = MutableStateFlow(EditTextFieldTarget.ORIGINAL)
    private val editMatchCount = MutableStateFlow(0)
    private val editOccurrences = MutableStateFlow<List<TextMatchOccurrence>>(emptyList())
    private val editSelectedOrders = MutableStateFlow<Set<Int>>(emptySet())
    private val editShowResults = MutableStateFlow(false)
    private val editIsReadOnlyFallback = MutableStateFlow(false)
    private val editStatus = MutableStateFlow<EditTextReplaceStatus?>(null)
    private var editTextSnapshot = FieldTextSnapshot()
    private var lastDictationEndMs: Long = 0L

    // Writing Styles / OpenRouter state (in-memory only — zero sent-text history stored!)
    private val styleLoading = MutableStateFlow(false)
    private val styleLoadingName = MutableStateFlow<String?>(null)
    private val styleError = MutableStateFlow<String?>(null)
    private val styleSelectedId = MutableStateFlow<String?>(null)
    private val stylePreviewText = MutableStateFlow("")
    private val stylePreviewName = MutableStateFlow("")
    private val stylePreviewFromAuthor = MutableStateFlow(false)
    private val styleUndoInfo = MutableStateFlow<StyleUndoInfo?>(null)
    private val authorOutline = MutableStateFlow("")
    private val authorInstructions = MutableStateFlow("")
    private val authorActiveTarget = MutableStateFlow(AuthorFieldTarget.OUTLINE)
    private val authorWebSearchEnabled = MutableStateFlow(true)
    private val spokenEmojiPickerTitle = MutableStateFlow<String?>(null)
    private val spokenEmojiPickerEntries = MutableStateFlow<List<SpokenEmojiEntry>>(emptyList())
    private val restoreFocusRequest = MutableStateFlow<Pair<String, Long>?>(null)
    private var activeStyleJob: Job? = null
    private var activeHttpConnection: HttpURLConnection? = null
    private var styleActiveStyle: WritingStyle? = null
    private var styleOriginalText: String = ""
    private var styleOriginalSnapshot: FieldTextSnapshot = FieldTextSnapshot()
    private var styleWasSelection: Boolean = false
    private var pendingUndoSnapshot: FieldTextSnapshot? = null
    private var pendingUndoWasSelection: Boolean = false
    private var pendingUndoReplacedLen: Int = 0
    private var pendingUndoOriginalText: String = ""

    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        clipboardStore.capturePrimaryClip(clipboardManager)
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        settingsStore = SettingsStore(this)
        clipboardStore = ClipboardStore(this)
        taaMarbutaStore = TaaMarbutaStore(this)
        openRouterStore = OpenRouterStore(this)

        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipChangedListener)
        clipboardStore.capturePrimaryClip(clipboardManager)

        speechController = SpeechController(
            context = this,
            onFinalTranscript = { raw, pauseAnchors ->
                handleDictationFinal(raw, pauseAnchors)
            },
            onAnnouncement = { msg ->
                announceForTalkBack(msg)
            }
        )
    }

    override fun onCreateInputView(): View {
        val composeView = ComposeView(this).apply {
            setContent {
                val settings by settingsStore.settings.collectAsStateWithLifecycle()
                val speechState by speechController.state.collectAsStateWithLifecycle()
                val currentMode by keyboardMode.collectAsStateWithLifecycle()
                val orConfig by openRouterStore.config.collectAsStateWithLifecycle()
                val clipboardEntries by clipboardStore.entries.collectAsStateWithLifecycle()
                val replaceItems by replaceWordItems.collectAsStateWithLifecycle()
                val readOnlyFallback by replaceWordsReadOnlyFallback.collectAsStateWithLifecycle()
                val curEditFind by editFindQuery.collectAsStateWithLifecycle()
                val curEditReplace by editReplaceQuery.collectAsStateWithLifecycle()
                val curEditTarget by editActiveTarget.collectAsStateWithLifecycle()
                val curEditMatchCount by editMatchCount.collectAsStateWithLifecycle()
                val curEditOccurrences by editOccurrences.collectAsStateWithLifecycle()
                val curEditSelectedOrders by editSelectedOrders.collectAsStateWithLifecycle()
                val curEditShowResults by editShowResults.collectAsStateWithLifecycle()
                val curEditReadOnly by editIsReadOnlyFallback.collectAsStateWithLifecycle()
                val curEditStatus by editStatus.collectAsStateWithLifecycle()
                val curStyleLoading by styleLoading.collectAsStateWithLifecycle()
                val curStyleLoadingName by styleLoadingName.collectAsStateWithLifecycle()
                val curStyleError by styleError.collectAsStateWithLifecycle()
                val curStyleSelectedId by styleSelectedId.collectAsStateWithLifecycle()
                val curStylePreviewText by stylePreviewText.collectAsStateWithLifecycle()
                val curStylePreviewName by stylePreviewName.collectAsStateWithLifecycle()
                val curStylePreviewFromAuthor by stylePreviewFromAuthor.collectAsStateWithLifecycle()
                val curStyleUndoInfo by styleUndoInfo.collectAsStateWithLifecycle()
                val curAuthorOutline by authorOutline.collectAsStateWithLifecycle()
                val curAuthorInstructions by authorInstructions.collectAsStateWithLifecycle()
                val curAuthorTarget by authorActiveTarget.collectAsStateWithLifecycle()
                val curAuthorWebSearch by authorWebSearchEnabled.collectAsStateWithLifecycle()
                val curEmojiPickerTitle by spokenEmojiPickerTitle.collectAsStateWithLifecycle()
                val curEmojiPickerEntries by spokenEmojiPickerEntries.collectAsStateWithLifecycle()
                val curRestoreFocus by restoreFocusRequest.collectAsStateWithLifecycle()
                val isDark = when (settings.themeMode) {
                    ThemeMode.DARK -> true
                    ThemeMode.LIGHT -> false
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                }
                val enterLabel = resolveEnterLabel(currentEditorInfo)

                FaseehTheme(darkTheme = isDark, forceRtl = true) {
                    CompositionLocalProvider(LocalKeyboardKeyRegistry provides keyRegistry) {
                        FaseehKeyboardRoot(
                            settings = settings,
                            speechState = speechState,
                            enterLabel = enterLabel,
                            mode = currentMode,
                            openRouterConfig = orConfig,
                            clipboardStore = clipboardStore,
                            clipboardEntries = clipboardEntries,
                            replaceWordItems = replaceItems,
                            replaceWordsReadOnlyFallback = readOnlyFallback,
                            editFindQuery = curEditFind,
                            editReplaceQuery = curEditReplace,
                            editActiveTarget = curEditTarget,
                            editMatchCount = curEditMatchCount,
                            editOccurrences = curEditOccurrences,
                            editSelectedOrders = curEditSelectedOrders,
                            editShowResults = curEditShowResults,
                            editIsReadOnlyFallback = curEditReadOnly,
                            editStatus = curEditStatus,
                            styleLoading = curStyleLoading,
                            styleLoadingName = curStyleLoadingName,
                            styleError = curStyleError,
                            styleSelectedId = curStyleSelectedId,
                            stylePreviewText = curStylePreviewText,
                            stylePreviewName = curStylePreviewName,
                            stylePreviewFromAuthor = curStylePreviewFromAuthor,
                            styleUndoInfo = curStyleUndoInfo,
                            authorOutlineText = curAuthorOutline,
                            authorInstructionsText = curAuthorInstructions,
                            authorActiveTarget = curAuthorTarget,
                            authorWebSearchEnabled = curAuthorWebSearch,
                            spokenEmojiPickerTitle = curEmojiPickerTitle,
                            spokenEmojiPickerEntries = curEmojiPickerEntries,
                            onRequestModeChange = { next, announcement ->
                                switchKeyboardMode(next, announcement)
                            },
                            onCommitText = { text ->
                                triggerHaptic()
                                commitTextSafely(text)
                            },
                            onBackspace = {
                                triggerHaptic()
                                handleBackspace()
                            },
                            onBackspaceWord = {
                                triggerHaptic()
                                handleBackspaceWord()
                            },
                            onClearAll = {
                                triggerLongHaptic()
                                handleClearAllText()
                            },
                            onEnter = {
                                triggerHaptic()
                                handleEnter()
                            },
                            onToggleMic = {
                                triggerHaptic()
                                speechController.toggleListening(settings.speechDialect)
                            },
                            onToggleLanguage = {
                                triggerHaptic()
                                liftHostView?.cancelPendingLift()
                                keyRegistry.notifyPanelSwitched()
                                val next = if (settings.keyboardLanguage == "ar") "en" else "ar"
                                settingsStore.setKeyboardLanguage(next)
                                liftHostView?.notifyAccessibilityTreeChanged()
                                announceForTalkBack(if (next == "ar") "العربية" else "الإنجليزية")
                            },
                            onSelectEmoji = { emoji ->
                                triggerHaptic()
                                settingsStore.pushRecentEmoji(emoji)
                                commitTextSafely(emoji)
                            },
                            onPickSpokenEmoji = { entry ->
                                triggerHaptic()
                                settingsStore.pushRecentEmoji(entry.emoji)
                                when (keyboardMode.value) {
                                    KeyboardMode.AUTHOR_COMPOSER ->
                                        appendToAuthorField(entry.emoji, addLeadingSpace = false)
                                    KeyboardMode.EDIT_TEXT ->
                                        appendToEditField(entry.emoji, addLeadingSpace = false)
                                    else -> commitTextSafely(entry.emoji)
                                }
                                announceForTalkBack("تم إدراج ${entry.nameAr}")
                            },
                            onDismissSpokenEmojiPicker = {
                                spokenEmojiPickerTitle.value = null
                                spokenEmojiPickerEntries.value = emptyList()
                            },
                            onOpenClipboard = {
                                triggerHaptic()
                                clipboardStore.capturePrimaryClip(clipboardManager)
                                clipboardStore.refreshAndPrune()
                            },
                            onPasteClipboardEntry = { entry ->
                                triggerHaptic()
                                pasteClipboardEntry(entry)
                            },
                            onTogglePinClipboard = { entry ->
                                triggerHaptic()
                                clipboardStore.togglePin(entry.id)
                                announceForTalkBack(if (entry.isPinned) "تم إلغاء التثبيت" else "تم التثبيت")
                            },
                            onDeleteClipboard = { entry ->
                                triggerHaptic()
                                clipboardStore.deleteEntry(entry.id)
                                announceForTalkBack("تم الحذف")
                            },
                            onOpenReplaceWords = {
                                triggerHaptic()
                                loadReplaceWordsFromActiveField(allowSelectAllFallback = true, announceCount = true)
                            },
                            onRefreshReplaceWords = {
                                triggerHaptic()
                                loadReplaceWordsFromActiveField(allowSelectAllFallback = true, announceCount = true)
                            },
                            onToggleReplaceWordEnding = { item ->
                                triggerHaptic()
                                toggleReplaceWordEnding(item)
                            },
                            onToggleReplaceWordDictionary = { item ->
                                triggerHaptic()
                                toggleReplaceWordDictionary(item)
                            },
                            onPunctuateFullField = {
                                triggerHaptic()
                                punctuateFullFieldText()
                            },
                            onRefreshEditText = {
                                triggerHaptic()
                                refreshEditTextSnapshot(announce = true)
                            },
                            onSelectEditTarget = { target ->
                                triggerHaptic()
                                editActiveTarget.value = target
                                if (editShowResults.value) {
                                    editShowResults.value = false
                                }
                                announceForTalkBack(target.labelAr)
                            },
                            onAppendEditText = { text ->
                                triggerHaptic()
                                appendToEditField(text)
                            },
                            onBackspaceEditText = {
                                triggerHaptic()
                                backspaceEditField()
                            },
                            onClearEditText = { target ->
                                triggerLongHaptic()
                                clearEditField(target)
                            },
                            onSearchEditOccurrences = {
                                triggerHaptic()
                                searchEditOccurrences()
                            },
                            onToggleEditOccurrence = { order ->
                                triggerHaptic()
                                toggleEditOccurrenceSelection(order)
                            },
                            onToggleEditSelectAll = {
                                triggerHaptic()
                                toggleEditSelectAllOccurrences()
                            },
                            onApplyEditReplace = {
                                triggerHaptic()
                                applyEditFindReplace()
                            },
                            onBackToEditTyping = {
                                triggerHaptic()
                                editShowResults.value = false
                                editStatus.value = null
                                announceForTalkBack("رجوع إلى لوحة الكتابة")
                            },
                            onSelectWritingStyle = { style ->
                                triggerHaptic()
                                startWritingStyleTransform(style, useCachedOriginal = (currentMode == KeyboardMode.WRITING_STYLES && styleOriginalText.isNotBlank()))
                            },
                            onApplyLastWritingStyle = {
                                triggerHaptic()
                                val last = WritingStyleCatalog.findById(openRouterStore.readConfig().lastStyleId)
                                if (last != null) {
                                    startWritingStyleTransform(last, useCachedOriginal = false)
                                }
                            },
                            onSelectAuthorTarget = { target ->
                                triggerHaptic()
                                authorActiveTarget.value = target
                                styleError.value = null
                                announceForTalkBack(target.labelAr)
                            },
                            onAppendAuthorText = { text ->
                                triggerHaptic()
                                appendToAuthorField(text)
                            },
                            onBackspaceAuthorText = {
                                triggerHaptic()
                                backspaceAuthorField()
                            },
                            onClearAuthorText = { target ->
                                triggerLongHaptic()
                                clearAuthorField(target)
                            },
                            onToggleAuthorWebSearch = {
                                triggerHaptic()
                                val next = !authorWebSearchEnabled.value
                                authorWebSearchEnabled.value = next
                                announceForTalkBack(if (next) "تم تفعيل البحث في الإنترنت" else "تم تعطيل البحث في الإنترنت")
                            },
                            onGenerateAuthorText = {
                                triggerHaptic()
                                startAuthorCompose()
                            },
                            onCancelWritingStyleRequest = {
                                cancelActiveStyleRequest(announce = true)
                            },
                            onReplaceWithStylePreview = {
                                triggerHaptic()
                                applyStylePreviewToField()
                            },
                            onCopyStylePreview = {
                                triggerHaptic()
                                copyStylePreviewToClipboard()
                            },
                            onRetryWritingStyle = {
                                triggerHaptic()
                                if (stylePreviewFromAuthor.value) {
                                    startAuthorCompose()
                                } else {
                                    val s = styleActiveStyle ?: return@FaseehKeyboardRoot
                                    startWritingStyleTransform(s, useCachedOriginal = true)
                                }
                            },
                            onUndoStyleApply = {
                                triggerHaptic()
                                undoLastStyleApply()
                            },
                            onDismissStyleUndo = {
                                styleUndoInfo.value = null
                                pendingUndoSnapshot = null
                            },
                            onOpenSettings = { sourceTag ->
                                keyRegistry.pendingRestoreFocusTag = sourceTag
                                openCompanionApp(MainActivity.EXTRA_TAB_SETTINGS)
                            },
                            onOpenOpenRouterSettings = {
                                keyRegistry.pendingRestoreFocusTag = "toolbar_writing_style_button"
                                openCompanionApp(MainActivity.EXTRA_TAB_SETTINGS)
                            },
                            onRefineFieldSelection = {
                                triggerHaptic()
                                refineCurrentTextInField()
                            },
                            restoreFocusRequest = curRestoreFocus,
                            onConsumeRestoreFocus = {
                                restoreFocusRequest.value = null
                            }
                        )
                    }
                }
            }
        }

        val liftHost = LiftToTypeFrameLayout(
            context = this,
            registry = keyRegistry,
            isHapticEnabled = { settingsStore.readSettings().hapticFeedback }
        ).apply {
            addView(composeView)
        }

        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
        liftHost.setViewTreeLifecycleOwner(this)
        liftHost.setViewTreeViewModelStoreOwner(this)
        liftHost.setViewTreeSavedStateRegistryOwner(this)
        composeView.setViewTreeLifecycleOwner(this)
        composeView.setViewTreeViewModelStoreOwner(this)
        composeView.setViewTreeSavedStateRegistryOwner(this)

        liftHostView = liftHost
        rootView = liftHost
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        return liftHost
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentEditorInfo = info
        val newSignature = buildFieldSignature(info)
        if (!restarting || newSignature != activeFieldSignature) {
            if (newSignature != activeFieldSignature) {
                activeFieldSignature = newSignature
                sessionCommittedBuffer.clear()
                fieldSnapshot = FieldTextSnapshot()
                replaceWordItems.value = emptyList()
                replaceWordsReadOnlyFallback.value = false
                editTextSnapshot = FieldTextSnapshot()
                editStatus.value = null
                editMatchCount.value = 0
                editOccurrences.value = emptyList()
                editSelectedOrders.value = emptySet()
                editShowResults.value = false
                editIsReadOnlyFallback.value = false
            }
        }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        clipboardStore.refreshAndPrune()

        // Restore focus to the toolbar button that opened Settings/Browser (never a typing key!)
        val restoreTag = keyRegistry.pendingRestoreFocusTag
        if (restoreTag != null) {
            keyRegistry.pendingRestoreFocusTag = null
            keyRegistry.notifyPanelSwitched()
            if (restoreTag == "toolbar_settings_button" || restoreTag == "toolbar_writing_style_button") {
                restoreFocusRequest.value = restoreTag to System.currentTimeMillis()
            }
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        speechController.cancel()
        spokenEmojiPickerTitle.value = null
        spokenEmojiPickerEntries.value = emptyList()
        keyRegistry.activeHoverKeyId = null
        keyRegistry.openVariantsKeyId = null
    }

    override fun onDestroy() {
        clipboardManager?.removePrimaryClipChangedListener(clipChangedListener)
        cancelActiveStyleRequest(announce = false)
        serviceScope.cancel()
        speechController.release()
        settingsStore.close()
        openRouterStore.close()
        store.clear()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    private fun switchKeyboardMode(next: KeyboardMode, announcement: String?) {
        val prev = keyboardMode.value
        if (next == prev) return

        // Stop any hover/lift gesture cleanly before mutating the panel tree
        liftHostView?.cancelPendingLift()
        keyRegistry.notifyPanelSwitched()
        spokenEmojiPickerTitle.value = null
        spokenEmojiPickerEntries.value = emptyList()

        val wasEdit = prev == KeyboardMode.EDIT_TEXT
        val isNowEdit = next == KeyboardMode.EDIT_TEXT
        isEditTextModeActive = isNowEdit

        if (next == KeyboardMode.WRITING_STYLES && prev != KeyboardMode.STYLE_PREVIEW) {
            // Fresh open: clear cached text so we read the active field accurately
            styleOriginalText = ""
            styleOriginalSnapshot = FieldTextSnapshot()
            styleError.value = null
            styleWasSelection = false
        }
        if (next == KeyboardMode.AUTHOR_COMPOSER) {
            styleError.value = null
        }

        keyboardMode.value = next
        liftHostView?.notifyAccessibilityTreeChanged()

        if (!wasEdit && isNowEdit) {
            openEditTextPanel()
        } else if (!announcement.isNullOrBlank()) {
            // Announce the new panel name ONCE without transferring focus to a typing key
            announceForTalkBack(announcement)
        }
    }

    private fun startWritingStyleTransform(style: WritingStyle, useCachedOriginal: Boolean) {
        val config = openRouterStore.readConfig()
        val apiKey = openRouterStore.readApiKey()
        if (!config.isReady || apiKey.isBlank()) {
            val msg = "إعدادات OpenRouter غير مكتملة."
            styleError.value = msg
            announceForTalkBack(msg)
            return
        }

        val proceedWithSource: (String, FieldTextSnapshot, Boolean) -> Unit = { sourceText, snapshot, wasSelection ->
            styleOriginalText = sourceText
            styleOriginalSnapshot = snapshot
            styleWasSelection = wasSelection
            styleActiveStyle = style
            styleSelectedId.value = style.id
            styleError.value = null
            styleLoading.value = true
            styleLoadingName.value = style.nameAr
            openRouterStore.saveLastStyleId(style.id)
            announceForTalkBack("تحويل النص جار")

            cancelActiveStyleRequest(announce = false)
            styleLoading.value = true
            styleLoadingName.value = style.nameAr

            activeStyleJob = serviceScope.launch {
                val freshConfig = openRouterStore.readConfig()
                val freshApiKey = openRouterStore.readApiKey()
                val res = OpenRouterClient.transformText(
                    config = freshConfig,
                    apiKey = freshApiKey,
                    style = style,
                    sourceText = sourceText,
                    onConnectionCreated = { conn -> activeHttpConnection = conn }
                )
                activeHttpConnection = null
                styleLoading.value = false
                styleLoadingName.value = null

                when (res) {
                    is OpenRouterResult.Success -> {
                        val polished = ArabicPunctuationEngine.punctuate(
                            input = res.text,
                            allowFinalPeriod = true,
                            applySpokenCommands = false
                        )
                        stylePreviewText.value = polished
                        stylePreviewName.value = style.nameAr
                        stylePreviewFromAuthor.value = false
                        styleError.value = null
                        liftHostView?.cancelPendingLift()
                        keyRegistry.notifyPanelSwitched()
                        keyboardMode.value = KeyboardMode.STYLE_PREVIEW
                        liftHostView?.notifyAccessibilityTreeChanged()
                        announceForTalkBack("معاينة النتيجة: ${style.nameAr}")
                    }
                    is OpenRouterResult.Error -> {
                        styleError.value = res.messageAr
                        announceForTalkBack(res.messageAr)
                    }
                }
            }
        }

        if (useCachedOriginal && styleOriginalText.isNotBlank()) {
            proceedWithSource(styleOriginalText, styleOriginalSnapshot, styleWasSelection)
            return
        }

        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotBlank()) {
            proceedWithSource(selected, FieldTextSnapshot(), true)
            return
        }

        readFullFieldText(allowSelectAllFallback = true) { snapshot ->
            if (snapshot.text.isBlank()) {
                val msg = "لا يوجد نص، اكتب أو أملِ نصًا أولًا."
                styleError.value = msg
                announceForTalkBack(msg)
                return@readFullFieldText
            }
            if (!snapshot.canReplaceInField) {
                val msg = "تعذر قراءة النص كاملًا من هذا الحقل."
                styleError.value = msg
                announceForTalkBack(msg)
                return@readFullFieldText
            }
            proceedWithSource(snapshot.text, snapshot, false)
        }
    }

    private fun cancelActiveStyleRequest(announce: Boolean) {
        val hadJob = activeStyleJob?.isActive == true
        activeStyleJob?.cancel()
        activeStyleJob = null
        try {
            activeHttpConnection?.disconnect()
        } catch (_: Exception) {
        }
        activeHttpConnection = null
        styleLoading.value = false
        styleLoadingName.value = null
        if (announce && hadJob) {
            announceForTalkBack("تم إلغاء الطلب")
        }
    }

    private fun appendToAuthorField(text: String, addLeadingSpace: Boolean = false) {
        styleError.value = null
        val flow = if (authorActiveTarget.value == AuthorFieldTarget.OUTLINE) authorOutline else authorInstructions
        val current = flow.value
        val next = if (addLeadingSpace && current.isNotEmpty() && !current.last().isWhitespace()) {
            "$current $text"
        } else {
            current + text
        }
        flow.value = next
    }

    private fun backspaceAuthorField() {
        styleError.value = null
        val flow = if (authorActiveTarget.value == AuthorFieldTarget.OUTLINE) authorOutline else authorInstructions
        if (flow.value.isNotEmpty()) {
            flow.value = flow.value.dropLast(1)
        }
    }

    private fun clearAuthorField(target: AuthorFieldTarget) {
        styleError.value = null
        val flow = if (target == AuthorFieldTarget.OUTLINE) authorOutline else authorInstructions
        flow.value = ""
        announceForTalkBack("تم مسح ${target.labelAr}")
    }

    private fun startAuthorCompose() {
        val config = openRouterStore.readConfig()
        val apiKey = openRouterStore.readApiKey()
        if (!config.isReady || apiKey.isBlank()) {
            val msg = "إعدادات OpenRouter غير مكتملة."
            styleError.value = msg
            announceForTalkBack(msg)
            return
        }
        val outline = authorOutline.value.trim()
        if (outline.isEmpty()) {
            val msg = "اكتب رؤوس الأقلام أو فكرة الموضوع أولًا."
            styleError.value = msg
            announceForTalkBack(msg)
            return
        }
        val instructions = authorInstructions.value.trim()

        cancelActiveStyleRequest(announce = false)
        styleError.value = null
        styleLoading.value = true
        styleLoadingName.value = "المؤلف"
        announceForTalkBack("جاري تأليف النص")

        activeStyleJob = serviceScope.launch {
            val res = OpenRouterClient.composeText(
                config = config,
                apiKey = apiKey,
                outline = outline,
                writingInstructions = instructions,
                enableWebSearch = authorWebSearchEnabled.value,
                onConnectionCreated = { conn -> activeHttpConnection = conn }
            )
            activeHttpConnection = null
            styleLoading.value = false
            styleLoadingName.value = null

            when (res) {
                is OpenRouterResult.Success -> {
                    stylePreviewText.value = res.text
                    stylePreviewName.value = "المؤلف"
                    stylePreviewFromAuthor.value = true
                    styleError.value = null
                    liftHostView?.cancelPendingLift()
                    keyRegistry.notifyPanelSwitched()
                    keyboardMode.value = KeyboardMode.STYLE_PREVIEW
                    liftHostView?.notifyAccessibilityTreeChanged()
                    announceForTalkBack("تم تأليف النص. يمكنك نسخه أو إدراجه في الحقل.")
                }
                is OpenRouterResult.Error -> {
                    styleError.value = res.messageAr
                    announceForTalkBack(res.messageAr)
                }
            }
        }
    }

    private fun copyStylePreviewToClipboard() {
        val result = stylePreviewText.value
        if (result.isBlank()) return
        clipboardManager?.setPrimaryClip(ClipData.newPlainText("نتيجة أسلوب الكتابة", result))
        clipboardStore.capturePrimaryClip(clipboardManager)
        announceForTalkBack("تم النسخ")
    }

    private fun applyStylePreviewToField() {
        val ic = currentInputConnection ?: return
        val result = stylePreviewText.value
        if (result.isBlank()) return

        if (stylePreviewFromAuthor.value) {
            ic.commitText(result, 1)
            switchKeyboardMode(KeyboardMode.ALPHA, "تم إدراج النص في الحقل")
            return
        }

        val applied = if (styleWasSelection) {
            val currentSel = ic.getSelectedText(0)?.toString()
            if (currentSel == styleOriginalText || !currentSel.isNullOrEmpty()) {
                ic.commitText(result, 1)
                true
            } else {
                false
            }
        } else {
            applyFullSnapshotChange(styleOriginalSnapshot, result)
        }

        if (applied) {
            pendingUndoSnapshot = FieldTextSnapshot(
                text = result,
                mode = if (styleOriginalSnapshot.mode != FieldReadMode.NONE) styleOriginalSnapshot.mode else FieldReadMode.SURROUNDING,
                beforeLen = result.length,
                afterLen = 0,
                originalSelStart = result.length,
                originalSelEnd = result.length
            )
            pendingUndoWasSelection = styleWasSelection
            pendingUndoReplacedLen = result.length
            pendingUndoOriginalText = styleOriginalText
            styleUndoInfo.value = StyleUndoInfo(
                previousText = styleOriginalText,
                styleNameAr = stylePreviewName.value
            )
            if (!styleWasSelection) {
                syncSnapshotsAfterFullUpdate(styleOriginalSnapshot.mode, result)
            }
            switchKeyboardMode(KeyboardMode.ALPHA, "تم استبدال النص")
        } else {
            val msg = "تعذر تعديل النص في هذا الحقل."
            styleError.value = msg
            announceForTalkBack(msg)
        }
    }

    private fun undoLastStyleApply() {
        val ic = currentInputConnection ?: return
        val original = pendingUndoOriginalText
        if (original.isEmpty() && styleUndoInfo.value == null) return

        val ok = if (pendingUndoWasSelection) {
            ic.deleteSurroundingText(pendingUndoReplacedLen, 0)
            ic.commitText(original, 1)
            true
        } else {
            val snap = pendingUndoSnapshot
            if (snap != null) applyFullSnapshotChange(snap, original) else false
        }

        if (ok) {
            if (!pendingUndoWasSelection && pendingUndoSnapshot != null) {
                syncSnapshotsAfterFullUpdate(pendingUndoSnapshot!!.mode, original)
            }
            styleUndoInfo.value = null
            pendingUndoSnapshot = null
            pendingUndoOriginalText = ""
            announceForTalkBack("تم التراجع واستعادة النص الأصلي")
        } else {
            announceForTalkBack("تعذر التراجع في هذا الحقل")
        }
    }

    private fun handleDictationFinal(
        raw: String,
        pauseAnchors: List<String> = emptyList()
    ) {
        val settings = settingsStore.readSettings()
        val usePunct = settings.autoPunctuation && !isEditTextModeActive
        val useSpokenPunct = settings.spokenPunctuationCommands
        val useSpokenEmoji = settings.spokenEmojiCommands
        val refinedResult = ArabicTextRefiner.refineDictationUtterance(
            rawInput = raw,
            allowedTaaMarbutaWords = taaMarbutaStore.wordSet(),
            fixTaaMarbuta = settings.autoTaaMarbutaFix,
            addPunctuation = usePunct,
            applySpokenPunctuationCommands = useSpokenPunct,
            applySpokenEmojiCommands = useSpokenEmoji,
            convertEnglishBrands = settings.autoEnglishBrands,
            convertSpokenNumbers = settings.convertSpokenNumbers,
            pauseAnchors = pauseAnchors
        )
        val refined = refinedResult.refined

        // If user said a spoken emoji category (e.g. "حط لي ضحك"), open the manual dropdown picker!
        val pickerTitle = refinedResult.emojiPickerTitle
        if (refinedResult.emojiPickerEntries.isNotEmpty() && !pickerTitle.isNullOrBlank()) {
            spokenEmojiPickerTitle.value = pickerTitle
            spokenEmojiPickerEntries.value = refinedResult.emojiPickerEntries
            announceForTalkBack("قائمة $pickerTitle، ${refinedResult.emojiPickerEntries.size} رمز")
        }

        if (refined.isEmpty()) return

        // If «تعديل النص» or «المؤلف» is open, dictate directly into the active box
        if (keyboardMode.value == KeyboardMode.AUTHOR_COMPOSER) {
            appendToAuthorField(refined.trim(), addLeadingSpace = true)
            return
        }
        if (isEditTextModeActive) {
            appendToEditField(refined.trim(), addLeadingSpace = true)
            return
        }

        val ic = currentInputConnection
        val now = System.currentTimeMillis()
        val recentResume = lastDictationEndMs > 0L && (now - lastDictationEndMs) <= 15_000L
        val beforeTail = ic?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        val trimmedTail = beforeTail.trimEnd()

        // If the previous mic close put a premature "." and the user quickly continues the same idea
        // (e.g. "بس...", "عشان...", "لأنه...", "اللي...", "وكمان..."), turn that "." into "، "!
        var replacedPrematurePeriod = false
        if (usePunct && recentResume && trimmedTail.endsWith(".") && !trimmedTail.endsWith("...")) {
            val prevClause = trimmedTail.dropLast(1).substringAfterLast('.').substringAfterLast('؟').substringAfterLast('!').trim()
            val shouldContinue = ArabicTextRefiner.isContinuationClause(refined) ||
                ArabicTextRefiner.isIncompleteClause(prevClause)
            if (shouldContinue && ic != null) {
                val trailingSpaces = beforeTail.length - trimmedTail.length
                val deleteLen = trailingSpaces + 1 // period + any trailing space
                val replacement = if (ArabicTextRefiner.isIncompleteClause(prevClause)) " " else "، "
                ic.deleteSurroundingText(deleteLen, 0)
                ic.commitText(replacement + refined, 1)
                appendSessionBuffer(replacement + refined)
                replacedPrematurePeriod = true
            }
        }

        if (!replacedPrematurePeriod) {
            val before = beforeTail.takeLast(1)
            val needsSpace = before.isNotEmpty() && !before.last().isWhitespace()
            val payload = if (needsSpace) " $refined" else refined
            commitTextSafely(payload)
            appendSessionBuffer(payload)
        }
        lastDictationEndMs = now

        // Silently update replace-word snapshot after dictation without stealing selection or interrupting TalkBack
        rootView?.postDelayed({
            loadReplaceWordsFromActiveField(allowSelectAllFallback = false, announceCount = false)
        }, 60L)

        if (settings.autoReadbackTts) {
            speechController.speakArabic(refined)
        }
    }

    private fun refineCurrentTextInField() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val settings = settingsStore.readSettings()
        val allowSet = taaMarbutaStore.wordSet()
        if (selected.isNotBlank()) {
            val res = ArabicTextRefiner.smartFixFullText(
                rawInput = selected,
                allowedTaaMarbutaWords = allowSet,
                fixTaaMarbuta = settings.autoTaaMarbutaFix,
                convertEnglishBrands = settings.autoEnglishBrands,
                convertSpokenNumbers = settings.convertSpokenNumbers
            )
            if (res.refined != selected) {
                ic.commitText(res.refined, 1)
                announceForTalkBack("تم التصحيح: ${res.refined}")
            } else {
                announceForTalkBack("النص مضبوط ولا يحتاج تصحيحًا.")
            }
            return
        }

        readFullFieldText(allowSelectAllFallback = true) { snapshot ->
            if (snapshot.text.isBlank()) {
                announceForTalkBack("لا يوجد نص لتصحيحه.")
                return@readFullFieldText
            }
            if (!snapshot.canReplaceInField) {
                announceForTalkBack("تعذر تعديل النص تلقائيًا في هذا الحقل")
                return@readFullFieldText
            }
            val res = ArabicTextRefiner.smartFixFullText(
                rawInput = snapshot.text,
                allowedTaaMarbutaWords = allowSet,
                fixTaaMarbuta = settings.autoTaaMarbutaFix,
                convertEnglishBrands = settings.autoEnglishBrands,
                convertSpokenNumbers = settings.convertSpokenNumbers
            )
            if (res.refined != snapshot.text) {
                val applied = applyFullSnapshotChange(snapshot, res.refined)
                if (applied) {
                    syncSnapshotsAfterFullUpdate(snapshot.mode, res.refined)
                    val summary = if (res.changes.isNotEmpty()) {
                        "تم التصحيح: ${res.changes.joinToString("، ")}"
                    } else {
                        "تم التصحيح: ${res.refined}"
                    }
                    announceForTalkBack(summary)
                } else {
                    announceForTalkBack("تعذر تعديل النص تلقائيًا في هذا الحقل")
                }
            } else {
                announceForTalkBack("النص مضبوط ولا يحتاج تصحيحًا.")
            }
        }
    }

    private fun readFullFieldText(allowSelectAllFallback: Boolean, onReady: (FieldTextSnapshot) -> Unit) {
        val ic = currentInputConnection
        if (ic == null) {
            onReady(FieldTextSnapshot())
            return
        }

        // Layer 1 & 2: Silent full-field read via ExtractedText, then Before+After cursor text
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val before = ic.getTextBeforeCursor(10_000, 0)?.toString()
        val after = ic.getTextAfterCursor(10_000, 0)?.toString()
        val direct = FieldTextSnapshotResolver.resolveFromDirectReads(
            extractedText = extracted?.text?.toString(),
            extractedSelStart = extracted?.selectionStart ?: -1,
            extractedSelEnd = extracted?.selectionEnd ?: -1,
            beforeCursor = before,
            afterCursor = after
        )

        if (direct != null) {
            onReady(direct)
            return
        }

        // Layer 3: Select-All fallback for stubborn browser/WebView/chat editors
        if (allowSelectAllFallback) {
            val didSelectAll = ic.performContextMenuAction(android.R.id.selectAll)
            if (didSelectAll) {
                val immediate = ic.getSelectedText(0)?.toString().orEmpty()
                if (immediate.isNotEmpty()) {
                    ic.setSelection(immediate.length, immediate.length)
                    onReady(FieldTextSnapshotResolver.fromSelectAll(immediate))
                    return
                }
                rootView?.postDelayed({
                    val delayedIc = currentInputConnection
                    val delayed = delayedIc?.getSelectedText(0)?.toString().orEmpty()
                    if (delayed.isNotEmpty()) {
                        delayedIc?.setSelection(delayed.length, delayed.length)
                        onReady(FieldTextSnapshotResolver.fromSelectAll(delayed))
                    } else {
                        val cached = sessionCommittedBuffer.toString()
                        val fallback = if (cached.isNotBlank()) {
                            FieldTextSnapshotResolver.fromSessionCache(cached)
                        } else {
                            FieldTextSnapshot()
                        }
                        onReady(fallback)
                    }
                }, 70L)
                return
            }
        }

        // Layer 4: In-session dictated/typed cache (read-only fallback if editor completely blocks reads)
        val cached = sessionCommittedBuffer.toString()
        val fallback = if (cached.isNotBlank()) {
            FieldTextSnapshotResolver.fromSessionCache(cached)
        } else {
            FieldTextSnapshot()
        }
        onReady(fallback)
    }

    private fun applyFullSnapshotChange(current: FieldTextSnapshot, updatedText: String): Boolean {
        val ic = currentInputConnection ?: return false
        if (!current.canReplaceInField) return false

        ic.beginBatchEdit()
        return try {
            when (current.mode) {
                FieldReadMode.EXTRACTED -> {
                    ic.setSelection(0, current.text.length)
                    ic.commitText(updatedText, 1)
                    true
                }

                FieldReadMode.SURROUNDING -> {
                    ic.deleteSurroundingText(current.beforeLen, current.afterLen)
                    ic.commitText(updatedText, 1)
                    true
                }

                FieldReadMode.SELECT_ALL -> {
                    ic.setSelection(0, current.text.length)
                    val check = ic.getSelectedText(0)?.toString()
                    if (check == current.text) {
                        ic.commitText(updatedText, 1)
                        true
                    } else {
                        ic.setSelection(current.text.length, current.text.length)
                        false
                    }
                }

                else -> false
            }
        } finally {
            ic.endBatchEdit()
        }
    }

    private fun syncSnapshotsAfterFullUpdate(mode: FieldReadMode, updatedText: String) {
        val updated = FieldTextSnapshot(
            text = updatedText,
            mode = mode,
            beforeLen = updatedText.length,
            afterLen = 0,
            originalSelStart = updatedText.length,
            originalSelEnd = updatedText.length
        )
        applySnapshot(updated, announceCount = false)
        editTextSnapshot = updated
        editIsReadOnlyFallback.value = updated.mode == FieldReadMode.SESSION_CACHE
        updateEditMatchCount()
    }

    private fun punctuateFullFieldText() {
        readFullFieldText(allowSelectAllFallback = true) { snapshot ->
            if (snapshot.text.isBlank()) {
                announceForTalkBack("لا يوجد نص لإضافة علامات الترقيم إليه")
                return@readFullFieldText
            }
            if (!snapshot.canReplaceInField) {
                announceForTalkBack("تعذر تعديل النص تلقائيًا في هذا الحقل")
                return@readFullFieldText
            }
            val result = ArabicTextRefiner.punctuateFullText(snapshot.text)
            if (result.refined == snapshot.text) {
                announceForTalkBack("علامات الترقيم مضبوطة مسبقًا")
                return@readFullFieldText
            }
            val applied = applyFullSnapshotChange(snapshot, result.refined)
            if (applied) {
                syncSnapshotsAfterFullUpdate(snapshot.mode, result.refined)
                announceForTalkBack("تمت إضافة علامات الترقيم للنص")
            } else {
                announceForTalkBack("تعذر تعديل النص تلقائيًا في هذا الحقل")
            }
        }
    }

    private fun openEditTextPanel() {
        editActiveTarget.value = EditTextFieldTarget.ORIGINAL
        editStatus.value = null
        editShowResults.value = false
        editSelectedOrders.value = emptySet()
        refreshEditTextSnapshot(announce = true)
    }

    private fun refreshEditTextSnapshot(announce: Boolean) {
        readFullFieldText(allowSelectAllFallback = true) { snapshot ->
            editTextSnapshot = snapshot
            editIsReadOnlyFallback.value = snapshot.mode == FieldReadMode.SESSION_CACHE || snapshot.mode == FieldReadMode.NONE
            updateEditMatchCount()
            if (editShowResults.value) {
                val refreshed = TextFindReplacer.findOccurrences(snapshot.text, editFindQuery.value)
                editOccurrences.value = refreshed
                editSelectedOrders.value = emptySet()
                if (refreshed.isEmpty()) {
                    editShowResults.value = false
                }
            }
            if (announce) {
                val msg = when {
                    snapshot.mode == FieldReadMode.NONE || snapshot.text.isBlank() ->
                        "تعديل النص. لا يوجد نص في الحقل الحالي"
                    snapshot.mode == FieldReadMode.SESSION_CACHE ->
                        "تعديل النص. تعذر التعديل التلقائي داخل هذا الحقل"
                    else -> "تعديل النص. اكتب الكلمة الأصلية والكلمة البديلة ثم اضغط بحث"
                }
                announceForTalkBack(msg)
            }
        }
    }

    private fun updateEditMatchCount() {
        val target = editFindQuery.value
        val found = TextFindReplacer.findOccurrences(editTextSnapshot.text, target)
        editMatchCount.value = found.size
        if (!editShowResults.value) {
            editOccurrences.value = found
        }
    }

    private fun appendToEditField(text: String, addLeadingSpace: Boolean = false) {
        editStatus.value = null
        val target = editActiveTarget.value
        val flow = if (target == EditTextFieldTarget.ORIGINAL) editFindQuery else editReplaceQuery
        val current = flow.value
        val next = if (addLeadingSpace && current.isNotEmpty() && !current.last().isWhitespace()) {
            "$current $text"
        } else {
            current + text
        }
        flow.value = next
        if (target == EditTextFieldTarget.ORIGINAL) {
            editShowResults.value = false
            editSelectedOrders.value = emptySet()
            updateEditMatchCount()
        }
    }

    private fun backspaceEditField() {
        editStatus.value = null
        val target = editActiveTarget.value
        val flow = if (target == EditTextFieldTarget.ORIGINAL) editFindQuery else editReplaceQuery
        if (flow.value.isNotEmpty()) {
            flow.value = removeLastGraphemeOrCodePoint(flow.value)
            if (target == EditTextFieldTarget.ORIGINAL) {
                editShowResults.value = false
                editSelectedOrders.value = emptySet()
                updateEditMatchCount()
            }
        }
    }

    private fun clearEditField(target: EditTextFieldTarget) {
        editStatus.value = null
        val flow = if (target == EditTextFieldTarget.ORIGINAL) editFindQuery else editReplaceQuery
        flow.value = ""
        if (target == EditTextFieldTarget.ORIGINAL) {
            editShowResults.value = false
            editSelectedOrders.value = emptySet()
            editOccurrences.value = emptyList()
            updateEditMatchCount()
        }
        announceForTalkBack("تم مسح ${target.labelAr}")
    }

    private fun searchEditOccurrences() {
        val target = normalizeEditSearchTarget(editFindQuery.value)
        if (target.isEmpty()) {
            val msg = "اكتب النص أو الرمز أو الإيموجي الأصلي أولًا"
            editStatus.value = EditTextReplaceStatus(msg, isError = true)
            announceForTalkBack(msg)
            return
        }

        readFullFieldText(allowSelectAllFallback = true) { snapshot ->
            editTextSnapshot = snapshot
            editIsReadOnlyFallback.value = snapshot.mode == FieldReadMode.SESSION_CACHE || snapshot.mode == FieldReadMode.NONE

            if (!snapshot.canReplaceInField) {
                val msg = "تعذر تعديل النص تلقائيًا في هذا الحقل"
                editStatus.value = EditTextReplaceStatus(msg, isError = true)
                editShowResults.value = false
                announceForTalkBack(msg)
                return@readFullFieldText
            }

            val found = TextFindReplacer.findOccurrences(snapshot.text, target)
            editOccurrences.value = found
            editMatchCount.value = found.size
            editSelectedOrders.value = emptySet()

            if (found.isEmpty()) {
                editShowResults.value = false
                val msg = "لم يتم العثور على «$target» في النص"
                editStatus.value = EditTextReplaceStatus(msg, isError = true)
                announceForTalkBack(msg)
            } else {
                editStatus.value = null
                editShowResults.value = true
                val countPhrase = when (found.size) {
                    1 -> "موضع واحد"
                    2 -> "موضعين"
                    else -> "${found.size} مواضع"
                }
                announceForTalkBack("تم العثور على $countPhrase. حدّد ما تريد حذفه أو استبداله أو اختر الجميع.")
            }
        }
    }

    private fun toggleEditOccurrenceSelection(order: Int) {
        val current = editSelectedOrders.value.toMutableSet()
        val nowSelected = if (order in current) {
            current.remove(order)
            false
        } else {
            current.add(order)
            true
        }
        editSelectedOrders.value = current
        val label = TextFindReplacer.ordinalLabelAr(order)
        announceForTalkBack(if (nowSelected) "تم تحديد $label" else "تم إلغاء تحديد $label")
    }

    private fun toggleEditSelectAllOccurrences() {
        val all = editOccurrences.value
        if (all.isEmpty()) return
        val currentlyAll = editSelectedOrders.value.size == all.size
        if (currentlyAll) {
            editSelectedOrders.value = emptySet()
            announceForTalkBack("تم إلغاء تحديد الجميع")
        } else {
            editSelectedOrders.value = all.map { it.order }.toSet()
            announceForTalkBack("تم تحديد الجميع، عدد المواضع ${all.size}")
        }
    }

    private fun applyEditFindReplace() {
        val target = normalizeEditSearchTarget(editFindQuery.value)
        val replacement = editReplaceQuery.value.trim()
        val isDelete = replacement.isEmpty()
        val chosenOrders = editSelectedOrders.value
        if (target.isEmpty()) {
            val msg = "اكتب النص أو الرمز أو الإيموجي الأصلي أولًا"
            editStatus.value = EditTextReplaceStatus(msg, isError = true)
            announceForTalkBack(msg)
            return
        }
        if (chosenOrders.isEmpty()) {
            val msg = "حدّد موضعًا واحدًا على الأقل أو اختر الجميع"
            editStatus.value = EditTextReplaceStatus(msg, isError = true)
            announceForTalkBack(msg)
            return
        }

        val currentOccurrences = editOccurrences.value
        val snapshot = editTextSnapshot
        if (!snapshot.canReplaceInField) {
            val msg = "تعذر تعديل النص تلقائيًا في هذا الحقل"
            editStatus.value = EditTextReplaceStatus(msg, isError = true)
            announceForTalkBack(msg)
            return
        }

        val result = TextFindReplacer.replaceSelected(
            source = snapshot.text,
            occurrences = currentOccurrences,
            selectedOrders = chosenOrders,
            rawReplacement = replacement
        )
        if (result.replacements == 0) {
            val msg = "تعذر العثور على المواضع المحددة، اضغط بحث مجددًا"
            editStatus.value = EditTextReplaceStatus(msg, isError = true)
            editShowResults.value = false
            editSelectedOrders.value = emptySet()
            announceForTalkBack(msg)
            return
        }

        val applied = applyFullSnapshotChange(snapshot, result.updatedText)
        if (applied) {
            syncSnapshotsAfterFullUpdate(snapshot.mode, result.updatedText)
            val countLabel = when (result.replacements) {
                1 -> "موضع واحد"
                2 -> "موضعين"
                else -> "${result.replacements} مواضع"
            }

            // If we did a partial literal replacement where the new text contains the old one, close results to avoid confusion.
            val replacementReMatchesTarget = !result.usedWholeWord && replacement.isNotEmpty() && replacement.contains(target)
            val remaining = if (replacementReMatchesTarget) {
                emptyList()
            } else {
                TextFindReplacer.findOccurrences(result.updatedText, target)
            }

            if (remaining.isNotEmpty()) {
                editOccurrences.value = remaining
                editMatchCount.value = remaining.size
                editSelectedOrders.value = emptySet()
                editShowResults.value = true
                val remLabel = when (remaining.size) {
                    1 -> "موضع واحد"
                    2 -> "موضعين"
                    else -> "${remaining.size} مواضع"
                }
                val actionDone = if (isDelete) "تم حذف" else "تم استبدال"
                val msg = "$actionDone $countLabel. متبقٍ $remLabel."
                editStatus.value = EditTextReplaceStatus(msg, isError = false)
                announceForTalkBack(msg)
            } else {
                val msg = if (isDelete) {
                    "تم الحذف: «$target» ($countLabel)"
                } else {
                    "تم الاستبدال: «$target» ← «$replacement» ($countLabel)"
                }
                editStatus.value = EditTextReplaceStatus(msg, isError = false)
                editFindQuery.value = ""
                editReplaceQuery.value = ""
                editActiveTarget.value = EditTextFieldTarget.ORIGINAL
                editMatchCount.value = 0
                editOccurrences.value = emptyList()
                editSelectedOrders.value = emptySet()
                editShowResults.value = false
                announceForTalkBack(msg)
            }
        } else {
            val msg = "تعذر تعديل النص تلقائيًا في هذا الحقل"
            editStatus.value = EditTextReplaceStatus(msg, isError = true)
            announceForTalkBack(msg)
        }
    }

    private fun loadReplaceWordsFromActiveField(allowSelectAllFallback: Boolean, announceCount: Boolean) {
        readFullFieldText(allowSelectAllFallback) { snapshot ->
            applySnapshot(snapshot, announceCount)
        }
    }

    private fun applySnapshot(snapshot: FieldTextSnapshot, announceCount: Boolean) {
        fieldSnapshot = snapshot
        val items = ReplaceWordsExtractor.extract(snapshot.text, taaMarbutaStore.wordSet())
        replaceWordItems.value = items
        replaceWordsReadOnlyFallback.value = snapshot.mode == FieldReadMode.SESSION_CACHE

        if (announceCount) {
            val msg = when {
                items.isEmpty() -> "لا توجد كلمات تنتهي بالتاء المربوطة أو الهاء"
                snapshot.mode == FieldReadMode.SESSION_CACHE ->
                    "استبدال الكلمات، ${items.size} كلمة من ذاكرة الجلسة"
                else -> "استبدال الكلمات، ${items.size} كلمة"
            }
            announceForTalkBack(msg)
        }
    }

    private fun toggleReplaceWordEnding(item: ReplaceableWordItem) {
        val ic = currentInputConnection ?: return
        val current = fieldSnapshot
        if (!current.canReplaceInField) {
            announceForTalkBack("تعذر الاستبدال التلقائي داخل هذا الحقل")
            return
        }

        val updatedSnapshot = current.withToggledItem(item) ?: return
        val newWord = item.toggledWord
        val updatedEnding = newWord.last().toString()

        ic.beginBatchEdit()
        val applied = try {
                when (current.mode) {
                    FieldReadMode.EXTRACTED -> {
                        ic.setSelection(item.endIndex - 1, item.endIndex)
                        ic.commitText(updatedEnding, 1)
                        val maxLen = updatedSnapshot.text.length
                        if (current.originalSelStart >= 0 && current.originalSelEnd >= 0) {
                            ic.setSelection(
                                current.originalSelStart.coerceIn(0, maxLen),
                                current.originalSelEnd.coerceIn(0, maxLen)
                            )
                        }
                        true
                    }

                    FieldReadMode.SURROUNDING -> {
                        ic.deleteSurroundingText(current.beforeLen, current.afterLen)
                        ic.commitText(updatedSnapshot.text, 1)
                        if (current.afterLen > 0) {
                            val targetPos = (updatedSnapshot.text.length - current.afterLen).coerceAtLeast(0)
                            ic.setSelection(targetPos, targetPos)
                        }
                        true
                    }

                    FieldReadMode.SELECT_ALL -> {
                        // Verify exact selection match before replacing so WebViews never duplicate the message!
                        ic.setSelection(0, current.text.length)
                        val check = ic.getSelectedText(0)?.toString()
                        if (check == current.text) {
                            ic.commitText(updatedSnapshot.text, 1)
                            true
                        } else {
                            // Clear failed partial selection safely without duplicating text
                            ic.setSelection(current.text.length, current.text.length)
                            false
                        }
                    }

                    else -> false
                }
        } finally {
            ic.endBatchEdit()
        }

        if (applied) {
            applySnapshot(updatedSnapshot, announceCount = false)
            announceForTalkBack("تم الاستبدال إلى $newWord")
        } else {
            announceForTalkBack("تعذر تعديل النص تلقائيًا في هذا الحقل")
        }
    }

    private fun toggleReplaceWordDictionary(item: ReplaceableWordItem) {
        if (item.isInDictionary) {
            val keyToDelete = item.matchedDictionaryKey ?: return
            taaMarbutaStore.deleteWord(keyToDelete)
            announceForTalkBack("تم حذف $keyToDelete من القاموس")
        } else {
            val keyToAdd = item.suggestedDictionaryKey
            val res = taaMarbutaStore.addWord(keyToAdd)
            if (res.isSuccess) {
                announceForTalkBack("تمت إضافة $keyToAdd إلى القاموس")
            } else {
                res.exceptionOrNull()?.message?.let { announceForTalkBack(it) }
            }
        }
        applySnapshot(fieldSnapshot, announceCount = false)
    }

    private fun buildFieldSignature(info: EditorInfo?): String {
        if (info == null) return ""
        return "${info.packageName}|${info.fieldId}|${info.inputType}"
    }

    private fun appendSessionBuffer(text: String) {
        if (text.isEmpty()) return
        if (sessionCommittedBuffer.length + text.length > 8_000) {
            sessionCommittedBuffer.delete(0, sessionCommittedBuffer.length + text.length - 8_000)
        }
        sessionCommittedBuffer.append(text)
    }

    private fun pasteClipboardEntry(entry: ClipboardEntry): Boolean {
        if (entry.type == ClipboardEntryType.TEXT) {
            commitTextSafely(entry.text)
            announceForTalkBack("تم لصق: ${entry.text}")
            return true
        }

        val ic = currentInputConnection
        val editorInfo = currentEditorInfo
        val supportedMimes = if (editorInfo != null) {
            EditorInfoCompat.getContentMimeTypes(editorInfo)
        } else {
            emptyArray()
        }
        val acceptsImage = supportedMimes.any { mime ->
            ClipDescription.compareMimeTypes(mime, "image/png") ||
                ClipDescription.compareMimeTypes(mime, "image/*")
        }

        if (ic != null && editorInfo != null && acceptsImage) {
            val uri = try {
                clipboardStore.imageUriFor(entry)
            } catch (_: Exception) {
                null
            }
            if (uri != null) {
                val contentInfo = InputContentInfoCompat(
                    uri,
                    ClipDescription("صورة منسوخة", arrayOf("image/png")),
                    null
                )
                val flags = InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
                val ok = InputConnectionCompat.commitContent(ic, editorInfo, contentInfo, flags, null)
                if (ok) {
                    announceForTalkBack("تم لصق الصورة")
                    return true
                }
            }
        }

        announceForTalkBack("لصق الصورة غير ممكن هنا")
        Toast.makeText(this, "لصق الصورة غير ممكن هنا", Toast.LENGTH_SHORT).show()
        return false
    }

    private fun commitTextSafely(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            announceForTalkBack("تم حذف النص المحدد")
        } else {
            val beforeOne = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            val deletedGlyph = if (beforeOne.isNotEmpty()) {
                val lastCp = beforeOne.codePointBefore(beforeOne.length)
                String(Character.toChars(lastCp))
            } else {
                ""
            }
            val deleted = ic.deleteSurroundingTextInCodePoints(1, 0)
            if (!deleted) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
            }
            if (deletedGlyph.isNotEmpty()) {
                val spoken = KeyboardLayouts.accessibilityLabelFor(deletedGlyph)
                announceForTalkBack(spoken)
            }
        }
    }

    /**
     * Strictly backward-only gradual word delete (used during long-press when «الحذف السريع» is OFF).
     * NEVER reads or deletes any text after the cursor!
     */
    private fun handleBackspaceWord() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        val deleteCount = computeBackwardWordDeleteLength(before)
        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
        } else {
            val deleted = ic.deleteSurroundingTextInCodePoints(1, 0)
            if (!deleted) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
            }
        }
    }

    private fun handleClearAllText() {
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        try {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted?.text != null) {
                val len = extracted.text.length
                if (len > 0) {
                    ic.setSelection(0, len)
                    ic.commitText("", 1)
                }
            } else {
                val beforeLen = ic.getTextBeforeCursor(100_000, 0)?.length ?: 0
                val afterLen = ic.getTextAfterCursor(100_000, 0)?.length ?: 0
                if (beforeLen > 0 || afterLen > 0) {
                    ic.deleteSurroundingText(beforeLen, afterLen)
                } else {
                    ic.performContextMenuAction(android.R.id.selectAll)
                    ic.commitText("", 1)
                }
            }
        } finally {
            ic.endBatchEdit()
        }
        sessionCommittedBuffer.clear()
        fieldSnapshot = FieldTextSnapshot()
        replaceWordItems.value = emptyList()
        replaceWordsReadOnlyFallback.value = false
        editTextSnapshot = FieldTextSnapshot()
        editMatchCount.value = 0
        editOccurrences.value = emptyList()
        editSelectedOrders.value = emptySet()
        editShowResults.value = false
        editStatus.value = null
        announceForTalkBack("تم حذف النص بالكامل")
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val info = currentEditorInfo
        val actionId = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_UNSPECIFIED
        val noEnterAction = (info?.imeOptions?.and(EditorInfo.IME_FLAG_NO_ENTER_ACTION) ?: 0) != 0

        if (!noEnterAction &&
            (actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_SEND ||
                actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_NEXT)
        ) {
            ic.performEditorAction(actionId)
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun openCompanionApp(targetTab: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_TAB, targetTab)
        }
        startActivity(intent)
    }

    private fun announceForTalkBack(message: String) {
        rootView?.post {
            @Suppress("DEPRECATION")
            rootView?.announceForAccessibility(message)
        }
    }

    private fun triggerHaptic() {
        if (!settingsStore.readSettings().hapticFeedback) return
        rootView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun triggerLongHaptic() {
        if (!settingsStore.readSettings().hapticFeedback) return
        rootView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun resolveEnterLabel(info: EditorInfo?): String {
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_UNSPECIFIED
        return when (action) {
            EditorInfo.IME_ACTION_SEARCH -> "بحث"
            EditorInfo.IME_ACTION_SEND -> "إرسال"
            EditorInfo.IME_ACTION_NEXT -> "التالي"
            EditorInfo.IME_ACTION_GO -> "انتقال"
            EditorInfo.IME_ACTION_DONE -> "تم"
            else -> "الإدخال"
        }
    }
}
