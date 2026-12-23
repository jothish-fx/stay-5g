package fx.stay5g.network

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuState { Unsupported, NotInstalled, NotRunning, NotAllowed, Ready }

/** Android's shell, reached through Shizuku. */
class ShizukuShell(private val context: Context) : Shell {
    private val _state = MutableStateFlow(ShizukuState.NotInstalled)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val binding = Mutex()
    @Volatile private var service: IShellService? = null
    private var connected = CompletableDeferred<Unit>()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service = IShellService.Stub.asInterface(binder)
            connected.complete(Unit)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Shizuku.addBinderReceivedListenerSticky { refresh() }
            Shizuku.addBinderDeadListener {
                service = null
                refresh()
            }
            Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        }
        refresh()
    }

    /** Call when the app comes back to the front. Nothing announces that Shizuku was installed. */
    fun refresh() {
        _state.value = when {
            // The network mode command arrived in Android 12.
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> ShizukuState.Unsupported
            isRunning() -> if (isAllowed()) ShizukuState.Ready else ShizukuState.NotAllowed
            isInstalled() -> ShizukuState.NotRunning
            else -> ShizukuState.NotInstalled
        }
    }

    fun requestPermission() {
        if (state.value != ShizukuState.NotAllowed) return
        try {
            // After a refusal for good, Shizuku answers no without asking. Only its own list of apps can change that.
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)?.let(context::startActivity)
            } else {
                Shizuku.requestPermission(0)
            }
        } catch (_: RuntimeException) {
            // Shizuku stopped between the check and the call.
            refresh()
        }
    }

    private fun isRunning() = Shizuku.pingBinder() && !Shizuku.isPreV11()

    private fun isAllowed() = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: RuntimeException) {
        // Shizuku stopped just now, which it announces as well.
        false
    }

    override suspend fun run(command: String): ShellResult? =
        ask { it.run(command) }?.let { (exitCode, output) -> ShellResult(exitCode.toInt(), output) }

    /** What the phone allows this SIM while saving battery. Null when it can't be read. */
    suspend fun batteryRule(slot: Int): NetworkTypes? {
        val id = subscriptionId(context, slot) ?: return null
        return ask { it.batteryRule(id) }?.takeIf { it >= 0 }?.let(::NetworkTypes)
    }

    /** The phone writes this rule again whenever battery saver turns on or off. Null when the shell can't be reached. */
    suspend fun setBatteryRule(slot: Int, types: NetworkTypes): Boolean? {
        val id = subscriptionId(context, slot) ?: return null
        return ask { it.setBatteryRule(id, types.mask) }
    }

    /** Whether this SIM's calls may use 5G. Null when it can't be read. */
    suspend fun callsOver5g(slot: Int): Boolean? {
        val id = subscriptionId(context, slot) ?: return null
        return ask { it.callsOver5g(id) }?.takeIf { it >= 0 }?.let { it == 1 }
    }

    /** Null when the shell can't be reached. Read it again to know whether it worked. */
    suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean? {
        val id = subscriptionId(context, slot) ?: return null
        return ask { it.setCallsOver5g(id, on) }
    }

    private suspend fun <T : Any> ask(question: (IShellService) -> T): T? = withContext(Dispatchers.IO) {
        try {
            connect()?.let(question)
        } catch (_: RemoteException) {
            service = null
            null
        }
    }

    private suspend fun connect(): IShellService? = binding.withLock {
        service?.takeIf { it.asBinder().isBinderAlive } ?: run {
            refresh()
            if (state.value != ShizukuState.Ready) return null
            connected = CompletableDeferred()
            try {
                Shizuku.bindUserService(serviceArgs, connection)
            } catch (_: RuntimeException) {
                // Shizuku stopped between the check and the call.
                return null
            }
            withTimeoutOrNull(5.seconds) { connected.await() }
            service
        }
    }

    private val serviceArgs by lazy {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellService::class.java.name))
            .tag("stay5g-shell")
            .processNameSuffix("shell")
            .daemon(false)
            .version(info.longVersionCode.toInt())
    }

    private fun isInstalled() = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    }
}
