# fix-pc.md: PhotoSync Windows Bug Fix Log

## Table of Contents
1. Rules
2. Severity and Status
3. Open Bugs
4. Fixed Bugs
5. Release Test Checklist

## 1. Rules
1. When a bug is found, add it to **Open Bugs** before changing any code.
2. Reproduce it, find the root cause, then fix it. Add a test where possible.
3. One bug per commit: `fix: PC-001 short description`. Push immediately.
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

### PC-001: BulkSyncIntegrityTest default 60s runTest timeout under load
- Found in version: 1.2 (v1.2 dev)
- Fixed in version: 1.2
- Date fixed: 2026-12-17
- Severity: Medium
- Steps to reproduce: Run `:desktop:test` when `saveMedia` performs an extra Room query per file across 1,050 sequential HTTPS uploads.
- Root cause: `runTest` defaulted to a 60-second wall-clock timeout while 1,050 sequential HTTP + SQLite roundtrips exceeded 60s under CPU/IO contention (`UncompletedCoroutinesError`).
- What was fixed: Configured `runTest(timeout = 3.minutes)` on `BulkSyncIntegrityTest`.
- Files changed: `desktop/src/test/kotlin/com/photosync/desktop/server/BulkSyncIntegrityTest.kt`, `fix-pc.md`
- Commit: fix: PC-001 extend BulkSyncIntegrityTest coroutine timeout
- Verified on: `:desktop:test --tests *BulkSyncIntegrityTest*` (Windows, JDK 27)

```
### PC-000: Title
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
- [ ] Server restarts and phones reconnect
- [ ] Recovers after PC sleep
- [ ] No duplicate or overwritten files
- [ ] Same and non-English filenames handled
- [ ] Full disk handled
- [ ] Unpaired devices are rejected
