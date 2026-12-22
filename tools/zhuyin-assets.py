#!/usr/bin/env python3
"""把注音鍵盤要的資料放進 app/src/zhuyin/assets（不進 git，每次打包前跑）。
只拿下面列出的檔案，不碰任何人的片語、收藏夾、打字記錄。
用法：tools/zhuyin-assets.py <rime-config 資料夾> <注音字庫資料夾> <jjsans.ttf>
只重做檔案清單：tools/zhuyin-assets.py --list-only"""
import hashlib, json, shutil, subprocess, sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent
main = root / "app/src/main/assets"
out = root / "app/src/zhuyin/assets"


def write_list():
    """檔案清單：手機照這份解檔，沒列到的檔不會出現在手機上（12-22 漏列轉換檔，語音打出簡體）。"""
    files = {}
    for base in (main, out):
        for p in sorted((base / "shared").rglob("*")):
            files[p.relative_to(base).as_posix()] = "" if p.is_dir() else hashlib.sha256(p.read_bytes()).hexdigest()
    files["shared"] = ""
    files = dict(sorted(files.items()))
    total = hashlib.sha256(json.dumps(files).encode()).hexdigest()
    (out / "checksums.json").write_text(json.dumps({"sha256": total, "files": files}))


if sys.argv[1:] == ["--list-only"]:  # 每次打包由 build.gradle.kts 自動跑
    write_list()
    sys.exit()

conf, dicts, font = map(Path, sys.argv[1:4])
shutil.rmtree(out, ignore_errors=True)
shared = out / "shared"
(shared / "fonts").mkdir(parents=True)
DICTS = ["bopomofo.schema.yaml", "bopomofo_tw.schema.yaml", "terra_pinyin.dict.yaml", "terra_pinyin.schema.yaml", "zhuyin.yaml"]
for n in DICTS:
    shutil.copy(dicts / n, shared / n)
for n in ["default.custom.yaml", "bopomofo_tw.custom.yaml"]:
    shutil.copy(conf / "zhuyin" / n, shared / n)
subprocess.run([sys.executable, conf / "zhuyin/build.py", shared / "trime.custom.yaml"], check=True)
shutil.copy(conf / "android/data/predict.db", shared / "predict.db")
shutil.copy(font, shared / "fonts/jjsans.ttf")

write_list()
print("放了", sum(1 for p in out.rglob("*") if p.is_file()), "個檔")
