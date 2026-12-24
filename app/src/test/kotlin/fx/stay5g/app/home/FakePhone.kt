package fx.stay5g.app.home

import fx.stay5g.app.Phone
import fx.stay5g.network.Connection
import fx.stay5g.network.HelperState
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.Sim
import fx.stay5g.network.SwitchResult
import fx.stay5g.network.adb.Pairing
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

class FakePhone : Phone {
    override val shizuku = MutableStateFlow(ShizukuState.Ready)
    override val helper = MutableStateFlow(HelperState.Off)
    override val helperShowsIcon = MutableStateFlow(false)
    val connections = MutableStateFlow(Connection.FourG)
    val weak = MutableStateFlow(false)
    var allowed = true
    var simList = listOf(Sim(0, "Jio"))
    var mode: NetworkTypes? = NetworkTypes.Everything

    /** For SIMs in another mode than [mode]. */
    val modes = mutableMapOf<Int, NetworkTypes>()
    var hasHiddenScreen = true
    var hiddenScreensOpened = 0
    var inCall = false
    var locked = false
    var searching = true

    /** Each SIM that was asked to go back to Automatic. */
    val automatics = mutableListOf<Int>()
    var usesDataOf = 0
    var timerRunning = false
    var automaticResult: SwitchResult? = null
    var blocks5g = false
    var keepsBlocking = false
    var pairing = Pairing.Done
    val codes = mutableListOf<String>()
    var calls5g: Boolean? = false
    var refusesCalls5g = false

    /** Holds back the answer to a read that has already happened. */
    var slowRead: CompletableDeferred<Unit>? = null

    /** Holds back the answer of [automatic] after the mode has changed. */
    var slowAutomatic: CompletableDeferred<Unit>? = null
    val slotsUsed = mutableListOf<Int>()
    private var check: CompletableDeferred<SwitchResult>? = null

    fun finishCheck(result: SwitchResult) = check!!.complete(result)

    override fun canRead() = allowed
    override fun sims() = if (allowed) simList else emptyList()
    override fun connection(slot: Int) = connections
    override fun weak5g(slot: Int) = weak
    override fun openHiddenScreen() = hasHiddenScreen.also { hiddenScreensOpened++ }
    override fun isInCall() = inCall
    override fun isLocked() = locked
    override fun canSearch(slot: Int) = searching
    override suspend fun waitAwake(time: Duration) = delay(time)
    override fun dataSlot() = usesDataOf
    override fun refreshOneTap() = Unit
    override fun openHelperSwitch() = Unit
    override fun turnDebuggingOff() = Unit
    override val canPair = true
    override suspend fun setUpWithCode(code: String) = pairing.also { codes += code }
    override suspend fun setUpHelper() = true.also { helper.value = HelperState.OnDemand }
    override fun requestShizukuPermission() = Unit

    override suspend fun isFiveGOnly(slot: Int): Boolean? {
        slotsUsed += slot
        return (modes[slot] ?: mode)?.takeIf { shizuku.value == ShizukuState.Ready }?.isFiveGOnly
    }

    override suspend fun is5gBlocked(slot: Int) = blocks5g.takeIf { shizuku.value == ShizukuState.Ready }.also { slowRead?.await() }

    override suspend fun allow5g(slot: Int): Boolean? {
        if (shizuku.value != ShizukuState.Ready) return null
        slotsUsed += slot
        if (!keepsBlocking) blocks5g = false
        return !blocks5g
    }

    override suspend fun callsOver5g(slot: Int) = calls5g?.takeIf { shizuku.value == ShizukuState.Ready }

    override suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean? {
        slotsUsed += slot
        if (!refusesCalls5g) calls5g = on
        return callsOver5g(slot)
    }

    override suspend fun willSwitchBack(slot: Int) = timerRunning.takeIf { shizuku.value == ShizukuState.Ready }

    override suspend fun stayOn5g(slot: Int): SwitchResult {
        slotsUsed += slot
        mode = NetworkTypes.FiveGOnly
        return CompletableDeferred<SwitchResult>().also { check = it }.await()
    }

    override suspend fun automatic(slot: Int): SwitchResult {
        slotsUsed += slot
        automatics += slot
        check?.complete(SwitchResult.Cancelled)
        if (shizuku.value != ShizukuState.Ready && !helper.value.isSetUp) return SwitchResult.NeedsSetup
        slowAutomatic?.let {
            mode = NetworkTypes.FiveGAnd4g
            it.await()
        }
        automaticResult?.let { return it }
        mode = NetworkTypes.Everything
        return SwitchResult.Restored
    }
}
