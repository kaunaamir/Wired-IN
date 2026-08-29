# WIRED IN — Theft Protection

A real, offline, on-device Android anti-pickpocket app that uses a paired TWS earbud as a
Bluetooth proximity anchor for the phone, plus a "Find My Earbud" locator.

## 1. Architecture

```
bluetooth/    SignalSource interface + ConnectedBluetoothSignalSource (GATT readRssi),
              BleScanSignalSource (passive scan RSSI), UnsupportedSignalSource,
              SignalSourceSelector (tries GATT → BLE scan → unsupported, never fakes data),
              BluetoothRepository (bonded/connected device discovery via public APIs).
signal/       SignalProcessor (outlier rejection + rolling median + EMA + trend/variance),
              SignalMapper (RSSI → %, quality label, approximate distance).
calibration/  CalibrationEngine — learns a device-pair-specific baseline + natural variance.
proximity/    ProximityEngine — sustained-separation confidence score (0..1), trend + noise aware.
protection/   ProtectionState + ProtectionStateMachine — persistence/hysteresis-driven state machine.
alarm/        AntiTheftAlarmManager — STREAM_ALARM tone + vibration, independent of UI.
findmyearbud/ FindMyEarbudEngine — continuous hotter/colder beep guidance.
persistence/  AppPreferences — DataStore (selected device, calibration, protection flag).
service/      ProtectionForegroundService (owns the entire monitoring pipeline + notification),
              ProtectionServiceBus (StateFlow bridge to UI), BootCompletedReceiver.
ui/           MainViewModel + MainScreen + Compose components reproducing the reference UI.
```

Each layer only talks to the layer below through an interface (`SignalSource`, `AppPreferences`,
`ProtectionServiceBus`), so a class doesn't reach across the architecture — e.g. the proximity
engine has no idea RSSI came from BLE scanning vs. GATT.

## 2. How Bluetooth information is obtained

Only public Android APIs are used — no reflection, no hidden APIs, no root:

- **Device discovery**: `BluetoothAdapter.bondedDevices` (paired audio devices, filtered by
  `BluetoothClass.Device.Major.AUDIO_VIDEO`) and `BluetoothProfile.ServiceListener` on the
  `A2DP` profile to find what's actually connected right now.
- **Live RSSI, preferred path**: `BluetoothGatt.connectGatt(..., TRANSPORT_LE)` +
  `BluetoothGatt.readRssi()`, polled periodically. This only succeeds if the earbud accepts a
  BLE GATT connection (many TWS models expose one for companion-app / battery-level use even
  though audio itself runs over Classic).
- **Live RSSI, fallback path**: `BluetoothLeScanner.startScan()` filtered to the target MAC,
  reading `ScanResult.rssi` from advertisement packets — works even without any GATT link, as
  long as the earbud is advertising.
- **Honest fallback**: if neither works, `UnsupportedSignalSource` is used. It emits nothing.
  The UI shows "Unavailable" / "Live signal unsupported for this device" — no invented values.

`SignalSourceSelector` automatically probes GATT first, falls back to BLE scan after a timeout
with no samples, then falls back to "unsupported." Which mechanism is active is exposed for
diagnostics.

## 3. RSSI filtering

`SignalProcessor` per sample:
1. Rejects samples that deviate by more than 20 dB from the current rolling median (damped,
   not permanently discarded — a real sustained shift still gets through).
2. Computes a rolling median over the last 5 samples (kills single-sample spikes).
3. Applies an EMA (α = 0.25) over the median stream (smooths remaining jitter).
4. Tracks short-term trend (EMA now vs. EMA ~8s ago) and recent variance, both consumed by the
   proximity engine.

## 4. Calibration

On first protection-enable for a device (`CalibrationEngine`): collects ≥12 filtered samples,
computes mean + standard deviation, re-filters outliers beyond 2.5σ, and finalizes a
`CalibrationData(baselineRssi, normalStdDeviation, ...)` unique to that phone/earbud pair.
Persisted via DataStore so recalibration isn't needed every session.

## 5. Theft detection

`ProximityEngine.evaluate()` computes a normalized deviation from baseline (divided by the
pair's own tolerance band, so naturally-noisy pairs need proportionally more drop), then raises
a smoothed `separationConfidence` (0..1) only when deviation is large AND the short-term trend
confirms worsening; noisy periods (high recent variance) damp how fast confidence can rise.
Confidence falls faster than it rises on recovery. Disconnection escalates confidence over the
grace period, more so if there was already deterioration beforehand.

## 6. Protection state machine

`ProtectionStateMachine` maps confidence → IDLE / CALIBRATING / PROTECTED /
POSSIBLE_SEPARATION / WARNING / SUSPICIOUS / ALARM / DISCONNECTED / UNSUPPORTED / ERROR, using:
- **Persistence**: a target state must be requested repeatedly across ≥2.5s (1.25s for ALARM)
  before it commits — a single spike can't jump straight to a high state.
- **Hysteresis**: de-escalating requires confidence to drop a further margin below the
  escalation threshold, preventing flicker at the boundary.
- **Disconnect grace period** (6s) before a disconnect alone is treated as evidence.

## 7. Background monitoring

Everything (Bluetooth I/O, filtering, calibration, proximity, state machine, alarm) runs inside
`ProtectionForegroundService`, never in the Activity/Compose layer. The service publishes state
via `ProtectionServiceBus` (a `StateFlow`), which the UI merely observes. The service keeps a
low-importance ongoing notification while protection or Find My Earbud is active, and
self-stops ~5s after both become idle (foreground-service-usage friendly). `BootCompletedReceiver`
restarts it after reboot only if protection was actually enabled before.

## 8. Alarm

`AntiTheftAlarmManager` uses `ToneGenerator(AudioManager.STREAM_ALARM, ...)` plus device
vibration, on a loop, owned by the service — independent of any Activity, so it keeps playing
with the screen off/locked, subject to normal Android audio/DND behavior (this app does not
attempt to bypass system restrictions).

## 9. Find My Earbud

`FindMyEarbudEngine` maps the live filtered RSSI (plus its short-term trend, for a "getting
warmer/colder" cue) to a smoothed 0..1 proximity score, which continuously adjusts beep
interval (≈1.8s far → ≈0.18s very close) and duration via `ToneGenerator(STREAM_MUSIC, ...)`
from the phone speaker. Stops instantly and releases the tone generator when the user taps stop.

## 10. Required permissions

- `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (API 31+) / `BLUETOOTH`, `BLUETOOTH_ADMIN` (≤30)
- `ACCESS_FINE_LOCATION` (only actually needed pre-31 for BLE scan results)
- `POST_NOTIFICATIONS` (API 33+, for the foreground-service notification)
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`
- `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `VIBRATE`, `MODIFY_AUDIO_SETTINGS`

## 11. Known limitations

- Classic-audio-only TWS with no BLE GATT server and no BLE advertisements cannot provide live
  RSSI through any public API — the app reports this honestly (`UNSUPPORTED`) rather than faking it.
- RSSI-to-distance is a coarse log-distance approximation, heavily affected by body-blocking,
  orientation, and radio hardware — treated purely as an approximation, and the theft logic
  relies on *relative* deviation from a learned baseline, not absolute distance.
- Aggressive OEM battery optimization (e.g. some Chinese Android skins) can still kill
  foreground services despite following all documented APIs; this is a platform-level
  limitation this app cannot fully guarantee against.

## 12. Build & install on a physical device

1. Open the `WiredIn/` folder in Android Studio (Jellyfish+ recommended).
2. Let Gradle sync (requires network access to `google()`/`mavenCentral()`, not available in
   this sandbox — sync will complete normally on a machine with normal internet access).
3. Connect a physical Android phone (API 26+) via USB with Developer Options + USB debugging on.
4. Run the `app` configuration onto the device (Bluetooth doesn't work in the emulator).
5. Grant Bluetooth/notification permissions when prompted.

## 13. Testing with a real TWS

1. Pair your earbuds with the phone in Android Bluetooth settings first (must show as bonded).
2. Open WIRED IN — it auto-selects the first connected A2DP audio device, or tap the device
   pill to choose manually from bonded audio devices.
3. Toggle the pixel switch to ENABLED — the app calibrates for a few seconds (keep the phone
   near the earbuds), then enters PROTECTED.
4. Walk away slowly with the earbuds left behind — watch the gauge/status escalate through
   POSSIBLE_SEPARATION → WARNING → SUSPICIOUS → ALARM if separation is sustained.
5. Tap "Find My Earbud" and walk around — the beep should speed up/slow down as you get
   closer/farther.

Run unit tests with `./gradlew testDebugUnitTest` (signal filtering, proximity confidence, and
state-machine persistence/hysteresis are covered under `app/src/test`).
