#!/usr/bin/env bash
set -euo pipefail

echo "============================================================"
echo "  Mi Stick 4K // Stok Arayüze Geri Dönüş (Restore)"
echo "============================================================"
echo ""

TARGET="${1:-}"
if [[ -n "$TARGET" ]]; then
  [[ "$TARGET" != *:* ]] && TARGET="${TARGET}:5555"
  adb connect "$TARGET"
fi

RESTORE_PKGS=(
  com.google.android.tvlauncher
  com.google.android.apps.tv.launcherx
  com.google.android.leanbacklauncher
  com.google.android.tvrecommendations
  com.mitv.tvhome.atv
  com.mitv.tvhome.michannel
  com.mitv.tvhome.mitvplus
  com.mitv.dream
  com.miui.tv.analytics
  com.xiaomi.statistic
  com.xiaomi.mimusic2
  com.xiaomi.tvqs.overseas
  com.xm.webcontent
  com.google.android.videos
  com.google.android.play.games
  com.google.android.youtube.tvmusic
  com.google.android.feedback
  com.google.android.partnersetup
  com.android.adservices.api
  com.android.tv.feedbackconsent
  com.android.printspooler
)

echo ">> Devre dışı bırakılmış stok paketler geri etkinleştiriliyor..."
for PKG in "${RESTORE_PKGS[@]}"; do
  if adb shell pm list packages "$PKG" 2>/dev/null | grep -q "$PKG"; then
    adb shell pm enable "$PKG" >/dev/null 2>&1 && echo "   + Etkinleştirildi: $PKG" || true
  fi
done

adb shell cmd package set-home-activity com.google.android.tvlauncher/.MainActivity >/dev/null 2>&1 || true

echo ""
echo "[OK] Stok Android TV arayüzü geri yüklendi. Kumandadan Home tuşuna basabilirsiniz."
