# rime-config

我自己所有裝置共用的 Rime 輸入法設定：**霧凇拼音 [rime-ice](https://github.com/iDvel/rime-ice)＋台灣繁體輸出**。

| 資料夾 | 用在哪 |
|---|---|
| `shared/` | 每台都一樣（Mac 鼠鬚管、Android 同文 Trime、iPhone 倉輸入法） |
| `mac/` | 只有 Mac 鼠鬚管：外觀排得像搜狗（白底圓角、候選橫排、拼音在上、選中藍底） |
| `android/` | 只有 Android 同文：鍵盤排得像搜狗 26 鍵（字母上滑出數字） |

## 設定內容
- 預設輸出台灣繁體（OpenCC `s2twp`，含台灣用詞）
- 每頁 9 個候選字
- **Enter 直接送出打的英文**（打 `alt` 按 Enter 就是 `alt`），選中文用空白鍵或數字

## 安裝
Mac（先裝好鼠鬚管＋霧凇）：
```bash
git clone https://github.com/JJptt1980/rime-config.git ~/Projects/rime-config && ~/Projects/rime-config/install-mac.sh
```
以後改了設定，再跑一次 `install-mac.sh` 就會拉最新版並重新部署。

使用者詞庫（自己打出來的詞）不放這裡，用 Rime 的「同步」＋Syncthing 在裝置之間同步。

## 同文。改（Android 輸入法 App）

改自 [同文 Trime](https://github.com/osfans/trime)（GPL-3.0）的修改版，原始碼在本專案的 [`tongwen-gai` 分支](https://github.com/JJptt1980/rime-config/tree/tongwen-gai)，改了什麼見該分支的 `README-同文改.md`。歡迎自由修改。
