# Stay 5G

Keeps your phone on 5G, and tells you honestly whether it worked. No root, no ads, no tracking.

**Status: in development.** There is no release yet.

## How it works

- **One tap:** a small helper, which Stay 5G starts on your phone, does the switching. It works without Wi-Fi and without showing another screen, on Android 12 and later. A timer inside the phone switches back by itself unless 5G lasts for a few seconds, within about 30 seconds of switching. Stay 5G reads the phone's real setting each time you open it, so it's right even if you changed it somewhere else.
- **By hand:** Stay 5G opens the phone's own hidden network screen, and you choose "NR only" yourself. A small window shows the steps on top of it. Not every phone has this screen.
- **Safety net, with one-tap:** after 3 minutes without mobile service, Stay 5G switches back to Automatic, even while the app is closed or the phone is locked. Airplane mode doesn't count. It only works while the helper runs, so not between a restart and the next Wi-Fi. Android requires a notification for this. It's silent, only there while you're on 5G only, and you can turn it off without losing the safety net.
- **Calls over 5G (VoNR), with one-tap:** shows whether it's on and turns it on or off, even on phones that hide the setting. It needs a network that supports it, and Android 13 or later.
- **Quick Settings tile, with one-tap:** switches from the notification shade. Otherwise, it opens the app.
- **Compare speed:** run any speed test in your browser, and Stay 5G measures your mobile data and keeps the fastest moment for standalone 5G and for 4G. The app measures only; your browser does the test.

### Setting up one-tap

Open Stay 5G, tap **Set up one-tap**, allow phone access and pick a way:

| Way | Needs | How | After a restart |
| --- | --- | --- | --- |
| **On this phone** | Android 12 or later, and Wi-Fi | Turn on Android's Wireless debugging, open its pairing code and type it into Stay 5G's notification. | Starts again by itself once Wi-Fi connects, without a new code, if Wireless debugging is on. |
| **With a computer** | Android 12 or later, adb and a USB cable | Run the command that Stay 5G shows you. | Run the command again. |

A restart always stops the helper. So does changing the phone's USB mode, for example turning USB tethering on or off, because Android restarts its debugging service then. If you set up on the phone, open Stay 5G while you're on Wi-Fi to start it again. With a computer, run the command again.

Starting the helper on the phone needs Wi-Fi, because Android only offers Wireless debugging there. Using it doesn't.

**Before Android 17**, two more things apply:

- Keep **USB debugging** on in Developer options. Without it, Android stops one-tap when you leave Wi-Fi.
- A restart can switch Wireless debugging off. Then switch it on again; you usually don't need a new code.

Some bank apps don't open while Developer options or USB debugging are on. After setup, **Turn them off** in Stay 5G switches them and Wireless debugging off, but that also stops one-tap.

### Privacy

No ads, no accounts, no tracking. Nothing the app reads leaves your phone, unless you share a report of what works on it yourself.

- **Internet permission:** Android requires it even for a connection that stays inside the phone. Stay 5G uses it only to set up one-tap on the phone and to start it again after a restart, by talking to the phone's own debugging service. Android grants it at install without asking. All connections are made in one function, [`connectToThisPhone`](network/src/main/kotlin/fx/stay5g/network/adb/AdbKey.kt), and a test fails if any other code opens one.
- **Helper:** it runs with the same rights as a computer connected over adb, which is more than switching networks takes. Stay 5G uses it only for the phone's network settings and, when you tap **Turn them off**, to turn off Developer options and debugging.
- **Setup key:** when you set up on the phone, Stay 5G keeps the key that pairing makes, so it can start the helper again without a new code. The key stays in Android's keystore and can't be copied off the phone. The phone lists it as "Stay-5G" under **Wireless debugging > Paired devices**. To take the access away, remove it there and restart the phone.
- **Computers you allowed before:** Android would drop the setup key a week after pairing, so setting up on the phone also switches on **Disable adb authorization timeout** in Developer options. Computers you already allowed to debug this phone then stay allowed too. You can switch it off again there, but then you need a new code when the key runs out.

### Know this first

On 5G only, calls may not work, including emergency calls. It needs a carrier with standalone 5G.

## Build

You need JDK 21 and Android SDK 37.1. Gradle itself runs on JDK 25, and downloads it if you don't have it.

    ./gradlew :app:assembleDebug testDebugUnitTest verifyRoborazziDebug

## Licence

GNU General Public License v3. See [LICENSE](LICENSE).

The helper adapts a technique from [Shizuku](https://github.com/RikkaApps/Shizuku) by RikkaW (Apache License 2.0). See [NOTICE](NOTICE).
