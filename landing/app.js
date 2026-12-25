/* ==========================================================================
   CabinUI Landing Page · Interactive Controller & March (K13) Physics Engine
   Exact normalized coordinates & drawing physics ported from MarchShowcaseView.kt
   ========================================================================== */

(() => {
  'use strict';

  // ------------------------------------------------------------------------
  // 1. Bilingual Copy Dictionary (EN / ID)
  // ------------------------------------------------------------------------
  const I18N = {
    id: {
      skip: 'Lewati ke konten',
      theme_light: 'Light',
      theme_dark: 'Dark',
      nav_download: 'Download APK',
      hero_badge: 'Gratis · Open-source',
      hero_title: 'Tampilan head unit yang bersih dan gampang dibaca.',
      hero_lead: 'Jam, cuaca BMKG, kecepatan, dan lirik lagu dalam satu layar.',
      cta_download: 'Download APK',
      cta_github: 'Lihat di GitHub',
      tab_demo: 'Demo',
      tab_home_light: 'Siang',
      tab_home_dark: 'Malam',
      tab_lyrics: 'Lirik',
      tab_settings: 'Setelan',
      tab_apps: 'Aplikasi',
      cap_demo: 'Rekaman langsung dari head unit.',
      cap_home_light: 'Beranda, mode terang.',
      cap_home_dark: 'Beranda, mode gelap.',
      cap_lyrics: 'Lirik layar penuh.',
      cap_settings: 'Panel setelan.',
      cap_apps: 'Daftar aplikasi.',
      gal_title: 'Tampilan aplikasi',
      gal_desc: 'Beberapa layar utama CabinUI.',
      gal_1_title: 'Lirik layar penuh',
      gal_1_desc: 'Lirik bergerak mengikuti lagu. Ketuk satu baris untuk lompat ke bagian itu.',
      gal_2_title: 'Setelan',
      gal_2_desc: 'Atur warna, mode gelap, bahasa, dan posisi setir dari beranda.',
      gal_3_title: 'Daftar aplikasi',
      gal_3_desc: 'Cari aplikasi dan sematkan yang sering dipakai ke beranda.',
      feat_title: 'Fitur',
      feat_desc: 'Dibuat untuk dipakai sambil menyetir.',
      f1_title: 'Kontrol volume',
      f1_desc:
        'Slider volume ada di bawah pintasan aplikasi. Di posisi 0%, suara benar-benar mati dan lagu otomatis dijeda.',
      f2_title: 'Cuaca BMKG',
      f2_desc:
        'Prakiraan cuaca dari BMKG sesuai lokasi, diperbarui setiap jam. Di luar Indonesia memakai data MET Norway.',
      f3_title: 'Musik dan lirik',
      f3_desc:
        'Judul lagu, cover album, dan lirik tampil otomatis dari BitChord. Lirik tetap muncul saat offline.',
      f4_title: 'Jam dan ganjil-genap',
      f4_desc:
        'Jam berukuran besar, info ganjil-genap Jakarta hari ini, dan sapaan yang bisa diubah.',
      f5_title: 'Tema dan bahasa',
      f5_desc:
        'Empat pilihan warna, mode gelap otomatis di malam hari, dan pilihan Bahasa Indonesia atau Inggris.',
      f6_title: 'Ringan',
      f6_desc: 'Tanpa efek blur, jadi tetap lancar di head unit dengan spesifikasi rendah.',
      pg_title: 'Animasi mobil',
      pg_desc: 'Animasi yang sama dengan di beranda. Coba ubah kecepatan, velg, atau cuaca.',
      pg_physics_note: 'Putaran roda mengikuti kecepatan',
      ctrl_speed: 'Kecepatan',
      ctrl_rims: 'Velg',
      ctrl_calipers: 'Kaliper Rem',
      ctrl_weather: 'Cuaca',
      cal_red: 'Merah',
      cal_silver: 'Silver',
      cal_mint: 'Mint',
      wx_sunny: 'Cerah',
      wx_cloudy: 'Berawan',
      wx_rain: 'Hujan',
      lights_auto_day: 'Lampu: otomatis (siang)',
      lights_auto_night: 'Lampu: otomatis (malam)',
      arch_title: 'Tata letak',
      arch_desc: 'Layar dibagi tiga baris. Posisi kolom bisa ditukar untuk mobil setir kiri.',
      arch_hand_label: 'Posisi setir',
      arch_rhd: 'Setir kanan',
      arch_lhd: 'Setir kiri',
      arch_r1_t: 'Baris atas · 48dp',
      arch_r1: 'Status GPS, Bluetooth, Wi-Fi, cuaca, dan tombol setelan.',
      arch_r2_t: 'Baris tengah · 668dp',
      arch_r2:
        'Kiri: jam, cuaca, dan animasi mobil. Kanan: musik, lirik, pintasan aplikasi, dan volume.',
      arch_r3_t: 'Baris bawah · 84dp',
      arch_r3: 'Beranda, Peta, Lirik, dan Aplikasi.',
      bp_status_right: '29°C · Light · Setelan',
      bp_cockpit: 'Info',
      bp_cockpit_sub: 'Jam · Ganjil-genap · Sapaan · Kecepatan · Cuaca · Mobil',
      bp_media: 'Musik & lirik',
      bp_media_sub: 'Lagu · Lirik · Pintasan aplikasi',
      dock_home: 'Beranda',
      dock_maps: 'Peta',
      dock_lyrics: 'Lirik',
      hw_title: 'Pemasangan',
      hw_warn_title: 'Kompatibilitas',
      hw_warn_body:
        'Diuji di head unit Avante AC8257 (1280×800, Android 9). Di perangkat lain, tampilan dan kontrol volume mungkin tidak berjalan dengan benar.',
      spec_unit: 'Diuji di',
      spec_display: 'Layar',
      spec_sdk: 'SDK & ABI',
      spec_appid: 'Package ID',
      adb_title: 'Pasang lewat ADB Wi-Fi',
      adb_copy: 'Salin',
      adb_copied: 'Tersalin',
      adb_note:
        'Nama paket com.cabinui.launcher, sedangkan nama kelas memakai com.avante.launcher.',
      close_title: 'Download CabinUI',
      close_desc: 'Gratis dan open-source dengan lisensi MIT.',
      footer_meta: 'Launcher head unit Android',
      footer_releases: 'Download APK',
      footer_license: 'MIT License'
    },
    en: {
      skip: 'Skip to content',
      theme_light: 'Light',
      theme_dark: 'Dark',
      nav_download: 'Download APK',
      hero_badge: 'Free · Open source',
      hero_title: 'A clean, easy-to-read head unit launcher.',
      hero_lead: 'Clock, BMKG weather, speed, and lyrics on one screen.',
      cta_download: 'Download APK',
      cta_github: 'View on GitHub',
      tab_demo: 'Demo',
      tab_home_light: 'Day',
      tab_home_dark: 'Night',
      tab_lyrics: 'Lyrics',
      tab_settings: 'Settings',
      tab_apps: 'Apps',
      cap_demo: 'Recorded on a head unit.',
      cap_home_light: 'Home, light mode.',
      cap_home_dark: 'Home, dark mode.',
      cap_lyrics: 'Fullscreen lyrics.',
      cap_settings: 'Settings panel.',
      cap_apps: 'App list.',
      gal_title: 'Screens',
      gal_desc: "A few of CabinUI's main screens.",
      gal_1_title: 'Fullscreen lyrics',
      gal_1_desc: 'Lyrics follow the song. Tap a line to jump to it.',
      gal_2_title: 'Settings',
      gal_2_desc: 'Change colors, dark mode, language, and steering side from the home screen.',
      gal_3_title: 'App list',
      gal_3_desc: 'Search apps and pin the ones you use most to the home screen.',
      feat_title: 'Features',
      feat_desc: 'Made for use while driving.',
      f1_title: 'Volume control',
      f1_desc:
        'The volume slider sits below the app shortcuts. At 0%, sound is fully off and music pauses automatically.',
      f2_title: 'BMKG weather',
      f2_desc:
        'Hourly forecasts from BMKG based on your location. Outside Indonesia, MET Norway data is used.',
      f3_title: 'Music and lyrics',
      f3_desc:
        'Song title, album art, and lyrics come from BitChord automatically. Lyrics still show offline.',
      f4_title: 'Clock and odd-even',
      f4_desc: "A large clock, today's Jakarta odd-even rule, and an editable greeting.",
      f5_title: 'Themes and language',
      f5_desc: 'Four color themes, automatic dark mode at night, and Indonesian or English.',
      f6_title: 'Lightweight',
      f6_desc: 'No blur effects, so it runs smoothly on low-spec head units.',
      pg_title: 'Car animation',
      pg_desc:
        'The same animation as on the home screen. Try changing the speed, wheels, or weather.',
      pg_physics_note: 'Wheel spin follows speed',
      ctrl_speed: 'Speed',
      ctrl_rims: 'Rims',
      ctrl_calipers: 'Brake Calipers',
      ctrl_weather: 'Weather',
      cal_red: 'Red',
      cal_silver: 'Silver',
      cal_mint: 'Mint',
      wx_sunny: 'Clear',
      wx_cloudy: 'Cloudy',
      wx_rain: 'Rain',
      lights_auto_day: 'Lights: auto (day)',
      lights_auto_night: 'Lights: auto (night)',
      arch_title: 'Layout',
      arch_desc:
        'The screen is split into three rows. Columns can be swapped for left-hand drive cars.',
      arch_hand_label: 'Steering side',
      arch_rhd: 'Right-hand drive',
      arch_lhd: 'Left-hand drive',
      arch_r1_t: 'Top row · 48dp',
      arch_r1: 'GPS status, Bluetooth, Wi-Fi, weather, and settings button.',
      arch_r2_t: 'Middle row · 668dp',
      arch_r2:
        'Left: clock, weather, and car animation. Right: music, lyrics, app shortcuts, and volume.',
      arch_r3_t: 'Bottom row · 84dp',
      arch_r3: 'Home, Maps, Lyrics, and Apps.',
      bp_status_right: '29°C · Light · Settings',
      bp_cockpit: 'Info',
      bp_cockpit_sub: 'Clock · Odd-even · Greeting · Speed · Weather · Car',
      bp_media: 'Music & lyrics',
      bp_media_sub: 'Song · Lyrics · App shortcuts',
      dock_home: 'Home',
      dock_maps: 'Maps',
      dock_lyrics: 'Lyrics',
      hw_title: 'Installation',
      hw_warn_title: 'Compatibility',
      hw_warn_body:
        'Tested on the Avante AC8257 head unit (1280×800, Android 9). On other devices, the layout and volume control may not work correctly.',
      spec_unit: 'Tested on',
      spec_display: 'Display',
      spec_sdk: 'SDK & ABI',
      spec_appid: 'Package ID',
      adb_title: 'Install over Wi-Fi ADB',
      adb_copy: 'Copy',
      adb_copied: 'Copied',
      adb_note:
        'The package name is com.cabinui.launcher, while class names use com.avante.launcher.',
      close_title: 'Download CabinUI',
      close_desc: 'Free and open source under the MIT License.',
      footer_meta: 'Android head unit launcher',
      footer_releases: 'Download APK',
      footer_license: 'MIT License'
    }
  };

  // ------------------------------------------------------------------------
  // 2. App State & URL Param Support (for clean verification & sharing)
  // ------------------------------------------------------------------------
  const params = new URLSearchParams(window.location.search);
  const validPalettes = ['sage', 'terracotta', 'sky', 'rose'];
  const validThemes = ['light', 'dark'];
  const validLangs = ['en', 'id'];
  const validWeathers = ['sunny', 'cloudy', 'rain'];
  const validRims = ['te37', 'rpf1', 'work'];
  const validCalipers = ['red', 'silver', 'mint'];

  const state = {
    palette: validPalettes.includes(params.get('palette')) ? params.get('palette') : 'sage',
    theme: validThemes.includes(params.get('theme')) ? params.get('theme') : 'light',
    lang: validLangs.includes(params.get('lang')) ? params.get('lang') : 'id',
    activeTab: 'home-light',
    speedKmh: params.has('speed') ? Math.max(0, Math.min(140, Number(params.get('speed')) || 0)) : 48,
    rim: validRims.includes(params.get('rim')) ? params.get('rim') : 'te37',
    caliper: validCalipers.includes(params.get('caliper')) ? params.get('caliper') : 'red',
    weather: validWeathers.includes(params.get('weather')) ? params.get('weather') : 'sunny',
    hand: 'rhd'
  };

  if (state.theme === 'dark') {
    state.activeTab = 'home-dark';
  }

  const rootEl = document.documentElement;
  const themeMeta = document.querySelector('meta[name="theme-color"]');
  const themeToggleBtn = document.getElementById('theme-toggle');
  const themeLabelEl = document.getElementById('theme-label');
  const langToggleBtn = document.getElementById('lang-toggle');
  const langLabelEl = document.getElementById('lang-label');
  const previewImg = document.getElementById('preview-image');
  const previewCaptionEl = document.getElementById('preview-caption');
  const tabBtns = Array.from(document.querySelectorAll('[data-tab]'));

  const TAB_CAPTION_KEYS = {
    demo: 'cap_demo',
    'home-light': 'cap_home_light',
    'home-dark': 'cap_home_dark',
    lyrics: 'cap_lyrics',
    settings: 'cap_settings',
    apps: 'cap_apps'
  };
  const paletteBtns = Array.from(document.querySelectorAll('[data-palette-btn]'));

  const playgroundSection = document.getElementById('playground');
  const speedSlider = document.getElementById('speed-slider');
  const telemetrySpeedEl = document.getElementById('telemetry-speed');
  const telemetryMetaEl = document.getElementById('telemetry-meta');
  const stageLightsNoteEl = document.getElementById('stage-lights-note');
  const speedPresetBtns = Array.from(document.querySelectorAll('[data-speed-preset]'));
  const rimBtns = Array.from(document.querySelectorAll('[data-rim]'));
  const caliperBtns = Array.from(document.querySelectorAll('[data-caliper]'));
  const weatherBtns = Array.from(document.querySelectorAll('[data-weather-btn]'));

  const blueprintFrame = document.getElementById('blueprint-frame');
  const bpVolSide = document.getElementById('bp-vol-side');
  const btnRhd = document.getElementById('btn-rhd');
  const btnLhd = document.getElementById('btn-lhd');

  const copyAdbBtn = document.getElementById('copy-adb-btn');
  const copyAdbLabel = document.getElementById('copy-adb-label');
  const adbSnippetEl = document.getElementById('adb-snippet');

  const RIM_NAMES = {
    te37: 'TE37 Silver',
    rpf1: 'Enkei RPF1',
    work: 'Work RS II'
  };

  const SURFACE_META = {
    sage: { light: '#F4F5F0', dark: '#131715' },
    terracotta: { light: '#F7F3EE', dark: '#171412' },
    sky: { light: '#F2F5F8', dark: '#12161C' },
    rose: { light: '#F8F3F4', dark: '#181416' }
  };

  function t(key) {
    return (I18N[state.lang] && I18N[state.lang][key]) || I18N.en[key] || key;
  }

  function applyPalette(palette) {
    state.palette = palette;
    rootEl.setAttribute('data-palette', palette);
    paletteBtns.forEach((btn) => {
      const active = btn.dataset.paletteBtn === palette;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-pressed', String(active));
    });
    if (themeMeta) {
      themeMeta.setAttribute('content', SURFACE_META[palette][state.theme]);
    }
  }

  function selectPreviewTab(tabId) {
    state.activeTab = tabId;
    const match = tabBtns.find((b) => b.dataset.tab === tabId) || tabBtns[1];
    tabBtns.forEach((btn) => {
      const active = btn === match;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    if (match && previewImg) {
      previewImg.src = match.dataset.src;
      previewImg.alt = `CabinUI ${match.textContent.trim()}`;
    }
    if (previewCaptionEl) {
      const capKey = TAB_CAPTION_KEYS[state.activeTab] || 'cap_home_light';
      previewCaptionEl.textContent = t(capKey);
    }
  }

  function applyTheme(theme, syncHeroPreview = true) {
    state.theme = theme;
    rootEl.setAttribute('data-theme', theme);
    themeToggleBtn.setAttribute('aria-pressed', String(theme === 'dark'));
    themeLabelEl.textContent = theme === 'dark' ? t('theme_dark') : t('theme_light');
    if (themeMeta) {
      themeMeta.setAttribute('content', SURFACE_META[state.palette][theme]);
    }

    if (syncHeroPreview) {
      if (theme === 'dark' && state.activeTab === 'home-light') {
        selectPreviewTab('home-dark');
      } else if (theme === 'light' && state.activeTab === 'home-dark') {
        selectPreviewTab('home-light');
      }
    }

    updatePlaygroundNotes();
    marchSim.setDarkTheme(theme === 'dark');
  }

  function applyLanguage(lang) {
    state.lang = lang;
    rootEl.setAttribute('lang', lang);
    langLabelEl.textContent = lang.toUpperCase();

    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const key = el.getAttribute('data-i18n');
      if (key === 'theme_light') {
        el.textContent = state.theme === 'dark' ? t('theme_dark') : t('theme_light');
        return;
      }
      if (key === 'lights_auto_day') {
        el.textContent = state.theme === 'dark' ? t('lights_auto_night') : t('lights_auto_day');
        return;
      }
      if (key === 'cap_home_light') {
        const capKey = TAB_CAPTION_KEYS[state.activeTab] || 'cap_home_light';
        el.textContent = t(capKey);
        return;
      }
      if (I18N[lang][key]) {
        el.textContent = I18N[lang][key];
      }
    });

    updatePlaygroundNotes();
  }

  function updatePlaygroundNotes() {
    telemetrySpeedEl.textContent = String(Math.round(state.speedKmh));
    const wxKey = state.weather === 'rain' ? 'wx_rain' : state.weather === 'cloudy' ? 'wx_cloudy' : 'wx_sunny';
    telemetryMetaEl.textContent = `${RIM_NAMES[state.rim]} · ${t(wxKey)}`;
    stageLightsNoteEl.textContent = state.theme === 'dark' ? t('lights_auto_night') : t('lights_auto_day');
    if (playgroundSection) {
      playgroundSection.setAttribute('data-weather', state.weather);
    }
  }

  // ------------------------------------------------------------------------
  // 3. Nissan March (K13) HTML5 Canvas Physics Engine
  //    Exact port of app/src/main/java/com/avante/launcher/ui/home/MarchShowcaseView.kt
  // ------------------------------------------------------------------------
  class MarchPhysicsCanvas {
    constructor(canvas) {
      this.canvas = canvas;
      this.ctx = canvas.getContext('2d');

      // Scene & calibrated normalized coordinates from MarchShowcaseView.kt
      this.SCENE_W = 600;
      this.SCENE_H = 186;
      this.ROAD_Y = 166;
      this.CAR_LEFT = 118;
      this.CAR_DRAW_W = 356;
      this.BASE_WHEEL_R = 31;

      this.REAR_WHEEL_NX = 0.14836;
      this.REAR_WHEEL_NY = 0.90884;
      this.FRONT_WHEEL_NX = 0.81366;
      this.FRONT_WHEEL_NY = 0.90884;
      this.WHEEL_RADIUS_NW = 0.08419;
      this.HEADLIGHT_NX = 0.92094;
      this.HEADLIGHT_NY = 0.59116;
      this.TAILLIGHT_NX = 0.04517;
      this.TAILLIGHT_NY = 0.55249;

      this.SPEED_TO_PX_PER_SEC = 9.5;
      this.MAX_SPEED_KMH = 160;
      this.HORIZON_PERIOD = 110;
      this.CURB_PERIOD = 148;
      this.ROAD_PERIOD = 128;
      this.ASPHALT_PERIOD = 172;
      this.AIR_WRAP_WIDTH = 740;
      this.SLIP_PERIOD = 96;
      this.CLOUD_WRAP_WIDTH = 720;

      this.carAspect = 900 / 334;
      this.recomputeGeometry();

      // Dynamic state
      this.targetSpeed = state.speedKmh;
      this.currentSpeed = state.speedKmh;
      this.rim = state.rim;
      this.caliper = state.caliper;
      this.weather = state.weather;
      this.isDark = state.theme === 'dark';

      // Physics accumulators
      this.horizonOffset = 0;
      this.curbOffset = 0;
      this.roadOffset = 0;
      this.asphaltOffset = 0;
      this.airOffset = 0;
      this.slipOffset = 0;
      this.wheelDeg = 0;
      this.bouncePhase = 0;
      this.cloudOffset = 0;
      this.sunPulsePhase = 0;

      this.lastTime = 0;
      this.lastWeatherTime = 0;
      this.rafId = null;

      this.reducedMotionQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
      this.reducedMotion = this.reducedMotionQuery.matches;
      if (this.reducedMotionQuery.addEventListener) {
        this.reducedMotionQuery.addEventListener('change', (e) => {
          this.reducedMotion = e.matches;
          this.syncLoop();
          this.draw();
        });
      }

      this.rainDrops = Array.from({ length: 28 }, (_, i) => ({
        x: (i * 23.7 + (i % 5) * 11) % this.SCENE_W,
        y: (i * 19.3) % this.ROAD_Y,
        len: 10 + (i % 4) * 3.2,
        speed: 250 + (i % 5) * 34
      }));

      this.splashTicks = Array.from({ length: 10 }, (_, i) => ({
        x: 28 + i * 56,
        life: (i * 0.27) % 1
      }));

      this.CALIPER_HEX = {
        red: '#D64545',
        silver: '#AAB3BB',
        mint: '#7EB5A6'
      };

      // Load exact transparent K13 studio body image
      this.carImg = new Image();
      this.carReady = false;
      this.carImg.onload = () => {
        if (this.carImg.naturalWidth > 0 && this.carImg.naturalHeight > 0) {
          this.carAspect = this.carImg.naturalWidth / this.carImg.naturalHeight;
          this.recomputeGeometry();
        }
        this.carReady = true;
        this.draw();
      };
      this.carImg.src = 'assets/img_nissan_march_k13.png';

      this.resizeCanvas();
      window.addEventListener('resize', () => this.resizeCanvas());
      this.syncLoop();
    }

    recomputeGeometry() {
      this.carDrawH = this.CAR_DRAW_W / this.carAspect;
      this.wheelRadius = this.CAR_DRAW_W * this.WHEEL_RADIUS_NW;
      this.wheelScale = this.wheelRadius / this.BASE_WHEEL_R;
      this.wheelCy = this.ROAD_Y - this.wheelRadius;
      this.carTop = this.wheelCy - this.carDrawH * this.REAR_WHEEL_NY;
      this.rearWheelCx = this.CAR_LEFT + this.CAR_DRAW_W * this.REAR_WHEEL_NX;
      this.frontWheelCx = this.CAR_LEFT + this.CAR_DRAW_W * this.FRONT_WHEEL_NX;
      this.headlightX = this.CAR_LEFT + this.CAR_DRAW_W * this.HEADLIGHT_NX;
      this.headlightY = this.carTop + this.carDrawH * this.HEADLIGHT_NY;
      this.taillightX = this.CAR_LEFT + this.CAR_DRAW_W * this.TAILLIGHT_NX;
      this.taillightY = this.carTop + this.carDrawH * this.TAILLIGHT_NY;
    }

    resizeCanvas() {
      const rect = this.canvas.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const cssW = Math.max(300, rect.width || 960);
      const cssH = cssW * (this.SCENE_H / this.SCENE_W);
      const targetW = Math.round(cssW * dpr);
      const targetH = Math.round(cssH * dpr);
      if (this.canvas.width !== targetW || this.canvas.height !== targetH) {
        this.canvas.width = targetW;
        this.canvas.height = targetH;
      }
      this.draw();
    }

    setSpeed(kmh) {
      this.targetSpeed = Math.max(0, Math.min(140, kmh));
      if (this.reducedMotion) {
        this.currentSpeed = this.targetSpeed;
      }
      this.syncLoop();
      this.draw();
    }

    setRim(rim) {
      this.rim = rim;
      this.draw();
    }

    setCaliper(caliper) {
      this.caliper = caliper;
      this.draw();
    }

    setWeather(weather) {
      this.weather = weather;
      this.syncLoop();
      this.draw();
    }

    setDarkTheme(isDark) {
      this.isDark = isDark;
      this.draw();
    }

    syncLoop() {
      if (this.reducedMotion) {
        if (this.rafId !== null) {
          cancelAnimationFrame(this.rafId);
          this.rafId = null;
        }
        return;
      }
      if (this.rafId === null) {
        this.lastTime = 0;
        this.lastWeatherTime = 0;
        this.rafId = requestAnimationFrame((ts) => this.tick(ts));
      }
    }

    tick(ts) {
      if (this.reducedMotion) {
        this.rafId = null;
        return;
      }
      const dt = this.lastTime === 0 ? 0.016 : Math.min(0.05, (ts - this.lastTime) / 1000);
      this.lastTime = ts;

      // Smooth speed easing
      const easing = Math.min(1, dt * 7.2);
      this.currentSpeed += (this.targetSpeed - this.currentSpeed) * easing;
      if (Math.abs(this.currentSpeed) < 0.08 && this.targetSpeed === 0) {
        this.currentSpeed = 0;
      }

      // Road & zero-slip wheel physics
      const pxPerSec = this.currentSpeed * this.SPEED_TO_PX_PER_SEC;
      if (pxPerSec > 0) {
        this.horizonOffset = (this.horizonOffset + pxPerSec * 0.20 * dt) % this.HORIZON_PERIOD;
        this.curbOffset = (this.curbOffset + pxPerSec * 0.42 * dt) % this.CURB_PERIOD;
        this.roadOffset = (this.roadOffset + pxPerSec * dt) % this.ROAD_PERIOD;
        this.asphaltOffset = (this.asphaltOffset + pxPerSec * 1.35 * dt) % this.ASPHALT_PERIOD;
        this.airOffset = (this.airOffset + pxPerSec * 1.85 * dt) % this.AIR_WRAP_WIDTH;
        this.slipOffset = (this.slipOffset + pxPerSec * 1.15 * dt) % this.SLIP_PERIOD;
        this.wheelDeg = (this.wheelDeg + ((pxPerSec * dt) / this.wheelRadius) * (180 / Math.PI)) % 360;
        this.bouncePhase = (this.bouncePhase + dt * (8.5 + this.currentSpeed * 0.24)) % (Math.PI * 200);
      }

      // 30fps-capped weather FX updates
      if (this.lastWeatherTime === 0 || ts - this.lastWeatherTime >= 33) {
        const wDt = this.lastWeatherTime === 0 ? 0.033 : Math.min(0.1, (ts - this.lastWeatherTime) / 1000);
        this.lastWeatherTime = ts;
        this.updateWeather(wDt);
      }

      this.draw();
      this.rafId = requestAnimationFrame((nextTs) => this.tick(nextTs));
    }

    updateWeather(wDt) {
      if (this.weather === 'sunny') {
        this.sunPulsePhase = (this.sunPulsePhase + wDt * 1.8) % (Math.PI * 2);
      } else if (this.weather === 'cloudy') {
        this.cloudOffset = (this.cloudOffset + wDt * 2.25) % this.CLOUD_WRAP_WIDTH;
      } else if (this.weather === 'rain') {
        this.cloudOffset = (this.cloudOffset + wDt * 2.25) % this.CLOUD_WRAP_WIDTH;
        const windShift = (52 + this.currentSpeed * 2.4) * wDt;
        for (const drop of this.rainDrops) {
          drop.y += drop.speed * wDt;
          drop.x -= windShift;
          if (drop.y > this.ROAD_Y) {
            drop.y = -14;
            drop.x = (drop.x + 625) % this.SCENE_W;
          }
          if (drop.x < -14) {
            drop.x += 620;
          }
        }
        for (const sp of this.splashTicks) {
          sp.life = (sp.life + wDt * (2.1 + this.currentSpeed * 0.015)) % 1;
        }
      }
    }

    getPaletteColors() {
      if (this.isDark) {
        return {
          roadBase: 'rgba(236, 239, 233, 0.07)',
          roadDash: 'rgba(236, 239, 233, 0.38)',
          roadDashFgAlpha: 0.38,
          roadDashRgb: '236, 239, 233',
          roadHorizon: 'rgba(236, 239, 233, 0.12)',
          roadCurb: 'rgba(236, 239, 233, 0.18)',
          roadEdge: 'rgba(236, 239, 233, 0.14)',
          wetRoadSheen: 'rgba(140, 164, 184, 0.14)',
          floorShadow: 'rgba(11, 14, 13, 0.58)',
          tireShadow: 'rgba(9, 12, 11, 0.82)',
          sunOuterRgb: '74, 46, 32',
          sunInnerRgb: '244, 191, 162',
          cloudRgb: '110, 122, 116',
          rainRgb: '184, 193, 236',
          airflowRgb: '142, 160, 173'
        };
      }
      return {
        roadBase: 'rgba(30, 38, 34, 0.085)',
        roadDash: 'rgba(30, 38, 34, 0.37)',
        roadDashFgAlpha: 0.37,
        roadDashRgb: '30, 38, 34',
        roadHorizon: 'rgba(30, 38, 34, 0.12)',
        roadCurb: 'rgba(30, 38, 34, 0.18)',
        roadEdge: 'rgba(29, 36, 32, 0.14)',
        wetRoadSheen: 'rgba(95, 115, 130, 0.11)',
        floorShadow: 'rgba(22, 28, 25, 0.20)',
        tireShadow: 'rgba(14, 18, 16, 0.47)',
        sunOuterRgb: '252, 229, 216',
        sunInnerRgb: '212, 130, 87',
        cloudRgb: '122, 133, 127',
        rainRgb: '107, 116, 184',
        airflowRgb: '109, 123, 132'
      };
    }

    roundRect(ctx, x, y, w, h, r) {
      const rr = Math.min(r, w / 2, h / 2);
      ctx.beginPath();
      ctx.moveTo(x + rr, y);
      ctx.lineTo(x + w - rr, y);
      ctx.quadraticCurveTo(x + w, y, x + w, y + rr);
      ctx.lineTo(x + w, y + h - rr);
      ctx.quadraticCurveTo(x + w, y + h, x + w - rr, y + h);
      ctx.lineTo(x + rr, y + h);
      ctx.quadraticCurveTo(x, y + h, x, y + h - rr);
      ctx.lineTo(x, y + rr);
      ctx.quadraticCurveTo(x, y, x + rr, y);
      ctx.closePath();
    }

    draw() {
      const ctx = this.ctx;
      const w = this.canvas.width;
      const h = this.canvas.height;
      if (!ctx || w <= 0 || h <= 0) return;

      const scale = Math.min(w / this.SCENE_W, h / this.SCENE_H);
      const offsetX = (w - this.SCENE_W * scale) * 0.5;
      const offsetY = h - this.SCENE_H * scale;
      const pal = this.getPaletteColors();

      ctx.clearRect(0, 0, w, h);
      ctx.save();
      ctx.translate(offsetX, offsetY);
      ctx.scale(scale, scale);
      ctx.beginPath();
      ctx.rect(0, 0, this.SCENE_W, this.SCENE_H);
      ctx.clip();

      // 1. Weather FX behind car
      this.drawWeatherFx(ctx, pal);

      // 2. 4-layer 9.5x road parallax & wet sheen
      this.drawRoad(ctx, pal);

      // 3. Ground & tire contact shadows
      this.drawGroundShadows(ctx, pal);

      // Micro-suspension bounce & rear-squat pitch
      const isMoving = this.currentSpeed > 0.1 && !this.reducedMotion;
      const speedRatio = Math.min(1, Math.max(0, this.currentSpeed / this.MAX_SPEED_KMH));
      const bounceY = isMoving
        ? (Math.sin(this.bouncePhase) * 0.72 + Math.sin(this.bouncePhase * 2.35) * 0.28) * Math.min(1.18, 0.4 + speedRatio * 0.78)
        : 0;
      const pitchDeg = isMoving ? -speedRatio * 0.75 : 0;

      // 4. Dark wheel-well backing arches
      ctx.fillStyle = '#101418';
      const archR = this.wheelRadius * 1.07;
      for (const cx of [this.rearWheelCx, this.frontWheelCx]) {
        ctx.beginPath();
        ctx.arc(cx, this.wheelCy, archR, (168 * Math.PI) / 180, (372 * Math.PI) / 180);
        ctx.closePath();
        ctx.fill();
      }

      // 5. Nissan March (K13) studio body bitmap + night headlight/taillight glow
      const lightsOn = this.isDark;
      ctx.save();
      ctx.translate(0, bounceY);
      if (pitchDeg !== 0) {
        ctx.translate(this.CAR_LEFT + this.CAR_DRAW_W * 0.5, this.wheelCy);
        ctx.rotate((pitchDeg * Math.PI) / 180);
        ctx.translate(-(this.CAR_LEFT + this.CAR_DRAW_W * 0.5), -this.wheelCy);
      }

      if (this.carReady) {
        ctx.drawImage(this.carImg, this.CAR_LEFT, this.carTop, this.CAR_DRAW_W, this.carDrawH);
      }

      if (lightsOn) {
        this.drawHeadlightsAndTaillight(ctx);
      }
      ctx.restore();

      if (lightsOn) {
        this.drawRoadLightSpills(ctx);
      }

      // 6. Zero-slip hollow tires + stationary rotors/calipers + rotating spokes
      this.drawWheelAssembly(ctx, this.rearWheelCx, this.wheelCy, false);
      this.drawWheelAssembly(ctx, this.frontWheelCx, this.wheelCy, true);

      // 7. Aerodynamic slipstream ribbons (>= 25 km/h)
      if (this.currentSpeed >= 25) {
        this.drawSlipstream(ctx, pal);
      }

      ctx.restore();
    }

    drawWeatherFx(ctx, pal) {
      if (this.weather === 'sunny') {
        const pulse = 0.72 + Math.sin(this.sunPulsePhase) * 0.20;
        ctx.fillStyle = `rgba(${pal.sunOuterRgb}, ${(pulse * 0.55).toFixed(3)})`;
        ctx.beginPath();
        ctx.arc(518, 32, 29, 0, Math.PI * 2);
        ctx.fill();

        ctx.fillStyle = `rgba(${pal.sunInnerRgb}, ${(pulse * 0.34).toFixed(3)})`;
        ctx.beginPath();
        ctx.arc(518, 32, 14, 0, Math.PI * 2);
        ctx.fill();
      } else {
        this.drawFlatCloud(ctx, pal.cloudRgb, 40, 18, 68, 16, 22, 10, 0.16);
        this.drawFlatCloud(ctx, pal.cloudRgb, 260, 10, 84, 18, 30, 11, 0.14);
        this.drawFlatCloud(ctx, pal.cloudRgb, 470, 24, 60, 14, 22, 8, 0.12);

        if (this.weather === 'rain') {
          ctx.strokeStyle = `rgba(${pal.rainRgb}, 0.48)`;
          ctx.lineWidth = 1.35;
          ctx.lineCap = 'round';
          const slantDx = -4.5 - this.currentSpeed * 0.14;
          ctx.beginPath();
          for (const drop of this.rainDrops) {
            ctx.moveTo(drop.x, drop.y);
            ctx.lineTo(drop.x + slantDx, drop.y + drop.len);
          }
          ctx.stroke();

          ctx.lineWidth = 1.25;
          for (const sp of this.splashTicks) {
            const halfW = 2 + sp.life * 5.5;
            const alpha = Math.max(0, (1 - sp.life) * 0.40);
            ctx.strokeStyle = `rgba(${pal.rainRgb}, ${alpha.toFixed(3)})`;
            ctx.beginPath();
            ctx.moveTo(sp.x - halfW, this.ROAD_Y);
            ctx.lineTo(sp.x + halfW, this.ROAD_Y);
            ctx.stroke();
          }
        }
      }
    }

    drawFlatCloud(ctx, rgb, baseX, y, w, h, bumpOffsetX, bumpRadius, alpha) {
      const x = (((baseX - this.cloudOffset + 100) % this.CLOUD_WRAP_WIDTH) + this.CLOUD_WRAP_WIDTH) % this.CLOUD_WRAP_WIDTH - 100;
      ctx.fillStyle = `rgba(${rgb}, ${alpha})`;
      this.roundRect(ctx, x, y, w, h, h * 0.5);
      ctx.fill();
      ctx.beginPath();
      ctx.arc(x + bumpOffsetX, y, bumpRadius, 0, Math.PI * 2);
      ctx.fill();
    }

    drawRoad(ctx, pal) {
      const speedRatio = Math.min(1, Math.max(0, this.currentSpeed / this.MAX_SPEED_KMH));

      // 1. Far horizon ticks (0.20x)
      ctx.fillStyle = pal.roadHorizon;
      for (let x = -this.HORIZON_PERIOD - this.horizonOffset; x <= this.SCENE_W + this.HORIZON_PERIOD; x += this.HORIZON_PERIOD) {
        this.roundRect(ctx, x, 146, 1.8, 7, 0.8);
        ctx.fill();
        this.roundRect(ctx, x + 28, 150.5, 14 + speedRatio * 10, 1.5, 0.7);
        ctx.fill();
      }

      ctx.strokeStyle = pal.roadHorizon;
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(0, 157.5);
      ctx.lineTo(this.SCENE_W, 157.5);
      ctx.stroke();

      // 2. Curb posts (0.42x)
      ctx.fillStyle = pal.roadCurb;
      for (let x = -this.CURB_PERIOD - this.curbOffset; x <= this.SCENE_W + this.CURB_PERIOD; x += this.CURB_PERIOD) {
        this.roundRect(ctx, x, 155, 2.6, 9.5, 0.9);
        ctx.fill();
        this.roundRect(ctx, x + 12, 160.5, 24 + speedRatio * 12, 2.1, 1.0);
        ctx.fill();
      }

      // Asphalt plane
      ctx.fillStyle = pal.roadBase;
      ctx.fillRect(0, this.ROAD_Y, this.SCENE_W, this.SCENE_H - this.ROAD_Y);

      if (this.weather === 'rain') {
        ctx.fillStyle = pal.wetRoadSheen;
        ctx.fillRect(0, this.ROAD_Y + 1, this.SCENE_W, 4.5);
      }

      ctx.strokeStyle = pal.roadEdge;
      ctx.lineWidth = 1.1;
      ctx.beginPath();
      ctx.moveTo(0, this.ROAD_Y);
      ctx.lineTo(this.SCENE_W, this.ROAD_Y);
      ctx.stroke();

      // 3. Primary lane dashes (1.0x zero-slip)
      ctx.fillStyle = pal.roadDash;
      const dashLen = 46 + speedRatio * 34;
      for (let x = -this.ROAD_PERIOD - this.roadOffset; x <= this.SCENE_W + this.ROAD_PERIOD; x += this.ROAD_PERIOD) {
        this.roundRect(ctx, x, 170.5, dashLen, 3.4, 1.7);
        ctx.fill();
      }

      // 4. Foreground asphalt texture streaks (1.35x)
      const fgAlpha = pal.roadDashFgAlpha * (0.42 + speedRatio * 0.25);
      ctx.fillStyle = `rgba(${pal.roadDashRgb}, ${fgAlpha.toFixed(3)})`;
      const s1 = 22 + speedRatio * 38;
      const s2 = 16 + speedRatio * 28;
      for (let x = -this.ASPHALT_PERIOD - this.asphaltOffset; x <= this.SCENE_W + this.ASPHALT_PERIOD; x += this.ASPHALT_PERIOD) {
        this.roundRect(ctx, x, 177.8, s1, 1.6, 0.8);
        ctx.fill();
        this.roundRect(ctx, x + 76, 181.4, s2, 1.4, 0.7);
        ctx.fill();
      }
    }

    drawGroundShadows(ctx, pal) {
      ctx.fillStyle = pal.floorShadow;
      ctx.beginPath();
      ctx.ellipse(
        this.CAR_LEFT + this.CAR_DRAW_W * 0.5 + 1,
        this.ROAD_Y + 0.5,
        (this.CAR_DRAW_W - 10) * 0.5,
        6.3,
        0,
        0,
        Math.PI * 2
      );
      ctx.fill();

      ctx.fillStyle = pal.tireShadow;
      for (const cx of [this.rearWheelCx, this.frontWheelCx]) {
        ctx.beginPath();
        ctx.ellipse(cx, this.ROAD_Y + 0.2, 31, 3.7, 0, 0, Math.PI * 2);
        ctx.fill();
      }
    }

    drawHeadlightsAndTaillight(ctx) {
      // Wide headlight beam
      const wideGrad = ctx.createLinearGradient(this.headlightX + 4, this.headlightY + 2, this.SCENE_W, this.headlightY + 18);
      wideGrad.addColorStop(0, 'rgba(255, 244, 214, 0.53)');
      wideGrad.addColorStop(0.54, 'rgba(240, 246, 252, 0.20)');
      wideGrad.addColorStop(1, 'rgba(240, 246, 252, 0)');
      ctx.fillStyle = wideGrad;
      ctx.beginPath();
      ctx.moveTo(this.headlightX + 4, this.headlightY - 7);
      ctx.lineTo(this.SCENE_W, this.headlightY - 34);
      ctx.lineTo(this.SCENE_W, this.ROAD_Y - 2);
      ctx.lineTo(this.headlightX + 1, this.headlightY + 14);
      ctx.closePath();
      ctx.fill();

      // Core headlight beam
      const coreGrad = ctx.createLinearGradient(this.headlightX + 4, this.headlightY, this.SCENE_W - 10, this.headlightY + 14);
      coreGrad.addColorStop(0, 'rgba(255, 247, 223, 0.72)');
      coreGrad.addColorStop(0.46, 'rgba(255, 245, 214, 0.25)');
      coreGrad.addColorStop(1, 'rgba(255, 245, 214, 0)');
      ctx.fillStyle = coreGrad;
      ctx.beginPath();
      ctx.moveTo(this.headlightX + 5, this.headlightY - 4);
      ctx.lineTo(this.SCENE_W - 8, this.headlightY - 16);
      ctx.lineTo(this.SCENE_W - 8, this.headlightY + 34);
      ctx.lineTo(this.headlightX + 3, this.headlightY + 7);
      ctx.closePath();
      ctx.fill();

      // Headlight lens glow
      const lensGrad = ctx.createRadialGradient(this.headlightX, this.headlightY, 0, this.headlightX, this.headlightY, 17);
      lensGrad.addColorStop(0, 'rgba(255, 248, 225, 0.80)');
      lensGrad.addColorStop(0.48, 'rgba(255, 241, 196, 0.34)');
      lensGrad.addColorStop(1, 'rgba(255, 241, 196, 0)');
      ctx.fillStyle = lensGrad;
      ctx.beginPath();
      ctx.arc(this.headlightX, this.headlightY, 17, 0, Math.PI * 2);
      ctx.fill();

      ctx.fillStyle = 'rgba(255, 249, 230, 0.90)';
      ctx.beginPath();
      ctx.arc(this.headlightX + 1.5, this.headlightY + 0.5, 4.2, 0, Math.PI * 2);
      ctx.fill();

      // Ruby taillight halo
      const tailGrad = ctx.createRadialGradient(this.taillightX, this.taillightY, 0, this.taillightX, this.taillightY, 24);
      tailGrad.addColorStop(0, 'rgba(227, 91, 91, 0.84)');
      tailGrad.addColorStop(0.46, 'rgba(235, 134, 134, 0.38)');
      tailGrad.addColorStop(1, 'rgba(235, 134, 134, 0)');
      ctx.fillStyle = tailGrad;
      ctx.beginPath();
      ctx.arc(this.taillightX, this.taillightY, 24, 0, Math.PI * 2);
      ctx.fill();

      ctx.fillStyle = 'rgba(255, 138, 138, 0.80)';
      ctx.beginPath();
      ctx.ellipse(this.taillightX, this.taillightY - 0.5, 3.5, 8.0, 0, 0, Math.PI * 2);
      ctx.fill();
    }

    drawRoadLightSpills(ctx) {
      const headSpill = ctx.createLinearGradient(this.headlightX - 4, this.ROAD_Y, this.SCENE_W, this.ROAD_Y);
      headSpill.addColorStop(0, 'rgba(255, 243, 212, 0)');
      headSpill.addColorStop(0.40, 'rgba(255, 243, 212, 0.26)');
      headSpill.addColorStop(1, 'rgba(255, 243, 212, 0.08)');
      ctx.fillStyle = headSpill;
      ctx.beginPath();
      ctx.ellipse(
        (this.headlightX - 6 + this.SCENE_W) * 0.5,
        this.ROAD_Y + 3.5,
        (this.SCENE_W - (this.headlightX - 6)) * 0.5,
        5.5,
        0,
        0,
        Math.PI * 2
      );
      ctx.fill();

      const tailSpill = ctx.createRadialGradient(this.taillightX - 2, this.ROAD_Y, 0, this.taillightX - 2, this.ROAD_Y, 44);
      tailSpill.addColorStop(0, 'rgba(224, 86, 86, 0.30)');
      tailSpill.addColorStop(0.52, 'rgba(224, 86, 86, 0.12)');
      tailSpill.addColorStop(1, 'rgba(224, 86, 86, 0)');
      ctx.fillStyle = tailSpill;
      ctx.beginPath();
      ctx.ellipse(this.taillightX - 2, this.ROAD_Y + 1.5, 40, 7.5, 0, 0, Math.PI * 2);
      ctx.fill();
    }

    drawWheelAssembly(ctx, cx, cy, isFront) {
      ctx.save();
      ctx.translate(cx, cy);
      ctx.scale(this.wheelScale, this.wheelScale);

      const wheelRad = (this.wheelDeg * Math.PI) / 180;

      // 1. Deep tire backing & inner alloy barrel
      ctx.fillStyle = '#0E1215';
      ctx.beginPath();
      ctx.arc(0, 0, 30.8, 0, Math.PI * 2);
      ctx.fill();

      const barrelGrad = ctx.createRadialGradient(0, 0, 0, 0, 0, 21.2);
      barrelGrad.addColorStop(0, '#1E242A');
      barrelGrad.addColorStop(0.72, '#151A1F');
      barrelGrad.addColorStop(1, '#0E1216');
      ctx.fillStyle = barrelGrad;
      ctx.beginPath();
      ctx.arc(0, 0, 21.2, 0, Math.PI * 2);
      ctx.fill();

      // 2. ROTATING outer hollow tire rubber ring (+wheelDeg clockwise)
      ctx.save();
      ctx.rotate(wheelRad);

      ctx.strokeStyle = '#1D2227';
      ctx.lineWidth = 9.4;
      ctx.beginPath();
      ctx.arc(0, 0, 26.2, 0, Math.PI * 2);
      ctx.stroke();

      ctx.strokeStyle = '#2B3138';
      ctx.lineWidth = 1.2;
      ctx.beginPath();
      ctx.arc(0, 0, 30.4, 0, Math.PI * 2);
      ctx.stroke();

      // Tread notches
      ctx.fillStyle = '#333940';
      for (let i = 0; i < 16; i++) {
        ctx.save();
        ctx.rotate((i * 22.5 * Math.PI) / 180);
        this.roundRect(ctx, -1.25, -30.7, 2.5, 3.1, 0.8);
        ctx.fill();
        ctx.restore();
      }

      // Sidewall marks
      ctx.fillStyle = '#282E35';
      for (let i = 0; i < 8; i++) {
        ctx.save();
        ctx.rotate(((i * 45 + 11) * Math.PI) / 180);
        this.roundRect(ctx, -2.3, -26.5, 4.6, 1.2, 0.55);
        ctx.fill();
        ctx.restore();
      }
      ctx.restore();

      // Non-rotating sidewall sheen
      const swGrad = ctx.createLinearGradient(-27, -27, 27, 27);
      swGrad.addColorStop(0, 'rgba(235, 240, 244, 0.20)');
      swGrad.addColorStop(0.52, 'rgba(235, 240, 244, 0.05)');
      swGrad.addColorStop(1, 'rgba(16, 20, 24, 0.13)');
      ctx.strokeStyle = swGrad;
      ctx.lineWidth = 1.4;
      ctx.beginPath();
      ctx.arc(0, 0, 26.2, 0, Math.PI * 2);
      ctx.stroke();

      // 3. STATIONARY Brake Assembly (NEVER rotates!)
      const rotorGrad = ctx.createRadialGradient(0, 0, 0, 0, 0, 17.4);
      rotorGrad.addColorStop(0, '#353C43');
      rotorGrad.addColorStop(0.42, '#475059');
      rotorGrad.addColorStop(0.48, '#A7B1BA');
      rotorGrad.addColorStop(0.80, '#BCC5CD');
      rotorGrad.addColorStop(1, '#7A848E');
      ctx.fillStyle = rotorGrad;
      ctx.beginPath();
      ctx.arc(0, 0, 17.4, 0, Math.PI * 2);
      ctx.fill();

      ctx.strokeStyle = 'rgba(240, 244, 248, 0.21)';
      ctx.lineWidth = 0.65;
      ctx.beginPath();
      ctx.arc(0, 0, 13.4, 0, Math.PI * 2);
      ctx.stroke();

      // Rotor cross-drilled/slotted vents
      ctx.strokeStyle = 'rgba(28, 34, 40, 0.42)';
      ctx.lineWidth = 0.8;
      ctx.lineCap = 'round';
      ctx.beginPath();
      for (let i = 0; i < 12; i++) {
        const a1 = (i * 30 * Math.PI) / 180;
        const a2 = ((i * 30 + 10) * Math.PI) / 180;
        ctx.moveTo(Math.cos(a1) * 9.6, Math.sin(a1) * 9.6);
        ctx.lineTo(Math.cos(a2) * 15.8, Math.sin(a2) * 15.8);
      }
      ctx.stroke();

      // Rotor center hat
      ctx.fillStyle = '#2A3138';
      ctx.beginPath();
      ctx.arc(0, 0, 7.6, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = 'rgba(220, 228, 234, 0.27)';
      ctx.lineWidth = 0.6;
      ctx.stroke();

      // Stationary sculpted brake caliper
      this.drawCaliper(ctx, isFront);

      // 4. ROTATING Alloy Rim Lip, Spokes, Hub & 4x100 PCD Lugs
      ctx.save();
      ctx.rotate(wheelRad);

      const rimGrad = ctx.createLinearGradient(-22, -22, 22, 22);
      rimGrad.addColorStop(0, '#F0F4F7');
      rimGrad.addColorStop(0.38, '#C8D0D7');
      rimGrad.addColorStop(0.72, '#8B949D');
      rimGrad.addColorStop(1, '#5D666F');

      ctx.strokeStyle = 'rgba(14, 18, 22, 0.72)';
      ctx.lineWidth = 1.0;
      ctx.beginPath();
      ctx.arc(0, 0, 22.5, 0, Math.PI * 2);
      ctx.stroke();

      ctx.strokeStyle = rimGrad;
      ctx.lineWidth = 3.1;
      ctx.beginPath();
      ctx.arc(0, 0, 21.0, 0, Math.PI * 2);
      ctx.stroke();

      ctx.strokeStyle = 'rgba(242, 246, 249, 0.54)';
      ctx.lineWidth = 0.8;
      ctx.beginPath();
      ctx.arc(0, 0, 19.4, 0, Math.PI * 2);
      ctx.stroke();

      this.drawSpokes(ctx, rimGrad);

      // Center hub cap
      ctx.fillStyle = rimGrad;
      ctx.beginPath();
      ctx.arc(0, 0, 6.5, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = '#49525B';
      ctx.lineWidth = 0.7;
      ctx.stroke();

      ctx.fillStyle = '#262C32';
      ctx.beginPath();
      ctx.arc(0, 0, 2.9, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = 'rgba(220, 228, 234, 0.42)';
      ctx.lineWidth = 0.55;
      ctx.beginPath();
      ctx.arc(0, 0, 2.0, 0, Math.PI * 2);
      ctx.stroke();

      // 4x100 PCD lug nuts
      const lugs = [[0, -4.6], [4.6, 0], [0, 4.6], [-4.6, 0]];
      for (const [lx, ly] of lugs) {
        ctx.fillStyle = '#1A2026';
        ctx.beginPath();
        ctx.arc(lx, ly, 1.32, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = '#EBF0F4';
        ctx.beginPath();
        ctx.arc(lx, ly, 0.85, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.restore();

      // 5. High-speed rim motion streaks (>= 50 km/h)
      if (this.currentSpeed >= 50) {
        this.drawWheelMotionStreaks(ctx);
      }

      // 6. Static studio wheel sheen
      const sheenGrad = ctx.createRadialGradient(-8.5, -10.5, 0, -8.5, -10.5, 33.0);
      sheenGrad.addColorStop(0, 'rgba(244, 247, 249, 0.18)');
      sheenGrad.addColorStop(0.56, 'rgba(244, 247, 249, 0)');
      sheenGrad.addColorStop(1, 'rgba(14, 18, 22, 0.15)');
      ctx.fillStyle = sheenGrad;
      ctx.beginPath();
      ctx.arc(0, 0, 22.4, 0, Math.PI * 2);
      ctx.fill();

      ctx.restore();
    }

    drawCaliper(ctx, isFront) {
      const startDeg = isFront ? 198 : 296;
      const sweepDeg = isFront ? 48 : 44;
      const outerR = isFront ? 19.4 : 18.6;
      const innerR = isFront ? 12.2 : 12.0;
      const a0 = (startDeg * Math.PI) / 180;
      const a1 = ((startDeg + sweepDeg) * Math.PI) / 180;

      ctx.beginPath();
      ctx.arc(0, 0, outerR, a0, a1, false);
      ctx.arc(0, 0, innerR, a1, a0, true);
      ctx.closePath();

      ctx.fillStyle = this.CALIPER_HEX[this.caliper] || '#D64545';
      ctx.fill();

      ctx.strokeStyle = 'rgba(239, 244, 248, 0.36)';
      ctx.lineWidth = 1.1;
      ctx.lineCap = 'round';
      ctx.beginPath();
      ctx.arc(
        0,
        0,
        isFront ? 17.8 : 17.2,
        ((startDeg + 6) * Math.PI) / 180,
        ((startDeg + sweepDeg - 6) * Math.PI) / 180
      );
      ctx.stroke();

      ctx.strokeStyle = 'rgba(16, 20, 24, 0.56)';
      ctx.lineWidth = 0.85;
      ctx.beginPath();
      ctx.arc(0, 0, outerR, a0, a1, false);
      ctx.arc(0, 0, innerR, a1, a0, true);
      ctx.closePath();
      ctx.stroke();

      ctx.fillStyle = '#D9E1E7';
      const bolts = isFront
        ? [[-13.68, -7.90, 0.9], [-9.29, -12.78, 0.9]]
        : [[9.36, -11.98, 0.85], [12.89, -8.05, 0.85]];
      for (const [bx, by, br] of bolts) {
        ctx.beginPath();
        ctx.arc(bx, by, br, 0, Math.PI * 2);
        ctx.fill();
      }
    }

    drawRotatedPolys(ctx, angles, polygons) {
      ctx.beginPath();
      for (const deg of angles) {
        const rad = (deg * Math.PI) / 180;
        const c = Math.cos(rad);
        const s = Math.sin(rad);
        for (const pts of polygons) {
          for (let i = 0; i < pts.length; i += 2) {
            const x = pts[i] * c - pts[i + 1] * s;
            const y = pts[i] * s + pts[i + 1] * c;
            if (i === 0) ctx.moveTo(x, y);
            else ctx.lineTo(x, y);
          }
          ctx.closePath();
        }
      }
    }

    drawSpokes(ctx, rimGrad) {
      ctx.fillStyle = rimGrad;
      ctx.strokeStyle = '#4F5861';

      if (this.rim === 'te37') {
        const angles = [0, 60, 120, 180, 240, 300];
        this.drawRotatedPolys(ctx, angles, [[-2.6, -5.0, 2.6, -5.0, 3.7, -19.7, -3.7, -19.7]]);
        ctx.fill();
        ctx.lineWidth = 0.42;
        ctx.stroke();

        this.drawRotatedPolys(ctx, angles, [[-1.1, -6.6, 1.1, -6.6, 1.6, -18.4, -1.6, -18.4]]);
        ctx.fillStyle = 'rgba(244, 247, 249, 0.23)';
        ctx.fill();
      } else if (this.rim === 'rpf1') {
        const angles = [0, 60, 120, 180, 240, 300];
        this.drawRotatedPolys(ctx, angles, [
          [-3.1, -4.8, -1.25, -4.8, -1.8, -19.5, -3.6, -19.5],
          [1.25, -4.8, 3.1, -4.8, 3.6, -19.5, 1.8, -19.5]
        ]);
        ctx.fill();
        ctx.lineWidth = 0.32;
        ctx.stroke();

        ctx.strokeStyle = 'rgba(79, 88, 97, 0.48)';
        ctx.lineWidth = 0.65;
        ctx.beginPath();
        ctx.arc(0, 0, 7.8, 0, Math.PI * 2);
        ctx.stroke();
      } else {
        // Work RS II (10-spoke + 20 lip rivets)
        const angles = [0, 36, 72, 108, 144, 180, 216, 252, 288, 324];
        this.drawRotatedPolys(ctx, angles, [[-1.32, -5.0, 1.32, -5.0, 1.68, -19.5, -1.68, -19.5]]);
        ctx.fill();
        ctx.lineWidth = 0.30;
        ctx.stroke();

        ctx.fillStyle = 'rgba(237, 242, 246, 0.80)';
        for (let i = 0; i < 20; i++) {
          const a = (i * 18 * Math.PI) / 180;
          ctx.beginPath();
          ctx.arc(Math.cos(a) * 19.9, Math.sin(a) * 19.9, 0.52, 0, Math.PI * 2);
          ctx.fill();
        }
      }
    }

    drawWheelMotionStreaks(ctx) {
      const factor = Math.min(1, Math.max(0, (this.currentSpeed - 50) / 110));
      const sweepRad = ((34 + factor * 58) * Math.PI) / 180;
      const baseRad = (((this.wheelDeg * 1.35) % 360) * Math.PI) / 180;

      ctx.lineCap = 'round';
      ctx.strokeStyle = `rgba(240, 244, 248, ${(0.12 + factor * 0.24).toFixed(3)})`;
      ctx.lineWidth = 1.5 + factor * 1.1;
      for (const offset of [0, Math.PI]) {
        ctx.beginPath();
        ctx.arc(0, 0, 16.8, baseRad + offset, baseRad + offset + sweepRad);
        ctx.stroke();
      }

      ctx.strokeStyle = `rgba(216, 224, 231, ${(0.09 + factor * 0.18).toFixed(3)})`;
      ctx.lineWidth = 1.1 + factor * 0.75;
      for (const offset of [(75 * Math.PI) / 180, (255 * Math.PI) / 180]) {
        ctx.beginPath();
        ctx.arc(0, 0, 12.0, baseRad + offset, baseRad + offset + sweepRad * 0.85);
        ctx.stroke();
      }
    }

    drawSlipstream(ctx, pal) {
      const intensity = Math.min(1, Math.max(0, (this.currentSpeed - 25) / 85));
      const speedBoost = Math.min(1, Math.max(0, (this.currentSpeed - 60) / 100));
      const lenScale = 1 + intensity * 0.65 + speedBoost * 0.45;

      const streaks = [
        [210, 11, 62 * lenScale, 1.25, 0.28 + intensity * 0.34],
        [420, 24, 76 * lenScale, 1.15, 0.22 + intensity * 0.30],
        [95, 38, 52 * lenScale, 1.05, 0.20 + intensity * 0.26]
      ];
      if (this.currentSpeed >= 60) {
        streaks.push([320, 52, 68 * lenScale, 1.0, 0.16 + speedBoost * 0.24]);
        streaks.push([510, 150, 58 * lenScale, 1.1, 0.14 + speedBoost * 0.22]);
      }

      ctx.lineCap = 'round';
      for (const [baseX, y, len, lw, alpha] of streaks) {
        const x = (((baseX - this.airOffset + 120) % this.AIR_WRAP_WIDTH) + this.AIR_WRAP_WIDTH) % this.AIR_WRAP_WIDTH - 120;
        ctx.strokeStyle = `rgba(${pal.airflowRgb}, ${alpha.toFixed(3)})`;
        ctx.lineWidth = lw;
        ctx.beginPath();
        ctx.moveTo(x, y);
        ctx.lineTo(x + len, y);
        ctx.stroke();
      }

      const t1 = (this.slipOffset % this.SLIP_PERIOD) / this.SLIP_PERIOD;
      const fade1 = Math.sin(t1 * Math.PI);
      const alpha1 = (0.16 + intensity * 0.30 + speedBoost * 0.16) * fade1;
      if (alpha1 > 0.01) {
        ctx.save();
        ctx.translate(-t1 * 34, 0);
        ctx.strokeStyle = `rgba(${pal.airflowRgb}, ${alpha1.toFixed(3)})`;
        ctx.lineWidth = 1.25 + speedBoost * 0.55;
        ctx.beginPath();
        ctx.moveTo(462, 84);
        ctx.bezierCurveTo(408, 60, 344, 30, 274, 24);
        ctx.bezierCurveTo(214, 20, 162, 32, 118, 44);
        ctx.stroke();
        ctx.restore();
      }

      if (this.currentSpeed >= 50) {
        const t2 = (t1 + 0.5) % 1;
        const fade2 = Math.sin(t2 * Math.PI);
        const alpha2 = (0.12 + speedBoost * 0.28) * fade2;
        if (alpha2 > 0.01) {
          ctx.save();
          ctx.translate(-t2 * 38, 0);
          ctx.strokeStyle = `rgba(${pal.airflowRgb}, ${alpha2.toFixed(3)})`;
          ctx.lineWidth = 1.05 + speedBoost * 0.45;
          ctx.beginPath();
          ctx.moveTo(476, 102);
          ctx.bezierCurveTo(436, 72, 372, 44, 300, 30);
          ctx.bezierCurveTo(238, 18, 178, 28, 132, 40);
          ctx.stroke();
          ctx.restore();
        }
      }
    }
  }

  const marchSim = new MarchPhysicsCanvas(document.getElementById('march-canvas'));

  // ------------------------------------------------------------------------
  // 4. Wire Interactive Controls
  // ------------------------------------------------------------------------
  paletteBtns.forEach((btn) => {
    btn.addEventListener('click', () => applyPalette(btn.dataset.paletteBtn));
  });

  themeToggleBtn.addEventListener('click', () => {
    applyTheme(state.theme === 'dark' ? 'light' : 'dark', true);
  });

  langToggleBtn.addEventListener('click', () => {
    applyLanguage(state.lang === 'en' ? 'id' : 'en');
  });

  tabBtns.forEach((btn) => {
    btn.addEventListener('click', () => selectPreviewTab(btn.dataset.tab));
  });

  function updateSpeedUI(val) {
    state.speedKmh = val;
    speedSlider.value = String(val);
    speedPresetBtns.forEach((b) => {
      b.classList.toggle('is-active', Number(b.dataset.speedPreset) === val);
    });
    updatePlaygroundNotes();
    marchSim.setSpeed(val);
  }

  speedSlider.addEventListener('input', (e) => {
    updateSpeedUI(Number(e.target.value));
  });

  speedPresetBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      updateSpeedUI(Number(btn.dataset.speedPreset));
    });
  });

  rimBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      state.rim = btn.dataset.rim;
      rimBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      updatePlaygroundNotes();
      marchSim.setRim(state.rim);
    });
  });

  caliperBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      state.caliper = btn.dataset.caliper;
      caliperBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      marchSim.setCaliper(state.caliper);
    });
  });

  weatherBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      state.weather = btn.dataset.weatherBtn;
      weatherBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      updatePlaygroundNotes();
      marchSim.setWeather(state.weather);
    });
  });

  function setCabinHand(hand) {
    state.hand = hand;
    blueprintFrame.setAttribute('data-hand', hand);
    bpVolSide.textContent = hand.toUpperCase();
    btnRhd.classList.toggle('is-active', hand === 'rhd');
    btnRhd.setAttribute('aria-pressed', String(hand === 'rhd'));
    btnLhd.classList.toggle('is-active', hand === 'lhd');
    btnLhd.setAttribute('aria-pressed', String(hand === 'lhd'));
  }

  btnRhd.addEventListener('click', () => setCabinHand('rhd'));
  btnLhd.addEventListener('click', () => setCabinHand('lhd'));

  // Copy Wi-Fi ADB commands
  let copyTimer = null;
  copyAdbBtn.addEventListener('click', async () => {
    const text = adbSnippetEl.textContent.trim();
    try {
      await navigator.clipboard.writeText(text);
    } catch (_) {
      const area = document.createElement('textarea');
      area.value = text;
      area.style.position = 'fixed';
      area.style.opacity = '0';
      document.body.appendChild(area);
      area.select();
      document.execCommand('copy');
      document.body.removeChild(area);
    }
    copyAdbBtn.classList.add('is-copied');
    copyAdbLabel.textContent = t('adb_copied');
    clearTimeout(copyTimer);
    copyTimer = setTimeout(() => {
      copyAdbBtn.classList.remove('is-copied');
      copyAdbLabel.textContent = t('adb_copy');
    }, 2000);
  });

  // Initial sync from state/URL params
  applyPalette(state.palette);
  applyTheme(state.theme, false);
  selectPreviewTab(state.activeTab);
  applyLanguage(state.lang);
  updateSpeedUI(state.speedKmh);

  // Sync rim/caliper/weather chip UI with URL params if provided
  rimBtns.forEach((b) => {
    const active = b.dataset.rim === state.rim;
    b.classList.toggle('is-active', active);
    b.setAttribute('aria-pressed', String(active));
  });
  caliperBtns.forEach((b) => {
    const active = b.dataset.caliper === state.caliper;
    b.classList.toggle('is-active', active);
    b.setAttribute('aria-pressed', String(active));
  });
  weatherBtns.forEach((b) => {
    const active = b.dataset.weatherBtn === state.weather;
    b.classList.toggle('is-active', active);
    b.setAttribute('aria-pressed', String(active));
  });
  updatePlaygroundNotes();

  // Ensure initial hash or ?section= lands cleanly without smooth-scroll lag
  const initialSectionId = params.get('section') || (window.location.hash ? window.location.hash.slice(1) : '');
  if (initialSectionId) {
    const target = document.getElementById(initialSectionId);
    if (target) {
      requestAnimationFrame(() => {
        target.scrollIntoView({ behavior: 'instant', block: 'start' });
      });
    }
  }
})();
