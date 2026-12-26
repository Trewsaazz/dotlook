# DotLook: project rules and working notes

DotLook (`com.trew.dotlook`) gives a Samsung Galaxy S25 Ultra (One UI, **no root**, locked bootloader) a
Nothing OS inspired look, and reverts cleanly. It is a finished product, not a demo.

**New session? Read this file, then ROADMAP.md, and continue with the next unfinished item.**

## Permanent rules
### Workspace
- Work only inside this folder. Do not read or modify anything else on the Desktop.
- Files that hold the truth: `ROADMAP.md` (status), `FEASIBILITY.md` (what Android allows),
  `DECISIONS.md` (why), `TESTING.md` (what was tested and what needs a hand check).

### Git
- No co-author lines, no "Generated with", no AI mention in commits, PRs, code comments or README.
- `.claude/settings.json` turns attribution off. Check `git log --format=full` after the first commit of a session.
- Identity is set for this repo only (`git config --local`), never globally.
- Small commits, clear messages. Tag each finished phase `phase-N`. A GitHub repo must be **private**.
- Never commit keystores, passwords, tokens or `local.properties`.

### Autonomy
- Loop: next roadmap item, implement, build, lint, test, fix, review the UI, update ROADMAP.md, commit.
- Decide small things alone and record them in DECISIONS.md. If blocked: try alternatives, document, move on.
- Ask **only** before: spending money, making anything public, touching files outside the project, deleting user
  data, changing system settings on the phone over ADB for the first time, or a serious security trade-off.

### Product rules
- Every feature has its own switch (`Feature`) and runs inside `FeatureGuard`, so one failure cannot break the rest.
- **Nothing outside the app may be changed except through `RevertEngine`** (journal first, then change, then verify).
- No root, exploits, Knox tampering or disabling Samsung packages. No ads, analytics, telemetry or accounts.
- Internet only for weather, and only when weather is switched on.
- The accessibility service never logs, stores or sends screen content. Notification data stays on the device.
- Overlays hide over password fields, permission dialogs, payment and banking apps, and excluded apps.
- Never interfere with emergency calls, incoming calls, alarms or the lock screen. Never cover the camera,
  microphone or location indicators.
- Torch patterns stay at or below 3 flashes per second.
- No fake features and no dead buttons. If something is impossible, say so and offer the closest honest option.
- Original or openly licensed assets only. Nothing's fonts, icons, wallpapers, sounds and logo are off limits.
- English and Spanish for every string. TalkBack labels, large text, high contrast and reduced motion supported.
- Never mark something "verified on device" unless it ran on the real phone. Emulator checks are "built (emulator)".
- The owner knows Java and is new to Kotlin: comment what is not obvious, keep docs/KOTLIN_NOTES.md useful.

## Build
```
.\g.ps1 :app:assembleDebug            # PowerShell; ./g.sh in Git Bash. Uses Android Studio's bundled JDK
.\g.ps1 testDebugUnitTest             # unit tests
.\g.ps1 :app:lintDebug                # lint for all modules
.\g.ps1 :app:assembleRelease           # R8 build; signed with the debug key unless keystore.properties exists
# UI tests: install the androidTest APK and use `am instrument` (TESTING.md). connectedAndroidTest uninstalls the app and its journal
node tools/strings.mjs                # tools/strings.tsv -> values/ and values-es/ strings.xml
node tools/glyphs.mjs                 # tools/glyphs.txt + iconmap.txt -> icon assets, drawables, appfilter.xml
```
APK: `app/build/outputs/apk/debug/app-debug.apk`; phase copies are in `apk/` (git-ignored).

## Architecture
| Module | Holds |
|---|---|
| `core` | `Prefs`/`SettingsStore` (DataStore), `Feature` registry, `FeatureGuard`, `SafeMode`, `Shell` (Shizuku), all strings |
| `design` | theme, dot-matrix renderer, glyph paths, components, haptics, `OverlayHost` for Compose in windows |
| `revert` | change journal (Room), `RevertEngine`, `SettingsGateway`, backup, ADB restore script |
| `icons` | icon renderer, themed fallback, icon pack resources |
| `wallpapers` `sounds` `widgets` `launcher` `glyph` `systemlook` `automation` `companion` `keyboard` | one feature area each |
| `overlays` | accessibility service, notification listener, status bar, panel, volume, power, lock clock, screen saver |
| `app` | onboarding, settings, permission centre, health check, revert screens |

Feature modules depend on `core`, `design` and (when they change the system) `revert`, never on `app`.
Settings are `Pref<T>` objects; read them with `store.flow(pref)`, `store.now(pref)` or `pref.asState()` in Compose.
