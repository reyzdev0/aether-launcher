# AETHER OS

AETHER OS is a modern, portrait-first Android application that simulates a mobile operating-system experience. It runs **inside Android** and does not replace or modify the host operating system.

## Features

- Premium dark/light interface with AETHER gradient home screen
- App drawer with live search
- Local Notes with persistent storage
- File picker integration for documents, images and audio
- Calculator with arithmetic expressions and parentheses
- Clock and links to native alarm/timer apps
- Browser hand-off to the installed browser
- Settings, theme preference and device information
- Demo AETHER Store and System Monitor
- GitHub Actions workflow that builds and uploads the APK

## Build locally

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, Gradle 8.9.

```bash
gradle assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

## Build on GitHub

1. Create a GitHub repository and upload the contents of this project.
2. Push to `main` or `master`, or open **Actions → Build AETHER OS APK → Run workflow**.
3. Open the completed workflow run.
4. Download the `AETHER-OS-debug` artifact.

## Package

`com.aether.os`

## Notes

Some apps intentionally hand off to Android system apps (browser, calendar, alarm, document picker). The Store is demo content and does not install packages. AETHER OS does not request broad storage permissions; it uses Android's Storage Access Framework.
