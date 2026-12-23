package fx.stay5g.network

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** Whether a choice was made on the phone's hidden network screen. */
enum class Picked { Yes, No, Unsure }

/** The two dropdowns on that screen. */
internal interface NetworkScreen {
    /** What the dropdown shows now. Null when it isn't there, or when a dropdown is open. */
    suspend fun shown(dropdown: String): String?

    /** Opens the dropdown and reads every option. Empty when that fails. */
    suspend fun open(dropdown: String): List<String>

    /** Taps an option in the dropdown that is open. False when it couldn't be tapped. */
    suspend fun tap(option: String): Boolean

    /** Gives the phone time to take in the last choice. */
    suspend fun settle()

    companion object {
        const val SIM = "phoneIndex"
        const val TYPE = "preferredNetworkType"
    }
}

/** [Picked.No] means 5G only was not turned on. */
internal suspend fun NetworkScreen.pick(slot: Int, fiveGOnly: Boolean): Picked {
    fun isSim(option: String) = option.endsWith(" $slot")
    if (!isSim(shown(NetworkScreen.SIM) ?: return Picked.No)) {
        val sim = open(NetworkScreen.SIM).find(::isSim) ?: return Picked.No
        if (!tap(sim)) return Picked.No
    }
    // The network type below belongs to the SIM picked last, and shows it a moment later.
    settle()
    if (shown(NetworkScreen.SIM)?.let(::isSim) != true) return Picked.No

    // Read before the dropdown opens and hides it.
    val before = shown(NetworkScreen.TYPE)
    val with4g = open(NetworkScreen.TYPE).also { if (NR_ONLY !in it) return Picked.No }.filter { it.startsWith("NR/LTE") }
    // The longest one allows everything. Its name differs between phones.
    val wanted = if (fiveGOnly) NR_ONLY else with4g.maxByOrNull { it.length } ?: return Picked.No
    // Android can show an option that isn't really set, and then ignores it being chosen.
    if (before == wanted) {
        val other = with4g.filter { it != wanted }.minByOrNull { it.length } ?: return Picked.No
        if (!tap(other)) return Picked.No
        settle()
        if (wanted !in open(NetworkScreen.TYPE)) return Picked.No
    }
    if (!tap(wanted)) return Picked.Unsure
    settle()
    return if (shown(NetworkScreen.TYPE) == wanted) Picked.Yes else Picked.Unsure
}

private const val NR_ONLY = "NR only"

/**
 * Changes the network mode by choosing on the phone's hidden network screen, without Shizuku.
 *
 * No timer in the phone can undo it, so this switches back itself when 5G doesn't appear. That needs an unlocked phone.
 *
 * @param isOnStandalone5g null when the app may not know, because phone access was refused.
 */
class ScreenMode(
    private val pick: suspend (slot: Int, fiveGOnly: Boolean) -> Picked,
    private val isLocked: () -> Boolean,
    private val isInCall: () -> Boolean,
    private val isOnStandalone5g: suspend (slot: Int) -> Boolean?,
) {
    suspend fun stayOn5g(slot: Int): SwitchResult {
        if (isOnStandalone5g(slot) == null) return SwitchResult.NeedsPermission
        if (isInCall()) return SwitchResult.InCall
        val picked = pick(slot, true)
        if (picked == Picked.No) return SwitchResult.ScreenFailed
        if (picked == Picked.Yes && standalone5gLasts { isOnStandalone5g(slot) }) return SwitchResult.Confirmed
        return when {
            !switchBack(slot) -> SwitchResult.ScreenUnsure
            picked == Picked.Yes -> SwitchResult.NoService
            else -> SwitchResult.ScreenFailed
        }
    }

    suspend fun automatic(slot: Int): SwitchResult {
        if (isInCall()) return SwitchResult.InCall
        return when (pickAutomatic(slot)) {
            Picked.Yes -> SwitchResult.Restored
            Picked.No -> SwitchResult.ScreenFailed
            Picked.Unsure -> SwitchResult.ScreenUnsure
        }
    }

    /** Waits as long as it takes, because phones refuse this during a call and a locked one hides the screen. */
    private suspend fun switchBack(slot: Int): Boolean {
        repeat(TRIES) {
            while (isLocked() || isInCall()) delay(1.seconds)
            if (pickAutomatic(slot) == Picked.Yes) return true
        }
        return false
    }

    /** A phone refuses this during a call, but its screen shows the new choice all the same. */
    private suspend fun pickAutomatic(slot: Int) = pick(slot, false).let { if (it == Picked.Yes && isInCall()) Picked.Unsure else it }

    private companion object { const val TRIES = 3 }
}
