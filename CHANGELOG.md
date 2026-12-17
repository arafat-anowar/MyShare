# Changelog

All notable changes to PhotoSync Android are documented in this file.

## [6.0] - 2026-12-17
- Marked PhotoSync Android **V6.0 (Smart Gallery)** ready for release (`versionCode` 60, `versionName` "6.0"), completing milestones **5.1 – 6.0**:
  - Upgraded Room database schema to v9 (`MIGRATION_8_9`) adding `perceptualHash`, `blurScore`, `faceCount`, `sceneTags`, `ocrText`, and `smartIndexed` columns on `sync_media` alongside `face_clusters` and `face_cluster_media` (`FaceClusterEntity`, `FaceClusterDao`, `FaceClusterRepository`).
  - Added on-device `SmartMediaAnalyzer` (64-bit `dHash` perceptual hashing, 3×3 Laplacian sharpness scoring, `android.media.FaceDetector` face signature clustering, visual color/scene auto-tagging, and EXIF/document OCR text snapshot indexing) integrated cleanly into `BackupEngine.scanLibrary` (`updateSmartMetadataBatch`).
  - Upgraded `MediaSearchEngine` & `SearchScreen` with natural-language semantic queries across OCR text, scene keywords, detected face attributes, and user-named People labels, plus smart category pills (`Documents & Text`, `People`, `Scenic & Sky`, `Studio Edits`, `Blurry`).
  - Added `SmartCleanupEngine` & `SmartCleanupScreen` to group exact SHA-256 and near-duplicate `dHash` photo clusters (marking best/sharpest shot to keep) alongside blurry shot review with safe local Trash actions.
  - Added `PeopleScreen` for browsing face clusters and naming people, and added copyable **Detected text** & **Smart tags** to `PhotoInfoBottomSheet` in `MediaViewerScreen`.
  - Added `MemoriesGenerator` generating **Memories & Stories** carousels and **Smart Auto Albums** wired directly into `CollectionsScreen`.
- Verified across `46` test suites (`112` tests, 0 failures, `SmartGalleryV6Test`), Android Lint, benchmark APK, and R8-minified release APK builds.

## [5.0] - 2026-12-17
- Marked PhotoSync Android **V5.0 (Generative AI Studio — Processed on PC)** ready for release (`versionCode` 59, `versionName` "5.0"), completing milestones **4.1 – 4.9**:
  - Added PC GPU capability verification (`GET /ai/capabilities`, `AiCapabilitiesResponse`, GPU/VRAM status badges in `AiStudioScreen` and `StudioScreen`) with clean V5 lock guards when PC GPU is absent.
  - Added Generative **Add** (`GENERATIVE_ADD`) and **Replace** (`GENERATIVE_REPLACE`) operations combining freehand binary PNG masks with text prompts and quick prompt suggestions.
  - Added **Expand Canvas** (`EXPAND_CANVAS`) with direction/ratio modes (`AiExpandDirection`: `All sides`, `Wide 16:9`, `Tall 9:16`, `Left`, `Right`, `Top`, `Bottom`) and visual expansion boundary overlay.
  - Added **Sky Replacement** (`SKY_REPLACE`), **Style Transfer** (`STYLE_TRANSFER` presets), and natural-language **Prompt Editing** (`PROMPT_EDIT`) with strength control, Before/After compare slider, and non-destructive **Save Copy**.
  - Upgraded Room schema to v8 (`MIGRATION_7_8`) persisting `prompt`, `expandDirection`, and `stylePreset` across queue restarts/retries.
- Verified across `45` test suites (`106` tests, 0 failures, `V5GenerativeAiTest`), Android Lint, benchmark APK, and R8-minified release APK builds.

## [4.0] - 2026-12-17
- Marked PhotoSync Android **V4.0 (AI Studio — Processed on PC)** ready for release (`versionCode` 57, `versionName` "4.0"), completing milestones **3.1 – 3.9**:
  - Added shared V4 AI protocol DTOs (`AiOperationType`, `AiRemoteJobStatus`, `AiCreateJobRequest`, `AiJobStatusResponse`), `/ai/jobs` REST endpoints (`ApiEndpoints`), and matching mock PC AI endpoints in `MockPhotoSyncServer`.
  - Built certificate-pinned `AiStudioClient`, Room v7 `AiJobEntity` / `AiJobDao` (`MIGRATION_6_7`) job queue with retry/cancel persistence, and `AiJobManager` with SHA-256 verified downloads.
  - Built `AiMaskEncoder` generating binary black/white PNG masks aligned with scaled source dimensions.
  - Built full-screen `AiStudioScreen` supporting **Erase Object** (freehand mask brush), **Remove BG**, **Blur BG**, **Enhance**, **Upscale 2x**, **Upscale 4x**, **Restore**, **Colorize**, and **Deblur**, paired/online PC guard, live progress bar, interactive **Before / After** split comparison slider, and non-destructive **Save Copy** to `Pictures/PhotoSync Edits`.
  - Wired **AI Studio** from `MediaViewerScreen` bottom pill and upgraded `StudioScreen` with quick-edit strips and live AI job queue management.
- Verified across `44` test suites (`103` tests, 0 failures, `AiStudioIntegrationTest`), Android Lint, benchmark APK, and R8-minified release APK builds.

## [3.0] - 2026-12-17
- Marked PhotoSync Android **V3.0 (Basic Editor)** ready for release (`versionCode` 56, `versionName` "3.0"), completing milestones **2.2 – 2.9**:
  - Non-destructive editor state (`PhotoEditState`) with 40-step bounded undo/redo/reset stack (`EditorHistory`).
  - EXIF-oriented preview decoding and safe JPEG copy exporter (`EditorImageExporter`) writing edited photos to `Pictures/PhotoSync Edits` via `MediaStore` (`IS_PENDING`) while never overwriting originals.
  - Crop, aspect ratio presets (`Free`, `1:1`, `4:3`, `3:4`, `16:9`), 90° CW/CCW rotation, horizontal/vertical flip (`EditorTransformMath`), and interactive corner-drag crop handles (`EditorScreen`).
  - Live `ColorMatrix` adjustments (`Brightness`, `Contrast`, `Saturation`, `Warmth`) and 7 filter presets (`Original`, `Vivid`, `Mono`, `Warm`, `Cool`, `B&W Hi`, `Fade`) rendered on GPU and baked on export (`EditorColorMatrix`).
  - Interactive markup tools (`Draw` brush with 7 colors and S/M/L stroke weights, draggable `Text` labels, and quick emoji `Sticker` overlays).
  - Launched from both **Edit** in the full-screen `MediaViewerScreen` pill and quick-edit strip in **Menu → Studio** (`StudioScreen`).
- Verified across `43` unit & integration suites (`99` tests, 0 failures, `EditorEngineTest`), Android Lint, benchmark APK, and R8-minified release APK builds.

## [2.1] - 2026-12-17
- Tuned Coil 3 `SingletonImageLoader` (`25%` memory cache, `64 MB` disk cache, `VideoFrameDecoder`, `4`-thread IO parallelism cap, `crossfade(false)`) in `PhotoSyncApp` and added bounded pixel sizing (`ThumbnailRequests`: `280px` grids, `360px` album covers, `128px` filmstrip, `2048px` viewer previews) to stop full-resolution decoding during fast scrolls (`versionCode` 54, `versionName` "2.1").
- Eliminated scroll-frame composition invalidation and startup UI stalls: Layout-phase `TimelineFastScrubber` offset deferral, single-transaction Room batch updates (`updateLocationsBatch`) preventing 150x gallery re-emissions during GPS indexing, `Dispatchers.Default` offloading for `DateGrouping` & `buildAlbumSummaries`, and zero-`Surface` grid item/sync badges (`PhotoGridComponents`).
- Added `contentType` slots across all `LazyVerticalGrid` / `LazyRow` feeds, leaf-scoped selection reads (`isSelectedProvider`), cached `drawWithCache` album cover gradients, and solid opaque `DateSectionHeader` backgrounds.
- Smoothed animations (`140ms–220ms` `FastOutSlowInEasing` `NavHost` transitions, single-pass `GalleryMenuOverlay`, GPU spring double-tap zoom, `beyondViewportPageCount = 1`) and enabled R8 shrinking + Keep rules (`proguard-rules.pro`) with a locally-signable non-debuggable `benchmark` APK buildType.

## [2.0] - 2026-12-17
- Marked PhotoSync Android **V2.0** ready for release (`versionCode` 53, `versionName` "2.0"), unifying all V2 gallery, organization, protection, recovery, and discovery features:
  - Full-library multi-token search & filters (`MediaSearchEngine`, `SearchScreen`).
  - Favorites & custom virtual albums (`CustomAlbumRepository`, `CustomAlbumDetailScreen`).
  - Safe local Trash with 30-day retention & Android confirmation (`TrashScreen`, `LocalMediaDeleter`) while never deleting PC backups.
  - Multi-select sharing (`MediaShareHelper`), SHA-256-verified Restore from PC (`MediaRestoreManager`, `RestoreScreen`), and verified PC-checked **Free up space** (`FreeUpSpacePlanner`, `FreeUpSpaceScreen`).
  - Biometric App Lock with lock-on-background & `FLAG_SECURE` (`AppLockPolicy`, `AppLockScreen`) plus biometric-gated **Private album** hidden folder (`PrivateAlbumScreen`).
  - Offline EXIF/video GPS coordinate indexing (`GpsCoordinateExtractor`), draggable month/year timeline fast-scrubber (`TimelineFastScrubber`), and clustered **Locations** explorer (`LocationsScreen`).
  - Clean 8-item **Menu** popup (`Videos`, `Favorites`, `Recent`, `Shot types`, `Private album`, `Trash`, `Settings`, `Studio`) with backup/sync/management utilities organized in **Settings**.
- Verified end-to-end across `41` test suites (`91` tests, 0 failures), Android Lint, debug APK, and release APK builds (`V2EndToEndIntegrationTest`).

## [1.6] - 2026-12-17
- Added Room v6 GPS coordinate indexing (`latitude`, `longitude`, `locationIndexed`, `MIGRATION_5_6`) and `GpsCoordinateExtractor` using `androidx.exifinterface` + video ISO-6709 parsing (`BackupEngine.indexPendingLocations`, `GpsCoordinateExtractorTest`, `versionCode` 50, `versionName` "1.6").
- Added right-edge draggable month/year `TimelineFastScrubber` (`TimelineIndex` with exact sticky-header offsets, `TimelineIndexTest`) on the **Pictures** grid (`HomeScreen`, `versionCode` 51).
- Added offline-capable `LocationsScreen` plotting spatial photo clusters, area drill-down grid, `?locationKey=` viewer swiping, external **Open in Maps** intent, and entry points in `CollectionsScreen` & `GalleryMenuOverlay`.

## [1.5] - 2026-12-17
- Added `BiometricPrompt` app lock and lock-on-background preference (`AppLockPolicy`, `BiometricAuthenticator`, `AppLockScreen`, `SyncPreferences`, `FLAG_SECURE`, and **Privacy** group in `SettingsScreen`, `versionCode` 48, `versionName` "1.5").
- Added Room v5 `isHidden` tracking (`PhotoSyncDatabase` `MIGRATION_4_5`) keeping hidden photos/videos out of Pictures, Albums, Favorites, and Search while preserving backup status (`SyncRepository.moveToPrivate` / `removeFromPrivate`, `PrivateAlbumTest`, `versionCode` 49).
- Added biometric-gated `PrivateAlbumScreen` with **Hide** / **Unhide** / **Share** / **Trash** actions in Pictures selection bar, `MediaViewerScreen` menu, and `GalleryMenuOverlay` (**Private**, **Restore**, and **Free up** tiles).

## [1.4] - 2026-12-17
- Added multi-select **Share** actions in `HomeScreen` and `CustomAlbumDetailScreen` alongside single-item viewer sharing using `MediaShareHelper` (`Intent.ACTION_SEND` / `ACTION_SEND_MULTIPLE` with `FLAG_GRANT_READ_URI_PERMISSION`, `versionCode` 45, `versionName` "1.4").
- Added remote PC backup browsing, SHA-256 verified downloads, and atomic MediaStore restoration (`MediaRestoreManager`, `UploadClient.listRemoteMedia` / `downloadRemoteFile`, `GET /media/{id}/file` mock endpoint, and `RestoreScreen` wired from Collections & Settings, `versionCode` 46).
- Added safe **Free up space** workflow (`FreeUpSpacePlanner` and `FreeUpSpaceScreen`, `versionCode` 47) that queries `/files/check` against the paired PC and permits local phone deletion via Android `MediaStore.createDeleteRequest` strictly for non-trashed `SYNCED` items verified present on the PC.

## [1.3] - 2026-12-17
- Added Room v4 soft-delete trash tracking (`trashedAtMillis`) and `TrashRetentionPolicy` with 30-day local retention and automatic expired cleanup while keeping PC backups untouched (`versionCode` 44, `versionName` "1.3").
- Added `TrashScreen` with countdown badges, multi-select **Restore**, **Empty** / **Delete forever** using Android's `MediaStore.createDeleteRequest` (`LocalMediaDeleter`), plus Move-to-Trash actions in `MediaViewerScreen`, `HomeScreen`, `CollectionsScreen`, and `GalleryMenuOverlay`.

## [1.2] - 2026-12-17
- Fixed `MOB-003` (scan local media library even before PC pairing) and `MOB-004` (`coil-video` decoder for video thumbnails), plus streamlined the Pictures header bar with status box and no `Today` progress line (`versionCode` 43, `versionName` "1.2").
- Added Room v2 `isFavorite` tracking, thumbnail favorite badges, and heart toggle inside `MediaViewerScreen`.
- Added Room v3 custom virtual albums (`CustomAlbumEntity`, `CustomAlbumMediaCrossRef`, `CustomAlbumDao`, `CustomAlbumRepository`) with create, rename, add/remove items, and delete support.
- Wired **Favorites** and custom **My albums** sections into `AlbumsScreen`, `CollectionsScreen`, `GalleryMenuOverlay`, `CustomAlbumDetailScreen`, and multi-select **Album** picker in `HomeScreen`.

## [1.1] - 2026-12-17
- Added full-library `MediaSearchEngine` supporting multi-token text search (filename, album, path, date keywords, photo/video type) plus date range, media type, album, and sync status filters (`versionCode` 42, `versionName` "1.1").
- Added dedicated One UI-style `SearchScreen` with filter chips, top album suggestion pills, live results grid, and direct viewer integration; wired Search buttons from Pictures, Albums, and Collections.

## [1.0] - 2026-12-17
- Marked PhotoSync Android V1.0 ready for release (`versionCode` 41, `versionName` "1.0") with QR pairing, pinned TLS, mDNS discovery, manual reconnect, encrypted credentials, resumable 4 MB chunked uploads, background WorkManager sync, Wi-Fi/charging constraints, album & video filtering, One UI-style Pictures/Albums/Collections/Menu gallery, filmstrip viewer, Media3 playback, photo info sheet, and thumbnail sync badges.
- Verified with Android Lint (0 errors), shared + app unit/integration suites (including pairing, disconnect-resume, and 1,050-file bulk integrity tests), debug APK, and release APK builds.

## [0.10] - 2026-12-17
- Resolved `MOB-001` (`BackupEngine` full queue draining for libraries over 500 items with 1,050-file integrity test).
- Resolved `MOB-002` (explicit `POST_NOTIFICATIONS` permission check in `SyncNotificationManager` passing Android Lint).

## [0.9] - 2026-12-17
- Updated version to `0.9` (`versionCode` 38–39) and updated gallery navigation/date header tests alongside the One UI-style floating pill navigation bar, 4-column Pictures timeline, 3-column rounded Albums grid, Collections view, Menu sheet, and viewer filmstrip scrubber.
- Added end-to-end pairing integration suite against `MockPhotoSyncServer` covering QR payload parsing, certificate fingerprint rejection, expired tokens, manual endpoint validation, mDNS endpoint rediscovery, and unpairing (`PairingIntegrationTest`).
- Added disconnect/recovery integration suite covering mid-batch network drops, offline windows, pause/resume checkpointing, duplicate-free completion verification, and server restart recovery (`ResumeAfterDisconnectTest`).

## [0.6] - 2026-12-17
- Added 3-column Photos grid on the Home screen backed by `SyncMediaDao` (`versionCode` 30–37, `versionName` "0.6").
- Grouped timeline photos and videos by date (`Today`, `Yesterday`, or formatted date) with sticky section headers (`DateGrouping`).
- Added album detail grid screen (`album/{albumName}`) navigated from clickable album cards on the Albums tab (`AlbumDetailScreen`).
- Added full-screen media viewer (`viewer/{mediaId}?album={albumName}`) with edge-to-edge layout, tap-to-toggle overlay bars, share, and info actions (`MediaViewerScreen`).
- Added pinch-to-zoom, double-tap zoom, pan, and horizontal swipe paging across photos and videos (`ZoomableMediaImage`).
- Added inline Media3 ExoPlayer video playback (`media3-exoplayer` / `media3-ui` `1.10.0`) inside the full-screen viewer (`VideoPlayerView`).
- Added modal photo/video info bottom sheet displaying filename, date, dimensions/duration, file size, MIME type, path, album, and sync status (`PhotoInfoSheet`).
- Added subtle pending, uploading, and failed sync status badges on gallery thumbnails while hiding badges for synced items (`ThumbnailSyncBadge`).

## [0.5] - 2026-12-17

### Added
- Persistent backup preferences (`SyncPreferencesStore`) and `BackupEngine` for first full backup, incremental scans, and `/files/check` deduplication (`feat: add first full backup`).
- WorkManager `SyncWorker` and `SyncScheduler` (`feat: add sync worker`).
- `MediaObserverWorker` watching image and video MediaStore content URI triggers (`feat: detect new media`).
- `PeriodicScanWorker` running 6-hour reconciliation scans (`feat: add periodic scan`).
- Exponential backoff retry policy (`30s`) and per-item retry cap (`feat: add retry with backoff`).
- Persisted `Wi-Fi only` (`NetworkType.UNMETERED`) and `Charging only` (`setRequiresCharging`) scheduling constraints (`feat: add Wi-Fi only option`, `feat: add charging only option`).
- Two-column `AlbumsScreen` with per-album backup switches and queue filtering (`feat: add album selection`).
- Video sync toggle filtering and rescanning (`feat: add video sync toggle`).
- `SyncController` pause and resume controls (`feat: add pause and resume`).
- Full `SyncScreen` (`Sync now`, overall progress, current file thumbnail, failed list with retry, and battery optimization notice) + live `SyncThreadBar` updates on `HomeScreen` (`feat: add sync now button`).
- Low-importance foreground `dataSync` progress notification and completion summary via `SyncNotificationManager` (`feat: add progress notification`).

## [0.4] - 2026-12-17

### Added
- Runtime media permissions manager (`MediaPermissions`) supporting Android 9–17 (including `READ_MEDIA_VISUAL_USER_SELECTED` partial-access warning banner and Android 17 `ACCESS_LOCAL_NETWORK`) (`feat: request media permissions`).
- `MediaStoreScanner` for photos preserving original quality/EXIF via `MediaStore.setRequireOriginal` (`feat: read photos from MediaStore`).
- Video scanning (`MediaStore.Video`) and unified newest-first library sorting (`feat: read videos from MediaStore`).
- Room sync database (`PhotoSyncDatabase`, `SyncMediaEntity`, `AlbumSelectionEntity`, DAOs, `SyncRepository`) with KSP (`feat: add android sync database`).
- Authenticated, certificate-pinned `UploadClient` for `/files/check`, `/upload/init`, 4 MB `/upload/{id}/chunk`, and `/upload/{id}/complete` (`feat: add upload client`).
- Resumable upload coordinator (`ResumableUploader`) and offset-aware `MockPhotoSyncServer` resume support (`feat: add resumable upload`).

## [0.3] - 2026-12-17

### Added
- CameraX + ML Kit QR scanner pairing screen with 3-step guide and QR payload validation (`feat: add QR scanner`).
- SHA-256 certificate pinning (`PinnedX509TrustManager`, `PinnedHttpClientFactory`) and `MockPhotoSyncServer` + CLI runner (`:shared:runMockServer`) implementing the V1 API table (`feat: add certificate pinning`).
- Android Keystore AES-256-GCM encrypted `deviceKey` storage (`DeviceCredentialStore`) and `POST /pair` repository (`feat: store device key securely`).
- `NsdManager` mDNS discovery for `_photosync._tcp.` and Android 17 `ACCESS_LOCAL_NETWORK` permission handling (`feat: add mDNS discovery`).
- Manual IP connection fallback dialog (`ManualConnectDialog`, `ManualConnectionValidator`) for pairing and endpoint reconnection (`feat: add manual IP connection`).
- Unpair confirmation dialog and Keystore key cleanup (`feat: add unpair`).
- Live `ConnectionMonitor` (`GET /ping` + mDNS fallback) wired into `HomeScreen`, `PcStatusChip`, and `Sync` tab (`ui: show connection status`).

## [0.2] - 2026-12-17

### Added
- Docked Material 3 bottom navigation bar (`Photos`, `Albums`, `Sync`, `Settings`) with `NavHost` state preservation (`ui: add android navigation`).
- Photos home screen with `PhotoSync` top bar, accessible `PcStatusChip`, signature `SyncThreadBar` progress line respecting reduced motion, and `design-mobile.md` empty/offline/permission/unpaired states (`ui: add android home screen`).
- Grouped Settings screen shell with PC connection status, `Wi-Fi only`, `Charging only`, `Videos` toggles, live `System` / `Light` / `Dark` theme switcher, and `Unpair PC` action (`ui: add settings screen shell`).

## [0.1] - 2026-12-17

### Added
- Initialized standalone Android Gradle project inside `Android Build/` with Gradle 9.6.0 wrapper and AGP 9.5.3 (`compileSdk = 37`, `targetSdk = 37`, `minSdk = 26`).
- Created `:shared` Kotlin module containing V1 protocol DTOs, API endpoint constants, and `Sha256Hasher` utilities with unit tests.
- Created `:app` Android module (`versionCode = 1`, `versionName = "0.1"`) with Jetpack Compose, Material 3 (`design-mobile.md` dark/light tokens), Ktor, Room, WorkManager, Coil dependencies, required V1 permissions (including `ACCESS_LOCAL_NETWORK` for Android 17), and a minimal launchable setup placeholder screen.
- Added `.gitignore`, `README.md`, and `CHANGELOG.md`.
