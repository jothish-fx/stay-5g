# Automatic One-Tap Re-arm Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One-tap switching survives reboots automatically — keep the adb key, reconnect over loopback, and relaunch the uid-2000 server on boot — and the app reflects the real selected mode even when it changes outside the app.

**Architecture:** The adb key already lives in `AndroidKeyStore` (alias `adb`); today `OwnShell.borrow` deletes it after launching the server. Stop deleting it on success, add a pairing-free `reconnect()` that loads the kept key and port-scans loopback for adbd, and call it from the existing `BOOT_COMPLETED` receiver and on app resume. Track 2 re-reads the allowed network types through the live server to reconcile the shown mode.

**Tech Stack:** Kotlin, Android (minSdk 29 / targetSdk 37), Compose, Gradle 9.x. JUnit4 unit tests under `*/src/test/` with a `FakeAdbd` test double.

**Spec:** docs/superpowers/specs/2026-12-29-auto-rearm-design.md

## Global Constraints

- Self-pair path requires API 31+ (`OwnShell.ofThisPhone()` returns null below S). Do not change this floor; the Computer one-liner path stays for older devices.
- The adb key is non-exportable and stays in `AndroidKeyStore` under alias `adb`. "Persist" means not deleting the alias — never export, copy, or move the key.
- Every socket is loopback (`127.0.0.1`) via `connectToThisPhone`. Nothing leaves the phone.
- Re-arm on boot runs **after first unlock** (`BOOT_COMPLETED`, not `LOCKED_BOOT_COMPLETED`); the keystore key and APK path are unavailable before unlock. Do not make it direct-boot-aware.
- Setup success keeps the key; failure and explicit "Remove one-tap" forget it.
- Switch-command strings (`cmd phone set/get-allowed-network-types-for-users -s $slot`) and success token ("completed") are unchanged.

## Review Focus

- **Kept key no longer trusted** (user removed the pairing in Android settings): `reconnect` must not hang or loop — it returns a result that drives the full re-pair flow. Covered in Task 2.
- **Wireless debugging turned off** after setup: `reconnect` finds no adb port and returns a "turn it back on" result, not a generic failure. Covered in Task 2.
- **Re-arm racing a live server** (boot receiver fires while server already up): re-arm is a no-op when the binder is alive. Covered in Task 3.
- **External mode change while app is backgrounded**: on resume the shown mode reconciles to the phone's real allowed types. Covered in Task 5.
- **Re-arm with no key** (fresh install, never set up): the entry point does nothing and shows normal setup, never calls adbd. Covered in Task 3.

---

### Task 1: Persist the key — `AdbKey.load()` + keep-on-success

**Files:**
- Modify: `network/src/main/kotlin/fx/stay5g/network/adb/AdbKey.kt` (add `load()` beside `create()`)
- Modify: `network/src/main/kotlin/fx/stay5g/network/adb/OwnShell.kt:56-82` (`borrow` — forget only on failure)
- Test: `network/src/test/kotlin/fx/stay5g/network/adb/AdbKeyTest.kt`, `network/src/test/kotlin/fx/stay5g/network/adb/OwnShellTest.kt`

**Interfaces:**
- Consumes: `AdbKey.create()` (keystore alias `adb`, returns `AdbKey(cert, key, forget)`), `OwnShell(makeKey, exportKey, openPorts)`, `Pairing.Done`.
- Produces: `AdbKey.load(): AdbKey?` (reopens alias `adb`, null if absent). `OwnShell.borrow` keeps the key when `use` returns true, forgets it when `use` returns false or pairing fails.

- [ ] **Step 1: Write the failing test for `load()` round-trip**

In `AdbKeyTest.kt`:
```kotlin
@Test fun loadReturnsNullBeforeCreate()   // load() == null on empty keystore
@Test fun loadReopensCreatedKey()          // create(); load()!!.publicKey() == created.publicKey()
@Test fun forgetThenLoadReturnsNull()      // create().forget(); load() == null
```
Use the same in-memory/Robolectric keystore setup the existing `AdbKeyTest` uses.

- [ ] **Step 2: Run tests, verify they fail** — Run: `./gradlew :network:testDebugUnitTest --tests '*AdbKeyTest'`. Expected: FAIL (`load` unresolved).

- [ ] **Step 3: Implement `AdbKey.load()`** in `AdbKey.kt` companion: open `KeyStore.getInstance(KEYSTORE)`, if `containsAlias(ALIAS)` return `AdbKey(cert, key) { store.deleteEntry(ALIAS) }`, else null. Mirror `create()`'s construction.

- [ ] **Step 4: Write the failing test for keep-on-success** in `OwnShellTest.kt`:
```kotlin
@Test fun successfulBorrowKeepsKey()   // borrow("123456"){true}; assertEquals(0, forgotten)
@Test fun failedBorrowForgetsKey()     // borrow("123456"){false}; assertEquals(1, forgotten)
```
The harness already counts `forgotten` via `testKey { forgotten++ }`.

- [ ] **Step 5: Run, verify fail** — Expected: `successfulBorrowKeepsKey` FAILS (today always forgets).

- [ ] **Step 6: Change `borrow`** so the `finally { key.forget() }` becomes: forget only when the pairing result is not `Done`/`use` returned false. Keep the key on success.

- [ ] **Step 7: Run both suites, verify pass** — Run: `./gradlew :network:testDebugUnitTest --tests '*AdbKeyTest' --tests '*OwnShellTest'`. Expected: PASS.

- [ ] **Step 8: Commit** — `git add` the two source + two test files; `git commit -m "feat(adb): persist the adb key after successful setup"`.

---

### Task 2: Pairing-free `OwnShell.reconnect()`

**Files:**
- Modify: `network/src/main/kotlin/fx/stay5g/network/adb/OwnShell.kt`
- Test: `network/src/test/kotlin/fx/stay5g/network/adb/OwnShellTest.kt` (reuse `FakeAdbd`)

**Interfaces:**
- Consumes: `AdbKey.load()` (Task 1), `openPorts` (injected port list), the existing `run(port, command, key)`/`isAdb(port)` internals `borrow` already uses, `Pairing.Done`, `Pairing.DebuggingOff`, `Pairing.Failed`.
- Produces: `suspend fun reconnect(use: suspend (Shell) -> Boolean): Pairing`. Returns `Done` when a kept key connects and `use` succeeds; `DebuggingOff` when no adb port is open; `Failed` when a key exists but adbd refuses it (→ caller falls back to pairing) or no key is kept.

- [ ] **Step 1: Write the failing tests** in `OwnShellTest.kt` (model on the existing `borrow` tests + `FakeAdbd`):
```kotlin
@Test fun reconnectRunsWithoutPairing()   // kept key + FakeAdbd on a port; reconnect{it.run("x")} == Done, no pairing packets
@Test fun reconnectDebuggingOff()         // openPorts empty → DebuggingOff
@Test fun reconnectNoKey()                // makeKey/load gives null → Failed, use never called
```
Reuse `exportTestKey` so a "kept" key is present; assert `FakeAdbd` saw a connect but no pair exchange.

- [ ] **Step 2: Run, verify fail** — Run: `./gradlew :network:testDebugUnitTest --tests '*OwnShellTest'`. Expected: FAIL (`reconnect` unresolved).

- [ ] **Step 3: Implement `reconnect`** — load the kept key (null → `Failed`); if `openPorts()` finds no `isAdb` port → `DebuggingOff`; else build the same `Shell { run(port, command, key) }` that `borrow` builds (no pair step) and return `Done`/`Failed` from `use`. No `key.forget()` here.

- [ ] **Step 4: Run, verify pass** — Expected: PASS.

- [ ] **Step 5: Commit** — `git commit -m "feat(adb): add pairing-free reconnect over loopback"`.

---

### Task 3: Re-arm entry point + boot/resume triggers

**Files:**
- Modify: `app/src/main/kotlin/fx/stay5g/app/Phone.kt` (add `reArm()`, reuse `startServer`)
- Modify: `app/src/main/kotlin/fx/stay5g/app/SafetyNetService.kt` (call `reArm()` on `ACTION_BOOT_COMPLETED`)
- Modify: the Phone/home resume path (app `onResume` or the home VM init that already reads `server`)
- Test: `app/src/test/kotlin/fx/stay5g/app/` (new `PhoneReArmTest` or nearest existing Phone test)

**Interfaces:**
- Consumes: `OwnShell.reconnect` (Task 2), `shell.state` (`StateFlow<ServerState>`), `startServer(paired)` (already launches + waits for `Ready`).
- Produces: `suspend fun Phone.reArm(): Boolean` — no-op returning true when `shell.state.value == Ready`; else `ownShell?.reconnect(::startServer) == Pairing.Done`. Safe to call when `ownShell` is null (returns false) or no key is kept.

- [ ] **Step 1: Write the failing tests**:
```kotlin
@Test fun reArmNoOpWhenServerAlive()   // state Ready → reconnect never called, returns true
@Test fun reArmReconnectsWhenDown()    // state NeedsSetup + key present → reconnect called, server launched
@Test fun reArmDoesNothingWithoutKey() // reconnect returns Failed → no server launch, returns false
```
Inject a fake `OwnShell`/`SelfHostedShell` seam as the existing Phone tests do.

- [ ] **Step 2: Run, verify fail** — Run: `./gradlew :app:testDebugUnitTest --tests '*ReArm*'`. Expected: FAIL.

- [ ] **Step 3: Implement `reArm()`** in `Phone.kt` guarding on `shell.state.value`. Call it from `SafetyNetService`'s `ACTION_BOOT_COMPLETED` branch (`scope.launch { phone.reArm() }`) and from the resume path. Idempotent — relies on the `Ready` guard, not a lock.

- [ ] **Step 4: Run, verify pass** — Expected: PASS.

- [ ] **Step 5: Commit** — `git commit -m "feat: re-arm the server on boot and resume"`.

---

### Task 4: State + fallback UX

**Files:**
- Modify: `network/.../selfhost/SelfHostedShell.kt` (surface whether a key is kept) and/or `app/.../Phone.kt`
- Modify: the home/setup state + copy (home VM/state, `strings.xml`)
- Test: the home/setup VM test that already asserts `Notice`/`ServerState` → UI

**Interfaces:**
- Consumes: `AdbKey.load() != null` (key kept), `reconnect` results `DebuggingOff`/`Failed`, `ServerState.{Ready,NeedsSetup,Unsupported}`.
- Produces: a UI distinction — *armed and ready*, *paired-but-down (auto re-arming)*, *wireless debugging off (one toggle)*, *not set up (full flow)* — driven by server state + key presence, not a new network call on every recomposition.

- [ ] **Step 1: Write the failing VM/state tests** — one per state: key present + `NeedsSetup` → "re-arming", `DebuggingOff` → "turn Wireless debugging back on", no key → full setup. Assert the shown copy/notice, not internals.

- [ ] **Step 2: Run, verify fail** — Run: `./gradlew :app:testDebugUnitTest --tests '*<home/setup VM>*'`. Expected: FAIL.

- [ ] **Step 3: Implement** the state mapping (derive from `ServerState` + a `hasKey` boolean the Phone exposes) and add the strings. Keep it a boolean, not a new `ServerState` value, unless a test forces otherwise.

- [ ] **Step 4: Run, verify pass** — Expected: PASS.

- [ ] **Step 5: Commit** — `git commit -m "feat: reflect re-armable vs needs-setup states"`.

---

### Task 5: Reflect the real mode on resume (Track 2)

**Files:**
- Modify: the home VM that owns the shown mode; reuse `NetworkMode.read(slot)`
- Test: the home VM test

**Interfaces:**
- Consumes: `NetworkMode.read(slot): NetworkTypes?` (runs `cmd phone get-allowed-network-types-for-users`), `shell.state` (only read when `Ready`).
- Produces: on resume (and a light interval while visible) the shown mode reconciles to `read(slot)`; when the server is down, show the live network + "not armed" rather than a stale selected-mode claim.

- [ ] **Step 1: Write the failing test** — set the phone's allowed types to NR via a fake shell, trigger resume, assert the VM's shown mode becomes 5G-only; set to everything, resume, assert it follows.

- [ ] **Step 2: Run, verify fail** — Run: `./gradlew :app:testDebugUnitTest --tests '*<home VM>*'`. Expected: FAIL.

- [ ] **Step 3: Implement** the resume re-read: when `state == Ready`, call `read(slot)` and update the shown mode; guard against a dead server.

- [ ] **Step 4: Run, verify pass** — Expected: PASS.

- [ ] **Step 5: Commit** — `git commit -m "feat: reconcile shown mode with the phone's real allowed types"`.

---

### Task 6: Live network badge via `TelephonyCallback` (Track 2)

**Files:**
- Modify: the component that shows the NR/LTE badge (likely `PhoneConnection`/home state)
- Test: the nearest VM/connection test

**Interfaces:**
- Consumes: `TelephonyManager.registerTelephonyCallback` with a `TelephonyCallback.DisplayInfoListener` (`onDisplayInfoChanged`). Public API — works with no server and reflects external changes.
- Produces: a live NR/LTE indicator that updates from the callback, unregistered with lifecycle.

- [ ] **Step 1: Write the failing test** — feed a fake display-info change (NR connected) and assert the badge state updates; feed LTE and assert it changes back.

- [ ] **Step 2: Run, verify fail** — Run: `./gradlew :app:testDebugUnitTest --tests '*<badge/connection>*'`. Expected: FAIL.

- [ ] **Step 3: Implement** the callback registration (hoist the registration behind a small injectable so the test drives it) and map `onDisplayInfoChanged` to the badge state. Unregister on teardown.

- [ ] **Step 4: Run, verify pass** — Expected: PASS.

- [ ] **Step 5: Commit** — `git commit -m "feat: live NR/LTE badge via TelephonyCallback"`.

---

## Out of scope / follow-up

- "Remove one-tap" teardown action (`forget()` + clear server state) and its copy — the design calls for it; add it as a small follow-up unless the reviewer flags it as required for shipping.
- On-device proof that a kept key reconnects to adbd **after a reboot** without re-pairing (the one unproven link). Verify manually on the Pixel 8a + API 37 emulator before merge — it is not a unit test.
- Broader device-reach transports (LADB/OTG/WebADB) and deeper OEM-persistence handling.
