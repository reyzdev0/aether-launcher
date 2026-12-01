# Aether Launcher (`com.aether.launcher`)

Modern Android Minecraft: Java Edition Launcher starter built with **Kotlin** and **Jetpack Compose (Material 3)**.

## Included Features
- **Landscape Gaming Dashboard**: Sidebar navigation rail, live console output, and launch progress pipeline.
- **Live Mojang Version Manifest**: Fetches official `release` and `snapshot` versions directly from `piston-meta.mojang.com`.
- **Engine & JVM Settings**: RAM allocation slider (1GB–8GB), Graphics Renderer switcher (`GL4ES`, `Zink`, `ANGLE`), Java Runtime selector (`JRE 8 / 17 / 21`), resolution scaling, and custom JVM flags.
- **Account Manager**: Switch between Offline/Local profiles and Microsoft account placeholders.
- **GitHub Actions Ready**: Pre-configured `.github/workflows/build.yml` that builds `app-debug.apk` without SDK setup errors.

## Next Steps for Native Execution
To run actual Minecraft Java `.jar` files on Android, integrate:
1. **ARM64 OpenJDK Runtime** (JRE 8/17/21 extracted into `filesDir/runtimes`).
2. **LWJGL3 Android Port + GL4ES / Zink** native `.so` libraries via JNI (`SurfaceView`).
3. **Microsoft OAuth2 (MSA -> Xbox Live -> XSTS -> Minecraft Token)** authentication flow.
