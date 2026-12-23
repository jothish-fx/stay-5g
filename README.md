# Stay 5G

Keeps your phone on 5G, and tells you honestly whether it worked. No root, no ads, no tracking.

**Status: in development.** There is no release yet.

## How it works

- **One tap, with the tap helper:** Stay 5G opens the phone's own network screen and makes the choices for you, with no Wi-Fi, computer or other app. The phone has to be unlocked, and the network screen shows for a few seconds. If 5G doesn't appear within about 25 seconds, it opens that screen again and switches back.
- **One tap in the background, with [Shizuku](https://github.com/RikkaApps/Shizuku):** switches on Android 12 and later without showing the network screen. Shizuku takes longer to set up and needs Wi-Fi to start, again after each restart. A timer inside the phone switches back by itself unless 5G lasts for a few seconds, within about 30 seconds of switching. When Shizuku isn't running, the tap helper takes over.
- **By hand:** Stay 5G opens the network screen, and you choose "NR only" yourself.
- **Safety net, with either one:** after 3 minutes without mobile service, Stay 5G switches back to Automatic, even while the app is closed. Airplane mode doesn't count. With Shizuku this also works while the phone is locked, but only as long as Shizuku is running, so set up the tap helper too. The tap helper has to wait until you unlock it, and then opens the network screen for a few seconds. Android requires a notification for this. It's silent, only there while you're on 5G only, and you can turn it off without losing the safety net.
- **Calls over 5G (VoNR), with Shizuku:** shows whether it's on and turns it on or off, even on phones that hide the setting. It needs a network that supports it, and Android 13 or later.
- **Quick Settings tile, with either one:** switches from the notification shade. Otherwise, it opens the app.
- **Compare speed:** run any speed test in your browser, and Stay 5G measures your mobile data and keeps the fastest moment for standalone 5G and for 4G. The app itself has no internet access.

### Setting up one-tap

1. Open Stay 5G, tap **Set up one-tap** and allow phone access.
2. Tap **Open the switch**, then **Stay 5G tap helper**, and turn on the top switch. On Samsung phones, tap **Installed apps** first. Stay 5G comes back by itself when it's on.

Leave the shortcut on that page off. It's a separate switch that puts Android's floating icon on your screen. If you turn it on by accident, **One-tap setup** says so and helps you remove it.

If Android calls the switch a restricted setting, which can happen when the app didn't come from a store, open **App info**, tap the three dots and choose **Allow restricted settings**. Then try again.

The tap helper is an accessibility service. It looks only at the phone's network screen, which also shows your number and IMEI. Stay 5G doesn't save or send them. Some bank apps may not open while an accessibility service is on.

To keep it off except during a switch, Stay 5G needs `WRITE_SECURE_SETTINGS`, a permission to change protected settings. It uses it for nothing else. **One-tap setup** can get it through Shizuku, once, or use a computer:

    adb shell pm grant fx.stay5g android.permission.WRITE_SECURE_SETTINGS

To take it back, use `pm revoke` in the same way, or uninstall the app.

### Know this first

On 5G only, calls may not work, including emergency calls. It needs a carrier with standalone 5G.

## Build

You need JDK 21 and Android SDK 37.1.

    ./gradlew :app:assembleDebug testDebugUnitTest verifyRoborazziDebug

## Licence

GNU General Public License v3. See [LICENSE](LICENSE).
