# GLYPH.TV — Ultra-Lightweight Glyph Matrix Launcher for Android TV & Google TV

![GLYPH.TV Preview](docs/preview.png)

**GLYPH.TV** is a **~150 KB**, ad-free, telemetry-free native Kotlin launcher for **Android TV** and **Google TV** devices (Xiaomi TV Stick 4K, Mi Box S, Chromecast with Google TV, Nvidia Shield TV, Sony/TCL/Philips/Vestel Android TVs, and Android TV boxes), inspired by the **Nothing Phone Glyph Matrix** hardware aesthetic.

**GLYPH.TV**, reklam ve önerilerle cihazı yavaşlatan stok Android TV / Google TV arayüzlerinin yerine geçmek için tasarlanmış, **sadece ~150 KB** boyutunda, tamamen reklamsız, ultra hafif ve Nothing Phone **Glyph Matrix** esintili açık kaynaklı bir TV başlatıcısıdır.

---

## Highlights / Özellikler

- **Ultra-Lightweight Native Kotlin (`~150 KB` APK):** Zero heavy UI frameworks, zero background ad services, ~3 MB Dalvik heap footprint — ideal for 2 GB RAM devices like Xiaomi Mi TV Stick 4K.
- **Dot-Matrix LED Clock:** Hardware-accelerated Canvas 5×7 circular LED clock with unlit dot grid, pulsing Nothing Red colon, Turkish date display, 12H/24H toggle, and 30-LED seconds progress track.
- **Circular Glyph Matrix Weather Disc + 3-Day Forecast:**
  - Powered by [Open-Meteo](https://open-meteo.com/) — completely free, **no API key**, no tracking.
  - Animated circular 17×17 LED weather icons (Sunny, Partly Cloudy, Cloudy, Rain, Storm, Snow, Clear Night).
  - Click `OK` on the Weather widget to open the **3-Day Forecast** panel with daily high/low temps and precipitation probabilities.
  - **Auto Wi-Fi IP Location** + **Manual Global City/District Search** (supports any town/district via Open-Meteo Geocoding).
- **3 Hardware Themes (Live Switch):**
  - `SAF OLED #000` — True OLED pitch black
  - `MAT KARBON` — Deep matte carbon dark
  - `NOTHING AÇIK` — Crisp Nothing OS technical paper light mode with jet-black ink dot-matrix LEDs
- **Animated Glyph LED D-Pad Focus:** Segmented white/black LED focus strips expand smoothly around focused tiles with a pulsing Nothing Red corner beacon, plus strict focus-trapping across all overlays.
- **Flexible App Icons:** Instant switch between **Nothing Monochrome**, **Original Color**, and **Color-on-Focus**.
- **Full Remote App Management:** Long-press `OK` (or press `Menu`) on any app to **Pin/Unpin**, **Reorder (Left/Right)**, **Hide bloatware**, open **App Info/Cache**, or **Uninstall**. Supports both Android TV and sideloaded mobile APKs.
- **Built-in TV System Tools:** Live RAM & internal storage monitor, 1-click background RAM cleaner, local IPv4 display (for ADB), and direct shortcuts to Wi-Fi, Bluetooth/Headphones, Storage, 4K/HDR Display, Developer Options, and Android Settings.
- **OLED Burn-In-Safe Screensaver:** Pure black drifting dot-matrix clock + temperature.

---

## Installation / Kurulum

### Option 1 — Install APK Directly (Easiest)
1. Download [`GLYPH-TV-Launcher.apk`](GLYPH-TV-Launcher.apk) (or from GitHub Releases).
2. Send it to your TV via **LocalSend**, **USB drive**, or **Send Files to TV** and install it.

### Option 2 — Install & Set as Default Home via ADB (Recommended)
1. On your TV: **Settings → Device Preferences → About → Build** (click 7 times to enable Developer Options) → enable **USB Debugging**.
2. Check your TV's local IP under **Settings → Network & Internet**.
3. Run the interactive installer script from macOS/Linux:

```bash
chmod +x scripts/install_adb.sh scripts/restore_stock.sh
./scripts/install_adb.sh 192.168.1.45
```

The script installs `GLYPH-TV-Launcher.apk`, optionally sets **GLYPH.TV** as your default `Home` button launcher (supports both Android TV `com.google.android.tvlauncher` and Google TV `com.google.android.apps.tv.launcherx`), and optionally disables stock ad/telemetry bloatware in a **100% reversible** way.

### Restore Stock Launcher Anytime / Stok Arayüze Geri Dönüş
```bash
./scripts/restore_stock.sh 192.168.1.45
```

---

## Remote Controls / Kumanda Kısayolları

| Button / Tuş | Action / İşlev |
|---|---|
| `D-Pad (↑ ↓ ← →)` | Navigate top bar, widgets, and app dock |
| `↓` (from favorite apps) | Open **All Apps Drawer** (`AKTİF` / `GİZLENENLER`) |
| `OK` on Weather | Open **3-Day Forecast** panel |
| `Long OK` on Weather | Open **City Picker & Search** |
| `OK` on Clock | Toggle `24H` / `12H` format |
| `Long OK` / `Menu` on any App | Pin, Unpin, Reorder, Hide, App Info, Uninstall |
| `OK` on `RAM` badge | Open **System Tools** (RAM Cleaner, Storage, ADB IP, BT/Wi-Fi) |
| `OK` on `UYKU` badge | Start **OLED Screensaver** |

---

## Project Structure / Proje Yapısı

- `android-tv/` — Native Kotlin Android TV project (Gradle + R8 minified release)
- `prototype/` — Interactive browser prototype (open `prototype/index.html` and test with arrow keys)
- `scripts/install_adb.sh` — Universal ADB installer & reversible debloater
- `scripts/restore_stock.sh` — 1-click return to factory stock Android TV / Google TV launcher
- `GLYPH-TV-Launcher.apk` — Prebuilt release APK (`minSdk 24` / Android 7.0+ → Android 15)

## Build from Source / Kaynaktan Derleme

Requires **JDK 17** and **Android SDK (API 36)**.

```bash
# Point to your Android SDK
echo "sdk.dir=/path/to/Android/sdk" > android-tv/local.properties

# Build R8-optimized release APK
gradle -p android-tv assembleRelease
# Output: android-tv/app/build/outputs/apk/release/app-release.apk
```

---

## License

Released under the [MIT License](LICENSE). Free to use, modify, and share.
