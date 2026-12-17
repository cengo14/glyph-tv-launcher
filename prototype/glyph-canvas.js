/* ==========================================================================
   GLYPH MATRIX CANVAS ENGINE
   True circular LED dot-matrix rendering for Clock, Seconds, Weather Disc,
   Launch Ring & OLED Burn-In-Safe Screensaver.
   ========================================================================== */

(function (global) {
  "use strict";

  // 5x7 crisp dot-matrix digit bitmaps (Nothing NDot-inspired rounded proportions)
  const DIGITS_5X7 = {
    "0": [
      "01110",
      "10001",
      "10011",
      "10101",
      "11001",
      "10001",
      "01110",
    ],
    "1": [
      "00100",
      "01100",
      "00100",
      "00100",
      "00100",
      "00100",
      "01110",
    ],
    "2": [
      "01110",
      "10001",
      "00001",
      "00110",
      "01000",
      "10000",
      "11111",
    ],
    "3": [
      "01110",
      "10001",
      "00001",
      "00110",
      "00001",
      "10001",
      "01110",
    ],
    "4": [
      "00010",
      "00110",
      "01010",
      "10010",
      "11111",
      "00010",
      "00010",
    ],
    "5": [
      "11111",
      "10000",
      "11110",
      "00001",
      "00001",
      "10001",
      "01110",
    ],
    "6": [
      "01110",
      "10000",
      "11110",
      "10001",
      "10001",
      "10001",
      "01110",
    ],
    "7": [
      "11111",
      "00001",
      "00010",
      "00100",
      "01000",
      "01000",
      "01000",
    ],
    "8": [
      "01110",
      "10001",
      "10001",
      "01110",
      "10001",
      "10001",
      "01110",
    ],
    "9": [
      "01110",
      "10001",
      "10001",
      "01111",
      "00001",
      "00010",
      "01100",
    ],
    ":": [
      "00",
      "00",
      "10",
      "00",
      "10",
      "00",
      "00",
    ],
  };

  function setupHiDPI(canvas, logicalW, logicalH) {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    if (canvas.width !== logicalW * dpr || canvas.height !== logicalH * dpr) {
      canvas.width = logicalW * dpr;
      canvas.height = logicalH * dpr;
    }
    const ctx = canvas.getContext("2d");
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    return ctx;
  }

  function drawLedDot(ctx, x, y, r, state, brightness = 1) {
    // state: "off" | "dim" | "white" | "red"
    ctx.beginPath();
    ctx.arc(x, y, r, 0, Math.PI * 2);

    if (state === "off") {
      ctx.fillStyle = `rgba(255, 255, 255, ${(0.075 * brightness).toFixed(3)})`;
      ctx.shadowBlur = 0;
      ctx.fill();
      return;
    }

    if (state === "dim") {
      ctx.fillStyle = `rgba(255, 255, 255, ${(0.28 * brightness).toFixed(3)})`;
      ctx.shadowBlur = 0;
      ctx.fill();
      return;
    }

    if (state === "red") {
      ctx.fillStyle = `rgba(215, 25, 33, ${Math.min(1, 0.96 * brightness).toFixed(3)})`;
      ctx.shadowColor = "rgba(215, 25, 33, 0.85)";
      ctx.shadowBlur = r * 2.4 * brightness;
      ctx.fill();
      ctx.shadowBlur = 0;
      return;
    }

    // lit white LED
    ctx.fillStyle = `rgba(246, 246, 250, ${Math.min(1, 0.98 * brightness).toFixed(3)})`;
    ctx.shadowColor = "rgba(255, 255, 255, 0.48)";
    ctx.shadowBlur = r * 1.9 * brightness;
    ctx.fill();
    ctx.shadowBlur = 0;
  }

  /**
   * Renders HH:MM onto a dot-matrix LED grid canvas.
   */
  function renderDotMatrixClock(canvas, dateObj, options = {}) {
    const logicalW = options.width || 660;
    const logicalH = options.height || 190;
    const is12h = Boolean(options.use12h);
    const brightness = options.brightness ?? 1;
    const dimBackground = Boolean(options.screensaver);

    const ctx = setupHiDPI(canvas, logicalW, logicalH);
    ctx.clearRect(0, 0, logicalW, logicalH);

    let hours = dateObj.getHours();
    if (is12h) {
      hours = hours % 12 || 12;
    }
    const hh = String(hours).padStart(2, "0");
    const mm = String(dateObj.getMinutes()).padStart(2, "0");
    const ms = dateObj.getMilliseconds();
    const colonOn = ms < 620;

    // Matrix layout: 5 + 1 + 5 + 1 + 1(colon) + 1 + 5 + 1 + 5 = 25 cols, 7 rows
    // Add 1 col padding left & right + 1 row top & bottom for physical bezel feel
    const innerCols = 25;
    const innerRows = 7;
    const padX = dimBackground ? 0 : 1;
    const padY = dimBackground ? 0 : 1;
    const totalCols = innerCols + padX * 2;
    const totalRows = innerRows + padY * 2;

    const pitch = Math.min(logicalW / (totalCols + 0.6), logicalH / (totalRows + 0.4));
    const gridW = (totalCols - 1) * pitch;
    const gridH = (totalRows - 1) * pitch;
    const startX = (logicalW - gridW) / 2;
    const startY = (logicalH - gridH) / 2;
    const radius = pitch * 0.36;

    // Build lookup map of lit cells
    const litMap = new Map();
    const chars = [
      { ch: hh[0], col: 0 },
      { ch: hh[1], col: 6 },
      { ch: ":", col: 12 },
      { ch: mm[0], col: 14 },
      { ch: mm[1], col: 20 },
    ];

    for (const item of chars) {
      if (item.ch === ":") {
        litMap.set(`12,2`, colonOn ? "red" : "off");
        litMap.set(`12,4`, colonOn ? "red" : "off");
        continue;
      }
      const bmp = DIGITS_5X7[item.ch];
      for (let r = 0; r < 7; r++) {
        for (let c = 0; c < 5; c++) {
          if (bmp[r][c] === "1") {
            litMap.set(`${item.col + c},${r}`, "white");
          }
        }
      }
    }

    for (let r = 0; r < totalRows; r++) {
      for (let c = 0; c < totalCols; c++) {
        const innerC = c - padX;
        const innerR = r - padY;
        const key = `${innerC},${innerR}`;
        const state = litMap.get(key) || "off";
        if (dimBackground && state === "off") continue;
        drawLedDot(ctx, startX + c * pitch, startY + r * pitch, radius, state, brightness);
      }
    }
  }

  /**
   * Renders a 30-LED seconds progress track (2 seconds per LED, active LED pulses red).
   */
  function renderSecondsTrack(canvas, dateObj, brightness = 1) {
    const logicalW = 240;
    const logicalH = 14;
    const ctx = setupHiDPI(canvas, logicalW, logicalH);
    ctx.clearRect(0, 0, logicalW, logicalH);

    const count = 30;
    const sec = dateObj.getSeconds();
    const activeIdx = Math.floor(sec / 2);
    const pad = 6;
    const step = (logicalW - pad * 2) / (count - 1);
    const cy = logicalH / 2;

    for (let i = 0; i < count; i++) {
      let state = "off";
      if (i < activeIdx) state = "dim";
      if (i === activeIdx) state = "red";
      drawLedDot(ctx, pad + i * step, cy, i === activeIdx ? 3.1 : 2.3, state, brightness);
    }
  }

  /**
   * Renders the Nothing Phone (3)-style circular 17x17 Glyph Matrix Weather Disc.
   */
  function renderWeatherDisc(canvas, condition, timeSec, brightness = 1) {
    const size = 196;
    const ctx = setupHiDPI(canvas, size, size);
    ctx.clearRect(0, 0, size, size);

    const N = 17;
    const center = (N - 1) / 2; // 8
    const maxR = 8.15;
    const pad = 14;
    const pitch = (size - pad * 2) / (N - 1);
    const dotR = pitch * 0.34;

    // Prepare 17x17 cell state grid
    const grid = Array.from({ length: N }, () => Array(N).fill("off"));

    const setCell = (x, y, state) => {
      const ix = Math.round(x);
      const iy = Math.round(y);
      if (ix < 0 || ix >= N || iy < 0 || iy >= N) return;
      const dist = Math.hypot(ix - center, iy - center);
      if (dist > maxR) return;
      grid[iy][ix] = state;
    };

    const drawCloud = (ox, oy) => {
      const pts = [
        [-2, 0], [-1, 0], [0, 0], [1, 0], [2, 0], [3, 0],
        [-3, 1], [-2, 1], [-1, 1], [0, 1], [1, 1], [2, 1], [3, 1], [4, 1],
        [-3, 2], [-2, 2], [-1, 2], [0, 2], [1, 2], [2, 2], [3, 2], [4, 2],
        [-1, -1], [0, -1], [1, -1], [2, -1],
      ];
      for (const [dx, dy] of pts) {
        setCell(ox + dx, oy + dy, "white");
      }
    };

    if (condition === "clear") {
      // Sun core + rotating rays + iconic Nothing red heart dot
      for (let y = 0; y < N; y++) {
        for (let x = 0; x < N; x++) {
          const d = Math.hypot(x - center, y - center);
          if (d <= 2.35) {
            setCell(x, y, d <= 1.05 ? "red" : "white");
          }
        }
      }
      const rayCount = 8;
      const baseAngle = timeSec * 0.45;
      for (let i = 0; i < rayCount; i++) {
        const a = baseAngle + (i * Math.PI * 2) / rayCount;
        const pulse = Math.sin(timeSec * 2.4 + i) > -0.2 ? 6.4 : 5.4;
        for (let r = 4.2; r <= pulse; r += 1.05) {
          setCell(center + Math.cos(a) * r, center + Math.sin(a) * r, "white");
        }
      }
    } else if (condition === "partly_cloudy") {
      // Small glowing sun top-left + gently drifting cloud
      const sx = 5;
      const sy = 5;
      for (let dy = -2; dy <= 2; dy++) {
        for (let dx = -2; dx <= 2; dx++) {
          const d = Math.hypot(dx, dy);
          if (d <= 1.1) setCell(sx + dx, sy + dy, "red");
          else if (d <= 2.1) setCell(sx + dx, sy + dy, "white");
        }
      }
      const drift = Math.sin(timeSec * 1.1) * 0.7;
      drawCloud(8.5 + drift, 9.5);
    } else if (condition === "cloudy") {
      const drift1 = Math.sin(timeSec * 0.9) * 0.9;
      const drift2 = Math.cos(timeSec * 0.7) * 0.7;
      // Back dim cloud
      const backPts = [
        [-2, 0], [-1, 0], [0, 0], [1, 0], [2, 0],
        [-3, 1], [-2, 1], [-1, 1], [0, 1], [1, 1], [2, 1], [3, 1],
      ];
      for (const [dx, dy] of backPts) {
        setCell(7 + drift2 + dx, 5 + dy, "dim");
      }
      drawCloud(8.2 + drift1, 9.2);
      setCell(12 + drift1, 8, "red");
    } else if (condition === "rain") {
      drawCloud(7.6, 5.6);
      // Falling raindrop pixels
      const lanes = [5, 7, 9, 11];
      lanes.forEach((lx, idx) => {
        const yPos = 9 + ((timeSec * 5.2 + idx * 1.7) % 6);
        setCell(lx, yPos, idx === 1 ? "red" : "white");
        setCell(lx, yPos - 1.1, "dim");
      });
    } else if (condition === "storm") {
      drawCloud(7.6, 5.2);
      // Flashing lightning bolt
      const flash = Math.sin(timeSec * 7.5) > -0.15;
      const bolt = [
        [9, 8], [8, 9], [7, 10], [8, 10], [9, 10], [8, 11], [7, 12], [6, 13],
      ];
      bolt.forEach(([bx, by], i) => {
        setCell(bx, by, flash ? (i % 2 === 0 ? "red" : "white") : "dim");
      });
    } else if (condition === "snow") {
      drawCloud(7.6, 5.2);
      const flakes = [
        { x: 5, speed: 2.2, phase: 0 },
        { x: 7.5, speed: 1.8, phase: 2.1 },
        { x: 10, speed: 2.5, phase: 1.1 },
        { x: 12, speed: 2.0, phase: 3.4 },
      ];
      flakes.forEach((f, idx) => {
        const y = 9 + ((timeSec * f.speed + f.phase) % 6.2);
        const sway = Math.sin(timeSec * 2 + f.phase) * 0.7;
        setCell(f.x + sway, y, idx === 2 ? "red" : "white");
      });
    } else {
      // night: crisp crescent moon + twinkling stars
      for (let y = 0; y < N; y++) {
        for (let x = 0; x < N; x++) {
          const d1 = Math.hypot(x - 7.8, y - 8.2);
          const d2 = Math.hypot(x - 10.1, y - 7.0);
          if (d1 <= 4.3 && d2 >= 3.6) {
            setCell(x, y, "white");
          }
        }
      }
      const twinkle1 = Math.sin(timeSec * 3.1) > 0;
      const twinkle2 = Math.cos(timeSec * 2.4) > 0;
      setCell(12, 5, twinkle1 ? "red" : "dim");
      setCell(13, 9, twinkle2 ? "white" : "dim");
      setCell(4, 12, twinkle2 ? "white" : "dim");
    }

    // Draw full circular LED matrix
    for (let y = 0; y < N; y++) {
      for (let x = 0; x < N; x++) {
        const dist = Math.hypot(x - center, y - center);
        if (dist > maxR) continue;
        drawLedDot(ctx, pad + x * pitch, pad + y * pitch, dotR, grid[y][x], brightness);
      }
    }
  }

  /**
   * Renders a circular dot-matrix progress ring while launching an app.
   */
  function renderLaunchRing(canvas, progress) {
    const size = 128;
    const ctx = setupHiDPI(canvas, size, size);
    ctx.clearRect(0, 0, size, size);

    const dots = 16;
    const cx = size / 2;
    const cy = size / 2;
    const r = 44;
    const litCount = Math.floor(progress * dots);

    for (let i = 0; i < dots; i++) {
      const angle = -Math.PI / 2 + (i * Math.PI * 2) / dots;
      const x = cx + Math.cos(angle) * r;
      const y = cy + Math.sin(angle) * r;
      let state = "off";
      if (i < litCount) state = "white";
      if (i === litCount) state = "red";
      drawLedDot(ctx, x, y, i === litCount ? 4.4 : 3.4, state, 1);
    }

    // Center pulsing beacon
    drawLedDot(ctx, cx, cy, 4.5, "red", 0.9);
  }

  global.GlyphCanvas = {
    renderDotMatrixClock,
    renderSecondsTrack,
    renderWeatherDisc,
    renderLaunchRing,
  };
})(window);
