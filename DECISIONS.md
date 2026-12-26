# Decisions

1. **Git identity**: taken from the existing global config and set for this repo only, because the owner was away and asked for no questions.
2. **Settings are `Pref<T>` values in one DataStore**. One place to read, observe, export and import; presets are just sets of them.
3. **One string table** (`tools/strings.tsv`) generates both languages, so English and Spanish cannot drift apart.
4. **Glyphs are vector paths in one text file**. The same source draws line icons, dot-matrix icons, UI icons and the icon pack.
5. **Own dot-matrix renderer** for clocks, widgets, wallpapers and status bar, because dot size must be adjustable. Doto is used for headings, Geist for text (both SIL OFL).
6. **Widgets are bitmaps in `RemoteViews`; Glance is used for the interactive list widgets**. RemoteViews cannot load app fonts, and a bitmap a minute is cheaper than a Glance session a minute.
7. **Minute updates use a non-waking alarm** (`AlarmManager.RTC`), so nothing runs while the phone sleeps.
8. **All overlays use `TYPE_ACCESSIBILITY_OVERLAY`** from one service. One permission instead of two, and they all vanish if the service stops.
9. **Shizuku access is a fixed list of operations**, not a free shell. A bug elsewhere cannot run arbitrary commands.
10. **`WRITE_SECURE_SETTINGS` is accepted as an alternative to Shizuku**. It survives reboots, Shizuku does not.
11. **Separate small databases per module**, so a broken one cannot take down the others.
12. **Sounds are synthesised in code** at run time. Original by construction, tiny APK.
13. **Weather is Open-Meteo**: no key, no account.
14. **Compose BOM 2026.09.00, not 2026.12.00**. Compose 1.13 needs SDK platform 37.1, and installing SDK packages is outside the project folder. To move up: install platform 37.2 in Android Studio, set `compileSdk` to 37.2 in `build-logic`, then raise `composeBom`.
15. **Kotlin 2.4.21, not 2.5**: Hilt 2.61 stops with "maximum supported version is 2.4.0".
16. **Switches and sliders use the journal too** (`Controls` in `revert`): rotation, Do not disturb, brightness, volume, ringer and radios. Returning to the original value closes the entry. "Restore everything" therefore also puts back volume and switches.
17. **The torch is not in the journal**. Android ties it to the app that switched it on and turns it off when that app stops, so there is no saved value to restore.
18. **The home layout is an immutable value in one JSON file**, not a database. A move is applied completely or not at all, the backup file is the same text, and the rules are tested with thousands of random moves.
19. **The launcher draws DotLook's own widgets itself**, so a new home screen works without the "allow widgets" dialog. Widgets of other apps use Android's normal widget system.
20. **The home activity is disabled while the launcher switch is off.** Switching it off hands the home screen back to One UI Home without a visit to settings.
21. **Minimum Android version is 15 (API 35)**, the version the S25 Ultra shipped with. This removed all branches for older versions.
22. **Every overlay has its own coroutine scope** whose errors go to `FeatureGuard`, so one failing overlay cannot end the app.
23. **Samsung's popups are never switched off for the whole phone**, because that could swallow the incoming call popup. DotLook's cards show for apps whose Samsung popup is off; the owner decides per app.
24. **The right end of the status bar is never covered**: Android shows camera, microphone and location use there.
25. **A swipe that the system takes over finishes opening the panel.** Android may grab a finger that starts on the status bar after a few pixels, so following the finger all the way cannot be relied on.
26. **Crashes in the first seconds after an update do not count for safe mode.** Android may start the process before the new files are ready.
27. **Light patterns change at most every 170 ms**, which is never more than three flashes a second. A unit test checks every pattern, the worst possible one and the torch.
28. **DotLook restarts its own process to connect to Shizuku.** Shizuku only contacts apps that start after it, and the accessibility service keeps DotLook running. A button does this in a second; Android then binds the service again.
29. **`WRITE_SECURE_SETTINGS` can be kept through Shizuku** with one button, so monochrome mode and animation speeds also work after a reboot. It is never requested silently.
30. **A mode stores what it replaced before it changes anything.** Switching from one mode to another keeps the first memory, so "Go back to before" always returns to the owner's own setup.
31. **Modes and setup files never switch on the rear flash or automation**, and never contain notes, places, running timers or safe mode state.
32. **"Restore everything" also switches every feature off.** Otherwise a schedule, a rule or monochrome mode could change the phone again a minute later.

33. **Rules and modes undo in layers.** A rule's mode lies on top of the mode the owner chose. When the rule ends, only its own
    changes are taken back. Found by testing: one shared memory wiped the owner's setup when a rule ended.
34. **The keyboard has no suggestions or autocorrect.** They need a word list and, to be good, a memory of what was typed. The
    spec asks for a keyboard that stores nothing, so the honest answer is a plain one, and the page says to keep Samsung's for that.
35. **Tools are one activity with aliases.** "Show tools as separate apps" only switches the aliases on, so there is no second app to
    install, update or remove.
36. **A note gets its number when it is opened, not when it is saved**, so rotating the phone in the middle cannot save it twice.
37. **A front window that cannot be read counts as private.** Android 17 hides permission dialogs from accessibility services, so
    their name is never known. Found by testing: the status bar stayed visible over them. An app that is just starting gets
    0.3 seconds to become readable, otherwise the bar would blink at every start.
38. **"Transform my phone" uses the same list as the "Full" mode**, plus wallpaper and sounds. One list, one undo. It never switches
    on the rear flash, monochrome, weather or automation.
39. **Battery use is described, not invented.** Android does not tell an app its own consumption. The page shows measured processor
    time and memory, says why each feature costs something, and links to the phone's own battery page.
40. **The edge light leaves out the top right corner**, for the same reason as the status bar.
41. **Without a private key, release builds are signed with the debug key**, so `assembleRelease` always gives an installable APK.
    `docs/RELEASE.md` explains the limits and how to make a key.
42. **New options never change the look on their own.** Every option of version 1.1 starts at the 1.0 look, and nothing from 1.0
    was taken out. A complete style resets only the settings listed in `Style.KEYS` and remembers the look from before.
43. **Glass has two honest forms.** An app gets no pixels of other apps, only a blur made by the system. So DotLook's own pages
    draw their background themselves and really bend it. Panel, power menu, dialogs and app drawer use the system blur. Small
    popups get tint and a lit rim without blur, because the system would blur the whole screen around them.
44. **Readability beats transparency.** Small glass popups keep at least 78 % tint, secondary text gets brighter over other apps,
    and high contrast switches glass off.
45. **The edge light can only be slowed down, not sped up**, so the flash limit holds for every pattern.
46. **A cancelled touch on the panel strip opens the panel.** Right after a start Android takes the finger over before the app sees
    a movement. In 1.0 that first swipe was lost. A tap ends with a normal release and still does nothing.
47. **The home screen dims slightly when it blurs.** Android leaves the blur of an activity out when its dimming is zero.
48. **DotLook icons can be switched off for all apps**, or kept only for apps that have a drawing. A choice for one app always wins.
    DotLook's own tools keep their drawings, because they share a single app icon and would look the same.
