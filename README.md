# PhotoSync (Windows PC)

Local-network photo and video backup server and gallery for Windows 10 and 11, built with Kotlin, Compose Multiplatform Desktop, Ktor (HTTPS), Room, and JmDNS.

## Project Structure

- `shared/` — Pure Kotlin module containing protocol models, constants, QR payload parsing, shared design tokens, and SHA-256 hashing utilities (kept compatible with the PhotoSync Android client)
- `desktop/` — Compose Multiplatform Desktop application module (HTTPS backup server, pairing QR + confirmation, resumable 4 MB chunked uploads, Room SQLite v7 library + `smart_media_index`, search filters across filenames/OCR/tags, Favorites & custom albums, safe 30-day Trash, clipboard/folder sharing, phone restore download endpoint, PBKDF2 App Lock & gated Private album, multi-device filtering, EXIF GPS locations map, month/year timeline scrubber, non-destructive Basic Photo Editor, Local AI Editing Studio & V5 Generative AI studio + `/ai/*` background worker queue, offline V6 Smart Gallery — Memories, Auto Albums, People/Face clustering, Duplicate/Blurry cleanup, and OCR search, system tray, auto-start, sync history, and `.msi` packaging)

## Requirements

- Windows 10 or Windows 11
- JDK 17+ with `jpackage` (for `.exe` / `.msi` packaging; tested with JDK 27)
- Gradle 9.6.0 (via included Gradle wrapper)

## Build, Test & Package

On Windows PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-27.0.1.1"

# Run all shared and desktop tests
.\gradlew.bat :shared:test :desktop:test

# Run the desktop app
.\gradlew.bat :desktop:run

# Build standalone PhotoSync.exe app image and .msi installer
.\gradlew.bat :desktop:createDistributable :desktop:packageMsi
```

## Windows Firewall

On first launch, allow `PhotoSync` through Windows Defender Firewall on **Private networks** only (port `8443` TCP) so your Android phone on the same Wi-Fi can connect without exposing the server to public networks.

## Documentation

- [features-pc.md](features-pc.md) — Feature roadmap by release
- [design-pc.md](design-pc.md) — Windows desktop UI layout and interactions
- [antigravity-pc.md](antigravity-pc.md) — Architecture, API, safety rules, and build plan
- [fix-pc.md](fix-pc.md) — Bug log and release test checklist
