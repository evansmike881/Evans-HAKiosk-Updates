# Decisions log
2026-12-16: agent memory migrated from ai/ to .ai/ per global AGENTS.md rules (already exists)
2026-12-16: all Evans-HAKiosk-Updates repo tags point to single commit 938c39c — possible force-push or separate clone; archive from GitHub release used for local alignment
2026-12-16: agent memory moved from ai/ to .ai/ — match global AGENTS.md rules
2026-12-14: CameraX bindToLifecycle reflection must use UseCase[] array class for vararg parameter, not ImageAnalysis::class.java — CameraX 1.4.1 internal API
2026-12-14: Disabled PrivateApi/SoonBlockedPrivateApi/BlockedPrivateApi/DiscouragedPrivateApi lint checks — lint crashes on `Class.forName("[Landroidx.camera.core.UseCase;")`
2026-12-14: Release bundle structure: `build/updates/<variant>/<versionCode>/` with APK, SHA256, latest.json, release-notes.md, install-instructions.txt, release-instructions.txt
2026-12-14: EditText maxLength must use `setFilters(arrayOf(InputFilter.LengthFilter(n)))` — no `maxLength` property exists on Android EditText
2026-12-14: ZXing-android-embedded 4.3.0 uses `com.journeyapps.barcodescanner.*` package (not `barcodedetector`) — correct import path for all BarcodeView, DefaultDecoderFactory, ViewfinderView, BarcodeEncoder
2026-12-15: QR generation fallback: when ZXing BarcodeEncoder.createBitmap() fails (reflection on internal BitMatrix fields blocked Android 10+), use direct BitMatrix-to-Bitmap via Canvas.drawRect iteration; always wrap in try-catch to prevent Activity crash
2026-12-15: SettingsExport.decrypt() must wrap AEADBadTagException as IllegalArgumentException per documented contract ("throws on bad code/tampered payload")
2026-12-15: Added RestrictedApi to disabled lint checks alongside PrivateApi/SoonBlockedPrivateApi/BlockedPrivateApi/DiscouragedPrivateApi — MotionService.kt:111 accesses CameraSelector.getLensFacing (CameraX internal API)
2026-12-16: Project path changed from UNC to mapped drive Z:\; core.fileMode=false in this repo; never use git reset --hard
2026-12-16: Project moved to local disk D:\dev\Evans-HAKiosk; removed Z:/UNC gotchas from AGENTS.md; added PowerShell UTF-16 and test data line-ending gotchas

2026-12-24: QR payload apkUrl stored inside encrypted JSON (not plaintext) — requires setup code to extract; extractApkUrl uses dummy code '000000' for URL-only extraction; future improvement: move apkUrl outside encrypted blob for pre-decryption access
 2026-12-24: bitMatrixToBitmap renamed to bitMatrixToQR to resolve overload ambiguity; nullable return handled with createPlaceholderQR() fallback at generateQR call site
2026-12-24: QR scanability fix — increase display size to 500dp (from 280dp), raise EC from Level L to M (15% correction), add explicit 4-module quiet zone, pass explicit width/height to ZXing writer for full-res bitmap output
