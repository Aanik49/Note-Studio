# Release

## Once
1. Make an upload key and keep it (and its passwords) somewhere safe, outside this folder:
   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\note-studio-upload.jks" -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Add to `~/.gradle/gradle.properties` (never to the project; use forward slashes in the path):
   ```properties
   releaseStoreFile=C:/Users/you/note-studio-upload.jks
   releaseStorePassword=...
   releaseKeyAlias=upload
   releaseKeyPassword=...
   admobAppId=ca-app-pub-...~...
   admobBannerId=ca-app-pub-.../...
   ```
   Without the AdMob lines the release shows no ads.

## Each release
1. Raise `versionCode` (and `versionName`) in `app/build.gradle.kts`.
2. `.\gradlew.bat testDebugUnitTest lintDebug bundleRelease`
3. Upload `app/build/outputs/bundle/release/app-release.aab` to a test track first.
4. Install from the test track and check: create, edit, lock and restore a note; a reminder; each widget; a test purchase.

## Play Console, before publishing
- **Privacy policy:** publish `PRIVACY_POLICY.md` at a public URL, enter it in the store listing, and link it in the app. The link on the onboarding screen only says it is not published yet, and Settings has none.
- **Data safety:** AdMob collects the advertising ID, device and app information, approximate location (from IP) and ad interactions, for advertising. Notes never leave the device.
- **Ads and advertising ID:** declare that the app has ads and uses the advertising ID.
- **AdMob:** create the consent message under Privacy & messaging.
- **Subscription:** product ID `premium`, at least one base plan, license testers added.
- **Permissions:** microphone (voice notes, on tap), notifications and exact alarms (reminders), boot completed (reschedule reminders), biometric (unlock).
- **Store listing:** name, descriptions, 512 px icon, 1024x500 feature graphic, phone screenshots, content rating, target audience.
- Check Play's current target API level rule; the app targets 36.
