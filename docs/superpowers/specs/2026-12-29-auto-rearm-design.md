# Automatic one-tap re-arm — design

## Intent

One-tap switching dies at every reboot: the uid-2000 server is a process, so it
goes with the reboot, and the adb key is thrown away the moment the server
launches (`OwnShell.borrow` calls `key.forget()`). To switch again the user must
re-pair — find Wi-Fi, open wireless debugging, read a 6-digit code, type it. That
is the whole friction, and it is worst exactly where the app matters most:
outdoors, on mobile data, after a restart.

This design makes one-tap **come back after a reboot without a new code, once Wi-Fi
connects**, so that after a single setup the app re-arms itself. It also makes the app reflect
the **real** selected mode even when the mode changes outside the app.

## Why this is possible (measured 2026-12-29, Pixel 8a, Android 17)

A spike settled the one fact everything hinged on:

1. **Corrected 2026-12-30: adbd is NOT reachable with Wi-Fi off.** The spike saw
   `adb_wifi_enabled` stay `1` and took another app's loopback listener for adbd's.
   Filtered by uid 2000, adbd's port closes within 3 s of Wi-Fi going off and a new
   one opens only when a trusted Wi-Fi network connects. The setting stays `1`
   throughout, so it says nothing about whether adbd can be reached.
2. **Wireless debugging comes back after a reboot once Wi-Fi connects**, on a new port.
3. **A running server does not need Wi-Fi.** It stayed up for 40 s with Wi-Fi off.

Together: **starting the server needs Wi-Fi; using it does not.** After a reboot the
app can relaunch it with the kept key, with no code, but only once Wi-Fi connects.

## Goals

- After one setup, one-tap survives reboots automatically — no re-pair, no code.
- Switching works outdoors / on mobile data while the server runs. After a reboot it
  needs Wi-Fi once first.
- The app always shows the **true** allowed-network mode, including changes made
  outside the app (Settings, another app, the system reverting it, a reboot).
- Degrade honestly on devices where the preconditions don't hold.

## Non-goals / anti-goals

- **No accessibility service.** It was removed for the bank-app conflict; do not
  reintroduce it, not even a narrow one.
- **No root.** Out of scope.
- **Not** removing the one-time Wi-Fi moment. Android still gates *turning
  wireless debugging on* (and the first mDNS pairing) behind Wi-Fi. First setup
  needs Wi-Fi, and so does the first start after each reboot.
- **Not** broadening grant methods (LADB, OTG, WebADB). The proven funnel stays;
  adding transports is a separate effort.
- **Anti-goal:** silently holding a standing shell credential the user didn't
  knowingly agree to. The kept key is a deliberate, disclosed trade (see below).

## Constraints (hard facts the builder must respect)

- `OwnShell.ofThisPhone()` is null below API 31 (self-pair needs Android 12+).
  Older devices keep the Computer one-liner path; they are unaffected by this work.
- The adb key already lives in `AndroidKeyStore` (alias `adb`, non-exportable).
  Persisting it means **not deleting the alias**, not exporting anything.
- The device keeps the paired key across reboots, but by default drops it 7 days after
  **pairing**, however often it is used (measured on Android 15). Self-pairing therefore
  switches on Android's "Disable adb authorization timeout" and says so on the page.
- **Android 12 to 16 differ** (measured on 15, read in source for the rest): losing Wi-Fi
  switches wireless debugging off for good, and stops adbd unless USB debugging is on.
  The server shares adbd's cgroup and dies with it, so setup asks for USB debugging there.
  After a reboot without Wi-Fi the person switches wireless debugging on again, no code.
- **Precondition for automatic re-arm: wireless debugging stays on.** It persisted
  across reboot on Pixel/AOSP. **OEMs may differ** (the project's notes already
  flag Samsung turning Wi-Fi/toggles back by itself). The design must detect this
  and fall back, never assume.
- Loopback only. Every socket goes to `127.0.0.1`; nothing leaves the phone.

## Approaches considered

- **A — Persist the key + re-arm on boot (chosen).** Keep the keystore key after
  setup; on boot / when the server is found dead, reconnect over loopback with the
  kept key (no pairing) and relaunch the server. Fully automatic, Wi-Fi-free,
  no accessibility, no root. Cost: a standing shell-capable credential, and the
  "keep wireless debugging on" precondition.
- **B — Narrow outdoor-only accessibility helper (rejected).** Re-add the
  switch-only tap helper, gated to the outdoor-after-reboot case. Rejected: it
  resurrects the exact bank-app detection problem that drove its removal, for a
  case A already covers without any accessibility surface.
- **C — Accept the limit; fast manual re-arm (rejected).** Keep today's re-pair,
  just make it quick and auto-recover when Wi-Fi returns. Rejected: the spike
  showed full automation is achievable, so settling for manual is strictly worse.
- **D — Root path (rejected).** Narrow to rooted devices; doesn't serve the goal.

## The design

### Track 1 — Automatic re-arm

**1. Stop forgetting the key (the enabling change).**
`OwnShell.borrow(code, use)` currently always runs `key.forget()` in a `finally`.
Split the lifecycle so a *successful* setup keeps the key, and `forget()` is
called only on failure or on an explicit "remove setup" action.

- `AdbKey.create()` already persists to the keystore; add `AdbKey.load()` that
  reopens the existing alias (returns null if absent), and keep `forget()` for
  teardown.
- The key is the app's standing adb identity. Treat its presence as "setup done."

**2. Add a pairing-free reconnect to `OwnShell`.**
Today only `borrow` exists, and it always pairs. Add:

```
suspend fun reconnect(use: suspend (Shell) -> Boolean): Pairing
```

It loads the kept key (if none → a `NeedsSetup`-like result), port-scans the adb
range over loopback (`openPorts` + `isAdb`, already present), builds the same
`Shell { … run(port, command, key) }` borrow uses, and runs `use`. No pairing
packets, no code. Returns `DebuggingOff` when no adb port is found (so the UI can
say "turn wireless debugging back on") and `Refused` if the kept key is no longer
trusted (→ fall back to re-pair).

**3. Re-arm triggers.**
A single idempotent "ensure the server is up" entry point, called from:

- **`BOOT_COMPLETED`** — the receiver already exists in `SafetyNetService`
  (it also handles `MY_PACKAGE_REPLACED`). On boot, if the key exists and the
  server binder is dead, call `reconnect { launchCommand() }`. Note this fires
  **after first unlock** (not `LOCKED_BOOT_COMPLETED`): both the keystore key and
  the APK path (`sourceDir` / `pm path`, under encrypted `/data`) are only
  available post-unlock. That is fine — the user unlocks to use the phone — so do
  **not** make this direct-boot-aware.
- **App open / resume** and **when a switch finds the server dead**
  (`ServerState.NeedsSetup` while a key exists) — same entry point.

`reconnect` is a no-op when the server is already alive (`ServerReceiver` holds a
live binder), matching the existing "ignore a push it already has" behaviour.

**4. State and fallback.**
`ServerState` gains the distinction the UI needs: *paired-but-server-down*
(re-armable automatically) vs *not-set-up* (needs the full flow). When `reconnect`
returns `DebuggingOff`, surface "Wireless debugging got turned off — turn it back
on" rather than the full setup. When it returns `Refused` (pairing gone), fall
back to the existing pairing flow.

### Track 2 — Reflect the real mode (changes made outside the app)

The app must not show a stale mode after the system or another app changes it.

- **When the server is alive:** re-read the allowed types
  (`get-allowed-network-types-for-users`, already in `NetworkMode`) on app
  resume and on a light interval while the home UI / tile is visible, and
  reconcile the shown mode to what the phone actually has.
- **Live network display:** register a `TelephonyCallback`
  (`onDisplayInfoChanged`) for the active NR/LTE indicator so the badge updates
  even without a server and even when the change came from elsewhere.
- **When the server is dead:** the app cannot read the privileged *setting*, only
  what the phone is *using* (public API). Show the live network and a clear
  "not armed" state rather than a stale selected-mode claim.

### Security trade (decided, overridable)

Keeping the key makes the app able to run shell commands as uid 2000 over loopback
**at any time** wireless debugging is on — not only during setup. Decided approach:

- Key stays in `AndroidKeyStore`, non-exportable, loopback-only (unchanged from
  today's storage; only its lifetime changes).
- This is a smaller, better-understood surface than the external Shizuku app it
  replaced, and strictly local. It is disclosed in setup copy ("Stay 5G keeps a
  key so it can re-arm itself after a restart; remove it anytime").
- Provide an explicit **"Remove one-tap"** action that calls `forget()` and clears
  server state, so the user can drop the standing credential on demand. Note this
  removes the app's own key only; Android still lists the orphaned paired entry
  under Wireless debugging → the removal copy should say to forget it there too.

My call: persist the key (the goal is impossible without it). The reviewer/user
may veto; if vetoed, the fallback is Approach C (manual re-arm), not accessibility.

### UX notes

- Setup copy changes from "stays until you restart your phone" to "re-arms itself
  after a restart, as long as Wireless debugging stays on."
- Detect wireless-debugging-off on re-arm and guide the one toggle, not a re-pair.
- On OEMs where wireless debugging does not persist, the first failed auto-re-arm
  explains it and offers the normal setup — no silent breakage.

## What's left to the builder

- Exact `ServerState` enum shape and the home/tile copy for the new states.
- Whether the re-arm entry point lives in `SafetyNetService`, `SelfHostedShell`,
  or a small new `ReArm` coordinator — builder's call; keep it one place.
- `TelephonyCallback` wiring and the resume/interval cadence for the mode re-read.
- Teardown ("Remove one-tap") placement in the About/Setup screen.

## Verification plan (first tests to write, TDD)

1. **The decisive unproven link:** a kept key reconnects to adbd over loopback
   **after a reboot without re-pairing.** Prove on the Pixel 8a (and the API 37
   emulator). If this fails, the whole approach fails fast — write it first.
2. Re-arm is a no-op when the server is already alive.
3. `reconnect` returns `DebuggingOff` when wireless debugging is off, `Refused`
   when the pairing is gone, and drives the right UI in each case.
4. Mode re-read reconciles the UI after an external change (set the mode by shell,
   confirm the app's shown mode follows).
5. End-to-end on a SIM device: reboot → Wi-Fi connects → server re-arms → Wi-Fi off →
   5G-only switch runs. (The Pixel has no SIM; needs the S24/S25 or Pixel 7.)

## Out of scope / follow-up

- Broadening device reach with other grant transports (LADB/OTG/WebADB).
- Deeper OEM-persistence handling beyond detect-and-fall-back.
