package fx.stay5g.network

import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps the setting to go back to, for each SIM slot. */
interface RestoreStore {
    suspend fun load(slot: Int): NetworkTypes?
    suspend fun save(slot: Int, types: NetworkTypes)
}

enum class SwitchResult {
    /** On 5G only, and standalone 5G has lasted a few seconds since the switch. */
    Confirmed,

    /** 4G is allowed again. */
    Restored,

    /** The phone accepted the command but didn't change. */
    Ignored,

    /** Standalone 5G never appeared, so the old setting is back. */
    NoService,

    /** The restore timer ran before the switch was confirmed. */
    SwitchUndone,

    /** The shell stopped answering. If a switch was under way, the timer undoes it. */
    LostControl,

    /** The shell can't be reached. Nothing changed. */
    NeedsSetup,

    /** Without phone access, 5G could never be confirmed. Nothing changed. */
    NeedsPermission,

    /** The current setting isn't understood, so it couldn't be restored. Nothing changed. */
    Unreadable,

    /** A newer request took over. */
    Cancelled,
}

/**
 * The only way to change the network mode.
 *
 * Before switching to 5G only, a timer starts in the phone's own shell. It puts the old setting back unless 5G is
 * confirmed first, even if this app is closed or Shizuku stops.
 *
 * @param isOnStandalone5g null when the app may not know, because phone access was refused.
 */
class NetworkMode(
    private val shell: Shell,
    private val store: RestoreStore,
    private val isOnStandalone5g: suspend (slot: Int) -> Boolean?,
) {
    private val latest = AtomicReference<Deferred<SwitchResult>?>(null)
    private val oneAtATime = Mutex()

    suspend fun read(slot: Int): NetworkTypes? =
        shell.run("cmd phone get-allowed-network-types-for-users -s $slot")
            ?.takeIf { it.exitCode == 0 }
            ?.let { NetworkTypes.parse(it.output) }

    suspend fun stayOn5g(slot: Int): SwitchResult = replacingCurrent { switchTo5g(slot) }

    suspend fun automatic(slot: Int): SwitchResult = replacingCurrent {
        set(slot, savedOrEverything(slot)) ?: return@replacingCurrent SwitchResult.NeedsSetup
        val now = read(slot) ?: return@replacingCurrent SwitchResult.LostControl
        if (now.isFiveGOnly) return@replacingCurrent SwitchResult.Ignored
        cancelTimer(slot)
        SwitchResult.Restored
    }

    private suspend fun switchTo5g(slot: Int): SwitchResult {
        if (isOnStandalone5g(slot) == null) return SwitchResult.NeedsPermission
        // Told apart from an unreadable setting, so the app can say which it is.
        val reply = shell.run("cmd phone get-allowed-network-types-for-users -s $slot") ?: return SwitchResult.NeedsSetup
        val before = reply.takeIf { it.exitCode == 0 }?.let { NetworkTypes.parse(it.output) } ?: return SwitchResult.Unreadable
        // Never save 5G only as the way back, or Automatic would do nothing.
        val goBackTo = if (before.isFiveGOnly) savedOrEverything(slot) else before
        store.save(slot, goBackTo)

        cancelTimer(slot)
        startTimer(slot, goBackTo)
        if (timerIsRunning(slot) != true) return SwitchResult.LostControl

        set(slot, NetworkTypes.FiveGOnly)
        val after = read(slot) ?: return SwitchResult.LostControl
        if (!after.isFiveGOnly) {
            cancelTimer(slot)
            return SwitchResult.Ignored
        }
        val found5g = withTimeoutOrNull(CHECK) {
            var seconds = 0
            while (true) {
                if (isOnStandalone5g(slot) != true) seconds = 0 else if (seconds++ == STEADY) break
                delay(1.seconds)
            }
            true
        }
        return if (found5g == true) confirm(slot) else giveUp(slot, goBackTo)
    }

    /** Stops the timer first and reads the mode last, so a timer that just fired can't be missed. */
    private suspend fun confirm(slot: Int): SwitchResult {
        cancelTimer(slot)
        if (timerIsRunning(slot) != false) return SwitchResult.LostControl
        val now = read(slot) ?: return SwitchResult.LostControl
        return if (now.isFiveGOnly) SwitchResult.Confirmed else SwitchResult.SwitchUndone
    }

    private suspend fun giveUp(slot: Int, goBackTo: NetworkTypes): SwitchResult {
        set(slot, goBackTo)
        val now = read(slot)
        // Leave the timer alone unless the old setting is really back.
        if (now == null || now.isFiveGOnly) return SwitchResult.LostControl
        cancelTimer(slot)
        return SwitchResult.NoService
    }

    private suspend fun savedOrEverything(slot: Int) =
        store.load(slot)?.takeUnless { it.isFiveGOnly } ?: NetworkTypes.Everything

    private suspend fun set(slot: Int, types: NetworkTypes) = shell.run(setCommand(slot, types))

    private fun setCommand(slot: Int, types: NetworkTypes) =
        "cmd phone set-allowed-network-types-for-users -s $slot ${types.toBinary()}"

    private suspend fun startTimer(slot: Int, types: NetworkTypes) = shell.run(
        "setsid sh -c 'sleep ${TIMER.inWholeSeconds}; ${setCommand(slot, types)}; : stay5g-restore-$slot' >/dev/null 2>&1 </dev/null &",
    )

    // The brackets stop these from matching themselves. Without -9 the timer lingers until its sleep ends.
    private suspend fun cancelTimer(slot: Int) = shell.run("pkill -9 -f '[s]tay5g-restore-$slot'")

    private suspend fun timerIsRunning(slot: Int): Boolean? =
        shell.run("pgrep -f '[s]tay5g-restore-$slot'")?.let { it.exitCode == 0 }

    /** The newest request wins. Stopping a check halfway is safe, because its timer is still running. */
    private suspend fun replacingCurrent(work: suspend () -> SwitchResult): SwitchResult = coroutineScope {
        val mine = async(start = CoroutineStart.LAZY) { oneAtATime.withLock { work() } }
        latest.getAndSet(mine)?.cancelAndJoin()
        try {
            mine.await()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            SwitchResult.Cancelled
        }
    }

    private companion object {
        // How many seconds 5G must last. The first readings can still be from before the switch.
        const val STEADY = 5

        // Tune these two together after trying more phones. The gap leaves time to restore before the timer does.
        val CHECK = 25.seconds
        val TIMER = 30.seconds
    }
}
