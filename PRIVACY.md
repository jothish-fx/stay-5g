# Privacy policy

*Stay 5G for Android. Last changed on 31 December 2026.*

**Stay 5G collects nothing. It has no ads, no accounts, no analytics and no servers, so the people who make it never receive any data about you.**

## What the app reads, on your phone only

- Which SIMs are active and what they're connected to, to show whether you're on 5G and to switch the right SIM.
- Your phone's network settings: the allowed network types, the battery saver's 5G rule and calls over 5G.
- Whether a call is in progress, because phones refuse to switch during one. It can't hear calls or see who you call.
- How much mobile data your phone moves while you compare speeds. It sees amounts, not content.

## What it saves, on your phone only

- Which SIM you chose, the network setting to go back to and whether 5G only may still be on.
- Your speed results.
- If you set up one-tap on the phone, a key that lets the app start its helper again. It stays in Android's keystore and can't be copied off the phone.

None of this goes into Android's backups. Uninstalling the app deletes it.

## What can leave your phone

Only what you send yourself:

- **Phone report.** It has your phone's maker and model, the Android and app versions, and the current connection and switch settings. It never has your phone number, SIM names or location. You see the text first and choose where it goes. If you post it on GitHub, it's public.
- **Speed test.** The app opens a speed test website in your browser. That site has its own privacy policy, and Stay 5G sends it nothing.

## Permissions

| Permission | Why |
| --- | --- |
| Phone (`READ_PHONE_STATE`) | To see your SIMs and connection. You're asked first. |
| Internet | To talk to the debugging service **inside your own phone**, for one-tap. The app connects to nothing else, and a [test](network/src/test/kotlin/fx/stay5g/network/adb/OwnShellTest.kt) checks that no other code opens a connection. |
| Network state | To know when Wi-Fi is there, so the helper can start again. |
| Notifications | For the pairing code during setup, and for the notice while you're on 5G only. You're asked first. |
| Run at startup, foreground service, keep awake | To switch back when you lose service, also after a restart or with the screen off. |

## The one-tap helper

One-tap uses a small helper with the same rights as a computer connected over adb. That's more than switching networks takes. Stay 5G uses it only for the network settings above, for the debugging settings you're told about during setup, and to turn debugging off when you ask. It accepts commands from Stay 5G only.

To take that access away, restart your phone after removing "Stay-5G" under **Developer options > Wireless debugging > Paired devices**, or uninstall the app and restart.

## Changes and questions

Changes to this policy show up in this file's history. For questions, [open an issue](https://github.com/jothish-fx/stay-5g/issues). Issues are public, so please leave out anything private.
