# Current goal
Release v1.0.1028147 published, source code committed to GitHub.

# Done recently
- scripts/check.sh created and verified (lint + tests + assembleDebug)
- Fixed SettingsExportTest.kt:70 xor on Byte → convert to Int
- Fixed SettingsExportTest.kt:115 take(4) for 5-char "EHK1:" header → take(5)
- Fixed SettingsExport.decrypt() to wrap AEADBadTagException as IllegalArgumentException
- Added RestrictedApi to disabled lint checks (MotionService.kt:111 CameraX internal API)
- scripts/check.sh passes twice in a row from clean state
- Initialized git repo, committed 72 files, pushed to evansmike881/Evans-HAKiosk
- Published release v1.0.1028147 to evansmike881/Evans-HAKiosk-Updates

# In progress
- None

# Next steps (numbered, concrete)
1. Install on tablet: adb install -r app/build/outputs/apk/debug/app-debug.apk
2. Verify QR generation works with the new fixes
3. When ready for production: use release keystore and Prepare-Update.ps1

# Open questions / blockers
- Debug-signed APK only; tablets with release-signed installation will reject it (signature mismatch)
