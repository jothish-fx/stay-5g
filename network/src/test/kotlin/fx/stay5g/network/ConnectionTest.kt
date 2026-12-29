package fx.stay5g.network

import android.Manifest.permission.READ_PHONE_STATE
import android.app.Application
import android.os.Looper
import android.telephony.AccessNetworkConstants.TRANSPORT_TYPE_WWAN
import android.telephony.NetworkRegistrationInfo
import android.telephony.CellInfo
import android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE
import android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED
import android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.telephony.TelephonyManager.NETWORK_TYPE_HSPAP
import android.telephony.TelephonyManager.NETWORK_TYPE_LTE
import android.telephony.TelephonyManager.NETWORK_TYPE_NR
import android.telephony.TelephonyManager.NETWORK_TYPE_UNKNOWN
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.NetworkRegistrationInfoTestBuilder
import org.robolectric.shadows.ServiceStateBuilder
import org.robolectric.shadows.ShadowSubscriptionManager
import org.robolectric.shadows.ShadowTelephonyManager

@RunWith(RobolectricTestRunner::class)
class ConnectionTest {
    private val context: Application = RuntimeEnvironment.getApplication()

    @Test fun `registered on NR is standalone 5G`() =
        assertEquals(Connection.Standalone5g, connectionFrom(true, NETWORK_TYPE_NR, OVERRIDE_NETWORK_TYPE_NONE))

    @Test fun `LTE with a 5G override is 5G with 4G`() {
        assertEquals(Connection.FiveGWith4g, connectionFrom(true, NETWORK_TYPE_LTE, OVERRIDE_NETWORK_TYPE_NR_NSA))
        assertEquals(Connection.FiveGWith4g, connectionFrom(true, NETWORK_TYPE_LTE, OVERRIDE_NETWORK_TYPE_NR_ADVANCED))
    }

    @Test fun `plain LTE is 4G and anything earlier is older`() {
        assertEquals(Connection.FourG, connectionFrom(true, NETWORK_TYPE_LTE, OVERRIDE_NETWORK_TYPE_NONE))
        assertEquals(Connection.Older, connectionFrom(true, NETWORK_TYPE_HSPAP, OVERRIDE_NETWORK_TYPE_NONE))
    }

    @Test fun `not registered is no service whatever the type says`() {
        assertEquals(Connection.NoService, connectionFrom(false, NETWORK_TYPE_NR, OVERRIDE_NETWORK_TYPE_NONE))
        assertEquals(Connection.NoService, connectionFrom(false, NETWORK_TYPE_LTE, OVERRIDE_NETWORK_TYPE_NR_NSA))
    }

    @Test fun `registered with no type is unknown`() =
        assertEquals(Connection.Unknown, connectionFrom(true, NETWORK_TYPE_UNKNOWN, OVERRIDE_NETWORK_TYPE_NONE))

    @Test fun `without the phone permission nothing is claimed`() = runTest {
        val phone = PhoneConnection(context)
        phone.observe(0).test {
            assertEquals(Connection.Unknown, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(phone.isOnStandalone5g(0))
        assertEquals(emptyList<Sim>(), activeSims(context))
    }

    @Test fun `a signal is weak only when the phone measured one`() {
        assertEquals(listOf(true, true, false), listOf(0, 1, 2).map { isWeak(it, dbm = -112) })
        assertEquals(false, isWeak(0, dbm = CellInfo.UNAVAILABLE))
    }

    /** Android stays silent until it has a signal, such as in airplane mode. The screen waits for the first answer. */
    @Test fun `weak 5G has an answer before Android reports a signal`() = runTest {
        shadowOf(context).grantPermissions(READ_PHONE_STATE)
        val sim = ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder().setId(1).setSimSlotIndex(0).buildSubscriptionInfo()
        shadowOf(context.getSystemService(SubscriptionManager::class.java)).setActiveSubscriptionInfos(sim)
        val phone = context.getSystemService(TelephonyManager::class.java)
        shadowOf(phone).setTelephonyManagerForSubscriptionId(1, phone)
        PhoneConnection(context).weak5g(0).test {
            assertEquals(false, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** The service stays on LTE, so only the display info can move the badge. */
    @Test @Config(sdk = [34]) fun `a display info change moves the badge to 5G and back`() = runTest {
        shadowOf(context).grantPermissions(READ_PHONE_STATE)
        val sim = ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder().setId(1).setSimSlotIndex(0).buildSubscriptionInfo()
        shadowOf(context.getSystemService(SubscriptionManager::class.java)).setActiveSubscriptionInfos(sim)
        val phone = context.getSystemService(TelephonyManager::class.java)
        shadowOf(phone).setTelephonyManagerForSubscriptionId(1, phone)
        val lte = NetworkRegistrationInfoTestBuilder.newBuilder()
            .setTransportType(TRANSPORT_TYPE_WWAN)
            .setDomain(NetworkRegistrationInfo.DOMAIN_PS)
            .setAccessNetworkTechnology(NETWORK_TYPE_LTE)
            .setRegistrationState(1) // REGISTRATION_STATE_HOME, which is hidden
            .build()
        shadowOf(phone).setServiceState(ServiceStateBuilder.newBuilder().setNetworkRegistrationInfoList(listOf(lte)).build())

        fun display(override: Int) {
            shadowOf(phone).setTelephonyDisplayInfo(ShadowTelephonyManager.createTelephonyDisplayInfo(NETWORK_TYPE_LTE, override))
            shadowOf(Looper.getMainLooper()).idle()
        }

        PhoneConnection(context).observe(0).test {
            assertEquals(Connection.FourG, awaitItem())
            display(OVERRIDE_NETWORK_TYPE_NR_NSA)
            assertEquals(Connection.FiveGWith4g, awaitItem())
            display(OVERRIDE_NETWORK_TYPE_NONE)
            assertEquals(Connection.FourG, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
