# design-mobile.md: PhotoSync Android UI

## 1. Design Idea
A calm gallery where photos come first. The signature element is the **sync thread**: a thin accent line under the top bar that fills as files reach the PC and disappears when everything is safe.

## 2. Design Tokens
| Token | Dark | Light |
|---|---|---|
| Background | `#10151C` | `#F5F7FA` |
| Surface | `#1A212B` | `#FFFFFF` |
| Text | `#E8EDF4` | `#141A22` |
| Muted text | `#93A0B1` | `#5B6676` |
| Accent | `#4D8DFF` | `#1F63E0` |
| Synced / Pending / Failed | `#3CC48A` / `#F0B44C` / `#F06A6A` | `#1E9A66` / `#B87A10` / `#D13F3F` |

- **Font:** Manrope. Title 24sp bold, section 16sp semibold, body 14sp, caption 12sp.
- **Spacing:** 4, 8, 12, 16, 24dp
- **Radius:** thumbnails 4dp, cards 12dp, sheets 24dp
- **Icons:** Material Symbols Rounded

## 3. Navigation
Docked Material 3 navigation bar: **Photos, Albums, Sync, Settings**.

## 4. Screens

### 4.1 Pairing
QR scanner, three short steps, "Enter IP manually" button.

### 4.2 Photos
```
| PhotoSync            [PC status] |
| ======sync thread=====---------- |
| 17 December        128 synced    |
| [ ][ ][ ]                        |
| [ ][ ][ ]                        |
| Photos  Albums  Sync  Settings   |
```
- 3 columns, 2dp gap, pinch for 2 to 5 columns
- Sticky date headers
- Badges only on pending or failed items
- Long press to multi-select

### 4.3 Albums
Two-column square covers, name and count **below** each cover, backup switch on each.

### 4.4 Viewer
Black background, swipe between items, tap to hide controls. Top bar: back, date, more. Bottom bar: Info, Sync now. Info opens a sheet with date, size, resolution, camera, and backup path.

### 4.5 Sync
Overall progress, current file with thumbnail, pause or resume, "Sync now", failed list with retry.

### 4.6 Settings
Grouped list: paired PC, Wi-Fi only, charging only, videos, theme, unpair.

## 5. States
| State | Message and action |
|---|---|
| Not paired | "Pair your PC to start backing up." Scan QR |
| PC offline | "Can't find your PC. Check that both are on the same Wi-Fi." Retry |
| No permission | "Allow photo access to back up." Open settings |
| Empty | "Photos you take will appear here." |

## 6. Accessibility
48dp touch targets, content descriptions, status shown by icon and color, reduced motion respected.
