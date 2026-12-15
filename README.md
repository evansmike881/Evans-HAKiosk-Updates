# Evans-HAKiosk

Native Kotlin Home Assistant wall panel for Amazon Fire OS 8 / Android 11. Package ID **`com.evans.hakiosk`** is permanent. One app module, Views, minSdk 28, targetSdk 34, compileSdk 35. No Play services, Firebase, analytics, cloud account, or image transmission. AndroidX CameraX uses the Android camera2 API; it does not require Google Play services.

## Build

Install JDK 17 or 21 and Android SDK platform 35 + build-tools 34.0.0. Set `ANDROID_HOME` or create an untracked `local.properties` with `sdk.dir=...`. Android Studio's bundled JDK 21 works. From this directory:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
# Windows: .\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

On a Windows network share, use `pushd "\\192.168.4.229\html\!HA Addons\Evans-HAKiosk"` in Command Prompt before running `gradlew.bat`. Or pass `-p` with the absolute project path. The wrapper is pinned to Gradle 8.9 with its published distribution SHA-256.

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. Debug builds use the local Android debug key; use a release key **before** deploying as device owner. A different computer's debug key usually cannot update that installation.

### Dashboard addresses

HTTP dashboard URLs support any hostname or IP address configured in Settings, without rebuilding. The network security policy permits cleartext HTTP globally so LAN addresses, redirects and HTTP resources can load. HTTPS certificate validation, non-web URL rejection and HTTPS-only app updates remain enabled. Home Assistant login stays in WebView cookies.

### Release signing and versions

Generate a key once, back it up securely, and keep it for every update:

```sh
keytool -genkeypair -keystore release.jks -alias evans-hakiosk -keyalg RSA -keysize 3072 -validity 10000
```

Copy `keystore.properties.example` to `keystore.properties`, fill in the passwords/path, then:

```sh
./gradlew testDebugUnitTest lintDebug assembleRelease
```

`keystore.properties`, key files, SDK paths and build products are gitignored. Release packaging fails without signing properties. Release APK: `app/build/outputs/apk/release/app-release.apk`.

`versionCode` advances on each Gradle configuration, using the larger of a persistent build-machine counter + 1 and minutes since 2025-01-01 UTC. `versionName` is `1.0.<code>`. Preserve untracked `version-counter.properties` on your release builder, use one release builder, and do not run simultaneous builds in the same checkout. The generated APK metadata contains the exact code. Do not delete the counter to roll back a release. A check/clean invocation may also consume a version number; gaps are harmless.

## Install and first launch

**Basic, no PC:** host/share the release APK, download using Silk, allow installation from that browser in Fire settings, and open Evans-HAKiosk. First run shows setup before pinning. Enter a device name (for example Kitchen), dashboard URL, MQTT broker/credentials, PIN twice, and idle timeout. Both the dashboard main document (including HA's login page) and an authenticated MQTT connection must succeed before configuration is saved. This confirms reachability, not that the user is logged in to HA or that broker publish ACLs are correct. Complete HA login in the WebView after setup.

**Device admin, no PC:** tap **Enable screen control**, accept the system administrator prompt, then complete setup. Admin enables true screen-off via `lockNow()`. It does not provide full lockdown. Basic/admin uses Android screen pinning and requires the platform confirmation; system unpin gestures can still escape it. Those gestures are controlled by Fire OS.

By default the dashboard enters idle with a non-interactive black dim overlay. Touch wakes it; all touches, including wake and escape taps, also reach the dashboard. **Off** mode requires admin; touch cannot wake a physically off display. Use HA, camera motion, or the power button. Off without admin falls back to dim and logs the reason.

**ADB terminal install:** enable Developer Options on the tablet (tap Serial Number seven times under Device Options/About), enable USB debugging, connect a data-capable USB cable, and accept the tablet's trust prompt:

```sh
adb devices
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.evans.hakiosk/.Launcher
```

`-r` preserves encrypted settings and WebView login; the signing key must match. Do not uninstall a device-owner installation to change its package/key.

## Optional full lockdown: device owner

Android generally requires a freshly provisioned tablet without accounts, other admins, or work profiles. If `dpm` rejects ownership, read its error; a factory reset and setup without an Amazon account may be required. A factory reset erases the tablet. Fire OS support varies by firmware. Device admin alone is sufficient for true screen-off.

```sh
adb shell dpm set-device-owner com.evans.hakiosk/.AdminReceiver
adb shell am force-stop com.evans.hakiosk
adb shell am start -n com.evans.hakiosk/.Launcher
adb shell dpm list-owners
```

If `list-owners` is unavailable on Fire OS, inspect `adb shell dumpsys device_policy`. Settings detects the actual level each time it opens.

### Browser USB setup (no ADB software install)

On a desktop Chrome/Edge browser with WebUSB, open [WebADB](https://webadb.com/), connect the tablet by USB, choose **Add device**, select the Fire tablet, connect, and accept the tablet debugging trust dialog. In its interactive shell run:

```sh
dpm set-device-owner com.evans.hakiosk/.AdminReceiver
am force-stop com.evans.hakiosk
am start -n com.evans.hakiosk/.Launcher
```

Install the APK with WebADB's APK installer first if needed, or sideload from Silk. These are Android shell commands, so omit `adb shell` in the browser shell. WebUSB requires a supported browser, a data cable and working OS USB drivers; Windows may already have a compatible driver, but some Fire devices need a vendor driver. Another ADB program must release the USB connection. If browser USB cannot claim the device, use terminal platform-tools instead. Only authorize a browser/computer you trust: ADB has privileged control of the tablet.

Owner startup applies lock-task allowlisting, persistent HOME, disabled keyguard/status bar, and an OTA installation window 02:00–04:00. Each policy result is logged because Fire OS may reject or ignore it. The app requests hiding packages listed in `app/src/main/res/values/arrays.xml` (Amazon launcher, Silk, Alexa). Restore them from Settings before removing ownership. All of these policy calls tolerate unsupported firmware.

Every dashboard resume re-evaluates ownership and reapplies kiosk policy; returning from PIN Settings also re-enters lock task. The guarded persistent HOME call is a Fire OS launcher workaround. If it fails, lock-task pinning still applies and the logs identify the failure. `addPersistentPreferredActivity` remains a documented Android device-owner API; there is no API-34 removal requiring a replacement.

See the [Android device-policy reference](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#addPersistentPreferredActivity(android.content.ComponentName,android.content.IntentFilter,android.content.ComponentName)). APK signing verification uses SHA-256 fingerprints of every `apkContentsSigners` entry and requires identical nonempty sets. This was already implemented; checking just one shared chain certificate would weaken multi-signer identity. Android's [SigningInfo reference](https://developer.android.com/reference/android/content/pm/SigningInfo) distinguishes current signers from certificate rotation history. The MQTT password was already masked and HA passwords are never stored by the app.

## PIN escape and recovery

Tap the **bottom-left 48×48dp corner five times within three seconds** to open the PIN pad. Settings can change this to top-left, top-right or bottom-right. The Activity observes the gesture without intercepting touches, so HA header/tab buttons remain usable. Enter the PIN to open Settings. Five failures lock entry for five minutes, persisted across process restart/reboot. PINs use a random salt and PBKDF2-HMAC-SHA256 (120,000 iterations). Settings authentication expires after five minutes or when the activity leaves the foreground.

Settings has **Exit kiosk**, **Restore all hidden Amazon apps**, and (for owners) **Remove device owner**. Removing ownership restores hidden apps, keyguard, status bar, OTA policy and HOME selection first. Exit stops the services and the current pinned task; ownership/HOME policy remains until removed, so HOME or a reboot can return to the app.

Forgotten PIN, using a trusted ADB connection:

```sh
adb shell am broadcast -n com.evans.hakiosk/.RecoveryReceiver -a com.evans.hakiosk.RESET_PIN --es pin 987654
```

Wait a moment for hashing to finish, then use the new PIN. There is no UI reset path. This receiver and the direct `.MainActivity` configuration entry require Android's signature-level `android.permission.DUMP`, held by ADB shell/system. Ordinary apps cannot use them. The public `.Launcher` alias ignores config extras.

For recovery/removal: reset PIN above → PIN Settings → Restore apps → Remove device owner → Exit kiosk, then:

```sh
adb uninstall com.evans.hakiosk
# Diagnostics / restart:
adb shell dumpsys device_policy
adb logcat -s Evans-HAKiosk
adb shell am force-stop com.evans.hakiosk
adb shell am start -n com.evans.hakiosk/.Launcher
```

`dpm remove-active-admin` is generally restricted to test-only admins and is **not** a production release recovery method. If the app cannot run, reinstall a newer APK signed by the same key using `adb install -r`. A factory reset is the last resort if the signing key and authorized ADB/UI access are lost.

### Quick setup – share settings between tablets

Generate a share code from **Quick setup** in PIN Settings. The app encrypts the current configuration with AES-256-GCM + PBKDF2, derives the key from a random 6-digit setup code, and compresses the JSON with deflate before encryption. The output uses the `EHK1:` prefix followed by base64url-encoded `salt|iv|ciphertext`.

The share screen shows:
- A scannable QR code (ZXing, no Play Services)
- The 6-digit setup code
- A summary of included settings (HA URL, MQTT host/user, dashboard, idle timeout, camera, auto-update)
- **Save as file** writes an `.ehk` file to external storage
- **Share QR** shares the QR image via the Android share sheet

On the target tablet, open **Quick setup → Import settings**. You can:
- Scan the QR code (pauses the motion camera during scan)
- Pick the `.ehk` file from storage
- Enter the 6-digit setup code

The app decrypts the payload, validates the configuration, and shows a summary. Apply tests the MQTT connection; if it fails the imported settings are retained for retry. On success, a **Settings imported** discovery sensor publishes with the source tablet name as an attribute. The target tablet restarts the panel service with the new configuration.

Five wrong codes discard the payload. The screen auto-closes after 5 minutes. The export **never** includes `device_id`, `deviceName`, crash logs, cached data, WebView cookies, or download state. Unknown JSON keys are ignored during import.

### Headless configuration

From a POSIX host shell (PowerShell/cmd require their own quote escaping):

```sh
adb shell "am start -n com.evans.hakiosk/.MainActivity --es config_json '{\"dashboard\":\"http://homeassistant.local:8123/wall-panel/0?kiosk\",\"mqttHost\":\"192.168.4.10\",\"mqttPort\":1883,\"mqttUser\":\"wallpanel\",\"mqttPassword\":\"CHANGE_ME\",\"pin\":\"987654\",\"idleSeconds\":60,\"idleMode\":\"dim\"}'"
```

Validation still runs before saving or locking. Config can also specify `deviceName` (for example `"deviceName":"Kitchen"`), `escapeCorner` (default `bottom-left`), `manualViews`, `returnHomeSeconds` (default 120; zero disables), `mqttTls`, `brightness`, `cameraEnabled`, `motionThreshold`, `motionHits`, `cameraStart`, `cameraEnd`, `updateUrl`, `autoUpdate`. Do not include HA credentials in URLs. ADB JSON/credentials can remain in your host's shell history. For basic use prefer the local setup screen.

## Home Assistant MQTT

Each installation is a separate HA device. Set **Device name** in setup or PIN Settings (1–64 characters; default **Evans-HAKiosk**), or pass `deviceName` in the ADB config JSON. The launcher and foreground notifications retain the app name Evans-HAKiosk.

A random eight-hex-character device ID is stored once on first launch, independently of the name. The MQTT client is `evans_hakiosk_<id>`, HA device identifier remains `evans_<id>`, and state/command prefix is `evans_hakiosk/<id>`. Every entity unique ID contains this ID. Two tablets with the same display name still have independent clients, commands and HA devices. Clearing app data/uninstalling creates a new identity; an ordinary APK update preserves it.

Install the same APK on each tablet and configure each one separately. If several are connected over USB, select the intended serial from `adb devices` for each command, for example `adb -s YOUR_TABLET_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk`. Do not copy app data between tablets, since that would also copy their identities.

Fresh-install discovery topics are `homeassistant/<component>/evans_<id>/evans_<id>_<entity>/config`. Upgrades preserve the previous ID (including the original 16-character IDs), state topics, HA device identifiers, unique IDs and existing discovery topic format `homeassistant/<component>/evans_<id>/<entity>/config`. The client ID prefix changes to `evans_hakiosk_`; this does not replace any HA entity or its history. No retained discovery configs are moved or deleted.

On first successful discovery, the app saves a name-based prefix and suggests entity IDs such as `sensor.kitchen_battery` using `default_entity_id`. Later device renames republish the new device name while keeping this prefix, all IDs and topics. Saving only a name change republishes discovery on the existing connection. HA keeps registered entity IDs; if two tablets suggest the same entity ID, HA adds a numeric suffix. User-customized HA entity IDs remain under HA's control. See [HA MQTT entity naming](https://www.home-assistant.io/integrations/mqtt/#naming-of-mqtt-entities).

Broker ACLs must allow the device's state/command prefix and discovery publishing. Credentials/config are encrypted with Android Keystore-backed EncryptedSharedPreferences. MQTT TLS verifies the platform trust chain and hostname; plaintext broker connections are intended for a trusted LAN.

| Entity/command | State topic suffix | Command suffix / payload |
| --- | --- | --- |
| Screen switch | `screen` | `screen/set`: `ON`, `OFF` |
| Wake screen button | — | `wake/set`: `PRESS`; every Screen ON also fully wakes |
| Screen state sensor | `screen_state` | `on`, `dim`, `off`; switch ON means normal brightness |
| Dim after number | `dim_after` | `dim_after/set`: 10–3600 seconds, step 10; defaults to previous timeout |
| Screen off after number | `off_after` | `off_after/set`: 0–7200 seconds after dimming, step 30; default 60, 0 disables automatic off |
| Dim brightness number | `dim_brightness` | `dim_brightness/set`: 1–255; default 1 |
| Brightness number | `brightness` | `brightness/set`: `0`–`255` |
| Camera enable switch | `camera` | `camera/set`: `ON`, `OFF` |
| Motion binary sensor | `motion` | Local analysis, `ON`/`OFF` |
| Low light binary sensor | `ambient_low` | `ON` when sampled luma is too dark |
| Camera diagnostic | `camera_status` | running / outside schedule / error / disabled / permission denied |
| Battery/charging | `battery`, `charging` | Percent, `ON`/`OFF`; published on change and reconnect |
| Reload button | — | `reload/set`: `PRESS` |
| Home dashboard text | `navigate` | `navigate/set`: HA path or same-host URL, saved as home |
| Open page text | `open_page` | `open_page/set`: HA path or same-host URL, temporary navigation |
| Display mode select | `display_mode` | `display_mode/set`: `Normal`, `Hide sidebar`, `Hide header`, `Kiosk` |
| Clear kiosk cache button | — | `clear_kiosk_cache/set`: `PRESS` |
| Dashboard view select | `dashboard_view` | `dashboard_view/set`: exact discovered view name |
| Return to home after number | `return_home_after` | `return_home_after/set`: 0–86400 seconds (0 = off; default 120) |
| Last crash diagnostic | `last_crash` | Timestamp and latest reload/crash reason (max 255 characters) |
| Idle mode select | `idle_mode` | `idle_mode/set`: `dim`, `off` |
| Popup command text | — | `popup/set`: `{"url":"http://homeassistant.local:8123/camera/0","seconds":30}` |
| Diagnostic sensors | `last_touch`, `version` | ISO-8601 UTC touch timestamp and app version |
| Update check button | — | `check_updates/set`: `PRESS` |
| Update available sensor | `update_available` | `yes`, `no`, `unknown` |

Use non-retained commands. Retained commands are ignored to avoid replaying wake/navigation actions after reconnect. States, discovery and availability are retained. LWT publishes retained `offline`; the connect-complete callback publishes retained `online` and replays every cached/current state on every connection. HA's retained or live `homeassistant/status = online` message triggers availability, discovery and state replay plus a view-list refresh. Popup wakes the panel, navigates, keeps it awake until expiry, and returns to the saved Home dashboard; a new popup replaces the previous timer, explicit navigation cancels it. Popup full URLs may use other hosts; Home dashboard and Open page require the HA host. MQTT never installs updates.

**Home dashboard** keeps the old `navigate` unique ID and topic, preserving HA entity history. It accepts a `/path` or full HA-host URL, saves the dashboard setting and refreshes view discovery. Startup, popup return, idle return and daily maintenance use this saved URL. **Open page** uses the new `open_page` topic without changing home. Both text states contain only paths, truncated to 255 characters; neither contains host/query/fragment. Settings changes publish the saved home too. Changing the dashboard root clears an incompatible manual Views override. Popup accepts JSON as shown above (default 30 seconds, range 1–3600), with optimistic command input and no state topic. All three text discovery configs use `max: 255`. Longer commands can use raw MQTT (up to 8192 bytes); internal routing paths are not truncated.

### Display mode and Settings keyboard

PIN Settings uses a section menu: **Dashboard**, **Screen & wake**, **Motion**, **Connection**, **Updates**, **Security**, and **About & logs**. Each section keeps its edits when you switch away. **Save & return** and **Return to dashboard** stay at the bottom; Return/Back asks before discarding edits. Save validates connections before applying the form. Invalid fields open their section and show an inline explanation. Update checks/install and cache clearing are explicit actions; form edits apply on Save. Advanced view overrides, motion tuning, update-source URL, PIN changes and kiosk exit/owner controls expand only when needed. Setup uses the same layout, with guidance to complete Dashboard, Connection and Security.

Keep **HA dashboard URL** as the page URL. **Display mode** adds the kiosk-mode plugin flag to every app navigation on the HA host: Normal adds none, Hide sidebar adds `hide_sidebar` (default), Hide header adds `hide_header`, and Kiosk adds `kiosk`. Existing flags are stripped from saved URLs and migrated into the matching mode; unrelated query parameters are retained. Changing the mode from Settings or MQTT reloads the current HA page with diagnostic reason `display mode`. **Clear kiosk cache**, in both places, loads once with `clear_km_cache`, then reloads with the selected mode. Install/configure the HA kiosk-mode plugin separately.

Setup and Settings resize around the keyboard and scroll focused fields into view. Use Next/Done, tap outside an input, or tap the keyboard-only **⌄ Hide keyboard** bar. Numeric and PIN setup fields use numeric keyboards; the escape PIN pad has its own number buttons. Settings and PIN show system bars/Back, and dashboard return restores immersive lockdown.

ADB config additionally accepts `display_mode` (the labels above or `hide_sidebar`/`hide_header`/`kiosk`/`normal`), `dim_after`, `off_after` and `dim_brightness`. Idle controls persist and apply immediately without reloading. Changing a timer restarts its current phase's countdown from now. Out-of-range MQTT values are ignored and logged. Screen ON and Wake screen always restore normal brightness, clear dim/off and restart the idle/return countdowns, even when already on.

The foreground service is the only MQTT transport owner. Setup/Settings validation also uses this same client, never a second probe connection. Broker changes close the old transport completely before creating its replacement; service restarts share that close/create queue too, preventing a late retained offline message from the old connection. Protocol keepalive/reconnect uses Android wake alarms and bounded backoff. Settings shows the battery-optimisation exemption and offers the system prompt. Verify screen-off operation on the actual Fire firmware. Android 14 foreground-service types/permissions are declared; Fire OS background-start restrictions are logged.

No persistent CPU or Wi-Fi lock is held. Only a bounded screen-wake lock and short MQTT ping work locks remain. Off-screen HA delivery may be delayed by Fire OS/Doze; a foreground service alone does not guarantee CPU wakefulness. Transport shutdown permanently rejects late callbacks and removes pending handler work/alarms. Discovery is retained, initially jittered by 100–500ms and coalesced to at most one publish batch per five seconds; changed views/names and HA birth requests are queued rather than discarded.

### Dashboard view selection

After each document load the app uses the existing frontend `hassConnection` to request `lovelace/config` for the dashboard path from the configured URL. It also subscribes to `lovelace_updated` on that connection and refreshes on HA MQTT birth and frontend connection readiness. Only view titles, paths and subview flags cross the Android JavaScript bridge; no credentials or card/image data are read. The bridge accepts callbacks only from the configured HA origin with the current document's nonce.

The **Dashboard view** select lists each normal view by title, then path, then `View N`; subviews are omitted. Paths use the original view index when no path is set. Duplicate names get numeric suffixes. Successful auto results are cached in encrypted preferences for that HA dashboard; failures keep the previous list. A first-run `Home` fallback is used until metadata is available. Only an actual list change republishes the select during ordinary view refreshes; reconnect/HA birth intentionally republishes discovery.

The optional **Views** field in PIN Settings overrides auto-discovery, one entry per line:

```text
Home=/wall-tablet/home
Kitchen=/wall-tablet/kitchen
Lights=/wall-tablet/2
```

Leave it blank to return to automatic metadata. Paths must stay under the configured dashboard and contain no query strings. Unrelated saved URL query parameters and the selected Display mode apply to every view. When already on the same dashboard, a view change uses `history.pushState` and HA's `location-changed` event without loading a new document. Tab clicks, back/forward and other frontend route changes update the MQTT selected view; an unmatched path reports the first option. **Return to home after** switches to the saved Home dashboard after the last touch/explicit navigation timeout. Same-dashboard return uses SPA navigation without waking or reloading; another dashboard needs a document load. Zero disables the timer; popup deadlines take precedence. API behavior follows the [HA frontend Lovelace implementation](https://github.com/home-assistant/frontend/blob/dev/src/data/lovelace.ts).

## Camera and power

Camera is disabled by default. Enable in Settings, grant CAMERA, and keep the app visible until its camera foreground service starts. Device owner requests permission automatically. The camera binds to the **service lifecycle**, never the Activity. CameraX requests front 320×240 analysis with KEEP_ONLY_LATEST; processing is capped at two frames/second using a 40×30 luma grid. Camera hardware may supply frames at a higher rate even though processing is throttled. Motion requires configurable mean difference and consecutive hits. Dark frames expose `ambient_low`; they never silently count as working motion detection. Motion clears three seconds after the last qualifying frame.

Exposure warmup suppresses initial motion at startup, frame-size changes and dark-to-light transitions. `warmupPeriodMs` defaults to 5000ms (ten analyzed frames); configure 0–30000ms through ADB JSON or Advanced motion sensitivity in Settings. Both the elapsed period and baseline-frame count must complete; sensitivity then eases from twice the threshold back to normal over one more warmup period. Low-light reporting stays active throughout.

Camera schedules use local HH:mm, support overnight windows, and use one-shot alarms at boundaries. Equal start/end means all day. Schedule alarms and daily 03:00 maintenance use inexact allow-while-idle alarms, so Doze can defer them. Permission loss, missing front camera, firmware failures and background-start rejection appear in logs/diagnostics. An HA enable command brings the Activity forward before camera startup. On non-owner firmware that blocks background launch, return to the app manually to activate the camera.

The default Dim after is 60 seconds (existing idle timeouts are migrated, bounded to 10–3600). In Off mode the panel first dims, then switches off after Screen off after (default 60 seconds; 0 means never automatically off). Explicit Screen OFF still requests real off in Off mode. Dim brightness defaults to 1 and is configurable from Settings/MQTT. **Dim mode never pauses the WebView**: the black overlay and configured dim brightness keep JS and the HA websocket running. **Off mode** uses admin `lockNow()` and immediately pauses WebView timers while retaining the document. No persistent CPU/Wi-Fi locks are held. Wake removes the overlay, restores brightness and resumes timers, without a URL load, reload, or Activity recreation request. A healthy page survives ordinary network loss so the HA frontend can reconnect itself. Only real main-frame errors schedule bounded reload recovery; explicit MQTT/manual reload, daily maintenance and renderer loss remain supported. True OS Activity/process loss necessarily restores/recreates its WebView, with DOM storage and cookies preserved and the cause logged.

Settings retains the existing WebView while its form is open. Cookies flush on pause and before WebView destruction; history is saved for actual Activity recreation. Every full page load/reload is logged with its cause (`initial`, frontend navigation, error, daily, render-gone, MQTT command, display mode, cache clear, settings URL change or activity-recreated) and reported in **Last crash**, which also records uncaught application crashes. Ordinary wake, SPA navigation and connection recovery do not update that diagnostic as a reload. Brightness uses the Activity window, requiring no WRITE_SETTINGS permission. Battery exemptions apply at app level; no polling loops are used. Logs are in private internal storage at context.filesDir/logs/panel.log, with four backups (five files total, at most 1MiB each). Settings offers View diagnostic logs and Export diagnostic logs for the last 500 lines, capped at 64KiB. Export shares a bounded snapshot from the private cache through FileProvider; logs never go to the project network share. Low-memory callbacks trim the memory cache while preserving active dashboard timers and pending setup/update work.

## Self-update

### GitHub Releases update area

The app source stays in the private `evansmike881/Evans-HAKiosk` repository. The public updates-only repository is `https://github.com/evansmike881/Evans-HAKiosk-Updates`. Tablets use this stable manifest URL, not the source repository's `.git` clone URL:

```text
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/latest/download/latest.json
```

New setup defaults to this address. Existing saved update URLs (including an empty one) are preserved. On an existing tablet, open PIN Settings, tap **Use Evans-HAKiosk GitHub releases**, save, then **Check for updates now**. Each tablet reports update availability through its own MQTT sensor and can be checked using its HA button. Install updates from each tablet's PIN Settings. This updates the kiosk Android app; the HA dashboard layout itself remains managed by Home Assistant.

The updater downloads without a GitHub login. The manifest and APK must be publicly downloadable; a private repository's normal release URLs will not work. Use a public release repository or a public HTTPS mirror if keeping the source private. GitHub's stable `releases/latest/download/<asset>` format is documented in [Linking to releases](https://docs.github.com/en/repositories/releasing-projects-on-github/linking-to-releases).

Prepare a release bundle in PowerShell using JDK 17/21 and the installed Android SDK:

```powershell
# Current tablets installed with this computer's debug APK need the same debug key:
.\scripts\Prepare-Update.ps1 -Variant Debug -ReleaseNotes "Multiple tablets and MQTT popup discovery."

# For tablets already deployed with your production release key:
.\scripts\Prepare-Update.ps1 -Variant Release -ReleaseNotesFile .\release-notes.txt
```

The helper builds the chosen variant, verifies its APK signature/package/version against Gradle metadata, and writes `build/updates/<variant>/<versionCode>/` containing:

- `Evans-HAKiosk.apk`
- `latest.json` with exact APK version and release notes
- `Evans-HAKiosk.apk.sha256` for optional manual download verification
- `release-instructions.txt` with the release tag and signing certificate fingerprint
- `release-notes.md` to copy into the GitHub release description

Open the repository's **Releases → Draft a new release** page. Use the exact `v<versionName>` tag printed by the helper, attach the APK, JSON and checksum to the same draft, paste the release notes, then publish as the latest normal release. Upload all assets before publishing. No Git CLI, GitHub token on the tablet, or raw branch file is required. The helper prepares local files and never publishes automatically. `-UseExistingBuild` packages an already-built APK without consuming another build version.

Every new release advances the versionCode. Keep previous release tags/assets intact: each manifest points to its own version-specific APK URL, while the tablet's manifest URL always follows the latest release. The same URL works across all tablets, with their per-install settings/IDs preserved. The SHA-256 text file is for manual verification; the app enforces APK package/version/signing-certificate checks itself.

**Signing continuity:** the debug key is normally `%USERPROFILE%\.android\debug.keystore`. Preserve that key if your tablets currently use debug builds. A production release signed with a different key cannot update those debug installs in place; changing keys requires the documented owner-removal/reinstall process. New deployments should use a backed-up production key from the start. Never upload keystores, `keystore.properties`, passwords, broker credentials, or local settings to GitHub.

### Other update hosts

Host an HTTPS manifest (including a GitHub release asset URL) such as:

```json
{
  "versionCode": 1234567,
  "versionName": "1.0.1234567",
  "apkUrl": "https://example.com/releases/Evans-HAKiosk.apk",
  "releaseNotes": "Describe changes here."
}
```

Set its URL in Settings, **save**, then check manually or leave the daily check enabled. Checks publish availability to MQTT and show version/release notes in PIN Settings. Install appears only for a newer release. Downloads require HTTPS at every redirect, have size/time limits, and must match package ID, advertised newer versionCode and the **exact current APK signing certificate set**. Key rotation is intentionally rejected. No custom TLS bypasses.

Device owner submits the verified APK to PackageInstaller without requesting user action. Basic/admin opens Android's install prompt and may need **Allow from this source** first. Fire OS can still insist on a confirmation; its PackageInstaller status is logged and any available prompt opens while PIN Settings is authenticated. If authentication expires while downloading, reopen Settings and install again. A successful app replacement starts the panel again and restores MQTT/discovery.

See [TESTING.md](TESTING.md) for automated checks and the required Fire tablet acceptance pass. Policy support, actual lowest-power display state, off-screen camera, boot/crash relaunch, and silent installation need verification on the intended firmware.

Implementation references: [Android network security policy](https://developer.android.com/privacy-and-security/security-config), [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), and [background service start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).
