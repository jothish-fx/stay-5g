package fx.stay5g.app.speed

import android.net.TrafficStats
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fx.stay5g.app.Phone
import fx.stay5g.app.Store
import fx.stay5g.network.Connection
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Bits per second. In a result, zero means not measured. */
data class Speed(val down: Long = 0, val up: Long = 0)

/** What a speed was measured on. The connection decides it, not the mode, so it also works without Shizuku. */
enum class Side { Standalone5g, With4g }

@Immutable
data class SpeedState(
    val measuring: Boolean = false,
    val now: Speed = Speed(),
    /** Data flows, but not over mobile, so there is nothing to measure. */
    val onWifi: Boolean = false,
    val results: Map<Side, Speed> = emptyMap(),
    val needsPhonePermission: Boolean = false,
    /** The phone didn't let the app float over the speed test. */
    val cannotFloat: Boolean = false,
)

/** Bytes that went over mobile since the phone started, at a moment in milliseconds. [allDown] includes Wi-Fi. */
class Traffic(val down: Long, val up: Long, val allDown: Long, val at: Long)

/** The phone counts this for every app together, and any app may read it. */
fun mobileTraffic() = Traffic(
    TrafficStats.getMobileRxBytes(),
    TrafficStats.getMobileTxBytes(),
    TrafficStats.getTotalRxBytes(),
    SystemClock.elapsedRealtime(),
)

/**
 * Measures how fast mobile data goes while the person runs a speed test of their choice in another app.
 * That way Stay 5G needs no internet access and no server.
 */
class SpeedViewModel(private val phone: Phone, private val store: Store, private val traffic: () -> Traffic) : ViewModel() {
    private val _state = MutableStateFlow(SpeedState())
    val state: StateFlow<SpeedState> = _state.asStateFlow()
    private var measuring: Job? = null

    /** Reads the results for the SIM that has mobile data now. */
    fun look() {
        viewModelScope.launch {
            val slot = phone.dataSlot()
            val results = Side.entries.mapNotNull { side -> store.speed(slot, side)?.let { side to it } }.toMap()
            _state.update { it.copy(results = results, needsPhonePermission = !phone.canRead()) }
        }
    }

    fun start() {
        measuring?.cancel()
        _state.update { it.copy(measuring = true, now = Speed(), onWifi = false, cannotFloat = false) }
        measuring = viewModelScope.launch {
            val slot = phone.dataSlot()
            phone.connection(slot).map(::sideOf).distinctUntilChanged().collectLatest { side -> measure(slot, side) }
        }
    }

    /** Forgets the results of the SIM that has mobile data now. */
    fun clear() {
        viewModelScope.launch {
            store.clearSpeeds(phone.dataSlot())
            look()
        }
    }

    fun stop() = stop(cannotFloat = false)

    fun stop(cannotFloat: Boolean) {
        if (measuring?.isActive != true) return
        measuring?.cancel()
        _state.update { it.copy(measuring = false, cannotFloat = cannotFloat) }
    }

    private suspend fun measure(slot: Int, side: Side?) {
        // The fastest moment counts, however many tests it takes. So background traffic can't replace a real result.
        var best = side?.let { store.speed(slot, it) } ?: Speed()
        val samples = ArrayDeque<Traffic>()
        while (true) {
            samples += traffic()
            if (samples.size > WINDOW) {
                samples.removeFirst()
                val now = speedBetween(samples.first(), samples.last())
                val onWifi = now.down < LEAST && bitsPerSecond(samples.first(), samples.last()) { it.allDown } >= LEAST
                _state.update { it.copy(now = now, onWifi = onWifi) }
                // A download also sends a little back, to confirm what arrived. That says nothing about the upload speed.
                val up = now.up.takeIf { it >= LEAST && it > now.down } ?: 0
                val down = now.down.takeIf { it >= LEAST } ?: 0
                val better = Speed(maxOf(best.down, down), maxOf(best.up, up))
                if (side != null && better != best) {
                    best = better
                    _state.update { it.copy(results = it.results + (side to better)) }
                    store.setSpeed(slot, side, better)
                }
            }
            delay(1.seconds)
        }
    }

    private fun speedBetween(first: Traffic, last: Traffic) =
        Speed(bitsPerSecond(first, last) { it.down }, bitsPerSecond(first, last) { it.up })

    private fun bitsPerSecond(first: Traffic, last: Traffic, bytes: (Traffic) -> Long) =
        (bytes(last) - bytes(first)) * 8_000 / (last.at - first.at).coerceAtLeast(1)

    private companion object {
        /** Seconds in one reading. Newer phones refresh the counts only once a second, so shorter ones would jump. */
        const val WINDOW = 3

        /** Below 1 Mbps it's more likely the phone's own background traffic than a speed test. */
        const val LEAST = 1_000_000L
    }
}

private fun sideOf(connection: Connection) = when (connection) {
    Connection.Standalone5g -> Side.Standalone5g
    Connection.FiveGWith4g, Connection.FourG -> Side.With4g
    else -> null
}
