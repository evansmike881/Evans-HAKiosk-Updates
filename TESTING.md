# Validation

## HTTP compatibility fix · 14 December 2026

- Version 1.0.1026061 (1026061) removes the HTTP host restriction at the user's request. The historical host-scoped build below is superseded.
- Final command `testDebugUnitTest lintDebug assembleDebug` completed successfully.
- All 58 JVM unit tests passed; the debug APK built. APK resource inspection (`aapt dump xmltree`) confirms global `cleartextTrafficPermitted=true` with system trust anchors and no host-specific domain policy. Removed generated resource overlays and the setup host guard.
- Prepared local bundle `build/updates/debug/1026061/`; APK package/version/signature verified against the existing debug certificate. No GitHub upload performed. Real tablet confirmation of the reported offline problem remains required.
- Publish manually with tag `v1.0.1026061`, title `Evans-HAKiosk 1.0.1026061 – HTTP dashboard fix`, release description from `release-notes.md`, and attach APK/JSON/checksum from that bundle.

## Reliability fixes · 14 December 2026

- Debug version 1.0.1026053 (1026053): `testDebugUnitTest lintDebug assembleDebug` passed; 58 tests, no failures/errors. Lint: 0 errors, 33 warnings. New tests cover exposure startup/recovery/reset, sparse frames and warmup config compatibility/ranges.
- Prepared and signature/package/version verified locally using `Prepare-Update.ps1 -Variant Debug -UseExistingBuild`. Bundle: `build/updates/debug/1026053/`. Signing certificate matches the previously deployed debug bundle. No GitHub upload was performed.
- Historical result (superseded by the HTTP compatibility fix below): this APK's exact HTTP host allowlist is `homeassistant.local`. An IP-based deployment must rebuild using `-PhaCleartextHost=<actual IP>`; HTTPS remains supported. HTTP redirects/subresources to other hosts are blocked.
- All twelve requested items were reviewed: changed resume/power/warmup/discovery/ADB/memory/export/network handling; hardened the existing MQTT shutdown; preserved already-correct password masking, all-current-signer SHA-256 set matching, and the guarded HOME API. No weaker any-one-certificate comparison or globally allowed cleartext was introduced.
- Fire tablet runtime, power consumption, long-Doze HA wake delivery and UI/export checks remain unverified; use the checklist below. No new JavaScript was changed by this update.

## Automated

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Unit tests cover random PIN salts, correct/wrong/malformed hashes, PIN format, fifth-failure lockout, persisted gate reconstruction, expiry, successful-attempt reset, non-extension while locked, motion baseline, unsigned luma, exact threshold, consecutive hits, interrupted sequence, darkness, reset and changed frame size.

MQTT/config tests additionally cover fresh IDs, existing-install migration, rename/restart stability, same-name tablet isolation, first-discovery entity name prefixes, Unicode/punctuation in names, ADB/config round trips, invalid names, discovery device grouping, unchanged payload identity after rename, and valid Navigate/Popup text discovery limits and command topics.

Dashboard/gesture/state tests cover view title/path/index fallbacks, skipped subviews, unique names, query retention, cached metadata, manual-override validation, long paths versus text-state truncation, home-return deadlines/disable/popup precedence, all four 48dp escape corners, slow/outside tap rejection, and retained online-first replay on every reconnect/HA birth.

With Node.js installed, run `node tests/dashboard-bridge.test.mjs`. Five integration scenarios exercise the actual injected JavaScript with a mocked HA connection: SPA navigation without a reload, route-state callbacks, no duplicate subscriptions on refresh, `lovelace_updated` filtering, ready events, cached-list preservation after failures, failed-subscription recovery, per-document nonce replacement/cleanup and foreign-origin rejection.

No Fire tablet is connected for development. Build/lint/unit success does not establish Fire OS policy support. Record firmware, WebView version, APK version and the result of each device check below. Review Settings logs or `adb logcat -s Evans-HAKiosk` after each failure. Never put production credentials in a shared test report.

### Local result · 13 December 2026

- `testDebugUnitTest assembleDebug lintDebug`: **BUILD SUCCESSFUL**, 10 tests passed, 0 failures/errors.
- Lint: 0 errors, 28 warnings (including English-only UI strings, pinned dependency versions, requested target/orientation and battery-exemption API usage).
- Debug APK `1.0.1024764` / code `1024764`: `apksigner verify --verbose --print-certs` passed, one Android debug signer, APK Signature Scheme v2. `aapt` confirmed package `com.evans.hakiosk`, label `Evans-HAKiosk`, minSdk 28, targetSdk 34 and ARM32/ARM64 support.
- APK SHA-256: `a530c0965a03eda3c421b529d5870fa5a838ee2a84c3fa742c6ff22de1fa06fb`.
- Wrapper JAR SHA-256 matched Gradle's published checksum; the distribution checksum is enforced by the wrapper.
- An isolated read-only API 35 emulator booted, but ADB could not attach in this environment. No UI/runtime smoke test is claimed. The temporary emulator was stopped.
- Production release signing and all Fire tablet checks below remain to be performed with the owner's signing key and hardware.

## Fire tablet acceptance checklist

- [ ] Settings sections fit landscape Fire HD 8/10: menu and Save/Return remain reachable, selected section is clear, cards/text have sufficient contrast, touch controls are at least 48dp, and each section scrolls independently.
- [ ] Change fields across several sections and expand/collapse advanced groups: values remain intact. Save applies all fields. Return button and system Back ask before discarding unsaved edits; Keep editing retains them. Returning with no edits needs no prompt.
- [ ] Enter invalid numbers, URL, times, PIN or manual views from a different section: Save reveals the correct section/advanced group, focuses the field and shows an understandable error. Correct and save. Connection failures preserve entered values and allow retry.
- [ ] Next/Done traverse only enabled fields in the selected section, including after expanding advanced groups. In Dim mode the switch-off field is visibly disabled and skipped. Keyboard Hide bar and persistent action buttons stay reachable; switching sections closes the keyboard. Reopen Settings repeatedly and check responsiveness.
- [ ] On first setup, follow Dashboard/Connection/Security guidance and save. On existing installs all saved values, MQTT identities and Home Assistant behavior survive the UI update. Check/install updates from Updates without editing the hidden source URL. Existing detailed check errors remain visible. PIN changes and kiosk actions remain protected.

Multiple-tablet implementation validation: `testDebugUnitTest assembleDebug lintDebug` passed for debug version `1.0.1024805` (code `1024805`), with all 24 tests passing. This verifies identity/discovery/config behavior locally; real broker and two-tablet acceptance checks remain unchecked below.

- [ ] Browser sideload opens setup before lock/pinning; wrong HA URL or wrong MQTT password keeps setup open. HA login page counts as reachable. Enter matching 4–12 digit PIN and complete setup.
- [ ] Basic level reports missing admin/owner; confirm Android pinning. Dashboard is landscape, immersive, JS/DOM storage works, media autoplays, login cookies survive relaunch/reboot.
- [ ] Basic unpin gestures behave as documented; they cannot be disabled without device owner.
- [ ] Enable screen control opens the real admin prompt. Cancelling leaves Basic; accepting reports Device admin.
- [ ] Set device owner with ADB. Restart. Level reports owner, HOME/Recents/status bar/keyguard are blocked. Verify each policy log, hidden Amazon packages and OTA window.
- [ ] Five bottom-left 48dp taps within 3s open PIN; every tap also reaches HA. The top-left Home tab remains usable. Slow taps, drags and outside taps do not trigger. Change to each of the four corners in Settings and repeat. Correct PIN opens Settings; wrong PIN does not. Fifth error locks for 5 minutes; kill/relaunch/reboot cannot bypass. Wait 5 minutes and retry.
- [ ] Leave Settings for another app/system prompt; return requires PIN. Wait 5 minutes within Settings; it expires. Check no stale dialog can run privileged actions after expiry.
- [ ] `RESET_PIN` broadcast via ADB changes PIN, clears lockout. A test ordinary app cannot send the DUMP-protected broadcast or configure direct MainActivity. Config extras sent to `.Launcher` are ignored.
- [ ] Default dashboard state is idle. Dim overlay is black at minimum brightness and does not intercept events. Touch wakes and also reaches the dashboard; the configured timeout follows touch/motion.
- [ ] Dim for over 5 minutes: HA websocket and JS stay active. Wake by touch/HA/motion: no new document load, WebView recreation, login screen or Last crash reload entry. Off with admin physically turns display/backlight off; touch cannot wake. Power button, HA and camera wake without loading a URL. Off without admin keeps the live dim fallback.
- [ ] Off immediately pauses WebView timers and releases any screen-wake lock. Inspect `adb shell dumpsys power` and Wi-Fi diagnostics: no service-live CPU/Wi-Fi locks exist. Wake resumes the retained document without reload; HA reconnects. Verify MQTT wake after a long Doze period with camera enabled and disabled, and record any delivery delay on Fire OS. MQTT ping locks are bounded to protocol work.
- [ ] Enable camera while foreground, allow permission; camera notification remains when screen turns off. Motion wakes after N hits, stops after 3s, static scene does not wake repeatedly. No image files or outbound image traffic exist.
- [ ] Cover camera in dark room: low-light entity ON, motion OFF. Restore light: low-light clears. Check camera absent/permission denied errors. Test daytime, overnight, equal-time schedules and time-zone changes; verify boundary stop/start while display off.
- [ ] HA discovers one named device with all entities from README. Screen, brightness, idle mode, camera, reload, navigate and update check commands work. Last-touch timestamp is UTC; battery/charging update on change.
- [ ] Upgrade an existing installation: state/discovery topics, HA device identifiers, entity unique IDs and history stay unchanged. The MQTT client ID becomes `evans_hakiosk_<device_id>`; old connections close before the new one starts. Navigate and Popup text entities load on the same HA device without duplicates.
- [ ] Fresh setup with Device name Kitchen creates name-based suggestions such as `sensor.kitchen_battery`. Rename to Hallway in PIN Settings: device name updates, entity IDs/topics/history/automations stay unchanged after save, reconnect, app restart and reboot. The rename alone leaves the MQTT connection active.
- [ ] Configure two tablets with the same name and broker: clients remain connected, HA shows separate devices, entity IDs get distinct suffixes as needed, and commands/popup on one tablet never affect the other. Repeat with different names.
- [ ] ADB config `deviceName` is saved and shown in setup/PIN Settings/HA. Old configuration without a device name defaults to Evans-HAKiosk. Blank, overlong and control-character names fail validation.
- [ ] Home dashboard retains the old navigate entity/history; command a path and same-HA-host full URL, verify Settings changes, restart persistence, home state and view-list refresh. Reject another host with a reason in logs. Open page and Popup do not save home; returns/startup/daily reload use saved home even when it is not the first view. Settings URL edits publish home state.
- [ ] Display modes Normal/Hide sidebar/Hide header/Kiosk work from Settings, MQTT and ADB display_mode. Upgrade legacy flagged URLs: migrate matching mode, strip only plugin parameters and keep other queries. Home, views, Open page, popups and returns apply selected mode only to HA-host URLs. Mode change reloads with diagnostic reason display mode. Clear kiosk cache from Settings/MQTT loads clear_km_cache exactly once then restores mode.
- [ ] Setup/Settings: port/timings/brightness use numeric keyboards and PIN uses number-password. Next traverses fields, last Done hides; focused inputs scroll above keyboard. Tap outside clears focus/hides; floating Hide keyboard bar appears only with keyboard. System bars/Back visible on forms and PIN; custom PIN keypad never opens system IME. Return to dashboard restores lockdown.
- [ ] Dim after/off after/dim brightness MQTT discovery limits, steps, units and mode box match README. Change each via HA and Settings: persists on restart, retained state replay and state updates agree, no dashboard reload, countdown starts from now. Reject/log out-of-range values. Dim mode never automatically turns off; Off mode dims first and waits off_after seconds; zero never automatically off. Explicit OFF in Off mode still turns off.
- [ ] While dimmed send screen ON repeatedly and Wake screen: each removes overlay, restores normal brightness and restarts timers without document reload. Screen switch is ON only at normal brightness; Screen state follows on/dim/off including physical power button.
- [ ] Popup wakes/navigates and returns after N seconds, even if N exceeds idle timeout. Repeated popup replaces timer; explicit navigation cancels return. Invalid URLs/seconds and retained commands are ignored.
- [ ] Stop broker / disconnect Wi-Fi: retained LWT becomes offline and reconnect backoff is bounded. Restore network repeatedly: every connect-complete sends retained online, then all current states; HA becomes available even when values have not changed. A healthy HA document reconnects its websocket without a page reload. Broker logs show one client ID/connection per tablet, including during Settings validation and service restart.
- [ ] Restart HA or publish non-retained and retained `online` to `homeassistant/status`: discovery, retained availability and current state replay, and automatic view metadata refreshes. Retained screen/navigation/popup commands remain ignored.
- [ ] After login, Dashboard view select builds options from current dashboard `views`, uses title/path/index naming, skips subviews and preserves the configured query on every view. Select another view while on the same dashboard: `pushState`/`location-changed` update HA without reconnect/login. Tap HA tabs and use back/forward: MQTT state follows. Unmatched paths report the first option.
- [ ] Add/rename/remove views in HA: `lovelace_updated` refreshes options, but unchanged options cause no select discovery publish. Disconnect/log out/restart app offline: saved options remain. Fill manual Views override: it wins over automatic updates. Clear it: cached/automatic views return. Verify other dashboards' events and foreign-origin bridge calls are ignored.
- [ ] Return to home defaults to 120 seconds after the last touch/explicit navigation; touching again resets the deadline. Timer navigation uses SPA history without wake/reload. Set 0 to disable; change timeout from HA and Settings and verify persistence. Popup durations longer than the home timeout complete before returning.
- [ ] Home dashboard and Open page text discovery use max: 255; Home state stays saved home while Open page follows temporary paths. Both contain path only and at most 255 characters, never host/query/token/fragment. Full long paths still select and navigate correctly internally.
- [ ] Compare Last crash and private logs for initial load, genuine main-frame error recovery, manual/MQTT reload, daily maintenance, actual Activity recreation and renderer loss. Each full document load has a reason. Healthy wake, ordinary network recovery and SPA navigation do not record a reload.
- [ ] Configure HTTP dashboards using a hostname and a LAN IP in Settings without rebuilding. Verify setup, dashboard, redirects, HTTP resources and MQTT popups load. HTTPS certificate validation and HTTPS-only update downloads remain enforced.
- [ ] Leave/re-enter kiosk after PIN exit, system prompts, backgrounding and device-owner removal. Resume logs show the current privilege level and policy is reapplied. Returning from Settings restores lock task. Persistent HOME rejection logs a warning while lock task still works.
- [ ] Camera exposure at startup, dark-to-light transition, schedule rebind and resolution changes does not wake during warmup. Low-light reporting remains live; motion resumes after warmup. Save custom warmup, restart and check ADB JSON round trip. Test 0 and 30000ms.
- [ ] Repeated reconnect/HA birth/view/name changes coalesce discovery within five seconds without losing the newest values; each discovery message is retained. Stop service during retry and restart: no old callbacks publish, schedule retries or run validation against the destroyed service.
- [ ] Large/invalid ADB JSON is rejected without freezing the UI or overwriting config. Valid config parsing and encrypted persistence occur on the worker; late results after Activity destruction do not change the UI. MQTT password stays masked on setup and Settings; no HA password field exists.
- [ ] Trigger low-memory callbacks: memory cache trims, active dashboard remains live, off dashboard remains paused; login and pending setup/update work survive. View logs shows at most 500 lines/64KiB. Rotation keeps at most five private files of 1MiB each; export shares only the bounded log snapshot and requires PIN Settings.
- [ ] HA down / HTTP 500 / TLS error: offline view appears, bounded exponential retry, correct recovery. Invalid TLS certificates are rejected; HTTPS update downloads reject redirects to HTTP. Restore HA and confirm dashboard works.
- [ ] Kill WebView renderer in developer options/ADB: app recreates WebView and reloads instead of crashing. Test low-memory pressure.
- [ ] Reboot owner tablet: panel launches and MQTT recovers without unlock. Boot camera service starts from visible Activity. Test Basic/admin restrictions and logs separately.
- [ ] Inject an uncaught crash in a **local test build**: relaunch alarm requests 3s recovery. Verify actual Fire OS timing; on systems without exact alarm authorization the fallback may defer recovery. A normal `am force-stop` is not an uncaught crash and suppresses alarms until manual launch.
- [ ] Observe 03:00 local watchdog reload and daily update check; disabling auto-check leaves watchdog enabled. Change device clock/time zone and verify rescheduling. Doze may defer alarms.
- [ ] HTTPS update manifest shows installed/latest versions and release notes. No newer version hides Install. Correct same-key newer APK installs silently as owner and via standard prompt otherwise. Replaced app resumes its panel and services.
- [ ] Live latest.json follows github.com to release-assets.githubusercontent.com, accepts octet-stream/CRLF and displays all four exact fields. Simulate HTTP 404/500, missing fields and network exceptions: Settings and private log show actual HTTP status plus exception class/message and missing field. Five redirects allowed, sixth and HTTPS downgrade rejected.
- [ ] Run `scripts/Prepare-Update.ps1` for the deployment's signing variant. Verify manifest version/package matches the APK, APK URL uses the printed release tag, signature verification passes and checksum matches the copied APK. Publish APK/JSON/checksum together to a normal GitHub release marked latest; the stable manifest URL downloads without login.
- [ ] New setup defaults to the GitHub release URL. Existing custom/empty URLs survive upgrade; **Use Evans-HAKiosk GitHub releases** fills the URL but only saving applies it. Check two tablets through Settings/HA and apply the same-key update to each; names, IDs, MQTT topics and configuration survive. Private/inaccessible release files produce a clear check failure.
- [ ] Reject wrong package, wrong signing key, advertised/APK version mismatch, older version, oversized download, invalid manifest, TLS failure, redirect to HTTP, network interruption. Existing installed app/config remain usable.
- [ ] Restore hidden apps works. Remove owner restores HOME/system controls/apps/OTA policy; exit stops services. Remove admin in Android settings and uninstall after owner removal.
- [ ] Inspect rotating private logs after long soak: limited size, no credentials/PIN/HA token/URL query strings. Run 24–48 hours with periodic motion, MQTT outages, popups and display cycles; compare battery/temperature in dim/off/camera modes.

### Settings redesign · 14 December 2026

- Final local verification: debug update 1.0.1026041 (1026041), `testDebugUnitTest lintDebug assembleDebug` successful; 54 unit tests with 0 failures/errors and all 5 dashboard JavaScript integration scenarios passed. No Fire tablet runtime check was performed. Nothing was uploaded to GitHub.
- Manual upload bundle: `build/updates/debug/1026041/`. Use tag `v1.0.1026041`; copy `release-notes.md` into the release description and attach the APK, `latest.json` and checksum. Signing certificate matches the preceding debug bundle. APK SHA-256: `0f9ee269ea9b8ef7f9d4360748cda2059fc7592dd5be6f2c46a0af5cdc1bf6d3`.
- Debug update 1.0.1025779 (1025779): testDebugUnitTest, assembleDebug and lintDebug passed; 54 unit tests, 0 failures/errors.
- Lint: 0 errors and 32 warnings. No real Fire tablet or UI runtime verification is claimed; use the Settings acceptance checks above.
- Existing signing certificate verified by Prepare-Update.ps1: 1c5b1189b765e2a21746825acd2e0d1f0d105b8eb412564d0bbf8e3e8d078b17.
- APK SHA-256: 1340a84e6cea3604693986962579e4c658656162aa32484882c44caa7397f085.
