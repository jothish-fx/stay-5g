package fx.stay5g.network

import android.Manifest.permission.READ_PHONE_STATE
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager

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
