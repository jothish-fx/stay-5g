package fx.stay5g.app

import android.content.Context
import android.os.PowerManager
import fx.stay5g.network.Connection
import fx.stay5g.network.NetworkMode
import fx.stay5g.network.PhoneConnection
import fx.stay5g.network.RestoreStore
import fx.stay5g.network.ShizukuShell
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.Sim
import fx.stay5g.network.SwitchResult
import fx.stay5g.network.activeSims
import fx.stay5g.network.canReadPhone
import fx.stay5g.network.openHiddenScreen
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Longer than the restore timer, so once it has passed, an unconfirmed switch has been undone. */
val UNDONE_AFTER = 35.seconds

/** Everything the screens need from the phone. */
interface Phone {
    val shizuku: StateFlow<ShizukuState>
    fun refreshShizuku()
    fun requestShizukuPermission()

    fun canRead(): Boolean
    fun sims(): List<Sim>
    fun connection(slot: Int): Flow<Connection>

    /** Null when it can't be read. */
    suspend fun isFiveGOnly(slot: Int): Boolean?
    suspend fun stayOn5g(slot: Int): SwitchResult
    suspend fun automatic(slot: Int): SwitchResult

    /** False when this phone has none. */
    fun openHiddenScreen(): Boolean
}

class RealPhone(private val context: Context, store: RestoreStore) : Phone {
    private val shell = ShizukuShell(context)
    private val connection = PhoneConnection(context)
    private val mode = NetworkMode(shell, store, connection::isOnStandalone5g)

    override val shizuku = shell.state
    override fun refreshShizuku() = shell.refresh()
    override fun requestShizukuPermission() = shell.requestPermission()

    override fun canRead() = canReadPhone(context)
    override fun sims() = activeSims(context)
    override fun connection(slot: Int) = connection.observe(slot)

    override suspend fun isFiveGOnly(slot: Int) = mode.read(slot)?.isFiveGOnly
    override suspend fun automatic(slot: Int) = mode.automatic(slot)

    /** Keeps the phone awake, because the restore timer stands still while it sleeps. */
    override suspend fun stayOn5g(slot: Int): SwitchResult {
        val awake = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stay5g:check")
        awake.setReferenceCounted(false)
        awake.acquire(UNDONE_AFTER.inWholeMilliseconds)
        val result = mode.stayOn5g(slot)
        // After losing control, the timer still has to run, so the lock is left to end by itself.
        if (result != SwitchResult.LostControl) awake.release()
        return result
    }

    override fun openHiddenScreen() = openHiddenScreen(context)
}
