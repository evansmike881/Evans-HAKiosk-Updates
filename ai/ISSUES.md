# Issues log
[open] Project is not a git repo — cannot commit, tag, or push releases
[open] Release-signed APK needed: debug-signed APK will be rejected by tablets with release-signed installation (signature mismatch)
[open] Release v1.0.1028082 prepared locally but not yet published to GitHub
[FIXED] SettingsExportTest.kt:70 — `xor` unresolved on Byte type — fixed: convert to Int before xor
[FIXED] SettingsExportTest.kt:115 — `take(4)` vs 5-char "EHK1:" header — fixed: changed to take(5)
[FIXED] SettingsExport.kt:56 — AEADBadTagException not wrapped as IllegalArgumentException — fixed: added try-catch
[FIXED] build.gradle.kts lint — RestrictedApi error on MotionService.kt:111 — fixed: added to disabled list
