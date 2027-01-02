#!/bin/bash
# 把 Mac 正在用的拼音設定包成小狼毫（Windows）要的樣子。用法：pack.sh 輸出夾。只讀 Mac 的設定，不改
# 輸出裡有個人詞庫：只准 Mac 直接傳到使用者自己的筆電，不進 git、不上雲端
set -e; R=~/Library/Rime; O="$1"; [ -n "$O" ] || exit 1; mkdir -p "$O/Rime/sync/mac-studio" "$O/Rime/sync/shared" "$O/fonts"
rsync -a --exclude .git --exclude .github --exclude build --exclude sync --exclude '*.userdb' --exclude 'squirrel*' --exclude user.yaml --exclude installation.yaml --exclude others --exclude AGENTS.md --exclude README.md $R/ "$O/Rime/"
cp $R/sync/mac-studio/rime_ice.userdb.txt "$O/Rime/sync/mac-studio/"; cp $R/sync/shared/custom_phrase.txt "$O/Rime/sync/shared/"
cp "$(dirname "$0")/weasel.custom.yaml" "$O/Rime/"; echo 'installation_id: "win-laptop"' > "$O/Rime/installation.yaml"
cp ~/Library/Fonts/JJSans-Full-*.ttf ~/Projects/Fonts/OFL.txt "$O/fonts/"
