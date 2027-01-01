#!/usr/bin/env python3
"""從 android/trime.custom.yaml 產生注音版鍵盤設定：外觀、英文鍵盤、符號頁照用，只換中文鍵盤和工具列。
用法：build.py <輸出檔>"""
import pathlib, re, sys

src = (pathlib.Path(__file__).parent.parent / "android/trime.custom.yaml").read_text()

# 每格：英數鍵＋注音＋長按符號（標在右上角）。第二～四排的符號跟小鶴鍵盤同一個位置
ROWS = [
    "1ㄅ【 2ㄉ】 3ˇ《 4ˋ》 5ㄓ〈 6ˊ〉 7˙“ 8ㄚ” 9ㄞ· 0ㄢ— -ㄦ|",
    "qㄆ% wㄊ~ eㄍ… rㄐ「 tㄔ」 yㄗ『 uㄧ』 iㄛ$ oㄟ^ pㄣ&",
    "aㄇ@ sㄋ* dㄎ+ fㄑ- gㄕ= hㄘ/ jㄨ# kㄜ（ lㄠ） ;ㄤ[",
    "zㄈ\" xㄌ： cㄏ' vㄒ_ bㄖ； nㄙ! mㄩ? ,ㄝ< .ㄡ> /ㄥ]",
]
# 第二～四排最右邊那一顆
LAST = [None, ("?", "？", "、"), ("!", "！", "～"), None]


def q(c):
    return "'" + c.replace("'", "''") + "'"


presets = {}


def commit(c):
    """直接打出符號的鍵：不經過注音（- / ; 這些在注音裡是 ㄦ ㄥ ㄤ）"""
    name = f"Zy_{ord(c):x}"
    presets[name] = f"  preset_keys/{name}: {{label: {q(c)}, commit: {q('...' if c == '…' else c)}, functional: false}}"  # false＝鍵盤自己把它畫在字的正上方
    return name


keys = [f"{{click: {commit(d)}, label: '{d}', key_text_size: 16.2, label_symbol: ' ', width: 10, height: 30}}" for d in "1234567890"]
for row, last in zip(ROWS, LAST):
    for k, zy, sym in row.split():
        keys.append(f"{{click: {q(k)}, label: '{zy}', key_text_size: 16.2, label_symbol: ' ', long_click: {commit(sym)}, swipe_up: {commit(sym)}, width: 9.09}}")
    if last:
        k, label, sym = last
        keys.append(f"{{click: '{k}', label: '{label}', key_text_size: 16.2, label_symbol: ' ', long_click: {commit(sym)}, width: 9.1, key_back_color: fn_back}}")
keys.append("{click: BackSpace, label_symbol: ' ', key_text_size: 20, width: 9.1, key_back_color: fn_back}")
FN = "key_back_color: fn_back"
keys += [
    f"{{click: Keyboard_symbols, label_symbol: ' ', key_text_size: 16, width: 15, {FN}}}",
    f"{{click: Keyboard_number, label_symbol: ' ', key_text_size: 16, width: 12, {FN}}}",
    f"{{click: '<', label: '，', long_click: Half_comma, label_symbol: ' ', width: 10, {FN}}}",
    "{click: space, label: ' ', label_symbol: ' ', hint: '注音', long_click: Voice_input, swipe_left: Left, swipe_right: Right, width: 26}",
    f"{{click: '>', label: '。', long_click: Half_period, label_symbol: ' ', width: 10, {FN}}}",
    "{click: To_english, label: '中/英', label_symbol: ' ', long_click: Other_ime, key_text_size: 11, width: 12, key_back_color: fn_back}",
    f"{{click: Return, label_symbol: ' ', key_text_size: 24, width: 15, {FN}}}",
]
kb = "\n".join(presets.values()) + """
  "preset_keyboards/default": &kb
    name: 注音
    author: rime-config
    width: 9.09
    height: 37
    ascii_mode: 0
    reset_ascii_mode: true
    lock: true
    key_face_fit: true
    key_hint_offset_y: 5
    keys:
""" + "\n".join("      - " + k for k in keys) + "\n"


def once(pat, new, s, flags=re.S | re.M):
    out, n = re.subn(pat, lambda m: new, s, flags=flags)
    if n != 1:
        sys.exit(f"build.py：找不到（或不只一處）要換的段落：{pat[:60]}（{n} 處）。android/trime.custom.yaml 改過版面，這裡要跟著改")
    return out


# 中文鍵盤整段換掉（到英文鍵盤前的說明為止）
src = once(r'^  "preset_keyboards/default": &kb\n.*?(?=^  # [^\n]*\n  "preset_keyboards/english"|^  "preset_keyboards/english")', kb, src)
# 12-29 淺色浮雕只改拼音、雙拼的預設；注音鍵盤沒說要換，預設留原本的深色，浮雕在設定裡選得到
src = once(r"^  preset_color_schemes/default:", "  preset_color_schemes/emboss_light:", src)
src = once(r"^  preset_color_schemes/sogou_dark:", "  preset_color_schemes/default:", src)
# 數字頁：注音模式下數字鍵會變注音，所以固定英數
src = once(r"^    name: 仿搜狗數字\n", "    name: 數字\n    ascii_mode: 1\n    reset_ascii_mode: true\n", src)
# 多一排數字，整個鍵盤加高
src = once(r"^  style/keyboard_height: 255[^\n]*\n", "  style/keyboard_height: 240\n", src)
# 候選字欄縮成一半（12-20 使用者）：總高 42＋28＝70 → 35。注音碼改顯示在輸入框（嵌入式預編輯模式＝預編輯碼），整欄都給候選字，才不會切到或重疊
for name, value in (("candidate_text_size", 18), ("candidate_view_height", 35), ("comment_height", 0)):
    src = once(rf"^  style/{name}: [^\n]*\n", f"  style/{name}: {value}\n", src)
# 繁簡切換：注音方案的開關叫 zh_hans（開＝簡體），跟小鶴相反
src = once(r"^  preset_keys/Trad_switch: [^\n]*\n", "  preset_keys/Trad_switch: {toggle: zh_hans, send: SWITCH_CHARSET, states: [繁, 簡]}\n", src)
src = once(r'option_styles: \["簡", "繁"\]', 'option_styles: ["繁", "簡"]', src)
src += '\n  "preset_keyboards/bopomofo_tw": *kb\n  "preset_keyboards/bopomofo": *kb\n'
pathlib.Path(sys.argv[1]).write_text("# 由 zhuyin/build.py 產生，不要直接改\n" + src)
