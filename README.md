# Note Studio

Offline-first Android notes app (Kotlin, Jetpack Compose).

## Setup
- Android Studio with its bundled JDK, Android SDK platform 37.1.
- `local.properties` holds `sdk.dir`; Android Studio creates it.

## Build, test, install (PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```
```powershell
.\gradlew.bat installDebug
```

If Gradle fails with `Unable to establish loopback connection`, point Java's socket folder at a short path:
```powershell
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=F:/nstmp"
```
The folder must exist.

See `docs/RELEASE.md` for signing and publishing.

## Layout
- `app/` application (packages: `ui`, `navigation`, `domain`, `data`)
- `design/` mocks and `cut_assets.py`, which cuts app art from them (`python design/cut_assets.py`, needs Pillow and NumPy)
- `docs/` architecture, design spec

## Ads and Premium
- Debug builds use Google's test AdMob IDs.
- Release builds take real IDs from `~/.gradle/gradle.properties`: `admobAppId`, `admobBannerId`. Without them a release shows no ads.
- Premium is a Play subscription with product ID `premium` (`PREMIUM_PRODUCT`). Create it in Play Console with at least one base plan, upload a build to a test track, and add license testers.
- Before publishing: a privacy policy, a consent message in AdMob (Privacy & messaging), and the Play Data safety form (ads collect the advertising ID).
