# Evans-HAKiosk 1.0.1028082 – QR code generation fix (round 2)

## Fixes

- Fix QR code crash in SettingsShareActivity: BarcodeEncoder.createBitmap() uses reflection on internal BitMatrix fields that are blocked on Android 10+; added direct BitMatrix-to-Bitmap fallback that draws modules via Canvas.drawRect().
- Fix FileProvider paths: file_paths.xml now exposes cache/qr/ and cache/exports/ subdirectories for QR PNG and settings export files.
- Fix saveAsFile/shareQR: files now written to exposed subdirectories instead of cache root (which had no FileProvider rule).

## Install

Install over the existing app using the same signing key to preserve Settings, tablet identity and login cookies.

```
adb install -r app-release.apk
```
