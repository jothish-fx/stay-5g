package fx.stay5g.app

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import fx.stay5g.network.Connection
import fx.stay5g.network.HelperState
import fx.stay5g.network.NetworkMode
import fx.stay5g.network.PhoneConnection
import fx.stay5g.network.RestoreStore
import fx.stay5g.network.ScreenMode
import fx.stay5g.network.ShizukuShell
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.Sim
import fx.stay5g.network.SwitchResult
import fx.stay5g.network.TapHelper
import fx.stay5g.network.activeSims
import fx.stay5g.network.adb.OwnShell
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.canReadPhone
import fx.stay5g.network.openHiddenScreen
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Longer than the restore timer. The phone can refuse to switch back for a while, such as during a call. */
val USUALLY_UNDONE_AFTER = 35.seconds

/** Everything the screens need from the phone. */
interface Phone {
    val shizuku: StateFlow<ShizukuState>
    /** Looks again at what one-tap can use. */
    fun refreshOneTap()
    fun requestShizukuPermission()

    /** Whether the tap helper can make the choices on the hidden screen. */
    val helper: StateFlow<HelperState>
    val helperShowsIcon: StateFlow<Boolean>

    /** Opens Android's settings where the tap helper is turned on. */
    fun openHelperSwitch()

    /** Gives the permission through Shizuku, so that the tap helper is on only during a switch. False when the phone refuses. */
    suspend fun setUpHelper(): Boolean

    /** Whether this version of Android lets the app pair with its own phone. */
    val canPair: Boolean

    /** Gives the permission without anything but this phone, with the code from Android's wireless debugging. */
    suspend fun setUpWithCode(code: String): Pairing

    /** Turns off what giving the permission needed. Bank apps can refuse to open while it is on. */
    fun turnDebuggingOff()

    fun canRead(): Boolean
    fun sims(): List<Sim>
    fun connection(slot: Int): Flow<Connection>
    fun weak5g(slot: Int): Flow<Boolean>

    fun isInCall(): Boolean
    fun isLocked(): Boolean

    /** False in airplane mode and without that SIM, when having no service means nothing. */
    fun canSearch(slot: Int): Boolean

    /** Waits, and keeps the phone awake for it and for a moment after. Otherwise the time stands still while it sleeps. */
    suspend fun waitAwake(time: Duration)

    /** The SIM that mobile data goes through. */
    fun dataSlot(): Int

    /** Null when it can't be read. */
    suspend fun isFiveGOnly(slot: Int): Boolean?
    /** Whether an unconfirmed switch is still going to be undone. Null when it can't be read. */
    suspend fun willSwitchBack(slot: Int): Boolean?
    suspend fun stayOn5g(slot: Int): SwitchResult
    suspend fun automatic(slot: Int): SwitchResult

    /** Whether the phone itself blocks 5G to save battery. Null when it can't be read. */
    suspend fun is5gBlocked(slot: Int): Boolean?

    /** Lifts that block until battery saver turns on again. False when it stays, null when Shizuku can't be reached. */
    suspend fun allow5g(slot: Int): Boolean?

    /** Whether calls may use 5G, which the phone's own settings can hide. Null when it can't be read. */
    suspend fun callsOver5g(slot: Int): Boolean?

    /** Whether it is on afterwards. Null when Shizuku can't be reached. */
    suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean?

    /** False when this phone has none. */
    fun openHiddenScreen(): Boolean
}

class RealPhone(private val context: Context, store: RestoreStore) : Phone {
    private val shell = ShizukuShell(context)
    private val ownShell = OwnShell.ofThisPhone()
    private val connection = PhoneConnection(context)
    private val tapHelper = TapHelper(context)
    private val byScreen = ScreenMode(tapHelper::pick, ::isLocked, connection::isInCall, connection::isOnStandalone5g)
    private val mode = NetworkMode(shell, store, connection::isInCall, connection::isOnStandalone5g)

    override val shizuku = shell.state
    override fun refreshOneTap() {
        shell.refresh()
        tapHelper.refresh()
    }

    override fun requestShizukuPermission() = shell.requestPermission()
    override val helper = tapHelper.state
    override val helperShowsIcon = tapHelper.showsIcon
    override fun openHelperSwitch() {
        tapHelper.openSwitch()
    }

    override suspend fun setUpHelper() = tapHelper.setUp(shell)

    override val canPair = ownShell != null
    override suspend fun setUpWithCode(code: String) = ownShell?.borrow(code, tapHelper::setUp) ?: Pairing.Failed
    override fun turnDebuggingOff() = tapHelper.turnDebuggingOff()

    override fun canRead() = canReadPhone(context)
    override fun sims() = activeSims(context)
    override fun connection(slot: Int) = connection.observe(slot)
    override fun weak5g(slot: Int) = connection.weak5g(slot)
    override fun isInCall() = connection.isInCall()
    override fun dataSlot() = fx.stay5g.network.dataSlot()

    override suspend fun isFiveGOnly(slot: Int) = mode.read(slot)?.isFiveGOnly
    override suspend fun willSwitchBack(slot: Int) = mode.timerIsRunning(slot)
    override suspend fun automatic(slot: Int) = if (usesHelper()) byScreen.automatic(slot) else mode.automatic(slot)

    override suspend fun is5gBlocked(slot: Int) = shell.batteryRule(slot)?.allows5g?.not()

    override suspend fun allow5g(slot: Int): Boolean? {
        val rule = shell.batteryRule(slot) ?: return null
        shell.setBatteryRule(slot, rule.with5g()) ?: return null
        // The answer also says no when the modem refuses the user's own setting, so the rule is read again.
        return shell.batteryRule(slot)?.allows5g
    }

    override suspend fun callsOver5g(slot: Int) = shell.callsOver5g(slot)

    override suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean? {
        shell.setCallsOver5g(slot, on) ?: return null
        // Phones can accept this and still ignore it, so it is read again.
        return shell.callsOver5g(slot)
    }

    /** Keeps the phone awake, because the restore timer stands still while it sleeps. */
    override suspend fun stayOn5g(slot: Int): SwitchResult {
        if (usesHelper()) return byScreen.stayOn5g(slot)
        val awake = stayAwake(USUALLY_UNDONE_AFTER)
        // After losing control, or when stopped halfway, the timer may still have to run, so the lock ends by itself.
        return mode.stayOn5g(slot).also { if (it != SwitchResult.LostControl) awake.release() }
    }

    override fun openHiddenScreen() = openHiddenScreen(context)

    private fun usesHelper() = shizuku.value != ShizukuState.Ready && helper.value.isSetUp

    override fun canSearch(slot: Int) = sims().any { it.slot == slot } &&
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 0

    override suspend fun waitAwake(time: Duration) {
        val awake = stayAwake(time + 20.seconds)
        try {
            delay(time)
        } catch (e: CancellationException) {
            awake.release()
            throw e
        }
    }

    private fun stayAwake(atMost: Duration) = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stay5g:check")
        .apply {
            setReferenceCounted(false)
            acquire(atMost.inWholeMilliseconds)
        }

    override fun isLocked() = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
        !context.getSystemService(PowerManager::class.java).isInteractive
}
