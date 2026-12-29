# 同文。改 現況（STATUS）

## 目前進度
- 12-16 手機↔Mac 剪貼簿直傳（取代 vivo 辦公套件那條；使用者：不准再改／重打包 vivo 辦公套件，它只留當備援）
  - 手機端：`data/db/ClipSync.kt`
    - 手機複製：剪貼簿監聽（`ClipboardHelper`）通過過濾後 POST 到 Mac 的 `:8798/clip`（位址放 local.properties 的 mac.host，不進 git）；失敗會排隊（存在 `files/clipsync.queue`），30 秒後重送
    - Mac 複製：手機用長輪詢 `GET /clip?since=N`，拿到就寫進手機剪貼簿
  - 防迴圈：從 Mac 拿來的那筆不會再送回 Mac；Mac 端收到手機送來的那筆，也不會當成 Mac 新複製
  - 防凍結：`data/db/ClipSyncService.kt` 是最低等級通知的前景服務（specialUse），鍵盤第一次跳出來時啟動。12-16 實測發現鍵盤收起後同文會被系統凍結（`do_freezer_trap`），輪詢就停了
  - 通行碼：Mac 放在鑰匙圈（`security find-generic-password -s clip-sync -w`）；手機放在 App 內部的 `files/clipsync.token`，用 `adb run-as com.osfans.trime.debug` 寫入，不進 git
  - 紀錄：手機 `/sdcard/Android/data/com.osfans.trime.debug/files/clipsync.log`
  - Mac 端：`~/Projects/clip-sync/server.py`（獨立 repo）；看門狗清單裡的「手機剪貼簿直傳」負責拉起；「手機剪貼簿」燈（`personal-hub/tools/clip-fix.py`）改看這條管道

## 已定案
- 只傳文字；圖片之後再討論（使用者 12-16：「先把文字做出來吧，圖片我們再想想」）
- 在家、在外都走同一個 Mac 位址（Tailscale 子網）

## 下一步
- 圖片同步（待使用者決定做法）

## 已知問題
- 換新手機或重裝 App 要重寫 `files/clipsync.token`
- `app/src/main/jni/librime-lua-deps` 子模組有本機異動，不要 commit

## 12-29 21:45 雙拼鍵面檢討（還沒定案、X200 Pro 沒裝）
- 使用者要：跟字母一樣的小字拿掉（v 也拿掉）、小字全放下方對齊、q w e t u a 的長按符號右移 1 像素（新設定 key_corner_offset_x，畫面寬 720 的 1 格）。草稿 docs/雙拼鍵面草稿-1229.yaml，他說好才寫進 rime-config。
- 已知：剛部署完，工具列會停在「打字時」的高度（InputBarDelegate.applyBarHeight，V2126 看到一次），推測打一個字就恢復，沒驗。還沒修。

## 12-29 22:00 雙拼鍵面第 3 版（等使用者看，X200 Pro 沒裝）
- 使用者：右上角符號、下方小字各自一樣大、上下對齊、都不碰大字母；Shift 箭頭小 10%（22→19.8）。鍵盤高度不變。
- 做法：鍵盤設定 `key_face_fit: true`，由 `KeyFace.kt` 照字的筆畫邊界算大小和位置，換手機不用改數字。取代上一版的 key_corner_offset_x（已拿掉）。
- 驗過：493 個測試全過；V2126 實拍逐鍵量，符號離大字母最少 25 像素、小字最少 6 像素（p），當機 0。V2126 設定已還原。X200 Pro、Y21 的實際畫面還沒看。
- 草稿 docs/雙拼鍵面草稿-1229.yaml，他說好才寫進 rime-config 並裝 X200 Pro。
