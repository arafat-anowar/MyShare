# fix-mobile.md: PhotoSync Android Bug Fix Log

## Table of Contents
1. Rules
2. Severity and Status
3. Open Bugs
4. Fixed Bugs
5. Release Test Checklist

## 1. Rules
1. When a bug is found, add it to **Open Bugs** before changing any code.
2. Reproduce it, find the root cause, then fix it. Add a test where possible.
3. One bug per commit: `fix: MOB-001 short description`. Push immediately.
4. Verify the fix on a real device or PC.
5. **After verification, you must record the fix in Fixed Bugs** and remove its row from Open Bugs. A bug is not done until this entry is written.
6. Never delete entries from Fixed Bugs. If a bug returns, open a new ID and reference the old one.

## 2. Severity and Status
- **Critical:** data loss, corruption, or security issue
- **High:** crash or sync failure
- **Medium:** a feature behaves incorrectly
- **Low:** UI or cosmetic issue
- **Status:** Open, In Progress, Testing

## 3. Open Bugs
| ID | Found in | Severity | Problem | Status |
|---|---|---|---|---|
| MOB-002 | v0.9 | Medium | Android Lint reports MissingPermission on NotificationManagerCompat.notify because POST_NOTIFICATIONS check is wrapped in a helper method | In Progress |

## 4. Fixed Bugs
Newest first. Copy this template for each fix.

### MOB-001: BackupEngine capped first sync at 500 items
- Found in version: v0.9
- Fixed in version: v0.10
- Date fixed: 2026-12-17
- Severity: High
- Steps to reproduce: Queue more than 500 unsynced items and invoke `BackupEngine.runBackup(fullScan = true)`.
- Root cause: `BackupEngine.runBackup` queried `syncRepository.getQueuedItems(limit = 500)` once and marked `firstBackupCompleted = true` without draining remaining items.
- What was fixed: Fetch the full eligible queued set and run `deduplicateKnownHashes` in 500-item batches before updating `firstBackupCompleted`; added a 1,050-file bulk integrity test.
- Files changed: `BackupEngine.kt`, `BackupEngineTest.kt`, `app/build.gradle.kts`, `BuildConfigSanityTest.kt`, `fix-mobile.md`
- Commit: fix: MOB-001 drain full backup queue for large libraries
- Verified on: `:shared:test :app:testDebugUnitTest` (62 tests passed)

```
### MOB-000: Title
- Found in version:
- Fixed in version:
- Date fixed:
- Severity:
- Steps to reproduce:
- Root cause:
- What was fixed:
- Files changed:
- Commit:
- Verified on:
```

## 5. Release Test Checklist
- [ ] Background sync works after phone restart
- [ ] Resumes after Wi-Fi drops or app close
- [ ] Reconnects after the PC IP changes
- [ ] Denied or partial permissions handled
- [ ] 1,000+ photos and large videos sync
- [ ] Deleting on the phone keeps the PC copy
