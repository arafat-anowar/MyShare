# antigravity-pc.md: PhotoSync Windows Build Guide

Read `features-pc.md`, `design-pc.md`, and `fix-pc.md` before starting.

## 1. Tech Stack
Kotlin, Compose Multiplatform Desktop, Ktor server (HTTPS), Room, Coil, JmDNS. Python FastAPI AI service from V4.

Both apps live in one repository with a `shared/` Kotlin module (protocol, models, hashing).
Version numbers are the same for mobile and PC. For each version, build the PC part first.

## 2. Platform Requirements
- Target Windows 10 and 11 and package as `.msi`.
- Allow the server through Windows Firewall on private networks only.
- Store keys and the certificate in the user's app data folder.
- Keep running in the system tray.

## 3. Phone to PC Connection
1. On first run, the PC app creates a self-signed certificate and starts the server.
2. The PC shows a QR code containing `{ip, port, certFingerprint, pairingToken}`. The token is single use and expires in 2 minutes.
3. The phone scans it and calls `POST /pair`. After the user clicks "Allow" on the PC, the phone receives a device key, stored encrypted with Android Keystore.
4. If the PC's IP changes, rediscover it through mDNS (`_photosync._tcp`) using NsdManager on Android and JmDNS on PC.
5. Reject a mismatched certificate and any request without a valid device key.
6. Provide manual IP entry as a fallback. Never require router port forwarding.

### API
| Endpoint | Purpose |
|---|---|
| `POST /pair` | Pair a device |
| `GET /ping` | Check availability |
| `POST /files/check` | Return hashes missing on the PC |
| `POST /upload/init` | Start an upload session |
| `PUT /upload/{id}/chunk` | Send a 4 MB chunk |
| `POST /upload/{id}/complete` | Verify hash and finalize |
| `GET /media` | List media |
| `GET /media/{id}/thumb` | Get a thumbnail |

## 5. Data Safety Rules
- Write to a temporary file and rename only after the hash matches.
- Rename on filename conflicts. Never overwrite.
- Never propagate phone deletions to the PC.
- Sanitize upload paths to block path traversal.
- Never commit keystores, tokens, API keys, or personal photos.

## 6. Versioning
- V1 development: `0.1, 0.2 ... 0.9, 0.10, 0.11 ...`
- `0.9` is followed by `0.10`. Use `1.0` only for the release-ready build.
- Increase Android `versionCode` with every build.
- V2 development uses `1.1, 1.2 ...` and releases as `2.0`. Later releases follow the same pattern.

**Definition of release ready**
- All features for the version are complete.
- No open Critical or High bugs in `fix.md`.
- Tested on a real phone and PC.
- A sync of 1,000+ files finishes with none missing or corrupted.
- APK and Windows installer work.

## 7. Git Workflow
- One small feature or fix per commit, pushed immediately.
- Commit prefixes: `feat`, `fix`, `ui`, `test`, `docs`, `refactor`, `chore`.
- The build must pass before committing.
- No empty or artificial commits. The 100+ target comes from small, real units of work.
- Tag every version and publish a GitHub Release for each major release.

## 8. V1 Build Plan
One line is one commit.

### 0.1 Setup
1. chore: init repo and .gitignore
2. docs: add features, build guide, and fix log
3. docs: add README
4. chore: add Gradle version catalog
5. chore: create shared module
6. chore: create desktop app module
7. chore: add GitHub Actions build

### 0.2 UI
8. ui: add shared color theme
9. ui: add dark and light mode
10. ui: add desktop sidebar
11. ui: add desktop home screen

### 0.3 Pairing
12. feat: add device and media models
13. feat: add desktop Ktor server
14. feat: generate TLS certificate
15. feat: add ping endpoint
16. feat: show pairing QR
17. feat: add pair endpoint
18. feat: add device key authentication
19. feat: add mDNS advertising

### 0.4 Upload
20. feat: add SHA-256 hashing
21. feat: add desktop media database
22. feat: add file check endpoint
23. feat: add upload init endpoint
24. feat: add chunk upload endpoint
25. feat: verify and finalize upload
26. feat: organize by year and month
27. feat: preserve date and EXIF
28. feat: handle filename conflicts

### 0.7 PC gallery
29. feat: generate thumbnails
30. ui: add desktop photo grid
31. ui: group by date on desktop
32. ui: add desktop albums
33. ui: add desktop viewer
34. ui: add keyboard navigation
35. ui: add desktop video opening
36. ui: add desktop photo info

### 0.8 PC features
37. feat: add backup folder picker
38. feat: add system tray
39. feat: add auto start
40. feat: add storage usage
41. feat: add disk full warning
42. ui: add sync history

### 0.9 Testing
43. test: hashing
44. test: chunk upload
45. test: duplicate handling
46. test: path sanitization
47. feat: add unpair on desktop

After 0.9, fix bugs as 0.10, 0.11 and so on, then release 1.0.

## 9. Later Releases
| Release | Build order |
|---|---|
| V2 | Search, favorites, albums, trash, sharing, restore, free space, multi-device, app lock, timeline and map |
| V3 | Editor engine, crop and rotate, adjustments, filters, markup, undo, save as copy |
| V4 | AI service, job queue, mask brush, erase, background, enhance, upscale, restore, colorize, deblur |
| V5 | GPU check, add and replace, expand, sky, style, prompt editing |
| V6 | Indexing, text search, faces, duplicates, OCR, auto albums, memories |

Before each release, write its commit list and get the user's approval.

## 10. Agent Rules
1. One task at a time: build, test, commit, push.
2. Ask before adding anything outside `features-pc.md`.
3. Log a bug in `fix-pc.md` before fixing it, and record the fix afterwards.
4. After each `0.x`, update CHANGELOG, tag, and ask the user to test.
