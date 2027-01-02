# 小狼毫（Windows）：打起來跟 Mac 鼠鬚管一樣
- 版本：小狼毫 0.18.0 正式版，`weasel-0.18.0.0-installer.exe`，sha256 `f2eebdc008df4516a3392fb581885974a1af4a66aef8609bbdc9f7910b9943a8`。靜默安裝 `/S /T`（/T＝台灣繁體）。
- `pack.sh 輸出夾` 產生設定包，放到 `%APPDATA%\Rime`；字型裝 JJ Sans。
- 分兩塊（01-02 使用者要 1 小時內有東西驗）：`install.ps1` 先裝好、能打；`-Words` 再匯入個人詞庫。腳本還沒在 Windows 上跑過。
- 順序：放檔 → `WeaselDeployer /deploy` → `/sync`（匯入個人詞庫）→ 一定要重開 `WeaselServer`，匯入的次序才會生效。
- 驗法：`cand.c` 用同一串按鍵（keys.txt）跑兩份設定，`cmp.py` 比候選字。01-02 在 Mac 上驗：53 題前五個候選全部相同。Windows 上還沒驗。
