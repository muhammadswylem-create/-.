package com.example.ime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs

data class RegisteredKey(
    val id: String,
    val label: String,
    val boundsInWindow: Rect,
    val variants: List<String>? = null,
    val onCommitVariant: ((String) -> Unit)? = null,
    val onCommit: () -> Unit
)

/**
 * Shared registry of currently visible typing keys and their exact window bounds.
 * Powers true Gboard/Samsung-style Lift-to-Type AND continuous same-gesture
 * long-press variant selection ("hold longer -> slide across variants -> lift to commit & dismiss")
 * BOTH when TalkBack Touch Exploration is ON and when it is OFF.
 */
class KeyboardKeyRegistry {
    private val keys = LinkedHashMap<String, RegisteredKey>()

    var activeHoverKeyId by mutableStateOf<String?>(null)
    var openVariantsKeyId by mutableStateOf<String?>(null)
    var openVariantsAnchorBounds by mutableStateOf<Rect?>(null)
    var openVariantsList by mutableStateOf<List<String>>(emptyList())
    var selectedVariantIndex by mutableIntStateOf(-1)
    var isTouchExplorationActive by mutableStateOf(false)

    private var openVariantsOnCommit: ((String) -> Unit)? = null
    private var variantSlotBounds: List<Rect> = emptyList()

    val hasOpenVariants: Boolean
        get() = openVariantsKeyId != null && openVariantsList.isNotEmpty()

    private var lastLiftCommitKeyId: String? = null
    private var lastLiftCommitTimeMs: Long = 0L

    // Guard preventing the tap/lift that switched a panel from bleeding into the new panel
    private var suppressUntilUptimeMs: Long = 0L
    private var waitingForFreshGestureAfterSwitch: Boolean = false

    // Remembers the button tag that opened Settings/Browser so focus restores cleanly on return
    var pendingRestoreFocusTag: String? = null

    fun register(key: RegisteredKey) {
        keys[key.id] = key
    }

    fun unregister(id: String) {
        keys.remove(id)
        if (activeHoverKeyId == id) activeHoverKeyId = null
        if (openVariantsKeyId == id) dismissVariants()
    }

    fun get(id: String): RegisteredKey? = keys[id]

    fun clearAllKeys() {
        keys.clear()
        activeHoverKeyId = null
        dismissVariants()
    }

    fun openVariants(key: RegisteredKey) {
        val variants = key.variants ?: return
        val commitFn = key.onCommitVariant ?: return
        if (variants.isEmpty()) return
        activeHoverKeyId = null
        openVariantsKeyId = key.id
        openVariantsAnchorBounds = key.boundsInWindow
        openVariantsList = variants
        openVariantsOnCommit = commitFn
        variantSlotBounds = emptyList()
        selectedVariantIndex = 0
    }

    fun updateVariantSlotBounds(bounds: List<Rect>) {
        variantSlotBounds = bounds
    }

    /**
     * Updates the highlighted variant during a continuous drag/hover gesture.
     * Returns the newly selected variant glyph ONLY when the selection changes,
     * so callers can emit a subtle haptic tick and TalkBack announcement.
     */
    fun updateHoveredVariant(windowX: Float, windowY: Float): String? {
        if (!hasOpenVariants) return null
        if (variantSlotBounds.isEmpty()) {
            // Strip is still laying out its first frame right after opening; keep default index 0 selected.
            return null
        }
        val nextIndex = resolveVariantIndex(
            windowX = windowX,
            windowY = windowY,
            anchorBounds = openVariantsAnchorBounds,
            slotBounds = variantSlotBounds
        )
        if (nextIndex == selectedVariantIndex) return null
        selectedVariantIndex = nextIndex
        return if (nextIndex in openVariantsList.indices) openVariantsList[nextIndex] else null
    }

    /**
     * Commits the currently selected variant (if any) and ALWAYS dismisses the strip immediately
     * so the keyboard returns cleanly to its normal state.
     */
    fun commitSelectedVariantAndDismiss(): Boolean {
        val index = selectedVariantIndex
        val list = openVariantsList
        val commitFn = openVariantsOnCommit
        val keyId = openVariantsKeyId
        dismissVariants()
        if (index in list.indices && commitFn != null) {
            if (keyId != null) recordLiftCommit(keyId)
            commitFn(list[index])
            return true
        }
        return false
    }

    fun dismissVariants() {
        openVariantsKeyId = null
        openVariantsAnchorBounds = null
        openVariantsList = emptyList()
        openVariantsOnCommit = null
        variantSlotBounds = emptyList()
        selectedVariantIndex = -1
    }

    /**
     * Call immediately when switching between ALPHA / NUMBERS / SYMBOLS / EMOJI / panels
     * or toggling language. Ensures the event that triggered the switch stops at the
     * switcher button and NEVER enters, speaks, or commits any key in the new panel.
     */
    fun notifyPanelSwitched() {
        activeHoverKeyId = null
        dismissVariants()
        keys.clear()
        suppressUntilUptimeMs = SystemClock.uptimeMillis() + PANEL_SWITCH_GUARD_MS
        waitingForFreshGestureAfterSwitch = true
    }

    fun isHoverSuppressed(isNewGestureStart: Boolean): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now < suppressUntilUptimeMs) return true
        if (waitingForFreshGestureAfterSwitch) {
            if (isNewGestureStart) {
                waitingForFreshGestureAfterSwitch = false
                return false
            }
            return true
        }
        return false
    }

    fun clearSwitchSuppressionOnFreshDown() {
        if (SystemClock.uptimeMillis() >= suppressUntilUptimeMs) {
            waitingForFreshGestureAfterSwitch = false
        }
    }

    fun findKeyAt(windowX: Float, windowY: Float): RegisteredKey? {
        // Exact hit first — zero confusion with neighboring keys
        keys.values.firstOrNull {
            it.boundsInWindow.contains(Offset(windowX, windowY))
        }?.let { return it }

        // Very small 3px gap tolerance for hairline spacing between keys
        return keys.values.firstOrNull {
            val b = it.boundsInWindow
            windowX >= b.left - 3f && windowX <= b.right + 3f &&
                windowY >= b.top - 3f && windowY <= b.bottom + 3f
        }
    }

    fun recordLiftCommit(keyId: String) {
        lastLiftCommitKeyId = keyId
        lastLiftCommitTimeMs = SystemClock.uptimeMillis()
    }

    /**
     * Prevents accidental double-typing if TalkBack emits a synthetic click right after lift-to-type.
     */
    fun shouldIgnoreClickAfterLift(keyId: String): Boolean {
        val elapsed = SystemClock.uptimeMillis() - lastLiftCommitTimeMs
        return keyId == lastLiftCommitKeyId && elapsed in 0L..420L
    }

    companion object {
        const val PANEL_SWITCH_GUARD_MS = 280L
        /** Deliberate hold duration before Gboard-style alternative letters strip appears. */
        const val LONG_PRESS_VARIANTS_MS = 3000L

        /**
         * Resolves which variant pill matches the user's finger position during a continuous
         * slide-to-select gesture. Uses a forgiving vertical band covering both the strip and
         * the anchor key below it so users can slide left/right naturally like Gboard, while
         * sliding far outside horizontally or vertically returns -1 (cancel without typing).
         */
        fun resolveVariantIndex(
            windowX: Float,
            windowY: Float,
            anchorBounds: Rect?,
            slotBounds: List<Rect>,
            verticalMarginPx: Float = 72f,
            horizontalMarginPx: Float = 48f
        ): Int {
            if (slotBounds.isEmpty()) return -1
            val stripLeft = slotBounds.minOf { it.left }
            val stripRight = slotBounds.maxOf { it.right }
            val stripTop = slotBounds.minOf { it.top }
            val stripBottom = slotBounds.maxOf { it.bottom }

            val bandTop = minOf(stripTop, anchorBounds?.top ?: stripTop) - verticalMarginPx
            val bandBottom = maxOf(stripBottom, anchorBounds?.bottom ?: stripBottom) + verticalMarginPx
            val bandLeft = minOf(stripLeft, anchorBounds?.left ?: stripLeft) - horizontalMarginPx
            val bandRight = maxOf(stripRight, anchorBounds?.right ?: stripRight) + horizontalMarginPx

            if (windowY < bandTop || windowY > bandBottom || windowX < bandLeft || windowX > bandRight) {
                return -1
            }

            // Direct horizontal pill hit first
            slotBounds.indexOfFirst { windowX >= it.left && windowX <= it.right }.let { hit ->
                if (hit >= 0) return hit
            }

            // Otherwise snap to nearest pill horizontally (zero dead gaps between pills)
            var bestIdx = 0
            var bestDist = Float.MAX_VALUE
            slotBounds.forEachIndexed { index, rect ->
                val centerX = (rect.left + rect.right) / 2f
                val dist = abs(windowX - centerX)
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = index
                }
            }
            return bestIdx
        }
    }
}

val LocalKeyboardKeyRegistry = compositionLocalOf<KeyboardKeyRegistry?> { null }

/**
 * Custom FrameLayout wrapping the IME ComposeView so TalkBack Touch Exploration
 * supports TRUE Gboard/Samsung-style Lift-to-Type AND same-gesture long-press variants:
 * - Tracks TouchExplorationEnabled automatically via listener (instant switch when TalkBack turns off).
 * - Sliding across keys speaks each key naturally WITHOUT typing.
 * - Lifting before LONG_PRESS_VARIANTS_MS (3000ms) commits the base letter ONCE.
 * - Holding longer (3000ms) opens the inline variants strip, sliding across it speaks & highlights
 *   each variant live, and lifting commits the chosen variant and dismisses the strip immediately.
 * - After switching panels or languages, ignores residual hover events from the same gesture so
 *   TalkBack NEVER jumps onto a new letter/number/symbol, NEVER speaks it, and NEVER types it.
 */
class LiftToTypeFrameLayout(
    context: Context,
    private val registry: KeyboardKeyRegistry,
    private val isHapticEnabled: () -> Boolean
) : FrameLayout(context) {

    private val accessibilityManager =
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val locationInWindow = IntArray(2)

    private var pendingLiftKey: RegisteredKey? = null
    private var pendingLongPressKey: RegisteredKey? = null
    private var variantsOpenedForCurrentGesture = false
    private var lastHoverInsideKeyboard = false

    private val touchExplorationListener =
        AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            registry.isTouchExplorationActive = enabled
            if (!enabled) {
                cancelPendingLift()
            }
        }

    private val longPressVariantsRunnable = Runnable {
        val key = pendingLongPressKey
        val inside = lastHoverInsideKeyboard
        pendingLongPressKey = null

        if (key == null || !inside) return@Runnable
        if (accessibilityManager?.isTouchExplorationEnabled != true) return@Runnable
        if (registry.isHoverSuppressed(isNewGestureStart = false)) return@Runnable
        val stillRegistered = registry.get(key.id) ?: return@Runnable
        val variants = stillRegistered.variants
        if (variants.isNullOrEmpty() || stillRegistered.onCommitVariant == null) return@Runnable

        mainHandler.removeCallbacks(liftCommitRunnable)
        pendingLiftKey = null
        variantsOpenedForCurrentGesture = true
        registry.activeHoverKeyId = null
        if (isHapticEnabled()) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        registry.openVariants(stillRegistered)
        val firstLabel = KeyboardLayouts.accessibilityLabelFor(variants.first())
        @Suppress("DEPRECATION")
        announceForAccessibility("حروف بديلة. $firstLabel")
    }

    private val liftCommitRunnable = Runnable {
        val key = pendingLiftKey
        val inside = lastHoverInsideKeyboard
        pendingLiftKey = null
        registry.activeHoverKeyId = null

        if (key == null || !inside) return@Runnable
        if (variantsOpenedForCurrentGesture) return@Runnable
        if (accessibilityManager?.isTouchExplorationEnabled != true) return@Runnable
        if (registry.isHoverSuppressed(isNewGestureStart = false)) return@Runnable
        // Ensure key is still mounted in the CURRENT panel (never commit a key from a closed panel!)
        val stillRegistered = registry.get(key.id) ?: return@Runnable

        registry.recordLiftCommit(stillRegistered.id)
        if (isHapticEnabled()) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        stillRegistered.onCommit()
    }

    init {
        registry.isTouchExplorationActive = accessibilityManager?.isTouchExplorationEnabled == true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        registry.isTouchExplorationActive = accessibilityManager?.isTouchExplorationEnabled == true
        accessibilityManager?.addTouchExplorationStateChangeListener(touchExplorationListener)
    }

    override fun onDetachedFromWindow() {
        accessibilityManager?.removeTouchExplorationStateChangeListener(touchExplorationListener)
        cancelPendingLift()
        super.onDetachedFromWindow()
    }

    fun cancelPendingLift() {
        mainHandler.removeCallbacks(liftCommitRunnable)
        mainHandler.removeCallbacks(longPressVariantsRunnable)
        pendingLiftKey = null
        pendingLongPressKey = null
        variantsOpenedForCurrentGesture = false
        registry.activeHoverKeyId = null
        registry.dismissVariants()
        lastHoverInsideKeyboard = false
    }

    fun notifyAccessibilityTreeChanged() {
        mainHandler.post {
            sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        }
    }

    private fun isPointInsideKeyboard(localX: Float, localY: Float): Boolean {
        return localX >= 0f && localX <= width.toFloat() && localY >= 0f && localY <= height.toFloat()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            registry.clearSwitchSuppressionOnFreshDown()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        val exploreOn = accessibilityManager?.isTouchExplorationEnabled == true
        registry.isTouchExplorationActive = exploreOn
        if (!exploreOn) {
            cancelPendingLift()
            return super.dispatchHoverEvent(event)
        }

        val action = event.actionMasked
        val isStart = action == MotionEvent.ACTION_HOVER_ENTER
        val suppressed = registry.isHoverSuppressed(isNewGestureStart = isStart)

        if (suppressed) {
            // Swallow residual hover events immediately after a panel switch so TalkBack
            // does NOT jump focus to a typing key inside the newly opened panel!
            cancelPendingLift()
            return true
        }

        getLocationInWindow(locationInWindow)
        val wx = event.x + locationInWindow[0]
        val wy = event.y + locationInWindow[1]
        val insideNow = isPointInsideKeyboard(event.x, event.y)

        when (action) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE -> {
                if (isStart) {
                    variantsOpenedForCurrentGesture = false
                } else if (variantsOpenedForCurrentGesture && registry.hasOpenVariants) {
                    // Continuous same-gesture slide across the inline Gboard-style variants strip!
                    val switchedVariant = registry.updateHoveredVariant(wx, wy)
                    if (switchedVariant != null) {
                        if (isHapticEnabled()) {
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        @Suppress("DEPRECATION")
                        announceForAccessibility(KeyboardLayouts.accessibilityLabelFor(switchedVariant))
                    }
                    return true
                }
                mainHandler.removeCallbacks(liftCommitRunnable)
                pendingLiftKey = null
                lastHoverInsideKeyboard = insideNow
                val hit = if (insideNow) registry.findKeyAt(wx, wy) else null
                if (hit?.id != registry.activeHoverKeyId) {
                    mainHandler.removeCallbacks(longPressVariantsRunnable)
                    pendingLongPressKey = null
                    registry.activeHoverKeyId = hit?.id
                    if (hit != null && isHapticEnabled()) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    if (hit != null && !hit.variants.isNullOrEmpty() && hit.onCommitVariant != null && !variantsOpenedForCurrentGesture) {
                        pendingLongPressKey = hit
                        mainHandler.postDelayed(
                            longPressVariantsRunnable,
                            KeyboardKeyRegistry.LONG_PRESS_VARIANTS_MS
                        )
                    }
                }
            }

            MotionEvent.ACTION_HOVER_EXIT -> {
                mainHandler.removeCallbacks(liftCommitRunnable)
                mainHandler.removeCallbacks(longPressVariantsRunnable)
                pendingLongPressKey = null
                lastHoverInsideKeyboard = insideNow
                if (variantsOpenedForCurrentGesture) {
                    // Finger lifted after long-press variants opened: commit chosen variant & hide strip!
                    val committed = registry.commitSelectedVariantAndDismiss()
                    pendingLiftKey = null
                    registry.activeHoverKeyId = null
                    variantsOpenedForCurrentGesture = false
                    if (committed && isHapticEnabled()) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    return true
                } else if (!insideNow) {
                    // Finger slid/lifted outside the keyboard: cancel typing cleanly!
                    pendingLiftKey = null
                    registry.activeHoverKeyId = null
                } else {
                    val exitKey = registry.findKeyAt(wx, wy)
                        ?: registry.activeHoverKeyId?.let { registry.get(it) }
                    if (exitKey != null) {
                        pendingLiftKey = exitKey
                        // Short delay distinguishes finger lift from sliding into an adjacent key
                        mainHandler.postDelayed(liftCommitRunnable, LIFT_DEBOUNCE_MS)
                    } else {
                        registry.activeHoverKeyId = null
                    }
                }
            }
        }
        // Always delegate to Compose's real per-key Accessibility nodes so TalkBack speaks each key!
        return super.dispatchHoverEvent(event)
    }

    companion object {
        private const val LIFT_DEBOUNCE_MS = 55L
    }
}
