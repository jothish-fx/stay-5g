package fx.stay5g.network.selfhost

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Receives the shell binder the self-hosted [ServerMain] pushes, and keeps the newest one for [SelfHostedShell] to pick
 * up. The server re-pushes whenever the app starts, so this fills again after the app is reopened, with no re-pairing.
 */
class ServerReceiver : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        // Only the phone's own shell may hand us a binder; the provider is exported so the shell-domain server can reach it.
        if (Binder.getCallingUid() != Process.SHELL_UID) return null
        if (method == "sendBinder" && extras != null && received.value?.isBinderAlive != true) {
            extras.classLoader = BinderCarrier::class.java.classLoader
            @Suppress("DEPRECATION")
            val binder = (if (Build.VERSION.SDK_INT >= 33) extras.getParcelable(BinderCarrier.KEY, BinderCarrier::class.java)
            else extras.getParcelable<BinderCarrier>(BinderCarrier.KEY))?.binder
            if (binder != null && binder.isBinderAlive) {
                received.value = binder
            }
        }
        return null
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        /** The newest live shell binder, or null before the server has pushed one. */
        val received = MutableStateFlow<IBinder?>(null)
    }
}
