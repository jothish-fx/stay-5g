package fx.stay5g.network

import android.annotation.SuppressLint
import android.os.IBinder
import java.io.File
import kotlin.system.exitProcess

/** Shizuku runs this in a separate process, as Android's shell user. */
class ShellService : IShellService.Stub() {
    override fun run(command: String): Array<String> {
        val process = ProcessBuilder("sh", "-c", command).redirectError(File("/dev/null")).start()
        process.outputStream.close()
        val output = process.inputStream.bufferedReader().readText()
        return arrayOf(process.waitFor().toString(), output)
    }

    // Android has no commands for the rest. Its hidden calls work here because Shizuku's processes aren't restricted.
    private val telephony by lazy {
        @SuppressLint("PrivateApi")
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "phone")
        @SuppressLint("PrivateApi")
        val stub = Class.forName("com.android.internal.telephony.ITelephony\$Stub")
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    // Any failure is an answer too. Thrown here, it would end this process.
    override fun batteryRule(subscriptionId: Int): Long = runCatching {
        telephony.javaClass.getMethod("getAllowedNetworkTypesForReason", INT, INT)
            .invoke(telephony, subscriptionId, REASON_POWER) as Long
    }.getOrDefault(-1)

    override fun setBatteryRule(subscriptionId: Int, networkTypes: Long): Boolean = runCatching {
        val set = telephony.javaClass.methods.first { it.name == "setAllowedNetworkTypesForReason" }
        // Android 17 also wants to know who is asking.
        val caller = if (set.parameterCount > 3) arrayOf("com.android.shell") else emptyArray()
        set.invoke(telephony, subscriptionId, REASON_POWER, networkTypes, *caller) as Boolean
    }.getOrDefault(false)

    // Called VoNR in Android, since version 13.
    override fun callsOver5g(subscriptionId: Int): Int = runCatching {
        if (telephony.javaClass.getMethod("isVoNrEnabled", INT).invoke(telephony, subscriptionId) as Boolean) 1 else 0
    }.getOrDefault(-1)

    override fun setCallsOver5g(subscriptionId: Int, on: Boolean): Boolean = runCatching {
        telephony.javaClass.getMethod("setVoNrEnabled", INT, Boolean::class.javaPrimitiveType).invoke(telephony, subscriptionId, on)
    }.isSuccess

    override fun destroy(): Unit = exitProcess(0)

    private companion object {
        /** TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_POWER, which is hidden. */
        const val REASON_POWER = 1
        val INT = Int::class.javaPrimitiveType
    }
}
