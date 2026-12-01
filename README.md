# Aether Launcher v0.3.3 (`com.aether.launcher`)

Persistent Settings & Theme Storage + In-App Update Announcement Banner & Dialog.

## What's New in v3.3
- **Persistent Settings (`PrefsManager.kt`)**: Theme preset, card opacity, renderer (`LTW`, `Zink`, `GL4ES`, `ANGLE`), Java runtime, RAM allocation, resolution scale, JVM arguments, selected version, and offline accounts are now saved permanently across app restarts.
- **In-App Update Announcement**: Automatically displays a "What's New" popup when a new version is installed, plus an interactive announcement ticker banner on the Home dashboard.
- **Direct APK Updates**: Uses the exact same `app/aether-signing.jks` key as v3.2 so you can update directly without uninstalling.
