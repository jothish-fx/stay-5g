package fx.stay5g.app.settings

import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Route
import fx.stay5g.network.Connection
import fx.stay5g.network.Sim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneReportTest {
    @Test fun `says what the form asks for`() = assertEquals(
        """
        Phone: samsung SM-S938B
        Android: 17, One UI 9.0
        Stay 5G: 0.1.0
        Carrier and country: 
        What worked (one tap, hidden screen, both, neither): 
        One tap ready: with the self-hosted server
        Connection: Standalone5g
        5G only: on
        Calls over 5G: unknown
        """.trimIndent(),
        phoneReport(
            HomeState(Connection.Standalone5g, Route.OneTap, held = true),
            maker = "samsung", model = "SM-S938B", android = "17", oneUi = "9.0", app = "0.1.0",
        ),
    )

    @Test fun `never names the SIMs, because people put anything in there`() {
        val state = HomeState(sims = listOf(Sim(0, "555 0100")))
        assertFalse("555" in phoneReport(state, "Google", "Pixel 7", "17", null, "0.1.0"))
    }

    @Test fun `reads the One UI version from Samsung's number`() {
        assertEquals("6.1", oneUi(150_100))
        assertEquals("8.5", oneUi(170_500))
        assertEquals("9.0", oneUi(180_000))
        assertNull(oneUi(null))
        assertNull(oneUi(80_100))
    }
}
