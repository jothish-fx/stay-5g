# Contributing

Thanks for helping. You don't need to write code to be useful here.

## Report your phone

This helps the most. Use the [Report your phone](https://github.com/jothish-fx/stay-5g/issues/new?template=report-your-phone.yml) form and say what worked. The app writes most of it for you, under **Settings > Report your phone**.

**Never include phone numbers, SIM numbers, cell IDs or pairing codes** in a report, a screenshot or a log.

## Report a bug

Use the [Bug](https://github.com/jothish-fx/stay-5g/issues/new?template=bug.yml) form. Security problems go in a [private report](SECURITY.md) instead.

## Send code

1. For anything large, open an issue first, so nobody does work that won't fit.
2. Set up as described under [Build](README.md#build).
3. Make one change per pull request. Every change to switching needs a test in `network`.
4. Run this before you send it:

       ./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug

5. If you changed how a screen looks, record the pictures again with `./gradlew :app:recordRoborazziDebug` and look at them.

| Module | What's in it |
| --- | --- |
| `app` | Screens, the tile, the notification and the setup |
| `network` | Switching, reading the connection, and the one-tap helper |
| `designsystem` | Theme and shared components |

Things that won't be merged: ads, analytics, anything that connects outside the phone, a need for root, or an accessibility service.

Try changes to switching on a phone you can do without for a moment, and never during a call.

## Licence

Contributions are under the [GNU General Public License v3](LICENSE), like the rest of the project. Only send work that is yours to give. If you adapt someone else's code, say where it's from, check that its licence fits, and add it to [NOTICE](NOTICE).

Everyone follows the [code of conduct](CODE_OF_CONDUCT.md).
