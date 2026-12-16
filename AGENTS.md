# Evans-HAKiosk – project brief

## Goal
Native Android app (Kotlin) that turns an Amazon Fire tablet into a locked-down,
low-power Home Assistant wall panel. Sideloaded via ADB; no Google Play services,
Firebase, analytics, or cloud accounts.

## Tech stack
- **Language:** Kotlin 1.x, Views (no Compose)
- **API:** minSdk 28, targetSdk 34, compileSdk 35
- **Camera:** CameraX 1.4.1 (camera2 API, no Play Services dependency)
- **MQTT:** Eclipse Paho 1.2.5
- **Security:** Android Keystore-backed EncryptedSharedPreferences
- **Build:** Gradle 8.9, Kotlin DSL, single `app` module
- **Package:** `com.evans.hakiosk` (permanent; cannot change without removing device owner)
- **Display name:** `Evans-HAKiosk`

## Folder layout
```
app/src/main/java/com/evans/hakiosk/
  MainActivity.kt        – WebView dashboard, PIN Settings, setup
  PanelService.kt        – MQTT foreground service, commands, state
  MotionService.kt       – CameraX foreground service, motion detection
  KioskApp.kt            – Application class, crash handler, boot receiver
  KioskPolicy.kt         – Device admin / device owner policy helpers
  ScreenController.kt    – Wake/dim/off lifecycle
  Config.kt              – EncryptedSharedPreferences, identity
  EscapeGesture.kt       – 5-tap corner gesture detection
  MotionDiff.kt          – Luma difference motion algorithm
  DashboardViews.kt      – HA Lovelace view parsing
  DisplayUrls.kt         – URL mode flag handling
  MqttConnection.kt      – Paho client, reconnect, state cache
  MqttDiscovery.kt       – HA MQTT discovery config publisher
  MqttIdentity.kt        – device_id, name, topic prefix
  MqttStateCache.kt      – Cached states for discovery replay
  MqttAlarms.kt          – Alarm-based reconnect backoff
  UpdateManager.kt       – GitHub releases update check/install
  UpdateHttp.kt          – APK download, certificate verification
   PanelDiagnostics.kt    – Log rotation, export
   MqttLogExport.kt       – Chunked MQTT log export with SHA-256 integrity and password redaction
   Security.kt            – PIN hash, PBKDF2, network security
   app/src/test/java/com/evans/hakiosk/MqttLogExportTest.kt – Tests for chunking, redaction, rate limiting
   SettingsLayout.kt      – PIN Settings UI sections
   SettingsExport.kt      – Quick setup: AES-256-GCM encrypt/decrypt, deflate, EHK1 payload
   SettingsShareActivity.kt – QR display, setup code, save/share buttons
   SettingsImportActivity.kt – QR scan, file pick, code entry, summary, apply
   Release.kt             – Build metadata
res/
  values/arrays.xml      – Amazon overlay packages to hide
  xml/                   – network_security_config, device_admin, file_paths
```

## Build
```sh
# Debug
./gradlew assembleDebug
# Release (requires keystore.properties)
./gradlew assembleRelease
# Full check
./gradlew testDebugUnitTest lintDebug assembleDebug
```
The project is accessed via mapped drive Z:\ (UNC: \\192.168.4.229\html\!HA Addons\Evans-HAKiosk). Use `Z:\` for all commands; no `pushd` needed. `core.fileMode` is set to false in this repo.
Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
Release APK: `app/build/outputs/apk/release/app-release.apk`

## Release process
1. Ensure `keystore.properties` points to the production `release.jks`.
2. Run `./gradlew assembleRelease`.
3. Run `.\scripts\Prepare-Update.ps1 -Variant Release -ReleaseNotesFile .\release-notes.md`
   – or create the folder manually with the files below.
4. Publish to https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/new
   – tag `v1.0.<versionCode>`, attach APK + latest.json + checksum.
5. Verify `latest.json` is publicly downloadable.

Release bundle folder (`build/updates/release/<versionCode>/`) contains:
- `Evans-HAKiosk.apk`
- `Evans-HAKiosk.apk.sha256`
- `latest.json` (versionCode, versionName, apkUrl, releaseNotes)
- `release-notes.md`
- `release-instructions.txt`
- `install-instructions.txt`

## Rules and constraints
- **Never** use Firebase, Play Services, ML Kit, or cloud analytics.
- **Never** store HA passwords in code, prefs, or logs. HA login lives in WebView cookies only.
- **Always** sign releases with the same keystore; key rotation breaks in-place updates.
- **Always** use `adb install -r` to preserve encrypted settings and device identity.
- `versionCode` advances automatically via Gradle (persistent counter + time-based minimum).
- `keystore.properties`, `release.jks`, `local.properties`, and build products are gitignored.
- CameraX `bindToLifecycle` is internal in 1.4.1; use reflection with `UseCase[]` array class.
- Fire OS may defer alarms in Doze, block background service starts, and reject some DPM policies.
- Log all Fire OS policy results; firmware may silently ignore them.
- Device admin required for true screen-off; basic mode uses screen pinning with confirmation.
- PIN: PBKDF2-HMAC-SHA256, 120k iterations, random salt. 5 wrong attempts → 5-minute lockout.
- PIN recovery via ADB only: `adb shell am broadcast -n com.evans.hakiosk/.RecoveryReceiver -a com.evans.hakiosk.RESET_PIN --es pin 987654`
- MQTT discovery topics use `evans_hakiosk/<device_id>/` prefix; entity unique IDs contain device_id.
- Two tablets with the same name must still work (unique IDs differ).
- Quick setup: `EHK1:` + base64url(salt|iv|ciphertext). AES-256-GCM + PBKDF2 (200k iterations, 16-byte salt). Key derived from 6-digit setup code. Deflate-compress JSON before encryption.

## Key ADB commands
```sh
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell dpm set-device-owner com.evans.hakiosk/.AdminReceiver
adb shell dpm list-owners
adb logcat -s Evans-HAKiosk
adb shell am broadcast -n com.evans.hakiosk/.RecoveryReceiver -a com.evans.hakiosk.RESET_PIN --es pin 987654
```

## Headless setup
```sh
adb shell "am start -n com.evans.hakiosk/.MainActivity --es config_json '{\"dashboard\":\"http://homeassistant.local:8123\",\"mqttHost\":\"192.168.4.10\",\"mqttPort\":1883,\"mqttUser\":\"user\",\"mqttPassword\":\"pass\",\"pin\":\"987654\",\"idleSeconds\":60}'"
```

## Build archive
- Root: `build/updates/`
- Channels: `debug/` and `release/`
- Folder name: versionCode (e.g. `1028775`)
- Contents: APK, SHA256, latest.json, release-notes.md, release-instructions.txt, install-instructions.txt, BUILD_INFO.md
- Debug policy: archive builds that are installed on a device, shared, or asked for by the user
- Build archive survives `gradlew clean` (root project has no clean task; only `:app:clean` exists); never delete `build/` by hand

## Gotchas
- Root project has **no** `clean` task (`task 'clean' not found in root project 'Evans-HAKiosk'`). Only `:app:clean` exists. `build/updates/` survives clean.
- `scripts/check.sh` requires Git Bash on Windows; do not run via PowerShell or cmd directly.
- All Evans-HAKiosk-Updates repo tags currently point to a single commit (`938c39c`); verify tag-to-commit mapping before trusting release provenance.
- Open the project via mapped drive `Z:\`, not the UNC path `\\192.168.4.229\html\!HA Addons\Evans-HAKiosk`. Gradle/Java tools may fail on UNC paths.
- `core.fileMode` is set to false in this repo; do **not** rely on `git update-index --chmod=+x` for exec bits — use it explicitly when adding new executable scripts (`git update-index --chmod=+x <file>`).
- Never use `git reset --hard` in this repo. It has been used to rewrite shared history; always ask before force operations.

## Key ADB commands
