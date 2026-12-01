#!/bin/bash
# 把這份設定裝到 Mac 鼠鬚管並重新部署
set -e
cd "$(dirname "$0")"
git pull --rebase -q 2>/dev/null || true
cp shared/*.yaml mac/*.yaml ~/Library/Rime/
"/Library/Input Methods/Squirrel.app/Contents/MacOS/Squirrel" --reload
echo "已更新並重新部署鼠鬚管"
