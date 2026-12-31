# Full-colour Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give Stay 5G a home screen whose colour shows the connection, a switch and call warning that never leave the screen, a step-by-step setup, plain wording and one icon family.

**Architecture:** Which words, shape and message to show moves out of the composables into small pure functions (`statusOf`, `messageOf`, `callLinesOf`, `stepsFor`) that plain tests cover. The design system gains the state colours, a message card and rows that open in place. `HomeViewModel`, `Store` and the `network` module do not change.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3 1.5.0, Navigation 3, Robolectric, Roborazzi.

**Spec:** `docs/superpowers/specs/2026-12-31-full-colour-redesign-design.md`. Its text tables hold the exact wording. Copy from there.

## Global Constraints

- Work on the branch `full-colour`, cut from `main`. No push, no release, no version bump.
- No new dependency. No change in `network/`.
- Amber means "calls may not work" and nothing else.
- Raw colours only in `Tokens.kt`. Everything else uses roles.
- Texts: no contractions, no "we", typographic quotes. No fact from today's texts is dropped.
- 48 dp targets. Text contrast 4.5:1 or better. Works at 200% text and in landscape.
- One Gradle build at a time, never `./gradlew --stop`, long runs under `caffeinate -i`.
- Commit as `git -c user.name='Stay 5G' -c user.email='stay5g@localhost'`, with the `Co-Authored-By` line for Claude.
- TDD: each test is seen failing before the code is written.

## Review Focus

- **Large text in landscape with every message.** The switch must be fully on screen. Task 3.
- **Both SIMs may be on 5G only.** Both warnings must be readable and the switch still reachable. Task 3.
- **5G only without one-tap.** The app must not promise to switch back. Task 3.
- **Leaving Home while the area is dark green.** The clock and battery icons must be readable on Settings and Setup. Task 3.
- **Wi-Fi drops during setup.** The Wi-Fi step opens again and says why, and a finished pairing isn't undone. Task 5.

## Files

| File | Job |
|---|---|
| `designsystem/.../StateColors.kt` (new) | The colours of each state |
| `designsystem/.../StateShape.kt` | Two more states, an icon or a small note inside |
| `designsystem/.../ModeControl.kt` | Check icon, two separate buttons when nothing is chosen |
| `designsystem/.../CautionNote.kt` | Second sentence, button, live region |
| `designsystem/.../MessageCard.kt` (new) | One message: icon, title, text, buttons |
| `designsystem/.../Rows.kt` (new) | Grouped rows, and rows that open in place |
| `designsystem/.../ChoiceList.kt` | Deleted in Task 5 |
| `app/.../home/HomeWords.kt` (new) | `statusOf`, `messageOf`, `callLinesOf` |
| `app/.../home/HomeScreen.kt` | Layout only |
| `app/.../settings/SettingsScreen.kt` (new) | Replaces `about/AboutScreen.kt` |
| `app/.../setup/Steps.kt` (new) | `SetupStep`, `stepsFor`, `isDone` |
| `app/.../setup/SetupScreen.kt`, `Ways.kt` | The step list and what is in each step |

---

### Task 1: Icons

**Files:**
- Create or replace in `designsystem/src/main/res/drawable/`: `ic_back`, `ic_check`, `ic_info`, `ic_speed`, `ic_warning` (filled), and new `ic_settings`, `ic_sim`, `ic_sim_filled`, `ic_call`, `ic_error`, `ic_wifi`, `ic_notifications`, `ic_developer`, `ic_usb`, `ic_computer`, `ic_pair`, `ic_shield`, `ic_sync`, `ic_no_signal`, `ic_battery`, `ic_bolt`, `ic_tile_on`, `ic_share`, `ic_lock`, `ic_code`, `ic_expand`, `ic_help`
- Modify: `app/src/main/res/drawable/ic_launcher_foreground.xml`, `docs/icon.svg`, `NOTICE`
- Test: `designsystem/src/test/kotlin/fx/stay5g/designsystem/IconTest.kt`

**Interfaces:**
- Produces: the drawables above, all tintable with Compose `Icon`.

- [ ] **Step 1: Write the failing test**

`IconTest` (Robolectric) loads every drawable of `R.drawable` whose name starts with `ic_`:

```kotlin
@Test fun `every icon is 24 dp and has no theme colour of its own`() {
    val files = File("src/main/res/drawable").listFiles { f -> f.name.startsWith("ic_") }!!
    assertEquals(27, files.size)
    files.forEach {
        val xml = it.readText()
        assertTrue(it.name, "android:width=\"24dp\"" in xml && "android:height=\"24dp\"" in xml)
        assertFalse("${it.name} needs AppCompat", "?attr" in xml)
    }
}
```

- [ ] **Step 2: Run it and see it fail**

Run: `./gradlew :designsystem:testDebugUnitTest --tests '*IconTest*'`
Expected: FAIL, 5 files instead of 27.

- [ ] **Step 3: Copy the icons**

Source: `https://raw.githubusercontent.com/google/material-design-icons/master/symbols/android/<name>/materialsymbolsrounded/<name>[_fill1]_24px.xml`, with the names from the spec's icon table. Remove the `android:tint` line. Set `android:autoMirrored="true"` on `ic_back` only.

- [ ] **Step 4: Enlarge the launcher mark**

Wrap the path in `<group android:pivotX="54" android:pivotY="54" android:scaleX="1.15" android:scaleY="1.15">`. Scale `docs/icon.svg` the same way. In `NOTICE`, "Material Icons, by Google" becomes "Material Symbols, by Google".

- [ ] **Step 5: Run the test and see it pass, then commit**

Run: `./gradlew :designsystem:testDebugUnitTest --tests '*IconTest*' :app:assembleDebug`
Expected: PASS, BUILD SUCCESSFUL.
Commit: `feat: use Material Symbols, and a launcher mark of the size Android asks for`

---

### Task 2: Design system

**Files:**
- Create: `StateColors.kt`, `MessageCard.kt`, `Rows.kt` in `designsystem/src/main/kotlin/fx/stay5g/designsystem/`
- Modify: `StateShape.kt`, `ModeControl.kt`, `CautionNote.kt`
- Test: `ContrastTest.kt`, `ModeControlTest.kt`, `ComponentScreenshotTest.kt`, new `RowsTest.kt`

**Interfaces:**
- Consumes: Task 1's drawables.
- Produces:

```kotlin
enum class ShapeState { Pentagon, With4g, Checking, Plain, Hollow }   // Soft is gone: With4g has 5G, Plain has none

@Immutable class StateColors(val area: Color, val text: Color, val shape: Color, val label: Color)
internal fun stateColors(state: ShapeState, colors: ColorScheme, dark: Boolean): StateColors
@Composable fun stateColors(state: ShapeState): StateColors

@Composable fun StateShape(state: ShapeState, label: String, modifier: Modifier = Modifier, note: String? = null, @DrawableRes icon: Int? = null)

@Composable fun CautionNote(text: String, modifier: Modifier = Modifier, more: String? = null, action: String? = null, onAction: () -> Unit = {})

@Composable fun MessageCard(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier, title: String? = null, buttons: (@Composable FlowRowScope.() -> Unit)? = null)

@Composable fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)
@Composable fun ActionRow(@DrawableRes icon: Int, title: String, summary: String?, onClick: (() -> Unit)?)
@Composable fun SwitchRow(@DrawableRes icon: Int, title: String, summary: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit)
@Composable fun OpeningRow(@DrawableRes icon: Int, title: String, summary: String? = null, startsOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit)
```

- [ ] **Step 1: Write the failing tests**

`ContrastTest`, for both schemes and every `ShapeState`:

```kotlin
val c = stateColors(state, scheme, dark)
assertTrue("$state text", contrast(c.text, c.area) >= 4.5f)
assertTrue("$state label", contrast(c.label, if (state == ShapeState.Hollow) c.area else c.shape) >= 4.5f)
```

plus `only 5G is green`: in both themes `area` of `Plain` and `Hollow` differs from `area` or `shape` of `Pentagon` and `With4g`.

`ModeControlTest`: keep both tests. Add `the chosen side has a check, except with large text` by a `testTag("chosen")` on the icon, at font scale 1 and 2.

`RowsTest`:

```kotlin
@Test fun `a closed row hides its text, says so, and opens`() {
    show { OpeningRow(R.drawable.ic_help, "If it does not work") { Text("Try again.") } }
    compose.onNodeWithText("Try again.").assertDoesNotExist()
    compose.onNodeWithText("If it does not work").assert(hasStateDescription("Closed")).performClick()
    compose.onNodeWithText("Try again.").assertExists()
}
@Test fun `a switch row is one target with its state`()   // assertIsToggleable, assertIsOff, click reports true, height at least 48.dp
@Test fun `a caution can have a button`()                 // CautionNote(action = "Turn on") reports the tap
```

- [ ] **Step 2: Run and see them fail**

Run: `./gradlew :designsystem:testDebugUnitTest`
Expected: FAIL to compile, unknown `stateColors`, `OpeningRow`.

- [ ] **Step 3: Implement**

`stateColors` is the spec's colour table as a `when`. `StateShape` takes its colours from it. `Plain`, `With4g` and `Hollow` share the cookie outline. The icon is drawn upright in the middle at 40% of the shape's width, the note under the label in `titleLargeEmphasized`.
`ModeControl` with `selected == null`: 8 dp gap and full pills on both sides, `Role.Button` as now.
`CautionNote`: `text` in `titleSmallEmphasized`, `more` in `bodyMedium`, a polite live region on the text.
Rows: `SegmentedListItem` from Material 3 for `ActionRow` and `SwitchRow`. `OpeningRow` is a `Surface` in the same colours whose header toggles `rememberSaveable` state, with `stateDescription` "Open"/"Closed" from two new strings in `designsystem/src/main/res/values/strings.xml`, and the arrow turned by `graphicsLayer`. Its corner logic comes from `ChoiceRow`.

- [ ] **Step 4: Keep the app compiling**

In `HomeScreen.Status`, map 5G with 4G to `With4g` and 4G, older and unknown to `Plain`.

- [ ] **Step 5: Record, look, run and commit**

Add the five states, a caution with a button, a message card and each row to `ComponentScreenshotTest`.
Run: `./gradlew :designsystem:recordRoborazziDebug`, look at the three pictures, then `./gradlew :designsystem:testDebugUnitTest :designsystem:verifyRoborazziDebug :app:compileDebugKotlin`
Expected: PASS.
Commit: `feat: state colours, message card and rows that open in place`

---

### Task 3: Home

**Files:**
- Create: `app/src/main/kotlin/fx/stay5g/app/home/HomeWords.kt`
- Modify: `home/HomeScreen.kt`, `home/HiddenScreenSheet.kt`, `res/values/strings.xml`
- Test: new `home/HomeWordsTest.kt`, new `home/HomeLayoutTest.kt`, `home/HomeScreenTest.kt`

**Interfaces:**
- Consumes: everything Task 2 produces.
- Produces:

```kotlin
internal class Status(val shape: ShapeState, @StringRes val label: Int?, @StringRes val note: Int?, @DrawableRes val icon: Int?, @StringRes val title: Int, @StringRes val more: Int)
internal fun statusOf(state: HomeState): Status

internal sealed interface Message {
    class Result(val notice: Notice) : Message
    data object Blocked5g : Message
    class NeedsOneTap(val oneTap: OneTap) : Message
}
internal fun messageOf(state: HomeState): Message?

internal enum class CallLine { Risk, Warning, WarningOff, OtherSim }
internal fun callLinesOf(state: HomeState): List<CallLine>
```

`HomeScreen` keeps its parameters, with `onAbout` renamed `onSettings`.

- [ ] **Step 1: Write the failing word tests**

`HomeWordsTest`, plain JUnit. One assertion per line of the spec's "The line under the title", in that order, and:

```kotlin
private val on = HomeState(Connection.Standalone5g, Route.OneTap, held = true, showCallWarning = true)

@Test fun `only 5G looks like 5G`() {
    assertEquals(ShapeState.Pentagon, statusOf(on).shape)
    assertEquals(ShapeState.With4g, statusOf(on.copy(Connection.FiveGWith4g)).shape)
    listOf(Connection.FourG, Connection.Older, Connection.Unknown).forEach { assertEquals(ShapeState.Plain, statusOf(HomeState(it)).shape) }
}
@Test fun `a check doesn't say 5G yet`() = assertNull(statusOf(on.copy(checking = true)).label)
@Test fun `with one-tap it says that it switches back`() = assertEquals(R.string.safety_rule, statusOf(on).more)
@Test fun `without one-tap it doesn't promise that`() = assertEquals(R.string.safety_none, statusOf(on.copy(route = Route.HiddenScreen, held = null)).more)
@Test fun `success is no message`() = assertNull(messageOf(on.copy(notice = Notice.Confirmed)))
@Test fun `the result comes before what one-tap needs`() {
    val state = HomeState(route = Route.HiddenScreen, notice = Notice.InCall, blocked5g = true, oneTap = OneTap.NoWifi)
    assertTrue(messageOf(state) is Message.Result)
    assertEquals(Message.Blocked5g, messageOf(state.copy(notice = null)))
    assertTrue(messageOf(state.copy(notice = null, blocked5g = false)) is Message.NeedsOneTap)
}
@Test fun `the risk is said before switching, and the warning after`() {
    assertEquals(listOf(CallLine.Risk), callLinesOf(HomeState(route = Route.OneTap, held = false)))
    assertEquals(listOf(CallLine.Warning), callLinesOf(on))
    assertEquals(listOf(CallLine.WarningOff, CallLine.OtherSim), callLinesOf(on.copy(callsOver5g = false, alsoOn = Sim(1, "Airtel"))))
    assertEquals(listOf(CallLine.OtherSim), callLinesOf(HomeState(alsoOn = Sim(1, "Airtel"))))
}
@Test fun `4G after 5G only took effect isn't called a success`()  // held, FourG, Confirmed: R.string.not_in_effect
```

- [ ] **Step 2: Write the failing layout test**

`HomeLayoutTest`, parameterized over `w360dp-h640dp`, `w360dp-h800dp`, `w800dp-h360dp-land`, `w700dp-h840dp`, each at font scale 1 and 2. For every `Notice`, every `OneTap` and both SIMs on 5G only with calls over 5G off, in one composition whose state changes:

```kotlin
listOf("Automatic", "5G only").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
val switch = compose.onNodeWithText("5G only").getUnclippedBoundsInRoot()
assertTrue("$notice", switch.bottom <= rootHeight)
compose.onNodeWithText("Calls may not work", substring = true).performScrollTo().assertIsDisplayed()
```

- [ ] **Step 3: Run and see both fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*HomeWordsTest*' --tests '*HomeLayoutTest*'`
Expected: FAIL to compile, unknown `statusOf`.

- [ ] **Step 4: Implement the words**

Fill in `HomeWords.kt` and replace the Home, Messages and Network screen texts in `strings.xml`. Delete `confirmed`, `call_warning`'s old variants and the state rewrite at the top of `HomeScreen`: `statusOf` and `messageOf` treat `Notice.Confirmed` as no notice, and `ResultHaptics` still sees it. Failures (`Refused`, `Ignored`, `LostControl`, `Unreadable`, `SwitchUndone`, `StillBlocked`, `Unfinished`, `CallsUnchanged`, `ScreenFailed`, `ScreenUnsure`, `NoHiddenScreen`, `NeedsSetup`) get `ic_error`, `NeedsPermission` and `InCall` get `ic_call`, the rest `ic_info`.

- [ ] **Step 5: Implement the layout**

As drawn in the spec. Portrait: `Column { app bar; status area weight(1f) and scrolling; panel }`. The panel is `heightIn(max = 60% of the height)`, and in it the call lines sit in `weight(1f, fill = false)` with their own scroll, with `ModeControl` after them. From 600 dp: a `Row` with the area on the left, and app bar, message (scrolling, `weight(1f)`) and panel on the right.
`TopAppBar` is transparent in portrait and takes the state's text colour. Area and text colours use `animateColorAsState` with `slowEffectsSpec`. Insets: `WindowInsets.safeDrawing`, with the area's colour drawn behind the bars.
Status bar icons: a `DisposableEffect` keyed on whether the area is dark (`area.luminance() < .5f`) sets `WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars` and restores the old value on dispose. In the wide layout both sides share the bar, so there the area starts below it and the bar keeps the theme's icons.
SIM chips: `ic_sim_filled` when chosen, `ic_sim` otherwise, chosen on `surface`, others with a border in the state's text colour.
`CallsOver5g` leaves Home. `CallLine.WarningOff` gets "Turn on", which sends `HomeAction.CallsOver5g(true)`.
`HiddenScreenSteps` for 5G only shows `sheet_no_safety` in a `CautionNote` above the button.

- [ ] **Step 6: Update `HomeScreenTest`**

New wording in the assertions. The two "calls over 5G" toggle tests move to Task 4. `tap` scrolls only when the node is in a scrolling part. Add `turning calls over 5G on from the warning` (`sent == [CallsOver5g(true)]`), and `the status bar icons fit the colour, and go back` through an `ActivityScenario` that shows Pentagon in light theme, then removes Home.

- [ ] **Step 7: Run, look, commit**

Run: `./gradlew :app:testDebugUnitTest --tests '*home*'`
Expected: PASS.
Run: `./gradlew :app:recordRoborazziDebug --tests '*LightScreensTest*' --tests '*DarkAndLargeScreensTest*' --tests '*WideScreensTest*'` and look at every Home picture in all five looks against the spec and the mockups.
Commit: `feat: a home screen whose colour shows the connection, with the switch always in reach`

---

### Task 4: Settings

**Files:**
- Create: `app/src/main/kotlin/fx/stay5g/app/settings/SettingsScreen.kt` (with `Licence` and `LicenceScreen`)
- Move: `about/PhoneReport.kt` to `settings/`, and its test
- Delete: `about/AboutScreen.kt`, `AboutScreenTest.kt`
- Modify: `StayApp.kt` (`About` key becomes `Options`), `strings.xml`, `ScreenScreenshotTest.kt` (`about` becomes `settings`)
- Test: `settings/SettingsScreenTest.kt`

**Interfaces:**
- Consumes: `RowGroup`, `ActionRow`, `SwitchRow`, `OpeningRow`; `HomeState`, `HomeAction`.
- Produces: `@Composable fun SettingsScreen(state: HomeState, onAction: (HomeAction) -> Unit, onReport: (version: String) -> Unit, onLicence: (Licence) -> Unit, onSetup: () -> Unit, onBack: () -> Unit)`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `one-tap says how it is, and opens setup`()            // each OneTap value shows its one_tap_state text; a tap calls onSetup
@Test fun `one-tap is only there where it can work`()            // canSetUpOneTap = false: no "One-tap" row
@Test fun `the tile is only offered once one-tap is ready`()     // NeedsSetup: absent. Ready on SDK 33: present. Ready on SDK 32: absent
@Test fun `calls over 5G says whether it is on and switches`()   // moved from HomeScreenTest
@Test fun `calls over 5G is hidden when it can't be read, and waits for a check`()   // moved
@Test fun `privacy keeps every fact`()                           // open the row: the text equals R.string.privacy_text
@Test fun `the report says what it holds before it is shared`()  // open the row: "never your number", then "Share report" calls onReport
```

- [ ] **Step 2: Run and see them fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*SettingsScreenTest*'`
Expected: FAIL to compile, unknown `SettingsScreen`.

- [ ] **Step 3: Implement, following the spec's row list, inside `Page`.** Change the navigation entry and Home's gear.

- [ ] **Step 4: Run and commit**

Run: `./gradlew :app:testDebugUnitTest --tests '*settings*' --tests '*home*'`
Expected: PASS.
Commit: `feat: settings with one-tap, tile and calls, instead of an about page`

---

### Task 5: Setup, step by step

**Files:**
- Create: `app/src/main/kotlin/fx/stay5g/app/setup/Steps.kt`
- Modify: `setup/SetupScreen.kt`, `setup/Ways.kt`, `setup/AndroidSettings.kt`, `StayApp.kt` (the `Setup` composable), `strings.xml`
- Delete: `designsystem/.../ChoiceList.kt`
- Test: new `setup/StepsTest.kt`, `setup/SetupScreenTest.kt`

**Interfaces:**
- Consumes: `OpeningRow`, `MessageCard`, `Context.hasWifi()` from `WifiJob.kt`, `beforeAndroid17`.
- Produces:

```kotlin
enum class SetupStep { Phone, Notifications, Developer, Usb, Wifi, Pair }
internal fun stepsFor(canPair: Boolean, beforeAndroid17: Boolean): List<SetupStep>   // canPair false: only Phone
internal fun SetupState.isDone(step: SetupStep): Boolean                              // Pair: server == Ready
```

`SetupState` gains `usbDebugging: Boolean = true` and `onWifi: Boolean = true`. `SetupAction` gains `OpenWifi`. `Context.openWifi()` opens `Settings.ACTION_WIFI_SETTINGS`, and `Context.seesUsbDebugging()` reads `Settings.Global.ADB_ENABLED`.

- [ ] **Step 1: Write the failing step tests**

```kotlin
@Test fun `USB debugging is only a step before Android 17`() {
    assertEquals(SetupStep.entries, stepsFor(canPair = true, beforeAndroid17 = true))
    assertEquals(SetupStep.entries - SetupStep.Usb, stepsFor(canPair = true, beforeAndroid17 = false))
}
@Test fun `phones that can't pair only need phone access`() = assertEquals(listOf(SetupStep.Phone), stepsFor(canPair = false, beforeAndroid17 = true))
@Test fun `the first step that isn't done is open`()   // each flag off in turn, and Wi-Fi lost again after Developer
```

- [ ] **Step 2: Rewrite `SetupScreenTest` to the new wording and flow, and see it fail**

Keep every case it has today. Change or add:

```kotlin
@Test fun `only the open step shows its text`()
@Test fun `what pairing changes is said above its button`() {
    show(SetupState(canPair = true))
    listOf("keeps a key", "Disable adb authorization timeout", "stay allowed too", "Paired devices").forEach { assertTrue(it, shows(it)) }
    assertTrue(top("Before you pair") < top("Open Wireless debugging"))
}
@Test fun `that a restart stops it is said without opening anything`()   // "A restart or a USB mode change"
@Test fun `the computer way opens by itself where pairing can't work`()
@Test fun `ready says the call risk and what turning options off costs`()  // "including emergency calls", "one-tap stops at once"
@Test fun `without Wi-Fi the step before pairing opens again`()
```

Run: `./gradlew :app:testDebugUnitTest --tests '*StepsTest*' --tests '*SetupScreenTest*'`
Expected: FAIL to compile, unknown `SetupStep`.

- [ ] **Step 3: Implement**

One list from `stepsFor`. The number circle keeps its look, done steps show `ic_check`, the open step gets its icon beside the title. Each step holds its text and one button. `Pair` holds, in this order: the problem from the last code if any (`MessageCard`, `ic_error`), the "Before you pair" card, "Why does it need this?", the three instructions, "Open Wireless debugging", "If it does not work". Below the list: `setup_stops`, "If one-tap stops", and "Set up with a computer instead" with today's `WithComputer`.
The kept-key view (`KeptKey`) stays, with the new texts and `one_tap_no_options` under `DebuggingOff`.
`StayApp.Setup` fills in `usbDebugging` and `onWifi` in the loop that already runs each second.
Delete `ChoiceList.kt` and its preview.

- [ ] **Step 4: Run, look, commit**

Run: `./gradlew :app:testDebugUnitTest --tests '*setup*' :designsystem:testDebugUnitTest`
Expected: PASS.
Record the `setup*` pictures and look at them, large text included.
Commit: `feat: setup shows one step at a time, and what it changes before it does`

---

### Task 6: Notifications, tile, speed page

**Files:**
- Modify: `setup/PairingService.kt`, `speed/SpeedScreen.kt`, `strings.xml`
- Test: `setup/PairingServiceTest.kt`, `SafetyNetServiceTest.kt`, `speed` tests where they name a text

**Interfaces:**
- Produces: `internal fun pairingTitle(@StringRes text: Int): Int` in `PairingService.kt`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun `the title says how far it is`() {
    app.askForPairingCode()
    assertEquals("Waiting for your code", title)
    app.phone.pairing = Pairing.WrongCode
    reply("111111")
    assertEquals("Type the code again", title)
    app.phone.pairing = Pairing.Failed
    reply("123456")
    assertEquals("Pairing did not work", title)
}
```

Change `"didn’t work"` to `"did not work"` in the existing test.

- [ ] **Step 2: Run and see it fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*PairingServiceTest*'`
Expected: FAIL, the title is "Set up one-tap".

- [ ] **Step 3: Implement** the titles (`CodeGone` and `DebuggingOff` count as "again", `Refused` as "did not work") and put in the remaining texts from the spec.

- [ ] **Step 4: Check that no old wording is left**

Run: `grep -nE "\b(we|We)\b|[a-z]’(t|ll|re|ve|d)\b|re-arm" app/src/main/res/values/strings.xml`
Expected: no output.

- [ ] **Step 5: Run and commit**

Run: `./gradlew :app:testDebugUnitTest --tests '*PairingServiceTest*' --tests '*SafetyNetServiceTest*' --tests '*speed*' --tests '*TileTest*'`
Expected: PASS.
Commit: `feat: notifications say how far pairing is, and one voice everywhere`

---

### Task 7: Pictures, docs and the full check

**Files:**
- Modify: `README.md` (picture descriptions, "About > Report your phone" becomes "Settings > Report your phone", "Turn them off" becomes "Turn off Developer options"), `CONTRIBUTING.md` (same path), `PRIVACY.md` and `.github/` where they name a button or page, `CHANGELOG.md` (an "Unreleased" part), `fastlane/.../images/phoneScreenshots/`
- Modify: all pictures under `app/src/test/screenshots` and `designsystem/src/test/screenshots`

- [ ] **Step 1: Find what the docs still call by its old name**

Run: `git grep -nE "About >|Turn them off|re-arm|One-tap setup" -- '*.md' .github fastlane ':!docs/superpowers'`
Expected after the edits: no output.

- [ ] **Step 2: Record every picture, delete `about.png`, and look at each one**

Run: `caffeinate -i ./gradlew :app:recordRoborazziDebug :designsystem:recordRoborazziDebug`

- [ ] **Step 3: The full check**

Run: `caffeinate -i ./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug`
Expected: BUILD SUCCESSFUL, no failed test, no new lint warning.

- [ ] **Step 4: Try it on an emulator**

Android 17, debug build: the whole setup with pairing, both modes, dark theme, 200% text, landscape, TalkBack order on Home, animations off. Take pictures of what a test can't show: the clock and battery icons on each colour, and the colour change while switching.

- [ ] **Step 5: Commit**

Commit: `docs: new pictures and names after the redesign`

- [ ] **Step 6: One review of the whole branch** by a fresh reviewer, with this plan, the spec and the Review Focus list. Fix what matters in one pass, each fix with a test that failed first.

## After this plan

Only when asked: merge into `main`, push through the Mac mini, sign a 0.3.0 release, and install it on the S24. That phone still has a debug-signed copy, which has to be uninstalled first.
