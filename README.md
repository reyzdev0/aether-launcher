# Aether Launcher v0.3.4 (`com.aether.launcher`)

Fabric 1-Click Installer + OptiFine/Forge `inheritsFrom` Resolver + Mod Manager + Persistent Settings.

## What's New in v3.4
- **Fabric Auto-Installer**: Fetches Fabric Loader versions from `meta.fabricmc.net` and installs the Fabric version profile JSON plus all required Maven libraries in one click.
- **`inheritsFrom` Modded Profile Support**: Automatically detects Fabric, OptiFine, Forge, and NeoForge profiles in `/minecraft/versions/` and merges their libraries and `mainClass` with the base vanilla version.
- **Mod Manager (`/minecraft/mods/`)**: Import `.jar` mods directly from Android storage, toggle mods on/off (`.jar` <-> `.jar.disabled`), or delete them.
