# Stay 5G

Keeps your phone on 5G, and tells you honestly whether it worked. No root, no ads, no tracking.

**Status: in development.** There is no release yet.

## How it works

- **Hidden network screen:** opens the screen built into Android where you can choose "NR only" yourself.
- **One tap, with the tap helper:** an optional accessibility service that makes those choices for you. It needs no Wi-Fi, computer or other app, and keeps working after a restart. The phone has to be unlocked, and the network screen shows for a few seconds. If 5G doesn't appear within about 25 seconds, it opens that screen again and switches back. It acts only when you switch, and only on the network screen. Some banking apps may refuse to run while any accessibility service is on.
- **One tap, with [Shizuku](https://github.com/RikkaApps/Shizuku):** switches for you on Android 12 and later, without showing the network screen. Shizuku needs Wi-Fi to start, again after each restart. A timer inside the phone switches back by itself unless 5G lasts for a few seconds, within about 30 seconds of switching. After that it stays on 5G only, even if you lose 5G later, until you switch back.
- **Calls over 5G (VoNR), with Shizuku:** shows whether it's on and turns it on or off, even on phones that hide the setting. It needs a network that supports it, and Android 13 or later.
- **Quick Settings tile, with either one:** switches from the notification shade. Otherwise, it opens the app.
- **Compare speed:** run any speed test in your browser, and Stay 5G measures your mobile data and keeps the fastest moment for standalone 5G and for 4G. The app itself has no internet access.

On 5G only, calls may not work, including emergency calls. It needs a carrier with standalone 5G.

## Build

You need JDK 21 and Android SDK 37.1.

    ./gradlew :app:assembleDebug testDebugUnitTest verifyRoborazziDebug

## Licence

GNU General Public License v3. See [LICENSE](LICENSE).
