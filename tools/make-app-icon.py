#!/usr/bin/env python3
"""把一張正方形滿版圖示（PNG）換成 App 的 launcher icon 各尺寸。
用法：python3 tools/make-app-icon.py 圖.png
- 舊式 mipmap：ic_app_icon.png（方）、ic_app_icon_round.png（圓）
- adaptive icon：背景色取圖的左上角，前景是圖縮成 80/108 置中（圖邊落在遮罩外）
"""
import sys, os
from PIL import Image, ImageDraw
src = Image.open(sys.argv[1]).convert("RGBA")
root = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main")
res = os.path.join(root, "res")
dens = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
for d, k in dens.items():
    n = int(48 * k)
    sq = src.resize((n, n), Image.LANCZOS)
    sq.save(f"{res}/mipmap-{d}/ic_app_icon.png")
    m = Image.new("L", (n * 4, n * 4), 0); ImageDraw.Draw(m).ellipse((0, 0, n * 4 - 1, n * 4 - 1), fill=255)
    rd = sq.copy(); rd.putalpha(m.resize((n, n), Image.LANCZOS)); rd.save(f"{res}/mipmap-{d}/ic_app_icon_round.png")
    fg_n = int(108 * k); inner = int(80 * k)
    fg = Image.new("RGBA", (fg_n, fg_n), (0, 0, 0, 0))
    o = (fg_n - inner) // 2
    fg.paste(src.resize((inner, inner), Image.LANCZOS), (o, o))
    os.makedirs(f"{res}/drawable-{d}", exist_ok=True)
    fg.save(f"{res}/drawable-{d}/ic_app_icon_foreground.png")
src.resize((512, 512), Image.LANCZOS).convert("RGB").save(f"{root}/ic_app_icon-playstore.png")
r, g, b, _ = src.getpixel((4, 4))
print(f"#{r:02X}{g:02X}{b:02X}")
