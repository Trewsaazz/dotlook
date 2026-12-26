# Testing

**Nothing has been verified on a real S25 Ultra yet.** No phone was connected during development. "Emulator" below means a
stock Android 17 image (Pixel style, no One UI) with the screen size of the S25 Ultra, unless noted.

## Automatic

| What | How | Result |
|---|---|---|
| Logic: journal, revert, private apps, layout, patterns, flash limit, keyboard, calculator, alarms, modes, search | `testDebugUnitTest` | passes |
| Static checks of all modules | `:app:lintDebug` | no issues; exceptions with reasons in `lint.xml` |
| First start changes nothing; search; a real setting changed twice and restored; **every page opens and every control has a name for TalkBack** | `MainFlowTest` | passes in English at 100 % and Spanish at 200 % text |

**Do not run `connectedDebugAndroidTest` on your own phone while changes are applied.** Gradle uninstalls the app afterwards,
and the list of changes goes with it. Run the tests without uninstalling:

```
.\g.ps1 :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w com.trew.dotlook.test/androidx.test.runner.AndroidJUnitRunner
```

## Undoing, by hand on the emulator

| Scenario | Result |
|---|---|
| Transform, then Restore everything | Ringtone, notification and alarm sound identical to the originals, home app back, wallpaper back to the system default |
| Restart with changes applied | Service, features and the list of changes come back |
| Permission revoked before restoring | Failed values stay in the list with the reason; restored after granting it again |
| App updated between change and restore | Restores correctly |
| App killed in the middle of a change, or before it | Unit tests: finished or forgotten at the next start |
| Rescue script with the app stopped | Restored all values; panel and status bar gone |
| Shizuku stopped | Last value stays; the page says that Shizuku is needed |
| Both volume keys, notification button, ADB command | Everything drawn over other apps disappears |

## Measured (release build, emulator with software graphics; a real phone is much faster)

| | |
|---|---|
| Cold start | 1.5 s (the emulator's own Settings app: 0.9 to 1.3 s) |
| Memory with everything on | 51 MB |
| Processor, home screen idle | 0.25 % of one core |
| Processor, screen off | 0 |
| APK | 5 MB |

Scrolling could not be judged, because the emulator draws without a graphics card. Battery use needs a day on the phone.

## Built, but not tried even on the emulator

Rear flash in reality, light with music, reply from the panel, snooze, moving tiles by dragging, per-person light rules, the
pattern editor, restart and power off through Shizuku, work profile, app shortcuts, pin requests, icon pack in another launcher,
photo and live wallpaper, wallpaper schedule, triggers by time, charger, Bluetooth and battery, contacts, calendar and steps
widgets, alarm in deep sleep, the feel of vibrations.

## Hand checks on the S25 Ultra

Do these in order. Tick them here and only then write "verified on device" in ROADMAP.md.

- [ ] Installs with Auto Blocker off; keeps working after turning it on again
- [ ] "Allow restricted settings" is where the app says it is
- [ ] Health check and Compatibility report show no surprises (One UI version, haptics, flash levels)
- [ ] Transform, with your real wallpaper picked as the original. Then Restore everything: wallpaper, all sounds and One UI Home are back
- [ ] Transform again. Restart the phone, unlock it: panel and status bar come back
- [ ] Swipe down on the left opens DotLook's panel, on the right Samsung's
- [ ] Open the camera, then a call to the microphone: the green dot at the top right is visible, never covered
- [ ] Status bar, panel and light vanish over: a permission dialog, a password field, your banking app, Samsung Wallet. If a
      banking app is missed, add it: System surfaces > Status bar > Never draw over these apps
- [ ] Incoming call with DotLook on: ringing, answering and hanging up are normal; volume keys show Samsung's panel in the call
- [ ] Emergency call button on the lock screen works
- [ ] Hold both volume keys for two seconds: everything disappears
- [ ] An alarm rings with the phone locked and untouched overnight (set one in the Samsung clock as well)
- [ ] Status bar lines up with the camera hole; the space at the right is wide enough for Samsung's icons
      (System surfaces > Status bar)
- [ ] Light around the edge follows the screen corners
- [ ] Samsung's volume panel does not appear together with DotLook's
- [ ] Rear flash pattern is slow and stops by itself
- [ ] Shizuku: monochrome on and off, dark mode, Wi-Fi tile
- [ ] Monochrome after a restart without Shizuku ("Keep access")
- [ ] Widgets on the lock screen, if One UI offers them
- [ ] Battery page of the phone after one day; try Battery saver mode if DotLook is above 3 %
- [ ] Glass: One UI allows blur behind the panel (Appearance > Glass says so if not); no stutter when opening it
- [ ] Glass: light on the rim follows the phone when you tilt it
- [ ] First swipe for the panel works right after a restart
- [ ] The rescue script from your computer
