package com.example.ime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ClipboardEntry
import com.example.data.ClipboardStore
import com.example.data.FaseehSettings
import com.example.data.OpenRouterConfig
import com.example.data.WritingStyle
import com.example.data.WritingStyleCatalog
import com.example.engine.SpokenEmojiEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class KeyboardMode(val panelNameAr: String) {
    ALPHA("لوحة الحروف"),
    NUMBERS("لوحة الأرقام"),
    SYMBOLS("لوحة الرموز"),
    EMOJI("لوحة الإيموجي"),
    CLIPBOARD("الحافظة"),
    REPLACE_WORDS("استبدال الكلمات"),
    EDIT_TEXT("تعديل النص"),
    WRITING_STYLES("لوحة أسلوب الكتابة"),
    AUTHOR_COMPOSER("المؤلف"),
    STYLE_PREVIEW("معاينة أسلوب الكتابة")
}

@Composable
fun FaseehKeyboardRoot(
    settings: FaseehSettings,
    speechState: SpeechUiState,
    enterLabel: String,
    mode: KeyboardMode,
    openRouterConfig: OpenRouterConfig,
    clipboardStore: ClipboardStore,
    clipboardEntries: List<ClipboardEntry>,
    replaceWordItems: List<ReplaceableWordItem>,
    replaceWordsReadOnlyFallback: Boolean,
    editFindQuery: String,
    editReplaceQuery: String,
    editActiveTarget: EditTextFieldTarget,
    editMatchCount: Int,
    editOccurrences: List<TextMatchOccurrence>,
    editSelectedOrders: Set<Int>,
    editShowResults: Boolean,
    editIsReadOnlyFallback: Boolean,
    editStatus: EditTextReplaceStatus?,
    styleLoading: Boolean,
    styleLoadingName: String?,
    styleError: String?,
    styleSelectedId: String?,
    stylePreviewText: String,
    stylePreviewName: String,
    stylePreviewFromAuthor: Boolean,
    styleUndoInfo: StyleUndoInfo?,
    authorOutlineText: String,
    authorInstructionsText: String,
    authorActiveTarget: AuthorFieldTarget,
    authorWebSearchEnabled: Boolean,
    spokenEmojiPickerTitle: String? = null,
    spokenEmojiPickerEntries: List<SpokenEmojiEntry> = emptyList(),
    onRequestModeChange: (KeyboardMode, String?) -> Unit,
    onCommitText: (String) -> Unit,
    onBackspace: () -> Unit,
    onBackspaceWord: () -> Unit = onBackspace,
    onClearAll: () -> Unit,
    onEnter: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSelectEmoji: (String) -> Unit,
    onPickSpokenEmoji: (SpokenEmojiEntry) -> Unit = { onSelectEmoji(it.emoji) },
    onDismissSpokenEmojiPicker: () -> Unit = {},
    onOpenClipboard: () -> Unit,
    onPasteClipboardEntry: (ClipboardEntry) -> Boolean,
    onTogglePinClipboard: (ClipboardEntry) -> Unit,
    onDeleteClipboard: (ClipboardEntry) -> Unit,
    onOpenReplaceWords: () -> Unit,
    onRefreshReplaceWords: () -> Unit,
    onToggleReplaceWordEnding: (ReplaceableWordItem) -> Unit,
    onToggleReplaceWordDictionary: (ReplaceableWordItem) -> Unit,
    onPunctuateFullField: () -> Unit,
    onRefreshEditText: () -> Unit,
    onSelectEditTarget: (EditTextFieldTarget) -> Unit,
    onAppendEditText: (String) -> Unit,
    onBackspaceEditText: () -> Unit,
    onClearEditText: (EditTextFieldTarget) -> Unit,
    onSearchEditOccurrences: () -> Unit,
    onToggleEditOccurrence: (Int) -> Unit,
    onToggleEditSelectAll: () -> Unit,
    onApplyEditReplace: () -> Unit,
    onBackToEditTyping: () -> Unit,
    onSelectWritingStyle: (WritingStyle) -> Unit,
    onApplyLastWritingStyle: () -> Unit,
    onSelectAuthorTarget: (AuthorFieldTarget) -> Unit,
    onAppendAuthorText: (String) -> Unit,
    onBackspaceAuthorText: () -> Unit,
    onClearAuthorText: (AuthorFieldTarget) -> Unit,
    onToggleAuthorWebSearch: () -> Unit,
    onGenerateAuthorText: () -> Unit,
    onCancelWritingStyleRequest: () -> Unit,
    onReplaceWithStylePreview: () -> Unit,
    onCopyStylePreview: () -> Unit,
    onRetryWritingStyle: () -> Unit,
    onUndoStyleApply: () -> Unit,
    onDismissStyleUndo: () -> Unit,
    onOpenSettings: (sourceButtonTag: String) -> Unit,
    onOpenOpenRouterSettings: () -> Unit,
    onRefineFieldSelection: () -> Unit,
    restoreFocusRequest: Pair<String, Long>? = null,
    onConsumeRestoreFocus: () -> Unit = {}
) {
    val registry = LocalKeyboardKeyRegistry.current
    var isShifted by remember { mutableStateOf(false) }
    var isCapsLock by remember { mutableStateOf(false) }
    var searchTargetMode by remember { mutableStateOf<KeyboardMode?>(null) }
    var emojiQuery by remember { mutableStateOf("") }
    var symbolsPage by remember { mutableIntStateOf(1) }
    var editInputSubMode by remember { mutableStateOf(KeyboardMode.ALPHA) }

    val rowHeight = settings.keyboardHeight.rowHeightDp
    val isArabic = settings.keyboardLanguage == "ar"
    val lastStyle = remember(openRouterConfig.lastStyleId) {
        WritingStyleCatalog.findById(openRouterConfig.lastStyleId)
    }

    // Clear stale typing-key bounds whenever panel or language switches so old keys disappear immediately
    LaunchedEffect(mode, isArabic, symbolsPage, editInputSubMode) {
        if (mode != KeyboardMode.EMOJI) {
            searchTargetMode = null
        }
        if (mode != KeyboardMode.EDIT_TEXT) {
            editInputSubMode = KeyboardMode.ALPHA
        }
    }

    val switchMode: (KeyboardMode) -> Unit = { next ->
        if (next != mode) {
            registry?.notifyPanelSwitched()
            val announcement = when (next) {
                KeyboardMode.ALPHA -> if (isArabic) "لوحة الحروف العربية" else "English letters keyboard"
                else -> next.panelNameAr
            }
            onRequestModeChange(next, announcement)
        }
    }

    val handleKeyCommit: (String) -> Unit = { glyph ->
        when {
            mode == KeyboardMode.AUTHOR_COMPOSER -> onAppendAuthorText(glyph)
            mode == KeyboardMode.EDIT_TEXT -> onAppendEditText(glyph)
            searchTargetMode == KeyboardMode.EMOJI -> emojiQuery += glyph
            else -> onCommitText(glyph)
        }
        if (isShifted && !isCapsLock) isShifted = false
    }

    val handleBackspace: () -> Unit = {
        when {
            mode == KeyboardMode.AUTHOR_COMPOSER -> onBackspaceAuthorText()
            mode == KeyboardMode.EDIT_TEXT -> onBackspaceEditText()
            searchTargetMode == KeyboardMode.EMOJI -> if (emojiQuery.isNotEmpty()) emojiQuery = removeLastGraphemeOrCodePoint(emojiQuery)
            else -> onBackspace()
        }
    }

    val handleBackspaceWord: () -> Unit = {
        when {
            mode == KeyboardMode.AUTHOR_COMPOSER -> onBackspaceAuthorText()
            mode == KeyboardMode.EDIT_TEXT -> onBackspaceEditText()
            searchTargetMode == KeyboardMode.EMOJI -> {
                val trimLen = computeBackwardWordDeleteLength(emojiQuery)
                if (trimLen > 0) emojiQuery = emojiQuery.dropLast(trimLen)
            }
            else -> onBackspaceWord()
        }
    }

    val handleClearAll: () -> Unit = {
        when {
            mode == KeyboardMode.AUTHOR_COMPOSER -> onClearAuthorText(authorActiveTarget)
            mode == KeyboardMode.EDIT_TEXT -> onClearEditText(editActiveTarget)
            searchTargetMode == KeyboardMode.EMOJI -> emojiQuery = ""
            else -> onClearAll()
        }
    }

    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableIntStateOf(0) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    rootOriginInWindow = coords.positionInWindow()
                    rootWidthPx = coords.size.width
                }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. PERSISTENT TOP TOOLBAR — never destroyed on panel switches!
            KeyboardToolbar(
                mode = mode,
                speechState = speechState,
                onToggleMic = onToggleMic,
                onSelectWritingStyles = {
                    if (mode == KeyboardMode.WRITING_STYLES || mode == KeyboardMode.AUTHOR_COMPOSER || mode == KeyboardMode.STYLE_PREVIEW) {
                        switchMode(KeyboardMode.ALPHA)
                    } else {
                        switchMode(KeyboardMode.WRITING_STYLES)
                    }
                },
                onPunctuateFullField = onPunctuateFullField,
                onSelectEditText = {
                    switchMode(if (mode == KeyboardMode.EDIT_TEXT) KeyboardMode.ALPHA else KeyboardMode.EDIT_TEXT)
                },
                onSelectClipboard = {
                    if (mode == KeyboardMode.CLIPBOARD) {
                        switchMode(KeyboardMode.ALPHA)
                    } else {
                        onOpenClipboard()
                        switchMode(KeyboardMode.CLIPBOARD)
                    }
                },
                onSelectReplaceWords = {
                    if (mode == KeyboardMode.REPLACE_WORDS) {
                        switchMode(KeyboardMode.ALPHA)
                    } else {
                        onOpenReplaceWords()
                        switchMode(KeyboardMode.REPLACE_WORDS)
                    }
                },
                onSelectEmoji = {
                    if (mode == KeyboardMode.EDIT_TEXT) {
                        registry?.notifyPanelSwitched()
                        editInputSubMode = if (editInputSubMode == KeyboardMode.EMOJI) KeyboardMode.ALPHA else KeyboardMode.EMOJI
                    } else {
                        switchMode(if (mode == KeyboardMode.EMOJI) KeyboardMode.ALPHA else KeyboardMode.EMOJI)
                    }
                },
                onSelectNumbers = {
                    if (mode == KeyboardMode.EDIT_TEXT) {
                        registry?.notifyPanelSwitched()
                        editInputSubMode = if (editInputSubMode == KeyboardMode.NUMBERS) KeyboardMode.ALPHA else KeyboardMode.NUMBERS
                    } else {
                        switchMode(if (mode == KeyboardMode.NUMBERS) KeyboardMode.ALPHA else KeyboardMode.NUMBERS)
                    }
                },
                onSelectSymbols = {
                    if (mode == KeyboardMode.EDIT_TEXT) {
                        registry?.notifyPanelSwitched()
                        editInputSubMode = if (editInputSubMode == KeyboardMode.SYMBOLS) KeyboardMode.ALPHA else KeyboardMode.SYMBOLS
                    } else {
                        switchMode(if (mode == KeyboardMode.SYMBOLS) KeyboardMode.ALPHA else KeyboardMode.SYMBOLS)
                    }
                },
                onRefineField = onRefineFieldSelection,
                onOpenSettings = { onOpenSettings("toolbar_settings_button") },
                restoreFocusRequest = restoreFocusRequest,
                onConsumeRestoreFocus = onConsumeRestoreFocus
            )

            // Post-replacement Undo bar (in-memory only, zero history stored)
            AnimatedVisibility(visible = styleUndoInfo != null && mode == KeyboardMode.ALPHA) {
                styleUndoInfo?.let { info ->
                    StyleUndoBanner(
                        info = info,
                        onUndo = onUndoStyleApply,
                        onDismiss = onDismissStyleUndo
                    )
                }
            }

            // Live Speech Dictation visual strip
            AnimatedVisibility(
                visible = speechState.status == SpeechStatus.LISTENING
            ) {
                DictationBanner(
                    speechState = speechState,
                    onStopMic = onToggleMic
                )
            }

            // Spoken emoji category dropdown picker (e.g. after saying «حط لي ضحك»)
            AnimatedVisibility(
                visible = spokenEmojiPickerEntries.isNotEmpty() && !spokenEmojiPickerTitle.isNullOrBlank()
            ) {
                if (spokenEmojiPickerEntries.isNotEmpty() && !spokenEmojiPickerTitle.isNullOrBlank()) {
                    SpokenEmojiPickerPanel(
                        categoryTitle = spokenEmojiPickerTitle,
                        entries = spokenEmojiPickerEntries,
                        onPickEmoji = onPickSpokenEmoji,
                        onDismiss = onDismissSpokenEmojiPicker
                    )
                }
            }

            // Quick Arabic Punctuation Bar (only on ALPHA when enabled)
            if (settings.showPunctuationBar && mode == KeyboardMode.ALPHA && searchTargetMode == null) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .semantics { isTraversalGroup = true },
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(KeyboardLayouts.quickPunctuationBar) { punct ->
                            KeyboardKeySurface(
                                keyId = "qpunct_$punct",
                                label = punct,
                                contentDesc = KeyboardLayouts.accessibilityLabelFor(punct),
                                modifier = Modifier
                                    .height(40.dp)
                                    .width(42.dp),
                                isSpecial = true,
                                registerInLiftRegistry = true,
                                onClick = { onCommitText(punct) }
                            )
                        }
                    }
                }
            }

            // 2. PANEL CONTENT — stays inside the SAME root view; switcher nodes survive intact!
            when (mode) {
                KeyboardMode.CLIPBOARD -> {
                    ClipboardKeyboardPanel(
                        entries = clipboardEntries,
                        clipboardStore = clipboardStore,
                        onPasteEntry = { entry ->
                            if (onPasteClipboardEntry(entry)) {
                                switchMode(KeyboardMode.ALPHA)
                            }
                        },
                        onTogglePin = onTogglePinClipboard,
                        onDeleteEntry = onDeleteClipboard,
                        onClose = { switchMode(KeyboardMode.ALPHA) }
                    )
                }

                KeyboardMode.REPLACE_WORDS -> {
                    ReplaceWordsKeyboardPanel(
                        items = replaceWordItems,
                        isReadOnlyFallback = replaceWordsReadOnlyFallback,
                        onToggleWordEnding = onToggleReplaceWordEnding,
                        onAddOrRemoveFromDictionary = onToggleReplaceWordDictionary,
                        onRefresh = onRefreshReplaceWords,
                        onClose = { switchMode(KeyboardMode.ALPHA) }
                    )
                }

                KeyboardMode.WRITING_STYLES -> {
                    WritingStylesKeyboardPanel(
                        isConfigured = openRouterConfig.isReady,
                        temperature = openRouterConfig.temperature,
                        isLoading = styleLoading,
                        loadingStyleName = styleLoadingName,
                        errorMessage = styleError,
                        selectedStyleId = styleSelectedId,
                        lastStyle = lastStyle,
                        onApplyLastStyle = onApplyLastWritingStyle,
                        onSelectStyle = onSelectWritingStyle,
                        onOpenAuthor = { switchMode(KeyboardMode.AUTHOR_COMPOSER) },
                        onCancelRequest = onCancelWritingStyleRequest,
                        onOpenOpenRouterSettings = onOpenOpenRouterSettings,
                        onClose = { switchMode(KeyboardMode.ALPHA) }
                    )
                }

                KeyboardMode.AUTHOR_COMPOSER -> {
                    AuthorComposerPanel(
                        outlineText = authorOutlineText,
                        instructionsText = authorInstructionsText,
                        activeTarget = authorActiveTarget,
                        webSearchEnabled = authorWebSearchEnabled,
                        isConfigured = openRouterConfig.isReady,
                        temperature = openRouterConfig.temperature,
                        isLoading = styleLoading,
                        errorMessage = styleError,
                        onSelectTarget = onSelectAuthorTarget,
                        onClearTarget = onClearAuthorText,
                        onToggleWebSearch = onToggleAuthorWebSearch,
                        onGenerate = onGenerateAuthorText,
                        onCancelRequest = onCancelWritingStyleRequest,
                        onOpenOpenRouterSettings = onOpenOpenRouterSettings,
                        onBackToStyles = { switchMode(KeyboardMode.WRITING_STYLES) },
                        onClose = { switchMode(KeyboardMode.ALPHA) }
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .slideToLiftModifier(registry)
                        ) {
                            AlphaTypingRowsLtr(
                                isArabic = isArabic,
                                isShifted = isShifted || isCapsLock,
                                isCapsLock = isCapsLock,
                                showNumberRow = false,
                                rowHeightDp = (rowHeight - 6).coerceAtLeast(42),
                                quickDeleteAll = settings.quickDeleteAll,
                                onCommitKey = handleKeyCommit,
                                onBackspace = handleBackspace,
                                onBackspaceWord = handleBackspaceWord,
                                onClearAll = handleClearAll,
                                onToggleShift = { isShifted = !isShifted }
                            )
                            PersistentBottomBarLtr(
                                mode = KeyboardMode.ALPHA,
                                isArabic = isArabic,
                                symbolsPage = symbolsPage,
                                rowHeightDp = rowHeight.coerceAtLeast(48),
                                spaceLabel = "مسافة",
                                enterLabel = "سطر جديد",
                                quickDeleteAll = settings.quickDeleteAll,
                                onPrimarySwitch = { switchMode(KeyboardMode.NUMBERS) },
                                onSecondarySwitch = { handleKeyCommit(if (isArabic) "،" else ",") },
                                onSymbolsPageToggle = {},
                                onToggleLanguage = {
                                    registry?.notifyPanelSwitched()
                                    onToggleLanguage()
                                },
                                onSpace = { handleKeyCommit(" ") },
                                onPeriod = { handleKeyCommit(".") },
                                onCommitVariant = { v -> handleKeyCommit(v) },
                                onBackspace = handleBackspace,
                                onBackspaceWord = handleBackspaceWord,
                                onClearAll = handleClearAll,
                                onEnter = { handleKeyCommit("\n") }
                            )
                        }
                    }
                }

                KeyboardMode.STYLE_PREVIEW -> {
                    WritingStylePreviewPanel(
                        styleNameAr = stylePreviewName,
                        resultText = stylePreviewText,
                        isLoading = styleLoading,
                        errorMessage = styleError,
                        isAuthorMode = stylePreviewFromAuthor,
                        onReplaceOriginal = onReplaceWithStylePreview,
                        onCopyResult = onCopyStylePreview,
                        onRetrySameStyle = onRetryWritingStyle,
                        onChooseAnotherStyle = {
                            switchMode(if (stylePreviewFromAuthor) KeyboardMode.AUTHOR_COMPOSER else KeyboardMode.WRITING_STYLES)
                        },
                        onCancel = {
                            onCancelWritingStyleRequest()
                            switchMode(KeyboardMode.ALPHA)
                        }
                    )
                }

                KeyboardMode.EDIT_TEXT -> {
                    EditTextFindReplacePanel(
                        targetQuery = editFindQuery,
                        replacementQuery = editReplaceQuery,
                        activeTarget = editActiveTarget,
                        activeInputSubMode = editInputSubMode,
                        matchCount = editMatchCount,
                        occurrences = editOccurrences,
                        selectedOrders = editSelectedOrders,
                        showResults = editShowResults,
                        isReadOnlyFallback = editIsReadOnlyFallback,
                        status = editStatus,
                        onSelectTarget = onSelectEditTarget,
                        onSelectInputSubMode = { sub ->
                            registry?.notifyPanelSwitched()
                            editInputSubMode = sub
                        },
                        onClearTarget = onClearEditText,
                        onSearchOccurrences = onSearchEditOccurrences,
                        onToggleOccurrence = onToggleEditOccurrence,
                        onToggleSelectAll = onToggleEditSelectAll,
                        onApplySelectedReplace = onApplyEditReplace,
                        onBackToTyping = onBackToEditTyping,
                        onRefreshField = onRefreshEditText,
                        onClose = { switchMode(KeyboardMode.ALPHA) }
                    )
                    if (!editShowResults) {
                        if (editInputSubMode == KeyboardMode.EMOJI) {
                            EmojiKeyboardPanel(
                                recentEmojis = settings.recentEmojis,
                                searchQuery = "",
                                isSearchActive = false,
                                onToggleSearch = {},
                                onClearSearch = {},
                                onSelectEmoji = { emoji -> onAppendEditText(emoji) },
                                onBackspace = handleBackspace,
                                onClearAll = handleClearAll,
                                onBackToAlpha = {
                                    registry?.notifyPanelSwitched()
                                    editInputSubMode = KeyboardMode.ALPHA
                                },
                                onQuickSearchChip = {}
                            )
                        } else {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .slideToLiftModifier(registry)
                                ) {
                                    when (editInputSubMode) {
                                        KeyboardMode.NUMBERS -> {
                                            NumbersKeyboardPanel(
                                                rowHeightDp = (rowHeight - 8).coerceAtLeast(40),
                                                onCommitDigit = handleKeyCommit
                                            )
                                        }
                                        KeyboardMode.SYMBOLS -> {
                                            SymbolsKeyboardPanel(
                                                page = symbolsPage,
                                                rowHeightDp = (rowHeight - 8).coerceAtLeast(40),
                                                onCommitSymbol = handleKeyCommit
                                            )
                                        }
                                        else -> {
                                            AlphaTypingRowsLtr(
                                                isArabic = isArabic,
                                                isShifted = isShifted || isCapsLock,
                                                isCapsLock = isCapsLock,
                                                showNumberRow = false,
                                                rowHeightDp = (rowHeight - 10).coerceAtLeast(38),
                                                quickDeleteAll = settings.quickDeleteAll,
                                                onCommitKey = handleKeyCommit,
                                                onBackspace = handleBackspace,
                                                onBackspaceWord = handleBackspaceWord,
                                                onClearAll = handleClearAll,
                                                onToggleShift = { isShifted = !isShifted }
                                            )
                                        }
                                    }
                                    PersistentBottomBarLtr(
                                        mode = editInputSubMode,
                                        isArabic = isArabic,
                                        symbolsPage = symbolsPage,
                                        rowHeightDp = rowHeight.coerceAtLeast(48),
                                        spaceLabel = if (editActiveTarget == EditTextFieldTarget.ORIGINAL) "النص أو الرمز الأصلي" else "البديل",
                                        enterLabel = if (editActiveTarget == EditTextFieldTarget.ORIGINAL) "التالي" else "بحث",
                                        quickDeleteAll = settings.quickDeleteAll,
                                        onPrimarySwitch = {
                                            registry?.notifyPanelSwitched()
                                            editInputSubMode = when (editInputSubMode) {
                                                KeyboardMode.ALPHA -> KeyboardMode.NUMBERS
                                                else -> KeyboardMode.ALPHA
                                            }
                                        },
                                        onSecondarySwitch = {
                                            registry?.notifyPanelSwitched()
                                            when (editInputSubMode) {
                                                KeyboardMode.ALPHA -> handleKeyCommit(if (isArabic) "،" else ",")
                                                KeyboardMode.NUMBERS -> editInputSubMode = KeyboardMode.SYMBOLS
                                                KeyboardMode.SYMBOLS -> editInputSubMode = KeyboardMode.NUMBERS
                                                else -> Unit
                                            }
                                        },
                                        onSymbolsPageToggle = {
                                            registry?.notifyPanelSwitched()
                                            symbolsPage = if (symbolsPage == 1) 2 else 1
                                        },
                                        onToggleLanguage = {
                                            registry?.notifyPanelSwitched()
                                            onToggleLanguage()
                                        },
                                        onSpace = { handleKeyCommit(" ") },
                                        onPeriod = { handleKeyCommit(".") },
                                        onCommitVariant = { v -> handleKeyCommit(v) },
                                        onBackspace = handleBackspace,
                                        onBackspaceWord = handleBackspaceWord,
                                        onClearAll = handleClearAll,
                                        onEnter = {
                                            if (editActiveTarget == EditTextFieldTarget.ORIGINAL) {
                                                onSelectEditTarget(EditTextFieldTarget.REPLACEMENT)
                                            } else {
                                                onSearchEditOccurrences()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                KeyboardMode.EMOJI -> {
                    EmojiKeyboardPanel(
                        recentEmojis = settings.recentEmojis,
                        searchQuery = emojiQuery,
                        isSearchActive = searchTargetMode == KeyboardMode.EMOJI,
                        onToggleSearch = {
                            searchTargetMode =
                                if (searchTargetMode == KeyboardMode.EMOJI) null else KeyboardMode.EMOJI
                        },
                        onClearSearch = { emojiQuery = "" },
                        onSelectEmoji = { emoji -> onSelectEmoji(emoji) },
                        onBackspace = handleBackspace,
                        onClearAll = handleClearAll,
                        onBackToAlpha = {
                            searchTargetMode = null
                            switchMode(KeyboardMode.ALPHA)
                        },
                        onQuickSearchChip = { q -> emojiQuery = q }
                    )
                    if (searchTargetMode == KeyboardMode.EMOJI) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .slideToLiftModifier(registry)
                            ) {
                                AlphaTypingRowsLtr(
                                    isArabic = isArabic,
                                    isShifted = isShifted || isCapsLock,
                                    isCapsLock = isCapsLock,
                                    showNumberRow = false,
                                    rowHeightDp = (rowHeight - 8).coerceAtLeast(38),
                                    quickDeleteAll = settings.quickDeleteAll,
                                    onCommitKey = handleKeyCommit,
                                    onBackspace = handleBackspace,
                                    onBackspaceWord = handleBackspaceWord,
                                    onClearAll = handleClearAll,
                                    onToggleShift = { isShifted = !isShifted }
                                )
                                PersistentBottomBarLtr(
                                    mode = KeyboardMode.ALPHA,
                                    isArabic = isArabic,
                                    symbolsPage = symbolsPage,
                                    rowHeightDp = (rowHeight - 6).coerceAtLeast(42),
                                    spaceLabel = "مسافة",
                                    enterLabel = "تم",
                                    quickDeleteAll = settings.quickDeleteAll,
                                    onPrimarySwitch = { switchMode(KeyboardMode.NUMBERS) },
                                    onSecondarySwitch = { handleKeyCommit(if (isArabic) "،" else ",") },
                                    onSymbolsPageToggle = {},
                                    onToggleLanguage = {
                                        registry?.notifyPanelSwitched()
                                        onToggleLanguage()
                                    },
                                    onSpace = { handleKeyCommit(" ") },
                                    onPeriod = { handleKeyCommit(".") },
                                    onCommitVariant = { v -> handleKeyCommit(v) },
                                    onBackspace = handleBackspace,
                                    onBackspaceWord = handleBackspaceWord,
                                    onClearAll = handleClearAll,
                                    onEnter = { searchTargetMode = null }
                                )
                            }
                        }
                    }
                }

                // ALPHA, NUMBERS, and SYMBOLS share the EXACT SAME PersistentBottomBarLtr node!
                KeyboardMode.ALPHA, KeyboardMode.NUMBERS, KeyboardMode.SYMBOLS -> {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .slideToLiftModifier(registry)
                        ) {
                            when (mode) {
                                KeyboardMode.ALPHA -> {
                                    AlphaTypingRowsLtr(
                                        isArabic = isArabic,
                                        isShifted = isShifted || isCapsLock,
                                        isCapsLock = isCapsLock,
                                        showNumberRow = settings.showNumberRow,
                                        rowHeightDp = rowHeight,
                                        quickDeleteAll = settings.quickDeleteAll,
                                        onCommitKey = handleKeyCommit,
                                        onBackspace = handleBackspace,
                                        onBackspaceWord = handleBackspaceWord,
                                        onClearAll = handleClearAll,
                                        onToggleShift = {
                                            if (isCapsLock) {
                                                isCapsLock = false
                                                isShifted = false
                                            } else if (isShifted) {
                                                isCapsLock = true
                                            } else {
                                                isShifted = true
                                            }
                                        }
                                    )
                                }

                                KeyboardMode.NUMBERS -> {
                                    NumbersKeyboardPanel(
                                        rowHeightDp = rowHeight,
                                        onCommitDigit = handleKeyCommit
                                    )
                                }

                                KeyboardMode.SYMBOLS -> {
                                    SymbolsKeyboardPanel(
                                        page = symbolsPage,
                                        rowHeightDp = rowHeight,
                                        onCommitSymbol = handleKeyCommit
                                    )
                                }

                                else -> Unit
                            }

                            // 3. PERSISTENT BOTTOM CONTROL BAR — button identity survives ALPHA <-> NUMBERS <-> SYMBOLS!
                            PersistentBottomBarLtr(
                                mode = mode,
                                isArabic = isArabic,
                                symbolsPage = symbolsPage,
                                rowHeightDp = rowHeight,
                                spaceLabel = if (mode == KeyboardMode.ALPHA) {
                                    if (isArabic) "العربية" else "English"
                                } else {
                                    "مسافة"
                                },
                                enterLabel = enterLabel,
                                quickDeleteAll = settings.quickDeleteAll,
                                onPrimarySwitch = {
                                    when (mode) {
                                        KeyboardMode.ALPHA -> switchMode(KeyboardMode.NUMBERS)
                                        KeyboardMode.NUMBERS, KeyboardMode.SYMBOLS -> switchMode(KeyboardMode.ALPHA)
                                        else -> switchMode(KeyboardMode.ALPHA)
                                    }
                                },
                                onSecondarySwitch = {
                                    when (mode) {
                                        KeyboardMode.ALPHA -> handleKeyCommit(if (isArabic) "،" else ",")
                                        KeyboardMode.NUMBERS -> switchMode(KeyboardMode.SYMBOLS)
                                        KeyboardMode.SYMBOLS -> switchMode(KeyboardMode.NUMBERS)
                                        else -> Unit
                                    }
                                },
                                onSymbolsPageToggle = {
                                    registry?.notifyPanelSwitched()
                                    symbolsPage = if (symbolsPage == 1) 2 else 1
                                },
                                onToggleLanguage = {
                                    registry?.notifyPanelSwitched()
                                    onToggleLanguage()
                                },
                                onSpace = { handleKeyCommit(" ") },
                                onPeriod = { handleKeyCommit(".") },
                                onCommitVariant = { v -> handleKeyCommit(v) },
                                onBackspace = handleBackspace,
                                onBackspaceWord = handleBackspaceWord,
                                onClearAll = handleClearAll,
                                onEnter = onEnter
                            )
                        }
                    }
                }
            }
            }

            if (registry != null && registry.hasOpenVariants) {
                VariantPopupStrip(
                    registry = registry,
                    rootOriginInWindow = rootOriginInWindow,
                    rootWidthPx = rootWidthPx
                )
            }
        }
    }
}

@Composable
private fun KeyboardToolbar(
    mode: KeyboardMode,
    speechState: SpeechUiState,
    onToggleMic: () -> Unit,
    onSelectWritingStyles: () -> Unit,
    onPunctuateFullField: () -> Unit,
    onSelectEditText: () -> Unit,
    onSelectClipboard: () -> Unit,
    onSelectReplaceWords: () -> Unit,
    onSelectEmoji: () -> Unit,
    onSelectNumbers: () -> Unit,
    onSelectSymbols: () -> Unit,
    onRefineField: () -> Unit,
    onOpenSettings: () -> Unit,
    restoreFocusRequest: Pair<String, Long>? = null,
    onConsumeRestoreFocus: () -> Unit = {}
) {
    val settingsFocusRequester = remember { FocusRequester() }
    val writingStylesFocusRequester = remember { FocusRequester() }
    LaunchedEffect(restoreFocusRequest) {
        val req = restoreFocusRequest ?: return@LaunchedEffect
        delay(180L)
        try {
            when (req.first) {
                "toolbar_settings_button" -> settingsFocusRequester.requestFocus()
                "toolbar_writing_style_button" -> writingStylesFocusRequester.requestFocus()
            }
        } catch (_: Exception) {
        }
        onConsumeRestoreFocus()
    }

    val isListening = speechState.status == SpeechStatus.LISTENING || speechState.status == SpeechStatus.PROCESSING

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .semantics { isTraversalGroup = true },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Mic button (Version A TalkBack + subtle pulse while listening)
        val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
        val pulseScale by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = if (isListening) 1.05f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mic_scale"
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .height(48.dp)
                .scale(pulseScale)
                .clickable(onClick = onToggleMic)
                .testTag("toolbar_mic_button")
                .semantics {
                    role = Role.Button
                    contentDescription = if (isListening) "إيقاف الميكروفون" else "ميكروفون"
                    stateDescription = if (isListening) "جاري الاستماع" else "متوقف"
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = null,
                    tint = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isListening) "إيقاف" else "ميكروفون",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        // Scrollable action buttons (all 48.dp targets, never registered in lift-to-type typing registry!)
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // New Writing Styles button («أسلوب الكتابة»)
            IconButton(
                onClick = onSelectWritingStyles,
                modifier = Modifier
                    .focusRequester(writingStylesFocusRequester)
                    .testTag("toolbar_writing_style_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "أسلوب الكتابة"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoFixHigh,
                    contentDescription = null,
                    tint = if (mode == KeyboardMode.WRITING_STYLES || mode == KeyboardMode.AUTHOR_COMPOSER || mode == KeyboardMode.STYLE_PREVIEW) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onPunctuateFullField,
                modifier = Modifier
                    .testTag("toolbar_punctuate_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "علامات الترقيم"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.EditNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp)
                )
            }

            IconButton(
                onClick = onSelectEditText,
                modifier = Modifier
                    .testTag("toolbar_edit_text_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "تعديل النص"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.FindReplace,
                    contentDescription = null,
                    tint = if (mode == KeyboardMode.EDIT_TEXT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onSelectClipboard,
                modifier = Modifier
                    .testTag("toolbar_clipboard_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "الحافظة"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    tint = if (mode == KeyboardMode.CLIPBOARD) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onSelectReplaceWords,
                modifier = Modifier
                    .testTag("toolbar_replace_words_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "استبدال الكلمات"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    tint = if (mode == KeyboardMode.REPLACE_WORDS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onRefineField,
                modifier = Modifier
                    .testTag("toolbar_smart_fix_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "تصحيح ذكي"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onSelectEmoji,
                modifier = Modifier
                    .testTag("toolbar_emoji_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "الإيموجي"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.EmojiEmotions,
                    contentDescription = null,
                    tint = if (mode == KeyboardMode.EMOJI) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onSelectNumbers,
                modifier = Modifier
                    .testTag("toolbar_numbers_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "أرقام"
                    }
            ) {
                Text(
                    text = "123",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (mode == KeyboardMode.NUMBERS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onSelectSymbols,
                modifier = Modifier
                    .testTag("toolbar_symbols_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "رموز"
                    }
            ) {
                Text(
                    text = "؟!",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (mode == KeyboardMode.SYMBOLS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .focusRequester(settingsFocusRequester)
                    .testTag("toolbar_settings_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "الإعدادات"
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DictationBanner(
    speechState: SpeechUiState,
    onStopMic: () -> Unit
) {
    val displayText = speechState.liveText.trim().ifBlank { "جاري الاستماع..." }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = speechState.status == SpeechStatus.LISTENING, onClick = onStopMic)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val barScale = (0.4f + speechState.rmsDb / 14f).coerceIn(0.4f, 1.3f)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { i ->
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height((10 + i * 4).dp * barScale)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Text(
                text = displayText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Enables slide-across-keys + Lift-to-Type for regular touch (TalkBack OFF).
 * When TalkBack Touch Exploration IS active, LiftToTypeFrameLayout handles hover-exit lift-to-type.
 * Cancels typing if the finger lifts outside the typing grid bounds!
 */
@Composable
private fun Modifier.slideToLiftModifier(registry: KeyboardKeyRegistry?): Modifier {
    if (registry == null) return this
    var gridOrigin by remember { mutableStateOf(Offset.Zero) }
    var gridWidth by remember { mutableIntStateOf(0) }
    var gridHeight by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    return this
        .onGloballyPositioned { coords ->
            gridOrigin = coords.positionInWindow()
            gridWidth = coords.size.width
            gridHeight = coords.size.height
        }
        .pointerInput(registry) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (registry.isTouchExplorationActive) return@awaitEachGesture
                if (registry.hasOpenVariants) {
                    registry.dismissVariants()
                    return@awaitEachGesture
                }
                registry.clearSwitchSuppressionOnFreshDown()
                val startHit = registry.findKeyAt(
                    windowX = down.position.x + gridOrigin.x,
                    windowY = down.position.y + gridOrigin.y
                ) ?: return@awaitEachGesture

                var currentKey: RegisteredKey? = startHit
                var popupOpened = false
                registry.activeHoverKeyId = startHit.id

                fun scheduleLongPress(target: RegisteredKey): Job? {
                    if (target.variants.isNullOrEmpty() || target.onCommitVariant == null) return null
                    return scope.launch {
                        delay(KeyboardKeyRegistry.LONG_PRESS_VARIANTS_MS)
                        if (registry.activeHoverKeyId == target.id) {
                            popupOpened = true
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            registry.openVariants(target)
                        }
                    }
                }

                var longPressJob = scheduleLongPress(startHit)
                down.consume()

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val wx = change.position.x + gridOrigin.x
                        val wy = change.position.y + gridOrigin.y

                        if (popupOpened) {
                            // Continuous Gboard-style slide-to-select across the inline variants strip!
                            val switchedVariant = registry.updateHoveredVariant(wx, wy)
                            if (switchedVariant != null) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            change.consume()
                            if (!change.pressed) {
                                longPressJob?.cancel()
                                val committed = registry.commitSelectedVariantAndDismiss()
                                registry.activeHoverKeyId = null
                                if (committed) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                break
                            }
                        } else {
                            val insideGrid = change.position.x in 0f..gridWidth.toFloat() &&
                                change.position.y in 0f..gridHeight.toFloat()
                            val hit = if (insideGrid) registry.findKeyAt(wx, wy) else null

                            if (hit?.id != currentKey?.id) {
                                longPressJob?.cancel()
                                currentKey = hit
                                registry.activeHoverKeyId = hit?.id
                                longPressJob = if (hit != null) scheduleLongPress(hit) else null
                            }

                            change.consume()
                            if (!change.pressed) {
                                longPressJob?.cancel()
                                val keyToCommit = if (insideGrid) currentKey else null
                                registry.activeHoverKeyId = null
                                if (keyToCommit != null) {
                                    registry.recordLiftCommit(keyToCommit.id)
                                    keyToCommit.onCommit()
                                }
                                break
                            }
                        }
                    }
                } finally {
                    longPressJob?.cancel()
                    registry.activeHoverKeyId = null
                    if (popupOpened && registry.hasOpenVariants) {
                        registry.dismissVariants()
                    }
                }
            }
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlphaTypingRowsLtr(
    isArabic: Boolean,
    isShifted: Boolean,
    isCapsLock: Boolean,
    showNumberRow: Boolean,
    rowHeightDp: Int,
    quickDeleteAll: Boolean,
    onCommitKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onBackspaceWord: () -> Unit,
    onClearAll: () -> Unit,
    onToggleShift: () -> Unit
) {
    val rows = if (isArabic) KeyboardLayouts.arabicRows else KeyboardLayouts.englishRows
    val langTag = if (isArabic) "ar" else "en"

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .semantics { isTraversalGroup = true },
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showNumberRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { isTraversalGroup = true },
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KeyboardLayouts.numberRow.forEach { num ->
                        KeyboardKeySurface(
                            keyId = "num_$num",
                            label = num,
                            contentDesc = KeyboardLayouts.accessibilityLabelFor(num),
                            variants = KeyboardLayouts.longPressVariants[num],
                            modifier = Modifier
                                .weight(1f)
                                .height((rowHeightDp - 6).coerceAtLeast(38).dp),
                            isSpecial = true,
                            registerInLiftRegistry = true,
                            onSelectVariant = onCommitKey,
                            onClick = { onCommitKey(num) }
                        )
                    }
                }
            }

            // Row 1 (strict LTR)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rows[0].forEach { raw ->
                    val ch = if (!isArabic && isShifted) raw.uppercase() else raw
                    KeyboardKeySurface(
                        keyId = "${langTag}_r0_$raw",
                        label = ch,
                        contentDesc = KeyboardLayouts.accessibilityLabelFor(ch),
                        variants = KeyboardLayouts.longPressVariants[raw],
                        modifier = Modifier
                            .weight(1f)
                            .height(rowHeightDp.dp),
                        registerInLiftRegistry = true,
                        onSelectVariant = onCommitKey,
                        onClick = { onCommitKey(ch) }
                    )
                }
            }

            // Row 2 (strict LTR)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isArabic) 0.dp else 12.dp)
                    .semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rows[1].forEach { raw ->
                    val ch = if (!isArabic && isShifted) raw.uppercase() else raw
                    KeyboardKeySurface(
                        keyId = "${langTag}_r1_$raw",
                        label = ch,
                        contentDesc = KeyboardLayouts.accessibilityLabelFor(ch),
                        variants = KeyboardLayouts.longPressVariants[raw],
                        modifier = Modifier
                            .weight(1f)
                            .height(rowHeightDp.dp),
                        registerInLiftRegistry = true,
                        onSelectVariant = onCommitKey,
                        onClick = { onCommitKey(ch) }
                    )
                }
            }

            // Row 3 (strict LTR) + Backspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isArabic) {
                    val shiftState = when {
                        isCapsLock -> "قفل الأحرف الكبيرة مفعّل"
                        isShifted -> "مفعّل مرة واحدة"
                        else -> "غير مفعّل"
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isShifted || isCapsLock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(rowHeightDp.dp)
                            .clickable(onClick = onToggleShift)
                            .testTag("alpha_shift_button")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Shift"
                                stateDescription = shiftState
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = null,
                                tint = if (isShifted || isCapsLock) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                rows[2].forEach { raw ->
                    val ch = if (!isArabic && isShifted) raw.uppercase() else raw
                    KeyboardKeySurface(
                        keyId = "${langTag}_r2_$raw",
                        label = ch,
                        contentDesc = KeyboardLayouts.accessibilityLabelFor(ch),
                        variants = KeyboardLayouts.longPressVariants[raw],
                        modifier = Modifier
                            .weight(1f)
                            .height(rowHeightDp.dp),
                        registerInLiftRegistry = true,
                        onSelectVariant = onCommitKey,
                        onClick = { onCommitKey(ch) }
                    )
                }

                BackspaceKeyButton(
                    quickDeleteAll = quickDeleteAll,
                    testTagName = "alpha_backspace_button",
                    modifier = Modifier
                        .weight(if (isArabic) 1.3f else 1.4f)
                        .height(rowHeightDp.dp),
                    onBackspace = onBackspace,
                    onBackspaceWord = onBackspaceWord,
                    onClearAll = onClearAll
                )
            }
        }
    }
}

/**
 * PERSISTENT bottom control bar shared identically across ALPHA, NUMBERS, and SYMBOLS!
 * Because Slot 1 and Slot 2 NEVER unmount when switching panels, TalkBack keeps focus
 * squarely on the switcher button itself instead of jumping to a typing key!
 *
 * Notice: NONE of the mode-switch buttons register inside the typing Lift-to-Type registry.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersistentBottomBarLtr(
    mode: KeyboardMode,
    isArabic: Boolean,
    symbolsPage: Int,
    rowHeightDp: Int,
    spaceLabel: String,
    enterLabel: String,
    quickDeleteAll: Boolean,
    onPrimarySwitch: () -> Unit,
    onSecondarySwitch: () -> Unit,
    onSymbolsPageToggle: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSpace: () -> Unit,
    onPeriod: () -> Unit,
    onCommitVariant: (String) -> Unit,
    onBackspace: () -> Unit,
    onBackspaceWord: () -> Unit,
    onClearAll: () -> Unit,
    onEnter: () -> Unit
) {
    val primaryLabel = when (mode) {
        KeyboardMode.ALPHA -> "123"
        KeyboardMode.NUMBERS, KeyboardMode.SYMBOLS -> "أبج"
        else -> "أبج"
    }
    val primaryDesc = when (mode) {
        KeyboardMode.ALPHA -> "أرقام"
        KeyboardMode.NUMBERS, KeyboardMode.SYMBOLS -> "حروف"
        else -> "حروف"
    }

    val secondaryLabel = when (mode) {
        KeyboardMode.ALPHA -> if (isArabic) "،" else ","
        KeyboardMode.NUMBERS -> "؟!"
        KeyboardMode.SYMBOLS -> "123"
        else -> "123"
    }
    val secondaryDesc = when (mode) {
        KeyboardMode.ALPHA -> "فاصلة"
        KeyboardMode.NUMBERS -> "رموز"
        KeyboardMode.SYMBOLS -> "أرقام"
        else -> "أرقام"
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .semantics { isTraversalGroup = true },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // SLOT 1 — persistent panel switcher (ALPHA->"أرقام", NUMBERS/SYMBOLS->"حروف")
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .weight(1.45f)
                    .height(rowHeightDp.dp)
                    .clickable(onClick = onPrimarySwitch)
                    .testTag("btm_primary_switch")
                    .semantics {
                        role = Role.Button
                        contentDescription = primaryDesc
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = primaryLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            // SLOT 2 — persistent secondary switcher / comma (ALPHA->",", NUMBERS->"رموز", SYMBOLS->"أرقام")
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .weight(1.1f)
                    .height(rowHeightDp.dp)
                    .clickable(onClick = onSecondarySwitch)
                    .testTag("btm_secondary_switch")
                    .semantics {
                        role = Role.Button
                        contentDescription = secondaryDesc
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = secondaryLabel,
                        fontSize = if (mode == KeyboardMode.ALPHA) 19.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            // SLOT 3 — Language switch (ALPHA) OR Symbols page 1/2 toggle (SYMBOLS)
            if (mode == KeyboardMode.ALPHA) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .weight(1.05f)
                        .height(rowHeightDp.dp)
                        .clickable(onClick = onToggleLanguage)
                        .testTag("btm_language_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "تبديل اللغة"
                            stateDescription = if (isArabic) "العربية" else "الإنجليزية"
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else if (mode == KeyboardMode.SYMBOLS) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .weight(1.05f)
                        .height(rowHeightDp.dp)
                        .clickable(onClick = onSymbolsPageToggle)
                        .testTag("btm_symbols_page_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "صفحة رموز أخرى"
                            stateDescription = "$symbolsPage من 2"
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "$symbolsPage/2",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // SLOT 4 — Spacebar (typing key)
            KeyboardKeySurface(
                keyId = "btm_space",
                label = spaceLabel,
                contentDesc = "مسافة",
                modifier = Modifier
                    .weight(if (mode == KeyboardMode.NUMBERS) 3.4f else 3.1f)
                    .height(rowHeightDp.dp),
                isSpecial = false,
                registerInLiftRegistry = true,
                onClick = onSpace
            )

            // SLOT 5 — Period (ALPHA) OR Backspace (NUMBERS & SYMBOLS so deletion is always easy!)
            if (mode == KeyboardMode.ALPHA) {
                KeyboardKeySurface(
                    keyId = "btm_period",
                    label = ".",
                    contentDesc = "نقطة",
                    variants = KeyboardLayouts.longPressVariants["."],
                    modifier = Modifier
                        .weight(0.95f)
                        .height(rowHeightDp.dp),
                    isSpecial = true,
                    registerInLiftRegistry = true,
                    onSelectVariant = onCommitVariant,
                    onClick = onPeriod
                )
            } else {
                BackspaceKeyButton(
                    quickDeleteAll = quickDeleteAll,
                    testTagName = "btm_backspace_button",
                    modifier = Modifier
                        .weight(1.15f)
                        .height(rowHeightDp.dp),
                    onBackspace = onBackspace,
                    onBackspaceWord = onBackspaceWord,
                    onClearAll = onClearAll
                )
            }

            // SLOT 6 — Enter / Field action button
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .weight(1.5f)
                    .height(rowHeightDp.dp)
                    .clickable(onClick = onEnter)
                    .testTag("btm_enter_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (enterLabel == "الإدخال") "إدخال" else enterLabel
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Individual accessible typing key with:
 * - Exact boundsInWindow matching visual position
 * - Explicit Role.Button + concise Arabic contentDescription
 * - True Lift-to-Type (TalkBack ON via LiftToTypeFrameLayout; OFF via slideToLiftModifier)
 * - Double-tap fallback guarded by shouldIgnoreClickAfterLift so it NEVER double-types
 * - TalkBack-accessible long-press variants menu
 */
@Composable
fun KeyboardKeySurface(
    keyId: String,
    label: String,
    contentDesc: String,
    modifier: Modifier = Modifier,
    variants: List<String>? = null,
    isSpecial: Boolean = false,
    isAccent: Boolean = false,
    fontSizeSp: Int = 0,
    registerInLiftRegistry: Boolean = true,
    onSelectVariant: ((String) -> Unit)? = null,
    onClick: () -> Unit
) {
    val registry = LocalKeyboardKeyRegistry.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnSelectVariant by rememberUpdatedState(onSelectVariant)
    val hasVariants = !variants.isNullOrEmpty() && onSelectVariant != null

    val isPressed = registerInLiftRegistry && (
        registry?.activeHoverKeyId == keyId || registry?.openVariantsKeyId == keyId
        )

    DisposableEffect(registry, keyId, registerInLiftRegistry) {
        onDispose {
            if (registerInLiftRegistry) {
                registry?.unregister(keyId)
            }
        }
    }

    val bgColor = when {
        isPressed && isAccent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
        isPressed -> MaterialTheme.colorScheme.primaryContainer
        isAccent -> MaterialTheme.colorScheme.primary
        isSpecial -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val fgColor = when {
        isAccent -> MaterialTheme.colorScheme.onPrimary
        isPressed -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val resolvedFontSize = when {
        fontSizeSp > 0 -> fontSizeSp.sp
        label.length >= 6 -> 11.sp
        label.length >= 3 -> 13.sp
        else -> 19.sp
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (registerInLiftRegistry) {
                    val b = coords.boundsInWindow()
                    registry?.register(
                        RegisteredKey(
                            id = keyId,
                            label = label,
                            boundsInWindow = b,
                            variants = variants,
                            onCommitVariant = if (hasVariants) { v -> currentOnSelectVariant?.invoke(v) } else null,
                            onCommit = { currentOnClick() }
                        )
                    )
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
                if (hasVariants) {
                    customActions = listOf(
                        CustomAccessibilityAction(label = "حروف بديلة") {
                            registry?.get(keyId)?.let { registry.openVariants(it) }
                            true
                        }
                    )
                }
                onClick(label = contentDesc) {
                    if (!registerInLiftRegistry || registry?.shouldIgnoreClickAfterLift(keyId) != true) {
                        currentOnClick()
                    }
                    true
                }
            }
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = bgColor,
            tonalElevation = 0.dp,
            shadowElevation = if (isSpecial) 0.dp else 1.dp,
            modifier = Modifier.matchParentSize()
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    fontSize = resolvedFontSize,
                    fontWeight = if (isSpecial) FontWeight.Medium else FontWeight.SemiBold,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Computes how many UTF-16 code units to delete strictly BEFORE the cursor when deleting
 * a word backward (used when «الحذف السريع» is OFF).
 *
 * Rules:
 * - Never touches or deletes any text after the cursor.
 * - If right after a newline (\r\n or \n or \r), deletes that newline only.
 * - Otherwise skips trailing horizontal whitespace (spaces/tabs) on the same line, then
 *   deletes the preceding non-whitespace word (stopping at any whitespace or line break).
 * - Never splits a UTF-16 surrogate pair (e.g., emojis).
 */
internal fun computeBackwardWordDeleteLength(beforeCursor: String): Int {
    if (beforeCursor.isEmpty()) return 0
    val len = beforeCursor.length
    var i = len

    if (beforeCursor[i - 1] == '\n') {
        i--
        if (i > 0 && beforeCursor[i - 1] == '\r') i--
        return len - i
    }
    if (beforeCursor[i - 1] == '\r') {
        return 1
    }

    // Skip trailing horizontal whitespace (do not cross line breaks)
    while (i > 0 && beforeCursor[i - 1] != '\n' && beforeCursor[i - 1] != '\r' && beforeCursor[i - 1].isWhitespace()) {
        i--
    }
    // If we only had horizontal spaces before a newline/start, delete those spaces first
    if (i > 0 && (beforeCursor[i - 1] == '\n' || beforeCursor[i - 1] == '\r')) {
        return len - i
    }
    // Walk back through the preceding word characters
    while (i > 0 && !beforeCursor[i - 1].isWhitespace()) {
        i--
    }
    // Never leave a split surrogate pair
    if (i in 1 until len && Character.isLowSurrogate(beforeCursor[i]) && Character.isHighSurrogate(beforeCursor[i - 1])) {
        i--
    }
    return (len - i).coerceAtLeast(0)
}

/**
 * Backspace key supporting two user-selectable modes via «الحذف السريع»:
 * - quickDeleteAll == true: tap deletes 1 char backward; long-press clears all text.
 * - quickDeleteAll == false: normal keyboard behavior — strictly backward-only gradual delete
 *   (char-by-char including spaces, then word-by-word backward when held).
 *   When TalkBack Touch Exploration is active, uses accessible combinedClickable so TalkBack
 *   gestures are never intercepted by raw pointerInput.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BackspaceKeyButton(
    quickDeleteAll: Boolean,
    testTagName: String,
    modifier: Modifier = Modifier,
    onBackspace: () -> Unit,
    onBackspaceWord: () -> Unit,
    onClearAll: () -> Unit
) {
    val registry = LocalKeyboardKeyRegistry.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnBackspaceWord by rememberUpdatedState(onBackspaceWord)
    val currentOnClearAll by rememberUpdatedState(onClearAll)
    var isHolding by remember { mutableStateOf(false) }

    val isTouchExploration = registry?.isTouchExplorationActive == true

    val interactionModifier = if (quickDeleteAll || isTouchExploration) {
        Modifier.combinedClickable(
            onClick = { currentOnBackspace() },
            onLongClickLabel = if (quickDeleteAll) "حذف النص بالكامل" else "حذف كلمة للخلف",
            onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (quickDeleteAll) {
                    currentOnClearAll()
                } else {
                    currentOnBackspaceWord()
                }
            }
        )
    } else {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                down.consume()
                isHolding = true
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                currentOnBackspace()

                val repeatJob: Job = scope.launch {
                    delay(420L)
                    var charSteps = 0
                    while (charSteps < 10) {
                        currentOnBackspace()
                        charSteps++
                        delay(70L)
                    }
                    while (true) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentOnBackspaceWord()
                        delay(120L)
                    }
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                    }
                } finally {
                    repeatJob.cancel()
                    isHolding = false
                }
            }
        }
    }

    val containerColor = if (isHolding) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val iconTint = if (isHolding) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val stateHint = if (quickDeleteAll) {
        "اضغط مطوّلًا لحذف النص كاملًا"
    } else {
        "اضغط مطوّلًا للحذف التدريجي للخلف"
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        tonalElevation = 0.dp,
        modifier = modifier
            .then(interactionModifier)
            .testTag(testTagName)
            .semantics {
                role = Role.Button
                contentDescription = "حذف"
                stateDescription = stateHint
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

