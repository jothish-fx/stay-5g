package fx.stay5g.network

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Makes the choices on the phone's hidden network screen, for people without Shizuku or Wi-Fi.
 *
 * It does nothing until a switch asks for it, and only ever looks at the phone's own network screen.
 */
class ScreenHelper : AccessibilityService() {
    override fun onServiceConnected() {
        helper = this
        on.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        helper = null
        on.value = false
        return super.onUnbind(intent)
    }

    // Listening keeps Android's copy of the screen fresh. There is nothing to do with the events themselves.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    /** Off the main thread, because asking about this app's own window from there would block for 5 seconds. */
    private suspend fun pick(slot: Int, fiveGOnly: Boolean): Picked = withContext(Dispatchers.Default) {
        if (!openHiddenScreen(this@ScreenHelper)) return@withContext Picked.No
        try {
            screen.pick(slot, fiveGOnly)
        } finally {
            // Once for an open dropdown, and once for the screen itself. Never in another app.
            if (dropdownList() != null) performGlobalAction(GLOBAL_ACTION_BACK)
            if (root() != null) performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private val screen = object : NetworkScreen {
        override suspend fun shown(dropdown: String): String? = waitFor { closed(dropdown)?.words()?.firstOrNull() }

        override suspend fun open(dropdown: String): List<String> {
            if (waitFor { closed(dropdown) }?.performAction(ACTION_CLICK) != true) return emptyList()
            val list = waitFor(::dropdownList) ?: return emptyList()
            list.toTop()
            return buildSet {
                do addAll(list.fresh().words()) while (list.scroll(ACTION_SCROLL_FORWARD.id))
            }.toList()
        }

        override suspend fun tap(option: String): Boolean {
            val list = dropdownList() ?: return false
            // Reading the options ended at the bottom, where the ones with 5G are.
            while (true) {
                val words = list.fresh().all().find { it.text?.toString() == option }
                if (words != null) {
                    return generateSequence(words) { it.parent }.find { it.isClickable }?.performAction(ACTION_CLICK) == true
                }
                if (!list.scroll(ACTION_SCROLL_BACKWARD.id)) return false
            }
        }

        // Tune this after trying slower phones. The screen gives no sign that it is done.
        override suspend fun settle() = delay(700.milliseconds)
    }

    private fun root() = rootInActiveWindow?.takeIf { it.packageName in SCREEN_PACKAGES }

    private fun closed(dropdown: String) = root()?.all()?.find { it.viewIdResourceName?.endsWith(":id/$dropdown") == true }?.fresh()

    /** The open dropdown is a window of its own, with only a list in it. */
    private fun dropdownList() = root()?.all()?.find { it.className?.endsWith("ListView") == true }

    private suspend fun AccessibilityNodeInfo.toTop() {
        @Suppress("ControlFlowWithEmptyBody")
        while (scroll(ACTION_SCROLL_BACKWARD.id)) {}
    }

    private suspend fun AccessibilityNodeInfo.scroll(way: Int) = performAction(way).also { if (it) delay(150.milliseconds) }

    private companion object {
        val SCREEN_PACKAGES = setOf("com.android.phone", "com.android.settings")
        val on = MutableStateFlow(false)

        @Suppress("StaticFieldLeak") // Android owns it, and it is let go when Android stops it.
        @Volatile var helper: ScreenHelper? = null

        /** The network screen can freeze for seconds while it loads. */
        suspend fun <T : Any> waitFor(look: () -> T?): T? = withTimeoutOrNull(12.seconds) {
            var found = look()
            while (found == null) {
                delay(100.milliseconds)
                found = look()
            }
            found
        }

        fun AccessibilityNodeInfo.fresh() = apply { refresh() }

        fun AccessibilityNodeInfo.all(): Sequence<AccessibilityNodeInfo> =
            sequenceOf(this) + (0 until childCount).asSequence().mapNotNull(::getChild).flatMap { it.all() }

        fun AccessibilityNodeInfo.words() = all().mapNotNull { it.text?.toString() }.toList()
    }

    /** What the rest of the app may use. */
    object Access {
        /** Whether the person turned it on in the phone's accessibility settings. */
        val isOn: StateFlow<Boolean> = on.asStateFlow()

        private val oneAtATime = Mutex()

        /** Waits until a cancelled one has closed the screen, or it could close this one's. */
        suspend fun pick(slot: Int, fiveGOnly: Boolean): Picked = oneAtATime.withLock { helper?.pick(slot, fiveGOnly) ?: Picked.No }
    }
}
