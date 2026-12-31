package fx.stay5g.network.selfhost

import android.os.IBinder

internal const val NOT_INSTALLED = -1

/**
 * Tells the server when its app is gone, since nothing else would: Android leaves a shell process alone.
 *
 * It goes by the app's [uid], which an update keeps and a new install never gets again before a restart, and that ends the
 * server anyway. [uid] is null when the phone doesn't say, and then nothing is ever gone.
 */
internal class AppWatch(private val uid: () -> Int?) {
    private val first = uid()
    private var missing = 0

    fun isGone(): Boolean {
        val now = uid()
        missing = if (now == NOT_INSTALLED) missing + 1 else 0
        return when {
            first == null || first == NOT_INSTALLED || now == null || now == first -> false
            // One look could fall in the middle of an update.
            now == NOT_INSTALLED -> missing >= 2
            else -> true
        }
    }
}

/** Asks the package manager. Its parameters changed with Android 13. */
internal fun uidOf(pkg: String): Int? = try {
    val service = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "package") as IBinder
    val packages = Class.forName("android.content.pm.IPackageManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, service)!!
    val ask = packages.javaClass.methods.first { it.name == "getPackageUid" && it.parameterTypes.size == 3 }
    val noFlags: Any = if (ask.parameterTypes[1] == Long::class.javaPrimitiveType) 0L else 0
    ask.invoke(packages, pkg, noFlags, 0) as Int
} catch (_: Exception) {
    null
}
