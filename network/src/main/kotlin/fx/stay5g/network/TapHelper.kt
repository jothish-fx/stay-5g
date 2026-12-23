package fx.stay5g.network

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Process
import android.provider.Settings.Secure
import android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The [ScreenHelper] while Android runs it. */
internal interface RunningHelper {
    suspend fun pick(slot: Int, fiveGOnly: Boolean): Picked
    fun disableSelf()
}

/**
 * Turns the [ScreenHelper] on for the few seconds of a switch, and off again.
 *
 * That takes a permission only Android's shell can give, once. It stays until the app is uninstalled.
 */
class TapHelper internal constructor(private val context: Context, private val running: StateFlow<RunningHelper?>) {
    constructor(context: Context) : this(context, ScreenHelper.running)

    private val me = ComponentName(context, ScreenHelper::class.java)
    private val _isSetUp = MutableStateFlow(isAllowed())
    val isSetUp: StateFlow<Boolean> = _isSetUp.asStateFlow()
    private val oneAtATime = Mutex()

    /** Call when the app comes back to the front. Nothing announces that a computer gave the permission. */
    fun refresh() {
        _isSetUp.value = isAllowed()
    }

    /** Gives the permission through [shell]. False when the phone refuses it. */
    suspend fun setUp(shell: Shell): Boolean {
        shell.run("pm grant --user ${Process.myUid() / 100_000} ${context.packageName} $WRITE_SECURE_SETTINGS")
        refresh()
        if (isSetUp.value) SHORTCUTS.forEach { shell.dropShortcut(it) }
        return isSetUp.value
    }

    /** Waits until an earlier one has closed the screen and gone, or it could close this one's. */
    suspend fun pick(slot: Int, fiveGOnly: Boolean): Picked = oneAtATime.withLock {
        if (!isAllowed()) return Picked.No
        try {
            ScreenHelper.isWanted = true
            enabled = listOf(enabled.withoutService(me), me.flattenToString()).filter { it.isNotEmpty() }.joinToString(":")
            withTimeoutOrNull(5.seconds) { running.filterNotNull().first() }?.pick(slot, fiveGOnly) ?: Picked.No
        } finally {
            withContext(NonCancellable) { turnOff() }
        }
    }

    private suspend fun turnOff() {
        ScreenHelper.isWanted = false
        val helper = running.value
        if (helper == null) enabled = enabled.withoutService(me) else helper.disableSelf()
        withTimeoutOrNull(2.seconds) { running.first { it == null } }
    }

    private var enabled: String?
        get() = Secure.getString(context.contentResolver, ENABLED_ACCESSIBILITY_SERVICES)
        set(value) { Secure.putString(context.contentResolver, ENABLED_ACCESSIBILITY_SERVICES, value) }

    init {
        // After a crash halfway, Android keeps it listed as on without running it, and then wouldn't start it again.
        if (isAllowed() && enabled.withoutService(me) != enabled.orEmpty()) enabled = enabled.withoutService(me)
    }

    /** Android's floating icon stays on the screen for as long as a service is in one of these lists. */
    private suspend fun Shell.dropShortcut(list: String) {
        val now = run("settings get secure $list")?.output?.trim() ?: return
        val without = now.withoutService(me)
        // Emptied and not deleted, because Android would put its own default in a missing one.
        if (now != "null" && without != now) run("settings put secure $list '$without'")
    }

    private fun isAllowed() = context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PERMISSION_GRANTED

    private companion object {
        val SHORTCUTS = listOf(
            "accessibility_button_targets",
            "accessibility_shortcut_target_service",
            "accessibility_gesture_targets",
            "accessibility_qs_targets",
            // Samsung's own.
            "accessibility_direct_access_target_service",
        )
    }
}

/** A list of services as Android keeps it in its settings, where a missing one can read as "null". */
internal fun String?.withoutService(service: ComponentName): String =
    orEmpty().split(':').filter { it.isNotEmpty() && it != "null" && ComponentName.unflattenFromString(it) != service }.joinToString(":")
