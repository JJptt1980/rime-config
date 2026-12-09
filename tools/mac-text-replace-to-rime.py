#!/usr/bin/env python3
"""把 Mac「文字替代」轉成 Rime 自訂短語（custom_phrase.txt 給霧凇全拼、custom_phrase_double.txt 給小鶴雙拼）。
內容是私人資料：只寫到輸出資料夾，不進 git。用法：mac-text-replace-to-rime.py <輸出資料夾>"""
import os, sqlite3, sys
out = sys.argv[1]
db = os.path.expanduser("~/Library/KeyboardServices/TextReplacements.db")
rows = sqlite3.connect(f"file:{db}?mode=ro", uri=True).execute(
    "select ZSHORTCUT, ZPHRASE from ZTEXTREPLACEMENTENTRY where ZWASDELETED=0 order by ZSHORTCUT").fetchall()
head = "# Rime table\n# coding: utf-8\n#@/db_name\t{n}\n#@/db_type\ttabledb\n#\n# 由 Mac 文字替代自動產生，不要手改（改 Mac 系統設定的文字替代再重跑）\n#\n"
lines = []
for code, phrase in rows:
    code = (code or "").strip().lower()
    phrase = (phrase or "").replace("\t", " ").replace("\r", "").replace("\n", "\\n")
    if code and phrase and code.isascii() and code.replace("'", "").isalnum():
        lines.append(f"{phrase}\t{code}\t100\n")
for n in ("custom_phrase.txt", "custom_phrase_double.txt"):
    with open(os.path.join(out, n), "w") as f:
        f.write(head.format(n=n) + "".join(lines))
print(f"{len(lines)}/{len(rows)} 筆寫入 {out}")
