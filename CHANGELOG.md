# Changelog

Notable changes are recorded here. `release-notes.md` is the per-build input file for scripts/Prepare-Update.ps1.

## [Unreleased]

- QR code: display size 280dp→500dp, error correction Level L→M (15%), explicit quiet zone and size hints for easier scanning

## [1.0.1040595] - 2026-12-24

### Added
- QR scanner minimum display time (3s hold) to prevent premature scan on fast-autofocus Fire OS tablets
- APK download URL embedding in QR payload with missing APK detection and install prompt

### Fixed
- QR payload format: ehk1:// scheme for external QR scanner compatibility; SettingsImportActivity handles both ehk1:// and EHK1: prefixes
- Motion detection: added screen.awake check before wake in MotionService
- QR generation overload resolution ambiguity between generateQR and bitMatrixToBitmap

## [1.0.1030432] - 2026-12-17

### Fixed
- Update check retry: `check()` retries manifest fetch up to 3 attempts (3s then 8s backoff) for connection-level failures (timeouts, unknown host, connect errors); does not retry HTTP 4xx/5xx. Lowered connectTimeout from 15s to 8s. Logs Wi-Fi diagnostics (network state, network ID, RSSI, link speed) per failed attempt; logs "Update check succeeded on attempt n" when a retry succeeds.
- HA view fetch recovery: dashboard-bridge.js now retries failed refresh with backoff (1, 2, 5, 15, 30 s then every 60 s) until success or bridge disposed. Attaches conn `ready` listener as soon as a conn exists (not only after success) so reconnects trigger a refresh. Logs "HA view fetch recovered after <n> attempt(s)" via new `viewsRecovered` callback when a fetch succeeds after logged failures.

## [1.0.1030356] - 2026-12-17

### Fixed
- Log export `getTail()`: fixed empty tail attribute â€” was using `lastIndexOf('\n')` (kept text after last newline = usually empty line); now uses `indexOf('\n')` to drop only the partial first line and keep everything after it. Rewrote getTail tests to verify content, not just length.

## [1.0.1030315] - 2026-12-17

### Fixed
- MQTT replaySession(): fixed `states.replay(::publish)` binding to public method (bare root topics), changed to `::publishState` so availability/states publish to `$base/` prefix correctly.
- MQTT discovery reliability: increased `maxInflight` from 10 to 64 and added one-shot retry for failed discovery publishes, ensuring all entities are announced on first connect.

### Added
- Regression test `replayFirstKeyIsAvailabilityEnsuresPublishStateBindingNotBroken` in MqttStateCacheTest to catch future method-reference binding regressions.

## [1.0.1030269] - 2026-12-17

### Fixed
- Log export: all logs/dump messages (chunks, complete) published with retained=false; old retained exports cleared before each export via clearOldExports() subscription to <statePrefix>/logs/dump/#.
- Removed unused $prefix/config message from log export protocol.
- entity() helper in MqttDiscovery respects pre-set state_topic in extras.
- Compilation errors and test failures (CountDownLatch generic, callback scope, syntax).

### Added
- 'Last log export' sensor via MQTT discovery: device_class timestamp, json_attributes_topic with export_id, total_bytes, chunk_count, sha256, truncated, tail (last 16000 chars of redacted text).
- MqttLogExport.getTail(text): returns last 16000 characters cut at line boundary.

## [1.0.1030163] - 2026-12-17



## [1.0.1030099] - 2026-12-17

### Fixed
- Share code generation crash: validate PIN digits on UI thread before background work, wrap all worker tasks with safeWorker try-catch, guard against invalid/corrupted stored PIN
- last_crash sensor now persists fatal crash data across kiosk restarts via Store fields; removed misleading device_class timestamp from last_exception sensor

### Added
- SecurityTest cases for empty, too-short, non-digit, valid (4/12 digit), and too-long PIN validation

## [1.0.1029517] - 2026-12-16

### Added
- MQTT log export: new `export_logs` button and `log_export_status` sensor via MQTT discovery; PanelService handles export command with chunked SHA-256 verified transfer.
- Log level select entity (INFO/DEBUG/VERBOSE) via MQTT discovery; PanelLog supports d()/v() methods for debug/verbose logging levels.

### Fixed
- Crash handler now logs exception message, cause chain (10 deep), and top 15 stack frames synchronously before process dies.
- Kiosk lock-task resume loop: skip `startLockTask` when already locked; secondary guard in onResume() skips policy re-apply.
- MQTT deferred publishes after connect: check client connected before replay, log flush count, non-retained discovery, entity count logging.
- MqttStateCache bounded at 50 entries with oldest-first eviction on overflow.
- MqttLogExport: fixed compilation errors and test failures (regex empty password, test isolation).

## [1.0.1028775] - 2026-12-16

### Added
- Internal groundwork for exporting diagnostic logs over MQTT (not yet usable from Home Assistant).

### Known issues
- Not yet tested on the tablet (see REL-1).

## [1.0.1028147] - 2026-12-15

### Fixed
- Settings export files are now encrypted correctly and can be imported again.

## [1.0.1028082] - 2026-12-15

### Fixed

- Fix QR code crash in SettingsShareActivity: ZXing QRCodeWriter.encode() with width=1/height=1 throws IllegalArgumentException; changed to encode(0, 0) for auto-version selection with bitmap scaling afterward.
- Fix QR code crash round 2: BarcodeEncoder.createBitmap() uses reflection on internal BitMatrix fields blocked on Android 10+; added direct BitMatrix-to-Bitmap fallback via Canvas.drawRect iteration with try-catch guard. Fixed file_paths.xml to expose cache/qr/ and cache/exports/ for FileProvider. Files now written to exposed subdirectories instead of cache root.
