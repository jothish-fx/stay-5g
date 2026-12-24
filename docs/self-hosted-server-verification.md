# Self-hosted server — end-to-end verification

Runtime proof that the Shizuku/tap-helper removal (commit `a24a7dc`) works through
the real UI, not just the test gate. Run on an emulator against the debug build.

- **Date:** 2026-12-24
- **Device:** emulator `Stay5G_Test_API37`, Android API 37
- **Build:** `app-debug.apk` from branch `self-hosted-server`
- **Gate (prior):** `testDebugUnitTest verifyRoborazziDebug lintDebug assembleRelease`
  → BUILD SUCCESSFUL; 337 unit tests, 0 failures; screenshots verified; release APK built.

## What was exercised

1. Install + launch → Home renders the refactored UI ("Set up one-tap", manual
   "Back to automatic" / "Set 5G only"). No Shizuku, no accessibility tap-helper.
2. Setup screen shows the two-way flow ("On this phone" pairing / Computer command)
   and the rewritten copy describing the persistent server.
3. Launched the server with the exact Computer-way adb one-liner
   (`adbServerCommand`, see `SelfHostedShell.kt`):

   ```
   adb shell 'CLASSPATH=$(pm path fx.stay5g | cut -d: -f2) setsid app_process /system/bin \
     --nice-name=fx.stay5g:server fx.stay5g.network.selfhost.ServerMain \
     --authority=fx.stay5g.server --package=fx.stay5g </dev/null >/dev/null 2>&1 &'
   ```

4. Binder handoff reached the app; Setup flipped to "One-tap is ready" and Home
   showed the live Automatic / 5G-only controls.
5. Tapped **5G only** → SIM switched to NR-only. Tapped **Automatic** → restored.

## Evidence

Server up as uid 2000 and binder pushed to the app:

```
StaySrv : up pid=10553 uid=2000 authority=fx.stay5g.server
StaySrv : binder sent
```

Switch to 5G-only, then read-back:

```
# after tapping "5G only"
TelephonyShellCommand: set-allowed-network-types-for-users start
# cmd phone get-allowed-network-types-for-users -s 0
NR
```

Switch back to Automatic — fires twice (the `restore()` step-before-then-target
path in `NetworkMode.kt`), read-back restores every type:

```
TelephonyShellCommand: set-allowed-network-types-for-users start
TelephonyShellCommand: set-allowed-network-types-for-users start
# read-back
GPRS|EDGE|...|LTE|...|LTE_CA|NR
```

## Conclusions

- The switch binds to the self-hosted server and runs
  `cmd phone set-allowed-network-types-for-users` directly — the core claim holds.
- No hidden screen: top activity stayed `MainActivity` throughout. The app's own
  uid cannot run the telephony command (it is denied even reading subscription
  info), so the successful switch provably went through the uid-2000 server.
- Not covered here: the "On this phone" wireless-debugging pairing path (couldn't
  be scripted through the UI). It launches the identical server command, which is
  the part proven above.
