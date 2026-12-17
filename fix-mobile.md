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

## 4. Fixed Bugs
Newest first. Copy this template for each fix.

### MOB-004: Missing coil-video decoder for video thumbnails
- Found in version: v1.1
- Fixed in version: v1.1 (hotfix)
- Date fixed: 2026-12-17
- Severity: Medium
- Steps to reproduce: Open Pictures or Albums grid containing `.mp4` videos; Coil had no video frame decoder configured.
- Root cause: `io.coil-kt.coil3:coil-video` was missing from Gradle dependencies.
- What was fixed: Added `coil-video` (`3.4.0`) to `gradle/libs.versions.toml` and `app/build.gradle.kts`.
- Files changed: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `fix-mobile.md`
- Commit: fix: MOB-004 add coil-video decoder for video thumbnails
- Verified on: `:app:testDebugUnitTest`, `:app:assembleDebug`, and physical device `SM_A166P` (`R94XB0CQTQF`)

### MOB-003: Gallery photos did not scan or display before PC pairing
- Found in version: v1.1
- Fixed in version: v1.1 (hotfix)
- Date fixed: 2026-12-17
- Severity: High
- Steps to reproduce: Install and open app on a phone with media permission granted before pairing any PC; Pictures screen shows "Pair your PC to start backing up photos." with 0 photos.
- Root cause: `MainActivity` wrapped `backupEngine.scanLibrary()` inside `if (credentials != null)`, so MediaStore was never queried when unpaired.
- What was fixed: Triggered `backupEngine.scanLibrary()` whenever `mediaAccessLevel != MediaAccessLevel.Denied` on launch, preference change, and `ON_RESUME`, independent of PC pairing; added regression unit test in `BackupEngineTest`.
- Files changed: `MainActivity.kt`, `BackupEngineTest.kt`, `fix-mobile.md`
- Commit: fix: MOB-003 scan local media library without PC pairing
- Verified on: `:shared:test :app:testDebugUnitTest` (67 tests passed) and physical device `SM_A166P` (`R94XB0CQTQF`)

### MOB-002: Android Lint MissingPermission on notification post
- Found in version: v0.9
- Fixed in version: v0.10
- Date fixed: 2026-12-17
- Severity: Medium
- Steps to reproduce: Run `.\gradlew.bat :app:lintDebug`.
- Root cause: `SyncNotificationManager.notifyResult` checked `POST_NOTIFICATIONS` inside a separate private helper method (`hasPostNotificationPermission()`), which Android Lint's permission flow analyzer did not inline.
- What was fixed: Inlined `ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)` guard directly in `SyncNotificationManager.notifyResult`.
- Files changed: `SyncNotificationManager.kt`, `fix-mobile.md`
- Commit: fix: MOB-002 satisfy explicit POST_NOTIFICATIONS lint check
- Verified on: `:app:lintDebug`, `:app:assembleRelease`, and `:app:testDebugUnitTest` (0 lint errors, 62 tests passed)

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
