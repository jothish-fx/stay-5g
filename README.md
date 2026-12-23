# Stay 5G

Keeps your phone on 5G, and tells you honestly whether it worked. No root, no ads, no tracking.

**Status: in development.** There is no release yet.

## How it works

- **Hidden network screen:** opens the screen built into Android where you can choose "NR only" yourself.
- **One tap, with [Shizuku](https://github.com/RikkaApps/Shizuku):** switches for you on Android 12 and later. A timer inside the phone switches back by itself unless 5G lasts for a few seconds, within about 30 seconds of switching.
- **Calls over 5G (VoNR), with Shizuku:** shows whether it's on and turns it on or off, even on phones that hide the setting. It needs a network that supports it, and Android 13 or later.

On 5G only, calls may not work, including emergency calls. It needs a carrier with standalone 5G.

## Build

You need JDK 21 and Android SDK 37.1.

    ./gradlew :app:assembleDebug testDebugUnitTest

## Licence

GNU General Public License v3. See [LICENSE](LICENSE).
