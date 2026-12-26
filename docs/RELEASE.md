# Release build and signing

`.\g.ps1 :app:assembleRelease` writes `app/build/outputs/apk/release/app-release.apk`. R8 shrinks it from 37 MB to 5 MB.

Without a key of your own it is signed with this computer's debug key. That is fine for your own phone. Do not share such an
APK, and remember that the debug key is lost if you reinstall Windows: Android then refuses updates over the installed app.

## Make your own key (once)

1. In Android Studio's terminal, **outside** this project folder, for example in `C:\Keys`:

   ```
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore dotlook.jks -alias dotlook -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Create `keystore.properties` in the project folder. Git ignores it.

   ```
   storeFile=C:/Keys/dotlook.jks
   storePassword=...
   keyAlias=dotlook
   keyPassword=...
   ```

3. Back up the `.jks` file and its password somewhere safe. Without them you can never update the installed app.

Changing from the debug key to your own key means uninstalling first. Use **Prepare to uninstall** in DotLook, so the phone gets
its original values back, and save a setup file.

## Before each release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `.\g.ps1 testDebugUnitTest :app:lintDebug :app:assembleRelease`
3. Install over the previous version, open Undo changes and check that the list is still there.
4. Go through the hand checks in `TESTING.md`.
5. Copy the APK to `apk/` and tag the commit.
