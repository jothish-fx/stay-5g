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
- **Compare speed:** run any speed test in your browser, and Stay 5G measures your mobile data and keeps the fastest moment for standalone 5G and for 4G. The app measures only; your browser does the test.

### Setting up one-tap

To switch, Stay 5G turns on its tap helper, an accessibility service, for a few seconds. It taps the right choice on the phone's hidden network screen and turns itself off again. For that it needs `WRITE_SECURE_SETTINGS`, a permission to change protected settings that Android doesn't offer in a pop-up. You give it once, and it survives restarts.

Open Stay 5G, tap **Set up one-tap**, allow phone access and pick a way:

| Way | Needs | How |
| --- | --- | --- |
| **On this phone** | Android 12 or later, Wi-Fi once | Turn on Android's wireless debugging, open its pairing code and type it into Stay 5G's notification. |
| **With Shizuku** | Android 12 or later, the free [Shizuku](https://github.com/RikkaApps/Shizuku) app | Start Shizuku and allow Stay 5G. While it runs, Stay 5G can also switch with the phone locked. |
| **With a computer** | adb and a USB cable | Run the command below. |
| **Without the permission** | Nothing | Turn on the tap helper by hand. It then stays on, and some bank apps won't open. |

    adb shell pm grant fx.stay5g android.permission.WRITE_SECURE_SETTINGS

Stay 5G uses the permission to turn its tap helper on and off and, only when you tap **Turn them off**, to turn off Developer options and debugging after setup. While it gets the permission on the phone or through Shizuku, it also takes its own helper out of Android's accessibility shortcuts, so no floating icon is left. To take the permission back, use `pm revoke` in the same way, or uninstall the app.

If you turn on the helper by hand, leave the shortcut on that page off. It's a separate switch that puts Android's floating icon on your screen. If Android calls the switch a restricted setting, open **App info**, tap the three dots and choose **Allow restricted settings**.

### Privacy

No ads, no accounts, no tracking. Nothing the app reads leaves your phone, unless you share a report of what works on it yourself.

- **Internet permission:** Android requires it even for a connection that stays inside the phone. Stay 5G uses it only for the **On this phone** setup and to start one-tap again after a restart, to talk to the phone's own debugging service. Android grants it at install without asking. All connections are made in one function, [`connectToThisPhone`](network/src/main/kotlin/fx/stay5g/network/adb/AdbKey.kt), and a test fails if any other code opens one.
- **Setup key:** Stay 5G keeps the key that pairing makes, so it can start one-tap again after a restart without a new code. The key stays in Android's keystore and can't be copied off the phone, but it lets the app run shell commands on the phone while wireless debugging is on. The phone lists it as "Stay-5G" under **Wireless debugging > Paired devices**; remove it there anytime to take that access away.
- **Tap helper:** it looks only at the phone's network screen, which also shows your number and IMEI. Stay 5G doesn't save or send them.

### Know this first

On 5G only, calls may not work, including emergency calls. It needs a carrier with standalone 5G.

## Build

You need JDK 21 and Android SDK 37.1.

    ./gradlew :app:assembleDebug testDebugUnitTest verifyRoborazziDebug

## Licence

GNU General Public License v3. See [LICENSE](LICENSE).
