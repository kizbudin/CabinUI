<div align="center">

# CabinUI

**Material Design 3 Pastel · Open Canvas · Zero-Overlap Android Head Unit Launcher**

Native Kotlin launcher engineered for **Avante AC8257** (`1280×800`) automotive head units in a **Nissan March (K13)** (RHD & LHD), featuring realistic Abu Metalik rolling physics, adaptive BMKG 1-hour weather (with MET Norway international fallback), BitChord (`MediaSession`) synced lyrics, and direct HCN hardware amplifier control.

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android API](https://img.shields.io/badge/API-22%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/about/versions/lollipop)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-22-0F9D58?style=for-the-badge&logo=android&logoColor=white)](#-ac8257-hardware-compatibility--quirks)
[![Hardware](https://img.shields.io/badge/AC8257-1280%C3%97800%20Landscape-2B6CB0?style=for-the-badge)](#-ac8257-hardware-compatibility--quirks)
[![License: MIT](https://img.shields.io/badge/License-MIT-F4A261?style=for-the-badge)](LICENSE)

[Demo & Screenshots](#-demo--ui-showcase) · [Features](#-design-pillars--features) · [AC8257 Quirks](#-ac8257-hardware-compatibility--quirks) · [Tech Stack](#-tech-stack--architecture) · [Build & Test](#-getting-started) · [Wi-Fi ADB Deploy](#-deploying-to-ac8257-via-wi-fi-adb)

</div>

> [!IMPORTANT]
> **Hardware Compatibility Notice:** **CabinUI** is specifically designed, tuned, and tested for the **Avante AC8257** (`CVD1900-6-DJ-EN` · MediaTek AC8257 · `1280×800` @ `160 dpi` · Android 9 HCN firmware) head unit.
> **Other head unit brands, chipsets (e.g., TS10, FYT/UIS7862, Allwinner, NWD), screen resolutions, or firmware variants are not guaranteed to run smoothly** and may experience layout clipping or non-functional hardware volume control (`hcnhw/audio_amp_percentage` is specific to HCN firmware).

---

## Demo & UI Showcase

Designed specifically for the **1280×800** (`160 dpi` / `mdpi`) landscape canvas with an uncrowded Material Design 3 pastel aesthetic and zero-overlap geometry.

<p align="center">
  <img src="docs/screenshots/cabinui-demo.gif" alt="CabinUI Animated Demo" width="100%" />
</p>

| Home — Light Mode (Sage Mint · Clear · 48 km/h) | Home — Dark Mode (Rain · Auto Headlights · 64 km/h) |
| :---: | :---: |
| ![Home Light Mode](docs/screenshots/home-light.png) | ![Home Dark Mode](docs/screenshots/home-dark.png) |

| Fullscreen Lyrics (BitChord · MediaSession) | 5-Tab Persistent Settings | All Apps Drawer (`Pin / Unpin`) |
| :---: | :---: | :---: |
| ![Fullscreen Lyrics](docs/screenshots/lyrics-fullscreen.png) | ![Settings Overlay](docs/screenshots/settings.png) | ![All Apps Drawer](docs/screenshots/all-apps.png) |

---

## Design Pillars & Features

- **Zero-Overlap 3-Row Grid (`1280×800` Open Canvas)**
  - **Row 1 (`48dp`):** Top status bar with GPS lock state, Bluetooth audio indicator, Wi-Fi/offline status, compact weather pill, `Light` / `Dark` / `Auto` theme toggle, clock, and Settings trigger.
  - **Row 2 (`668dp`):** Clean 2-column workspace pairing the **Cockpit** column (`548dp`) with the **Media, Lyrics, App Shortcuts & Horizontal Volume Bar** column (`1fr`). Switching between **RHD** and **LHD** cleanly swaps the Cockpit and Media columns.
  - **Row 3 (`84dp`):** Floating **4-item** bottom pill dock (**Home**, **Maps**, **Lyrics**, **Apps**) with long-press navigation app switching (`Google Maps`, `Maps Lite`, `Waze`). Rear camera switching is handled natively by the AC8257 hardware backcar service (`vendor.autochips.hardware.backcar@1.0`) when shifting into reverse gear (`R`).
  - Uses lightweight `RadialGradient` ambient washes (`AmbientWashController`) instead of expensive `RenderEffect` or `BlurMaskFilter` passes for smooth 60 Hz rendering on PowerVR GE8300.

- **4 Material Design 3 Pastel Palettes (`Light` / `Dark` / `Auto`)**
  - Switch live between **Sage Mint** (default), **Earth Terracotta**, **Sky Breeze**, and **Rose Quartz** via `PaletteThemeManager` with zero pure `#FFFFFF` or `#000000` surfaces.
  - **Auto** theme follows a deterministic time schedule (`18:00–04:59` dark) since AC8257 exposes no physical ambient light sensor.

- **Hero Clock, Jakarta Ganjil/Genap & Open-Canvas Greeting Banner**
  - Large `tabular-nums` (`Plus Jakarta Sans`) WIB clock, Indonesian date display, and automatic **Ganjil/Genap** odd/even plate badge with weekend exemptions and tap-to-inspect `GanjilGenapDialog`.
  - **Open-Canvas Greeting Banner** directly beneath the clock featuring a borderless left-to-right pastel fade, `3dp` time-of-day accent bar, `34dp` icon medallion, highlighted nickname, tap-to-edit shortcut, and customizable tone (**Warm**, **Compact**, **Formal**).

- **Clean `0–160 km/h` Speedometer & Adaptive Weather**
  - Pure Canvas `60 FPS` `SpeedometerView` (`240°` sweep) free of `Alt` or `Trip` cockpit clutter, driven by native `LocationManager.GPS_PROVIDER` (no Google Play Services dependency) with a low-pass filter (`alpha = 0.45f`) and `< 2.5 km/h` stationary deadband.
  - Adaptive weather powered by **BMKG (`api.bmkg.go.id`)** primary in Indonesia (offline Kemendagri `adm4` Haversine lookup) with automatic **MET Norway (`api.met.no`)** international/error fallback, refreshed every 1 hour (`Cerah Berawan`, `Berawan`, `Hujan Ringan`), **Wet Road** badge during rain, `+3h / +6h / +9h` (BMKG) or `+1h / +3h / +5h` (MET Norway) forecasts, GPS reverse geocoding, and offline Room persistence (`weather_cache`).

- **Realistic Nissan March (K13) Abu Metalik Showcase & 30fps Weather FX**
  - `MarchShowcaseView` pairs a high-resolution Nano Banana transparent **Nissan March (K13) Abu Metalik** studio body asset (`res/drawable-nodpi/img_nissan_march_k13.png`) with real-time Canvas physics: hollow tires revealing stationary cross-drilled brake rotors and calipers, clockwise `TE37` / `RPF1` / `WORK` spokes synchronized to `9.5×` speed road parallax (zero `stroke-dashoffset` artifacts), aerodynamic slipstream lines, dynamic headlight/taillight glow, and micro-suspension dynamics.
  - Live customization for silver wheel models (**TE37 Silver**, **Enkei RPF1 Silver**, **Work RS II Silver**), caliper colors (**Brembo Red**, **Stealth Silver**, **Pastel Mint**), headlight/DRL mode (**Auto Malam**, **On**, **Off**), and license plate privacy masking (`B •••• •••`).
  - Lightweight **30fps-capped** speed-slanted weather FX (sun halo, flat clouds, speed-slanted rain streaks & splashes) rendered behind the vehicle with automatic pause on overlays and `onPause()`.

- **BitChord (`MediaSession`) Integration & Synced Lyrics**
  - `MediaNotificationListener` (`NotificationListenerService`) and `BitChordMediaController` connect to **BitChord** (`com.music.bitchord`) or any active Android `MediaSession`, featuring flicker-free album art rendering, AndroidX `Palette` pastel accents, a slim `4dp` music scrubber, and `Prev / Play-Pause / Next` controls.
  - Clean **BitChord (`MediaSession`)** lyrics UI powered by `LyricsRepository` (inline `MediaSession` lyrics with offline Room `.lrc` cache keyed by `sha1(artist|title)` and **LRCLIB API** fallback), complete with a `100ms` interpolation ticker, tap-to-seek, inline Home lyrics, and **Fullscreen Lyrics** (`LyricsOverlayController`).

- **Horizontal Volume Bar & 3-Layer Zero-Leak Mute (HCN Amplifier)**
  - Ergonomic `50dp` horizontal volume bar anchored directly below **App Shortcuts** (separated by a `1dp` fading hairline): `42dp` Mute circle, `38dp` `−` / `+` `5%` step buttons, `VolumeRailView` (`22dp` M3 pastel fader track inside a `42dp` touch zone with `3dp` inset 2-tone fill, `25%` / `50%` / `75%` vertical ticks, animated vertical grip pill, and `5%` haptic tick feedback), and a bold `tabular-nums` percentage pill. Switching **RHD** / **LHD** cleanly swaps the Cockpit and Media columns.
  - Controls the AC8257 hardware amplifier directly via `Settings.System "hcnhw/audio_amp_percentage"` (`0–100`) enabled by `targetSdk = 22`, with `ContentObserver` sync, drag coalescing, and a **3-layer zero-leak Mute** (`hcnhw/audio_amp_percentage = 0` + `AudioManager` `STREAM_MUSIC` mute + automatic active media pause/resume) to eliminate AK7604 DSP gain-floor bleed.

- **5-Tab Persistent Settings, Bilingual UI & All Apps Drawer (`Pin / Unpin`)**
  - `SettingsOverlayController` organizes **Theme & Pastel Palette** (including live **Language / Bahasa** switching), **Greeting & Name**, **Vehicle & Plate**, **Ergonomics & Display**, and **AC8257 System** (30fps weather FX toggle, permission shortcuts, and factory reset) inside the `668dp` workspace without covering the top bar or dock.
  - **Bilingual Support (`Bahasa Indonesia` & `English`)**: Toggle live between Indonesian and English in Settings (**Tab 1 · Theme & Pastel Palette**), backed by `res/values-en/strings.xml`, `MainActivity.attachBaseContext` locale switching (preventing AC8257 `en-US` system locale overrides), and localized Greeting, Ganjil/Genap, and Weather helpers.
  - `AllAppsOverlayController` lists all installed launcher apps with real-time search filtering and **Pin / Unpin** sync backed by Room (`pinned_apps`) to populate the Home shortcuts strip.

---

## AC8257 Hardware Compatibility & Quirks

> **Compatibility Reminder:** CabinUI is engineered exclusively for the Avante AC8257 (`1280×800`, Android 9 HCN firmware); other head unit brands, chipsets, screen resolutions, or firmware variants are not guaranteed to run smoothly and may experience layout clipping or non-functional hardware volume control.

Targeted and verified against **Avante AC8257** (`CVD1900-6-DJ-EN` · MediaTek AC8257 Quad-core Cortex-A53 · PowerVR Rogue GE8300 · Android 9 Pie API 28 · `1280×800` @ `160 dpi`).

| Subsystem / Package | AC8257 Firmware Behavior | CabinUI Handling |
| :--- | :--- | :--- |
| **Amplifier Volume & Mute** | `AudioService` blocks `AudioManager.setStreamVolume(STREAM_MUSIC)` from third-party launchers (`not allow adjust stream volume`), NWD `mcu_system_volume` does not exist, Android 9 `MtkSettingsProvider` throws `IllegalArgumentException` on custom OEM key `hcnhw/audio_amp_percentage` for apps with `targetSdk >= 23`, and the AK7604 DSP still leaks quiet audio at `amp = 0` while `STREAM_MUSIC` streams. | Targets **`minSdk = 22` / `targetSdk = 22`** to bypass `MtkSettingsProvider`'s `PUBLIC_SETTINGS` throw, writing `Settings.System "hcnhw/audio_amp_percentage"` (`0–100`, forwarded by `mcud` to `ExtAudioMuxer`) via `WRITE_SETTINGS` + `ContentObserver`, paired with a **3-layer zero-leak Mute** (`amp = 0` + `STREAM_MUSIC` mute + active media pause/resume) and SystemUI volume dialog fallback. |
| **Display Brightness** | Controlled via `Settings.System.SCREEN_BRIGHTNESS` (`0–255`) with HCN day/night presets (`day_screen_brightness` / `night_screen_brightness`). | `BrightnessHelper` manages manual mode & `screen_brightness` writes gated on `WRITE_SETTINGS`. |
| **Ambient Light Sensor** | Sensor features are declared in framework manifests, but `dumpsys sensorservice` reports `"No Sensors on the device"`. | **Auto** theme mode uses a reliable time-based schedule (`18:00–04:59` dark) rather than polling non-existent HAL sensors. |
| **Android 9 `Icon.BITMAP` Crash** | Stock Android 9 SystemUI on this firmware crashes (`getResPackage on Icon typ=BITMAP`) when notifications supply `BITMAP` icons. | CabinUI avoids posting `Icon.TYPE_BITMAP` notifications; all app/notification icons use resource/vector drawables. |
| **Installed Media App** | Primary music player on the head unit is **BitChord**. | `BitChordMediaController` and `AppsRepository` target `com.music.bitchord` (activity `com.music.bitchord.LauncherDefault`) alongside active `MediaSession` fallback. |
| **Rear / AV Camera** | Hardware reverse camera takeover is handled natively by the AC8257 backcar HAL (`vendor.autochips.hardware.backcar@1.0`) when shifting into reverse gear (`R`). | Dock stays focused on **4 items** (**Home**, **Maps**, **Lyrics**, **Apps**), leaving reverse camera switching to the native AC8257 hardware backcar service on gear `R`. |
| **Navigation Apps** | Stock navigation uses Google Maps (11.57.4801) or Maps Lite; Waze optional. | Dock **Maps** launches `com.google.android.apps.maps` (fallback `com.google.android.apps.mapslite` or `geo:0,0?q=`); long-press opens `NavChooserDialog` for Google Maps / Waze (`com.waze`). |
| **Home Launcher Registration** | NWD property `persist.nwd.launcher.default` is unsupported on HCN firmware. | Standard `CATEGORY_HOME` + `DEFAULT` manifest intent filter, activated via `cmd package set-home-activity`. |

---

## Tech Stack & Architecture

| Layer / Component | Choice / Version |
| :--- | :--- |
| **Project / App ID** | `rootProject.name = "CabinUI"` · `applicationId = "com.cabinui.launcher"` · `namespace = "com.avante.launcher"` |
| **Language & Build** | Kotlin `1.9.24` (`jvmTarget = 17`) · Android Gradle Plugin `8.4.2` · Gradle `8.7` |
| **SDK & ABI Targets** | `minSdk = 22` · `targetSdk = 22` · `compileSdk = 34` · ABIs `armeabi-v7a`, `arm64-v8a` |
| **UI & Architecture** | XML Views + ViewBinding · Material Components `1.12.0` · MVVM (`StateFlow`, Coroutines `1.8.1`) · `Plus Jakarta Sans` |
| **Local Persistence** | Room `2.6.1` (`lyrics_cache`, `pinned_apps`, `weather_cache`) + `SharedPreferences` (`LauncherPrefs`) |
| **Networking** | Retrofit `2.11.0` · OkHttp `4.12.0` · `kotlinx-serialization-json:1.6.3` (**BMKG** `api.bmkg.go.id` primary in Indonesia + MET Norway `api.met.no` international fallback, 1-hour refresh & LRCLIB) |
| **Media & Colors** | Coil `2.6.0` · AndroidX Palette `1.0.0` · `MediaSessionManager` + `NotificationListenerService` |
| **Unit Testing** | JUnit `4.13.2` (**54 unit tests** across 8 JUnit 4 suites covering speed math, LRC parsing, Ganjil/Genap, greetings, BMKG/MET Norway weather mapping, localization, theme/vehicle models & HCN volume/3-layer mute helper) |

### Repository Structure

```text
.
├── LICENSE                                         # MIT License
├── .github/workflows/android-ci.yml                # GitHub Actions CI (unit tests + debug APK build)
├── build.gradle.kts                                # Root plugin versions (AGP 8.4.2, Kotlin 1.9.24, KSP, Serialization)
├── settings.gradle.kts                             # rootProject.name = "CabinUI", include(":app")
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
        │   │   │   ├── apps/                       # AppsRepository (PackageManager & Maps/Waze intents)
        │   │   │   ├── db/                         # AppDatabase, LauncherPrefs, LyricsCache, PinnedAppCache, WeatherCache
        │   │   │   ├── location/                   # GpsSpeedRepository (LocationManager, LPF, deadband)
        │   │   │   ├── lyrics/                     # LrcParser, LrclibApi, LyricsRepository (MediaSession + LRCLIB + 100ms ticker)
        │   │   │   ├── media/                      # MediaNotificationListener, BitChordMediaController
        │   │   │   ├── model/                      # App, Media, Speed, System, Vehicle & Weather models
        │   │   │   └── weather/                    # BmkgWeatherApi, BmkgRegionResolver, MetNoWeatherApi (fallback), WeatherRepository (1-hour refresh)
        │   │   ├── ui/
        │   │   │   ├── MainViewModel.kt            # Unified StateFlow UI coordinator
        │   │   │   ├── apps/                       # AllAppsOverlayController, AllAppsAdapter, GanjilGenapDialog, NavChooserDialog
        │   │   │   ├── dock/                       # FloatingDockController (4-item Row 3 dock)
        │   │   │   ├── home/                       # SpeedometerView, MarchShowcaseView, VolumeRailView, AmbientWashController, HomeShortcutsAdapter
        │   │   │   ├── lyrics/                     # LyricsOverlayController, LyricsAdapter, CenterSmoothScroller
        │   │   │   ├── settings/                   # SettingsOverlayController (5 persistent tabs)
        │   │   │   └── theme/                      # PaletteThemeManager (4 M3 pastel palettes Light/Dark)
        │   │   └── util/                           # AudioVolumeHelper, BrightnessHelper, GanjilGenapHelper, GreetingHelper, SystemStatusHelper
        │   └── res/                                # XML layouts, vector drawables, drawable-nodpi/img_nissan_march_k13.png, Plus Jakarta Sans font, day/night tokens, values & values-en strings
        └── test/java/com/avante/launcher/          # 54 unit tests across 8 JUnit 4 suites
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
>
> **Upgrading from older `targetSdk = 29` builds:** Because CabinUI now targets `minSdk = 22` / `targetSdk = 22` (required on AC8257 Android 9 so `MtkSettingsProvider` allows writes to `hcnhw/audio_amp_percentage`), Android blocks in-place downgrades across API 23 with `INSTALL_FAILED_PERMISSION_MODEL_DOWNGRADE`. Run `adb uninstall com.cabinui.launcher` once before `pm install`.

```bash
# 1. Connect over Wi-Fi ADB (replace with your head unit's LAN IP)
adb connect 192.168.1.100:5555

# 2. If upgrading from an older API 29 build, uninstall first to avoid INSTALL_FAILED_PERMISSION_MODEL_DOWNGRADE
adb uninstall com.cabinui.launcher

# 3. Push & install the release (or debug) APK
adb push app/build/outputs/apk/release/app-release.apk /data/local/tmp/cabinui.apk
adb shell pm install -r /data/local/tmp/cabinui.apk

# 4. Grant WRITE_SETTINGS (required for HCN amplifier volume & screen brightness)
adb shell appops set com.cabinui.launcher WRITE_SETTINGS allow

# 5. Enable NotificationListenerService (for BitChord MediaSession & inline lyrics)
adb shell cmd notification allow_listener com.cabinui.launcher/com.avante.launcher.data.media.MediaNotificationListener

# 6. Grant fine location permission (for GPS speedometer & adaptive weather)
adb shell pm grant com.cabinui.launcher android.permission.ACCESS_FINE_LOCATION

# 7. Set CabinUI as the default HOME launcher and launch it
adb shell cmd package set-home-activity com.cabinui.launcher/com.avante.launcher.MainActivity
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

---

## Contributing & License

Contributions, bug reports, and hardware compatibility notes for other AC8257 / MediaTek automotive head units are welcome:

1. Fork the repository and create a feature branch (`git checkout -b feat/my-improvement`).
2. Keep UI additions compliant with the **Zero-Overlap 3-Row `1280×800` Open Canvas** rules and avoid `RenderEffect` / `BlurMaskFilter` or `Icon.TYPE_BITMAP` notifications.
3. Run `./gradlew testDebugUnitTest` before opening a Pull Request.

Distributed under the [**MIT License**](LICENSE).
