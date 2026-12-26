# DotLook

A dot-matrix look for the Samsung Galaxy S25 Ultra (One UI, Android 15 or later), inspired by Nothing OS. No root, no
unlocked bootloader, no Samsung apps disabled. Every change to the phone is saved first and can be undone.

DotLook is not made by, or connected with, Nothing Technology or Samsung. All icons, wallpapers and sounds are original.
The fonts are Doto and Geist (SIL Open Font License, see `docs/licenses`).

![Home, app drawer, control panel, Transform](docs/screenshots/home.png)
![Wallpapers, sounds, edge light, icons](docs/screenshots/settings.png)

*Screenshots are from the Android 17 emulator. The app has not been run on a real S25 Ultra yet; see `TESTING.md`.*

## What it does

| Area | Features |
|---|---|
| Home screen | Launcher with pages, dock, big folders, gestures, drawer with search and categories, widgets of other apps, hidden apps |
| Icons and widgets | Themed icons for all apps, icon pack for other launchers, 20+ dot widgets |
| System surfaces | Control panel with tiles and notifications, notification popups, status bar, volume panel, power menu, charging and low battery cards, lock screen clock, navigation pill, edge gestures, screen saver |
| Light | Patterns around the screen edge or camera hole, rear flash patterns (slow and with a warning), flip to silence |
| Sound | Ringtones, notification and alarm sounds, touch feedback |
| Styles | Seven complete looks in one tap, frosted, clear or liquid glass, five dot shapes, any accent colour, about 200 settings |
| System look | Monochrome screen, animation speed, dark mode schedule (Shizuku or one ADB command) |
| Modes | Full, Minimal, Focus, Battery saver, Night, your own; rules by time, charger, Bluetooth, app or battery; setup files |
| Tools | Clock with alarms, weather, calculator, notes and to-do, recorder, music, compass, gallery, quick capture, keyboard (English and Spanish) |
| Safety | List of every change with undo, rescue script for the computer, emergency exit, safe mode, health check |

## Install

1. Get the APK: `apk/dotlook-1.0.0.apk` (small and fast), or build it (see below).
2. **Auto Blocker** stops installs from outside the stores. Settings > Security and privacy > Auto Blocker > off.
3. Copy the APK to the phone and open it, or run `adb install dotlook-1.0.0.apk`.
4. Open DotLook. The first pages explain the rest. **Transform my phone** lists every change before it does anything.
5. If the accessibility or notification permission is greyed out: Settings > Apps > DotLook > menu at the top right >
   **Allow restricted settings**. Then try again.
6. Allow unrestricted battery use when asked. If the panel still closes by itself: Settings > Battery > Background usage
   limits > Never sleeping apps > add DotLook.
7. **Turn Auto Blocker back on.** DotLook keeps working. You need it off only for updates and for commands over a cable.

## Permissions

All are optional and asked for when a feature needs them. DotLook > Permissions shows the state of each.

| Permission | Used for |
|---|---|
| Default home app | Launcher |
| Accessibility service | Drawing the panel, status bar and light; volume keys; hiding over private apps. Reads which app is in front and whether a password field is active. Never stores or sends what is on the screen |
| Notification access | Notifications in the panel, popups, dots, music controls. Stays on the phone |
| Notifications | Emergency exit, alarms, timers, recordings |
| Modify system settings | Ringtones, brightness, rotation |
| Do not disturb access | Do not disturb tile, silent mode, flip to silence |
| Usage access | Screen time widget |
| Exact alarms, full-screen notifications | Alarm clock |
| Unrestricted battery use | Keeps One UI from closing the panel |
| Shizuku or ADB grant | Monochrome screen, animation speed, dark mode, direct Wi-Fi, data and Bluetooth switches |
| Calendar, contacts, activity, nearby devices, location, microphone, music, photos | The widget or tool of that name |
| Internet | Weather only (Open-Meteo, no account), and only while weather is on |

There are no ads, no analytics and no accounts.

## Shizuku (optional)

Shizuku lets DotLook use a short, fixed list of ADB commands without root.

1. Install Shizuku from Google Play or its website.
2. Turn on Developer options and Wireless debugging. Auto Blocker must be off during this step.
3. In Shizuku choose "Start via Wireless debugging" and follow its pairing steps.
4. In DotLook open Permissions > Shizuku or ADB access and allow it. If Shizuku was started after DotLook, press the
   connect button there.
5. Shizuku stops when the phone restarts. Press **Keep access** in the same place, and monochrome and animation speed work
   without it. Dark mode and the direct switches still need Shizuku running.

Without Shizuku, one command from a computer does the same for monochrome and animation speed:
`adb shell pm grant com.trew.dotlook android.permission.WRITE_SECURE_SETTINGS`

## Undo

- **One value or everything**: DotLook > Undo changes. Each value is read back to check it. A value that could not be
  restored stays in the list with the reason.
- **Emergency exit**, removes everything drawn over other apps at once:
  - hold both volume keys for two seconds,
  - or press the button in the DotLook notification,
  - or run `adb shell am broadcast -n com.trew.dotlook/.core.EmergencyReceiver`.
- **Rescue script**, if DotLook does not open: `Documents/DotLook/dotlook-restore.ps1` on the phone is always up to date.
  Send it to your computer in advance. It needs USB debugging. `-Uninstall` also removes the app.
- **Wallpaper**: Android does not let apps read the current wallpaper. DotLook asks you for the original picture first. If you
  skip that, undoing brings back Samsung's default wallpaper.

## Uninstall

Use DotLook > **Prepare to uninstall**: it restores and checks everything, then opens Android's uninstall dialog. If you
delete the app directly, the features disappear and One UI Home returns, but ringtones, wallpaper, monochrome and animation
speed keep their last value. In that case run the rescue script or set them in the phone's settings.

## Known limits

Not possible without root: replacing Samsung's lock screen, recent apps screen, Always On Display, system font, or removing
the original panel and status bar. DotLook draws over them where that is safe. `FEASIBILITY.md` has the full list and
DotLook > Compatibility report shows it for your phone.

- The right end of the status bar is never covered, because Android shows camera, microphone and location use there.
- After a restart, alarms work only once you have unlocked the phone. Keep a second alarm in the Samsung clock.
- The keyboard has no suggestions or autocorrect. Those need to remember what you type, and this keyboard stores nothing.
- Samsung's own notification popups also appear unless you switch them off per app in the phone's settings.
- During the first moment of a slow app start, a swipe down opens Samsung's panel instead of DotLook's.

## Build

```
.\g.ps1 :app:assembleDebug      # PowerShell; ./g.sh in Git Bash
.\g.ps1 :app:assembleRelease    # small and fast build
.\g.ps1 testDebugUnitTest :app:lintDebug
```

It needs Android Studio (for its JDK) and SDK platform 37. `docs/RELEASE.md` explains signing and `docs/KOTLIN_NOTES.md` helps
if you come from Java.
