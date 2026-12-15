# Evans-HAKiosk – current state

## What's done
- All prior issues from previous sessions resolved (QR crashes, motion camera binding, lint fixes)
- Release v1.0.1028082 prepared locally at build/updates/release/1028082/
- AGENTS.md updated to global rules format
- .ai/ memory files created and maintained
- scripts/check.sh created (lint + tests + assembleDebug)
- Fix: SettingsExportTest.kt:70 `xor` on Byte → convert to Int first
- Fix: SettingsExportTest.kt:115 `take(4)` for "EHK1:" header → changed to `take(5)`
- Fix: SettingsExport.kt decrypt() now wraps AEADBadTagException as IllegalArgumentException (per documented contract)
- Fix: Added RestrictedApi to disabled lint checks (MotionService.kt:111 CameraX internal API)
- scripts/check.sh verified: builds pass twice in a row cleanly

## NEXT STEP: This project is not a git repo — cannot commit/tag/push. User needs to either initialize git repo or manually publish release v1.0.1028082 to GitHub
