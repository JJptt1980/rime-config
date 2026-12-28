#!/usr/bin/env python3
"""從 android/trime.custom.yaml 產生拼音版鍵盤設定：外觀、大小、長按符號、英文鍵盤、符號頁都照用，
只把中文鍵盤上的小鶴提示拿掉，換成長按符號。用法：build.py <輸出檔>"""
import pathlib, re, sys

src = (pathlib.Path(__file__).parent.parent / "android/trime.custom.yaml").read_text()


def once(pat, new, s):
    out, n = re.subn(pat, lambda m: new, s, flags=re.S | re.M)
    if n != 1:
        sys.exit(f"build.py：{pat[:60]} 找到 {n} 處，應該 1 處。android/trime.custom.yaml 改過版面，這裡要跟著改")
    return out


start = src.index('  "preset_keyboards/default": &kb\n')
end = src.index('  "preset_keyboards/english"', start)
# 長按符號：跟 zhuyin/build.py 一樣，用 functional: true 的鍵＋label_symbol 畫，位置才調得動，貼右上角不壓到字母
SYM_OFF = {"」": (9, -10), "』": (9, -10), "「": (6, -3), "『": (6, -3), "~": (6, -7), "…": (5, -7), "@": (7, -6), "&": (6, -6), "%": (6, -6), "_": (7, -8)}
presets = {}


def commit(c):
    name = f"Py_{ord(c):x}"
    quoted = "'" + c.replace("'", "''") + "'"
    out = "'...'" if c == "…" else quoted
    presets[name] = f"  preset_keys/{name}: {{label: {quoted}, commit: {out}, functional: true}}"
    return name, quoted


NAMED = {"Half_percent": "%", "Half_tilde": "~", "Half_ellipsis": "…", "Half_dollar": "$", "Half_caret": "^", "Half_amp": "&"}
lines, n = [], 0
for line in src[start:end].split("\n"):
    m = re.match(r"^      - \{click: '([a-z])', .*?long_click: ('(?:[^']|'')*'|\w+)", line)
    if m:
        width = re.search(r"width: [\d.]+", line)
        c = NAMED.get(m[2]) or m[2][1:-1].replace("''", "'")
        key, quoted = commit(c)
        x, y = SYM_OFF.get(c, (7, -6))
        lines.append(
            f"      - {{click: '{m[1]}', label_symbol: {quoted}, long_click: {key}, swipe_up: {key}, symbol_text_size: 9, "
            f"key_symbol_offset_x: {x}, key_symbol_offset_y: {y}{', ' + width[0] if width else ''}}}"
        )
        n += 1
    else:
        # 小鶴專用的位置微調不要，用跟英文鍵盤一樣的
        if re.match(r"^    key_(symbol|text|hint)_offset", line):
            continue
        lines.append(line.replace("name: 仿搜狗小鶴", "name: 拼音").replace("hint: '雙拼'", "hint: '拼音'"))
if n != 26:
    sys.exit(f"build.py：字母鍵只認出 {n} 顆，應該 26 顆")
src = src[:start] + "\n".join(presets.values()) + "\n" + "\n".join(lines) + src[end:]
# 繁簡開關：拼音方案叫 zh_hans（開＝簡體），跟小鶴相反（同 zhuyin/build.py）
src = once(r"^  preset_keys/Trad_switch: [^\n]*\n", "  preset_keys/Trad_switch: {toggle: zh_hans, send: SWITCH_CHARSET, states: [繁, 簡]}\n", src)
src = once(r'option_styles: \["簡", "繁"\]', 'option_styles: ["繁", "簡"]', src)
src += '\n  "preset_keyboards/pinyin_jj": *kb\n'
# 候選字欄用注音鍵盤那個矮的高度：打的拼音顯示在輸入框裡，整欄都給候選字
for name, value in (("candidate_text_size", 18), ("candidate_view_height", 35), ("comment_height", 0)):
    src = once(rf"^  style/{name}: [^\n]*\n", f"  style/{name}: {value}\n", src)
pathlib.Path(sys.argv[1]).write_text("# 由 pinyin/build.py 產生，不要直接改\n" + src)
