# Changelog

## 0.3.1 (31 December 2026)

- Uninstalling Stay 5G now ends its helper too. Before, it ran until the next restart, and an app installed anew picked it up and didn't offer its own setup.
- Half the size: 1.5 MB to download instead of 3 MB.

## 0.3.0 (31 December 2026)

- A new home screen. Its colour shows the connection: the more 5G, the deeper the green, and grey without any.
- The switch and the call warning stay on the screen, also with large text and sideways.
- The risk for calls is shown before you choose 5G only, not just after.
- Without one-tap, the app now says that nothing switches back by itself.
- Setup shows one step at a time, ticks off what is done, and says what pairing changes before you pair.
- Settings replaces the About page, with one-tap, the tile and calls over 5G at the top.
- A new app icon, and shorter, plainer texts and new icons inside.
- Fixed: a setup that failed could leave Android's "Disable adb authorization timeout" on.

## 0.2.0 (31 December 2026)

The first public version.

- One-tap switching with Stay 5G's own helper. It needs no root and no other app, and no Wi-Fi once it runs.
- Setup on the phone itself, or with one command from a computer.
- The helper starts again by itself after a restart, once Wi-Fi connects.
- Shows the phone's real setting, also when something else changed it.
- Switches back to Automatic after 3 minutes without service.
- A Quick Settings tile, calls over 5G, a speed comparison and a phone report.
- Tries once more when a Galaxy phone says no because it's still busy with the last change.
