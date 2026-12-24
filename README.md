<div align="center">

# CabinUI

**Material Design 3 Pastel · Open Canvas · Zero-Overlap Android Head Unit Launcher**

Native Kotlin launcher engineered for **Avante AC8257** (`1280×800`) automotive head units in a **Nissan March (K13)** (RHD & LHD), featuring zero-slip rolling physics, adaptive Open-Meteo weather, 2-tier BitChord synced lyrics, and direct HCN hardware amplifier control.

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android API](https://img.shields.io/badge/API-26%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-29-0F9D58?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/about/versions/10)
[![Hardware](https://img.shields.io/badge/AC8257-1280%C3%97800%20Landscape-2B6CB0?style=for-the-badge)](#-ac8257-hardware-compatibility--quirks)
[![License: MIT](https://img.shields.io/badge/License-MIT-F4A261?style=for-the-badge)](#-contributing--license)

[Demo & Screenshots](#-demo--ui-showcase) · [Features](#-design-pillars--features) · [AC8257 Quirks](#-ac8257-hardware-compatibility--quirks) · [Tech Stack](#-tech-stack--architecture) · [Build & Test](#-getting-started) · [Wi-Fi ADB Deploy](#-deploying-to-ac8257-via-wi-fi-adb)

</div>

---

## Demo & UI Showcase

Designed specifically for the **1280×800** (`160 dpi` / `mdpi`) landscape canvas with an uncrowded Material Design 3 pastel aesthetic and zero-overlap geometry.

<p align="center">
  <img src="docs/screenshots/cabinui-demo.gif" alt="CabinUI Animated Demo" width="100%" />
</p>

| Home — Light Mode (`Sage Mint` · Clear · `42 km/h`) | Home — Dark Mode (`Rain` · Auto Headlights · `54 km/h`) |
| :---: | :---: |
| ![Home Light Mode](docs/screenshots/home-light.png) | ![Home Dark Mode](docs/screenshots/home-dark.png) |

| Fullscreen Lyrics (`BitChord` · 2-Tier Sync) | 5-Tab Persistent Settings | All Apps Drawer (`Pin / Unpin`) |
| :---: | :---: | :---: |
| ![Fullscreen Lyrics](docs/screenshots/lyrics-fullscreen.png) | ![Settings Overlay](docs/screenshots/settings.png) | ![All Apps Drawer](docs/screenshots/all-apps.png) |

---

## Design Pillars & Features

- **Zero-Overlap 3-Row Grid (`1280×800` Open Canvas)**
  - **Row 1 (`48dp`):** Top status bar with GPS lock state, Bluetooth audio indicator, Wi-Fi/offline status, compact weather pill, `Light` / `Dark` / `Auto` theme toggle, clock, and Settings trigger.
  - **Row 2 (`668dp`):** Main workspace split cleanly into the left cockpit column (`548dp`), right media & lyrics stage, and a `60dp` **Volume Rail** that repositions automatically between **RHD** and **LHD** layouts.
  - **Row 3 (`84dp`):** Floating 5-item bottom pill dock (**Home**, **Maps**, **Lyrics**, **Camera**, **Apps**) with long-press navigation app switching (`Google Maps`, `Maps Lite`, `Waze`).
  - Uses lightweight `RadialGradient` ambient washes (`AmbientWashController`) instead of expensive `RenderEffect` or `BlurMaskFilter` passes for smooth 60 Hz rendering on PowerVR GE8300.

- **4 Material Design 3 Pastel Palettes (`Light` / `Dark` / `Auto`)**
  - Switch live between **Sage Mint** (default), **Earth Terracotta**, **Sky Breeze**, and **Rose Quartz** via `PaletteThemeManager` with zero pure `#FFFFFF` or `#000000` surfaces.
  - **Auto** theme follows a deterministic time schedule (`18:00–04:59` dark) since AC8257 exposes no physical ambient light sensor.

- **Hero Clock, Jakarta Ganjil/Genap & Dynamic Greeting**
  - Large `tabular-nums` (`Plus Jakarta Sans`) WIB clock, Indonesian date display, and automatic **Ganjil/Genap** odd/even plate badge with weekend exemptions and tap-to-inspect `GanjilGenapDialog`.
  - Dynamic time-of-day greeting block directly beneath the clock with customizable nickname and tone (**Warm**, **Compact**, **Formal**).

- **Clean `0–160 km/h` Speedometer & Adaptive Weather**
  - Pure Canvas `60 FPS` `SpeedometerView` (`240°` sweep) free of `Alt` or `Trip` cockpit clutter, driven by native `LocationManager.GPS_PROVIDER` (no Google Play Services dependency) with a low-pass filter (`alpha = 0.45f`) and `< 2.5 km/h` stationary deadband.
  - Adaptive weather powered by **Open-Meteo API** (`Cerah Berawan`, `Berawan Teduh`, `Hujan Ringan`), **Wet Road** badge during rain, `+1h / +3h / +5h` forecasts, GPS reverse geocoding, and offline Room persistence (`weather_cache`).

- **Nissan March (K13) Zero-Slip Physics & 30fps Auto-Pausing Weather FX**
  - `MarchShowcaseView` renders a right-facing Nissan March (K13) studio showcase with clockwise wheel rotation (`+wheelDeg`) synchronized to right-to-left road translation (zero `stroke-dashoffset` artifacts) and stationary brake discs/calipers.
  - Live customization for silver wheel models (**TE37 Silver**, **Enkei RPF1 Silver**, **Work RS II Silver**), caliper colors (**Brembo Red**, **Stealth Silver**, **Pastel Mint**), headlight/DRL mode (**Auto Malam**, **On**, **Off**), and license plate privacy masking (`B •••• •••`).
  - Lightweight **30fps-capped** weather FX (sun halo, flat clouds, rain streaks & splashes) rendered behind the vehicle with automatic pause on overlays and `onPause()`.

- **BitChord Integration & 2-Tier Synced Lyrics**
  - `MediaNotificationListener` (`NotificationListenerService`) and `BitChordMediaController` connect to **BitChord** (`com.music.bitchord`) or any active Android `MediaSession`, extracting album art pastel accents via AndroidX `Palette`, playback scrubber, and `Prev / Play-Pause / Next` controls.
  - **2-tier lyrics engine** (`LyricsRepository`): **Tier 1** (`MediaSession` / local broadcast inline lyrics) → **Tier 2** (offline Room `.lrc` cache keyed by `sha1(artist|title)` → **LRCLIB API**), complete with a `100ms` interpolation ticker, tap-to-seek, inline Home lyrics, and **Fullscreen Lyrics** (`LyricsOverlayController`) with live source toggling.

- **RHD / LHD HCN Amplifier Volume Rail**
  - Ergonomic vertical volume rail (`VolumeRailView`) that automatically swaps between right (`RHD`) and left (`LHD`) edges and controls the AC8257 hardware amplifier directly via `Settings.System "hcnhw/audio_amp_percentage"` (`0–100`) with `ContentObserver` sync, drag coalescing, and one-tap Mute/Restore.

- **5-Tab Persistent Settings & All Apps Drawer (`Pin / Unpin`)**
  - `SettingsOverlayController` organizes **Theme & Palette**, **Greeting & Name**, **Vehicle & Plate**, **Ergonomics & Display**, and **AC8257 System** (lyric source, 30fps weather FX toggle, permission shortcuts, and factory reset) inside the `668dp` workspace without covering the top bar or dock.
  - `AllAppsOverlayController` lists all installed launcher apps with real-time search filtering and **Pin / Unpin** sync backed by Room (`pinned_apps`) to populate the Home shortcuts strip.

---

## AC8257 Hardware Compatibility & Quirks

Targeted and verified against **Avante AC8257** (`CVD1900-6-DJ-EN` · MediaTek AC8257 Quad-core Cortex-A53 · PowerVR Rogue GE8300 · Android 9 Pie API 28 · `1280×800` @ `160 dpi`). See [`headunit-specs.txt`](headunit-specs.txt) for the complete hardware/software inspection dump.

| Subsystem / Package | AC8257 Firmware Behavior | CabinUI Handling |
| :--- | :--- | :--- |
| **Amplifier Volume** | `AudioService` blocks `AudioManager.setStreamVolume(STREAM_MUSIC)` from third-party launchers (`not allow adjust stream volume`), and NWD `mcu_system_volume` does not exist. | Reads & writes `Settings.System "hcnhw/audio_amp_percentage"` (`0–100`, forwarded by `mcud` to `ExtAudioMuxer`) via `WRITE_SETTINGS` + `ContentObserver`. |
| **Display Brightness** | Controlled via `Settings.System.SCREEN_BRIGHTNESS` (`0–255`) with HCN day/night presets (`day_screen_brightness` / `night_screen_brightness`). | `BrightnessHelper` manages manual mode & `screen_brightness` writes gated on `WRITE_SETTINGS`. |
| **Ambient Light Sensor** | Sensor features are declared in framework manifests, but `dumpsys sensorservice` reports `"No Sensors on the device"`. | **Auto** theme mode uses a reliable time-based schedule (`18:00–04:59` dark) rather than polling non-existent HAL sensors. |
| **Android 9 `Icon.BITMAP` Crash** | Stock Android 9 SystemUI on this firmware crashes (`getResPackage on Icon typ=BITMAP`) when notifications supply `BITMAP` icons. | CabinUI avoids posting `Icon.TYPE_BITMAP` notifications; all app/notification icons use resource/vector drawables. |
| **Installed Media App** | Primary music player on the head unit is **BitChord**. | `BitChordMediaController` and `AppsRepository` target `com.music.bitchord` (activity `com.music.bitchord.LauncherDefault`) alongside active `MediaSession` fallback. |
| **Rear / AV Camera** | Hardware AVM/backcar app is HCN Video-In. | Dock **Camera** launches `com.auto.hcamera/.VideoInActivity` with fallback to `com.autochips.camera`. |
| **Navigation Apps** | Stock navigation uses Google Maps (11.57.4801) or Maps Lite; Waze optional. | Dock **Maps** launches `com.google.android.apps.maps` (fallback `com.google.android.apps.mapslite` or `geo:0,0?q=`); long-press opens `NavChooserDialog` for Google Maps / Waze (`com.waze`). |
| **Home Launcher Registration** | NWD property `persist.nwd.launcher.default` is unsupported on HCN firmware. | Standard `CATEGORY_HOME` + `DEFAULT` manifest intent filter, activated via `cmd package set-home-activity`. |

---

## Tech Stack & Architecture

| Layer / Component | Choice / Version |
| :--- | :--- |
| **Project / App ID** | `rootProject.name = "CabinUI"` · `applicationId = "com.cabinui.launcher"` · `namespace = "com.avante.launcher"` |
| **Language & Build** | Kotlin `1.9.24` (`jvmTarget = 17`) · Android Gradle Plugin `8.4.2` · Gradle `8.7` |
| **SDK & ABI Targets** | `minSdk = 26` · `targetSdk = 29` · `compileSdk = 34` · ABIs `armeabi-v7a`, `arm64-v8a` |
| **UI & Architecture** | XML Views + ViewBinding · Material Components `1.12.0` · MVVM (`StateFlow`, Coroutines `1.8.1`) · `Plus Jakarta Sans` |
| **Local Persistence** | Room `2.6.1` (`lyrics_cache`, `pinned_apps`, `weather_cache`) + `SharedPreferences` (`LauncherPrefs`) |
| **Networking** | Retrofit `2.11.0` · OkHttp `4.12.0` · `kotlinx-serialization-json:1.6.3` (Open-Meteo & LRCLIB) |
| **Media & Colors** | Coil `2.6.0` · AndroidX Palette `1.0.0` · `MediaSessionManager` + `NotificationListenerService` |
| **Unit Testing** | JUnit `4.13.2` (30+ unit tests covering speed math, LRC parsing, Ganjil/Genap, greetings, weather mapping, models & volume helper) |

### Repository Structure

```text
.
├── build.gradle.kts                                # Root plugin versions (AGP 8.4.2, Kotlin 1.9.24, KSP, Serialization)
├── settings.gradle.kts                             # rootProject.name = "CabinUI", include(":app")
├── headunit-specs.txt                              # Complete AC8257 hardware & firmware inspection report
├── docs/screenshots/                               # Animated demo GIF & 1280x800 preview screenshots
└── app/
    ├── build.gradle.kts                            # applicationId "com.cabinui.launcher", SDK targets, ABIs, dependencies
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml                 # HOME launcher intent, permissions, MediaNotificationListener
        │   ├── java/com/avante/launcher/
        │   │   ├── MainActivity.kt                 # 3-row 1280x800 host, immersive mode, SWC keycodes, state binding
        │   │   ├── data/
        │   │   │   ├── LauncherContainer.kt        # Manual DI container wiring repositories & helpers
        │   │   │   ├── apps/                       # AppsRepository (PackageManager, Maps/Waze & rear camera intents)
        │   │   │   ├── db/                         # AppDatabase, LauncherPrefs, LyricsCache, PinnedAppCache, WeatherCache
        │   │   │   ├── location/                   # GpsSpeedRepository (LocationManager, LPF, deadband)
        │   │   │   ├── lyrics/                     # LrcParser, LrclibApi, LyricsRepository (2-tier + 100ms ticker)
        │   │   │   ├── media/                      # MediaNotificationListener, BitChordMediaController
        │   │   │   ├── model/                      # App, Media, Speed, System, Vehicle & Weather models
        │   │   │   └── weather/                    # OpenMeteoApi, WeatherRepository
        │   │   ├── ui/
        │   │   │   ├── MainViewModel.kt            # Unified StateFlow UI coordinator
        │   │   │   ├── apps/                       # AllAppsOverlayController, AllAppsAdapter, GanjilGenapDialog, NavChooserDialog
        │   │   │   ├── dock/                       # FloatingDockController (5-item Row 3 dock)
        │   │   │   ├── home/                       # SpeedometerView, MarchShowcaseView, VolumeRailView, AmbientWashController, HomeShortcutsAdapter
        │   │   │   ├── lyrics/                     # LyricsOverlayController, LyricsAdapter, CenterSmoothScroller
        │   │   │   ├── settings/                   # SettingsOverlayController (5 persistent tabs)
        │   │   │   └── theme/                      # PaletteThemeManager (4 M3 pastel palettes Light/Dark)
        │   │   └── util/                           # AudioVolumeHelper, BrightnessHelper, GanjilGenapHelper, GreetingHelper, SystemStatusHelper
        │   └── res/                                # XML layouts, vector drawables, Plus Jakarta Sans font, day/night color tokens
        └── test/java/com/avante/launcher/          # JUnit 4 unit test suite (30+ tests)
```

---

## Getting Started

### 1. Prerequisites

- **JDK 17**
- **Android SDK** (`compileSdk 34`, Android SDK Build-Tools)
- Create `local.properties` in the project root (if not generated by Android Studio):

```properties
sdk.dir=/Users/your-user/Library/Android/sdk
```

### 2. Release Signing (`keystore.properties`)

`app/build.gradle.kts` reads signing credentials from `keystore.properties` (gitignored). To build a signed release APK (`minifyEnabled = true`, `shrinkResources = true`), create `keystore.properties` in the repository root:

```properties
storeFile=cabinui-release.jks
storePassword=your-keystore-password
keyAlias=cabinui
keyPassword=your-key-password
```

> Without `keystore.properties`, debug builds still work out of the box and release builds fall back to unsigned artifacts.

### 3. Build & Run Unit Tests

Run the JUnit test suite and build the release APK from the repository root:

```bash
./gradlew testDebugUnitTest assembleRelease
```

Artifacts are generated at:

```text
app/build/outputs/apk/release/app-release.apk
```

For a quick debug APK:

```bash
./gradlew testDebugUnitTest assembleDebug
```

---

## Deploying to AC8257 via Wi-Fi ADB

AC8257 units typically do not enumerate over USB-A/C to macOS hosts, and streaming `adb install` frequently times out over Wi-Fi. Push the APK to `/data/local/tmp` and install locally via `pm install -r`:

> **Component Note:** `applicationId` is `com.cabinui.launcher` while `namespace` is `com.avante.launcher`, so Android component names use `com.cabinui.launcher/com.avante.launcher.<ClassName>`.

```bash
# 1. Connect over Wi-Fi ADB (replace with your head unit's LAN IP)
adb connect 192.168.1.100:5555

# 2. Push & install the release (or debug) APK
adb push app/build/outputs/apk/release/app-release.apk /data/local/tmp/cabinui.apk
adb shell pm install -r /data/local/tmp/cabinui.apk

# 3. Grant WRITE_SETTINGS (required for HCN amplifier volume & screen brightness)
adb shell appops set com.cabinui.launcher WRITE_SETTINGS allow

# 4. Enable NotificationListenerService (for BitChord MediaSession & inline lyrics)
adb shell cmd notification allow_listener com.cabinui.launcher/com.avante.launcher.data.media.MediaNotificationListener

# 5. Grant fine location permission (for GPS speedometer & adaptive weather)
adb shell pm grant com.cabinui.launcher android.permission.ACCESS_FINE_LOCATION

# 6. Set CabinUI as the default HOME launcher and launch it
adb shell cmd package set-home-activity com.cabinui.launcher/com.avante.launcher.MainActivity
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

---

## Contributing & License

Contributions, bug reports, and hardware compatibility notes for other AC8257 / MediaTek automotive head units are welcome:

1. Fork the repository and create a feature branch (`git checkout -b feat/my-improvement`).
2. Keep UI additions compliant with the **Zero-Overlap 3-Row `1280×800` Open Canvas** rules and avoid `RenderEffect` / `BlurMaskFilter` or `Icon.TYPE_BITMAP` notifications.
3. Run `./gradlew testDebugUnitTest` before opening a Pull Request.

Distributed under the **MIT License**.
