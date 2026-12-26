# Projector launcher (Glass Home)

A light home screen for an Android 11 projector (1280x720, 1 GB RAM, D-pad remote): screen sharing, a browser, favourite apps, HDMI and settings. No ads, no analytics, no runtime libraries.

## Build and test

    export JAVA_HOME=~/Android/jdk17
    ./gradlew testDebugUnitTest assembleRelease

The APK is `app/build/outputs/apk/release/app-release.apk`. If the wrapper's download times out, use `~/Android/gradle-8.13/bin/gradle` instead of `./gradlew`.

## See it on the laptop

    tools/preview.sh

Opens a projector-sized Android TV window with the app installed. Arrow keys move, Enter is OK, Esc is Back, Home is Home. Close the window to stop.

## How it works

- **Glass** (`Ui.kt`, `Wallpaper.kt`): Android 11 has no live blur, so the wallpaper is blurred once and each panel draws its own slice.
- **Wallpaper** (`WallpaperActivity.kt`, `LocalServer.kt`): the phone page runs only while that screen is open, is encrypted and needs the code shown on it. `tools/make_wallpaper.py` makes the built-in one.
- **Sharing** (`ShareActivity.kt`): shows steps and opens the projector's own receiver, `com.android.toofifi`. Do not remove that app.
- **Any laptop** (`LaptopActivity.kt`, `LocalServer.kt`, `assets/share.html`, `assets/receive.html`): the laptop's browser opens a page served by the projector and sends its screen over WebRTC. It runs only while that screen is open and needs the code shown on it. Browsers allow screen capture only over HTTPS, so the projector makes its own certificate and the browser warns once.
- **Browser** (`BrowserActivity.kt`): WebView in its own process, pointer, own keyboard, ad and tracker hosts blocked by `assets/blocked_hosts.txt` (from [Peter Lowe's list](https://pgl.yoyo.org/adservers/), with a few added), which can be turned off per site. Zoom is kept per site. The start screen offers the last page again.
- **Suggestions** (`Suggestions.kt`, `FeedView.kt`): rows below home. YouTube and Prime Video publish theirs through Android TV, which needs the TV listings permission. Netflix does not, so its row is the public weekly Top 10 for the country of the projector's time zone (`Country.kt`), read from netflix.com/tudum. Places without a list get the worldwide one. If Netflix changes that page the row disappears or stays at the last list. Nothing loads until someone scrolls down.
- **Festivals and birthdays** (`Festival.kt`, `Art.kt`, `PersonaliseActivity.kt`): characters on home, drawn by code. Movement lasts five seconds, then everything is still. Birthdays are stored only on the projector. `HinduCalendar.kt` works out the dates that follow the moon from sun and moon positions, so they do not run out; `FestivalTest.kt` compares them with published ones.
- **Sleep timer** (`Sleep.kt`): sends Pause, takes the sound and shows a black screen. If the black screen does not appear over other apps, allow it once: `adb shell appops set dev.glasshome SYSTEM_ALERT_WINDOW allow`.
- **Kids mode** (`Kids.kt`): a simple barrier, not a lock. Forgotten PIN: `adb shell pm clear dev.glasshome` resets the whole app.
- **Guest Wi-Fi, photos, special days** (`Typing.kt`, `Photos.kt`): kept in the app's private storage and sent nowhere.
- **Phone remote** (`Remote.kt`, `Qr.kt`, `assets/remote.html`): a web page on port 8088, only while one of this app's screens is showing. A phone pairs with the code on the wall and is forgotten twelve hours after its last use. Android lets an app press keys only in its own windows, so it cannot control other apps. The page is encrypted with the projector's own certificate, so phones warn once; port 8088 only sends browsers on to it (port 47088).
- **Continue watching** (`Suggestions.kt`): what apps report to Android TV as half watched. Needs the same permission as the other rows.
- **Weather** (`Weather.kt`): off until a town is chosen. Asks Open-Meteo.com every half hour while home is open, with the town's position rounded to one decimal.
- **Browsing data** (`Browsing.kt`): stops the browser's process and deletes its folder, on request or whenever the browser closes.
- **Hidden apps** (`Apps.kt`): factory test tools are left out of All apps.

## Security

- Pages for phones and laptops use HTTPS with a certificate made on the projector (`Certificate.kt`). Nobody can read what is sent. The first visit cannot prove that the page comes from the projector, so accept the warning only on your own Wi-Fi.
- Codes have six digits, change every time, and stop working after ten wrong tries.
- Android checks that every update is signed with the same key. The key is not in this repository.
- Not covered: the projector's factory software, and its debugging port (ADB) if that is left on.

## Undo on the projector

    adb shell pm enable com.ashd.launcher10
    adb uninstall dev.glasshome

## Releases and updates

1. Raise `appVersion` in `gradle.properties` and commit.
2. Run `tools/release.sh`. It tests, builds, signs, tags, pushes and publishes the APK on GitHub.

The app checks this repository's latest release when it starts and every six hours after that. It downloads a newer version, shows **Update** at the top of home, and Android asks before installing. Settings has an Update row too.

The signing key is in `signing/`, which git ignores. **Back that folder up.** Android only accepts updates signed with the same key, so if it is lost, the app has to be uninstalled and installed again.

The projector has no screen for allowing installs, so allow them once from a computer:

    adb shell appops set dev.glasshome REQUEST_INSTALL_PACKAGES allow

Design notes are in `design/`. Fonts: Inter, SIL Open Font License.
