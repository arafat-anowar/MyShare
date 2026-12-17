# design-pc.md: PhotoSync Windows UI

## 1. Design Idea
A wide photo library with quiet controls. It uses the same **sync thread** to show files arriving from the phone.

## 2. Design Tokens
Use the colors, font, spacing, radius, and icons in `design-mobile.md`. Define them once in the `shared` module.

## 3. Window Layout
```
| Sidebar     | Toolbar: search, grid size, phone status |
| Photos      | ===========sync thread=========--------- |
| Albums      | 17 December                              |
| Devices     | [ ][ ][ ][ ][ ][ ][ ]                    |
| History     | [ ][ ][ ][ ][ ][ ][ ]                    |
| Settings    |                                          |
| Storage bar |                                          |
```
- Sidebar 220dp, collapses to 64dp below 900dp width
- Minimum window 800 x 600
- Grid thumbnails adjustable from 120 to 280dp, 4dp gap

## 4. Screens
| Screen | Content |
|---|---|
| Photos | Date-grouped grid, search by file name (V1), live incoming items |
| Viewer | Large photo, arrows, collapsible info panel on the right |
| Albums | Adaptive cover grid, name and count below |
| Devices | Paired phones, pairing QR, "Allow this phone?" dialog, unpair |
| History | Table: date, device, files, size, status |
| Settings | Backup folder, auto start, tray, theme |

## 5. Interactions
| Input | Action |
|---|---|
| Click / Ctrl+click / Shift+click | Select one / many / range |
| Double click or Enter | Open viewer |
| Arrow keys | Move between items |
| Esc | Close viewer |
| Ctrl + mouse wheel | Change thumbnail size |
| Right click | Open, show in folder, info |

## 6. States
| State | Message and action |
|---|---|
| No phone | "Pair a phone to start your library." Show QR |
| Disk almost full | "Backup drive is almost full." Change folder |
| Empty | "Backed up photos will appear here." |

## 7. System Tray
Menu: Open, Pause sync, Exit. Notify when a backup finishes or fails.
