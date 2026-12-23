package fx.stay5g.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import fx.stay5g.app.home.HomeAction
import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Route
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Switches from the notification shade. It goes through the Home ViewModel, like the app does. */
class StayTileService : TileService() {
    private val scope = MainScope()
    private var showing: Job? = null
    private val home get() = (application as StayApplication).home

    override fun onStartListening() {
        home.onAction(HomeAction.Returned)
        showing?.cancel()
        showing = scope.launch { home.state.collect(::show) }
    }

    override fun onStopListening() {
        showing?.cancel()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() = unlockAndRun {
        if (home.state.value.route == Route.Helper) {
            home.toggleWhenShown()
            openApp()
        } else {
            scope.launch { if (home.toggle()) openApp() }
        }
    }

    private fun show(state: HomeState) {
        val tile = qsTile ?: return
        val (tileState, words) = tileFor(state)
        tile.state = tileState
        tile.subtitle = getString(words)
        // With two SIMs, a tap must not leave you guessing which one it changes.
        val sim = state.sims.find { it.slot == state.slot }?.name.takeIf { state.sims.size > 1 }
        tile.label = if (sim.isNullOrBlank()) getString(R.string.app_name) else sim
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated") // Its replacement needs Android 14.
    private fun openApp() {
        val intent = openHome()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}

/** Brings an open app forward and tells it, so that it goes to Home. */
fun Context.openHome(): Intent = Intent(this, MainActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** The tile's state and words. Without the tap helper, it looks on only when the phone said so itself. */
internal fun tileFor(state: HomeState): Pair<Int, Int> = when {
    state.checking -> Tile.STATE_INACTIVE to R.string.tile_checking
    state.isOn == true -> Tile.STATE_ACTIVE to R.string.five_g_only
    state.isOn == false -> Tile.STATE_INACTIVE to R.string.automatic
    else -> Tile.STATE_INACTIVE to R.string.tile_unknown
}

/** Before Android 13, people can only add it from the notification shade's own editor. */
val canOfferTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Android asks the person itself, and says so when the tile is already there. */
fun Context.offerTile() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(this, StayTileService::class.java),
        getString(R.string.app_name),
        Icon.createWithResource(this, R.drawable.ic_tile),
        mainExecutor,
    ) {}
}
