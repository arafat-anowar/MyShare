# Changelog

All notable changes to PhotoSync Windows (PC) are documented in this file.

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
