package fx.stay5g.network.selfhost

import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import fx.stay5g.network.IShellService
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.Shell
import fx.stay5g.network.ShellResult
import fx.stay5g.network.subscriptionId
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

private const val SERVER_MAIN = "fx.stay5g.network.selfhost.ServerMain"

/** The one command a self-paired shell runs to leave the server behind; see [ServerMain] for the receiving end. */
fun serverLaunchCommand(apkPath: String, packageName: String): String =
    // The hang-up when an adb terminal closes would kill the server before setsid has taken it out of the session.
    "trap '' HUP; setsid sh -c \"CLASSPATH='$apkPath' exec app_process /system/bin " +
        "--nice-name='$packageName:server' $SERVER_MAIN --authority='$packageName.server' --package='$packageName'\" " +
        ">/dev/null 2>&1 </dev/null &"

/** The one line to paste on a computer: the same server, started once over adb. The apk path is resolved on the phone. */
fun adbServerCommand(packageName: String): String =
    "adb shell 'CLASSPATH=\$(pm path $packageName | cut -d: -f2) setsid app_process /system/bin " +
        "--nice-name=$packageName:server $SERVER_MAIN --authority=$packageName.server --package=$packageName " +
        "</dev/null >/dev/null 2>&1 &'"

/**
 * The privileged shell, backed by the self-hosted [ServerMain] over the binder it pushes to [ServerReceiver]. Replaces
 * the old Shizuku path: once paired, the server survives until a reboot or a change of USB mode, and every switch runs
 * straight through it.
 */
class SelfHostedShell(
    private val context: Context,
    scope: CoroutineScope,
    private val binders: StateFlow<IBinder?> = ServerReceiver.received,
    // The server would run on older versions too, but they have no command to switch with.
    private val supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
) : Shell {
    val state: StateFlow<ServerState> = binders
        .map { serverState(it, supported) }
        .stateIn(scope, SharingStarted.Eagerly, serverState(binders.value, supported))

    // ponytail: base.apk only; add splitSourceDirs if the app ever ships split APKs.
    fun launchCommand() = serverLaunchCommand(context.applicationInfo.sourceDir, context.packageName)

    override suspend fun run(command: String): ShellResult? = ask {
        it.run(command).let { r -> ShellResult(r[0].toInt(), r.getOrElse(1) { "" }) }
    }

    suspend fun batteryRule(slot: Int): NetworkTypes? =
        subscriptionId(context, slot)?.let { id -> ask { it.batteryRule(id) } }?.takeIf { it >= 0 }?.let(::NetworkTypes)

    suspend fun setBatteryRule(slot: Int, types: NetworkTypes): Boolean? =
        subscriptionId(context, slot)?.let { id -> ask { it.setBatteryRule(id, types.mask) } }

    suspend fun callsOver5g(slot: Int): Boolean? =
        subscriptionId(context, slot)?.let { id -> ask { it.callsOver5g(id) } }?.takeIf { it >= 0 }?.let { it == 1 }

    suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean? =
        subscriptionId(context, slot)?.let { id -> ask { it.setCallsOver5g(id, on) } }

    private suspend fun <T : Any> ask(call: (IShellService) -> T): T? = withContext(Dispatchers.IO) {
        val service = binders.value?.takeIf { it.isBinderAlive }?.let(IShellService.Stub::asInterface) ?: return@withContext null
        try {
            call(service)
        } catch (_: RemoteException) {
            null
        }
    }
}
