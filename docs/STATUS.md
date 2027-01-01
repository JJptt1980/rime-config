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

## 12-29 23:00 雙拼鍵面 A／B（等使用者選，X200 Pro 沒裝）
- 他要的：符號放字母正上方；字母三排和數字排對齊；全形逗號、句號置中；Enter、退格、Shift 照 Mac 鍵盤的圓角細線；`中/英` 兩字一樣大、深淺對比留著；`!?#` 改 `#+=`；Shift 小 10%。英文鍵盤同步。鍵盤高度不變。
- A＝docs/雙拼鍵面草稿-1229.yaml（鍵寬不動）；B＝docs/雙拼鍵面草稿-1229-B等寬.yaml（字母鍵都 10 寬，第二排左右各空 5，Shift／退格 15）。
- 圖示：Tabler arrow-back（MIT，轉角改小）、Lucide delete／arrow-big-up（ISC），授權寫在各圖檔開頭。Framework7 的圖來自 Apple SF Symbols，不能用。
- 驗過：495 個測試全過；V2126 實拍，B 版逐鍵量，字母離鍵中心 1 像素內、符號離字母至少 16 像素、小字至少 8 像素。數字頁、符號頁的新圖示還沒看過。V2126 設定已還原。
- **已知問題（還沒修）**：引擎還在背景建詞庫時按「部署」再叫出鍵盤，主畫面會卡住 5 秒以上被系統關掉（KeyAction.getLabel 等 exitRime，exitRime 等建詞庫）；21 點多的舊版也發生過。裝新版後先等引擎閒下來再部署。

## 01-01 長按中英鍵切別的鍵盤，角落橘色地球
- 使用者：「長按中英鈕…放一個橘色的地球…一樣的高度，一樣的大小」「重點是高度…我不要後面的又歪掉」。日韓文字庫先不做，用手機現成的。
- KeyView 看到長按標籤是 🌐 就畫地球，跟其他長按符號同一條線；設定在 rime-config（Other_ime），雙拼、拼音、注音三種都會帶到。
- Y21 驗過（第一版）：中、英文鍵盤跟改前逐點比，鍵盤範圍只多地球；長按跳出輸入法選單；he＋Enter 出 he、數字鍵不選字。鍵盤測試 184 題全過。
- 地球第一版 28 點、別的符號約 23 點，已縮小重編（sha256 ba8fbc3f2e30…），Y21 量過 22×23，跟 @ % # 一樣。r 鍵標籤「uan van」改成「uan」（使用者：「覺得就是uan」）。中、英文鍵盤其他鍵都沒移。X200 Pro 還沒裝，裝完要看工具列是不是「繁」。
- X200 Pro 的 vivo 輸入法內建日文（羅馬拼音）、韓文（26 鍵），10:33 按了下載，還沒確認載完。
- 01-01 韻母小字放大（使用者「下面那一排還可以大？」）：KeyFace 讓太寬的小字只收窄、p 的 ie 和 q 的 iu 往旁邊讓開尾巴，Y21 量約大 25%，大字母和上排符號逐鍵量過位置沒變。標籤拿掉 van、ve、vn（按法不變）。對照圖已給他看，X200 Pro 還沒裝。
- 01-01 他問候選字能不能一次兩排（一、這、省）：做得到，用候選列上面顯示打字碼的那條（comment_height 28）放第二排，總高不變。示意圖給他看，還沒寫程式。
- 01-01 兩排候選字已做（使用者「可」）：CandidatePages 算位置、CandidatePageLayoutManager 排；候選列夠高就兩排，一頁只放完整的詞，左右滑一次一頁。字少時一排、位置同原本。字母顯示在鍵盤上方時（preedit 不空）自動退回一排。總高度不變。Y21 驗過：點兩排的字、來回滑、拖動排序、長按選單、第二頁按展開不重複；ime 測試 228 題過。
- 01-01 詞庫加「韌體」（使用者）：共用短語 sync/shared/custom_phrase.txt（renti、rfti，排在人體後面）、台灣詞庫 rime-config-local/tw/extra.txt 權重 20000、語音常用詞。Mac（同版引擎副本）、Y21 真機打得出來；X200 Pro 收到短語後要按一次部署，跟新版一起裝。iPhone 沒有裝我們的輸入法。注意：force-stop 同文會讓系統把預設輸入法換成 Gboard，測完要 ime set 回來。
- 01-01 手機自己辨識時（Mac 不通）照共用資料夾的錯字對照換字（VoiceFix.kt），規則和題目跟 Mac 同一份；沒有檔案就不換。228→230 題全過，還沒裝到任何手機，跟兩排候選字一起裝。
- 01-01 共用短語、錯字對照不用再按「部署」（SharedPull.kt）：鍵盤收起來 3 秒後看外面資料夾那兩個小檔，最多一分鐘一次，比較新、內容不同才抄進來；短語有變就重開引擎（不重建詞庫）。電腦上用引擎副本證實重開就讀得到新詞。手機上剛拖過順序、還沒送出去的不會被蓋掉。235 題全過；**還沒在真手機驗過**。大詞庫（tw.dict）換了仍要部署一次。
- 01-01 15:35 X200 Pro 已裝新版雙拼（地球、兩排候選字、韻母小字、錯字對照、免按部署）＋新設定＋新台灣詞庫；用廣播 com.osfans.trime.debug.action.DEPLOY 在背景部署，不用打開畫面，15:37 建好。讀回：設定、短語、錯字檔跟 Mac 同一份。畫面和高度沒在 X200 Pro 上看過（他在用），Y21 量過沒變。
