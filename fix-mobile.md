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
