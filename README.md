# Aether Launcher v0.3 (`com.aether.launcher`)

Full Asset & Library Downloader Foundation + Compact Modern UI.

## What's New in v3
- **4-Stage Full Minecraft Downloader (`MojangRepository.kt`)**:
  1. Fetches `{version}.json` metadata from Mojang Piston API.
  2. Downloads and verifies `{version}.jar` with SHA-1 checksums.
  3. Filters Java libraries using OS rules (`linux` / JVM) and downloads them concurrently (6 parallel workers) into `/minecraft/libraries`.
  4. Downloads the Asset Index JSON and syncs thousands of game assets (sounds, textures, languages) concurrently (8 parallel workers) into `/minecraft/assets/objects`.
- **Smart Resume & SHA-1 Verification**: If a download is cancelled or interrupted, already-verified files are skipped automatically when you tap **RESUME**.
- **Automatic Classpath Builder (`RuntimeBridge.kt`)**: Dynamically constructs the full `-cp` argument containing all downloaded libraries + `client.jar` plus `--assetIndex`.
