#!/bin/bash
# 把鼠鬚管（Squirrel）的 App 圖示和選單列圖示換成「同文。改」的鶴圖示。
# 要管理者密碼（App 在 /Library/Input Methods，屬於系統）。鼠鬚管更新後要再跑一次。
set -e
H="$(cd "$(dirname "$0")" && pwd)"
A="/Library/Input Methods/Squirrel.app"
R="$A/Contents/Resources"
[ -f "$R/Rime.icns.orig" ] || sudo cp "$R/Rime.icns" "$R/Rime.icns.orig"
[ -f "$R/rime.pdf.orig" ] || sudo cp "$R/rime.pdf" "$R/rime.pdf.orig"
sudo cp "$H/Rime.icns" "$R/Rime.icns"
sudo cp "$H/rime.pdf" "$R/rime.pdf"
sudo codesign --force --deep --sign - "$A"
sudo touch "$A"
killall Squirrel 2>/dev/null || true
sleep 1
open "$A"
echo "完成：鼠鬚管圖示已換。選單列沒變的話，切換一次輸入法。"
