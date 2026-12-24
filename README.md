# CabinUI — AC8257 Open Canvas Head Unit Launcher

**CabinUI** adalah launcher Android native (**Material Design 3 Pastel · Open Canvas · Zero-Overlap**) yang dirancang khusus untuk head unit **Avante AC8257** berlayar **1280×800 landscape** pada kendaraan **Nissan March (K13)** setir kanan/kiri di Indonesia.

---

## Ringkasan & Target Perangkat Keras

| Spesifikasi | Detail |
| :--- | :--- |
| **Application ID / Package** | `com.avante.launcher` (`MainActivity` dengan `CATEGORY_HOME`) |
| **Target Head Unit** | Avante AC8257 — MediaTek Automotive SoC **AC8257** (`CVD1900-6-DJ-EN`) |
| **CPU / GPU** | Quad-core ARM Cortex-A53 64-bit / PowerVR Rogue GE8300 |
| **Layar** | **1280 × 800 px** (16:10 landscape, `160 dpi` / `mdpi`, 60 Hz; status bar `60 px`, area konten `1280×740`) |
| **Sistem Operasi** | Android 9 Pie (API 28), kompatibel Android 8.0+ (`minSdk = 26`, `targetSdk = 29`) |
| **Target Kendaraan** | **Nissan March (K13)** — Setir Kanan (`RHD`, default) & dukungan Setir Kiri (`LHD`) |

---

## Preview UI (Prototype 1280×800)

> Seluruh tangkapan layar dan demo animasi di bawah dirender langsung dari [`prototipe_baru.html`](prototipe_baru.html) pada resolusi native **1280×800** (mode privasi plat nomor `B •••• •••` aktif).

![CabinUI Animated Demo](docs/screenshots/cabinui-demo.gif)

| Beranda — Light Mode (`Sage Mint` • Cerah • `42 km/h`) | Beranda — Dark Mode (`Hujan` • Lampu Otomatis • `54 km/h`) |
| :---: | :---: |
| ![Beranda Light Mode](docs/screenshots/home-light.png) | ![Beranda Dark Mode](docs/screenshots/home-dark.png) |

| Fullscreen Lyrics (`BitChord` • 2-Tier Sync) | Setelan Launcher (5 Tab Persisten) | All Apps Drawer (Pin / Unpin Pintasan) |
| :---: | :---: | :---: |
| ![Fullscreen Lyrics](docs/screenshots/lyrics-fullscreen.png) | ![Setelan Launcher](docs/screenshots/settings.png) | ![All Apps Drawer](docs/screenshots/all-apps.png) |

---

## Fitur Utama

- **Grid 3-Row Zero-Overlap Open Canvas (M3 Pastel):**
  - **Row 1 (`48dp`):** Top Status Bar (indikator GPS, Bluetooth, Wi-Fi/jaringan, pill cuaca ringkas, toggle tema `Light`/`Dark`/`Auto`, jam, dan tombol Setelan).
  - **Row 2 (`668dp`):** Workspace utama berisi kolom cockpit kiri (`548dp`), kolom media & lirik (`1fr`), serta **Volume Rail** (`60dp`) yang otomatis berpindah sisi saat mode `RHD`/`LHD`.
  - **Row 3 (`84dp`):** Floating 5-item Bottom Pill Dock (**Beranda**, **Peta**, **Lirik**, **Kamera**, **Apps**).
  - Desain kanvas terbuka tanpa klaster kartu/border tebal dan tanpa `RenderEffect` blur; *ambient wash* memakai `RadialGradient` ringan.
- **4 Palet Pastel & Mode Tema (`Light` / `Dark` / `Auto`):**
  - Pilihan palet: **Sage Mint** (default), **Earth Terracotta**, **Sky Breeze**, dan **Rose Quartz** (`PaletteThemeManager`).
  - Mode **Auto** memakai jadwal waktu (`18:00–04:59` gelap).
- **Hero Clock, Ganjil/Genap & Greeting Dinamis:**
  - Jam besar `tabular-nums` (`WIB`), tanggal bahasa Indonesia, dan pill status **Ganjil/Genap** berdasarkan digit terakhir plat nomor (mode privasi `B •••• •••`) dengan pengecualian akhir pekan serta dialog detail (`GanjilGenapDialog`).
  - Blok sapaan dinamis tepat di bawah jam & tanggal (`Selamat pagi/siang/sore/malam` + nama panggilan dan gaya sapaan yang dapat diatur).
- **Speedometer Radial `0–160 km/h` & Cuaca Adaptif:**
  - `SpeedometerView` berbasis Canvas `60 FPS` yang bersih (tanpa tampilan `Alt` maupun `Trip` di cockpit), ditenagai `LocationManager.GPS_PROVIDER` dengan *low-pass filter* (`alpha = 0.45f`) dan *deadband* `< 2.5 km/h → 0 km/h`.
  - Cuaca adaptif dari **Open-Meteo API** (`Cerah Berawan`, `Berawan Teduh`, `Hujan Ringan`), badge **Jalan Basah** saat hujan, prakiraan `+1j`, `+3j`, `+5j`, reverse geocoding lokasi GPS, dan cache Room offline (`weather_cache`).
- **Nissan March (K13) Zero-Slip Rolling Physics & Animasi Cuaca 30fps:**
  - `MarchShowcaseView` merender siluet Nissan March menghadap kanan dengan rotasi roda searah jarum jam (`+wheelDeg`), translasi garis jalan kanan → kiri (tanpa `stroke-dashoffset`), serta cakram & kaliper rem yang tetap diam.
  - Kustomisasi langsung velg silver (**TE37 Silver**, **Enkei RPF1 Silver**, **Work RS II Silver**), warna kaliper (**Brembo Red**, **Stealth Silver**, **Pastel Mint**), mode lampu (**Auto Malam**, **Hidup**, **Mati**), dan privasi plat nomor.
  - Efek cuaca ringan **30fps-capped** (*sun halo*, awan datar, garis hujan & *splash*) di belakang mobil dengan **auto-pause** otomatis saat overlay terbuka atau `onPause()`.
- **Integrasi BitChord & Lirik Sinkron 2-Tier:**
  - `MediaNotificationListener` (`NotificationListenerService`) + `BitChordMediaController` membaca sesi **BitChord** (`com.music.bitchord`) maupun media session aktif, menampilkan cover album + aksen pastel via `Palette`, scrubber, dan kontrol `Prev / Play-Pause / Next`.
  - Resolusi lirik **2-tier**: **MediaSession / Broadcast** → **Cache Room `.lrc` lokal (`sha1(artist|title)`)** → **LRCLIB API**, lengkap dengan interpolasi `100ms`, *tap-to-seek*, tampilan inline di Home, serta overlay **Fullscreen Lyrics** (`LyricsOverlayController`) dengan toggle sumber lirik.
- **Volume Rail RHD/LHD (`hcnhw/audio_amp_percentage`):**
  - Kontrol volume vertikal di tepi kanan (`RHD`) atau kiri (`LHD`) yang membaca & menulis amplifier asli head unit AC8257 melalui `Settings.System "hcnhw/audio_amp_percentage"` (`0–100`) dengan `ContentObserver` dan tombol Mute.
- **All Apps Drawer & Pin/Unpin Pintasan:**
  - `AllAppsOverlayController` menampilkan daftar aplikasi terpasang via `PackageManager`, filter pencarian *real-time*, serta tombol **Pin/Unpin** yang langsung menyinkronkan baris **Pintasan Aplikasi** di Beranda melalui Room (`PinnedAppDao`).
- **Setelan Launcher 5-Tab Persisten:**
  - `SettingsOverlayController` menyediakan 5 tab: **Tema & Palet**, **Sapaan**, **Kendaraan & Plat**, **Ergonomi & Lirik**, dan **Sistem AC8257** (sumber lirik, animasi cuaca 30fps, status & pintasan izin sistem, serta reset ke default).
- **Navigasi Google Maps / Waze & Kamera Belakang:**
  - Tap **Peta** meluncurkan **Google Maps** (`com.google.android.apps.maps`, fallback ke `com.google.android.apps.mapslite` atau intent `geo:0,0?q=`); *long-press* **Peta** membuka `NavChooserDialog` untuk memilih aplikasi navigasi default (Google Maps, Maps Lite, atau **Waze** `com.waze`).
  - Tap **Kamera** meluncurkan kamera belakang/AV head unit (`com.auto.hcamera/.VideoInActivity`, fallback `com.autochips.camera`).

---

## Tech Stack & Konfigurasi SDK

| Komponen | Versi / Konfigurasi |
| :--- | :--- |
| **Bahasa** | Kotlin `1.9.24` (`jvmTarget = 17`) |
| **Android Gradle Plugin (AGP)** | `8.4.2` |
| **Gradle Wrapper** | `8.7` |
| **KSP & Serialization Plugin** | `com.google.devtools.ksp:1.9.24-1.0.20`, `org.jetbrains.kotlin.plugin.serialization:1.9.24` |
| **SDK Targets** | `minSdk = 26`, `targetSdk = 29`, `compileSdk = 34` |
| **ABI Filters** | `armeabi-v7a`, `arm64-v8a` |
| **UI & Arsitektur** | XML Views + ViewBinding, Material Components `1.12.0`, MVVM (`StateFlow`, Coroutines `1.8.1`), tipografi `Plus Jakarta Sans` (`tnum`) |
| **Database Lokal** | Room `2.6.1` (`lyrics_cache`, `pinned_apps`, `weather_cache`) + `SharedPreferences` (`LauncherPrefs`) |
| **Networking** | Retrofit `2.11.0`, `retrofit2-kotlinx-serialization-converter:1.0.0`, `kotlinx-serialization-json:1.6.3`, OkHttp `4.12.0` |
| **Gambar & Warna** | Coil `2.6.0`, AndroidX Palette `1.0.0` |
| **Unit Testing** | JUnit `4.13.2` |

---

## Struktur Proyek

```text
.
├── PRD.md                                  # Dokumen PRD awal & desain Open Canvas M3 Pastel
├── Tech stack.md                           # Spesifikasi tech stack Kotlin + XML Views
├── update prd.md                           # Spesifikasi final (3-row grid, zero-slip physics, 5-tab settings)
├── headunit-specs.txt                      # Hasil inspeksi lengkap hardware & software AC8257
├── prototipe_baru.html                     # Prototipe interaktif terbaru (1280x800)
├── AC8257 Head Unit Launcher Prototype.html# Prototipe HTML awal
├── hu/                                     # Dump mentah getprop/dumpsys/pm dari unit AC8257
├── build.gradle.kts                        # Konfigurasi plugin root (AGP 8.4.2, Kotlin 1.9.24, KSP)
├── settings.gradle.kts                     # Root project CabinUI (:app)
├── gradle/wrapper/                         # Gradle 8.7 wrapper
└── app/
    ├── build.gradle.kts                    # Konfigurasi modul :app, SDK, ABI, dan dependensi
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml         # HOME intent filter, izin lokasi/WRITE_SETTINGS/QUERY_ALL_PACKAGES, NotificationListener
        │   ├── java/com/avante/launcher/
        │   │   ├── MainActivity.kt         # Host 3-row 1280x800, immersive mode, SWC keycodes, binding state
        │   │   ├── data/
        │   │   │   ├── LauncherContainer.kt
        │   │   │   ├── apps/               # AppsRepository (PackageManager, Maps/Waze & Camera intents)
        │   │   │   ├── db/                 # AppDatabase, LauncherPrefs, LyricsCache, PinnedAppCache, WeatherCache
        │   │   │   ├── location/           # GpsSpeedRepository (LocationManager, LPF, deadband)
        │   │   │   ├── lyrics/             # LrcParser, LrclibApi, LyricsRepository (2-tier + 100ms ticker)
        │   │   │   ├── media/              # MediaNotificationListener, BitChordMediaController
        │   │   │   ├── model/              # AppModels, MediaModels, SpeedModels, SystemModels, VehicleModels, WeatherModels
        │   │   │   └── weather/            # OpenMeteoApi, WeatherRepository
        │   │   ├── ui/
        │   │   │   ├── MainViewModel.kt
        │   │   │   ├── apps/               # AllAppsOverlayController, AllAppsAdapter, GanjilGenapDialog, NavChooserDialog
        │   │   │   ├── dock/               # FloatingDockController
        │   │   │   ├── home/               # SpeedometerView, MarchShowcaseView, VolumeRailView, AmbientWashController, HomeShortcutsAdapter
        │   │   │   ├── lyrics/             # LyricsOverlayController, LyricsAdapter, CenterSmoothScroller
        │   │   │   ├── settings/           # SettingsOverlayController (5 tab)
        │   │   │   └── theme/              # PaletteThemeManager (4 palet Light/Dark)
        │   │   └── util/                   # AudioVolumeHelper, BrightnessHelper, GanjilGenapHelper, GreetingHelper, SystemStatusHelper
        │   └── res/                        # Layout XML, drawable vektor, font Plus Jakarta Sans, colors (day/night)
        └── test/java/com/avante/launcher/  # Unit test: SpeedMathTest, LrcParserTest, ThemeAndVehicleModelTest, WeatherMappingTest, GanjilGenapHelperTest, GreetingHelperTest
```

---

## Build & Unit Test

Jalankan unit test dan build debug APK dari root proyek:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Output APK debug akan dihasilkan di:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Deployment & Izin via Wi-Fi ADB (AC8257)

Unit AC8257 tidak selalu melakukan enumerasi USB ke host Mac, dan `adb install` streaming sering mengalami timeout. Gunakan **Wi-Fi ADB** (`adb push` + `pm install -r`):

```bash
# 1. Sambungkan ke head unit melalui Wi-Fi ADB (sesuaikan IP unit)
adb connect 192.168.1.100:5555

# 2. Push & install APK
adb push app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/cabinui.apk
adb shell pm install -r /data/local/tmp/cabinui.apk

# 3. Berikan izin WRITE_SETTINGS (untuk volume amplifier & kecerahan layar)
adb shell appops set com.avante.launcher WRITE_SETTINGS allow

# 4. Aktifkan NotificationListenerService (untuk membaca MediaSession BitChord)
adb shell cmd notification allow_listener com.avante.launcher/com.avante.launcher.data.media.MediaNotificationListener

# 5. Berikan izin lokasi presisi (untuk GPS speedometer & cuaca)
adb shell pm grant com.avante.launcher android.permission.ACCESS_FINE_LOCATION

# 6. Tetapkan sebagai Home Launcher default & jalankan
adb shell cmd package set-home-activity com.avante.launcher/com.avante.launcher.MainActivity
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

---

## Catatan Khusus Perangkat Keras AC8257

1. **Kontrol Volume Amplifier (`hcnhw/audio_amp_percentage`):**
   Firmware HCN menolak perubahan `AudioManager.setStreamVolume(STREAM_MUSIC)` dari aplikasi launcher (`AudioService: not allow adjust stream volume`). Slider volume di aplikasi ini langsung membaca dan menulis `Settings.System "hcnhw/audio_amp_percentage"` (`0..100`) yang diteruskan oleh `mcud` ke amplifier hardware, sehingga memerlukan izin `WRITE_SETTINGS`.
2. **Tidak Ada Sensor Fisik di HAL:**
   Meskipun beberapa fitur sensor terdeklarasi di sistem, `dumpsys sensorservice` melaporkan `"No Sensors on the device"`. Karena tidak ada sensor cahaya (*ambient light sensor*) aktif, mode tema **Auto** menggunakan jadwal berbasis waktu (`18:00–04:59` untuk Dark Mode).
3. **Bug SystemUI Android 9 pada Notifikasi `Icon.BITMAP`:**
   Pada firmware Android 9 unit ini, memposting notifikasi yang membawa `Icon` bertipe `BITMAP` dapat memicu crash `com.android.systemui` (`getResPackage on Icon typ=BITMAP`). Jika menambahkan notifikasi di masa depan, selalu gunakan ikon berbasis **Resource** (`Icon.createWithResource` / drawable ID), bukan bitmap.
4. **Properti Sistem Spesifik Firmware:**
   Gunakan mekanisme Android standar (`cmd package set-home-activity`) dan `hcnhw/audio_amp_percentage`. Properti khas head unit NWD seperti `persist.nwd.launcher.default` atau `mcu_system_volume` tidak tersedia di firmware HCN AC8257 ini.
