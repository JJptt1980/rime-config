#!/usr/bin/env python3
"""把注音鍵盤要的資料放進 app/src/zhuyin/assets（不進 git，每次打包前跑）。
只拿下面列出的檔案，不碰任何人的片語、收藏夾、打字記錄。
用法：tools/zhuyin-assets.py <rime-config 資料夾> <注音字庫資料夾> <jjsans.ttf>
只重做檔案清單：tools/zhuyin-assets.py --list-only
拼音鍵盤：最前面加 --pinyin，不用給字庫資料夾：tools/zhuyin-assets.py --pinyin <rime-config 資料夾> <jjsans.ttf>"""
import hashlib, json, shutil, subprocess, sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent
main = root / "app/src/main/assets"
PINYIN = "--pinyin" in sys.argv
if PINYIN:
    sys.argv.remove("--pinyin")
out = root / ("app/src/pinyin/assets" if PINYIN else "app/src/zhuyin/assets")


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

conf, font = Path(sys.argv[1]), Path(sys.argv[-1])
shutil.rmtree(out, ignore_errors=True)
shared = out / "shared"
(shared / "fonts").mkdir(parents=True)
name = "pinyin" if PINYIN else "zhuyin"
DICTS = [] if PINYIN else ["bopomofo.schema.yaml", "bopomofo_tw.schema.yaml", "terra_pinyin.dict.yaml", "terra_pinyin.schema.yaml", "zhuyin.yaml"]
for n in DICTS:
    shutil.copy(Path(sys.argv[2]) / n, shared / n)
for n in ["default.custom.yaml", "pinyin_jj.schema.yaml" if PINYIN else "bopomofo_tw.custom.yaml"]:
    shutil.copy(conf / name / n, shared / n)
subprocess.run([sys.executable, conf / name / "build.py", shared / "trime.custom.yaml"], check=True)
shutil.copy(conf / "android/data/predict.db", shared / "predict.db")
shutil.copy(font, shared / "fonts/jjsans.ttf")

if PINYIN:  # 授權全文和來源名單跟著安裝檔走（放在 shared 外面，不會解到手機資料夾）
    lic = out / "licenses"
    lic.mkdir()
    for src, dst in [("LICENSE", "GPL-3.0.txt"), ("app/data/rime/luna-pinyin/LICENSE", "LGPL-3.0-rime.txt"), ("app/data/rime/luna-pinyin/AUTHORS", "rime-luna-pinyin-AUTHORS.txt"),
                     ("app/src/main/jni/librime/LICENSE", "librime-BSD-3-Clause.txt"), ("app/src/zhuyin/OFL.txt", "JJSans-OFL-1.1.txt")]:
        shutil.copy(root / src, lic / dst)
    shutil.copy(conf / name / "授權.md", lic / "SOURCES.md")

write_list()
print("放了", sum(1 for p in out.rglob("*") if p.is_file()), "個檔")
