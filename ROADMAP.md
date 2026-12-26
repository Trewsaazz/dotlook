# Roadmap

Status: todo · in progress · built (code done, tests or emulator only) · verified on device (real phone) · blocked.
Nothing can be "verified on device" until the Galaxy S25 Ultra is connected.

## Phase 0: Research, documents, project setup

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | P0.1 | Research One UI 9 / Android 17 | FEASIBILITY.md has a class and reason per feature | - | - | low | built |
| [x] | P0.2 | Project documents | Five documents exist and are linked | - | - | low | built |
| [x] | P0.3 | Multi-module Gradle project | Debug APK builds | - | - | low | built (emulator) |
| [x] | P0.4 | Clean git attribution | git log shows no co-author line | - | - | low | built |

## Phase 1: Design system, app shell, revert engine, safe mode

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | D1 | Theme: light, dark, OLED, auto; accent, dot size, density, radius, transparency, motion | Changing a value updates every screen | P0 | - | low | built (emulator) |
| [x] | D2 | Dot-matrix renderer and glyph set | Numbers, letters, Spanish characters render at any dot size | D1 | - | low | built (emulator) |
| [x] | D3 | Components and hidden gallery | Gallery shows every component | D1 | - | low | built (emulator) |
| [x] | D4 | Haptics and interface sounds | Switchable, respect system silent state | D1 | - | low | built (emulator) |
| [x] | D5 | Reduced motion, TalkBack, large text, contrast | Font scale 2.0 usable, labels present | D1 | - | med | built (emulator) |
| [x] | R1 | Change journal | No change happens without a stored original | P0 | - | high | built (emulator) |
| [x] | R2 | Revert one, category, all; read back | Result screen lists restored and failed | R1 | - | high | built (emulator) |
| [x] | R3 | Backup export and PowerShell ADB script | Script restores with app removed | R1 | - | high | built (emulator) |
| [x] | R4 | Prepare to uninstall | Reverts, verifies, then offers uninstall | R2 | - | med | built (emulator) |
| [x] | R5 | Safe mode after repeated crashes | 3 crashes in 2 min turn overlays off | P0 | - | high | built (emulator) |
| [x] | R6 | Emergency exit: notification, gesture, ADB | Each one removes all overlays | R5 | Notifications | high | built (emulator) |
| [x] | M1 | App shell, settings, feature switches | Every feature reachable and switchable | D3 | - | low | built (emulator) |

## Phase 2: Icons, wallpapers, sounds

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | B1 | Icon set for Samsung, Google and popular apps | 100+ original glyphs mapped | D2 | - | low | built (emulator) |
| [x] | B2 | Themed fallback for all other apps | No app shows a coloured icon | B1 | - | med | built (emulator) |
| [x] | B3 | Dynamic clock and calendar icons | Show current time and day | B1 | - | low | built (emulator) |
| [x] | B4 | Styles | Line, dot, solid, inverted, outline | B1 | - | low | built (emulator) |
| [x] | B5 | Icon pack for other launchers | appfilter.xml + resources | B1 | - | low | built |
| [x] | C1 | Static wallpapers | 10+ original designs | D2 | Set wallpaper | low | built (emulator) |
| [x] | C2 | Live wallpapers incl. dot clock | Stop drawing when hidden | D2 | - | med | built |
| [x] | C3 | Photo to dots / halftone | Preview, adjust, apply, save | D2 | - | low | built |
| [x] | C4 | Home/lock targets, schedule, light/dark | Applied through the journal | R1 | - | med | built |
| [x] | S1 | Original ringtones, notification, alarm, UI sounds | Preview and assign, reversible | R1 | Modify settings | med | built (emulator) |
| [x] | S2 | Matching haptic patterns per category | Preview, assign | S1 | - | low | built |

## Phase 3: Widgets

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | W1 | Digital, analogue, world clock, date | Correct each minute | D2 | Exact alarm | med | built (emulator) |
| [x] | W2 | Calendar, next event, alarm | Real data or a clear prompt | W1 | Calendar | low | built |
| [x] | W3 | Weather | Open-Meteo, cached, offline state | W1 | Internet, location optional | low | built |
| [x] | W4 | Battery, connected device batteries | Real values | W1 | Nearby devices | med | built |
| [x] | W5 | Music | Shows media, controls work | W1 | Notification access | med | built |
| [x] | W6 | Steps, screen time, storage and RAM | Real values | W1 | Activity, usage access | med | built |
| [x] | W7 | Countdown, timer, stopwatch | Interactive | W1 | - | low | built (emulator) |
| [x] | W8 | Notes, to-do, photo, compass, contacts, toggles, quote | Interactive where useful | W1 | Contacts | med | built |
| [x] | W9 | Styles and per-widget configuration | Style, background, accent per widget | W1 | - | low | built (emulator) |
| [x] | W10 | Lock screen widgets | Eligible; check on phone | W1 | - | med | built |

## Phase 4: Launcher

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | A1 | Home pages, dock, resizable grid | Items stay where they are put | B1 | Home role | high | built (emulator) |
| [x] | A2 | Folders, enlarged folders and icons | Create by drop, enlarge, rename | A1 | - | med | built (emulator) |
| [x] | A3 | Drag and drop | Across pages, dock, folders; no lost items | A1 | - | high | built (emulator) |
| [x] | A4 | Widget hosting | Add, resize, remove, configure | A1 | - | high | built (emulator) |
| [x] | A5 | Drawer: search, categories, suggestions, hidden, fast scroll | Smooth with 200 apps | A1 | Usage access optional | med | built (emulator) |
| [x] | A6 | Universal search | Apps, contacts, settings, calculator, web | A5 | Contacts optional | low | built (emulator) |
| [x] | A7 | Gestures, dots, shortcuts, transitions | Configurable | A1 | - | med | built (emulator) |
| [x] | A8 | Icon overrides per app | Glyph, style or original | B2 | - | low | built |
| [x] | A9 | Backup, restore, lock layout, landscape | Round trip keeps layout | A1 | - | med | built (emulator) |
| [x] | A10 | Work profile, Secure Folder | Work badge; honest note for Secure Folder | A1 | - | med | built |

## Phase 5: Quick settings and notifications

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | E1 | Panel with resizable, reorderable tiles | Opens by swipe, edits persist | R5 | Accessibility | high | built (emulator) |
| [x] | E2 | Brightness, volume, media, battery, device | Real control | E1 | Modify settings | med | built (emulator) |
| [x] | E3 | Notification list: group, act, reply, dismiss, snooze, history | All work on test notifications | E1 | Notification access | high | built |
| [x] | E4 | Heads-up | Hidden over sensitive apps | E3 | Accessibility | med | built (emulator) |
| [x] | E5 | Radio toggles | Panel by default, direct with Shizuku | E1 | Shizuku optional | med | built |
| [x] | E6 | Shortcut to Samsung panel | Always one tap away | E1 | - | low | built (emulator) |
| [x] | E7 | Sensitive screen protection | Overlays vanish on password, permission, bank | R5 | Accessibility | high | built (emulator) |

## Phase 6: Status bar and other surfaces

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | F1 | Status bar: clock, battery, signal, Wi-Fi, speed, icons | Correct values | E1 | Accessibility | high | built (emulator) |
| [x] | F2 | Cutout, rotation, fullscreen, light/dark, per app | Never covers indicators | F1 | - | high | built (emulator) |
| [x] | G1 | Volume panel | Never in calls, alarms, lock screen | E1 | Accessibility | med | built (emulator) |
| [x] | G2 | Power menu | Real actions only | E1 | Accessibility | low | built (emulator) |
| [x] | G3 | Charging animation, low battery, screenshot | Works, switchable | E1 | Accessibility | low | built (emulator) |
| [x] | G4 | Navigation pill and edge gestures | Back, Home, Recents | E1 | Accessibility | med | built (emulator) |
| [x] | G5 | Screen saver | Clock, weather, glyph styles | D2 | - | low | built (emulator) |
| [x] | G6 | Lock screen clock and media view | Never unlocks | D2 | Full-screen notifications | med | built (emulator) |

## Phase 7: Glyph effects

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | H1 | Edge and cutout light patterns | Notification, call, charging, timer, volume, music | E1 | Accessibility | med | built (emulator) |
| [x] | H2 | Rear flash patterns | Max 3 Hz, warning first | H1 | - | med | built |
| [x] | H3 | Per-app and per-contact patterns, editor | Saved and used | H1 | - | low | built |
| [x] | H4 | Flip to silence | Restores previous state | H1 | Do not disturb access | med | built (emulator) |
| [x] | H5 | Battery, heat, quiet hours limits | Effects stop at limits | H1 | - | low | built |

## Phase 8: Shizuku and system-wide options

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | J1 | Shizuku client with fixed operations | Works, survives Shizuku stopping | R1 | Shizuku | high | built (emulator) |
| [x] | J2 | Monochrome screen with per-app exceptions | Reversible | J1 | Shizuku or ADB grant | med | built (emulator) |
| [x] | J3 | Animation speeds, dark mode schedule | Reversible | J1 | Shizuku or ADB grant | low | built (emulator) |
| [x] | J4 | Good Lock guide | Steps and links | - | - | low | built (emulator) |

## Phase 9: Modes, automation, backup

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | L1 | Presets: Full, Minimal, Focus, Battery Saver, Night, custom | Apply and undo | M1 | - | med | built (emulator) |
| [x] | L2 | Triggers: time, charging, Bluetooth, app, battery | Fire once per change | L1 | Nearby devices optional | med | built (emulator) |
| [x] | L3 | Export and import of setups | Round trip | L1 | - | low | built |

## Phase 10: Companion apps and keyboard

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | K1 | Clock with alarms, timer, stopwatch, world | Alarm rings with screen off | D3 | Exact alarm | high | built (emulator) |
| [x] | K2 | Weather | Search a city, 7 days | W3 | Internet | low | built (emulator) |
| [x] | K3 | Calculator | Correct precedence | D3 | - | low | built (emulator) |
| [x] | K4 | Notes and to-do | Persist, share with widgets | D3 | - | low | built (emulator) |
| [x] | K5 | Voice recorder | Record, play, delete | D3 | Microphone | low | built (emulator) |
| [x] | K6 | Music player | Local files, background playback | D3 | Audio files | med | built (emulator) |
| [x] | K7 | Compass | Uses rotation sensor | D3 | - | low | built (emulator) |
| [x] | K8 | Gallery | Local photos | D3 | Photos | low | built (emulator) |
| [x] | K9 | Quick capture hub | Notes, voice, reminders, screenshot | K4 | - | low | built (emulator) |
| [x] | K10 | Keyboard, Spanish and English | Offline, nothing stored | D3 | - | med | built (emulator) |

## Phase 11: Quality and release

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | M2 | Onboarding, Transform with summary, before/after, preview | Every change listed first | all | - | med | built (emulator) |
| [x] | M3 | Permission centre, health check, battery page, compatibility report, search | Real data | M1 | - | low | built (emulator) |
| [x] | Q1 | Performance | Startup, scrolling, memory measured | all | - | med | built (emulator) |
| [x] | Q2 | Accessibility and translations | Checked at 2.0 font scale, both languages | all | - | med | built (emulator) |
| [x] | Q3 | Full revert test | Interrupted change, reboot, update, revoked permission, Shizuku stop | R2 | - | high | built (emulator) |
| [x] | Q4 | Release build and signing guide | R8 build runs | all | - | med | built (emulator) |

## Phase 12: More options (1.1)

| | ID | Feature | Acceptance | Depends on | Permissions | Risk | Status |
|---|---|---|---|---|---|---|---|
| [x] | O1 | Dot shapes, glow, unlit dots, page backgrounds, outlines, 12 accents and an own colour | Defaults look like 1.0 | D3 | - | low | built (emulator) |
| [x] | O2 | Glass: frosted, clear, liquid | Real bending in the app, system blur elsewhere, off with high contrast | O1 | - | med | built (emulator) |
| [x] | O3 | Seven complete styles | One tap, one undo | O1 | - | low | built (emulator) |
| [x] | O4 | Options for status bar, panel, volume, charging, power menu, pill, clocks, home, light, keyboard, widgets | Each has a control and an effect | O1 | - | med | built (emulator) |
| [x] | O5 | 11 wallpapers, 9 colour schemes, 6 light patterns, 6 sounds | Original, flash limit kept | - | - | low | built (emulator) |
| [x] | O6 | DotLook icons for all apps, only drawn ones, or off | A choice for one app wins | O1 | - | low | built (emulator) |

## Ideas for later

- Weather radar style dot map widget
- Tasker intents for presets
- Keyboard suggestions from an offline dictionary
