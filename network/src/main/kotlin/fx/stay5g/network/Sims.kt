package fx.stay5g.network

import android.Manifest.permission.READ_PHONE_STATE
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** A SIM or eSIM that is switched on. [slot] is what the phone's commands use, starting at 0. */
data class Sim(val slot: Int, val name: String)

/** Empty when there are none, or when phone access was refused. */
fun activeSims(context: Context): List<Sim> =
    subscriptions(context).map { Sim(it.simSlotIndex, it.displayName?.toString().orEmpty().ifBlank { "SIM ${it.simSlotIndex + 1}" }) }.sortedBy { it.slot }

fun canReadPhone(context: Context) =
    context.checkSelfPermission(READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission") // Checked by canReadPhone.
internal fun subscriptions(context: Context): List<SubscriptionInfo> =
    if (!canReadPhone(context)) emptyList()
    else context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty()

internal fun subscriptionId(context: Context, slot: Int): Int? =
    subscriptions(context).find { it.simSlotIndex == slot }?.subscriptionId

/** Once now, and again whenever a SIM comes, goes or changes. */
internal fun simChanges(context: Context): Flow<Unit> = callbackFlow {
    send(Unit)
    val manager = context.getSystemService(SubscriptionManager::class.java)
    val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
        override fun onSubscriptionsChanged() {
            trySend(Unit)
        }
    }
    val listens = canReadPhone(context)
    @Suppress("DEPRECATION") // Its replacement needs Android 11.
    if (listens) manager.addOnSubscriptionsChangedListener(listener)
    awaitClose { if (listens) manager.removeOnSubscriptionsChangedListener(listener) }
}.conflate()

/** The slot that mobile data goes through. The first one when there is no SIM. */
fun dataSlot(): Int {
    // Some phones move data to the other SIM for a while, such as during a call.
    val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) SubscriptionManager.getActiveDataSubscriptionId() else INVALID_SUBSCRIPTION_ID
    val id = if (active != INVALID_SUBSCRIPTION_ID) active else SubscriptionManager.getDefaultDataSubscriptionId()
    return SubscriptionManager.getSlotIndex(id).coerceAtLeast(0)
}
