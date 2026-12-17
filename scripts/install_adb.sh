#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
APK_PATH="$ROOT_DIR/GLYPH-TV-Launcher.apk"
if [[ ! -f "$APK_PATH" ]]; then
  APK_PATH="$ROOT_DIR/android-tv/app/build/outputs/apk/release/app-release.apk"
fi
PKG="com.glyphtv.launcher"

echo "============================================================"
echo "  GLYPH.TV // Android TV & Google TV ADB Kurulum Aracı"
echo "============================================================"
echo ""

if ! command -v adb >/dev/null 2>&1; then
  echo "[HATA] 'adb' bulunamadı."
  echo "macOS: brew install android-platform-tools"
  echo "Linux: sudo apt install adb"
  exit 1
fi

if [[ ! -f "$APK_PATH" ]]; then
  echo "[HATA] APK bulunamadı: $APK_PATH"
  exit 1
fi

TARGET="${1:-}"
if [[ -z "$TARGET" ]]; then
  echo "TV cihazınızda Ayarlar -> Cihaz Tercihleri -> Hakkında -> Derleme numarası"
  echo "üzerine 7 kez basıp Geliştirici Seçenekleri'nden 'USB Hata Ayıklama'yı açın."
  echo "Ardından Ayarlar -> Ağ ve İnternet'ten cihazın IP adresine bakın."
  echo ""
  read -r -p "TV IP adresi (ör: 192.168.1.45) [USB ile bağlıysa boş bırak]: " TARGET
fi

ADB_ARGS=()
if [[ -n "$TARGET" ]]; then
  if [[ "$TARGET" != *:* ]]; then
    TARGET="${TARGET}:5555"
  fi
  echo ""
  echo ">> Wi-Fi ADB ile bağlanılıyor: $TARGET"
  adb connect "$TARGET"
  echo ">> TV ekranında 'USB hata ayıklamaya izin verilsin mi?' çıkarsa İZİN VER deyin."
  sleep 2
  ADB_ARGS=(-s "$TARGET")
fi

echo ""
echo ">> Bağlı cihazlar:"
adb devices

echo ""
echo ">> GLYPH.TV APK kuruluyor ($(du -h "$APK_PATH" | awk '{print $1}'))..."
adb "${ADB_ARGS[@]}" install -r -g "$APK_PATH"
echo "[OK] GLYPH.TV kuruldu!"

echo ""
read -r -p "GLYPH.TV varsayılan Ana Ekran (Home tuşu) yapılsın mı? (e/h) [e]: " SET_HOME
SET_HOME="${SET_HOME:-e}"

if [[ "$SET_HOME" == "e" || "$SET_HOME" == "E" ]]; then
  echo ">> Stok Android TV / Google TV launcher geri alınabilir şekilde devre dışı bırakılıyor..."
  for LAUNCHER in \
    com.google.android.tvlauncher \
    com.google.android.apps.tv.launcherx \
    com.google.android.leanbacklauncher \
    com.mitv.tvhome \
    com.mitv.tvhome.atv \
    com.xiaomi.mitv.tvhome
  do
    if adb "${ADB_ARGS[@]}" shell pm list packages "$LAUNCHER" 2>/dev/null | grep -q "$LAUNCHER"; then
      adb "${ADB_ARGS[@]}" shell pm disable-user --user 0 "$LAUNCHER" >/dev/null 2>&1 && echo "   - Devre dışı: $LAUNCHER" || true
    fi
  done
  adb "${ADB_ARGS[@]}" shell cmd package set-home-activity "$PKG/.ui.MainActivity" >/dev/null 2>&1 || true
  echo "[OK] Home tuşu artık direkt GLYPH.TV'yi açacak!"
fi

echo ""
read -r -p "Gereksiz stok reklam / öneri / telemetri paketlerini güvenle gizleyelim mi? (e/h) [h]: " DEBLOAT
DEBLOAT="${DEBLOAT:-h}"

if [[ "$DEBLOAT" == "e" || "$DEBLOAT" == "E" ]]; then
  echo ">> Güvenli temizlik uygulanıyor (tamamen geri alınabilir)..."
  SAFE_BLOAT=(
    com.google.android.tvrecommendations
    com.android.adservices.api
    com.google.android.videos
    com.google.android.play.games
    com.google.android.music
    com.google.android.feedback
    com.google.android.partnersetup
    com.android.tv.feedbackconsent
    com.android.printspooler
    com.mitv.tvhome.michannel
    com.mitv.tvhome.mitvplus
    com.mitv.dream
    com.miui.tv.analytics
    com.xiaomi.statistic
    com.xiaomi.mimusic2
    com.xiaomi.tvqs.overseas
    com.xm.webcontent
  )
  for BPKG in "${SAFE_BLOAT[@]}"; do
    if adb "${ADB_ARGS[@]}" shell pm list packages "$BPKG" 2>/dev/null | grep -q "$BPKG"; then
      adb "${ADB_ARGS[@]}" shell pm disable-user --user 0 "$BPKG" >/dev/null 2>&1 && echo "   - Temizlendi: $BPKG" || true
    fi
  done
  echo "[OK] Temizlik tamamlandı! İstediğiniz zaman scripts/restore_stock.sh ile geri alabilirsiniz."
fi

echo ""
echo ">> GLYPH.TV başlatılıyor..."
adb "${ADB_ARGS[@]}" shell am start -n "$PKG/.ui.MainActivity" >/dev/null 2>&1 || true
echo ""
echo "Tamamdır! Reklamsız ve ultra hafif GLYPH.TV hazır."
