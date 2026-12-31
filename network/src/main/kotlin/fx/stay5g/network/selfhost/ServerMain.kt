package fx.stay5g.network.selfhost

import android.content.AttributionSource
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.util.Log
import fx.stay5g.network.ShellService
import kotlin.system.exitProcess

/**
 * Runs as the phone's shell user, started once from a self-paired adb shell and left behind:
 *
 *   CLASSPATH=<this apk> app_process /system/bin --nice-name=<pkg>:server \
 *       fx.stay5g.network.selfhost.ServerMain --authority=<pkg>.server --package=<pkg>
 *
 * It holds a [ShellService] binder and hands it to the app's [ServerReceiver] through the app's own content provider —
 * the same route Shizuku uses, which sidesteps the SELinux rules that forbid an app talking to a shell-domain process
 * over a raw socket. It then waits, so the privileged binder outlives the shell that launched it. It ends with a restart, or
 * when its app is uninstalled.
 *
 * The handoff reflection is adapted from Shizuku's ServiceStarter (Apache 2.0, © RikkaW). app_process is not subject to
 * the app hidden-API limits, so the reflection here is free to reach the framework.
 */
object ServerMain {
    private const val TAG = "StaySrv"

    @JvmStatic
    fun main(args: Array<String>) {
        val opts = args.mapNotNull { a -> Regex("--(\\w+)=(.*)").find(a)?.destructured?.let { (k, v) -> k to v } }.toMap()
        val authority = opts["authority"] ?: error("no --authority")
        val pkg = opts["package"] ?: error("no --package")
        Log.i(TAG, "up pid=${Process.myPid()} uid=${Process.myUid()} authority=$authority")

        if (Looper.getMainLooper() == null) Looper.prepareMainLooper()
        val shell = ShellService()
        // Re-push on a loop so the binder reaches each fresh app process without re-pairing. The app ignores a push it
        // already has, so this only lands after a restart. ponytail: a 5 s poll, not a UID observer; the observer needs
        // hidden-API stubs to subclass IUidObserver — add it if the poll's wakeups ever matter.
        val app = AppWatch { uidOf(pkg) }
        Thread {
            var sent = false
            while (true) {
                // Before the push, or an app installed anew would get this server and never ask for a setup of its own.
                if (app.isGone()) {
                    Log.i(TAG, "app uninstalled")
                    exitProcess(0)
                }
                val ok = runCatching { sendBinder(authority, pkg, shell) }.getOrDefault(false)
                if (ok != sent) {
                    Log.i(TAG, if (ok) "binder sent" else "app gone")
                    sent = ok
                }
                Thread.sleep(5000)
            }
        }.start()
        Looper.loop()
    }

    /** Pushes the shell binder into the app's provider. False when the app isn't running to receive it. */
    fun sendBinder(authority: String, pkg: String, shell: IBinder): Boolean {
        val activity = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "activity") as IBinder
        val am = Class.forName("android.app.IActivityManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, activity)!!
        val holder = am.javaClass.getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType, IBinder::class.java, String::class.java)
            .invoke(am, authority, 0, null, authority) ?: return false
        val provider = holder.javaClass.getField("provider").get(holder) ?: return false
        try {
            if (!(provider as IBinder).pingBinder()) return false
        } catch (_: ClassCastException) {
            // IContentProvider is not an IBinder itself; fall through and just try the call.
        }
        val extras = Bundle().apply { putParcelable(BinderCarrier.KEY, BinderCarrier(shell)) }
        return try {
            callProvider(provider, pkg, authority, extras)
            true
        } finally {
            runCatching {
                am.javaClass.getMethod("removeContentProviderExternal", String::class.java, IBinder::class.java).invoke(am, authority, null)
            }
        }
    }

    /** IContentProvider.call has a different shape on each Android version, and several overloads coexist. */
    private fun callProvider(provider: Any, pkg: String, authority: String, extras: Bundle) {
        val calls = provider.javaClass.methods.filter { it.name == "call" }
        when {
            Build.VERSION.SDK_INT >= 31 -> {
                val source = AttributionSource.Builder(Process.myUid()).setPackageName(pkg).build()
                val call = calls.first { it.parameterTypes.firstOrNull() == AttributionSource::class.java }
                call.invoke(provider, source, authority, "sendBinder", null, extras)
            }
            Build.VERSION.SDK_INT >= 30 -> {
                val call = calls.first { it.parameterTypes.size == 6 && it.parameterTypes[0] == String::class.java }
                call.invoke(provider, pkg, null, authority, "sendBinder", null, extras)
            }
            else -> {
                val call = calls.first { it.parameterTypes.size == 5 && it.parameterTypes[0] == String::class.java }
                call.invoke(provider, pkg, authority, "sendBinder", null, extras)
            }
        }
    }
}
