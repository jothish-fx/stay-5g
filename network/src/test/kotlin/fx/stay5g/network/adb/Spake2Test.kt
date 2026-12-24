package fx.stay5g.network.adb

import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class Spake2Test {
    /** Made with github.com/MuntashirAkon/spake2-java, so that this code doesn't only agree with itself. */
    @Test
    fun agreesWithAnotherImplementation() {
        val spake = Spake2(PASSWORD.hex(), BigInteger(1, SECRET.hex().reversedArray()))

        assertEquals(MESSAGE, spake.message.toHexString())
        assertEquals(KEY, spake.key(THEIR_MESSAGE.hex())?.toHexString())
    }

    @Test
    fun neverSendsTheSameMessageTwice() {
        assertFalse(Spake2(PASSWORD.hex()).message.contentEquals(Spake2(PASSWORD.hex()).message))
    }

    @Test
    fun anotherPasswordGivesAnotherKey() {
        val secret = BigInteger(1, SECRET.hex().reversedArray())

        val wrong = Spake2("other".toByteArray(), secret).key(THEIR_MESSAGE.hex())

        assertFalse(KEY.hex().contentEquals(wrong))
    }

    @Test
    fun refusesWhatIsNotAPoint() {
        val spake = Spake2(PASSWORD.hex())

        assertNull(spake.key(ByteArray(0)))
        assertNull(spake.key(ByteArray(31)))
        assertNull(spake.key(ByteArray(33)))
        assertNull("not on the curve", spake.key(ByteArray(32).also { it[0] = 2 }))
        assertNull("larger than the field", spake.key(ByteArray(32) { -1 }))
    }

    private fun String.hex() = hexToByteArray()

    private companion object {
        const val PASSWORD =
            "99170fbb183477a35a94c9bf390b770209d32a595d4a987d41f4b3e592471abe05194bb55dcab3910016175aa147e1f3e98ee81edf7fae40bfe793d9fced52b202e34d15e5c4"
        const val SECRET = "00a4f095aac09fd3e25e7a86928e0cc97f6d3991642559bb6dcb422b810dd10f"
        const val MESSAGE = "5b6dc990177f7fca52b71b13caea7412564ca43424bdc057966b7212f74c2580"
        const val THEIR_MESSAGE = "cf92b905ca43324e38a204087ed4499fe66c9f68d3b6592b1078fc70c9431134"
        const val KEY =
            "3041151f779406d33946f82d44cd1cf9cd31205bf9fd8dc265f50e400961b06ad21dd974ee057744a3e033c314cc96ff5922b53ea0540f92c10fc54f75adde48"
    }
}
