package fx.stay5g.network

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import android.os.Process
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.Global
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

enum class HelperState {
    Off,

    /** On in Android's settings, but not running, such as after a crash. Only turning it off and on again helps. */
    Stuck,

    /** Turned on by hand. It stays on between switches. */
    On,

    /** Goes on for each switch, and off again. */
    OnDemand;

    val isSetUp get() = this >= On
}

/**
 * Reaches the [ScreenHelper], which the person turns on in Android's settings.
 *
 * With a permission only Android's shell can give, it is on just for the few seconds of a switch instead.
 */
class TapHelper internal constructor(private val context: Context, private val running: StateFlow<RunningHelper?>) {
    constructor(context: Context) : this(context, ScreenHelper.running)

    private val me = ComponentName(context, ScreenHelper::class.java)
    private var isStuck = false
    private val _state = MutableStateFlow(look())
    val state: StateFlow<HelperState> = _state.asStateFlow()
    private val _showsIcon = MutableStateFlow(hasIcon())

    /** Whether Android's floating icon for it is on the screen. */
    val showsIcon: StateFlow<Boolean> = _showsIcon.asStateFlow()
    private val oneAtATime = Mutex()

    /** Call when the app comes back to the front. Nothing announces a change in Android's settings. */
    fun refresh() {
        if (!oneAtATime.isLocked) turnOffLeftover()
        _state.value = look()
        _showsIcon.value = hasIcon()
    }

    /** Opens the list with its switch, where the helper is marked. False when this phone has none. */
    fun openSwitch(): Boolean {
        val name = me.flattenToString()
        // Not a public extra. Without it the list still opens.
        val mark = Bundle().apply { putString(":settings:fragment_args_key", name) }
        ScreenHelper.comesBack = true
        return try {
            context.startActivity(
                Intent(ACTION_ACCESSIBILITY_SETTINGS)
                    .putExtra(":settings:fragment_args_key", name)
                    .putExtra(":settings:show_fragment_args", mark)
                    // In a task of its own, so that coming back shows the app and not these settings.
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Gives the permission through [shell]. False when the phone refuses it. */
    suspend fun setUp(shell: Shell): Boolean {
        shell.run(grantCommand(context))
        if (isAllowed()) {
            if (isListed()) turnOff()
            SHORTCUTS.forEach { shell.dropShortcut(it) }
        }
        refresh()
        return isAllowed()
    }

    /** Waits until an earlier one has closed the screen and gone, or it could close this one's. */
    suspend fun pick(slot: Int, fiveGOnly: Boolean): Picked = oneAtATime.withLock {
        if (!isAllowed()) return pickWhileOn(slot, fiveGOnly)
        try {
            ScreenHelper.isWanted = true
            enabled = listOf(enabled.withoutService(me), me.flattenToString()).filter { it.isNotEmpty() }.joinToString(":")
            started()?.pick(slot, fiveGOnly) ?: Picked.No
        } finally {
            withContext(NonCancellable) { turnOff() }
        }
    }

    /** Leaves it on, because only the person can turn it on again. */
    private suspend fun pickWhileOn(slot: Int, fiveGOnly: Boolean): Picked {
        val helper = if (isListed()) started().also { isStuck = it == null } else null
        refresh()
        return helper?.pick(slot, fiveGOnly) ?: Picked.No
    }

    private suspend fun started() = withTimeoutOrNull(5.seconds) { running.filterNotNull().first() }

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
        turnOffLeftover()
    }

    /**
     * With the permission, nothing needs it to stay on. It can still be: turned on by hand before a computer gave the
     * permission, or after a crash halfway, when Android lists it without running it and wouldn't start it again.
     */
    private fun turnOffLeftover() {
        if (isAllowed() && isListed()) enabled = enabled.withoutService(me)
    }

    /** Android's floating icon stays on the screen for as long as a service is in one of these lists. */
    private suspend fun Shell.dropShortcut(list: String) {
        val now = run("settings get secure $list")?.output?.trim() ?: return
        val without = now.withoutService(me)
        // Emptied and not deleted, because Android would put its own default in a missing one.
        if (now != "null" && without != now) run("settings put secure $list '$without'")
    }

    private fun look() = when {
        isAllowed() -> HelperState.OnDemand
        !isListed() -> HelperState.Off
        isStuck && running.value == null -> HelperState.Stuck
        else -> HelperState.On
    }

    private fun isListed() = enabled.hasService(me)

    /** Its shortcut is a second switch in Android's settings, easily taken for the first. */
    private fun hasIcon() = try {
        Secure.getString(context.contentResolver, SHORTCUTS.first()).hasService(me)
    } catch (_: SecurityException) {
        false // Android can keep this list from apps.
    }

    private fun isAllowed() = context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PERMISSION_GRANTED

    /**
     * Turns off developer options and both kinds of debugging, which giving the permission may have needed. Bank apps
     * can refuse to open while they are on.
     */
    fun turnDebuggingOff() {
        if (!isAllowed()) return
        listOf("adb_wifi_enabled", Global.ADB_ENABLED, Global.DEVELOPMENT_SETTINGS_ENABLED).forEach { Global.putInt(context.contentResolver, it, 0) }
    }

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

/** What gives the permission, for any shell that Android trusts. */
fun grantCommand(context: Context) = "pm grant --user ${Process.myUid() / 100_000} ${context.packageName} $WRITE_SECURE_SETTINGS"

internal fun String?.hasService(service: ComponentName) = orEmpty().split(':').any { ComponentName.unflattenFromString(it) == service }

/** A list of services as Android keeps it in its settings, where a missing one can read as "null". */
internal fun String?.withoutService(service: ComponentName): String =
    orEmpty().split(':').filter { it.isNotEmpty() && it != "null" && ComponentName.unflattenFromString(it) != service }.joinToString(":")
