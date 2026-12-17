# antigravity-mobile.md: PhotoSync Android Build Guide

Read `features-mobile.md`, `design-mobile.md`, and `fix-mobile.md` before starting.

## 1. Tech Stack
Kotlin, Jetpack Compose, Ktor client, Room, WorkManager, Coil.

Both apps live in one repository with a `shared/` Kotlin module (protocol, models, hashing).
Version numbers are the same for mobile and PC. For each version, build the PC part first.

## 2. Platform Requirements
- Permissions: `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `ACCESS_MEDIA_LOCATION`, `POST_NOTIFICATIONS`, `CAMERA`.
- When targeting SDK 37 or higher, handle the local network permission (`ACCESS_LOCAL_NETWORK`). Confirm in the official documentation.
- Warn the user if only selected photos are accessible.
- Detect new media with WorkManager content URI triggers, plus a periodic scan.
- Explain possible delays caused by battery optimization.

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
1. chore: create android app module

### 0.2 UI
2. ui: add android navigation
3. ui: add android home screen
4. ui: add settings screen shell

### 0.3 Pairing
5. feat: add QR scanner
6. feat: add certificate pinning
7. feat: store device key securely
8. feat: add mDNS discovery
9. feat: add manual IP connection
10. feat: add unpair
11. ui: show connection status

### 0.4 Upload
12. feat: request media permissions
13. feat: read photos from MediaStore
14. feat: read videos from MediaStore
15. feat: add android sync database
16. feat: add upload client
17. feat: add resumable upload

### 0.5 Auto sync
18. feat: add first full backup
19. feat: add sync worker
20. feat: detect new media
21. feat: add periodic scan
22. feat: add retry with backoff
23. feat: add Wi-Fi only option
24. feat: add charging only option
25. feat: add album selection
26. feat: add video sync toggle
27. feat: add pause and resume
28. feat: add sync now button
29. feat: add progress notification

### 0.6 Mobile gallery
30. ui: add photo grid
31. ui: group photos by date
32. ui: add album view
33. ui: add full screen viewer
34. ui: add zoom and swipe
35. ui: add video player
36. ui: add photo info sheet
37. ui: add sync badges

### 0.9 Testing
38. test: pairing
39. test: resume after disconnect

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

## 8b. V2 Build Plan (1.1 – 2.0)

### 1.1 Search
1. feat: add full-library search filters (type, date range, album, sync status)
2. ui: add dedicated search screen with suggestions and filter chips

### 1.2 Organization (Favorites & Custom Albums)
3. feat: add favorite media tracking in Room and viewer heart action
4. feat: add custom user albums in Room (create, rename, add/remove items)
5. ui: wire Favorites and custom albums into Albums, Collections, and Menu

### 1.3 Safe Trash
6. feat: add soft-delete trash store with 30-day retention (never deletes PC copy)
7. ui: add Trash screen with restore and permanent local delete

### 1.4 Sharing, Restore & Free Up Space
8. feat: add multi-select share and native Android share intent improvements
9. feat: add download and restore from PC to MediaStore (with mock server endpoints)
10. feat: add safe free-up-space workflow for verified SYNCED items only

### 1.5 Privacy (App Lock & Hidden Folder)
11. feat: add BiometricPrompt app lock and lock-on-background option
12. feat: add biometric-gated Private album (hidden folder) and wire Menu tile

### 1.6 Timeline & Map
13. feat: extract and index photo GPS coordinates in Room
14. ui: add month/year timeline fast-scrubber and photo locations view

### 1.9 Testing & 2.0 Release
15. test: add V2 search, favorites, trash, restore, and free-space integration tests
16. docs: update CHANGELOG and release v2.0

## 8c. V3 Build Plan (2.2 – 3.0) — Basic Editor

### 2.2 Editor Engine, Undo & Save as Copy
1. feat: add non-destructive image editor state, undo/redo history, and save-as-copy renderer
2. ui: add EditorScreen shell and wire Edit action in Viewer & Studio

### 2.3 Crop, Rotate & Flip
3. feat: add crop bounds, aspect ratio presets, 90-degree rotate, and horizontal/vertical flip transforms
4. ui: add interactive crop handles and transform controls in EditorScreen

### 2.4 Adjustments & Filters
5. feat: add ColorMatrix adjustments (brightness, contrast, saturation, warmth) and filter presets
6. ui: add live preview sliders and filter thumbnail strip in EditorScreen

### 2.5 Markup (Drawing, Text & Stickers)
7. feat: add freehand brush strokes, draggable text labels, and sticker overlays baked into exported copy
8. ui: add interactive markup canvas, color/brush controls, and text/sticker dialogs in EditorScreen

### 2.9 Testing & 3.0 Release
9. test: add V3 editor state, undo/redo, transforms, ColorMatrix, markup, and save-as-copy tests
10. docs: update CHANGELOG and release v3.0

## 8d. V4 Build Plan (3.1 – 4.0) — AI Studio (Processed on PC)

### 3.1 AI Service Client, Mock Endpoints & Job Queue
1. feat: add shared AI tool DTOs, local/PC job queue state, and mock `/ai/jobs` server endpoints
2. feat: add `AiStudioClient` and Room-persisted AI job tracker with retry and cancel support

### 3.2 Mask Brush & Object Erase / Background Tools
3. feat: add normalized binary/alpha mask PNG exporter for freehand brush selections
4. feat: add Erase object, Remove Background, and Blur Background job submission
5. ui: add interactive AI mask brush overlay and Erase / Background controls in Editor & Studio

### 3.3 Enhance, Upscale, Restore, Colorize & Deblur
6. feat: add AI Enhance, 2x/4x Upscale, Face/Photo Restore, Colorize, and Deblur operations
7. ui: add AI Studio enhancement sheet and live job progress / PC connection guard

### 3.4 Before/After Preview Compare & Save Copy
8. ui: add interactive split before/after comparison slider and non-destructive Save Copy workflow

### 3.9 Testing & 4.0 Release
9. test: add V4 AI client, mask encoding, job queue state machine, and mock PC roundtrip tests
10. docs: update CHANGELOG and release v4.0

## 8e. V5 Build Plan (4.1 – 5.0) — Generative AI Studio (Processed on PC)

### 4.1 PC GPU Check & Capabilities
1. feat: add `/ai/capabilities` DTOs, GPU check client API, and mock GPU profiles in `MockPhotoSyncServer`
2. ui: show PC GPU capability badge (VRAM/acceleration status and V5 model availability) in `AiStudioScreen` & `StudioScreen`

### 4.2 AI Add & Replace
3. feat: add `GENERATIVE_ADD` and `GENERATIVE_REPLACE` operations requiring mask + text prompt
4. ui: add Add/Replace prompt input, suggestion chips, and masked overlay in `AiStudioScreen`

### 4.3 Expand Canvas & Sky Replacement
5. feat: add `EXPAND_CANVAS` (expand directions & aspect preset) and `SKY_REPLACE` operations in shared protocol, Room `AiJobEntity`, and `MockPhotoSyncServer`
6. ui: add Expand direction/aspect selector and Sky preset + custom sky prompt controls in `AiStudioScreen`

### 4.4 Style Transfer & Text Prompt Editing
7. feat: add `STYLE_TRANSFER` and `PROMPT_EDIT` operations with style preset & guidance controls
8. ui: add Style preset cards and Prompt Edit composer in `AiStudioScreen` with Before/After compare & Save Copy

### 4.9 Testing & 5.0 Release
9. test: add V5 GPU capability check, prompt/expand parameter validation, and pinned TLS mock roundtrip tests
10. docs: update CHANGELOG and release v5.0

## 8f. V6 Build Plan (5.1 – 6.0) — Smart Gallery

### 5.1 Smart Indexing Pipeline & Semantic Text Search
1. feat: add Room v9 smart media metadata (OCR text, scene tags, perceptual hash, blur score) and background indexer
2. ui: upgrade SearchScreen with natural-language semantic tag, OCR, and smart-category queries

### 5.2 Duplicate & Blurry Photo Cleanup
3. feat: add perceptual/MD5 duplicate clustering and Laplacian sharpness / blurry photo detector
4. ui: add Smart Cleanup screen to review duplicate groups and blurry shots for safe local Trash

### 5.3 People / Face Groups & OCR Document Scanner
5. feat: add on-device face detection grouping (FaceCluster repository) and ML-free/Android TextRecognizer OCR extraction
6. ui: add People / Faces grid, editable person labels, and copyable OCR text sheet in Collections & Viewer

### 5.4 Auto Albums & Memories Stories
7. feat: add automatic trip/event Auto Albums and curated Memories highlights generator
8. ui: wire Smart Albums, Memories carousels, and People/Cleanup tiles into CollectionsScreen

### 5.9 Testing & 6.0 Release
9. test: add V6 smart indexing, duplicate/blur detection, OCR search, face clustering, and memories tests
10. docs: update CHANGELOG and release v6.0

## 10. Agent Rules
1. One task at a time: build, test, commit, push.
2. Ask before adding anything outside `features-mobile.md`.
3. Log a bug in `fix-mobile.md` before fixing it, and record the fix afterwards.
4. After each `0.x`, update CHANGELOG, tag, and ask the user to test.
