package fx.stay5g.network.selfhost

import org.junit.Assert.assertEquals
import org.junit.Test

class AppWatchTest {
    /** What the watch says on each look after the first, which happens when the server starts. */
    private fun looks(vararg uids: Int?): List<Boolean> {
        val next = uids.iterator()
        val watch = AppWatch { next.next() }
        return List(uids.size - 1) { watch.isGone() }
    }

    @Test fun `an update keeps the number, so the server stays`() =
        assertEquals(listOf(false, false, false), looks(10_500, 10_500, 10_500, 10_500))

    @Test fun `an uninstalled app is gone, once a second look agrees`() =
        assertEquals(listOf(false, false, true), looks(10_500, 10_500, NOT_INSTALLED, NOT_INSTALLED))

    @Test fun `a moment of absence is forgotten`() =
        assertEquals(listOf(false, false, false, false), looks(10_500, NOT_INSTALLED, 10_500, NOT_INSTALLED, 10_500))

    /** Or it would take the old server, which hides the setup that the new one needs. */
    @Test fun `an app that was installed anew is another app at once`() =
        assertEquals(listOf(true), looks(10_500, 10_501))

    @Test fun `a phone that doesn't tell never ends the server`() {
        assertEquals(listOf(false, false, false), looks(null, 10_500, NOT_INSTALLED, NOT_INSTALLED))
        assertEquals(listOf(false, false, false), looks(10_500, null, null, null))
        assertEquals(listOf(false, false), looks(NOT_INSTALLED, NOT_INSTALLED, NOT_INSTALLED))
    }
}
