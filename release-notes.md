# Evans-HAKiosk 1.0.1040532 – SettingsShareActivity and SettingsImportActivity fixes

## Fixes

- Fix SettingsShareActivity screen-pinning prompt: removed `onStop()` call to `startLockTask()` which fires the OS confirmation dialog on Fire OS in basic/admin kiosk mode, causing the app to pop back to the PIN entry page.
- The QR code and settings share UI now stays on screen after the user dismisses the activity.
- SettingsShareActivity now uses `singleTask` launch mode and excludes itself from recents to prevent interfering with kiosk mode.
- SettingsImportActivity improvements for QR scanning and settings import flow.

## Install

Install over the existing app using the same signing key to preserve Settings, tablet identity and login cookies.

```
adb install -r app-release.apk
```
