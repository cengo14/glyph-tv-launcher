/* ==========================================================================
   GLYPH.TV — Interactive Mi Stick 4K Launcher Prototype Logic
   - Native-feeling D-Pad focus engine (Home / Drawer / Context Menu / Settings)
   - True Long-Press OK (Enter/Space 450ms) + M shortcut
   - Live Open-Meteo Weather (no API key) + Demo Weather Cycle on OK
   - Pin / Unpin / Reorder / Hide apps (persisted in localStorage)
   - Subtle Nothing-style tactile micro-click synth (Web Audio API)
   ========================================================================== */

(function () {
  "use strict";

  const STORAGE_KEY = "glyph_tv_prototype_v1";

  // Crisp minimalist SVG icons designed for monochrome Nothing OS TV tiles
  const ICONS = {
    smarttube: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="5" width="19" height="14" rx="4"/><polygon points="10,9 15.5,12 10,15" fill="currentColor" stroke="none"/><circle cx="18.2" cy="8.2" r="1.3" fill="#d71921" stroke="none"/></svg>`,
    netflix: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6.5 19V5l11 14V5"/></svg>`,
    stremio: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><polygon points="12,3 21,12 12,21 3,12"/><polygon points="10.2,8.8 15.4,12 10.2,15.2" fill="currentColor" stroke="none"/></svg>`,
    spotify: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M7.8 9.7c3-.8 6.4-.6 9 .8"/><path d="M8.5 12.8c2.4-.6 5-.4 7 .7"/><path d="M9.3 15.7c1.8-.4 3.7-.2 5.2.5"/></svg>`,
    prime: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polygon points="9.5,6.5 16.5,11 9.5,15.5" fill="currentColor" stroke="none"/><path d="M5 17.5c4.5 2.5 9.5 2.5 14 0"/></svg>`,
    youtube: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><rect x="2.5" y="5.5" width="19" height="13" rx="3.8"/><polygon points="10,9.2 15.5,12 10,14.8" fill="currentColor" stroke="none"/></svg>`,
    disney: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M4 11.5c3.5-4.5 12.5-5.5 16-1"/><path d="M8 14.5h5.2a3.5 3.5 0 0 1 0 7H8v-7Z" transform="translate(0,-3)"/><path d="M18.5 6.5v3M17 8h3"/></svg>`,
    mubi: `<svg viewBox="0 0 24 24" fill="currentColor"><circle cx="6.5" cy="8" r="2.1"/><circle cx="12" cy="8" r="2.1"/><circle cx="17.5" cy="8" r="2.1"/><circle cx="6.5" cy="13.5" r="2.1"/><circle cx="12" cy="13.5" r="2.1"/><circle cx="17.5" cy="13.5" r="2.1"/><circle cx="9.2" cy="18.5" r="2.1"/></svg>`,
    plex: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M8 5l7 7-7 7"/><path d="M12.5 5l7 7-7 7" opacity="0.45"/></svg>`,
    kodi: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><polygon points="12,3 21,12 12,21 3,12"/><path d="M9.5 8.5v7M9.5 12l5-3.5M11.5 10.6L15 15.5" stroke-linecap="round"/></svg>`,
    vlc: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4l4.5 13h-9L12 4Z"/><path d="M5.5 19.5h13"/><path d="M9.5 11.5h5"/></svg>`,
    blutv: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><rect x="3.5" y="5" width="17" height="14" rx="3"/><path d="M8.5 9.5h3.5a1.5 1.5 0 0 1 0 3H8.5v-3Zm0 3H12.5a1.6 1.6 0 0 1 0 3.2H8.5v-3.2Z"/></svg>`,
    twitch: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><path d="M5 4h15v10.5l-4 4h-3.5L9.5 21v-2.5H5V4Z"/><path d="M11 8.5v4M15 8.5v4" stroke-linecap="round"/></svg>`,
    files: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><path d="M3.5 7.5a2 2 0 0 1 2-2h4.2l2 2h6.8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-10Z"/></svg>`,
    bloat: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="4" width="16" height="16" rx="3" stroke-dasharray="3 3"/><path d="M9 9l6 6M15 9l-6 6"/></svg>`,
  };

  const DEFAULT_APPS = [
    { id: "smarttube", name: "SmartTube", pkg: "com.teamsmart.videomanager.tv", icon: "smarttube", accent: "#FF3B30", pinned: true, hidden: false },
    { id: "netflix", name: "Netflix", pkg: "com.netflix.ninja", icon: "netflix", accent: "#E50914", pinned: true, hidden: false },
    { id: "stremio", name: "Stremio", pkg: "com.stremio.one", icon: "stremio", accent: "#8A5AAB", pinned: true, hidden: false },
    { id: "spotify", name: "Spotify", pkg: "com.spotify.tv.android", icon: "spotify", accent: "#1DB954", pinned: true, hidden: false },
    { id: "prime", name: "Prime Video", pkg: "com.amazon.amazonvideo.livingroom", icon: "prime", accent: "#00A8E1", pinned: true, hidden: false },
    { id: "youtube", name: "YouTube", pkg: "com.google.android.youtube.tv", icon: "youtube", accent: "#FF2E2E", pinned: true, hidden: false },
    { id: "disney", name: "Disney+", pkg: "com.disney.disneyplus", icon: "disney", accent: "#3B82F6", pinned: false, hidden: false },
    { id: "mubi", name: "MUBI", pkg: "com.mubi.androidtv", icon: "mubi", accent: "#E5E7EB", pinned: false, hidden: false },
    { id: "plex", name: "Plex", pkg: "com.plexapp.android", icon: "plex", accent: "#E5A00D", pinned: false, hidden: false },
    { id: "kodi", name: "Kodi", pkg: "org.xbmc.kodi", icon: "kodi", accent: "#38BDF8", pinned: false, hidden: false },
    { id: "vlc", name: "VLC Player", pkg: "org.videolan.vlc", icon: "vlc", accent: "#F97316", pinned: false, hidden: false },
    { id: "blutv", name: "BluTV", pkg: "com.blu.tv", icon: "blutv", accent: "#60A5FA", pinned: false, hidden: false },
    { id: "twitch", name: "Twitch", pkg: "tv.twitch.android.app", icon: "twitch", accent: "#A855F7", pinned: false, hidden: false },
    { id: "files", name: "Dosyalar", pkg: "com.lonelycatgames.Xplore", icon: "files", accent: "#FACC15", pinned: false, hidden: false },
    // Pre-hidden stock bloatware examples to demonstrate ad-free/debloated UX
    { id: "patchwall", name: "Xiaomi TV+", pkg: "com.xiaomi.mitv.tvplayer", icon: "bloat", accent: "#71717A", pinned: false, hidden: true },
    { id: "playmovies", name: "Google TV Öneriler", pkg: "com.google.android.videos", icon: "bloat", accent: "#71717A", pinned: false, hidden: true },
  ];

  const CITIES = [
    { name: "İSTANBUL", lat: 41.0082, lon: 28.9784 },
    { name: "ANKARA", lat: 39.9334, lon: 32.8597 },
    { name: "İZMİR", lat: 38.4237, lon: 27.1428 },
    { name: "ANTALYA", lat: 36.8969, lon: 30.7133 },
    { name: "BURSA", lat: 40.1885, lon: 29.061 },
  ];

  const DEMO_WEATHERS = [
    { condition: "partly_cloudy", temp: 14, feels: 12, humidity: 64, wind: 14, desc: "PARÇALI BULUTLU" },
    { condition: "clear", temp: 22, feels: 21, humidity: 42, wind: 9, desc: "AÇIK VE GÜNEŞLİ" },
    { condition: "rain", temp: 11, feels: 9, humidity: 84, wind: 21, desc: "SAĞANAK YAĞIŞLI" },
    { condition: "storm", temp: 13, feels: 10, humidity: 88, wind: 34, desc: "GÖK GÜRÜLTÜLÜ FIRTINA" },
    { condition: "snow", temp: -1, feels: -5, humidity: 78, wind: 16, desc: "KAR YAĞIŞLI" },
    { condition: "night", temp: 9, feels: 7, humidity: 68, wind: 8, desc: "AÇIK GECE" },
  ];

  const DEFAULT_SETTINGS = {
    cityIndex: 0,
    use12h: false,
    theme: "oled", // "oled" | "carbon"
    iconStyle: "mono", // "mono" | "accent"
    ledBrightness: 1.0, // 0.65 | 0.85 | 1.0
    soundEnabled: true,
  };

  // State
  let state = loadState();
  let weatherData = {
    ...DEMO_WEATHERS[0],
    live: false,
    demoIndex: 0,
  };

  // Focus & Modal tracking
  let activeModal = null; // null | "drawer" | "context" | "settings" | "screensaver"
  let homeFocus = { zone: "apps", col: 0 }; // zones: "topbar" | "widgets" | "apps"
  let drawerTab = "active"; // "active" | "hidden"
  let drawerFocus = { section: "grid", index: 0 }; // section: "tabs" | "grid"
  let contextAppId = null;
  let contextIndex = 0;
  let contextReturnModal = null;
  let settingsIndex = 0;

  // Long-press handling
  let enterDownTime = 0;
  let holdTimer = null;
  let holdTriggered = false;
  let holdingTileEl = null;

  // Audio context (lazy initialized on user interaction)
  let audioCtx = null;

  // DOM References
  const $ = (id) => document.getElementById(id);
  const ambientGlow = $("ambientGlow");
  const favoritesRow = $("favoritesRow");
  const favCountEl = $("favCount");
  const focusReadout = $("focusReadout");
  const clockCanvas = $("clockCanvas");
  const secondsCanvas = $("secondsCanvas");
  const weatherCanvas = $("weatherCanvas");
  const screensaverCanvas = $("screensaverCanvas");
  const launchCanvas = $("launchCanvas");
  const dateDisplay = $("dateDisplay");
  const clockModeLabel = $("clockModeLabel");
  const weatherCityEl = $("weatherCity");
  const weatherTempEl = $("weatherTemp");
  const weatherDescEl = $("weatherDesc");
  const weatherFeelsEl = $("weatherFeels");
  const weatherHumidityEl = $("weatherHumidity");
  const weatherWindEl = $("weatherWind");
  const weatherLiveBadge = $("weatherLiveBadge");
  const drawerBackdrop = $("drawerBackdrop");
  const drawerGrid = $("drawerGrid");
  const drawerCount = $("drawerCount");
  const hiddenCount = $("hiddenCount");
  const contextBackdrop = $("contextBackdrop");
  const settingsBackdrop = $("settingsBackdrop");
  const settingsList = $("settingsList");
  const launchOverlay = $("launchOverlay");
  const screensaverOverlay = $("screensaverOverlay");
  const screensaverDrift = $("screensaverDrift");
  const screensaverMeta = $("screensaverMeta");
  const remoteGuide = $("remoteGuide");
  const glyphToast = $("glyphToast");

  let toastTimer = null;
  let screensaverDriftTimer = null;

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return {
          apps: structuredClone(DEFAULT_APPS),
          settings: { ...DEFAULT_SETTINGS },
        };
      }
      const parsed = JSON.parse(raw);
      return {
        apps: Array.isArray(parsed.apps) && parsed.apps.length ? parsed.apps : structuredClone(DEFAULT_APPS),
        settings: { ...DEFAULT_SETTINGS, ...(parsed.settings || {}) },
      };
    } catch {
      return {
        apps: structuredClone(DEFAULT_APPS),
        settings: { ...DEFAULT_SETTINGS },
      };
    }
  }

  function saveState() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // ignore storage errors
    }
  }

  /* --------------------------------------------------------------------------
     Tactile Nothing-OS Micro Click Synthesizer (Zero External Audio Files)
     -------------------------------------------------------------------------- */
  function playTick(type = "move") {
    if (!state.settings.soundEnabled) return;
    try {
      if (!audioCtx) {
        const AudioCtor = window.AudioContext || window.webkitAudioContext;
        if (!AudioCtor) return;
        audioCtx = new AudioCtor();
      }
      if (audioCtx.state === "suspended") {
        audioCtx.resume();
      }
      const now = audioCtx.currentTime;
      const osc = audioCtx.createOscillator();
      const gain = audioCtx.createGain();

      if (type === "move") {
        osc.type = "triangle";
        osc.frequency.setValueAtTime(520, now);
        osc.frequency.exponentialRampToValueAtTime(220, now + 0.022);
        gain.gain.setValueAtTime(0.035, now);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.025);
        osc.connect(gain).connect(audioCtx.destination);
        osc.start(now);
        osc.stop(now + 0.028);
      } else if (type === "select") {
        osc.type = "sine";
        osc.frequency.setValueAtTime(740, now);
        osc.frequency.exponentialRampToValueAtTime(420, now + 0.045);
        gain.gain.setValueAtTime(0.055, now);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.05);
        osc.connect(gain).connect(audioCtx.destination);
        osc.start(now);
        osc.stop(now + 0.055);
      } else if (type === "back") {
        osc.type = "sine";
        osc.frequency.setValueAtTime(310, now);
        osc.frequency.exponentialRampToValueAtTime(170, now + 0.045);
        gain.gain.setValueAtTime(0.045, now);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.05);
        osc.connect(gain).connect(audioCtx.destination);
        osc.start(now);
        osc.stop(now + 0.055);
      }
    } catch {
      // ignore audio restrictions
    }
  }

  function showToast(msg) {
    glyphToast.textContent = msg;
    glyphToast.classList.add("visible");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
      glyphToast.classList.remove("visible");
    }, 2400);
  }

  /* --------------------------------------------------------------------------
     Settings Application
     -------------------------------------------------------------------------- */
  function applyVisualSettings() {
    document.body.dataset.theme = state.settings.theme;
    document.body.dataset.iconStyle = state.settings.iconStyle;
    clockModeLabel.textContent = `${state.settings.use12h ? "12H" : "24H"} · LED MATRIX`;
  }

  /* --------------------------------------------------------------------------
     Live Open-Meteo Weather Fetcher (Zero API Key, Ad-Free)
     -------------------------------------------------------------------------- */
  function mapWmoToCondition(code, isDay) {
    if (code === 0) return isDay ? { c: "clear", d: "AÇIK VE GÜNEŞLİ" } : { c: "night", d: "AÇIK GECE" };
    if ([1, 2].includes(code)) return { c: "partly_cloudy", d: "PARÇALI BULUTLU" };
    if ([3, 45, 48].includes(code)) return { c: "cloudy", d: "ÇOK BULUTLU" };
    if ([51, 53, 55, 61, 63, 65, 80, 81, 82].includes(code)) return { c: "rain", d: "YAĞIŞLI" };
    if ([71, 73, 75, 77, 85, 86].includes(code)) return { c: "snow", d: "KAR YAĞIŞLI" };
    if ([95, 96, 99].includes(code)) return { c: "storm", d: "FIRTINALI" };
    return { c: "partly_cloudy", d: "PARÇALI BULUTLU" };
  }

  async function fetchLiveWeather() {
    const city = CITIES[state.settings.cityIndex] || CITIES[0];
    weatherCityEl.textContent = city.name;
    try {
      const url =
        `https://api.open-meteo.com/v1/forecast?latitude=${city.lat}&longitude=${city.lon}` +
        `&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day&timezone=auto`;
      const ctrl = new AbortController();
      const timeout = setTimeout(() => ctrl.abort(), 4500);
      const res = await fetch(url, { signal: ctrl.signal });
      clearTimeout(timeout);
      if (!res.ok) throw new Error("Weather HTTP error");
      const json = await res.json();
      const cur = json.current;
      const mapped = mapWmoToCondition(cur.weather_code, cur.is_day === 1);

      weatherData = {
        condition: mapped.c,
        desc: mapped.d,
        temp: Math.round(cur.temperature_2m),
        feels: Math.round(cur.apparent_temperature),
        humidity: Math.round(cur.relative_humidity_2m),
        wind: Math.round(cur.wind_speed_10m),
        live: true,
        demoIndex: -1,
      };
      updateWeatherUI();
    } catch {
      weatherData.live = false;
      updateWeatherUI();
    }
  }

  function cycleDemoWeather() {
    const nextIdx = (weatherData.demoIndex + 1) % DEMO_WEATHERS.length;
    const sample = DEMO_WEATHERS[nextIdx];
    weatherData = {
      ...sample,
      live: false,
      demoIndex: nextIdx,
    };
    updateWeatherUI();
    showToast(`GLYPH HAVA ÖNİZLEME: ${sample.desc}`);
  }

  function updateWeatherUI() {
    const city = CITIES[state.settings.cityIndex] || CITIES[0];
    weatherCityEl.textContent = city.name;
    weatherTempEl.textContent = `${weatherData.temp}°`;
    weatherDescEl.textContent = weatherData.desc;
    weatherFeelsEl.textContent = `${weatherData.feels}°`;
    weatherHumidityEl.textContent = `%${weatherData.humidity}`;
    weatherWindEl.textContent = `${weatherData.wind} KM/S`;
    weatherLiveBadge.textContent = weatherData.live ? "CANLI" : "ÖNİZLEME";
    screensaverMeta.textContent = `${city.name} · ${weatherData.temp}° · ÇIKMAK İÇİN HERHANGİ BİR TUŞA BAS`;
  }

  /* --------------------------------------------------------------------------
     Turkish Date Formatting & Main Canvas Animation Loop
     -------------------------------------------------------------------------- */
  const TR_DAYS = ["PAZAR", "PAZARTESİ", "SALI", "ÇARŞAMBA", "PERŞEMBE", "CUMA", "CUMARTESİ"];
  const TR_MONTHS = [
    "OCAK", "ŞUBAT", "MART", "NİSAN", "MAYIS", "HAZİRAN",
    "TEMMUZ", "AĞUSTOS", "EYLÜL", "EKİM", "KASIM", "ARALIK",
  ];

  let lastDateStr = "";
  function startRenderLoop() {
    function frame(ts) {
      const now = new Date();
      const b = state.settings.ledBrightness;

      if (activeModal === "screensaver") {
        window.GlyphCanvas.renderDotMatrixClock(screensaverCanvas, now, {
          width: 520,
          height: 150,
          use12h: state.settings.use12h,
          brightness: 0.72,
          screensaver: true,
        });
      } else {
        window.GlyphCanvas.renderDotMatrixClock(clockCanvas, now, {
          width: 660,
          height: 190,
          use12h: state.settings.use12h,
          brightness: b,
        });
        window.GlyphCanvas.renderSecondsTrack(secondsCanvas, now, b);
        window.GlyphCanvas.renderWeatherDisc(weatherCanvas, weatherData.condition, ts / 1000, b);
      }

      const dStr = `${TR_DAYS[now.getDay()]}, ${now.getDate()} ${TR_MONTHS[now.getMonth()]} ${now.getFullYear()}`;
      if (dStr !== lastDateStr) {
        lastDateStr = dStr;
        dateDisplay.textContent = dStr;
      }

      requestAnimationFrame(frame);
    }
    requestAnimationFrame(frame);
  }

  /* --------------------------------------------------------------------------
     App Lists & Rendering
     -------------------------------------------------------------------------- */
  function getPinnedApps() {
    return state.apps.filter((a) => a.pinned && !a.hidden).slice(0, 6);
  }

  function getDrawerApps() {
    return drawerTab === "active"
      ? state.apps.filter((a) => !a.hidden)
      : state.apps.filter((a) => a.hidden);
  }

  function buildGlyphFrameHTML() {
    return `
      <div class="glyph-frame" aria-hidden="true">
        <span class="gf-seg gf-top"></span>
        <span class="gf-seg gf-right"></span>
        <span class="gf-seg gf-bottom"></span>
        <span class="gf-seg gf-left"></span>
        <span class="gf-beacon"></span>
      </div>
      <div class="hold-bar" aria-hidden="true"></div>
    `;
  }

  function renderFavorites() {
    const pinned = getPinnedApps();
    favCountEl.textContent = String(pinned.length).padStart(2, "0");

    // Adapt grid columns gracefully if fewer than 6 pinned
    const totalSlots = pinned.length + 1;
    favoritesRow.style.setProperty("--dock-cols", String(Math.max(4, totalSlots)));

    favoritesRow.innerHTML = "";

    pinned.forEach((app, idx) => {
      const btn = document.createElement("button");
      btn.className = "app-tile focusable";
      btn.setAttribute("role", "listitem");
      btn.dataset.zone = "apps";
      btn.dataset.col = String(idx);
      btn.dataset.appId = app.id;
      btn.style.setProperty("--app-accent", app.accent);
      btn.innerHTML = `
        ${buildGlyphFrameHTML()}
        <span class="app-index">${String(idx + 1).padStart(2, "0")}</span>
        <div class="app-icon-wrap">${ICONS[app.icon] || ICONS.files}</div>
        <span class="app-name">${app.name}</span>
      `;
      btn.addEventListener("mouseenter", () => {
        if (!activeModal) {
          homeFocus = { zone: "apps", col: idx };
          applyHomeFocus(false);
        }
      });
      btn.addEventListener("click", () => launchApp(app));
      btn.addEventListener("contextmenu", (e) => {
        e.preventDefault();
        openContextMenu(app.id, null);
      });
      favoritesRow.appendChild(btn);
    });

    // Dedicated "TÜMÜ" All Apps Glyph Tile
    const allTile = document.createElement("button");
    allTile.className = "app-tile all-apps-tile focusable";
    allTile.setAttribute("role", "listitem");
    allTile.dataset.zone = "apps";
    allTile.dataset.col = String(pinned.length);
    allTile.dataset.action = "open-drawer";
    allTile.innerHTML = `
      ${buildGlyphFrameHTML()}
      <span class="app-index">++</span>
      <div class="app-icon-wrap">
        <span class="matrix-9-dots" aria-hidden="true">
          <i></i><i></i><i></i><i></i><i></i><i></i><i></i><i></i><i></i>
        </span>
      </div>
      <span class="app-name">Tüm Uygulamalar</span>
    `;
    allTile.addEventListener("mouseenter", () => {
      if (!activeModal) {
        homeFocus = { zone: "apps", col: pinned.length };
        applyHomeFocus(false);
      }
    });
    allTile.addEventListener("click", () => openDrawer());
    favoritesRow.appendChild(allTile);
  }

  /* --------------------------------------------------------------------------
     Home D-Pad Focus Management
     -------------------------------------------------------------------------- */
  function getZoneElements(zone) {
    return Array.from(document.querySelectorAll(`.tv-viewport [data-zone="${zone}"]`));
  }

  function applyHomeFocus(shouldSound = false) {
    document.querySelectorAll(".tv-viewport .is-focused").forEach((el) => el.classList.remove("is-focused"));

    const items = getZoneElements(homeFocus.zone);
    if (!items.length) return;
    homeFocus.col = Math.max(0, Math.min(homeFocus.col, items.length - 1));
    const target = items[homeFocus.col];
    target.classList.add("is-focused");

    // Move subtle ambient glow behind focused element
    const rect = target.getBoundingClientRect();
    ambientGlow.style.left = `${rect.left + rect.width / 2}px`;
    ambientGlow.style.top = `${rect.top + rect.height / 2}px`;

    // Update bottom telemetry readout
    if (homeFocus.zone === "apps") {
      const appId = target.dataset.appId;
      if (appId) {
        const app = state.apps.find((a) => a.id === appId);
        focusReadout.textContent = `SEÇİLİ: ${app.name.toUpperCase()}  //  ${app.pkg}`;
      } else {
        focusReadout.textContent = `SEÇİLİ: TÜM UYGULAMALAR ÇEKMECESİ`;
      }
    } else if (homeFocus.zone === "widgets") {
      focusReadout.textContent =
        homeFocus.col === 0
          ? "SİSTEM SAATİ // OK: 12H-24H DEĞİŞTİR"
          : "GLYPH HAVA DURUMU // OK: ANİMASYON ÖNİZLE · M: CANLI YENİLE";
    } else {
      const label = target.getAttribute("aria-label") || "KONTROL";
      focusReadout.textContent = `DURUM ÇUBUĞU // ${label.toUpperCase()}`;
    }

    if (shouldSound) playTick("move");
  }

  function moveHomeFocus(dir) {
    const zones = ["topbar", "widgets", "apps"];
    const zIdx = zones.indexOf(homeFocus.zone);

    if (dir === "left" || dir === "right") {
      const items = getZoneElements(homeFocus.zone);
      const delta = dir === "right" ? 1 : -1;
      const next = Math.max(0, Math.min(items.length - 1, homeFocus.col + delta));
      if (next !== homeFocus.col) {
        homeFocus.col = next;
        applyHomeFocus(true);
      }
      return;
    }

    if (dir === "up") {
      if (zIdx > 0) {
        const prevZone = zones[zIdx - 1];
        const prevItems = getZoneElements(prevZone);
        const curItems = getZoneElements(homeFocus.zone);
        const ratio = curItems.length > 1 ? homeFocus.col / (curItems.length - 1) : 0;
        homeFocus.zone = prevZone;
        homeFocus.col = Math.round(ratio * (prevItems.length - 1));
        applyHomeFocus(true);
      }
      return;
    }

    if (dir === "down") {
      if (zIdx < zones.length - 1) {
        const nextZone = zones[zIdx + 1];
        const nextItems = getZoneElements(nextZone);
        const curItems = getZoneElements(homeFocus.zone);
        const ratio = curItems.length > 1 ? homeFocus.col / (curItems.length - 1) : 0;
        homeFocus.zone = nextZone;
        homeFocus.col = Math.round(ratio * (nextItems.length - 1));
        applyHomeFocus(true);
      } else {
        // Pressing DOWN from the bottom apps row naturally opens All Apps Drawer
        openDrawer();
      }
    }
  }

  function activateHomeFocused() {
    const items = getZoneElements(homeFocus.zone);
    const el = items[homeFocus.col];
    if (!el) return;

    playTick("select");

    if (homeFocus.zone === "apps") {
      if (el.dataset.action === "open-drawer") {
        openDrawer();
        return;
      }
      const app = state.apps.find((a) => a.id === el.dataset.appId);
      if (app) launchApp(app);
      return;
    }

    if (homeFocus.zone === "widgets") {
      if (el.dataset.action === "clock") {
        state.settings.use12h = !state.settings.use12h;
        saveState();
        applyVisualSettings();
        showToast(`SAAT FORMATI: ${state.settings.use12h ? "12 SAAT" : "24 SAAT"}`);
      } else if (el.dataset.action === "weather") {
        cycleDemoWeather();
      }
      return;
    }

    if (homeFocus.zone === "topbar") {
      const act = el.dataset.action;
      if (act === "settings") openSettings();
      else if (act === "screensaver") openScreensaver();
      else if (act === "wifi") showToast("WI-FI BAĞLI · 5GHz · SİNYAL MÜKEMMEL");
      else if (act === "bluetooth") showToast("MI STICK BLUETOOTH KUMANDA · PİL %86");
    }
  }

  /* --------------------------------------------------------------------------
     App Launch Animation Overlay
     -------------------------------------------------------------------------- */
  let launchAnimId = null;
  function launchApp(app) {
    $("launchTitle").textContent = app.name.toUpperCase();
    $("launchSub").textContent = `${app.pkg} BAŞLATILIYOR...`;
    launchOverlay.hidden = false;

    const start = performance.now();
    const duration = 950;

    function tick(now) {
      const p = Math.min(1, (now - start) / duration);
      window.GlyphCanvas.renderLaunchRing(launchCanvas, p);
      if (p < 1) {
        launchAnimId = requestAnimationFrame(tick);
      } else {
        launchOverlay.hidden = true;
        showToast(`${app.name} açıldı (Android TV Intent simülasyonu)`);
      }
    }
    cancelAnimationFrame(launchAnimId);
    launchAnimId = requestAnimationFrame(tick);
  }

  /* --------------------------------------------------------------------------
     All Apps Drawer
     -------------------------------------------------------------------------- */
  function openDrawer() {
    activeModal = "drawer";
    drawerBackdrop.hidden = false;
    drawerFocus = { section: "grid", index: 0 };
    renderDrawer();
    playTick("select");
  }

  function closeDrawer() {
    drawerBackdrop.hidden = true;
    activeModal = null;
    applyHomeFocus(false);
    playTick("back");
  }

  function renderDrawer() {
    const apps = getDrawerApps();
    const hiddenLen = state.apps.filter((a) => a.hidden).length;
    hiddenCount.textContent = String(hiddenLen);
    drawerCount.textContent = `${apps.length} UYGULAMA`;

    $("tabActive").classList.toggle("active", drawerTab === "active");
    $("tabHidden").classList.toggle("active", drawerTab === "hidden");

    drawerGrid.innerHTML = "";
    if (!apps.length) {
      const empty = document.createElement("div");
      empty.className = "drawer-empty";
      empty.textContent =
        drawerTab === "hidden"
          ? "GİZLENMİŞ UYGULAMA YOK — TERTEMİZ."
          : "AKTİF UYGULAMA BULUNAMADI.";
      drawerGrid.appendChild(empty);
      drawerFocus = { section: "tabs", index: 0 };
    } else {
      apps.forEach((app, idx) => {
        const btn = document.createElement("button");
        btn.className = "app-tile focusable";
        btn.dataset.appId = app.id;
        btn.dataset.drawerIdx = String(idx);
        btn.style.setProperty("--app-accent", app.accent);
        btn.innerHTML = `
          ${buildGlyphFrameHTML()}
          <span class="app-index">${String(idx + 1).padStart(2, "0")}</span>
          ${app.pinned && !app.hidden ? '<span class="pin-badge">FAVORİ</span>' : ""}
          <div class="app-icon-wrap">${ICONS[app.icon] || ICONS.files}</div>
          <span class="app-name">${app.name}</span>
        `;
        btn.addEventListener("mouseenter", () => {
          if (activeModal === "drawer") {
            drawerFocus = { section: "grid", index: idx };
            applyDrawerFocus(false);
          }
        });
        btn.addEventListener("click", () => {
          if (app.hidden) {
            openContextMenu(app.id, "drawer");
          } else {
            closeDrawer();
            launchApp(app);
          }
        });
        btn.addEventListener("contextmenu", (e) => {
          e.preventDefault();
          openContextMenu(app.id, "drawer");
        });
        drawerGrid.appendChild(btn);
      });
    }

    applyDrawerFocus(false);
  }

  function applyDrawerFocus(shouldSound = false) {
    drawerBackdrop.querySelectorAll(".is-focused").forEach((el) => el.classList.remove("is-focused"));

    if (drawerFocus.section === "tabs") {
      const tabs = Array.from(drawerBackdrop.querySelectorAll(".drawer-tab"));
      drawerFocus.index = Math.max(0, Math.min(drawerFocus.index, tabs.length - 1));
      tabs[drawerFocus.index]?.classList.add("is-focused");
    } else {
      const tiles = Array.from(drawerGrid.querySelectorAll(".app-tile"));
      if (!tiles.length) {
        drawerFocus = { section: "tabs", index: 0 };
        applyDrawerFocus(false);
        return;
      }
      drawerFocus.index = Math.max(0, Math.min(drawerFocus.index, tiles.length - 1));
      const tile = tiles[drawerFocus.index];
      tile.classList.add("is-focused");
      tile.scrollIntoView({ block: "nearest", behavior: "smooth" });
    }
    if (shouldSound) playTick("move");
  }

  function moveDrawerFocus(dir) {
    const cols = 5;
    const tabs = Array.from(drawerBackdrop.querySelectorAll(".drawer-tab"));
    const tiles = Array.from(drawerGrid.querySelectorAll(".app-tile"));

    if (drawerFocus.section === "tabs") {
      if (dir === "left" && drawerFocus.index > 0) {
        drawerFocus.index--;
        applyDrawerFocus(true);
      } else if (dir === "right" && drawerFocus.index < tabs.length - 1) {
        drawerFocus.index++;
        applyDrawerFocus(true);
      } else if (dir === "down" && tiles.length) {
        drawerFocus = { section: "grid", index: 0 };
        applyDrawerFocus(true);
      }
      return;
    }

    // Grid navigation
    const idx = drawerFocus.index;
    if (dir === "left" && idx % cols > 0) {
      drawerFocus.index--;
      applyDrawerFocus(true);
    } else if (dir === "right" && idx % cols < cols - 1 && idx + 1 < tiles.length) {
      drawerFocus.index++;
      applyDrawerFocus(true);
    } else if (dir === "down" && idx + cols < tiles.length) {
      drawerFocus.index += cols;
      applyDrawerFocus(true);
    } else if (dir === "up") {
      if (idx - cols >= 0) {
        drawerFocus.index -= cols;
        applyDrawerFocus(true);
      } else {
        drawerFocus = { section: "tabs", index: drawerTab === "active" ? 0 : 1 };
        applyDrawerFocus(true);
      }
    }
  }

  function activateDrawerFocused() {
    if (drawerFocus.section === "tabs") {
      const tabs = Array.from(drawerBackdrop.querySelectorAll(".drawer-tab"));
      const tab = tabs[drawerFocus.index];
      if (!tab) return;
      const mode = tab.dataset.tab;
      if (mode === "close") {
        closeDrawer();
      } else {
        drawerTab = mode;
        playTick("select");
        renderDrawer();
      }
      return;
    }

    const apps = getDrawerApps();
    const app = apps[drawerFocus.index];
    if (!app) return;
    if (app.hidden) {
      openContextMenu(app.id, "drawer");
    } else {
      closeDrawer();
      launchApp(app);
    }
  }

  /* --------------------------------------------------------------------------
     Context Menu (Pin / Unpin / Reorder / Hide / Info)
     -------------------------------------------------------------------------- */
  function openContextMenu(appId, returnModal) {
    const app = state.apps.find((a) => a.id === appId);
    if (!app) return;

    contextAppId = appId;
    contextReturnModal = returnModal;
    activeModal = "context";
    contextIndex = 0;

    $("contextAppIcon").innerHTML = ICONS[app.icon] || ICONS.files;
    $("contextAppName").textContent = app.name;
    $("contextAppPkg").textContent = app.pkg;

    const actions = [];
    const pinnedList = getPinnedApps();
    const pinnedIdx = pinnedList.findIndex((a) => a.id === app.id);

    if (!app.hidden) {
      actions.push({
        id: "toggle-pin",
        label: app.pinned ? "FAVORİDEN ÇIKAR" : "FAVORİLERE SABİTLE",
        tag: app.pinned ? "ANA EKRAN" : "+ EKLE",
      });
      if (app.pinned && pinnedIdx > 0) {
        actions.push({ id: "move-left", label: "SOLA TAŞI", tag: "←" });
      }
      if (app.pinned && pinnedIdx < pinnedList.length - 1) {
        actions.push({ id: "move-right", label: "SAĞA TAŞI", tag: "→" });
      }
      actions.push({
        id: "toggle-hide",
        label: "UYGULAMAYI GİZLE (BLOAT TEMİZLİĞİ)",
        tag: "GİZLE",
        danger: true,
      });
    } else {
      actions.push({
        id: "toggle-hide",
        label: "UYGULAMAYI GERİ GÖSTER",
        tag: "AKTİF ET",
      });
    }

    actions.push({ id: "info", label: "UYGULAMA BİLGİSİ", tag: "APK" });

    const container = $("contextActions");
    container.innerHTML = "";
    actions.forEach((act, idx) => {
      const btn = document.createElement("button");
      btn.className = `context-btn${act.danger ? " danger" : ""}`;
      btn.dataset.act = act.id;
      btn.innerHTML = `<span>${act.label}</span><span class="meta-code">${act.tag}</span>`;
      btn.addEventListener("mouseenter", () => {
        contextIndex = idx;
        applyContextFocus(false);
      });
      btn.addEventListener("click", () => executeContextAction(act.id));
      container.appendChild(btn);
    });

    contextBackdrop.hidden = false;
    applyContextFocus(false);
    playTick("select");
  }

  function closeContextMenu() {
    contextBackdrop.hidden = true;
    activeModal = contextReturnModal;
    if (activeModal === "drawer") {
      renderDrawer();
    } else {
      applyHomeFocus(false);
    }
    playTick("back");
  }

  function applyContextFocus(shouldSound = false) {
    const btns = Array.from(contextBackdrop.querySelectorAll(".context-btn"));
    btns.forEach((b, i) => b.classList.toggle("is-focused", i === contextIndex));
    if (shouldSound) playTick("move");
  }

  function executeContextAction(actionId) {
    const app = state.apps.find((a) => a.id === contextAppId);
    if (!app) return;

    if (actionId === "toggle-pin") {
      if (!app.pinned && getPinnedApps().length >= 6) {
        showToast("EN FAZLA 6 FAVORİ SABİTLENEBİLİR (SADE DOCK)");
        return;
      }
      app.pinned = !app.pinned;
      saveState();
      renderFavorites();
      showToast(app.pinned ? `${app.name} FAVORİLERE SABİTLENDİ` : `${app.name} FAVORİDEN ÇIKARILDI`);
      closeContextMenu();
      return;
    }

    if (actionId === "move-left" || actionId === "move-right") {
      const pinned = getPinnedApps();
      const curIdx = pinned.findIndex((a) => a.id === app.id);
      const swapIdx = actionId === "move-left" ? curIdx - 1 : curIdx + 1;
      if (swapIdx >= 0 && swapIdx < pinned.length) {
        const aIdx = state.apps.findIndex((x) => x.id === pinned[curIdx].id);
        const bIdx = state.apps.findIndex((x) => x.id === pinned[swapIdx].id);
        [state.apps[aIdx], state.apps[bIdx]] = [state.apps[bIdx], state.apps[aIdx]];
        saveState();
        renderFavorites();
        if (!contextReturnModal) homeFocus = { zone: "apps", col: swapIdx };
        showToast(`${app.name} SIRASI GÜNCELLENDİ`);
      }
      closeContextMenu();
      return;
    }

    if (actionId === "toggle-hide") {
      app.hidden = !app.hidden;
      if (app.hidden) app.pinned = false;
      saveState();
      renderFavorites();
      showToast(app.hidden ? `${app.name} GİZLENDİ` : `${app.name} GERİ GÖSTERİLDİ`);
      closeContextMenu();
      return;
    }

    if (actionId === "info") {
      showToast(`${app.name} · ${app.pkg} · REKLAM SERVİSİ YOK`);
      closeContextMenu();
    }
  }

  /* --------------------------------------------------------------------------
     Settings Modal
     -------------------------------------------------------------------------- */
  const SETTINGS_ITEMS = [
    {
      key: "city",
      label: "Hava Durumu Şehri",
      desc: "Open-Meteo ücretsiz canlı konum verisi",
      getValue: () => CITIES[state.settings.cityIndex].name,
      step: (d) => {
        state.settings.cityIndex = (state.settings.cityIndex + d + CITIES.length) % CITIES.length;
        saveState();
        fetchLiveWeather();
      },
    },
    {
      key: "clock",
      label: "Saat Formatı",
      desc: "Dot-Matrix saat görünümü",
      getValue: () => (state.settings.use12h ? "12 SAAT" : "24 SAAT"),
      step: () => {
        state.settings.use12h = !state.settings.use12h;
        saveState();
        applyVisualSettings();
      },
    },
    {
      key: "iconStyle",
      label: "Uygulama İkon Stili",
      desc: "Saf Nothing monokrom veya odakta renkli vurgu",
      getValue: () => (state.settings.iconStyle === "mono" ? "NOTHING MONOKROM" : "ODAKTA RENKLİ"),
      step: () => {
        state.settings.iconStyle = state.settings.iconStyle === "mono" ? "accent" : "mono";
        saveState();
        applyVisualSettings();
      },
    },
    {
      key: "theme",
      label: "Panel Siyahı",
      desc: "OLED TV için saf siyah veya mat karbon yüzey",
      getValue: () => (state.settings.theme === "oled" ? "SAF OLED #000" : "MAT KARBON"),
      step: () => {
        state.settings.theme = state.settings.theme === "oled" ? "carbon" : "oled";
        saveState();
        applyVisualSettings();
      },
    },
    {
      key: "brightness",
      label: "Glyph LED Parlaklığı",
      desc: "Gece izleme konforu için LED yoğunluğu",
      getValue: () => `${Math.round(state.settings.ledBrightness * 100)}%`,
      step: (d) => {
        const levels = [0.65, 0.85, 1.0];
        const idx = levels.indexOf(state.settings.ledBrightness);
        const next = levels[(idx + d + levels.length) % levels.length];
        state.settings.ledBrightness = next;
        saveState();
      },
    },
    {
      key: "sound",
      label: "Kumanda Tık Sesi",
      desc: "D-Pad gezinmesinde hafif mekanik Glyph tıklaması",
      getValue: () => (state.settings.soundEnabled ? "AÇIK" : "KAPALI"),
      step: () => {
        state.settings.soundEnabled = !state.settings.soundEnabled;
        saveState();
      },
    },
  ];

  function openSettings() {
    activeModal = "settings";
    settingsIndex = 0;
    renderSettings();
    settingsBackdrop.hidden = false;
    playTick("select");
  }

  function closeSettings() {
    settingsBackdrop.hidden = true;
    activeModal = null;
    applyHomeFocus(false);
    playTick("back");
  }

  function renderSettings() {
    settingsList.innerHTML = "";
    SETTINGS_ITEMS.forEach((item, idx) => {
      const row = document.createElement("div");
      row.className = `setting-row${idx === settingsIndex ? " is-focused" : ""}`;
      row.innerHTML = `
        <div>
          <div class="setting-label">${item.label}</div>
          <div class="setting-desc">${item.desc}</div>
        </div>
        <div class="setting-value">${item.getValue()}</div>
      `;
      row.addEventListener("mouseenter", () => {
        settingsIndex = idx;
        applySettingsFocus(false);
      });
      row.addEventListener("click", () => {
        item.step(1);
        playTick("select");
        renderSettings();
      });
      settingsList.appendChild(row);
    });
  }

  function applySettingsFocus(shouldSound = false) {
    const rows = Array.from(settingsList.querySelectorAll(".setting-row"));
    rows.forEach((r, i) => r.classList.toggle("is-focused", i === settingsIndex));
    if (shouldSound) playTick("move");
  }

  /* --------------------------------------------------------------------------
     OLED Burn-In Safe Screensaver
     -------------------------------------------------------------------------- */
  function openScreensaver() {
    activeModal = "screensaver";
    screensaverOverlay.hidden = false;
    playTick("select");

    const drift = () => {
      const dx = Math.round((Math.random() - 0.5) * 160);
      const dy = Math.round((Math.random() - 0.5) * 110);
      screensaverDrift.style.transform = `translate(${dx}px, ${dy}px)`;
    };
    drift();
    clearInterval(screensaverDriftTimer);
    screensaverDriftTimer = setInterval(drift, 8000);
  }

  function closeScreensaver() {
    clearInterval(screensaverDriftTimer);
    screensaverOverlay.hidden = true;
    activeModal = null;
    applyHomeFocus(false);
    playTick("back");
  }

  /* --------------------------------------------------------------------------
     Keyboard / Mi Stick D-Pad Event Engine (including True Long-Press Enter)
     -------------------------------------------------------------------------- */
  function getCurrentlyFocusedAppElement() {
    if (!activeModal && homeFocus.zone === "apps") {
      const el = getZoneElements("apps")[homeFocus.col];
      return el && el.dataset.appId ? el : null;
    }
    if (activeModal === "drawer" && drawerFocus.section === "grid") {
      return drawerGrid.querySelectorAll(".app-tile")[drawerFocus.index] || null;
    }
    return null;
  }

  function clearHoldState() {
    clearTimeout(holdTimer);
    holdTimer = null;
    if (holdingTileEl) {
      holdingTileEl.classList.remove("is-holding");
      holdingTileEl = null;
    }
  }

  window.addEventListener("keydown", (e) => {
    // Any key exits screensaver
    if (activeModal === "screensaver") {
      e.preventDefault();
      closeScreensaver();
      return;
    }

    // Remote guide toggle (H)
    if (e.key === "h" || e.key === "H") {
      e.preventDefault();
      remoteGuide.hidden = !remoteGuide.hidden;
      playTick("move");
      return;
    }

    // Screensaver shortcut (S)
    if ((e.key === "s" || e.key === "S") && !activeModal) {
      e.preventDefault();
      openScreensaver();
      return;
    }

    // Context menu shortcut (M)
    if (e.key === "m" || e.key === "M") {
      e.preventDefault();
      if (!activeModal && homeFocus.zone === "widgets" && homeFocus.col === 1) {
        showToast("OPEN-METEO CANLI VERİSİ YENİLENİYOR...");
        fetchLiveWeather();
        return;
      }
      const appEl = getCurrentlyFocusedAppElement();
      if (appEl) {
        openContextMenu(appEl.dataset.appId, activeModal);
      }
      return;
    }

    // Back / Escape
    if (e.key === "Escape" || e.key === "Backspace") {
      e.preventDefault();
      if (activeModal === "context") closeContextMenu();
      else if (activeModal === "drawer") closeDrawer();
      else if (activeModal === "settings") closeSettings();
      else if (!remoteGuide.hidden) remoteGuide.hidden = true;
      return;
    }

    // D-Pad Arrows
    const dirMap = {
      ArrowUp: "up",
      ArrowDown: "down",
      ArrowLeft: "left",
      ArrowRight: "right",
    };

    if (dirMap[e.key]) {
      e.preventDefault();
      const dir = dirMap[e.key];

      if (!activeModal) {
        moveHomeFocus(dir);
      } else if (activeModal === "drawer") {
        moveDrawerFocus(dir);
      } else if (activeModal === "context") {
        const count = contextBackdrop.querySelectorAll(".context-btn").length;
        if (dir === "up" && contextIndex > 0) {
          contextIndex--;
          applyContextFocus(true);
        } else if (dir === "down" && contextIndex < count - 1) {
          contextIndex++;
          applyContextFocus(true);
        }
      } else if (activeModal === "settings") {
        if (dir === "up" && settingsIndex > 0) {
          settingsIndex--;
          applySettingsFocus(true);
        } else if (dir === "down" && settingsIndex < SETTINGS_ITEMS.length - 1) {
          settingsIndex++;
          applySettingsFocus(true);
        } else if (dir === "left" || dir === "right") {
          SETTINGS_ITEMS[settingsIndex].step(dir === "right" ? 1 : -1);
          playTick("select");
          renderSettings();
        }
      }
      return;
    }

    // OK Button (Enter / Space) with True Android TV Long-Press Support
    if (e.key === "Enter" || e.key === " ") {
      e.preventDefault();
      if (e.repeat) return;

      enterDownTime = performance.now();
      holdTriggered = false;

      const appEl = getCurrentlyFocusedAppElement();
      if (appEl && (activeModal === null || activeModal === "drawer")) {
        holdingTileEl = appEl;
        appEl.classList.add("is-holding");
        holdTimer = setTimeout(() => {
          holdTriggered = true;
          clearHoldState();
          openContextMenu(appEl.dataset.appId, activeModal);
        }, 450);
      }
    }
  });

  window.addEventListener("keyup", (e) => {
    if (e.key !== "Enter" && e.key !== " ") return;
    e.preventDefault();

    const wasHeld = holdTriggered;
    clearHoldState();
    if (wasHeld || enterDownTime === 0) {
      enterDownTime = 0;
      return;
    }
    enterDownTime = 0;

    if (!activeModal) {
      activateHomeFocused();
    } else if (activeModal === "drawer") {
      activateDrawerFocused();
    } else if (activeModal === "context") {
      const btn = contextBackdrop.querySelectorAll(".context-btn")[contextIndex];
      if (btn) executeContextAction(btn.dataset.act);
    } else if (activeModal === "settings") {
      SETTINGS_ITEMS[settingsIndex].step(1);
      playTick("select");
      renderSettings();
    }
  });

  /* --------------------------------------------------------------------------
     Mouse Click Wiring for Topbar, Widgets & Overlays
     -------------------------------------------------------------------------- */
  function wireStaticInteractions() {
    document.querySelectorAll(".tv-viewport [data-zone='topbar'], .tv-viewport [data-zone='widgets']").forEach((el) => {
      el.addEventListener("mouseenter", () => {
        if (!activeModal) {
          homeFocus = { zone: el.dataset.zone, col: Number(el.dataset.col) };
          applyHomeFocus(false);
        }
      });
      el.addEventListener("click", () => {
        if (!activeModal) {
          homeFocus = { zone: el.dataset.zone, col: Number(el.dataset.col) };
          applyHomeFocus(false);
          activateHomeFocused();
        }
      });
    });

    $("tabActive").addEventListener("click", () => {
      drawerTab = "active";
      renderDrawer();
    });
    $("tabHidden").addEventListener("click", () => {
      drawerTab = "hidden";
      renderDrawer();
    });
    $("tabCloseDrawer").addEventListener("click", closeDrawer);

    screensaverOverlay.addEventListener("click", closeScreensaver);
    drawerBackdrop.addEventListener("click", (e) => {
      if (e.target === drawerBackdrop) closeDrawer();
    });
    contextBackdrop.addEventListener("click", (e) => {
      if (e.target === contextBackdrop) closeContextMenu();
    });
    settingsBackdrop.addEventListener("click", (e) => {
      if (e.target === settingsBackdrop) closeSettings();
    });
  }

  /* --------------------------------------------------------------------------
     Boot Sequence
     -------------------------------------------------------------------------- */
  function init() {
    applyVisualSettings();
    renderFavorites();
    wireStaticInteractions();
    updateWeatherUI();
    applyHomeFocus(false);
    startRenderLoop();
    fetchLiveWeather();
  }

  init();
})();
