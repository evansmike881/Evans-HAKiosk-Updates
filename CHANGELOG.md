# Changelog

All notable changes to this project are versioned in `release-notes.md` and GitHub releases.

## [Unreleased]

## [1.0.1028082] – 2026-12-15

### Fixed

- Fix QR code crash in SettingsShareActivity: ZXing QRCodeWriter.encode() with width=1/height=1 throws IllegalArgumentException; changed to encode(0, 0) for auto-version selection with bitmap scaling afterward.
- Fix QR code crash round 2: BarcodeEncoder.createBitmap() uses reflection on internal BitMatrix fields blocked on Android 10+; added direct BitMatrix-to-Bitmap fallback via Canvas.drawRect iteration with try-catch guard. Fixed file_paths.xml to expose cache/qr/ and cache/exports/ for FileProvider. Files now written to exposed subdirectories instead of cache root.
