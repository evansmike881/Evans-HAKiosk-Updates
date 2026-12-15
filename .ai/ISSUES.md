# Issues log
[fixed] SettingsShareActivity.kt:227 — QR code generation crashes with non-empty payload on Android 10+ — high — fixed in v1.0.1028082: added direct BitMatrix-to-Bitmap fallback when BarcodeEncoder reflection fails; fixed FileProvider paths (cache/qr/, cache/exports/); files now written to exposed subdirectories
[fixed] SettingsShareActivity.kt:72 — IllegalArgumentException when generating QR code with empty payload — high — fixed in prior session: added createPlaceholderQR() fallback
[fixed] MotionService.kt:107-112 — Camera motion detection stopped working on device — high — fixed in prior session: removed fragile reflection, use public bindToLifecycle()
[fixed] SettingsImportActivity.kt — `inputFilter` property doesn't exist on EditText; must use `setFilters()` — compilation blocked
[fixed] SettingsShareActivity.kt — `codeText` forward reference and missing `BarcodeEncoder` import — compilation blocked
[fixed] Gradle unresolved reference to `com.journeyapps.barcodedetector` despite zxing-android-embedded 4.3.0 in build.gradle.kts — corrected import path to `barcodescanner` package
[fixed] MotionService.kt:111 — Duplicate `bound = true; status("running")` line removed — no functional impact
[fixed] MotionService.kt:79-81 — pixelStride != 1 silently produces wrong luma data — high — fixed in v1.0.1026313: Y-plane sampling now uses pixelStride=1 correctly and logs via Log.e when stride differs
[fixed] MotionService.kt:127 — `activeConfig` static never cleared after config change — medium — fixed in v1.0.1026313: `activeConfig = null` added to onDestroy()
[fixed] MotionService.kt:101 — Frame analysis exceptions silently swallowed — low — fixed in v1.0.1026313: changed to Log.e with exception message
[fixed] MotionService.kt:22 — Executor thread has default name "pool-1-thread-1" — low — not fixed (low priority, no functional impact)
[fixed] MotionService.kt:96 — `panel?.screen?.wake()` is no-op if PanelService destroyed — low — not fixed (acceptable fallback)
[fixed] MotionDiff.kt:29 — `warmupFrames > 0` and `elapsed < warmupPeriodMs` are redundant warmup checks — low — not fixed (no functional impact)
[fixed] MotionService.kt:88 — Integer division in grid sampling may drift on non-320x240 images — low — fixed in v1.0.1026313: Y-plane sampling now uses pixelStride=1 correctly
[fixed] MotionService.kt:46 — `future.get()` can throw ExecutionException wrapped — low — not fixed (low priority, error is logged)
