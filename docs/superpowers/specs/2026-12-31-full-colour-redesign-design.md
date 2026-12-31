# Full-colour redesign: design

Status: waiting for approval. Look B was picked from three mockups on 31 December 2026.

## Why

People open Stay 5G for a few seconds to answer two questions: am I on real 5G, and can I change it? Today the answer is split over a shape, a title and up to three cards, and those cards can push the switch off the screen. Setup starts with an 89-word paragraph.

**Goals**

1. The switch is on screen in every state, at any text size, in any orientation.
2. The call risk is visible before the first switch and for as long as 5G only is on.
3. One look says how much 5G there is.
4. Setup shows one step at a time, and says what it changes before it changes it.
5. Every text is short, names Stay 5G or the phone, and uses one word per idea.

**Not goals:** new switching features, wallpaper colours, a bundled font, translations, a new brand. `network` does not change.

**It would be a failure if** the colour ever claimed 5G that isn't there, a safety or privacy fact got lost while shortening, or the app looked good only at normal text size.

## Approaches

| | What | Trade-off |
|---|---|---|
| A. Clean-up | Today's look with fewer cards | Least work, least gain at a glance |
| **B. Full colour (picked)** | The whole status area takes the state's colour | Clearest from a distance. Needs care in dark theme and with the status bar |
| C. Compact | Small status above a list of settings | Practical, but plain and denser |

## Home

Two parts. The **status area** has the state's colour and scrolls. The **panel** below it is a plain surface with 28 dp top corners, holds the call line and the switch, and never scrolls away.

    portrait                      600 dp or wider
    +------------------+          +-----------+------------------+
    | Stay 5G    o  o  |          |           | Stay 5G    o  o  |
    |   [Jio] [Airtel] |          |  [SIMs]   |                  |
    |      shape       | colour   |  shape    |  one message     |
    |      title       |          |  title    |                  |
    |   one line more  |          |  more     |------------------|
    |   one message    |          |           |  call line       |
    +==================+          |  colour   |  switch          |
    |  call line       | panel    +-----------+------------------+
    |  switch          |
    +------------------+

- The panel takes at most 60% of the height in portrait. If the call line needs more, the call line scrolls inside the panel. The switch does not.
- The shape is 208 dp, at most 40% of the height, and 104 dp above a font scale of 1.3.
- The clock and battery icons turn light on the dark green, and go back when Home closes.

### States

Green means 5G: the more 5G, the deeper the green. Grey means none. Blue means checking. Amber still means only "calls may not work". Colour never stands alone: shape, label and title say the same.

| State | Shape | In the shape | Title |
|---|---|---|---|
| Standalone 5G | pentagon | 5G | 5G without 4G |
| 5G with 4G | cookie | 5G, small "+4G" | 5G with 4G |
| 4G | cookie | 4G | 4G |
| 3G or 2G | cookie | 3G/2G | 3G or 2G |
| Unknown | cookie | ? | Connection not known |
| No service | cookie, outline only | `signal_cellular_off` | No mobile service |
| Checking | diamond, turning | `sync`, upright | Checking 5G only |

Colours, all existing roles:

| State | Light: area / text / shape / label | Dark: area / text / shape / label |
|---|---|---|
| Pentagon | primary / onPrimary / primaryContainer / onPrimaryContainer | primaryContainer / onPrimaryContainer / primary / onPrimary |
| With 4G | primaryContainer / onPrimaryContainer / surface / onPrimaryContainer | surfaceContainerHigh / onSurface / primaryContainer / onPrimaryContainer |
| Checking | tertiaryContainer / onTertiaryContainer / surface / onTertiaryContainer | tertiaryContainer / onTertiaryContainer / tertiary / onTertiary |
| 4G, older, unknown | surfaceContainerHighest / onSurface / surface / onSurface | surfaceContainerHigh / onSurface / surfaceVariant / onSurface |
| No service | surfaceContainerHighest / onSurface / none / onSurfaceVariant | surfaceContainerHigh / onSurface / none / onSurfaceVariant |

The lowest text contrast is 6.5:1. My call: 4G is grey, not mint, so that colour never suggests 5G. The mockups did not show 4G.

### The line under the title

The first that applies:

1. Checking: what happens if it fails.
2. Phone access is missing: why it is needed, with the button.
3. 5G only is meant to be on but the phone is on 4G: it did not start.
4. 5G only and no service: choose Automatic.
5. Weak 5G on standalone.
6. On 5G only with one-tap: Stay 5G switches back after 3 minutes without service.
7. On 5G only without one-tap: Stay 5G cannot switch back by itself now.
8. What the state means.

### One message

The first that applies: the result of the last action, 5G blocked by battery saver, one-tap needs something. "Your phone is on 5G only" is no longer a message, because the colour, title and switch say it. The vibration stays.

A message is one surface with a leading icon, the text and its buttons.

### The call line

- 5G only is off everywhere: a quiet line with a phone icon, saying what 5G only does to calls. No amber.
- 5G only is, or may be, on: the amber warning. With calls over 5G off, it has a "Turn on" button.
- The other SIM may be on 5G only: its own amber warning. Both can show together.

### The switch

- The chosen side gets a check icon, left out above a font scale of 1.3.
- When the phone's mode can't be read, or switching is done by hand, the two sides become two separate buttons with a gap, because nothing is chosen.

## Settings replaces About

A gear replaces the "i". Rows, each with an icon and a one-line status:

1. **One-tap**: its state. Opens setup. Not there where one-tap can't work.
2. **Quick Settings tile**: only on Android 13 or later and when one-tap is ready, because a tile that just opens the app is no use.
3. **Calls over 5G (VoNR)**: the toggle from Home. Only when it can be read.
4. **Report your phone**, **Privacy**, **Open source**: open in place and hold today's full facts and buttons.
5. **Version**.

## Setup

One numbered list. The first step that isn't done is open. Done steps show a check and only their title.

1. Allow phone access
2. Allow notifications
3. Turn on Developer options (keeps the "They are on" button, because some phones answer wrongly)
4. Before Android 17 only: turn on USB debugging
5. Connect to Wi-Fi
6. Pair with this phone

My call: turning on Wireless debugging and pairing are one step, not two as in the mockup. They are on the same Android page, and pairing starts when that page opens. Two steps would send people back and forth.

Step 6 has, in this order: **Before you pair** (the key, the changed setting, its effect on other computers, how to undo both), three short instructions, the button, then **If it does not work**, closed.

Below the list: **Set up with a computer instead**, closed. It opens by itself where pairing can't work. It appears once phone access is allowed.

**If one-tap stops**, closed, has the restart and USB mode facts. One line above it always says that a restart or a USB mode change stops one-tap.

When ready: the success text with the call risk, "Done", "Add tile", then **Turn off Developer options**. Its bank-app reason and its cost, that one-tap stops, stay visible.

The setup notification says in its title how far it is: waiting for the code, pairing, try again, ready, or did not work.

## Icons

Material Symbols Rounded, 24 dp, Apache License 2.0, copied as single vector files without the `android:tint` line. No icon library. Outlined, and filled for the call warning and the chosen SIM.

| Icon | For | Icon | For |
|---|---|---|---|
| `arrow_back` | back | `sync` | checking, one-tap starting |
| `settings` | Settings | `signal_cellular_off` | no service |
| `speed` | Compare speed | `battery_saver` | 5G blocked |
| `sim_card` | SIM | `notifications` | notification step |
| `call` | calls | `developer_mode` | Developer options step |
| `warning` | call warning | `usb` | USB debugging step |
| `info` | a result | `wifi` | Wi-Fi, waiting for Wi-Fi |
| `error` | something failed | `dialpad` | pairing step |
| `check` | done, chosen | `shield` | before you pair |
| `bolt` | one-tap | `computer` | computer way |
| `toggle_on` | tile | `share`, `lock`, `code` | report, privacy, open source |
| `expand_more` | opens in place | `help` | if it does not work |

The pentagon stays the app's mark. On the launcher it grows from 46 x 44 dp to 53 x 51 dp, because Android asks for at least 48 x 48 dp.

## Motion

Nothing new moves by itself. The status area's colour changes together with the shape, on the same slow effects spec. Steps and rows open with the existing springs. One vibration per result, as now. With animations off, all of it is instant and the checking shape stands still.

## Accessibility

- Text 4.5:1 or better, checked by a test for every state in both themes.
- 48 dp targets. Rows are one target each.
- The status text and the call line are polite live regions. Headings stay headings.
- Everything works at 200% text, in portrait and landscape.

## Voice

1. Stay 5G or "your phone" acts. Never "we".
2. About 15 words per sentence, never over 25.
3. An error says what happened, what state the phone is in, and what to do.
4. A risk names the harm, then the action, and is never hidden.
5. One word per idea: Automatic, 5G only, one-tap, helper, start again, network screen.
6. No contractions in the app. "Did not" is harder to misread than "didn't".
7. A button says what it does.

## Texts

Only texts that change. `|` separates title and text, `/` separates buttons.

### Home

| Name | New text |
|---|---|
| `standalone_5g` | 5G without 4G |
| `standalone_5g_more` | Your phone is not using 4G. This is called standalone 5G. |
| `five_g_with_4g` | 5G with 4G |
| `five_g_with_4g_more` | Your phone still needs 4G here. |
| `short_plus_4g` (new) | +4G |
| `four_g` | 4G |
| `four_g_more` (new) | Your phone is not using 5G now. |
| `older` | 3G or 2G |
| `older_more` (new) | Your phone is not using 4G or 5G now. |
| `no_service_more` (new) | Your phone cannot find your mobile network. |
| `unknown` | Connection not known |
| `unknown_more` (new) | Stay 5G cannot read your connection now. |
| `unknown_permission` | Allow phone access, so Stay 5G can show your connection. |
| `checking` | Checking 5G only |
| `checking_more` | If it does not work here, Stay 5G switches back to Automatic. |
| `weak_5g` | The 5G signal is weak here. Calls and data may stop. |
| `not_in_effect` | 5G only did not start. This SIM may also need 4G. |
| `no_signal_on_5g_only` | No signal on 5G only here. Choose Automatic to use 4G. |
| `safety_rule` (new, replaces `confirmed`) | Stay 5G switches back to Automatic after 3 minutes without service. |
| `safety_none` (new) | Stay 5G cannot switch back by itself now. If you lose service, choose Automatic. |
| `back_to_automatic` | Back to Automatic |
| `call_risk` (new) | On 5G only, calls may not work, including emergency calls. |
| `call_warning` | Calls may not work, including emergency calls. |
| `call_warning_do` (new) | If a call fails, choose Automatic and call again. |
| `call_warning_off` | Calls over 5G is off. Calls may not work, including emergency calls. |
| `turn_on` (new) | Turn on |
| `call_warning_other` | %1$s may still be on 5G only. Calls on that SIM may not work, including emergency calls. |

### Messages

| Name | New text |
|---|---|
| `switched_back` | You had no service for 3 minutes. Stay 5G switched back to Automatic. |
| `needs_permission` | Nothing changed. Allow phone access first, so Stay 5G can check that 5G works and switch back if it does not. |
| `needs_setup` | Nothing changed. One-tap is not running. |
| `ignored` | Your phone did not make the change. Try the network screen. |
| `no_5g_service` | No service on 5G only here. Stay 5G switched back to Automatic. |
| `lost_control` | Stay 5G could not finish. If 5G only is on, your phone should switch back in about 30 seconds. With the screen off or during a call, it can take longer. |
| `unreadable` | Nothing changed. Stay 5G could not read your phone's current setting. |
| `switch_undone` | The last switch was not confirmed. Your phone went back to its old setting. |
| `no_way_to_switch` | Stay 5G cannot switch this phone. It has no hidden network screen, and one-tap needs Android 12 or later. |
| `allowed_5g` | 5G is allowed until your phone blocks it again. (no change) |
| `still_blocked` | Stay 5G could not allow 5G. Your phone is still blocking it. |
| `refused` | Nothing changed. Your phone did not allow 5G only. This SIM may also need 4G. |
| `in_call` | Nothing changed. Your phone cannot switch during a call. Try again after the call. |
| `retrying` | Your phone has not switched back yet, maybe because of a call. It keeps trying for up to 1 hour. |
| `unfinished` | Stay 5G could not check that 4G is back. Choose Automatic again to be sure. |
| `calls_unchanged` | Nothing changed. Your phone did not accept that for calls over 5G. |
| `screen_failed` | Nothing changed. Stay 5G could not choose on the network screen. You can choose there yourself. |
| `screen_unsure` | Stay 5G could not finish on the network screen, so 5G only may be on. Choose Automatic, or check that screen yourself. |
| `one_tap_offer` (new) | Switch with one tap | Set it up once. It takes about 2 minutes. |
| `one_tap_rearming` | One-tap is starting again | This takes a few seconds. |
| `one_tap_no_wifi` | One-tap is waiting for Wi-Fi | Connect to Wi-Fi, and one-tap starts by itself. |
| `one_tap_no_wifi_off` | One-tap needs Wi-Fi to start | Connect to Wi-Fi, then turn on "Wireless debugging". You usually do not need a new code. |
| `one_tap_debugging_off` | One-tap needs Wireless debugging | Turn it on. If it is on already, turn it off and on again. If Android asks, tap "Allow". You usually do not need a new code. |
| `one_tap_no_options` (new, setup only) | Cannot find it? Turn on Developer options first. |

### Network screen steps

| Name | New text |
|---|---|
| `sheet_title_automatic` | Back to Automatic |
| `sheet_step_this_sim` | Choose "Phone %1$d" at the top. That is %2$s. |
| `sheet_no_safety` (new, 5G only) | This way, Stay 5G cannot switch back by itself. If you lose service or a call fails, come back and choose Automatic. |

### Settings

| Name | New text |
|---|---|
| `settings` (replaces `about`) | Settings |
| `one_tap` (new) | One-tap |
| `one_tap_state_*` (new) | Ready / Starting again / Needs Wireless debugging / Waiting for Wi-Fi / Not set up |
| `tile_title` | Quick Settings tile |
| `tile_text` | Add it to switch from the notification shade. |
| `calls_over_5g` | Calls over 5G (VoNR) |
| `calls_over_5g_on` | On. Works only if your network supports it. |
| `calls_over_5g_off` | Off. On 5G only, calls may fail, including emergency calls. |
| `report_text` | Tell others what works on your phone. The report has your phone's model and settings, never your number or SIM names. You see it before you share it. |
| `report_short`, `privacy_short`, `open_source_short` (new) | Tell others what works / No ads, accounts or tracking / Free software, GNU GPL v3 |
| `open_source_text` | as now, with "Material Symbols" for "Material Icons" |

`privacy_text` keeps every word it has.

### Setup

| Name | New text |
|---|---|
| `setup_title`, `set_up_one_tap` | Set up one-tap |
| `setup_intro` | Switch inside Stay 5G with one tap, without Wi-Fi or another app. Setup takes about 2 minutes, on Wi-Fi. |
| `setup_phone_more` | Stay 5G needs this to see your SIM and whether you are on 5G. Android may mention phone calls. Stay 5G never makes any. |
| `phone_notify` | Allow notifications |
| `phone_notify_more` | You will type a code into a notification. Android hides the code when you leave its page, so you cannot type it here. |
| `phone_developer_more` | Open "About phone" and tap "Build number" seven times. On Samsung phones, open "Software information" first. Then come back here. |
| `phone_developer_on` | They are on |
| `phone_usb_title` (new) | Turn on USB debugging |
| `phone_usb` | It is in Developer options. Without it, this Android version stops one-tap when you leave Wi-Fi. Some bank apps do not open while it is on. |
| `phone_wifi_title` (new) | Connect to Wi-Fi |
| `phone_wifi` | Only setup and restarts need it. Mobile data is not enough. |
| `phone_open_wifi` (new) | Open Wi-Fi settings |
| `phone_pair_title` (new) | Pair with this phone |
| `pair_before_title` (new) | Before you pair |
| `pair_before_key` (new) | Stay 5G keeps a key, so one-tap can start again after a restart without a new code. |
| `pair_before_timeout` (new) | It turns on "Disable adb authorization timeout". Computers you already allowed to debug this phone then stay allowed too. |
| `pair_before_undo` (new) | To undo this, turn that setting off in Developer options, or remove the key under Wireless debugging > Paired devices. |
| `phone_debugging` | On the next page, turn on "Wireless debugging". If Android asks about this network, tap "Allow". |
| `phone_code` | Tap "Pair device with pairing code" and leave the code open. |
| `phone_reply` | Swipe down from the top. On the Stay 5G notification, tap "Enter code" and type the six digits. |
| `pair_why_title`, `pair_why` (new) | Why does it need this? | Android made pairing for computers. Stay 5G takes the place of the computer. Without that setting, Android removes the key 1 week after pairing. |
| `pair_help_title`, `pair_help` (new) | If it does not work | If you see a list, tap the words "Wireless debugging", not its switch. If the code has gone, open it again and type the new one. On Xiaomi phones, set the notification style to "Android" and turn on "USB debugging (Security settings)". On Oppo and OnePlus phones, turn off permission monitoring. |
| `setup_stops` (new) | A small helper on your phone does the switching. A restart or a USB mode change, for example USB tethering, stops it. |
| `setup_stops_title`, `setup_stops_more` (new) | If one-tap stops | Set up on this phone: after a restart, it starts by itself on Wi-Fi if Wireless debugging is on. Before Android 17, a restart can turn that off. After a USB mode change, open Stay 5G on Wi-Fi. Set up with a computer: run the command again each time. |
| `way_computer` | Set up with a computer instead |
| `computer_adb` | On the computer, install adb. It is part of Android's free "SDK Platform-Tools". |
| `computer_usb` | On this phone, turn on "USB debugging" in Developer options. Then connect it to the computer. |
| `computer_run` | Run this command on the computer. This page shows when it worked. |
| `setup_refused` | Nothing changed. Your phone did not allow this. See "If it does not work" below, then try again. |
| `setup_ready_more` | Switch from the home screen or from a Quick Settings tile. On 5G only, calls may not work, including emergency calls. |
| `debugging_title`, `debugging_turn_off` | Turn off Developer options |
| `debugging_more` | Your phone is safer with them off, and some bank apps do not open while they are on. But one-tap stops at once. To use it again, turn on Wireless debugging, or run the command on your computer again. |
| `debugging_is_off` | Developer options are off. |

`setup_permission_more`, `phone_note` and `phone_notify_title` go away. The `pair_*`, `setup_stops*` and `phone_notify_more` texts hold their facts.

On the computer way, `setup_refused` has no meaning. It is only shown for pairing.

### Notifications and tile

| Name | New text |
|---|---|
| `pairing_title_wait` (new) | Waiting for your code |
| `pairing_title_busy` (new) | Pairing |
| `pairing_title_again` (new) | Type the code again |
| `pairing_title_failed` (new) | Pairing did not work |
| `pairing_wrong` | That code did not work. Check the six digits and type them again. |
| `pairing_failed` | Pairing does not work on this phone. Open Stay 5G and set up with a computer instead. |
| `safety_on` | Switches back to Automatic after 3 minutes without service. |
| `safety_failed` | No service, and Stay 5G could not switch back. Open it and choose Automatic. |
| `safety_cant_switch` | Stay 5G cannot switch back now. Open it to fix this. |

### Compare speed

| Name | New text |
|---|---|
| `speed_standalone` | 5G without 4G |
| `speed_with_4g` | With 4G (no change) |
| `speed_intro` | Run a speed test in your browser. Stay 5G floats over it and keeps the fastest moment for each connection. That can be a bit above the test's own result. |
| `speed_next_4g` | Next, choose Automatic on the home screen and test again in the same place. If your phone stays on 5G without 4G, there is nothing to compare. |
| `speed_permission` | Allow phone access first, so Stay 5G knows which connection you measured. |
| `speed_cannot_float` | Your phone did not let Stay 5G float over the test. Allow picture-in-picture for it in your phone's settings, then try again. |

In `strings.xml`, quotes and apostrophes are typographic (" ' become “ ” ’), as now.

## Facts that moved behind a closed row

- How one-tap starts again after a restart, on the computer way, and after a USB mode change. That it stops stays visible.
- Why pairing and the timeout setting are needed. What they change stays visible.
- What to do on Xiaomi, Oppo and OnePlus. The refusal message points to it.
- The details of the phone report and the privacy text. Both rows say what is inside.

No fact is dropped.

## Left to the builder

Row paddings, exact corner animation, and file splits inside `setup` and `home`.

## Not verified

- Whether "5G without 4G" is clear to people outside the project. Ask for it in phone reports.
- The Xiaomi, Oppo and OnePlus names. They come from Shizuku's guide and the app's own earlier text. Shizuku writes "Security options" where the app says "Security settings". The app's wording stays until someone checks a phone.
