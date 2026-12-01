# Aether Launcher v0.2 (`com.aether.launcher`)

Compact Modern Android Minecraft: Java Edition Launcher Foundation.

## What's New in v2
- **Compact Landscape UI**: Slim 148dp navigation rail, compact 34dp action buttons, and dense status cards tailored for mobile screens.
- **LTW Renderer Support**: Added `LTW (OpenGL 3.x+ / Shaders)` (`libltw.so`) alongside `GL4ES`, `Zink`, and `ANGLE` in `RendererBackend` and `RuntimeBridge`.
- **Launcher Theme Engine**: Live theme switcher (`Aether Cyan`, `Emerald Void`, `Crimson Pulse`, `Amethyst Dusk`) + adjustable card glass opacity slider.
- **Core Foundation Modules**:
  - `AetherPaths.kt`: Auto-creates `/files/aether_data/{runtimes,minecraft/versions,libraries,assets,mods,controls,logs}`.
  - `MojangRepository.kt`: Downloads real `{version}.json` and `{version}.jar` from Mojang Piston API into local storage.
  - `RuntimeBridge.kt`: Prepares environment variables (`POJAV_RENDERER=opengles3_ltw`, `JAVA_HOME`, `AETHER_RES_SCALE`) and JVM arguments ready for native JRE/LWJGL hook.
