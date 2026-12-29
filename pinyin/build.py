#!/usr/bin/env python3
"""從 android/trime.custom.yaml 產生拼音版鍵盤設定：外觀、大小、長按符號、英文鍵盤、符號頁都照用，
只把中文鍵盤上的小鶴提示拿掉。用法：build.py <輸出檔>"""
import pathlib, re, sys

src = (pathlib.Path(__file__).parent.parent / "android/trime.custom.yaml").read_text()


def once(pat, new, s):
    out, n = re.subn(pat, lambda m: new, s, flags=re.S | re.M)
    if n != 1:
        sys.exit(f"build.py：{pat[:60]} 找到 {n} 處，應該 1 處。android/trime.custom.yaml 改過版面，這裡要跟著改")
    return out


start = src.index('  "preset_keyboards/default": &kb\n')
end = src.index('  "preset_keyboards/english"', start)
# 12-29 使用者「同樣的原則」：版面（等寬、符號在正上方、Mac 圖示）跟雙拼完全一樣，只拿掉字母下面的小鶴提示
body, n = re.subn(r"(click: '[a-z]', label: '[a-z]', label_symbol: ' ', )hint: '[^']*', ", r"\1", src[start:end])
if n != 26:
    sys.exit(f"build.py：字母鍵只認出 {n} 顆，應該 26 顆")
for old, new in (("name: 仿搜狗小鶴", "name: 拼音"), ("hint: '雙拼'", "hint: '拼音'")):
    if body.count(old) != 1:
        sys.exit(f"build.py：{old} 找到 {body.count(old)} 處，應該 1 處")
    body = body.replace(old, new)
src = src[:start] + body + src[end:]
# 繁簡開關：拼音方案叫 zh_hans（開＝簡體），跟小鶴相反（同 zhuyin/build.py）
src = once(r"^  preset_keys/Trad_switch: [^\n]*\n", "  preset_keys/Trad_switch: {toggle: zh_hans, send: SWITCH_CHARSET, states: [繁, 簡]}\n", src)
src = once(r'option_styles: \["簡", "繁"\]', 'option_styles: ["繁", "簡"]', src)
src += '\n  "preset_keyboards/pinyin_jj": *kb\n'
# 候選字欄用注音鍵盤那個矮的高度：打的拼音顯示在輸入框裡，整欄都給候選字
for name, value in (("candidate_text_size", 18), ("candidate_view_height", 35), ("comment_height", 0)):
    src = once(rf"^  style/{name}: [^\n]*\n", f"  style/{name}: {value}\n", src)
pathlib.Path(sys.argv[1]).write_text("# 由 pinyin/build.py 產生，不要直接改\n" + src)
