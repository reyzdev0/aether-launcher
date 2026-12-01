# Aether Launcher v0.3.2 (`com.aether.launcher`)

Persistent APK Signing + Full Mojang Downloader + External Storage Support.

## What's New in v3.2
- **Persistent APK Signing (`app/aether-signing.jks`)**: Every build from GitHub Actions uses the exact same signing key so you can install future builds directly as an **Update** over the installed app without uninstalling or losing downloaded game files.
- **External Data Folder (`/Android/data/com.aether.launcher/files/aether_data/`)**: Copy existing `versions/`, `libraries/`, and `assets/` folders from other launchers directly via ZArchiver or MT Manager.
