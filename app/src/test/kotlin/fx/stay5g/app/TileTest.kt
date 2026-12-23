package fx.stay5g.app

import android.service.quicksettings.Tile
import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class TileTest {
    @Test fun `shows only what the phone confirmed`() {
        assertEquals(Tile.STATE_ACTIVE to R.string.five_g_only, tileFor(HomeState(held = true)))
        assertEquals(Tile.STATE_INACTIVE to R.string.automatic, tileFor(HomeState(held = false)))
        assertEquals(Tile.STATE_INACTIVE to R.string.tile_unknown, tileFor(HomeState(held = null, showCallWarning = true)))
    }

    @Test fun `with the tap helper it shows the last choice, because nothing can read the phone's mode`() {
        assertEquals(Tile.STATE_ACTIVE to R.string.five_g_only, tileFor(HomeState(route = Route.Helper, showCallWarning = true)))
        assertEquals(Tile.STATE_INACTIVE to R.string.automatic, tileFor(HomeState(route = Route.Helper)))
    }

    @Test fun `a check isn't shown as on yet`() =
        assertEquals(Tile.STATE_INACTIVE to R.string.tile_checking, tileFor(HomeState(held = true, checking = true)))
}
