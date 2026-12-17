# PhotoSync (Windows PC)

Local-network photo and video backup server and gallery for Windows 10 and 11, built with Kotlin, Compose Multiplatform Desktop, Ktor (HTTPS), Room, Coil, and JmDNS.

## Project Structure

- `shared/` — Pure Kotlin module containing protocol models, constants, QR payload parsing, and SHA-256 hashing utilities (kept compatible with the PhotoSync Android client)
- `desktop/` — Compose Multiplatform Desktop application module (HTTPS backup server, pairing, gallery UI, system tray, and `.msi` packaging)

## Requirements

- Windows 10 or Windows 11
- JDK 17+ (tested with Android Studio's bundled JBR)
- Gradle 9.6.0 (via included Gradle wrapper)

## Build & Test

On Windows PowerShell (if `java` is not on `PATH`, point `JAVA_HOME` to Android Studio's JBR):

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :shared:test :desktop:test
```

Run the desktop app:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :desktop:run
```

## Documentation

- [features-pc.md](features-pc.md) — Feature roadmap by release
- [design-pc.md](design-pc.md) — Windows desktop UI layout and interactions
- [antigravity-pc.md](antigravity-pc.md) — Architecture, API, safety rules, and build plan
- [fix-pc.md](fix-pc.md) — Bug log and release test checklist
