# 🚀 Aether Launcher (v0.6.0)

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="120" alt="Aether Launcher Logo">
</p>

<p align="center">
  <b>Dynamic Minecraft Launcher for Android (ARM64)</b><br>
  <i>Built with Jetpack Compose, Material 3, and Native JRE ARM64 Execution</i>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-v0.6.0-F43F5E?style=for-the-badge&logo=android" alt="Version">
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
* **📦 Modrinth Mod Browser**: Tab *Mods* mencari dan mengunduh mod Fabric langsung dari Modrinth sesuai versi Minecraft instance aktif, lengkap dengan dependency wajib (mis. Fabric API). Import `.jar` manual dan toggle enable/disable tetap tersedia.
* **🧩 Instance Vanilla / Fabric**: Di tab *Instances*, klik versi Minecraft lalu pilih **Vanilla** atau **Fabric** (loader version dipilih di dialog yang sama). Fabric otomatis mengunduh base Minecraft kalau belum ada.
* **☕ JRE 25 & Auto Java**: Pilihan Java *Auto / JRE 8 / 17 / 21 / 25*. Mode Auto membaca `javaVersion` dari JSON versi Mojang; Minecraft 26.x ke atas otomatis memakai JRE 25. JRE 25 (OpenJDK 25.0.5.1 Android, build Mojo/Pojav) sudah dibundel di APK dan terpasang otomatis tanpa download; Import mengerti paket split `universal` + `bin-<arch>`.
* **👤 Account Manager**: Akun Offline, Microsoft (device code flow, butuh Azure Client ID sendiri), dan Ely.by (skin & cape). Skin head tampil di sidebar.
* **📈 Playtime Chart**: Bar chart playtime Senin-Minggu di Home, dicatat per instance, berdampingan dengan log output.
* **📦 Modpack `.aetherpack`**: Export/import modpack (mod list, config, versi Minecraft, loader) lewat file atau kode share 6 digit (butuh server share, lihat `tools/share-backend/`).
* **🌐 Server Status**: Menu *Servers* dengan Server List Ping (online/offline, player, MOTD, ping, versi).
* **🎛️ Floating Menu In-Game**: Tombol melayang yang bisa di-drag (posisi tersimpan) untuk resolusi, layout kontrol, RAM usage, dan keluar game.
* **🧩 Layout Kontrol `.json`**: Layout per instance, preset Default / Pemula / Pro, import & export file `.json`.
* **🩺 Laporan Crash**: Kalau game mati tiba-tiba, launcher membaca alasan kematian proses dari Android (termasuk tombstone native), `hs_err` JVM, dan ekor log boot, lalu menampilkan diagnosis yang bisa disalin. Lihat lagi di Settings > About.
* **🖱️ Dynamic Cursor**: Cursor virtual mengikuti Minecraft (panah, tangan, I-beam) untuk Minecraft yang memanggil `glfwSetCursor` (1.21.9+).
* **🔄 Persistent Signing & Seamless Update**: Memakai satu kunci tanda tangan yang konsisten (keystore tidak ada di repo, dibuat CI dari secret `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) sehingga kamu bisa langsung menginstal pembaruan APK menimpa versi sebelumnya tanpa kehilangan data game atau konfigurasi yang sudah diatur.

---

## 📱 Quick Navigation & UI Guide

1. **Play Tab**: Pusat peluncuran utama dengan konsol log dinamis (*System, Runtime & Modloader Console*), indikator status versi `READY`, serta tombol aksi instan untuk mengunduh atau memainkan game.
2. **Instances Tab**: Menampilkan daftar rilis Minecraft resmi dari Mojang Piston serta profil mod lokal (*Fabric*, *OptiFine*) dengan fitur pencarian instan dan filter snapshot.
3. **Mods Tab**: *Browse* mod dari Modrinth (search, sort, install satu ketuk) dan *Installed* untuk mengatur file mod di folder `/minecraft/mods/`.
4. **Settings Tab**: Layout kategori ala Modrinth App: *Appearance*, *Java & Memory*, *Graphics*, *Controls*, dan *About*.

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
