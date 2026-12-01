#!/bin/bash
# 把設定推到 Android 同文（/sdcard/rime），用法：./install-android.sh <adb 序號>；推完要在同文按「部署」（有時要按兩次）
set -e
cd "$(dirname "$0")"
S=${1:?要給 adb 序號}
adb -s "$S" push shared/*.yaml android/*.yaml /sdcard/rime/
# JJSans 字型（使用者自己做的字，完整版，OFL 授權）
F=~/Projects/Fonts/full-original/JJSans-Full-Regular.ttf
[ -f "$F" ] && adb -s "$S" shell mkdir -p /sdcard/rime/fonts && adb -s "$S" push "$F" /sdcard/rime/fonts/jjsans.ttf
echo "已推上手機，請在同文按「部署」"
