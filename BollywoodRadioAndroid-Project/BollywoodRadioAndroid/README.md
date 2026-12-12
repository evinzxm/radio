# Bollywood Radio Android App

Native Android app for Android phones and Android TV / Google TV.

## Features
- Internet radio playback using AndroidX Media3 / ExoPlayer.
- Background media playback service with media session controls.
- Add, edit, and delete station names and stream URLs.
- Local station persistence using Android SharedPreferences (JSON).
- Search stations and mark favorites.
- D-pad / keyboard focusable controls for TV remotes.
- Previous / next station and media-key support.

## Build APK

Open this folder in Android Studio (Hedgehog or newer), allow Gradle sync, then choose:
**Build > Build Bundle(s) / APK(s) > Build APK(s)**.

The APK is normally created at:
`app/build/outputs/apk/debug/app-debug.apk`

Or, with Gradle and Android SDK installed:
`gradle assembleDebug`

Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3.
