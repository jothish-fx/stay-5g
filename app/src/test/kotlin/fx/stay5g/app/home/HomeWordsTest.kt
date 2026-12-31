package fx.stay5g.app.home

import fx.stay5g.app.R
import fx.stay5g.designsystem.ShapeState
import fx.stay5g.network.Connection
import fx.stay5g.network.Sim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWordsTest {
    private val on = HomeState(Connection.Standalone5g, Route.OneTap, held = true, showCallWarning = true)

    @Test fun `only 5G looks like 5G`() {
        assertEquals(ShapeState.Pentagon, statusOf(on).shape)
        assertEquals(ShapeState.With4g, statusOf(on.copy(Connection.FiveGWith4g)).shape)
        listOf(Connection.FourG, Connection.Older, Connection.Unknown).forEach { assertEquals(ShapeState.Plain, statusOf(HomeState(it)).shape) }
        assertEquals(ShapeState.Hollow, statusOf(HomeState(Connection.NoService)).shape)
    }

    @Test fun `a check doesn't say 5G yet, whatever the phone is on`() = Connection.entries.forEach {
        val status = statusOf(on.copy(it, checking = true, weak5g = true, needsPhonePermission = true))
        assertEquals(ShapeState.Checking, status.shape)
        assertNull(status.label)
        assertEquals(R.string.checking_more, status.more)
    }

    @Test fun `every state has something in the shape, a title and a line under it`() = Connection.entries.forEach {
        val status = statusOf(HomeState(it))
        assertTrue("$it", (status.label != null) != (status.icon != null))
        assertTrue("$it", status.more != 0)
    }

    @Test fun `with one-tap it says that it switches back`() {
        assertEquals(R.string.safety_rule, statusOf(on).more)
        assertEquals(R.string.safety_rule, statusOf(on.copy(notice = Notice.Confirmed)).more)
    }

    @Test fun `without one-tap it doesn't promise that`() =
        assertEquals(R.string.safety_none, statusOf(on.copy(route = Route.HiddenScreen, held = null)).more)

    @Test fun `weak 5G without one-tap still says that nothing switches back`() =
        assertEquals(R.string.safety_none, statusOf(on.copy(route = Route.HiddenScreen, held = null, weak5g = true)).more)

    @Test fun `on Automatic there is nothing to switch back from`() =
        assertEquals(R.string.standalone_5g_more, statusOf(on.copy(held = false, showCallWarning = false)).more)

    @Test fun `missing phone access comes before what can't be known without it`() =
        assertEquals(R.string.unknown_permission, statusOf(HomeState(needsPhonePermission = true, showCallWarning = true)).more)

    @Test fun `4G on 5G only isn't called a success`() = listOf(Connection.FourG, Connection.FiveGWith4g).forEach {
        assertEquals(R.string.not_in_effect, statusOf(on.copy(it)).more)
        assertEquals(R.string.not_in_effect, statusOf(on.copy(it, notice = Notice.Confirmed)).more)
        // It can be about leaving 5G only.
        assertEquals(statusOf(HomeState(it)).more, statusOf(on.copy(it, notice = Notice.Retrying)).more)
    }

    @Test fun `no signal on 5G only points to the way back`() {
        listOf(null, Notice.Confirmed).forEach { assertEquals(R.string.no_signal_on_5g_only, statusOf(on.copy(Connection.NoService, notice = it)).more) }
        assertEquals(R.string.no_service_more, statusOf(HomeState(Connection.NoService, Route.OneTap, held = false)).more)
    }

    @Test fun `weak 5G is only mentioned on standalone 5G`() {
        assertEquals(R.string.weak_5g, statusOf(on.copy(weak5g = true)).more)
        assertEquals(R.string.five_g_with_4g_more, statusOf(HomeState(Connection.FiveGWith4g, weak5g = true)).more)
    }

    @Test fun `success is no message`() = assertNull(messageOf(on.copy(notice = Notice.Confirmed)))

    @Test fun `one message at a time, the result first`() {
        val state = HomeState(route = Route.HiddenScreen, notice = Notice.InCall, blocked5g = true, oneTap = OneTap.NoWifi)
        assertEquals(Message.Result(Notice.InCall), messageOf(state))
        assertEquals(Message.Blocked5g, messageOf(state.copy(notice = null)))
        assertEquals(Message.NeedsOneTap(OneTap.NoWifi), messageOf(state.copy(notice = null, blocked5g = false)))
    }

    @Test fun `one-tap says nothing when it works, when it can't, and during a check`() {
        assertNull(messageOf(HomeState(route = Route.OneTap)))
        assertNull(messageOf(HomeState(canSetUpOneTap = false)))
        assertNull(messageOf(HomeState(route = Route.OneTap, checking = true, blocked5g = true)))
    }

    @Test fun `the risk is said before switching, and the warning after`() {
        assertEquals(listOf(CallLine.Risk), callLinesOf(HomeState(route = Route.OneTap, held = false)))
        assertEquals(listOf(CallLine.Warning), callLinesOf(on))
        assertEquals(listOf(CallLine.WarningOff), callLinesOf(on.copy(callsOver5g = false)))
    }

    @Test fun `the other SIM has a warning of its own`() {
        val airtel = Sim(1, "Airtel")
        assertEquals(listOf(CallLine.WarningOff, CallLine.OtherSim), callLinesOf(on.copy(callsOver5g = false, alsoOn = airtel)))
        assertEquals(listOf(CallLine.OtherSim), callLinesOf(HomeState(alsoOn = airtel)))
    }
}
