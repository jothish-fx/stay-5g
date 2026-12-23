package fx.stay5g.app.speed

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class MegabitsTest {
    @Test fun `small speeds get a decimal, large ones don't`() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals(listOf("0", "3.4", "86", "1,240"), listOf(0L, 3_440_000L, 86_200_000L, 1_240_000_000L).map(::megabits))
        } finally {
            Locale.setDefault(before)
        }
    }
}
