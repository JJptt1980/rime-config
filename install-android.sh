#!/bin/bash
# 把設定推到 Android 同文（/sdcard/rime），用法：./install-android.sh <adb 序號>；推完要在同文按「部署」（有時要按兩次）
set -e
cd "$(dirname "$0")"
S=${1:?要給 adb 序號}
adb -s "$S" push shared/*.yaml android/*.yaml /sdcard/rime/
# JJSans 字型（使用者自己做的字，完整版，OFL 授權）
F=~/Projects/Fonts/full-original/JJSans-Full-Regular.ttf
[ -f "$F" ] && adb -s "$S" shell mkdir -p /sdcard/rime/fonts && adb -s "$S" push "$F" /sdcard/rime/fonts/jjsans.ttf
# 簡轉繁（台灣用字）字表：霧凇沒附，同文也沒有，從 Mac 鼠鬚管複製（缺了會打不出繁體）
O="/Library/Input Methods/Squirrel.app/Contents/SharedSupport/opencc"
[ -d "$O" ] && (cd "$O" && adb -s "$S" push s2twp.json s2tw.json s2t.json STCharacters.ocd2 STPhrases.ocd2 TWVariants.ocd2 TWPhrases.ocd2 /sdcard/rime/opencc/)
# 聯想詞資料（12-14：rime/librime-predict 的 predict.txt 轉台灣繁體重建，做法見 tools/predict/README.md）
adb -s "$S" push android/data/predict.db /sdcard/rime/predict.db
echo "已推上手機，請在同文按「部署」"
