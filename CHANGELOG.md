# Changelog

All notable changes to PhotoSync Android are documented in this file.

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
