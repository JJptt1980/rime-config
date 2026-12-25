#!/bin/bash
# 12-16 使用者：「Mac 上按輸入框，鼠鬚管有時候無法輸入文字，要來回切換一次才可以」，很多時候沒辦法重現 → 一直記錄。
# 記鼠鬚管和系統輸入法框架（InputMethodKit）的事件：Activate／Deactivate Server（點輸入框時有沒有叫醒鼠鬚管）、
# 處理按鍵、錯誤。檔案 ~/Library/Logs/squirrel-diag.log，滿 5MB 換到 .1。不記打出來的內容（系統本身就遮成 <private>）。
# 常駐由看門狗 auto-guard 盯（guard-services.json「鼠鬚管診斷紀錄」），停了會用這支 start 叫起來。
LOG=~/Library/Logs/squirrel-diag.log
if [ "$1" = "start" ]; then
  pgrep -f "squirrel-diag.sh run" >/dev/null && exit 0
  nohup "$0" run >/dev/null 2>&1 &
  exit 0
fi
[ "$1" = "run" ] || { echo "用法：$0 start"; exit 1; }
while true; do
  /usr/bin/log stream --style compact --level info \
    --predicate 'process == "Squirrel" AND NOT (eventMessage CONTAINS "order window") AND NOT (eventMessage CONTAINS "Get attributes for character")' 2>&1 |
  while IFS= read -r line; do
    # 12-25：原本每一行都開一支 stat（一天十幾萬支），改成每 500 行查一次
    n=$((n+1)); if [ $((n % 500)) = 1 ] && [ -f "$LOG" ] && [ "$(stat -f %z "$LOG")" -gt 5000000 ]; then mv -f "$LOG" "$LOG.1"; fi
    printf '%s\n' "$line" >> "$LOG"
  done
  sleep 5
done
