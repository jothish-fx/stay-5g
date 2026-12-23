package fx.stay5g.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Behaves like the phone's shell. Its timers keep running when the shell is unreachable, as on a real phone. */
class FakePhone(private val scope: CoroutineScope, var mode: String) : Shell {
    /** What the modem last accepted. The phone can report another mode when it saved one the modem refused. */
    var modem = mode
    val commands = mutableListOf<String>()
    var reachable = true
    var ignoresChanges = false
    var canStartTimers = true
    var trimsTo: String? = null

    /** The modem says no to this mask. */
    var refuses: (mask: String) -> Boolean = { false }

    /** A Pixel saves a refused mode anyway. A Galaxy keeps the old one. */
    var savesRefused = false
    private val timers = mutableMapOf<String, Job>()

    fun timerRunning(slot: Int = 0) = timers["$slot"]?.isActive == true

    override suspend fun run(command: String): ShellResult? {
        if (!reachable) return null
        commands += command
        return when {
            command.startsWith("setsid") -> { startTimer(command); ok() }
            command.startsWith("pkill") -> { timers.remove(command.slot())?.cancel(); ok() }
            command.startsWith("pgrep") -> ShellResult(if (timers[command.slot()]?.isActive == true) 0 else 1, "")
            command.contains(" get-allowed") -> ok("$mode\n")
            command.contains(" set-allowed") -> 
                ok("set-allowed-network-types-for-users ${if (change(command.substringAfterLast(' '))) "completed" else "failed"}\n")
            else -> error("unexpected command: $command")
        }
    }

    private fun startTimer(command: String) {
        if (!canStartTimers) return
        val seconds = Regex("sleep (\\d+)").find(command)!!.groupValues[1].toLong()
        val masks = Regex("set-allowed\\S+ -s \\d ([01]+)").findAll(command).map { it.groupValues[1] }.toList()
        timers[command.slot()] = scope.launch {
            delay(seconds * 1_000)
            while (!masks.map(::change).last()) delay(5_000)
        }
    }

    /** False when refused. */
    private fun change(mask: String): Boolean {
        if (ignoresChanges) return true
        val refused = refuses(mask)
        val names = if (mask == NetworkTypes.FiveGOnly.toBinary()) "NR" else trimsTo ?: NAMES.getValue(mask)
        // Android answers "completed" without asking the modem when nothing would change.
        if (names == mode) return true
        if (!refused || savesRefused) mode = names
        if (!refused) modem = names
        return !refused
    }

    private fun String.slot() = Regex("tay5g-restore-(\\d)").find(this)!!.groupValues[1]
    private fun ok(out: String = "") = ShellResult(0, out)

    companion object {
        const val LTE_NR = "LTE|NR"
        const val WIDE = "GPRS|EDGE|UMTS|CDMA|CDMA - EvDo rev. 0|CDMA - EvDo rev. A|CDMA - 1xRTT|HSDPA|HSUPA|HSPA|" +
            "CDMA - EvDo rev. B|LTE|CDMA - eHRPD|HSPA+|GSM|TD_SCDMA|LTE_CA|NR"
        private val NAMES = mapOf("10000001000000000000" to LTE_NR, "11000001000000000000" to "LTE|LTE_CA|NR", "11011111101111111111" to WIDE)
    }
}

class FakeStore : RestoreStore {
    val saved = mutableMapOf<Int, NetworkTypes>()
    override suspend fun load(slot: Int) = saved[slot]
    override suspend fun save(slot: Int, types: NetworkTypes) { saved[slot] = types }
}
