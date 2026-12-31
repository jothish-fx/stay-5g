<div align="center">

<img src="docs/icon.svg" width="96" alt="">

# Stay 5G

### Your phone keeps dropping to 4G. Make it stay.

One tap locks your Android phone to 5G, checks that it really worked,<br>and brings 4G back by itself if the signal goes.

**No root. No ads. No accounts. No tracking.**

[Get it](#get-it) · [Set up one-tap](#set-up-one-tap) · [Does it work on my phone?](#does-it-work-on-my-phone) · [Privacy](PRIVACY.md)

<img src="app/src/test/screenshots/dark/automatic.png" width="220" alt="Home screen on Automatic: the phone is on 5G with 4G">&nbsp;&nbsp;
<img src="app/src/test/screenshots/dark/confirmed.png" width="220" alt="Home screen on 5G only, in green: the phone is on 5G without 4G, and a warning about calls sits above the switch">&nbsp;&nbsp;
<img src="app/src/test/screenshots/dark/speed.png" width="220" alt="Speed comparison between 5G without 4G and with 4G">

</div>

## Why

You pay for 5G and there's 5G where you are, but your phone still slips back to 4G. Many phones have no visible setting to stop that.

Android can do it, but it hides the switch. Stay 5G gives you that switch, and it does three things a hidden menu doesn't:

- **It tells you the truth.** It waits until 5G has lasted a few seconds before it says it worked, and it shows your phone's real setting even if something else changed it.
- **It has your back.** With one-tap, if you have no service for 3 minutes, it lets 4G in again, even with the screen off.
- **It works away from Wi-Fi.** Once one-tap is set up, switching needs no Wi-Fi, no computer and no other app.

> [!WARNING]
> **On 5G only, calls may not work, including emergency calls.** If you might need to call for help, switch back to Automatic first. Read [Know this first](#know-this-first).

## Get it

**[Download the latest version](https://github.com/jothish-fx/stay-5g/releases/latest)**, open the `.apk` file on your phone and allow the install when Android asks.

This is an early version, tested on a few phones only. There are no automatic updates yet: use **Watch > Custom > Releases** at the top of this page to hear about new ones. You can also [build it yourself](#build).

<details>
<summary>Check that a download is really ours</summary>

Every release is signed with the same key. `apksigner verify --print-certs stay-5g-*.apk` should show this SHA-256 certificate digest:

    6b609f1748f697b0dc637c2a4d0072453a6068129cdf177e9543b7fa0e0ac283

</details>

You need Android 10 or later, and a carrier with standalone 5G (5G that doesn't lean on 4G). One-tap needs Android 12 or later.

## What it does

- **One tap:** a small helper, which Stay 5G starts on your phone, does the switching. It works without Wi-Fi and without showing another screen, on Android 12 and later. A timer inside the phone switches back by itself unless 5G lasts for a few seconds, within about 30 seconds of switching. Stay 5G reads the phone's real setting each time you open it, so it's right even if you changed it somewhere else.
- **By hand:** Stay 5G opens the phone's own hidden network screen, and you choose "NR only" yourself. A small window shows the steps on top of it. Not every phone has this screen.
- **Safety net, with one-tap:** after 3 minutes without mobile service, Stay 5G switches back to Automatic, even while the app is closed or the phone is locked. Airplane mode doesn't count. It only works while the helper runs, so not between a restart and the next Wi-Fi. Android requires a notification for this. It's silent, only there while you're on 5G only, and you can turn it off without losing the safety net.
- **Calls over 5G (VoNR), with one-tap:** shows whether it's on and turns it on or off, even on phones that hide the setting. It needs a network that supports it, and Android 13 or later.
- **Quick Settings tile, with one-tap:** switches from the notification shade. Otherwise, it opens the app.
- **Compare speed:** run any speed test in your browser, and Stay 5G measures your mobile data and keeps the fastest moment for standalone 5G and for 4G. The app measures only; your browser does the test.

## Set up one-tap

Open Stay 5G, tap **Set up one-tap**, and follow the steps. There are two ways:

| Way | Needs | How | After a restart |
| --- | --- | --- | --- |
| **On this phone** | Android 12 or later, and Wi-Fi | Turn on Android's Wireless debugging, open its pairing code and type it into Stay 5G's notification. | Starts again by itself once Wi-Fi connects, without a new code, if Wireless debugging is on. |
| **With a computer** | Android 12 or later, adb and a USB cable | Run the command that Stay 5G shows you. | Run the command again. |

A restart always stops the helper. So does changing the phone's USB mode, for example turning USB tethering on or off, because Android restarts its debugging service then. If you set up on the phone, open Stay 5G while you're on Wi-Fi to start it again. With a computer, run the command again.

Starting the helper on the phone needs Wi-Fi, because Android only offers Wireless debugging there. Using it doesn't.

**Before Android 17**, two more things apply:

- Keep **USB debugging** on in Developer options. Without it, Android stops one-tap when you leave Wi-Fi.
- A restart can switch Wireless debugging off. Then switch it on again; you usually don't need a new code.

Some bank apps don't open while Developer options or USB debugging are on. After setup, **Turn off Developer options** in Stay 5G switches them and Wireless debugging off, but that also stops one-tap.

## Does it work on my phone?

| Phone | Android | One-tap |
| --- | --- | --- |
| Galaxy S24 Ultra | 17 (One UI 9) | Works, on a real 5G network, without Wi-Fi and after a restart |
| Pixel 8a | 17 | Setup and restart work. Tested without a SIM, so not on a real network |

It was also tested on Android 15 and 17 emulators. Anything else is untested, so it may or may not work.

**[Tell us about your phone](https://github.com/jothish-fx/stay-5g/issues/new?template=report-your-phone.yml).** It takes a minute, and it's the most useful thing you can do for the next person. The app writes most of the report for you, under **Settings > Report your phone**.

## Privacy

Nothing the app reads leaves your phone, unless you share a phone report yourself. The full [privacy policy](PRIVACY.md) is short. The parts people ask about most:

- **Internet permission:** Android requires it even for a connection that stays inside the phone. Stay 5G uses it only to set up one-tap on the phone and to start it again after a restart, by talking to the phone's own debugging service. Android grants it at install without asking. All connections are made in one function, [`connectToThisPhone`](network/src/main/kotlin/fx/stay5g/network/adb/AdbKey.kt), and a test fails if any other code opens one.
- **Helper:** it runs with the same rights as a computer connected over adb, which is more than switching networks takes. Stay 5G uses it only for the phone's network settings and, when you tap **Turn off Developer options**, to turn off Developer options and debugging.
- **Setup key:** when you set up on the phone, Stay 5G keeps the key that pairing makes, so it can start the helper again without a new code. The key stays in Android's keystore and can't be copied off the phone. The phone lists it as "Stay-5G" under **Wireless debugging > Paired devices**. To take the access away, remove it there and restart the phone.
- **Computers you allowed before:** Android would drop the setup key a week after pairing, so setting up on the phone also switches on **Disable adb authorization timeout** in Developer options. Computers you already allowed to debug this phone then stay allowed too. You can switch it off again there, but then you need a new code when the key runs out.

## Know this first

- **Calls:** on 5G only, calls may not work, including emergency calls. That depends on your carrier and your phone.
- **Service:** if you lose 5G, you have no mobile service until 4G is allowed again. With one-tap that happens by itself after about 3 minutes. If you switched by hand, you have to do it yourself.
- **Coverage:** you need a carrier with standalone 5G. Some carriers and phones don't allow 5G only at all.
- **Your responsibility:** the app changes a setting your phone's maker or carrier may have hidden on purpose. Check that your carrier allows it. It comes with [no warranty](LICENSE).

## Build

You need JDK 21 and Android SDK 37.1. Gradle itself runs on JDK 25, and downloads it if you don't have it.

    git clone https://github.com/jothish-fx/stay-5g.git
    cd stay-5g
    ./gradlew :app:assembleDebug
    adb install app/build/outputs/apk/debug/app-debug.apk

To run the tests:

    ./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug

## Help out

Phone reports, bug reports, translations and code are all welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md). Found a security problem? Please [report it privately](SECURITY.md).

## Licence

Stay 5G is free software under the [GNU General Public License v3](LICENSE). You can use, share and change it. If you share a changed version, share its source under the same licence.

The helper adapts code from [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache License 2.0) and [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) (MIT License), both by RikkaW. See [NOTICE](NOTICE).

Stay 5G is an independent project. It isn't made, endorsed or supported by Google, Samsung, RikkaW or any carrier. Android and Pixel are trademarks of Google LLC, and Galaxy is a trademark of Samsung Electronics Co., Ltd.
