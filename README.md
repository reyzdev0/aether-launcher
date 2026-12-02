# 🚀 Aether Launcher (v0.3.6)

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="120" alt="Aether Launcher Logo">
</p>

<p align="center">
  <b>Dynamic Minecraft Launcher for Android (ARM64)</b><br>
  <i>Built with Jetpack Compose, Material 3, and Native JRE ARM64 Execution</i>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-v0.3.6-F43F5E?style=for-the-badge&logo=android" alt="Version">
  <img src="https://img.shields.io/badge/Platform-Android_ARM64-10B981?style=for-the-badge&logo=linux" alt="Platform">
  <img src="https://img.shields.io/badge/Kotlin-2.0.21-00E5FF?style=for-the-badge&logo=kotlin" alt="Kotlin">
  <img src="https://img.shields.io/badge/License-MIT-purple?style=for-the-badge" alt="License">
</p>

---

## 🌟 Dynamic Features & Highlights

Aether Launcher dirancang khusus untuk pengalaman bermain Minecraft Java Edition di perangkat Android secara mulus, dinamis, dan mandiri tanpa perlu bergantung pada file eksternal launcher lain:

* **⚡ Built-in JRE 21 / 17 / 8 ARM64 Auto-Downloader**: Launcher secara otomatis mengunduh, mengekstrak, dan mengatur izin eksekusi (`+x`) pada binari Java (`bin/java` & `libjli.so`) langsung ke memori internal executable (`context.filesDir/runtimes/`).
* **🔄 Dynamic Fabric Meta API (`1.21.10+`)**: Mengambil data versi game dan loader terbaru langsung dari peladen resmi Fabric secara *real-time*, lengkap dengan resolver profil `inheritsFrom` untuk OptiFine, Forge, dan NeoForge.
* **🎨 Dynamic Glassmorphism & Themes**: Pilihan tema kustom dinamis (*Aether Cyan*, *Emerald Void*, *Crimson Pulse*, *Amethyst Dusk*) dengan slider opasitas kaca (*glassmorphism*) yang elegan.
* **📦 Integrated Mod & Runtime Manager**: Tab khusus untuk mengimpor, mengaktifkan/menonaktifkan, atau menghapus mod `.jar` langsung ke folder `/minecraft/mods/` serta fitur import arsip runtime manual (`.tar.xz`).
* **🔄 Persistent Signing & Seamless Update**: Menggunakan kunci tanda tangan yang konsisten (`aether-signing.jks`) sehingga kamu bisa langsung menginstal pembaruan APK menimpa versi sebelumnya tanpa kehilangan data game atau konfigurasi yang sudah diatur.

---

## 📱 Quick Navigation & UI Guide

1. **Play Tab**: Pusat peluncuran utama dengan konsol log dinamis (*System, Runtime & Modloader Console*), indikator status versi `READY`, serta tombol aksi instan untuk mengunduh atau memainkan game.
2. **Versions Tab**: Menampilkan daftar rilis Minecraft resmi dari Mojang Piston serta profil mod lokal (*Fabric*, *OptiFine*) dengan fitur pencarian instan dan filter snapshot.
3. **Mods & Fabric Tab**: Auto-installer Fabric terintegrasi dan manajemen file mod `.jar` dengan tombol import berkas langsung dari penyimpanan HP.
4. **Settings & JRE Tab**: Pengaturan alokasi RAM (1024MB - 8192MB), pilihan *Renderer Backend* (`LTW`, `GL4ES`, `Zink`, `ANGLE`), kustomisasi tema, dan manajemen *Java Runtime* ARM64.

---

## 🛠️ Build & Development

Proyek ini dikonfigurasi menggunakan Gradle 8.9 dan Android SDK 35. Kamu dapat melakukan build otomatis menggunakan GitHub Actions yang sudah disertakan di dalam repositori:

```bash
# Clone atau ekstrak repositori proyek
cd AetherLauncher

# Build Debug APK secara lokal (jika environment Android SDK & JDK 17 terpasang)
./gradlew assembleDebug
```

---

## 📄 License

Distribusi di bawah lisensi MIT. Bebas digunakan, dimodifikasi, dan dikembangkan untuk komunitas Minecraft Android.
