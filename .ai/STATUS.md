# Evans-HAKiosk Status

## Current goal
Maintain and release Evans-HAKiosk Android app (Home Assistant wall panel).

## Done recently
- Fixed QR overload resolution ambiguity: renamed non-null wrapper `bitMatrixToBitmap` → `bitMatrixToQR`, added null-fallback at call site in `generateQR()`
- Fixed QR code payload format: `EHK1:` → `ehk1://` for external QR scanner compatibility
- `SettingsImportActivity.onQRScanned()`: handles both `ehk1://` and `EHK1:` prefixes
- Motion detection fix in `MotionService.kt`: added screen.awake check before wake
- Release v1.0.1040557 published to GitHub
- Commit `5541e12`: Fix QR overload ambiguity, ehk1:// prefix support, motion awake check

## In progress
- Nothing uncommitted. All changes committed in `5541e12` on `master`.
- No dev servers, emulators, or watchers running.

## Next steps
1. Verify the debug APK installs and QR generation/scanning works on a Fire tablet
2. Publish release v1.0.1040557 (if not already done) — confirm `latest.json` is publicly downloadable
3. Run `./gradlew testDebugUnitTest lintDebug assembleRelease` for full pre-release check

## Open questions / blockers
- None currently.
