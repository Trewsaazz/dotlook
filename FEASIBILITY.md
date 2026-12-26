# Feasibility

Target: Galaxy S25 Ultra. Stable **One UI 9 (Android 17, API 37)** reached the S25 series on 28 September 2026.
The phone was not connected while this was written, so One UI specific rows say what still needs a check on the phone.

Classes: **API** normal Android API · **Overlay** drawn on top by our accessibility service · **ADB** needs Shizuku, or
one `adb` grant · **Good Lock** only Samsung's own tools can do it · **No** impossible without root.

| Feature | Class | Why, and what we do |
|---|---|---|
| Launcher, drawer, folders, gestures | API | Any app can be the Home app (`RoleManager.ROLE_HOME`). |
| Recents screen, gesture animation into Home | No | Recents belongs to One UI Home and is signed by Samsung. With a third-party launcher the system still shows Samsung's recents. |
| Work profile apps | API | `LauncherApps` lists managed-profile apps and shows the work badge. |
| Secure Folder apps | No | Secure Folder is a Knox user that is hidden from other launchers. We show the Secure Folder app itself. |
| Notification dots | API | Through our notification listener. |
| Icons in our launcher | API | We draw every icon. |
| Icons in One UI Home | Good Lock | One UI Home ignores third-party icon packs. Theme Park can import icon packs. |
| Icons in other launchers | API | Icon pack resources (`appfilter.xml`), used by Nova, Lawnchair, Niagara and others. |
| Widgets | API | API 37 throws if bitmaps in one widget exceed 6 x screen width x height bytes, so we draw one bitmap per widget. |
| Dot font in a self-ticking `TextClock` | No | `RemoteViews` inflates in a restricted context, which ignores app fonts. We redraw a bitmap each minute with a non-waking alarm. |
| Lock screen widgets | API, unconfirmed on One UI | Android 16 QPR1 brought them to phones; widgets are eligible unless they opt out. Samsung's docs only list first-party widgets. We declare `keyguard` support; check on the phone. |
| Static and live wallpaper | API | `WallpaperManager`, `WallpaperService`. |
| Reading the current wallpaper | No | Needs a permission normal apps cannot hold since Android 13. We ask for the original before replacing it, and can only clear to the system default otherwise. |
| Always On Display | No | Samsung system component. Alternative: screen saver while charging, plus Good Lock guide. |
| Ringtone, notification and alarm sound | API | `RingtoneManager` with "modify system settings". One UI keeps separate values for the second SIM; those are left alone. |
| Samsung system UI sounds (lock, charging) | No | Not exposed to apps. |
| Custom panel on swipe down | Overlay | A thin touch strip at the top opens it. The right end of the bar is never covered, so the Samsung panel always opens there. |
| Wi-Fi, mobile data, Bluetooth toggles | API opens system panel / ADB toggles | Apps have not been able to toggle these since Android 10 to 13. `svc wifi|data|bluetooth` works as the shell user. |
| Notification list, reply, dismiss, snooze | API | `NotificationListenerService`. OTP content can be hidden from listeners by Android 15 and later. |
| Replacing Samsung heads-up popups | Overlay + ADB | We can draw our own, but Samsung's still appears unless `heads_up_notifications_enabled` is set to 0 (journaled, reversible). |
| Status bar | Overlay | Drawn over the original. The original cannot be removed. The right end stays uncovered because the camera, microphone and location indicators live there. |
| Hiding stock status icons | ADB, unproven on One UI | `icon_blacklist` works in AOSP. QuickStar (Good Lock) is Samsung's own route. |
| Volume panel | Overlay | Accessibility key filter. Stock panel is used in calls, on the lock screen and while an alarm rings. |
| Power menu | Overlay | Opened from our panel or a gesture. Holding the real power button cannot be intercepted. Restart and power off need Shizuku; otherwise the system menu opens. |
| Charging animation, low battery card | Overlay | Samsung's own charging animation is separate and may play as well. |
| Navigation pill, edge gestures | Overlay | Global actions Back, Home, Recents. The stock gesture bar can only be hidden in Samsung settings. |
| Lock screen replacement | No | Security. We offer an optional clock and media activity that shows over the lock screen and never unlocks it. |
| Screen saver | API | `DreamService`. |
| Edge and cutout light patterns | Overlay | |
| Real glyph lights | No | The hardware does not exist on this phone. Alternatives: screen edge light and rear flash. |
| Rear flash patterns | API | `CameraManager.setTorchMode`, at most 3 flashes per second. |
| Light synced to the actual audio signal | Not included | Would need microphone permission. We pulse while media plays instead. |
| Monochrome screen | ADB | `accessibility_display_daltonizer` settings, or one `adb` grant of `WRITE_SECURE_SETTINGS`. |
| Animation speeds | ADB | Global settings. |
| Dark mode schedule | ADB | `cmd uimode night`. |
| System font | Good Lock / Samsung | One UI only accepts signed font packages. zFont-style tricks are not a clean revert, so not included. |
| System colours in all apps | Samsung | Palette comes from the wallpaper: with our monochrome wallpapers, choose the grey palette in Settings. |
| Samsung themes, fabricated overlays | Not included | Not proven on One UI 9 and could not be tested without the phone. |
| Side button opens Quick capture | API | One UI lets you choose an app for double press (Settings > Advanced features > Side button). The app cannot set it. |
| Keyboard | API | `InputMethodService`. |
| Alarms | API | `setAlarmClock` + foreground service + full-screen notification. After a restart they work only once the phone was unlocked, because the app data is encrypted until then. |

## Android 17 rules that shape the code
- **Background audio**: sound, audio focus and volume changes need a visible activity or a foreground service with
  while-in-use capability. Failures are silent. Alarms with exact-alarm permission and `USAGE_ALARM` are exempt.
- **Overlays and accessibility**: sideloaded apps start with "restricted settings". The owner must allow them in
  App info > menu > Allow restricted settings. Advanced Protection mode blocks this kind of service.
- **Permission dialogs** are invisible to accessibility services that are not certified as accessibility tools. We treat every
  window we cannot read as private.
- **Shizuku** gives access only to app processes that start after it. DotLook has a button that restarts it for this.
- **Large screens** ignore orientation locks when targeting 37, so every screen is resizable.

## Installing a sideloaded app in 2026 and later
- Samsung **Auto Blocker** blocks installs from outside the stores and commands over USB. Turn it off to install,
  then turn it back on.
- Google's developer verification started in Brazil, Indonesia, Singapore and Thailand on 30 September 2026 and expands
  in 2027. Installing with `adb install` keeps working for unregistered apps.

## Sources
- [One UI 9 stable for S25](https://www.droid-life.com/2026/09/28/galaxy-s25-ultra-one-ui-9-updates-the-beginning/)
- [Android 17 changes, all apps](https://developer.android.com/about/versions/17/behavior-changes-all) and
  [targeting 17](https://developer.android.com/about/versions/17/behavior-changes-17)
- [Background audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio)
- [Lock screen widgets FAQ](https://android-developers.googleblog.com/2025/03/widgets-on-lock-screen-faq.html)
- [Good Lock and One UI 9](https://www.sammobile.com/news/samsung-reveals-which-good-lock-modules-work-with-one-ui-9-0/)
- [Developer verification](https://support.google.com/android-developer-console/answer/16561738)
- [Shizuku setup](https://shizuku.rikka.app/guide/setup/)
