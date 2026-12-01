#!/bin/bash
# 把設定推到 Android 同文（/sdcard/rime），用法：./install-android.sh <adb 序號>；推完要在同文按「部署」
set -e
cd "$(dirname "$0")"
S=${1:?要給 adb 序號}
adb -s "$S" push shared/*.yaml android/*.yaml /sdcard/rime/
echo "已推上手機，請在同文按「部署」"
