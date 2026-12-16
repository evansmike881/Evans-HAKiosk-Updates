# Current goal
Investigate timeline inconsistency around v1.0.1028775 release; align local archive with GitHub; tidy project per global AGENTS.md rules.

# Done recently
- Release v1.0.1028775 published to GitHub at 10:19Z; APK downloaded and archived locally
- Investigated version gap: all Updates repo tags point to single commit 938c39c (not in local history)
- Verified 1028775 APK SHA256 matches release asset; no MqttLogExport class in either 1028775 or 1028147 APKs
- Local origin/master at b488ffa (FEATURE-1); HEAD f59d81a not pushed
- version-counter.properties: 1028832 (modified 11:12)
- `.gitattributes` created and committed

# In progress
- Project alignment: updating AGENTS.md with clean archive note, check.sh Git Bash requirement, Gotchas
- CHANGELOG.md sections for 1028147 and 1028775 drafted but not yet approved

# Next steps (numbered, concrete)
1. Commit AGENTS.md updates (Build archive survives clean, check.sh Git Bash, Gotchas, folder map with MqttLogExport)
2. Await CHANGELOG approval before adding release notes
3. Address ISSUE-1a: improve crash handler logging (record e.message, cause chain, top ~15 frames)

# Open questions / blockers
- v1.0.1028775 tag on GitHub Updates repo points to 938c39c which does not exist in local or origin history — possible force-push or separate clone; APK does not contain MqttLogExport despite release notes describing it
- CHANGELOG.md sections for 1028147 and 1028775 pending user approval
