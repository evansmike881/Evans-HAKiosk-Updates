# Session status – 2026-12-24

## RELEASED v1.0.1040339 (2026-12-24)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1040339

### Changes in this release
- QR scanner minimum display time: 3-second hold requirement before scan accepted; prevents premature jump on Fire OS tablets with fast autofocus. Shows "Hold steady…" hint during minimum display period.
- APK download URL embedding: SettingsExport.encrypt() accepts optional apkUrl; SettingsShareActivity re-encrypts QR payload with URL included; MainActivity derives APK URL from updateUrl config.
- Missing APK detection: SettingsImportActivity checks if app is installed after QR scan; if not and apkUrl is present, shows "Download APK" install prompt.
- Lint fix: ByteArrayOutputStream.toString() replaced with toString("UTF-8") to satisfy minSdk 28.

### Validation
- scripts/check.sh: lint ✓, unit tests ✓, debug build ✓, release build ✓
- Release published as Latest

## Unreleased (not yet released)
- None.

### In progress
- 4 modified files (uncommitted, not pushed):
  - `app/src/main/java/com/evans/hakiosk/MainActivity.kt` — APK URL derivation in share code path
  - `app/src/main/java/com/evans/hakiosk/SettingsExport.kt` — apkUrl parameter, deriveKey internal, parseSummaryAsJson
  - `app/src/main/java/com/evans/hakiosk/SettingsImportActivity.kt` — QR delay, APK check/install prompt, extractApkUrl
  - `app/src/main/java/com/evans/hakiosk/SettingsShareActivity.kt` — EXTRA_APK_URL, reencryptWithApkUrl
- Release v1.0.1040339 published to GitHub with assets uploaded

### Open questions / blockers
- DEVICE TEST needed: verify QR scanner delay works on Fire OS tablet (fast autofocus devices).
- DEVICE TEST needed: verify APK download/install prompt flow when target device lacks the APK.
- extractApkUrl uses dummy setup code "000000" — works for URL extraction but is a known limitation.
