package fx.stay5g.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkTypesTest {
    // Printed by both the emulator and a Galaxy S24 Ultra: everything except iDEN and IWLAN.
    private val wide = "GPRS|EDGE|UMTS|CDMA|CDMA - EvDo rev. 0|CDMA - EvDo rev. A|CDMA - 1xRTT|HSDPA|HSUPA|HSPA|" +
        "CDMA - EvDo rev. B|LTE|CDMA - eHRPD|HSPA+|GSM|TD_SCDMA|LTE_CA|NR"

    @Test fun `real phone output becomes the exact number to restore`() {
        assertEquals("11011111101111111111", NetworkTypes.parse("$wide\n")!!.toBinary())
        assertEquals("11011111101111111111", NetworkTypes.Everything.toBinary())
    }

    @Test fun `only NR on its own is 5G only`() {
        assertEquals("10000000000000000000", NetworkTypes.FiveGOnly.toBinary())
        assertTrue(NetworkTypes.parse("NR")!!.isFiveGOnly)
        assertFalse(NetworkTypes.parse("LTE|NR")!!.isFiveGOnly)
        assertFalse(NetworkTypes.parse("LTE")!!.isFiveGOnly)
    }

    @Test fun `anything not fully understood is null`() {
        listOf("", "\n", "UNKNOWN", "LTE|6G", "LTE|UNKNOWN(21)", "LTE||NR", "error: no service").forEach {
            assertNull(it, NetworkTypes.parse(it))
        }
    }

    @Test fun `all twenty names is how Android prints a failed read`() {
        val all = wide.replace("HSPA|CDMA - EvDo rev. B", "HSPA|iDEN|CDMA - EvDo rev. B").replace("|LTE_CA", "|IWLAN|LTE_CA")
        assertEquals(20, all.split("|").size)
        assertNull(NetworkTypes.parse(all))
    }

    /** The two numbers are a Pixel 7's battery rule with battery saver on and off. */
    @Test fun `adding 5G to a battery rule keeps the rest of it`() {
        val saving = NetworkTypes(130_047)
        assertFalse(saving.allows5g)
        assertEquals(NetworkTypes(654_335), saving.with5g())
        assertTrue(saving.with5g().allows5g)
    }
}
