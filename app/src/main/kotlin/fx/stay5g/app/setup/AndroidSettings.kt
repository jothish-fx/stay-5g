package fx.stay5g.app.setup

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS
import android.provider.Settings
import android.service.quicksettings.TileService

private const val SETTINGS = "com.android.settings"

/**
 * Opens the page with the pairing code, or else the developer options it is in.
 *
 * Android has no public way there. But holding its Quick Settings tile leads there, and this does the same. The tile's
 * name differs between versions, so it is looked up.
 */
internal fun Context.openWirelessDebugging() {
    val tile = packageManager.queryIntentServices(Intent(TileService.ACTION_QS_TILE).setPackage(SETTINGS), MATCH_DISABLED_COMPONENTS)
        .map { it.serviceInfo.name }
        .find { "WirelessDebugging" in it }
    val page = Intent(TileService.ACTION_QS_TILE_PREFERENCES)
        .setPackage(SETTINGS)
        .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(SETTINGS, tile.orEmpty()))
    if (tile == null || !open(page)) openDeveloperOptions()
}

internal fun Context.openDeveloperOptions() = open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))

internal fun Context.openWifi() = open(Intent(Settings.ACTION_WIFI_SETTINGS))

/** Where the build number is, which turns on the developer options. */
internal fun Context.openAboutPhone() = open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))

/** Some versions of Android answer no even when they are on. */
internal fun Context.seesDeveloperOptions() = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0

internal fun Context.seesUsbDebugging() = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) != 0

/** On a page of its own, whatever was open in the settings before. False when this phone has no such page. */
private fun Context.open(page: Intent) = try {
    startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
