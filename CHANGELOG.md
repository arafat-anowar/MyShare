# Changelog

All notable changes to PhotoSync Windows (PC) are documented in this file.

## V1.0 release verification - 2026-12-18
- `.\gradlew.bat test --rerun-tasks`: 126 desktop and shared unit/integration tests passed, including a new test that verifies upload initialization preserves a video size greater than 2 GiB.
- `.\gradlew.bat packageMsi --rerun-tasks`: Windows installer build passed.
- The large-video test covers 64-bit size handling at upload initialization; a complete 2 GiB transfer and the requested live phone-to-PC interruption test remain unverified.

## [6.0] - 2026-12-18

### Improved UI
- Layered surface tokens (`surfaceVariant`, `primaryContainer`, refined `outline`) and expanded typography hierarchy (`headlineMedium`, `titleSmall`, `labelMedium`, `labelSmall`) in `Theme.kt` and `Type.kt`.
- Active vertical accent bar, hover feedback, divider grouping, `v6.0` pill, and storage percentage in `DesktopSidebar`.
- Focused pill styling on the toolbar search box (`HomeToolbar`), cover thumbnails + item counts inside Home **Memories** cards, centered responsive Settings cards (`maxWidth = 880.dp`) with hairline borders, and count badges on `SmartGalleryScreen` cards.
- Smooth hover zoom, quick-favorite heart toggle, circular checkmark badges, bottom filename scrim, date section hairline headers, and wrapped `FlowRow` selection bar in `DesktopPhotoGrid`.
- Interactive mouse-wheel/drag zoom, `100%`/`200%` toggle, and bottom thumbnail filmstrip in `DesktopPhotoViewer`.

### Released
- Marked PhotoSync Windows V6.0 (Smart Gallery) ready for release (`APP_VERSION` `"6.0"`, `packageVersion` `"6.0.0"`), running 100% offline with Apache-2.0 SPDX checks (`AiModelLicenseRegistry.BUILTIN_V6_COMPONENTS`).
- Consolidated V5.1–V5.9 features: Room SQLite v7 `smart_media_index` migration (`MIGRATION_6_7`), incremental background `SmartGalleryIndexer`, `SmartPhotoAnalyzer` (content tags, dHash duplicate detection, Laplacian blur detection, YCbCr face clustering, offline OCR), `MediaSearchEngine` Smart Gallery search, `SmartGalleryCollections` (`Memories`, `Auto Albums`, `People & Faces`, `Duplicates`, `Blurry Shots`), `SmartGalleryScreen`, Home Memories strip, and `PhotoInfoPanel` Smart AI metadata.
- Verified end-to-end via `V6SmartGalleryEndToEndTest` and built standalone `PhotoSync.exe` + `PhotoSync-6.0.0.msi`.

## [5.4] - 2026-12-18

### Added
- Dedicated `Smart Gallery` destination in sidebar (`DesktopDestination.SMART`) with interactive views for **Memories**, **Auto Albums**, **People & Faces**, **Duplicates cleanup**, **Blurry Shots review**, and **Text & OCR search**, plus background re-indexing.
- Home Memories strip above the main library grid, Smart Category & Blurry filter chips in `HomeToolbar`, and indexed Smart AI tags / sharpness / OCR metadata in `PhotoInfoPanel`.

## [5.3] - 2026-12-18

### Added
- Extended `MediaSearchEngine` & `MediaSearchFilter` to query Smart Gallery tags, OCR text, face clusters, auto-categories, and blurry flags seamlessly alongside existing filters.
- `SmartGalleryCollections` generating Auto Albums (`People & Portraits`, `Nature & Outdoors`, `Documents & Notes`, `Screenshots`, `Night`), `On This Day` & `Rewind` Memories, Best Highlights, duplicate groups, and blurry-photo cleanup lists.

## [5.2] - 2026-12-18

### Added
- Offline `SmartPhotoAnalyzer` computing 64-bit difference hashes (dHash) & near-duplicate clustering, Laplacian blur/sharpness scoring, YCbCr skin-region face detection & clustering, offline connected-component glyph OCR + document classification, and scene/color tagging (`Sky`, `Sunset`, `Nature`, `Portraits`, `Documents`, `Night`).
- `SmartGalleryIndexer` supporting incremental, SHA-256 cached background indexing into Room `smart_media_index`.

## [5.1] - 2026-12-18

### Added
- Room database v7 (`smart_media_index` entity, `SmartMediaIndexDao`, `MIGRATION_6_7` with foreign-key cascade and hash/face/blur indices) and `MediaRepository` Smart Gallery index methods.
- Permissive SPDX Apache-2.0 validation entries (`BUILTIN_V6_COMPONENTS`) in `AiModelLicenseRegistry` covering local Smart Gallery tagger, OCR, face clustering, and perceptual/blur analyzers.

## [5.0] - 2026-12-18

### Released
- Marked PhotoSync Windows V5.0 (Generative AI) ready for release (`APP_VERSION` `"5.0"`, `packageVersion` `"5.0.0"`), preserving full Android compatibility over `/ai/capabilities`, `/ai/jobs`, `/ai/jobs/{id}`, `/ai/jobs/{id}/result`, and `/ai/jobs/{id}/cancel` with Apache-2.0 / MIT / BSD SPDX checks (`AiModelLicenseRegistry`).
- Consolidated V4.1–V4.9 features: `GenerativeRuntimeSettingsStore` (`cloudApiEnabled = false` privacy default, Local GPU / Hybrid, Local Diffusers Bridge, Opt-In Cloud API), dynamic GPU/cloud capability gating in `PcGpuCapabilitiesProbe`, `GenerativeAiExecutor` (`Generative Add`, `Generative Replace`, `Expand Canvas`, `Sky Replace`, `Style Transfer`, `Prompt Edit`), `Generative` tab in `DesktopPhotoEditorScreen`, and `Settings -> Local AI Runtime & GPU` V5 controls.
- Verified end-to-end via `V5GenerativeEndToEndTest` and built standalone `PhotoSync.exe` + `PhotoSync-5.0.0.msi`.

## [4.3] - 2026-12-18

### Added
- `Generative` tab in `DesktopPhotoEditorScreen` sharing the interactive brush mask canvas and non-destructive save-as-copy flow, plus prompt input, `AiExpandDirection` chips, `STYLE_TRANSFER` presets, and disabled-GPU guidance banner.
- V5 generative runtime & privacy controls in `Settings -> Local AI Runtime & GPU` (`GenerativeExecutionMode` chips, Local Diffusers Bridge configuration & environment probe, and explicit opt-in Cloud AI toggle with custom endpoint/API key inputs).

## [4.2] - 2026-12-18

### Added
- `GenerativeAiExecutor` implementing V5 generative operations (`GENERATIVE_ADD`, `GENERATIVE_REPLACE`, `EXPAND_CANVAS` across all `AiExpandDirection` targets, `SKY_REPLACE`, `STYLE_TRANSFER`, and `PROMPT_EDIT`) plus optional local Python Diffusers bridge hook.
- V5 job validation and routing in `AiWorkerManager` enforcing `prompt` / `stylePreset` / `mask` constraints and defaulting `expandDirection`.

## [4.1] - 2026-12-18

### Added
- V5 generative runtime configuration store (`GenerativeRuntimeSettingsStore`, `GenerativeExecutionMode`), Python Diffusers bridge check, and explicit Cloud API opt-in (disabled by default).
- Dynamic GPU & opt-in cloud capability resolution in `PcGpuCapabilitiesProbe` exposing `GENERATIVE_ADD`, `GENERATIVE_REPLACE`, `EXPAND_CANVAS`, `SKY_REPLACE`, `STYLE_TRANSFER`, and `PROMPT_EDIT` in `/ai/capabilities` when a capable GPU or valid opt-in cloud provider is active, plus V5 SPDX license checks.

## [4.0] - 2026-12-18

### Released
- Marked PhotoSync Windows V4.0 (AI Editing) ready for release (`APP_VERSION` `"4.0"`, `packageVersion` `"4.0.0"`), maintaining full protocol parity with Android's `AiStudioClient` (`/ai/capabilities`, `/ai/jobs`, `/ai/jobs/{id}`, `/ai/jobs/{id}/result`, `/ai/jobs/{id}/cancel`) and enforcing Apache-2.0 / MIT / BSD SPDX license verification (`AiModelLicenseRegistry`).
- Consolidated V3.1–V3.3 capabilities: Windows GPU detection (`PcGpuCapabilitiesProbe`), asynchronous `AiWorkerManager` queue with progress & cancellation, `LocalAiImageProcessor` (`Erase`, `Remove BG` / backdrop replace, `Blur BG`, `Enhance`, `Upscale 2x` & `4x`, `Restore`, `Colorize`, `Deblur`), editor `AI Tools` tab with brush mask painting, and `Settings -> Local AI Runtime & GPU` diagnostics & worker pause/resume.
- Verified end-to-end via `V4AiStudioEndToEndTest` and built standalone `PhotoSync.exe` + `PhotoSync-4.0.0.msi`.

## [3.3] - 2026-12-18

### Added
- `AI Tools` tab in `DesktopPhotoEditorScreen` with brush mask painting, solid/transparent background replacement options, strength slider, linear job progress indicator, cancel button, before/after toggle, and non-destructive `"Save AI copy"`.
- `Settings -> Local AI Runtime & GPU` card displaying detected GPU & VRAM, active backend, Apache-2.0 local module verification, background AI job toggle (`acceptingJobs`), and live queue controls (`Cancel`, `Clear finished`).

## [3.2] - 2026-12-18

### Added
- Authenticated Ktor AI endpoints in `PhotoSyncServer`: `GET /ai/capabilities`, `POST /ai/jobs`, `GET /ai/jobs/{id}`, `GET /ai/jobs/{id}/result` (`X-File-Sha256`), and `POST /ai/jobs/{id}/cancel`.
- Built-in local V4 AI processor (`LocalAiImageProcessor`) implementing object erase/inpainting, background removal & solid backdrop replacement, background bokeh blur, auto enhance, 2× & 4× Lanczos-3 upscale, denoise restore, colorize, and deblur.

## [3.1] - 2026-12-18

### Added
- Shared AI editing contract (`AiProtocolModels`, `AiModelLicenseRegistry`, `/ai/*` endpoint paths in `ProtocolConstants`) aligned with the Android client and verifying approved permissive SPDX licenses before registering built-in AI components.
- Local asynchronous PC AI worker queue (`AiWorkerManager`) and non-blocking Windows GPU detector (`PcGpuCapabilitiesProbe`) supporting queued execution, live progress tracking, SHA-256 verification, and cancellation.

## [3.0] - 2026-12-18

### Released
- Marked PhotoSync Windows V3.0 (Basic Editor) ready for release (`APP_VERSION` `"3.0"`, `packageVersion` `"3.0.0"`), strictly preserving originals on disk and saving all edits as conflict-free copies (`_edited`) indexed in Room and exposed over `/media`.
- Consolidated V2.1–V2.3 editor features: interactive crop with aspect presets (`Original`, `1:1`, `4:3`, `16:9`, `3:2`), 90° rotate & flip, color adjustments (`brightness`, `contrast`, `saturation`, `warmth`), 8 preset filters (`Original`, `Vivid`, `Warm`, `Cool`, `B&W`, `Sepia`, `Fade`, `Dramatic`), freehand drawing brush, text annotations, 6 vector stickers (`Star`, `Heart`, `Smile`, `Check`, `Pin`, `Sparkle`), and 50-step Undo/Redo history stack.
- Verified end-to-end via `V3EditorEndToEndTest` and built standalone `PhotoSync.exe` + `PhotoSync-3.0.0.msi`.

## [2.3] - 2026-12-18

### Added
- Layered `EditorHistoryStack` (50-step Undo / Redo + Reset) and vector/text/brush renderer in `PhotoEditEngine` supporting freehand strokes, drop-shadow bold text labels, and 6 anti-aliased vector stickers (`Star`, `Heart`, `Smile`, `Check`, `Pin`, `Sparkle`).
- `Markup` tab, color palette swatches, live freehand stroke overlay, click-to-place text & sticker annotation tools, and `Undo` / `Redo` toolbar controls in `DesktopPhotoEditorScreen`.

## [2.2] - 2026-12-18

### Added
- Non-destructive color grading engine in `PhotoEditEngine` supporting `brightness`, `contrast`, `saturation`, and `warmth` (`ColorAdjustments`) plus 8 preset filters (`Original`, `Vivid`, `Warm`, `Cool`, `B&W`, `Sepia`, `Fade`, `Dramatic`).
- `Adjust` and `Filters` tabs in `DesktopPhotoEditorScreen` with signed percentage sliders and live filter preview thumbnails.

## [2.1] - 2026-12-18

### Added
- Non-destructive image transform engine (`PhotoEditDocument`, `PhotoEditEngine`) supporting 90° rotate left/right, horizontal/vertical flip, interactive normalized crop bounds, aspect ratio presets (`Original`, `1:1`, `4:3`, `16:9`, `3:2`), and conflict-free save-as-copy (`_edited`) preserving original files untouched.
- Desktop photo editor studio (`DesktopPhotoEditorScreen`) accessible via `"Edit"` in `DesktopPhotoViewer` and the photo grid context menu, featuring live crop preview with rule-of-thirds guides, draggable corner/move handles, fine-tune bounds sliders, and `"Save as copy"`.

## [2.0] - 2026-12-17

### Released
- Marked PhotoSync Windows V2.0 (Advanced Gallery) ready for release (`APP_VERSION` `"2.0"`, `packageVersion` `"2.0.0"`), preserving all V1 backup data automatically through Room migrations `MIGRATION_1_2`..`MIGRATION_5_6`.
- Consolidated V1.1–V1.6 features: full-library multi-token search with type/date/album/phone filter chips, Favorites & Custom Albums, 30-day PC-only Safe Trash, multi-file clipboard copy & conflict-free export, authenticated phone restore download (`GET /media/{id}/file` & `/media/{id}/download`), PBKDF2 App Lock + lock-on-minimize + PIN-gated Private album, multi-device metrics & filter jump, month/year timeline fast-scrubber, JPEG EXIF GPS extraction, and offline `Locations` cluster map view.
- Added end-to-end V2 verification suite (`V2EndToEndWorkflowTest`) and built standalone `PhotoSync.exe` + `PhotoSync-2.0.0.msi`.

## [1.6] - 2026-12-17

### Added
- JPEG APP1/TIFF EXIF GPS IFD extraction (`MediaMetadataPreserver.extractExifLocation`), Room schema v6 (`MIGRATION_5_6`) storing `latitude` / `longitude`, GPS coordinate readout in `PhotoInfoPanel`, and automatic capture on upload completion.
- Multi-device library metrics and per-phone `"View photos"` filtering from `DevicesScreen`.
- Month/year timeline fast-scrubber rail (`TimelineScrubberRail` in `DesktopPhotoGrid` & `DateGrouping.buildTimelineBuckets`) with click and vertical drag scrubbing.
- Offline/local `Locations` sidebar view and `LocationsScreen` clustering geotagged photos with an interactive canvas pin map, cluster gallery view, and user-initiated OpenStreetMap link.

## [1.5] - 2026-12-17

### Added
- PIN/passcode App Lock (`AppLockManager`) storing salted PBKDF2-HMAC-SHA256 hashes (`100,000` iterations) with 5-attempt cooldown, automatic lock on minimize/hide to tray, and immediate background sync continuity.
- Room schema v5 migration (`MIGRATION_4_5`) adding `isPrivate` to `media_items` so hidden photos stay excluded from main Photos, Search, Favorites, and Custom Albums.
- Full-window `AppLockScreen` overlay, `Settings -> Privacy & App Lock` controls, and PIN-gated `Private` album with `"Hide in Private"` / `"Unhide from Private"` actions.

## [1.4] - 2026-12-17

### Added
- Multi-file desktop sharing actions (`DesktopSharingManager`): system clipboard copy (`DataFlavor.javaFileListFlavor` + single-image `DataFlavor.imageFlavor`) and conflict-free folder export (`exportToFolder`) wired into grid selection bar, context menu, and viewer toolbar.
- Authenticated phone restore endpoint `GET /media/{id}/file` (matching Android `ApiEndpoints.mediaDownload`) and `/media/{id}/download` alias returning full-resolution files with `X-File-Sha256`, `Content-Disposition`, and active-library checks.

## [1.3] - 2026-12-17

### Added
- Safe PC-only Trash (`SafeTrashManager`, Room schema v4 migration `MIGRATION_3_4`, `.photosync-trash` staging directory) with 30-day automatic expiration purge (`purgeExpired`) and conflict-free file restore.
- `Trash` sidebar destination and `TrashScreen` with restore, permanent PC-only delete confirmation, empty-trash confirmation, and remaining-days counter, plus `"Move to Trash"` actions in grid, selection bar, and photo viewer.

## [1.2] - 2026-12-17

### Added
- Room schema v2 & v3 with explicit migrations (`MIGRATION_1_2`, `MIGRATION_2_3`) adding `isFavorite` tracking on `media_items` plus `custom_albums` and `custom_album_items` tables.
- Favorites toggle (`Favorite` / `Favorited`) in `DesktopPhotoViewer`, right-click grid menu, selection bar batch favorite, and heart badge on thumbnails.
- Full custom album management (`createCustomAlbum`, `renameCustomAlbum`, `deleteCustomAlbum`, `addItemsToCustomAlbum`, `removeItemsFromCustomAlbum`) integrated alongside the Favorites smart album and device albums in `AlbumsScreen`.

## [1.1] - 2026-12-17

### Added
- Full-library desktop search engine (`MediaSearchEngine`) supporting multi-token query matching (file name, relative path, album, and phone name), media type (`All`, `Photos`, `Videos`), date range presets (`Today`, `Last 7 days`, `Last 30 days`, `This year`, `Custom` YYYY-MM-DD bounds), album filter, and source phone filter.
- Expandable desktop filter bar and filter chips (`HomeToolbar`, `PhotosHomeScreen`) with active-filter badge, match count, custom date fields, and one-click reset.

## [1.0] - 2026-12-17

### Released
- Marked PhotoSync Windows V1.0 ready for release (`APP_VERSION` `"1.0"`, `packageVersion` `"1.0.0"`) with persistent self-signed TLS certificate (`%LOCALAPPDATA%\PhotoSync\security\`), QR pairing + `"Allow this phone?"` approval, `X-Device-Key` authentication, JmDNS `_photosync._tcp.local.` advertising, and unpair with key revocation.
- Verified resumable 4 MB chunked HTTPS uploads (`/files/check`, `/upload/init`, `/upload/{id}/chunk`, `/upload/{id}/complete`), `YYYY/MM` organization, raw EXIF & timestamp preservation, conflict-free file renaming, Room SQLite library, JPEG thumbnail cache (`/media/{id}/thumb`), date-grouped gallery, albums, keyboard-navigable viewer + info panel, Windows video launcher, backup folder picker, system tray, auto-start, storage usage, low-disk `507` protection, and sync history.
- Verified with `:shared:test` (`9` tests), `:desktop:test` (`68` tests across `42` suites including 1,050-file bulk HTTPS sync integrity), `PhotoSync.exe` (`:desktop:createDistributable`), and `PhotoSync-1.0.0.msi` (`:desktop:packageMsi`).

## [0.9] - 2026-12-17

### Added
- Hashing edge-case test suite (`HashingEdgeCaseTest`) verifying empty SHA-256 vector, 9 MB streaming, single-bit corruption detection, non-English filenames, and concurrent hashing.
- Resumable multi-chunk HTTPS integration test (`ChunkUploadIntegrationTest`) verifying 8.5 MB 3-chunk transfer with mid-upload server restart recovery and offset/size error handling.
- Duplicate handling integration test (`DuplicateHandlingIntegrationTest`) verifying SHA-256 deduplication, conflict renaming for distinct same-name files, and re-sync after local PC file deletion.
- Path sanitization security test (`PathSanitizationSecurityTest`) and hardened `BackupPathOrganizer.resolveSafeTarget` year/month validation blocking directory traversal while preserving Unicode filenames.
- Desktop unpair confirmation dialog (`DevicesScreen`), active staged-upload cleanup (`UploadSessionManager.cancelSessionsForDevice`), immediate key revocation (`UnpairDeviceTest`), and preserved backed-up files.

## [0.8] - 2026-12-17

### Added
- Persistent backup folder picker and settings store (`DesktopSettingsStore`) allowing users to change and open the backup root folder from `Settings`.
- Windows system tray integration (`SystemTrayController`) with `Open`, `Pause sync` / `Resume sync` (returning `503 Service Unavailable` on upload routes while paused), `Exit`, minimize-to-tray on close, and backup completion/failure balloon notifications.
- Windows per-user auto-start (`WindowsAutoStartManager`) registering `HKCU\Software\Microsoft\Windows\CurrentVersion\Run\PhotoSync` with `--minimized` support.
- Live drive and library storage usage monitor (`StorageUsageMonitor`) feeding the sidebar `Storage` bar and `Settings` summary.
- Low disk space warnings (`< 2 GB` or `< 5%` free) surfacing the `"Backup drive is almost full."` banner + `"Change folder"` action, plus `507 Insufficient Storage` upload protection.
- Sync session tracking (`UploadSessionManager`) and `HistoryScreen` table displaying `Date`, `Device`, `Files`, `Size`, and `Status`.

## [0.7] - 2026-12-17

### Added
- Cached JPEG thumbnail generation (`ThumbnailGenerator`, `ThumbnailBitmapLoader`) and authenticated `GET /media/{id}/thumb` endpoint.
- Adaptive `DesktopPhotoGrid` (`120–280dp` thumbnails, `4dp` gap, filename search filter, `Click` / `Ctrl+click` / `Shift+click` selection, right-click `Open` / `Show in folder` / `Info` menu, video badge).
- `DateGrouping` organizing grid items newest-first under `Today`, `Yesterday`, and calendar date headers.
- Adaptive `AlbumsScreen` with square covers, album name/count below each card, and drill-down album grid.
- Full-window `DesktopPhotoViewer` with previous/next arrow controls, `DesktopMediaLauncher` for opening videos in the Windows default player and revealing files in Explorer, keyboard navigation (`Arrow` keys, `Enter`, `Esc`, `I`, `Ctrl+A`), and collapsible right-hand `PhotoInfoPanel`.

## [0.4] - 2026-12-17

### Added
- Streaming SHA-256 file hashing and verification (`FileHashing`) built on `:shared`'s `Sha256Hasher`.
- Room + BundledSQLite desktop media database (`PhotoSyncDesktopDatabase`, `MediaDao`, `SyncSessionDao`, `MediaRepository`) stored in `%LOCALAPPDATA%\PhotoSync\photosync.db`.
- Authenticated `POST /files/check` endpoint verifying missing SHA-256 hashes against the DB and disk.
- Persistent staged upload sessions (`UploadSessionManager`) under `.photosync_tmp/`, `POST /upload/init` (duplicate skipping + interrupted resume offset), and `PUT /upload/{id}/chunk` (4 MB chunks, `X-Chunk-Offset` validation, idempotent retries, `409` on out-of-order gaps).
- `POST /upload/{id}/complete` verifying SHA-256 before moving files out of staging, plus `GET /media` listing backed-up items.
- Path traversal sanitization (`BackupPathOrganizer`), `YYYY/MM` folder organization (`YearMonthDestinationMover`), raw EXIF preservation + JPEG `DateTimeOriginal` extraction + file timestamp restoration (`MediaMetadataPreserver`), and conflict-free numeric suffix renaming (`name (1).ext`).

## [0.3] - 2026-12-17

### Added
- Desktop domain models (`PairedDevice`, `MediaItemRecord`, `SyncSessionRecord`) and JSON-persisted `PairedDeviceStore` under `%LOCALAPPDATA%\PhotoSync\paired-devices.json`.
- Embedded Ktor Netty HTTPS server (`PhotoSyncServer`) on port `8443` with persistent self-signed X.509 certificate (`TlsCertificateManager` in `%LOCALAPPDATA%\PhotoSync\security\`) and SHA-256 fingerprint pinning compatibility.
- Pairing QR flow (`PairingManager`, `QrCodeGenerator`, `DevicesScreen`) generating single-use 2-minute tokens (`{ip, port, certFingerprint, pairingToken}`), live expiry countdown, and manual IP/fingerprint fallback display.
- `POST /pair` endpoint with `"Allow this phone?"` confirmation dialog on PC, issuing `dk_*` device keys and persisting paired phones.
- `GET /ping` endpoint and constant-time `X-Device-Key` authentication (`requireAuthorizedDevice`) across protected endpoints, updating live phone connection status in the toolbar.
- JmDNS mDNS advertising (`MdnsAdvertiser`) registering `_photosync._tcp.local.` with the PC server name for automatic IP rediscovery by Android.

## [0.2] - 2026-12-17

### Added
- Shared design tokens (`PhotoSyncColorTokens`, `PhotoSyncSpacingTokens`, `PhotoSyncRadiusTokens`, `PhotoSyncTypographyTokens`) in `shared` mapped to Material 3 `PhotoSyncTheme` in `desktop`.
- Persistent `ThemeMode` (`System`, `Dark`, `Light`) stored under `%LOCALAPPDATA%\PhotoSync\ui-preferences.properties` via `ThemePreferencesStore`.
- Collapsible `DesktopSidebar` (`220dp` expanded, `64dp` collapsed below `900dp` width) with `Photos`, `Albums`, `Devices`, `History`, `Settings`, custom rounded vector icons, and bottom `Storage` bar.
- `PhotosHomeScreen` with `HomeToolbar` (filename search, `120–280dp` thumbnail size slider + `Ctrl` + mouse wheel adjustment, phone connection status pill), `SyncThreadBar`, empty/unpaired/low-disk states, and `Albums`, `Devices`, `History`, and `Settings` screen shells.

## [0.1] - 2026-12-17

### Added
- Standalone Git repository in `PC Build` (`pc-main` branch) with `.gitignore`, `README.md`, and PC build/design/feature/fix docs.
- Gradle `9.6.0` wrapper and `gradle/libs.versions.toml` version catalog aligned with the Android client (Kotlin `2.4.21`, Ktor `3.6.2`, Kotlinx Serialization `1.12.0`, Coroutines `1.10.2`, Compose Multiplatform `1.13.0`, Room `2.8.5`, Coil `3.4.0`, JmDNS `3.6.5`, ZXing `3.5.4`).
- `shared` module reusing `ProtocolConstants`, `ApiEndpoints`, `ProtocolModels`, `PairingQrParser`, and `Sha256Hasher` + unit tests (`7` tests passing) from `Android Build/shared`.
- `desktop` Compose Multiplatform Desktop module with `Main.kt` window shell (`800 x 600` minimum size per `design-pc.md`), `.msi` packaging configuration, and `DesktopAppConfigTest` (`2` tests passing).
- GitHub Actions workflow (`.github/workflows/build.yml`) running `:shared:test`, `:desktop:test`, and `:desktop:jar` on `windows-latest`.
