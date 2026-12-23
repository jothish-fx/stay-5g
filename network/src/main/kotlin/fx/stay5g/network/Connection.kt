@file:SuppressLint("InlinedApi") // Older phones never send these numbers.

package fx.stay5g.network

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.os.Build
import android.telephony.NetworkRegistrationInfo
import android.telecom.TelecomManager
import android.telephony.AccessNetworkConstants
import android.telephony.CellInfo
import android.telephony.CellSignalStrengthNr
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE
import android.telephony.TelephonyManager
import android.telephony.TelephonyManager.NETWORK_TYPE_LTE
import android.telephony.TelephonyManager.NETWORK_TYPE_NR
import android.telephony.TelephonyManager.NETWORK_TYPE_UNKNOWN
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

enum class Connection { Standalone5g, FiveGWith4g, FourG, Older, NoService, Unknown }

internal fun connectionFrom(registered: Boolean, dataType: Int, override: Int): Connection = when {
    !registered -> Connection.NoService
    dataType == NETWORK_TYPE_NR -> Connection.Standalone5g
    dataType == NETWORK_TYPE_LTE ->
        if (override in fiveGOverrides) Connection.FiveGWith4g else Connection.FourG
    dataType == NETWORK_TYPE_UNKNOWN -> Connection.Unknown
    else -> Connection.Older
}

/** [level] goes from 0 to 4 and follows the carrier's own limits. It is also 0 when nothing was measured. */
internal fun isWeak(level: Int, dbm: Int) = level <= 1 && dbm != CellInfo.UNAVAILABLE

private val fiveGOverrides = setOf(
    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA,
    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED,
    @Suppress("DEPRECATION") TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA_MMWAVE,
)

/** What a SIM is connected to, over mobile only. Wi-Fi calling doesn't count as service. */
@SuppressLint("MissingPermission") // Every public function checks canReadPhone first.
class PhoneConnection(private val context: Context) {

    /** Null when phone access was refused. */
    fun isOnStandalone5g(slot: Int): Boolean? {
        if (!canReadPhone(context)) return null
        val phone = phone(slot) ?: return false
        return current(phone, OVERRIDE_NETWORK_TYPE_NONE) == Connection.Standalone5g
    }

    /** On any SIM, ringing included. False when phone access was refused. */
    fun isInCall() = canReadPhone(context) && context.getSystemService(TelecomManager::class.java)?.isInManagedCall == true

    /** Follows the SIM too, which can appear late, such as after a restart. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(slot: Int): Flow<Connection> = simChanges(context)
        .map { subscriptionId(context, slot) }
        .distinctUntilChanged()
        .flatMapLatest { observeSim(slot) }
        .distinctUntilChanged()

    private fun observeSim(slot: Int): Flow<Connection> = callbackFlow {
        val phone = phone(slot)
        if (phone == null) {
            send(if (canReadPhone(context)) Connection.NoService else Connection.Unknown)
            awaitClose()
            return@callbackFlow
        }
        var override = OVERRIDE_NETWORK_TYPE_NONE
        send(current(phone, override))
        val stop = listen(phone) { newOverride ->
            newOverride?.let { override = it }
            trySend(current(phone, override))
        }
        awaitClose(stop)
    }.conflate().distinctUntilChanged()

    /** Whether standalone 5G is hanging by a thread. Always false before Android 12. */
    fun weak5g(slot: Int): Flow<Boolean> = callbackFlow {
        val phone = phone(slot)
        if (phone == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            send(false)
            awaitClose()
            return@callbackFlow
        }
        // Android stays silent until it knows a signal, such as in airplane mode, and the screen waits for an answer.
        send(false)
        val callback = SignalCallback { trySend(isWeak(it)) }
        phone.registerTelephonyCallback(context.mainExecutor, callback)
        awaitClose { phone.unregisterTelephonyCallback(callback) }
    }.conflate().distinctUntilChanged()

    private fun isWeak(signal: SignalStrength) =
        signal.getCellSignalStrengths(CellSignalStrengthNr::class.java).any { isWeak(it.level, it.dbm) }

    @SuppressLint("UseRequiresApi") // Not worth a library.
    @TargetApi(Build.VERSION_CODES.S)
    private class SignalCallback(private val changed: (SignalStrength) -> Unit) :
        TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
        override fun onSignalStrengthsChanged(signal: SignalStrength) = changed(signal)
    }

    private fun phone(slot: Int): TelephonyManager? =
        subscriptions(context).find { it.simSlotIndex == slot }?.let {
            context.getSystemService(TelephonyManager::class.java).createForSubscriptionId(it.subscriptionId)
        }

    private fun current(phone: TelephonyManager, override: Int): Connection {
        val state = phone.serviceState ?: return Connection.Unknown
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return connectionFrom(state.state == ServiceState.STATE_IN_SERVICE, phone.dataNetworkType, override)
        }
        val mobileData = state.networkRegistrationInfoList.find {
            it.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WWAN && it.domain and NetworkRegistrationInfo.DOMAIN_PS != 0
        }
        @Suppress("DEPRECATION") // Its replacement needs Android 14.
        return connectionFrom(mobileData?.isRegistered == true, mobileData?.accessNetworkTechnology ?: NETWORK_TYPE_UNKNOWN, override)
    }

    /** Calls [changed] with the new 5G override, or null when only the service changed. */
    private fun listen(phone: TelephonyManager, changed: (override: Int?) -> Unit): () -> Unit =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = Callback(changed)
            phone.registerTelephonyCallback(context.mainExecutor, callback);
            { phone.unregisterTelephonyCallback(callback) }
        } else {
            listenBeforeAndroid12(phone, changed)
        }

    @SuppressLint("UseRequiresApi") // Not worth a library.
    @TargetApi(Build.VERSION_CODES.S)
    private class Callback(private val changed: (Int?) -> Unit) :
        TelephonyCallback(), TelephonyCallback.ServiceStateListener, TelephonyCallback.DisplayInfoListener {
        override fun onServiceStateChanged(state: ServiceState) = changed(null)
        override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) = changed(info.overrideNetworkType)
    }

    @Suppress("DEPRECATION")
    private fun listenBeforeAndroid12(phone: TelephonyManager, changed: (Int?) -> Unit): () -> Unit {
        val listener = object : PhoneStateListener() {
            @Deprecated("Deprecated in Java")
            override fun onServiceStateChanged(state: ServiceState?) = changed(null)

            @SuppressLint("NewApi") // Only called where it exists.
            @Deprecated("Deprecated in Java")
            override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) = changed(info.overrideNetworkType)
        }
        val displayInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) PhoneStateListener.LISTEN_DISPLAY_INFO_CHANGED else 0
        phone.listen(listener, PhoneStateListener.LISTEN_SERVICE_STATE or displayInfo)
        return { phone.listen(listener, PhoneStateListener.LISTEN_NONE) }
    }
}
