package fx.stay5g.network.selfhost

import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import fx.stay5g.network.IShellService
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.Shell
import fx.stay5g.network.ShellResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

enum class ServerState { Unsupported, NeedsSetup, Ready }

/** Where the shell stands, from the binder the server last pushed. */
fun serverState(binder: IBinder?, supported: Boolean): ServerState = when {
    !supported -> ServerState.Unsupported
    binder?.isBinderAlive == true -> ServerState.Ready
    else -> ServerState.NeedsSetup
}

/** The one command a self-paired shell runs to leave the server behind; see [ServerMain] for the receiving end. */
fun serverLaunchCommand(apkPath: String, packageName: String): String {
    val main = "fx.stay5g.network.selfhost.ServerMain"
    return "setsid sh -c \"CLASSPATH='$apkPath' exec app_process /system/bin " +
        "--nice-name='$packageName:server' $main --authority='$packageName.server' --package='$packageName'\" " +
        ">/dev/null 2>&1 </dev/null &"
}

/**
 * The privileged shell, backed by the self-hosted [ServerMain] over the binder it pushes to [ServerReceiver]. Replaces
 * the old Shizuku path: once paired, the server survives until reboot and every switch runs straight through it.
 */
class SelfHostedShell(
    private val apkPath: String,
    private val packageName: String,
    private val subscriptionId: (slot: Int) -> Int?,
    scope: CoroutineScope,
    private val binders: StateFlow<IBinder?> = ServerReceiver.received,
    private val supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
) : Shell {
    val state: StateFlow<ServerState> = binders
        .map { serverState(it, supported) }
        .stateIn(scope, SharingStarted.Eagerly, serverState(binders.value, supported))

    fun launchCommand() = serverLaunchCommand(apkPath, packageName)

    override suspend fun run(command: String): ShellResult? = ask {
        it.run(command).let { r -> ShellResult(r[0].toInt(), r.getOrElse(1) { "" }) }
    }

    suspend fun batteryRule(slot: Int): NetworkTypes? =
        subscriptionId(slot)?.let { id -> ask { it.batteryRule(id) } }?.takeIf { it >= 0 }?.let(::NetworkTypes)

    suspend fun setBatteryRule(slot: Int, types: NetworkTypes): Boolean? =
        subscriptionId(slot)?.let { id -> ask { it.setBatteryRule(id, types.mask) } }

    suspend fun callsOver5g(slot: Int): Boolean? =
        subscriptionId(slot)?.let { id -> ask { it.callsOver5g(id) } }?.takeIf { it >= 0 }?.let { it == 1 }

    suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean? =
        subscriptionId(slot)?.let { id -> ask { it.setCallsOver5g(id, on) } }

    private suspend fun <T : Any> ask(call: (IShellService) -> T): T? = withContext(Dispatchers.IO) {
        val service = binders.value?.takeIf { it.isBinderAlive }?.let(IShellService.Stub::asInterface) ?: return@withContext null
        try {
            call(service)
        } catch (_: RemoteException) {
            null
        }
    }
}
