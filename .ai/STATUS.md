# Evans-HAKiosk Status

## Current goal
Maintain and release Evans-HAKiosk Android app (Home Assistant wall panel).

## Done recently
- QR code easier to scan: size 280dp→500dp, EC Level L→M (15% correction), explicit 4-module quiet zone, explicit width/height hints to ZXing writer
- Release v1.0.1040595 published to GitHub

## In progress
- **Uncommitted:** `SettingsShareActivity.kt` — QR display size and error correction improvements (500dp, EC Level M, quiet zone, explicit size hints). Not yet committed or tested on device.
- **Untracked:** `temp-release/` folder (leftover from prior release work).
- No dev servers, emulators, or watchers running.

## Next steps
1. Install debug APK on Fire tablet and verify QR scans reliably at typical distances
2. Commit and push the QR improvement changes, then create release v1.0.<newVersionCode>
3. Run `./gradlew testDebugUnitTest lintDebug assembleRelease` for full pre-release check

## Open questions / blockers
- QR change needs on-device verification before release (scan distance, Fire OS camera autofocus).

